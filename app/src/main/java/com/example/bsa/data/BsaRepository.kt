package com.example.bsa.data

import android.content.Context
import android.net.Uri
import com.example.bsa.engine.*
import com.example.bsa.model.*
import com.example.bsa.service.BankStatementParser
import com.example.bsa.service.CsvLedgerExporter
import com.example.bsa.service.ExcelReportGenerator
import com.example.bsa.service.OnlineEnrichmentService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

data class PipelineExecutionResult(
    val report: AnalysisReport,
    val baseMetadata: AccountMetadata,
    val fullUnfilteredTransactions: List<BankTransaction>,
    val verifiedHolidaysByIso: Map<String, String> = emptyMap(),
    val skippedFailedFiles: List<Pair<String, String>> = emptyList(),
    val rawBaseMetadata: AccountMetadata = baseMetadata,
    val rawBaselineTransactions: List<BankTransaction> = fullUnfilteredTransactions
)

class BsaRepository(
    private val context: Context,
    private val dao: SavedCaseDao,
    private val statementParser: BankStatementParser = BankStatementParser(),
    private val excelReportGenerator: ExcelReportGenerator = ExcelReportGenerator(),
    private val onlineEnrichmentService: OnlineEnrichmentService = OnlineEnrichmentService()
) {
    val savedCases: Flow<List<SavedCaseSummary>> = dao.observeAllSummaries()

    suspend fun probePasswordProtected(uriString: String): Boolean = withContext(Dispatchers.Default) {
        val bytes = readPdfBytes(uriString)
        ForensicGatekeeper.isPdfPasswordProtected(bytes)
    }

    suspend fun verifyFilePassword(uriString: String, password: String): Boolean = withContext(Dispatchers.Default) {
        val bytes = readPdfBytes(uriString)
        ForensicGatekeeper.verifyPdfPassword(bytes, password)
    }

    suspend fun runFullPipeline(
        stagedFiles: List<StagedPdfFile>,
        config: ApplicantConfig,
        settings: AppSettings = AppSettings(),
        isDeviceOnline: Boolean = false,
        strictOfflineOverride: Boolean = false,
        onStageUpdate: (String) -> Unit,
        onProgressUpdate: (Float) -> Unit = {},
        onFileStatusUpdate: (fileId: String, status: QueueFileStatus, note: String?, detectedBank: String?, txnCount: Int?) -> Unit = { _, _, _, _, _ -> }
    ): PipelineExecutionResult = withContext(Dispatchers.Default) {
        if (stagedFiles.isEmpty()) {
            throw IllegalArgumentException("Attach at least one bank statement ePDF to run analysis.")
        }

        val effectiveOnline = isDeviceOnline && !strictOfflineOverride
        val parsedFiles = mutableListOf<ParsedStatementFile>()
        val audits = mutableListOf<FileForensicAudit>()
        val skippedFailed = mutableListOf<Pair<String, String>>()
        var totalRecoveredRows = 0
        val totalFiles = stagedFiles.size.coerceAtLeast(1)

        // Stage 1 & 2: PDFBox Forensic Gatekeeper & BankStatementParser (+ Cloud Layout Recovery if 0 rows online)
        stagedFiles.forEachIndexed { idx, file ->
            val baseProgress = (idx.toFloat() / totalFiles.toFloat()) * 0.55f
            onProgressUpdate(baseProgress.coerceIn(0.02f, 0.55f))
            onFileStatusUpdate(file.id, QueueFileStatus.PARSING, "Forensic audit & extracting ledger…", null, null)
            onStageUpdate("Stage 1/5: Forensic Audit (${idx + 1}/${stagedFiles.size}) — ${file.displayName}")

            try {
                val bytes = readPdfBytes(file.uriString)
                val extraction = ForensicGatekeeper.inspectAndExtract(
                    fileName = file.displayName,
                    pdfBytes = bytes,
                    password = file.password
                )

                if (settings.strictForensicBlocking && extraction.audit.status == ForensicStatus.REJECTED) {
                    val reason = "Strict Forensic Mode blocked ${file.displayName}: ${extraction.audit.findings.joinToString(" ")}"
                    onFileStatusUpdate(file.id, QueueFileStatus.FAILED, reason, null, 0)
                    throw PdfIntegrityException(
                        fileName = file.displayName,
                        message = reason
                    )
                }

                onStageUpdate("Stage 2/5: BankStatementParser (${idx + 1}/${stagedFiles.size}) — ${file.displayName}")
                var parsed = statementParser.parseRawStatementFile(
                    fileName = file.displayName,
                    extraction = extraction,
                    facilityType = config.facilityType
                )

                // Online Hybrid Fallback: recover non-standard layouts if deterministic parser extracted 0 rows
                if (parsed.transactions.isEmpty() && effectiveOnline && settings.onlineAccuracyBoostEnabled && settings.cloudAiAssistEnabled) {
                    val (recoveredParsed, recoveredCount) = onlineEnrichmentService.attemptLayoutRecoveryIfNeeded(
                        parsed = parsed,
                        rawPdfText = extraction.fullText,
                        facilityType = config.facilityType,
                        isDeviceOnline = effectiveOnline,
                        onlineBoostEnabled = settings.onlineAccuracyBoostEnabled,
                        cloudAiAssistEnabled = settings.cloudAiAssistEnabled,
                        onStageUpdate = onStageUpdate
                    )
                    parsed = recoveredParsed
                    totalRecoveredRows += recoveredCount
                }

                parsedFiles.add(parsed)
                audits.add(
                    extraction.audit.copy(
                        detectedBank = parsed.metadata.bankName,
                        accountNumber = parsed.metadata.accountNumber,
                        statementPeriod = parsed.metadata.statementPeriod,
                        accountGroupLabel = file.accountGroupLabel
                    )
                )
                onFileStatusUpdate(
                    file.id,
                    QueueFileStatus.COMPLETED,
                    "${parsed.transactions.size} txns • ${parsed.metadata.statementPeriod}",
                    parsed.metadata.bankName,
                    parsed.transactions.size
                )
            } catch (pwEx: PdfPasswordRequiredException) {
                onFileStatusUpdate(file.id, QueueFileStatus.LOCKED, pwEx.message, null, 0)
                throw pwEx
            } catch (integrityEx: PdfIntegrityException) {
                onFileStatusUpdate(file.id, QueueFileStatus.FAILED, integrityEx.message, null, 0)
                throw integrityEx
            } catch (ex: Exception) {
                val reason = ex.localizedMessage ?: "Unreadable or unsupported PDF"
                onFileStatusUpdate(file.id, QueueFileStatus.FAILED, reason, null, 0)
                if (stagedFiles.size == 1) {
                    throw ex
                }
                skippedFailed.add(file.displayName to reason)
            }
        }

        if (parsedFiles.isEmpty()) {
            val detail = skippedFailed.joinToString("; ") { "${it.first}: ${it.second}" }
            throw IllegalStateException("All queued statement PDF(s) failed to parse. $detail")
        }

        // Stage 3: Deduplicate overlapping dates, normalize polarity & categorize transactions
        onProgressUpdate(0.62f)
        onStageUpdate("Stage 3/5: Merging ${parsedFiles.size} statement(s), fuzzy self-matching (${settings.fuzzySelfMatchThreshold}%) & categorizing...")
        val entityNames = FuzzyMatcherAndCategorizer.parseEntityNames(config.applicantName, config.businessName)
        val (rawMeta, rawCategorizedTxns) = statementParser.mergeAndNormalize(
            parsedFiles = parsedFiles,
            fuzzyThreshold = settings.fuzzySelfMatchThreshold,
            additionalEntityNames = entityNames
        )
        if (rawCategorizedTxns.isEmpty()) {
            val hint = if (!effectiveOnline || !settings.onlineAccuracyBoostEnabled) {
                "Enable Online Accuracy Boost (Settings) to recover non-standard statement layouts, or upload an original text-based bank ePDF."
            } else {
                "Verify the uploaded file is a genuine text-based Indian bank statement ePDF (not a photo/image scan)."
            }
            throw IllegalStateException("No transactions could be extracted from the attached PDF(s). $hint")
        }

        // Execute enrichment + Offline-vs-Online diff computation
        val result = executeEnrichmentAndAnalyze(
            config = config,
            rawMeta = rawMeta,
            rawTransactions = rawCategorizedTxns,
            fileAudits = audits,
            settings = settings,
            isDeviceOnline = isDeviceOnline,
            strictOfflineOverride = strictOfflineOverride,
            recoveredRowsCount = totalRecoveredRows,
            skippedFailed = skippedFailed,
            onStageUpdate = onStageUpdate,
            onProgressUpdate = onProgressUpdate
        )

        saveReport(result.report)
        onProgressUpdate(1.0f)
        result
    }

    /**
     * Re-runs Stage 4 (Enrichment) + Stage 5 (Underwriting & 8-Segment Eligibility) on an existing
     * in-memory statement dataset so the user can toggle between 100% Strict Offline Mode and
     * Online Hybrid Complex Mode and inspect the live Offline-vs-Online difference immediately.
     */
    suspend fun reAnalyzeInMemoryReport(
        config: ApplicantConfig,
        rawMeta: AccountMetadata,
        rawTransactions: List<BankTransaction>,
        fileAudits: List<FileForensicAudit>,
        settings: AppSettings,
        isDeviceOnline: Boolean,
        strictOfflineOverride: Boolean,
        onStageUpdate: (String) -> Unit = {},
        onProgressUpdate: (Float) -> Unit = {}
    ): PipelineExecutionResult = withContext(Dispatchers.Default) {
        val result = executeEnrichmentAndAnalyze(
            config = config,
            rawMeta = rawMeta,
            rawTransactions = rawTransactions,
            fileAudits = fileAudits,
            settings = settings,
            isDeviceOnline = isDeviceOnline,
            strictOfflineOverride = strictOfflineOverride,
            recoveredRowsCount = 0,
            skippedFailed = emptyList(),
            onStageUpdate = onStageUpdate,
            onProgressUpdate = onProgressUpdate
        )
        saveReport(result.report)
        onProgressUpdate(1.0f)
        result
    }

    private suspend fun executeEnrichmentAndAnalyze(
        config: ApplicantConfig,
        rawMeta: AccountMetadata,
        rawTransactions: List<BankTransaction>,
        fileAudits: List<FileForensicAudit>,
        settings: AppSettings,
        isDeviceOnline: Boolean,
        strictOfflineOverride: Boolean,
        recoveredRowsCount: Int,
        skippedFailed: List<Pair<String, String>>,
        onStageUpdate: (String) -> Unit,
        onProgressUpdate: (Float) -> Unit
    ): PipelineExecutionResult {
        val entityNames = FuzzyMatcherAndCategorizer.parseEntityNames(config.applicantName, config.businessName)
        val entityTaggedTransactions = if (entityNames.isNotEmpty()) {
            FuzzyMatcherAndCategorizer.reapplyEntityNames(
                transactions = rawTransactions,
                holderName = rawMeta.holderName,
                additionalEntityNames = entityNames,
                fuzzyThreshold = settings.fuzzySelfMatchThreshold
            )
        } else {
            rawTransactions
        }

        // Compute pre-enrichment Offline Baseline first for transparent Offline-vs-Online comparison
        onProgressUpdate(0.70f)
        onStageUpdate("Computing 100% Offline Deterministic Baseline...")
        val offlineBaselineReport = UnderwritingAnalyticsEngine.analyze(
            config = config,
            metadata = rawMeta,
            fileAudits = fileAudits,
            transactions = entityTaggedTransactions,
            autoSuppressOdNegativeEod = settings.autoSuppressOdNegativeEod,
            extraBankHolidaysByIso = emptyMap(),
            onlineEnrichment = OnlineEnrichmentSummary()
        )
        val offlineIntel = CreditIntelligenceEngine.evaluate(offlineBaselineReport)
        val offlineDeep = DeepUnderwritingAnalytics.analyze(offlineBaselineReport)

        // Stage 4: Online Hybrid Boost (RBI IFSC, UPI VPA Handles, Merchant Rules, Multi-batch AI, Deep Credit Synthesis, Bank Holidays)
        onProgressUpdate(0.80f)
        val enrichment = onlineEnrichmentService.enrichIfOnline(
            isDeviceOnline = isDeviceOnline,
            onlineBoostEnabled = settings.onlineAccuracyBoostEnabled,
            cloudAiAssistEnabled = settings.cloudAiAssistEnabled,
            metadata = rawMeta,
            transactions = entityTaggedTransactions,
            recoveredRowsCount = recoveredRowsCount,
            strictOfflineSelected = strictOfflineOverride,
            config = config,
            onStageUpdate = onStageUpdate
        )
        val consolidatedMeta = enrichment.metadata
        val categorizedTxns = enrichment.transactions

        // Stage 5: EOD Resampling, OD Utilization & 10-Point FraudScreeningService
        onProgressUpdate(0.92f)
        onStageUpdate("Stage 5/5: Running 10-point FraudScreeningService & 8-Segment Eligibility...")
        val preliminaryReport = UnderwritingAnalyticsEngine.analyze(
            config = config,
            metadata = consolidatedMeta,
            fileAudits = fileAudits,
            transactions = categorizedTxns,
            autoSuppressOdNegativeEod = settings.autoSuppressOdNegativeEod,
            extraBankHolidaysByIso = enrichment.verifiedHolidaysByIso,
            onlineEnrichment = enrichment.summary
        )
        val finalIntel = CreditIntelligenceEngine.evaluate(preliminaryReport)
        val finalDeep = DeepUnderwritingAnalytics.analyze(preliminaryReport)

        val offlineHolidayCount = offlineBaselineReport.fraudIndicators.firstOrNull { it.itemNo == 3 }?.triggeredCount ?: 0
        val onlineHolidayCount = preliminaryReport.fraudIndicators.firstOrNull { it.itemNo == 3 }?.triggeredCount ?: 0
        val offlineOthersCount = offlineBaselineReport.transactions.count { it.category == "Others" }
        val onlineOthersCount = preliminaryReport.transactions.count { it.category == "Others" }
        val offlineIdentifiedParties = offlineBaselineReport.transactions.count {
            it.partyName.isNotBlank() && !it.partyName.equals("Others", true) && !it.partyName.equals("Counterparty", true)
        }
        val onlineIdentifiedParties = preliminaryReport.transactions.count {
            it.partyName.isNotBlank() && !it.partyName.equals("Others", true) && !it.partyName.equals("Counterparty", true)
        }

        val enhancements = buildList {
            if (!enrichment.summary.usedOnlineBoost) {
                add("Offline-only deterministic audit run (zero external APIs or cloud models invoked)")
            } else {
                enrichment.summary.accountIfscInfo?.let { info ->
                    add("RBI IFSC Verified: ${info.bank} (${info.branch}, ${info.state})")
                }
                if (enrichment.summary.resolvedCounterpartyIfscCount > 0) {
                    add("${enrichment.summary.resolvedCounterpartyIfscCount} counterparty IFSC(s) resolved via RBI directory")
                }
                if (enrichment.summary.resolvedUpiHandlesCount > 0) {
                    add("${enrichment.summary.resolvedUpiHandlesCount} UPI VPA handle(s) mapped to PSP banks")
                }
                if (enrichment.summary.merchantKeywordsEnrichedCount > 0) {
                    add("${enrichment.summary.merchantKeywordsEnrichedCount} merchant / gateway / statutory row(s) enriched")
                }
                if (enrichment.summary.aiReclassifiedCount > 0) {
                    add("${enrichment.summary.aiReclassifiedCount} ambiguous narration(s) refined by Cloud Smart Assist")
                }
                if (enrichment.summary.aiRecoveredRowsCount > 0) {
                    add("${enrichment.summary.aiRecoveredRowsCount} non-standard PDF row(s) recovered via AI")
                }
                if (enrichment.summary.verifiedHolidayCount > 0) {
                    add("${enrichment.summary.verifiedHolidayCount} live national & state bank holidays synced")
                }
                if (enrichment.summary.deepCashflowDiagnosis.isNotBlank()) {
                    add("Deep Cloud Credit Synthesis (${enrichment.summary.deepSectorClassification.ifBlank { "Sector" }})")
                }
            }
        }

        val diff = OfflineVsOnlineDiff(
            offlineBankName = offlineBaselineReport.metadata.bankName,
            onlineBankName = preliminaryReport.metadata.bankName,
            offlineOthersCount = offlineOthersCount,
            onlineOthersCount = onlineOthersCount,
            offlineIdentifiedPartiesCount = offlineIdentifiedParties,
            onlineIdentifiedPartiesCount = onlineIdentifiedParties,
            offlineSelfTransfersCount = offlineBaselineReport.selfTransfers.size,
            onlineSelfTransfersCount = preliminaryReport.selfTransfers.size,
            offlineHolidayFlaggedCount = offlineHolidayCount,
            onlineHolidayFlaggedCount = onlineHolidayCount,
            offlineCreditHealthScore = offlineIntel.creditHealthScore,
            onlineCreditHealthScore = finalIntel.creditHealthScore,
            offlineNetTrueBto = offlineDeep.internalTransfers.netTrueBusinessCredits,
            onlineNetTrueBto = finalDeep.internalTransfers.netTrueBusinessCredits,
            offlinePrimaryEligibility = offlineIntel.primarySegmentEligibility.recommendedAmount,
            onlinePrimaryEligibility = finalIntel.primarySegmentEligibility.recommendedAmount,
            enhancementsApplied = enhancements
        )

        val finalReport = preliminaryReport.copy(
            onlineEnrichment = enrichment.summary.copy(
                holidayConflictAlertsCount = onlineHolidayCount,
                offlineVsOnlineDiff = diff
            )
        )

        return PipelineExecutionResult(
            report = finalReport,
            baseMetadata = consolidatedMeta,
            fullUnfilteredTransactions = categorizedTxns,
            verifiedHolidaysByIso = enrichment.verifiedHolidaysByIso,
            skippedFailedFiles = skippedFailed,
            rawBaseMetadata = rawMeta,
            rawBaselineTransactions = rawTransactions
        )
    }

    suspend fun saveReport(report: AnalysisReport) = withContext(Dispatchers.IO) {
        val json = AnalysisReportSerializer.toJson(report)
        dao.upsertCase(
            SavedCaseEntity(
                reportId = report.reportId,
                applicantId = report.config.applicantId,
                holderName = report.metadata.holderName,
                bankName = report.metadata.bankName,
                accountNumber = report.metadata.accountNumber,
                statementPeriod = report.metadata.statementPeriod,
                productType = report.config.productType.displayName,
                facilityType = report.config.facilityType.code,
                forensicStatus = report.overallForensicStatus.name,
                flaggedCount = report.flaggedFraudCount,
                transactionCount = report.transactions.size,
                generatedAtMillis = report.generatedAtMillis,
                reportJson = json
            )
        )
    }

    suspend fun loadReportById(reportId: String): AnalysisReport? = withContext(Dispatchers.IO) {
        val entity = dao.getCaseById(reportId) ?: return@withContext null
        AnalysisReportSerializer.fromJson(entity.reportJson)
    }

    suspend fun deleteCase(reportId: String) = withContext(Dispatchers.IO) {
        dao.deleteById(reportId)
    }

    suspend fun clearAllCases() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }

    suspend fun exportExcelToUri(
        report: AnalysisReport,
        targetUri: Uri,
        excelConfig: ExcelExportConfig = ExcelExportConfig(),
        camProfile: UnderwriterCamProfile? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val os = context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Could not open destination file for writing.")
        os.use { stream ->
            excelReportGenerator.generateToStream(report, stream, excelConfig, camProfile, onProgress)
        }
    }

    suspend fun exportExcelToCacheFile(
        report: AnalysisReport,
        excelConfig: ExcelExportConfig = ExcelExportConfig(),
        camProfile: UnderwriterCamProfile? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeId = report.config.applicantId
            .replace(Regex("""[^A-Za-z0-9_-]"""), "_")
            .ifBlank { "Report" }
        val outFile = File(dir, "BSA_YourView_${safeId}.xlsx")
        excelReportGenerator.generateToFile(report, outFile, excelConfig, camProfile, onProgress)
    }

    suspend fun exportPdfSummaryToUri(
        report: AnalysisReport,
        targetUri: Uri,
        camProfile: UnderwriterCamProfile? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {
        val os = context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Could not open destination PDF file for writing.")
        os.use { stream ->
            excelReportGenerator.generatePdfSummaryToStream(report, stream, camProfile, onProgress)
        }
    }

    suspend fun exportPdfSummaryToCacheFile(
        report: AnalysisReport,
        camProfile: UnderwriterCamProfile? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeId = report.config.applicantId
            .replace(Regex("""[^A-Za-z0-9_-]"""), "_")
            .ifBlank { "Report" }
        val outFile = File(dir, "BSA_YourView_${safeId}_Summary.pdf")
        excelReportGenerator.generatePdfSummaryToFile(report, outFile, camProfile, onProgress)
    }

    suspend fun exportCsvToUri(
        report: AnalysisReport,
        targetUri: Uri,
        transactionsOverride: List<BankTransaction>? = null
    ) = withContext(Dispatchers.IO) {
        val os = context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Could not open destination CSV file for writing.")
        os.use { stream ->
            CsvLedgerExporter.writeToStream(report, stream, transactionsOverride)
        }
    }

    suspend fun exportCsvToCacheFile(
        report: AnalysisReport,
        transactionsOverride: List<BankTransaction>? = null
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeId = report.config.applicantId
            .replace(Regex("""[^A-Za-z0-9_-]"""), "_")
            .ifBlank { "Report" }
        val outFile = File(dir, "BSA_YourView_${safeId}_Ledger.csv")
        outFile.outputStream().use { stream ->
            CsvLedgerExporter.writeToStream(report, stream, transactionsOverride)
        }
        outFile
    }

    suspend fun generateSampleStatements(): List<StagedPdfFile> = withContext(Dispatchers.IO) {
        SamplePdfBuilder.generateSequentialSampleStatements(context)
    }

    suspend fun generateMultiAccountPortfolioStatements(): List<StagedPdfFile> = withContext(Dispatchers.IO) {
        SamplePdfBuilder.generateMultiAccountPortfolioStatements(context)
    }

    private suspend fun readPdfBytes(uriString: String): ByteArray = withContext(Dispatchers.IO) {
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file") {
            val file = File(requireNotNull(uri.path))
            file.readBytes()
        } else {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read PDF bytes from selected file.")
        }
    }
}

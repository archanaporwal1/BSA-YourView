package com.example.bsa.engine

import com.example.bsa.model.AnalysisReport
import com.example.bsa.model.BankTransaction
import com.example.bsa.model.FacilityType
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class DailyBalancePoint(
    val dateIso: String,
    val displayDate: String,
    val balance: Double
)

data class CashFlowForensicsResult(
    val checkpointAvgBalance: Double,
    val nonCheckpointMedianBalance: Double,
    val coreOperatingBalance: Double,
    val windowDressingRatio: Double,
    val monthEndSpikeDetected: Boolean,
    val monthEndSpikeCount: Int,
    val windowDressingVerdict: String,
    val monthlyTurnoverCvPct: Double,
    val peakToTroughRatio: Double,
    val seasonalityVerdict: String,
    val stressThresholdAmount: Double,
    val lowCushionStressDays: Int,
    val totalObservedDays: Int,
    val salaryCadenceLabel: String,
    val salaryJitterDays: Int,
    val dailyEodSeries: List<DailyBalancePoint>
)

data class CircularRoundTripPair(
    val counterparty: String,
    val creditDate: String,
    val debitDate: String,
    val daysApart: Int,
    val creditAmount: Double,
    val debitAmount: Double,
    val amountVariancePct: Double
)

data class PassThroughEvent(
    val dateIso: String,
    val displayDate: String,
    val inflowAmount: Double,
    val rapidOutflowAmount: Double,
    val passThroughPct: Double,
    val sourceNarration: String
)

data class BenfordDigitStat(
    val digit: Int,
    val observedCount: Int,
    val observedPct: Double,
    val expectedPct: Double,
    val deviationPct: Double
)

data class CircularAndBenfordResult(
    val roundTripPairs: List<CircularRoundTripPair>,
    val passThroughEvents: List<PassThroughEvent>,
    val benfordDigits: List<BenfordDigitStat>,
    val benfordSampleSize: Int,
    val benfordMadPct: Double,
    val benfordVerdict: String
)

enum class CommitmentKind(val label: String) {
    UNDISCLOSED_LOAN_OR_CHIT("Possible Undisclosed Loan / Chit / BNPL"),
    FIXED_OPERATING_OVERHEAD("Fixed Operating Overhead (Rent / Payroll / Utility)")
}

data class RecurringCommitmentItem(
    val partyOrLabel: String,
    val category: String,
    val kind: CommitmentKind,
    val medianAmount: Double,
    val occurrences: Int,
    val distinctMonths: Int,
    val avgDayOfMonth: Int,
    val cadenceDescription: String
)

data class RecurringCommitmentsResult(
    val items: List<RecurringCommitmentItem>,
    val undisclosedLoanLikeMonthly: Double,
    val fixedOperatingMonthly: Double,
    val declaredEmiMonthly: Double,
    val totalCommittedMonthlyBurn: Double,
    val freeDisposableCashMonthly: Double
)

enum class PdQueryPriority(val label: String) {
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    INFO("INFO")
}

data class UnderwriterPdQuery(
    val id: String,
    val priority: PdQueryPriority,
    val category: String,
    val question: String,
    val rationale: String
)

data class WeekendHolidayAlert(
    val dateIso: String,
    val displayDate: String,
    val reason: String,
    val amount: Double,
    val description: String
)

data class RankOneUnderwritingSummary(
    val cashFlow: CashFlowForensicsResult,
    val circularAndBenford: CircularAndBenfordResult,
    val commitments: RecurringCommitmentsResult,
    val pdQueries: List<UnderwriterPdQuery>,
    val holidayAlerts: List<WeekendHolidayAlert>,
    val identifiersFootprint: ReportIdentifiersFootprint,
    val forensicReadinessScore: Int
)

data class CaseComparisonMetricDelta(
    val label: String,
    val baselineDisplay: String,
    val targetDisplay: String,
    val deltaDisplay: String,
    val isImprovement: Boolean?
)

data class CaseComparisonResult(
    val baselineApplicant: String,
    val targetApplicant: String,
    val baselinePeriod: String,
    val targetPeriod: String,
    val baselineBank: String,
    val targetBank: String,
    val baselineScore: Int,
    val targetScore: Int,
    val scoreDelta: Int,
    val metrics: List<CaseComparisonMetricDelta>,
    val summaryNote: String
)

/**
 * Institutional-Grade Rank #1 Deterministic Underwriting & Forensic Engine (BSA-YourView):
 * 1. Window-Dressing & Checkpoint ABB Skew Detector + Cash Flow Seasonality & Stress Days
 * 2. Same-Party Circular Round-Tripping, Rapid Pass-Through Layering & Benford's Law First-Digit Audit
 * 3. Undisclosed Recurring Obligations & Committed Monthly Burn Radar
 * 4. Auto-Generated Credit Officer Personal Discussion (PD) Queries
 * 5. Side-by-Side Case Comparison Engine
 */
object RankOneUnderwritingEngine {

    private val LOAN_LIKE_HINT_REGEX = Regex(
        """\b(EMI|LOAN|FIN|FINANCE|FINSERV|CAPITAL|CREDIT|NBFC|CHIT|CHITFUND|BNPL|LAZYPAY|SIMPL|SLICE|KREDITBEE|NAVI|BAJAJ|HDB|CHOLA|SHRIRAM|MUTHOOT|MANAPPURAM|LENDING|AUTO\s*DEBIT)\b""",
        RegexOption.IGNORE_CASE
    )
    private val FIXED_OVERHEAD_HINT_REGEX = Regex(
        """\b(RENT|LEASE|LANDLORD|SALARY|PAYROLL|WAGES|ELECTRIC|BESCOM|MSEDCL|POWER|DISCOM|BROADBAND|FIBER|AIRTEL|JIO|WATER|GAS|MAINTENANCE|RETAINER)\b""",
        RegexOption.IGNORE_CASE
    )
    private val NON_RECURRING_NOISE_REGEX = Regex(
        """\b(ATM|CASH\s*WDL|SELF|OWN\s*A/C|SWEEP|INTEREST\s*CR|CHARGES|MIN\s*BAL|GST|TAX|TDS)\b""",
        RegexOption.IGNORE_CASE
    )

    fun analyze(
        report: AnalysisReport,
        intel: CreditIntelligenceSummary = CreditIntelligenceEngine.evaluate(report),
        deep: DeepUnderwritingSummary = DeepUnderwritingAnalytics.analyze(report)
    ): RankOneUnderwritingSummary {
        val cashFlow = computeCashFlowForensics(report, intel)
        val circularAndBenford = computeCircularAndBenford(report.transactions)
        val commitments = computeRecurringCommitments(report, intel)
        val holidayAlerts = detectHolidayBranchAnomalies(report.transactions)
        val footprint = FinancialToolkitEngine.scanReportIdentifiers(report)
        val pdQueries = generatePdQueries(report, intel, deep, cashFlow, circularAndBenford, commitments, holidayAlerts)

        var score = 100
        if (cashFlow.windowDressingRatio >= 1.45 || cashFlow.monthEndSpikeDetected) score -= 16
        else if (cashFlow.windowDressingRatio >= 1.22) score -= 8
        if (circularAndBenford.roundTripPairs.isNotEmpty()) score -= (circularAndBenford.roundTripPairs.size * 7).coerceAtMost(21)
        if (circularAndBenford.passThroughEvents.isNotEmpty()) score -= (circularAndBenford.passThroughEvents.size * 5).coerceAtMost(15)
        if (circularAndBenford.benfordSampleSize >= 25 && circularAndBenford.benfordMadPct >= 2.2) score -= 10
        if (commitments.undisclosedLoanLikeMonthly > 0.0) score -= 8
        if (holidayAlerts.isNotEmpty()) score -= (holidayAlerts.size * 5).coerceAtMost(15)
        if (cashFlow.totalObservedDays > 0 && cashFlow.lowCushionStressDays > cashFlow.totalObservedDays / 4) score -= 8
        score -= (report.flaggedFraudCount * 4).coerceAtMost(20)

        return RankOneUnderwritingSummary(
            cashFlow = cashFlow,
            circularAndBenford = circularAndBenford,
            commitments = commitments,
            pdQueries = pdQueries,
            holidayAlerts = holidayAlerts,
            identifiersFootprint = footprint,
            forensicReadinessScore = score.coerceIn(0, 100)
        )
    }

    private fun detectHolidayBranchAnomalies(transactions: List<BankTransaction>): List<WeekendHolidayAlert> {
        val fixedNationalHolidays = mapOf(
            "01-26" to "Republic Day (National Bank Holiday)",
            "08-15" to "Independence Day (National Bank Holiday)",
            "10-02" to "Gandhi Jayanti (National Bank Holiday)",
            "12-25" to "Christmas Day (Bank Holiday)"
        )
        val alerts = mutableListOf<WeekendHolidayAlert>()
        for (t in transactions) {
            val mag = abs(t.amount)
            if (mag < 25_000.0) continue
            val isBranchOrCheque = t.category == "Cash Deposit" ||
                t.category == "Cash Withdrawal" ||
                t.chequeNo.isNotBlank() ||
                t.description.contains("CHQ", ignoreCase = true) ||
                t.description.contains("CLG", ignoreCase = true)
            // Exclude ATM cash withdrawals on Sundays (ATMs operate 24x7)
            val isAtm = t.description.contains("ATM", ignoreCase = true)
            if (!isBranchOrCheque || isAtm) continue

            val parts = t.dateIso.split("-")
            if (parts.size != 3) continue
            val y = parts[0].toIntOrNull() ?: continue
            val m = (parts[1].toIntOrNull() ?: continue) - 1
            val d = parts[2].toIntOrNull() ?: continue
            val cal = Calendar.getInstance().apply {
                clear()
                set(y, m, d)
            }
            val mmDd = t.dateIso.substring(5, 10)
            val reason = fixedNationalHolidays[mmDd]
                ?: if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) "Sunday Branch / Clearing Entry" else null
            if (reason != null) {
                alerts.add(
                    WeekendHolidayAlert(
                        dateIso = t.dateIso,
                        displayDate = t.displayDate,
                        reason = reason,
                        amount = t.amount,
                        description = t.description
                    )
                )
            }
        }
        return alerts.take(10)
    }

    private fun computeCashFlowForensics(
        report: AnalysisReport,
        intel: CreditIntelligenceSummary
    ): CashFlowForensicsResult {
        val eodByIso = linkedMapOf<String, DailyBalancePoint>()
        val sortedTxns = report.transactions.sortedWith(compareBy({ it.dateIso }, { it.slNo }))
        for (t in sortedTxns) {
            if (t.dateIso.length >= 10) {
                eodByIso[t.dateIso] = DailyBalancePoint(t.dateIso, t.displayDate, t.balance)
            }
        }
        val dailySeries = eodByIso.values.toList()
        val allBalances = dailySeries.map { it.balance }
        val coreOperating = median(allBalances)

        val checkpointDays = setOf(2, 10, 20, 28, 29, 30, 31)
        val nonCheckpointBalances = dailySeries.filter { pt ->
            val d = pt.dateIso.substring(8, 10).toIntOrNull() ?: 15
            d !in checkpointDays && d != 1
        }.map { it.balance }

        val nonCheckpointMedian = if (nonCheckpointBalances.isNotEmpty()) {
            median(nonCheckpointBalances)
        } else {
            coreOperating
        }

        val checkpointAvg = intel.avgBankBalanceAbb
        val wdRatio = when {
            checkpointAvg > 0.0 && nonCheckpointMedian > 1_000.0 -> checkpointAvg / nonCheckpointMedian
            checkpointAvg > 0.0 && nonCheckpointMedian <= 0.0 -> 2.0
            else -> 1.0
        }

        // Detect Month-End Spike & Immediate Drain (last 2 days >= 1.45x monthly avg and first 3 days of next month drop >= 35%)
        val chronoMonths = report.monthlyMetrics.reversed()
        var spikeCount = 0
        for (i in chronoMonths.indices) {
            val m = chronoMonths[i]
            val avg = m.averageEodBalance
            if (avg > 5_000.0 && m.balAsOnMonthEnd >= avg * 1.45) {
                val nextOpeningOr2nd = chronoMonths.getOrNull(i + 1)?.let { next ->
                    minOf(next.openingBalance, next.balAsOn2nd)
                }
                if (nextOpeningOr2nd != null && nextOpeningOr2nd <= m.balAsOnMonthEnd * 0.65) {
                    spikeCount++
                } else if (m.balAsOnMonthEnd >= avg * 1.75 && m.minEodBalance <= avg * 0.45) {
                    spikeCount++
                }
            }
        }
        val spikeDetected = spikeCount > 0

        val wdVerdict = when {
            spikeDetected || wdRatio >= 1.45 -> "Window-Dressing Suspected"
            wdRatio >= 1.22 -> "Mild Checkpoint Skew"
            else -> "Clean / Organic"
        }

        // Seasonality / Monthly Turnover Volatility (CV%)
        val bizCredits = report.monthlyMetrics.map { it.businessCredits }.filter { it > 0.0 }
        val (cvPct, peakToTrough) = if (bizCredits.size >= 2) {
            val mean = bizCredits.average()
            val variance = bizCredits.sumOf { (it - mean) * (it - mean) } / bizCredits.size
            val stdDev = sqrt(variance)
            val cv = if (mean > 0.0) (stdDev / mean) * 100.0 else 0.0
            val minCr = bizCredits.minOrNull() ?: mean
            val maxCr = bizCredits.maxOrNull() ?: mean
            val ptt = if (minCr > 0.0) maxCr / minCr else 1.0
            cv to ptt
        } else {
            0.0 to 1.0
        }
        val seasonalityVerdict = when {
            bizCredits.size < 2 -> "Single-Month Baseline"
            cvPct >= 40.0 || peakToTrough >= 3.0 -> "Highly Volatile"
            cvPct >= 22.0 || peakToTrough >= 1.8 -> "Moderate Seasonal"
            else -> "Steady"
        }

        // Low-Cushion Stress Days
        val isOd = report.config.facilityType != FacilityType.NONE && report.config.sanctionedOdLimit > 0.0
        val stressThreshold = if (isOd) {
            -(report.config.sanctionedOdLimit * 0.92)
        } else {
            max(10_000.0, intel.avgMonthlyEmiObligation)
        }
        val stressDays = dailySeries.count { it.balance < stressThreshold }

        // Salary Credit Cadence
        val salaryTxns = report.transactions.filter {
            it.amount > 5_000.0 && (it.category.contains("Salary", ignoreCase = true) ||
                it.description.contains("SALARY", ignoreCase = true) ||
                it.description.contains("SAL CR", ignoreCase = true))
        }
        val (salaryLabel, salaryJitter) = if (salaryTxns.size >= 2) {
            val days = salaryTxns.mapNotNull { it.dateIso.substringOrNull(8, 10)?.toIntOrNull() }
            val minD = days.minOrNull() ?: 1
            val maxD = days.maxOrNull() ?: 1
            val jitter = (maxD - minD).coerceAtLeast(0)
            val label = when {
                jitter <= 2 -> "Consistent (Day ${days.average().roundToInt()} +/- ${jitter}d)"
                jitter <= 5 -> "Mild Variance (+/- ${jitter}d)"
                else -> "Irregular Salary Dates (${jitter}d spread)"
            }
            label to jitter
        } else if (salaryTxns.size == 1) {
            "Single Salary Credit Observed" to 0
        } else {
            "Business / Non-Salaried Inflows" to 0
        }

        return CashFlowForensicsResult(
            checkpointAvgBalance = checkpointAvg,
            nonCheckpointMedianBalance = nonCheckpointMedian,
            coreOperatingBalance = coreOperating,
            windowDressingRatio = wdRatio,
            monthEndSpikeDetected = spikeDetected,
            monthEndSpikeCount = spikeCount,
            windowDressingVerdict = wdVerdict,
            monthlyTurnoverCvPct = cvPct,
            peakToTroughRatio = peakToTrough,
            seasonalityVerdict = seasonalityVerdict,
            stressThresholdAmount = stressThreshold,
            lowCushionStressDays = stressDays,
            totalObservedDays = dailySeries.size,
            salaryCadenceLabel = salaryLabel,
            salaryJitterDays = salaryJitter,
            dailyEodSeries = dailySeries
        )
    }

    private fun computeCircularAndBenford(transactions: List<BankTransaction>): CircularAndBenfordResult {
        // 1. Same-Party Circular Round-Tripping (credit >= 25k and debit >= 25k to same normalized party within 1..7 days, <= 2.5% diff)
        val credits = transactions.filter { it.amount >= 25_000.0 && !it.isSelfTransfer && isMeaningfulParty(it.partyName) }
        val debits = transactions.filter { -it.amount >= 25_000.0 && !it.isSelfTransfer && isMeaningfulParty(it.partyName) }

        val usedDebitIndices = mutableSetOf<Int>()
        val roundTrips = mutableListOf<CircularRoundTripPair>()
        for (cr in credits) {
            val crParty = normalizePartyKey(cr.partyName)
            if (crParty.length < 4) continue
            val crEpoch = isoToEpochDays(cr.dateIso)
            for ((idx, dr) in debits.withIndex()) {
                if (idx in usedDebitIndices) continue
                if (normalizePartyKey(dr.partyName) != crParty) continue
                val drEpoch = isoToEpochDays(dr.dateIso)
                val diffDays = abs(drEpoch - crEpoch)
                if (diffDays in 0..7) {
                    val drAbs = -dr.amount
                    val maxAmt = max(cr.amount, drAbs)
                    val variancePct = if (maxAmt > 0.0) abs(cr.amount - drAbs) / maxAmt * 100.0 else 100.0
                    if (variancePct <= 2.5) {
                        usedDebitIndices.add(idx)
                        roundTrips.add(
                            CircularRoundTripPair(
                                counterparty = cr.partyName,
                                creditDate = cr.displayDate,
                                debitDate = dr.displayDate,
                                daysApart = diffDays,
                                creditAmount = cr.amount,
                                debitAmount = drAbs,
                                amountVariancePct = variancePct
                            )
                        )
                        break
                    }
                }
            }
        }

        // 2. Rapid Pass-Through Layering (credit >= 1L followed within 0..2 days by non-self outflows >= 90% of credit)
        val sorted = transactions.sortedWith(compareBy({ it.dateIso }, { it.slNo }))
        val passThroughs = mutableListOf<PassThroughEvent>()
        for (cr in sorted) {
            if (cr.amount < 100_000.0 || cr.isSelfTransfer) continue
            val crEpoch = isoToEpochDays(cr.dateIso)
            val rapidOut = sorted.filter { d ->
                d.amount < 0.0 && !d.isSelfTransfer &&
                    isoToEpochDays(d.dateIso) in crEpoch..(crEpoch + 2)
            }.sumOf { -it.amount }
            val pct = (rapidOut / cr.amount) * 100.0
            if (pct >= 90.0 && passThroughs.none { it.dateIso == cr.dateIso && abs(it.inflowAmount - cr.amount) < 1.0 }) {
                passThroughs.add(
                    PassThroughEvent(
                        dateIso = cr.dateIso,
                        displayDate = cr.displayDate,
                        inflowAmount = cr.amount,
                        rapidOutflowAmount = rapidOut,
                        passThroughPct = pct.coerceAtMost(999.0),
                        sourceNarration = cr.partyName.ifBlank { cr.description.take(40) }
                    )
                )
            }
        }

        // 3. Benford's Law First-Digit Audit (amounts >= 100)
        val counts = IntArray(10)
        var sampleSize = 0
        for (t in transactions) {
            val mag = abs(t.amount)
            if (mag < 100.0) continue
            val d = firstNonZeroDigit(mag)
            if (d in 1..9) {
                counts[d]++
                sampleSize++
            }
        }
        val digits = (1..9).map { d ->
            val expected = log10(1.0 + 1.0 / d.toDouble()) * 100.0
            val obs = if (sampleSize > 0) (counts[d].toDouble() / sampleSize.toDouble()) * 100.0 else 0.0
            BenfordDigitStat(
                digit = d,
                observedCount = counts[d],
                observedPct = obs,
                expectedPct = expected,
                deviationPct = obs - expected
            )
        }
        val mad = if (sampleSize > 0) digits.sumOf { abs(it.deviationPct) } / 9.0 else 0.0
        val verdict = when {
            sampleSize < 25 -> "Sample < 25 txns (Indicative)"
            mad <= 1.2 -> "Close Conformity"
            mad <= 1.8 -> "Acceptable Conformity"
            mad <= 2.4 -> "Marginal Conformity"
            else -> "Non-Conformity (Fabrication Review)"
        }

        return CircularAndBenfordResult(
            roundTripPairs = roundTrips.take(15),
            passThroughEvents = passThroughs.sortedByDescending { it.inflowAmount }.take(12),
            benfordDigits = digits,
            benfordSampleSize = sampleSize,
            benfordMadPct = mad,
            benfordVerdict = verdict
        )
    }

    private fun computeRecurringCommitments(
        report: AnalysisReport,
        intel: CreditIntelligenceSummary
    ): RecurringCommitmentsResult {
        val knownLoanHints = report.loanTrack.map { normalizePartyKey(it.lenderHint) }.toSet()
        val debits = report.transactions.filter {
            it.amount < -500.0 &&
                !it.isSelfTransfer &&
                it.category != "Loan / EMI" &&
                it.category != "Reversal" &&
                !NON_RECURRING_NOISE_REGEX.containsMatchIn(it.description)
        }

        val groups = debits.groupBy { t ->
            val p = normalizePartyKey(t.partyName)
            if (p.length >= 4 && !p.startsWith("COUNTERPARTY") && !p.startsWith("UPI") && !p.startsWith("UNKNOWN")) {
                p
            } else {
                normalizePartyKey(t.description.take(22))
            }
        }.filterKeys { it.length >= 4 }

        val items = mutableListOf<RecurringCommitmentItem>()
        for ((key, txns) in groups) {
            if (knownLoanHints.any { it.isNotBlank() && (key.contains(it) || it.contains(key)) }) continue
            val distinctMonths = txns.map { it.dateIso.take(7) }.distinct().size
            if (distinctMonths < 2) continue

            val amounts = txns.map { -it.amount }
            val medAmt = median(amounts)
            if (medAmt < 1_000.0) continue

            val meanAmt = amounts.average()
            val maxDeviation = amounts.maxOfOrNull { abs(it - meanAmt) / max(1.0, meanAmt) } ?: 1.0
            if (maxDeviation > 0.12) continue

            val days = txns.mapNotNull { it.dateIso.substringOrNull(8, 10)?.toIntOrNull() }
            val daySpread = if (days.size >= 2) (days.max() - days.min()) else 0
            if (daySpread > 6 && !LOAN_LIKE_HINT_REGEX.containsMatchIn(txns.first().description)) continue

            val combinedDesc = txns.joinToString(" ") { "${it.description} ${it.category} ${it.partyName}" }
            val kind = when {
                LOAN_LIKE_HINT_REGEX.containsMatchIn(combinedDesc) ||
                    (daySpread <= 3 && medAmt >= 3_000.0 && !FIXED_OVERHEAD_HINT_REGEX.containsMatchIn(combinedDesc)) ->
                    CommitmentKind.UNDISCLOSED_LOAN_OR_CHIT
                else -> CommitmentKind.FIXED_OPERATING_OVERHEAD
            }
            val displayLabel = txns.first().partyName.takeIf {
                isMeaningfulParty(it)
            } ?: txns.first().description.take(28)

            items.add(
                RecurringCommitmentItem(
                    partyOrLabel = displayLabel,
                    category = txns.first().category,
                    kind = kind,
                    medianAmount = medAmt,
                    occurrences = txns.size,
                    distinctMonths = distinctMonths,
                    avgDayOfMonth = if (days.isNotEmpty()) days.average().roundToInt() else 1,
                    cadenceDescription = "Monthly around Day ${if (days.isNotEmpty()) days.average().roundToInt() else 1} (${distinctMonths}m)"
                )
            )
        }

        val sortedItems = items.sortedByDescending { it.medianAmount }
        val undisclosedLoanMonthly = sortedItems
            .filter { it.kind == CommitmentKind.UNDISCLOSED_LOAN_OR_CHIT }
            .sumOf { it.medianAmount }
        val fixedOpMonthly = sortedItems
            .filter { it.kind == CommitmentKind.FIXED_OPERATING_OVERHEAD }
            .sumOf { it.medianAmount }
        val declaredEmi = intel.avgMonthlyEmiObligation
        val totalCommitted = declaredEmi + undisclosedLoanMonthly + fixedOpMonthly
        val freeCash = intel.avgMonthlyBusinessCredits - totalCommitted

        return RecurringCommitmentsResult(
            items = sortedItems,
            undisclosedLoanLikeMonthly = undisclosedLoanMonthly,
            fixedOperatingMonthly = fixedOpMonthly,
            declaredEmiMonthly = declaredEmi,
            totalCommittedMonthlyBurn = totalCommitted,
            freeDisposableCashMonthly = freeCash
        )
    }

    private fun generatePdQueries(
        report: AnalysisReport,
        intel: CreditIntelligenceSummary,
        deep: DeepUnderwritingSummary,
        cashFlow: CashFlowForensicsResult,
        circularAndBenford: CircularAndBenfordResult,
        commitments: RecurringCommitmentsResult,
        holidayAlerts: List<WeekendHolidayAlert>
    ): List<UnderwriterPdQuery> {
        val queries = mutableListOf<UnderwriterPdQuery>()

        if (cashFlow.windowDressingRatio >= 1.25 || cashFlow.monthEndSpikeDetected) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_wd",
                    priority = if (cashFlow.windowDressingRatio >= 1.45 || cashFlow.monthEndSpikeDetected) PdQueryPriority.HIGH else PdQueryPriority.MEDIUM,
                    category = "ABB Window-Dressing",
                    question = "Explain why checkpoint balances (2nd/10th/20th/End) average ${inr(cashFlow.checkpointAvgBalance)} while core operating median balance is ${inr(cashFlow.coreOperatingBalance)}.",
                    rationale = "Ratio ${String.format(Locale.ROOT, "%.2fx", cashFlow.windowDressingRatio)}; ${cashFlow.monthEndSpikeCount} month-end spike-and-drain pattern(s) observed."
                )
            )
        }

        if (circularAndBenford.roundTripPairs.isNotEmpty()) {
            val top = circularAndBenford.roundTripPairs.first()
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_circular",
                    priority = PdQueryPriority.HIGH,
                    category = "Circular Trading",
                    question = "Clarify the business purpose of ${circularAndBenford.roundTripPairs.size} same-party round-trip pair(s) (e.g., ${top.counterparty}: ${inr(top.creditAmount)} Cr / ${inr(top.debitAmount)} Dr within ${top.daysApart}d) and share GST invoices.",
                    rationale = "Round-tripping inflates bank turnover without genuine underlying trade."
                )
            )
        }

        if (circularAndBenford.passThroughEvents.isNotEmpty()) {
            val top = circularAndBenford.passThroughEvents.first()
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_passthrough",
                    priority = PdQueryPriority.MEDIUM,
                    category = "Rapid Pass-Through",
                    question = "Verify ${circularAndBenford.passThroughEvents.size} high-value rapid pass-through inflow(s) (e.g., ${top.displayDate}: ${inr(top.inflowAmount)} inflow, ${String.format(Locale.ROOT, "%.0f%%", top.passThroughPct)} exited within 48h).",
                    rationale = "Immediate outflow after large credits may indicate accommodation entries or margin-thin brokerage."
                )
            )
        }

        if (commitments.undisclosedLoanLikeMonthly > 0.0) {
            val firstLoan = commitments.items.firstOrNull { it.kind == CommitmentKind.UNDISCLOSED_LOAN_OR_CHIT }
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_undisclosed_emi",
                    priority = PdQueryPriority.HIGH,
                    category = "Undisclosed Liability",
                    question = "Confirm whether recurring monthly debit to ${firstLoan?.partyOrLabel ?: "counterparty"} (${inr(commitments.undisclosedLoanLikeMonthly)}/mo total) is an active loan/chit/BNPL not tagged in bureau.",
                    rationale = "Impacts effective FOIR and net free disposable cash (${inr(commitments.freeDisposableCashMonthly)}/mo)."
                )
            )
        }

        if (deep.bounces.totalBounceCount > 0) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_bounces",
                    priority = PdQueryPriority.HIGH,
                    category = "Bounces & Returns",
                    question = "Obtain borrower explanation and bank NOC/proof of clearance for ${deep.bounces.inwardChequeBounces} cheque bounce(s) and ${deep.bounces.nachEcsBounces} NACH/EMI return(s).",
                    rationale = "Bounce rate is ${String.format(Locale.ROOT, "%.1f%%", deep.bounces.bounceRatePercent)} (${deep.bounces.emiTrackRating})."
                )
            )
        }

        if (deep.channelsAndCash.sec269StAlertCount > 0 || intel.cashDependencyPercent >= 20.0) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_cash",
                    priority = if (deep.channelsAndCash.sec269StAlertCount > 0) PdQueryPriority.HIGH else PdQueryPriority.MEDIUM,
                    category = "Cash & Sec 269ST",
                    question = "Collect cash register / sales daybook supporting ${String.format(Locale.ROOT, "%.1f%%", intel.cashDependencyPercent)} cash deposits (${deep.channelsAndCash.sec269StAlertCount} single cash deposit(s) >= Rs.2L).",
                    rationale = "High cash dependency or single-day receipts >= Rs.2L attract Sec 269ST compliance scrutiny."
                )
            )
        }

        if (deep.concentration.top3CustomerSharePct >= 65.0) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_concentration",
                    priority = PdQueryPriority.MEDIUM,
                    category = "Buyer Concentration",
                    question = "Verify contract continuity and receivable aging for top 3 buyers contributing ${String.format(Locale.ROOT, "%.1f%%", deep.concentration.top3CustomerSharePct)} of customer inflows.",
                    rationale = "High buyer concentration exposes cash flows to single-client disruption."
                )
            )
        }

        if (circularAndBenford.benfordSampleSize >= 25 && circularAndBenford.benfordMadPct >= 2.2) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_benford",
                    priority = PdQueryPriority.MEDIUM,
                    category = "Benford Audit",
                    question = "Request original bank-signed statement or Account Aggregator fetch: Benford first-digit MAD is ${String.format(Locale.ROOT, "%.2f%%", circularAndBenford.benfordMadPct)} (${circularAndBenford.benfordVerdict}).",
                    rationale = "Digit distribution deviates significantly from organic transaction logs."
                )
            )
        }

        if (report.config.facilityType != FacilityType.NONE && report.peakOdUtilizationPct >= 92.0) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_od_util",
                    priority = PdQueryPriority.MEDIUM,
                    category = "OD/CC Over-Utilization",
                    question = "Confirm reason for peak ${report.config.facilityType.code} utilization of ${String.format(Locale.ROOT, "%.1f%%", report.peakOdUtilizationPct)} on ${report.peakOdUtilizationDate} and check stock/debtor statements.",
                    rationale = "Sustained near-100% OD utilization signals tight working-capital liquidity."
                )
            )
        }

        if (holidayAlerts.isNotEmpty()) {
            val first = holidayAlerts.first()
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_holiday_branch",
                    priority = PdQueryPriority.HIGH,
                    category = "Sunday / Holiday Branch Entry",
                    question = "Verify ${holidayAlerts.size} non-electronic branch/cheque transaction(s) >= Rs.25,000 dated on bank holiday/Sunday (e.g., ${first.displayDate} - ${first.reason}: ${inr(first.amount)}).",
                    rationale = "Branch cash/cheque clearing entries on Sundays or national bank holidays indicate potential statement tampering."
                )
            )
        }

        if (queries.isEmpty()) {
            queries.add(
                UnderwriterPdQuery(
                    id = "pd_clean",
                    priority = PdQueryPriority.INFO,
                    category = "Standard PD Check",
                    question = "Standard business profile verification: confirm premises ownership/rent, peak-season working capital cycle, and key supplier credit terms.",
                    rationale = "No acute banking anomalies detected across window-dressing, circular trading, bounces, or Benford audit."
                )
            )
        }

        return queries
    }

    fun buildPdQuerySheetText(
        report: AnalysisReport,
        summary: RankOneUnderwritingSummary
    ): String = buildString {
        appendLine("BSA-YourView | CREDIT OFFICER PD QUERY & VERIFICATION SHEET")
        appendLine("Applicant: ${report.config.applicantId} | ${report.metadata.holderName}")
        appendLine("Bank: ${report.metadata.bankName} (${report.metadata.accountNumber}) | Period: ${report.metadata.statementPeriod}")
        appendLine("Forensic Audit Score: ${summary.forensicReadinessScore}/100 | Window-Dressing: ${summary.cashFlow.windowDressingVerdict}")
        appendLine("Core Operating Balance: ${inr(summary.cashFlow.coreOperatingBalance)} | Undisclosed Monthly Commitments: ${inr(summary.commitments.undisclosedLoanLikeMonthly)}")
        appendLine("------------------------------------------------------------")
        summary.pdQueries.forEachIndexed { idx, q ->
            appendLine("${idx + 1}. [${q.priority.label}] ${q.category}")
            appendLine("   Q: ${q.question}")
            appendLine("   Why: ${q.rationale}")
        }
    }.trim()

    fun buildSanctionNoteText(
        report: AnalysisReport,
        intel: CreditIntelligenceSummary,
        deep: DeepUnderwritingSummary,
        summary: RankOneUnderwritingSummary,
        camProfile: com.example.bsa.model.UnderwriterCamProfile
    ): String {
        val camEval = com.example.bsa.model.UnderwriterCamEvaluator.evaluate(report, intel, deep, camProfile)
        val selectedSeg = intel.primarySegmentEligibility
        val sanctionAmt = if (camProfile.proposedSanctionAmount > 0.0) {
            camProfile.proposedSanctionAmount
        } else {
            selectedSeg.recommendedAmount
        }
        return buildString {
            appendLine("CREDIT APPRAISAL & SANCTION RECOMMENDATION NOTE")
            appendLine("Generated by BSA-YourView (yourview.in) | Offline Institutional Desk")
            appendLine("============================================================")
            appendLine("Applicant ID     : ${report.config.applicantId}")
            appendLine("Borrower Name    : ${report.metadata.holderName} (${intel.borrowerProfile.label})")
            appendLine("Bank & Account   : ${report.metadata.bankName} | A/c ${report.metadata.accountNumber} | IFSC ${report.metadata.ifscCode}")
            appendLine("Product / Scheme : ${report.config.productType.displayName} (${selectedSeg.programName})")
            appendLine("Statement Period : ${report.metadata.statementPeriod} (${report.transactions.size} txns)")
            appendLine()
            appendLine("PROPOSED TERMS & SCORECARD:")
            appendLine("• Decision Status     : ${camProfile.decisionStatus.label}")
            appendLine("• Proposed Sanction   : ${inr(sanctionAmt)} @ ${selectedSeg.benchmarkRatePct}% p.a. (${if (selectedSeg.isRevolvingFacility) "Revolving OD/CC" else "${selectedSeg.benchmarkTenureMonths}m Tenure"})")
            appendLine("• Composite 360 Score : ${camEval.compositeCamScore}/100 (Bank ${intel.creditHealthScore}/100 | Forensic ${summary.forensicReadinessScore}/100)")
            appendLine("• True Monthly BTO    : ${inr(intel.avgMonthlyBusinessCredits)} | Core Operating Bal: ${inr(summary.cashFlow.coreOperatingBalance)}")
            appendLine("• Consolidated FOIR   : ${String.format(Locale.ROOT, "%.1f%%", camEval.consolidatedFoirPct)} (${inr(camEval.consolidatedMonthlyEmi)}/mo EMI)")
            appendLine("• Bureau (${camProfile.bureauName})     : ${camProfile.bureauScore} (30+ DPD: ${camProfile.dpd30PlusCount12m}, 90+ DPD: ${camProfile.dpd90PlusCount})")
            camEval.dscrRatio?.let { appendLine("• DSCR / Current Ratio: ${String.format(Locale.ROOT, "%.2fx", it)} / ${String.format(Locale.ROOT, "%.2fx", camEval.currentRatio ?: 0.0)}") }
            camEval.ltvPercent?.let { appendLine("• Security & LTV      : ${camProfile.collateralType.label} (${inr(camProfile.collateralMarketValue)}) -> ${String.format(Locale.ROOT, "%.1f%%", it)} LTV") }
            appendLine()
            appendLine("KEY DEVIATIONS & COVENANTS:")
            if (camEval.deviations.isEmpty()) {
                appendLine("• Nil Policy Deviations — Standard sanction covenants apply.")
            } else {
                camEval.deviations.forEach { d ->
                    appendLine("• [${d.severity}] ${d.category}: ${d.message}")
                }
            }
            if (summary.pdQueries.isNotEmpty()) {
                appendLine()
                appendLine("PRE-DISBURSEMENT PD CONDITIONS:")
                summary.pdQueries.take(4).forEachIndexed { idx, q ->
                    appendLine("${idx + 1}. [${q.priority.label}] ${q.question}")
                }
            }
            if (camProfile.underwriterRemarks.isNotBlank()) {
                appendLine()
                appendLine("UNDERWRITER REMARKS:")
                appendLine(camProfile.underwriterRemarks.trim())
            }
        }.trim()
    }

    private fun firstNonZeroDigit(value: Double): Int {
        val str = String.format(Locale.ROOT, "%.2f", value)
        for (ch in str) {
            if (ch in '1'..'9') return ch - '0'
        }
        return 0
    }

    private fun isMeaningfulParty(party: String): Boolean {
        val clean = party.trim().uppercase(Locale.ROOT)
        if (clean.length < 3) return false
        return clean != "UNKNOWN" &&
            clean != "UNKNOWN PARTY" &&
            clean != "SELF" &&
            clean != "OWN" &&
            !clean.startsWith("SELF (") &&
            clean != "BANK"
    }

    private fun normalizePartyKey(raw: String): String =
        raw.uppercase(Locale.ROOT)
            .replace(Regex("""[^A-Z0-9]"""), "")
            .take(18)

    private fun isoToEpochDays(iso: String): Int {
        val parts = iso.split("-")
        if (parts.size != 3) return 0
        val y = parts[0].toIntOrNull() ?: return 0
        val m = (parts[1].toIntOrNull() ?: return 0) - 1
        val d = parts[2].toIntOrNull() ?: return 0
        val cal = Calendar.getInstance().apply {
            clear()
            set(y, m, d)
        }
        return (cal.timeInMillis / 86_400_000L).toInt()
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }

    private fun String.substringOrNull(start: Int, end: Int): String? =
        if (length >= end && start >= 0 && start < end) substring(start, end) else null

    private fun inr(v: Double): String {
        val sign = if (v < -0.005) "-" else ""
        return "${sign}Rs.${String.format(Locale.ROOT, "%,.0f", abs(v))}"
    }
}

object CaseComparisonEngine {

    fun compare(baseline: AnalysisReport, target: AnalysisReport): CaseComparisonResult {
        val baseIntel = CreditIntelligenceEngine.evaluate(baseline)
        val targIntel = CreditIntelligenceEngine.evaluate(target)
        val baseRank = RankOneUnderwritingEngine.analyze(baseline, baseIntel)
        val targRank = RankOneUnderwritingEngine.analyze(target, targIntel)

        val scoreDelta = targIntel.creditHealthScore - baseIntel.creditHealthScore

        fun inrMetric(label: String, a: Double, b: Double, higherIsBetter: Boolean?): CaseComparisonMetricDelta {
            val delta = b - a
            val sign = if (delta >= 0) "+" else "-"
            return CaseComparisonMetricDelta(
                label = label,
                baselineDisplay = fmtInr(a),
                targetDisplay = fmtInr(b),
                deltaDisplay = "$sign${fmtInr(abs(delta))}",
                isImprovement = when {
                    higherIsBetter == null || abs(delta) < 1.0 -> null
                    higherIsBetter -> delta > 0
                    else -> delta < 0
                }
            )
        }

        fun pctMetric(label: String, a: Double, b: Double, higherIsBetter: Boolean?): CaseComparisonMetricDelta {
            val delta = b - a
            val sign = if (delta >= 0) "+" else "-"
            return CaseComparisonMetricDelta(
                label = label,
                baselineDisplay = String.format(Locale.ROOT, "%.1f%%", a),
                targetDisplay = String.format(Locale.ROOT, "%.1f%%", b),
                deltaDisplay = "$sign${String.format(Locale.ROOT, "%.1f%%", abs(delta))}",
                isImprovement = when {
                    higherIsBetter == null || abs(delta) < 0.1 -> null
                    higherIsBetter -> delta > 0
                    else -> delta < 0
                }
            )
        }

        fun intMetric(label: String, a: Int, b: Int, higherIsBetter: Boolean?): CaseComparisonMetricDelta {
            val delta = b - a
            val sign = if (delta >= 0) "+" else ""
            return CaseComparisonMetricDelta(
                label = label,
                baselineDisplay = "$a",
                targetDisplay = "$b",
                deltaDisplay = "$sign$delta",
                isImprovement = when {
                    higherIsBetter == null || delta == 0 -> null
                    higherIsBetter -> delta > 0
                    else -> delta < 0
                }
            )
        }

        val metrics = listOf(
            intMetric("Credit Health Score", baseIntel.creditHealthScore, targIntel.creditHealthScore, true),
            intMetric("Forensic Audit Score", baseRank.forensicReadinessScore, targRank.forensicReadinessScore, true),
            inrMetric("Avg Monthly Business Inflow", baseIntel.avgMonthlyBusinessCredits, targIntel.avgMonthlyBusinessCredits, true),
            inrMetric("Checkpoint ABB", baseIntel.avgBankBalanceAbb, targIntel.avgBankBalanceAbb, true),
            inrMetric("Core Operating Median Bal", baseRank.cashFlow.coreOperatingBalance, targRank.cashFlow.coreOperatingBalance, true),
            inrMetric("Monthly EMI Track", baseIntel.avgMonthlyEmiObligation, targIntel.avgMonthlyEmiObligation, false),
            pctMetric("FOIR %", baseIntel.foirPercent, targIntel.foirPercent, false),
            pctMetric("Cash Dependency %", baseIntel.cashDependencyPercent, targIntel.cashDependencyPercent, false),
            intMetric("Bounces & Returns", baseIntel.bounceAndReturnCount, targIntel.bounceAndReturnCount, false),
            intMetric("Fraud / Behav Flags", baseline.flaggedFraudCount, target.flaggedFraudCount, false)
        )

        val summary = when {
            scoreDelta >= 5 -> "Case B (${target.config.applicantId}) scores +$scoreDelta pts higher than Case A (${baseline.config.applicantId})."
            scoreDelta <= -5 -> "Case B (${target.config.applicantId}) scores $scoreDelta pts lower than Case A (${baseline.config.applicantId}); inspect bounces, FOIR, and liquidity."
            else -> "Both cases exhibit comparable Credit Health (${baseIntel.creditHealthScore} vs ${targIntel.creditHealthScore}); compare Core Balance and FOIR deltas."
        }

        return CaseComparisonResult(
            baselineApplicant = "${baseline.config.applicantId} • ${baseline.metadata.holderName}",
            targetApplicant = "${target.config.applicantId} • ${target.metadata.holderName}",
            baselinePeriod = baseline.metadata.statementPeriod,
            targetPeriod = target.metadata.statementPeriod,
            baselineBank = baseline.metadata.bankName,
            targetBank = target.metadata.bankName,
            baselineScore = baseIntel.creditHealthScore,
            targetScore = targIntel.creditHealthScore,
            scoreDelta = scoreDelta,
            metrics = metrics,
            summaryNote = summary
        )
    }

    private fun fmtInr(v: Double): String {
        val sign = if (v < -0.005) "-" else ""
        val a = abs(v)
        return when {
            a >= 1_00_00_000.0 -> "${sign}₹${String.format(Locale.ROOT, "%.2f Cr", a / 1_00_00_000.0)}"
            a >= 1_00_000.0 -> "${sign}₹${String.format(Locale.ROOT, "%.2f L", a / 1_00_000.0)}"
            else -> "${sign}₹${String.format(Locale.ROOT, "%,.0f", a)}"
        }
    }
}

package com.example.bsa.service

import com.example.bsa.engine.ParsedStatementFile
import com.example.bsa.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Interface for optional Cloud AI-assisted layout recovery & narration classification.
 * Implemented in production by [FirebaseSmartAssistProvider] (Firebase AI Logic, zero API keys).
 */
interface OnlineSmartAssistProvider {
    val isAvailable: Boolean
    val statusNotice: String

    suspend fun classifyAmbiguousTransactions(
        holderName: String,
        ambiguousTxns: List<BankTransaction>
    ): SmartClassificationOutcome

    suspend fun recoverStatementLayout(
        fileName: String,
        rawPdfText: String,
        facilityType: FacilityType
    ): SmartLayoutRecoveryResult

    suspend fun analyzeDeepCreditProfile(
        context: DeepCreditPromptContext
    ): DeepAiCreditResult = DeepAiCreditResult(
        statusNote = "Deep Cloud Credit Synthesis unavailable for this provider."
    )
}

/**
 * Minimal HTTP GET abstraction so [OnlineEnrichmentService] performs real network calls in
 * production and remains cleanly testable in local JVM/Robolectric unit tests.
 */
fun interface HttpTextFetcher {
    fun get(url: String): String?
}

object DefaultHttpTextFetcher : HttpTextFetcher {
    override fun get(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 5000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "BSA-YourView/1.0")
            }
            if (conn.responseCode in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

data class OnlineEnrichmentOutcome(
    val metadata: AccountMetadata,
    val transactions: List<BankTransaction>,
    val verifiedHolidaysByIso: Map<String, String>, // yyyy-MM-dd -> Holiday Name
    val summary: OnlineEnrichmentSummary
)

/**
 * Connectivity-Aware Combined Hybrid Online Accuracy Engine for BSA-YourView:
 *   1. Live RBI IFSC Master Resolution (public https://ifsc.razorpay.com/{IFSC}, zero API key):
 *      - Verifies issuing account bank, branch, city, state, MICR & RTGS/NEFT/IMPS/UPI capabilities.
 *      - Resolves up to 40 distinct counterparty IFSCs found in NEFT/RTGS/IMPS narrations.
 *   2. UPI VPA Handle Bank & Merchant Directory Enrichment:
 *      - Maps Indian PSP handles (@okicici, @ybl, @paytm, @sbi, etc.) and extracts verified payee labels.
 *      - Applies extended online merchant, payment gateway, statutory & utility keyword rules.
 *   3. Live Year & State-Aware Indian Bank Holiday Resolution:
 *      - Fetches official India public holidays for statement year(s) and merges state-specific RBI holidays.
 *   4. Cloud Smart Assist (Firebase AI Logic, zero API keys, opt-in when online):
 *      - Recovers non-standard PDF layouts when deterministic parsing yields 0 rows.
 *      - Multi-batch narration refinement (up to 105 ambiguous "Others" rows) & semantic self-transfers.
 *      - Deep Cloud Credit Synthesis (sector inference, cash-flow diagnosis, risk signals & covenants).
 * Always degrades gracefully to 100% offline processing without ever failing the pipeline.
 */
class OnlineEnrichmentService(
    private val httpFetcher: HttpTextFetcher = DefaultHttpTextFetcher,
    private val smartAssistProvider: OnlineSmartAssistProvider = FirebaseSmartAssistProvider()
) {
    private val ifscCache = ConcurrentHashMap<String, IfscVerificationInfo>()
    private val yearlyHolidayCache = ConcurrentHashMap<Int, Map<String, String>>()

    companion object {
        private val IFSC_REGEX = Regex("""\b([A-Z]{4}0[A-Z0-9]{6})\b""")
        private val UPI_VPA_REGEX = Regex("""([A-Za-z0-9._-]{2,40})@([A-Za-z0-9]{2,20})""")

        private val UPI_HANDLE_BANK_MAP: Map<String, String> = mapOf(
            "okicici" to "ICICI Bank",
            "icici" to "ICICI Bank",
            "okhdfcbank" to "HDFC Bank",
            "hdfcbank" to "HDFC Bank",
            "pthdfc" to "HDFC Bank",
            "oksbi" to "State Bank of India",
            "sbi" to "State Bank of India",
            "ptsbi" to "State Bank of India",
            "okaxis" to "Axis Bank",
            "axisbank" to "Axis Bank",
            "axl" to "Axis Bank",
            "ptaxis" to "Axis Bank",
            "apl" to "Axis Bank",
            "ybl" to "Yes Bank",
            "ptyes" to "Yes Bank",
            "yesbank" to "Yes Bank",
            "ibl" to "ICICI Bank",
            "paytm" to "Paytm Payments Bank",
            "kotak" to "Kotak Mahindra Bank",
            "kmbl" to "Kotak Mahindra Bank",
            "indus" to "IndusInd Bank",
            "federal" to "Federal Bank",
            "fbl" to "Federal Bank",
            "idfcfirst" to "IDFC FIRST Bank",
            "idfcbank" to "IDFC FIRST Bank",
            "barodampay" to "Bank of Baroda",
            "bob" to "Bank of Baroda",
            "cnrb" to "Canara Bank",
            "pnb" to "Punjab National Bank",
            "ubi" to "Union Bank of India",
            "aubank" to "AU Small Finance Bank",
            "bandhan" to "Bandhan Bank",
            "rbl" to "RBL Bank",
            "sib" to "South Indian Bank",
            "kvb" to "Karur Vysya Bank",
            "indianbank" to "Indian Bank",
            "cbin" to "Central Bank of India",
            "mahb" to "Bank of Maharashtra",
            "ucobank" to "UCO Bank"
        )

        private data class MerchantRule(
            val keywords: List<String>,
            val category: String,
            val partyName: String
        )

        private val ONLINE_MERCHANT_RULES = listOf(
            MerchantRule(listOf("RAZORPAY", "RZPY", "CASHFREE", "BILLDESK", "PAYU", "CCAVENUE", "BHARATPE", "PINELABS", "PHONEPE MERCHANT", "PAYTM PG"), "Payment Gateway / Settlement", "Digital PG Settlement"),
            MerchantRule(listOf("GSTN", "GOODS AND SERVICES TAX", "CBDT", "INCOME TAX", "CHALLAN", "TIN-NSDL", "EPFO", "ESIC", "MCA21", "PTAX"), "Statutory & Tax Payment", "Govt / Statutory Portal"),
            MerchantRule(listOf("ZERODHA", "GROWW", "UPSTOX", "ANGEL ONE", "ANGELONE", "CDSL", "NSDL", "KFINTECH", "CAMS", "COIN BY ZERODHA", "KUVERA"), "Investment Expense", "Capital Markets / MF"),
            MerchantRule(listOf("ZOMATO", "SWIGGY", "BLINKIT", "ZEPTO", "DOMINOS", "PIZZA HUT", "KFC", "MCDONALD", "STARBUCKS"), "Food", "Food & Quick Commerce"),
            MerchantRule(listOf("AMAZON", "AMZN", "FLIPKART", "MYNTRA", "AJIO", "MEESHO", "NYKAA", "RELIANCE RETAIL", "BIGBASKET", "DMART"), "Household", "E-Commerce / Retail"),
            MerchantRule(listOf("AIRTEL", "JIO", "VODAFONE", "VI ", "BSNL", "BESCOM", "MSEDCL", "TATA POWER", "ADANI ELECTRICITY", "CESC", "TORRENT POWER", "INDANE", "BHARATGAS", "HP GAS"), "Utilities", "Telecom / Power Utility"),
            MerchantRule(listOf("IRCTC", "INDIGO", "MAKEMYTRIP", "MMT", "GOIBIBO", "CLEARTRIP", "REDBUS", "UBER", "OLA CABS", "RAPIDO", "FASTAG", "NHAI"), "Travel", "Travel & Mobility"),
            MerchantRule(listOf("IOCL", "BPCL", "HPCL", "INDIAN OIL", "BHARAT PETROLEUM", "SHELL PETROL", "PETROL PUMP", "NAYARA"), "Fuel", "Fuel & Petroleum"),
            MerchantRule(listOf("APOLLO PHARMACY", "PHARMEASY", "1MG", "TATA 1MG", "NETMEDS", "FORTIS", "MAX HEALTHCARE", "MEDANTA", "HOSPITAL", "DIAGNOSTIC"), "Medical", "Healthcare / Pharmacy"),
            MerchantRule(listOf("AWS", "AMAZON WEB", "GOOGLE CLOUD", "MICROSOFT", "ZOHO", "FRESHWORKS", "META ADS", "GOOGLE ADS", "GODADDY"), "Business SaaS / Cloud", "Cloud & Software Services")
        )

        // State-specific Indian RBI / Negotiable Instruments Act bank holidays (MM-dd -> Name)
        private val STATE_BANK_HOLIDAYS: Map<String, Map<String, String>> = mapOf(
            "MAHARASHTRA" to mapOf(
                "02-19" to "Chhatrapati Shivaji Maharaj Jayanti",
                "05-01" to "Maharashtra Day"
            ),
            "TELANGANA" to mapOf(
                "06-02" to "Telangana Formation Day"
            ),
            "ANDHRA PRADESH" to mapOf(
                "04-05" to "Babu Jagjivan Ram Jayanti"
            ),
            "KARNATAKA" to mapOf(
                "11-01" to "Karnataka Rajyotsava"
            ),
            "TAMIL NADU" to mapOf(
                "01-15" to "Thiruvalluvar Day",
                "04-14" to "Tamil New Year"
            ),
            "GUJARAT" to mapOf(
                "05-01" to "Gujarat Foundation Day",
                "10-31" to "Sardar Vallabhbhai Patel Jayanti"
            ),
            "WEST BENGAL" to mapOf(
                "01-23" to "Netaji Subhas Chandra Bose Jayanti",
                "04-15" to "Bengali New Year (Poila Boishakh)"
            ),
            "KERALA" to mapOf(
                "11-01" to "Kerala Piravi"
            ),
            "BIHAR" to mapOf(
                "03-22" to "Bihar Diwas"
            ),
            "ODISHA" to mapOf(
                "04-01" to "Utkal Divas"
            ),
            "ASSAM" to mapOf(
                "04-14" to "Bohag Bihu"
            )
        )
    }

    /**
     * Invoked only when deterministic PDFBox table parsing extracted zero rows from a non-standard
     * bank statement layout and the device is online with both Online Boost and Cloud Assist enabled.
     */
    suspend fun attemptLayoutRecoveryIfNeeded(
        parsed: ParsedStatementFile,
        rawPdfText: String,
        facilityType: FacilityType,
        isDeviceOnline: Boolean,
        onlineBoostEnabled: Boolean,
        cloudAiAssistEnabled: Boolean,
        onStageUpdate: (String) -> Unit = {}
    ): Pair<ParsedStatementFile, Int> = withContext(Dispatchers.IO) {
        if (parsed.transactions.isNotEmpty() ||
            !isDeviceOnline ||
            !onlineBoostEnabled ||
            !cloudAiAssistEnabled ||
            !smartAssistProvider.isAvailable
        ) {
            return@withContext parsed to 0
        }

        onStageUpdate("Online Hybrid Boost: Recovering non-standard PDF layout (${parsed.fileName})...")
        val recovery = smartAssistProvider.recoverStatementLayout(
            fileName = parsed.fileName,
            rawPdfText = rawPdfText,
            facilityType = facilityType
        )
        if (recovery.transactions.isEmpty()) {
            return@withContext parsed to 0
        }

        val mergedMeta = parsed.metadata.copy(
            bankName = recovery.metadata?.bankName?.takeIf { it.isNotBlank() && !it.contains("Generic", true) }
                ?: parsed.metadata.bankName,
            holderName = recovery.metadata?.holderName?.takeIf { it.isNotBlank() && it != "Account Holder" }
                ?: parsed.metadata.holderName,
            accountNumber = recovery.metadata?.accountNumber?.takeIf { it.isNotBlank() && it != "Not Detected" }
                ?: parsed.metadata.accountNumber,
            ifscCode = recovery.metadata?.ifscCode?.takeIf { it.isNotBlank() && it != "Not Detected" }
                ?: parsed.metadata.ifscCode,
            statementPeriod = recovery.metadata?.statementPeriod?.takeIf { it.isNotBlank() }
                ?: parsed.metadata.statementPeriod
        )
        parsed.copy(metadata = mergedMeta, transactions = recovery.transactions) to recovery.transactions.size
    }

    suspend fun enrichIfOnline(
        isDeviceOnline: Boolean,
        onlineBoostEnabled: Boolean,
        cloudAiAssistEnabled: Boolean,
        metadata: AccountMetadata,
        transactions: List<BankTransaction>,
        recoveredRowsCount: Int = 0,
        strictOfflineSelected: Boolean = false,
        config: ApplicantConfig? = null,
        onStageUpdate: (String) -> Unit = {}
    ): OnlineEnrichmentOutcome = withContext(Dispatchers.IO) {
        if (strictOfflineSelected) {
            return@withContext OnlineEnrichmentOutcome(
                metadata = metadata,
                transactions = transactions,
                verifiedHolidaysByIso = emptyMap(),
                summary = OnlineEnrichmentSummary(
                    usedOnlineBoost = false,
                    modeLabel = "100% Strict Offline Mode (User Selected)",
                    cloudAiStatusNote = "Processed strictly on-device with zero external network calls; switch to Online Hybrid to unlock live RBI IFSC, UPI handle resolution, state bank holidays & Cloud Smart Assist."
                )
            )
        }
        if (!onlineBoostEnabled) {
            return@withContext OnlineEnrichmentOutcome(
                metadata = metadata,
                transactions = transactions,
                verifiedHolidaysByIso = emptyMap(),
                summary = OnlineEnrichmentSummary(
                    usedOnlineBoost = false,
                    modeLabel = "Offline Mode (Online Boost Disabled)",
                    cloudAiStatusNote = "Enable Online Accuracy Boost in Settings to activate RBI IFSC, UPI handle resolution, Bank Holidays & Smart Assist."
                )
            )
        }
        if (!isDeviceOnline) {
            return@withContext OnlineEnrichmentOutcome(
                metadata = metadata,
                transactions = transactions,
                verifiedHolidaysByIso = emptyMap(),
                summary = OnlineEnrichmentSummary(
                    usedOnlineBoost = false,
                    modeLabel = "Offline Fallback (No Active Internet)",
                    cloudAiStatusNote = "Device offline — processed 100% locally with deterministic offline engine."
                )
            )
        }

        // 1. Live RBI IFSC Verification for primary account IFSC
        var updatedMeta = metadata
        val accountIfsc = extractValidIfsc(metadata.ifscCode)
        var verifiedAccountIfsc: IfscVerificationInfo? = null
        if (accountIfsc != null) {
            onStageUpdate("Online Boost: Verifying Account IFSC ($accountIfsc) via RBI master...")
            verifiedAccountIfsc = lookupIfsc(accountIfsc)
            if (verifiedAccountIfsc != null) {
                val shouldUpgradeBank = updatedMeta.bankName.contains("Generic", ignoreCase = true) ||
                    updatedMeta.bankName.contains("Unknown", ignoreCase = true) ||
                    updatedMeta.bankName.equals("Not Detected", ignoreCase = true) ||
                    updatedMeta.bankName.isBlank()
                val upgradedBank = if (shouldUpgradeBank) verifiedAccountIfsc.bank else updatedMeta.bankName
                val enrichedAddress = when {
                    updatedMeta.address.isBlank() || updatedMeta.address.contains("extracted from", ignoreCase = true) ->
                        listOf(verifiedAccountIfsc.branch, verifiedAccountIfsc.city, verifiedAccountIfsc.state)
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                    else -> updatedMeta.address
                }
                updatedMeta = updatedMeta.copy(
                    bankName = upgradedBank,
                    address = enrichedAddress
                )
            }
        }

        // 2. Live Counterparty IFSC Resolution from transaction narrations (up to 40 distinct IFSCs)
        val counterpartyIfscs = transactions
            .mapNotNull { extractValidIfsc(it.description) }
            .filter { it != accountIfsc }
            .distinct()
            .take(40)

        val resolvedCounterparties = mutableMapOf<String, IfscVerificationInfo>()
        if (counterpartyIfscs.isNotEmpty()) {
            onStageUpdate("Online Boost: Resolving ${counterpartyIfscs.size} counterparty IFSC(s) via RBI directory...")
            for (code in counterpartyIfscs) {
                lookupIfsc(code)?.let { resolvedCounterparties[code] = it }
            }
        }

        var ifscEnrichedCount = 0
        var upiHandleResolvedCount = 0
        var merchantEnrichedCount = 0

        var updatedTxns = transactions.map { txn ->
            val cpIfsc = extractValidIfsc(txn.description)
            val cpInfo = cpIfsc?.let { resolvedCounterparties[it] }
            if (cpInfo != null) {
                val cleanBank = shortBankName(cpInfo.bank)
                val needsPartyUpgrade = txn.partyName.isBlank() ||
                    txn.partyName.equals("Others", ignoreCase = true) ||
                    txn.partyName.equals("Counterparty", ignoreCase = true) ||
                    txn.partyName.equals(cpIfsc, ignoreCase = true)
                val needsCatUpgrade = txn.category == "Others"
                if (needsPartyUpgrade || needsCatUpgrade) {
                    ifscEnrichedCount++
                    val loc = cpInfo.city.ifBlank { cpInfo.branch }
                    val newParty = if (needsPartyUpgrade) {
                        if (loc.isNotBlank()) "$cleanBank ($loc)" else cleanBank
                    } else txn.partyName
                    val newCat = if (needsCatUpgrade) {
                        if (txn.amount >= 0) "Transfer from $cleanBank" else "Transfer to $cleanBank"
                    } else txn.category
                    return@map txn.copy(category = newCat, partyName = newParty)
                }
            }

            // 2b. UPI VPA Handle Bank & Counterparty Resolution
            val vpaMatch = UPI_VPA_REGEX.find(txn.description)
            if (vpaMatch != null) {
                val userHandle = vpaMatch.groupValues[1]
                val pspHandle = vpaMatch.groupValues[2].lowercase(Locale.ROOT)
                val bankForHandle = UPI_HANDLE_BANK_MAP[pspHandle]
                val needsParty = txn.partyName.isBlank() ||
                    txn.partyName.equals("Others", ignoreCase = true) ||
                    txn.partyName.equals("Counterparty", ignoreCase = true)
                val needsCat = txn.category == "Others"
                if (bankForHandle != null && (needsParty || needsCat)) {
                    upiHandleResolvedCount++
                    val cleanUser = userHandle.replace(Regex("""[._-]+"""), " ").trim()
                        .split(" ")
                        .filter { it.isNotBlank() }
                        .joinToString(" ") { w ->
                            w.replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.ROOT) else c.toString() }
                        }
                    val shortBank = shortBankName(bankForHandle)
                    val party = if (needsParty) {
                        if (cleanUser.length >= 3 && !cleanUser.all { it.isDigit() }) {
                            "$cleanUser ($shortBank)"
                        } else {
                            "UPI • $shortBank"
                        }
                    } else txn.partyName
                    val cat = if (needsCat) {
                        if (txn.amount >= 0) "Transfer from $shortBank" else "Transfer to $shortBank"
                    } else txn.category
                    return@map txn.copy(category = cat, partyName = party)
                }
            }

            // 2c. Online Merchant / PG / Statutory Keyword Enrichment for remaining "Others"
            val needsEnrich = txn.category == "Others" || txn.partyName.equals("Others", ignoreCase = true)
            if (needsEnrich) {
                val upperDesc = txn.description.uppercase(Locale.ROOT)
                val matchedRule = ONLINE_MERCHANT_RULES.firstOrNull { rule ->
                    rule.keywords.any { kw -> upperDesc.contains(kw) }
                }
                if (matchedRule != null) {
                    merchantEnrichedCount++
                    val newCat = if (txn.category == "Others") matchedRule.category else txn.category
                    val newParty = if (txn.partyName.isBlank() || txn.partyName.equals("Others", ignoreCase = true)) {
                        matchedRule.partyName
                    } else txn.partyName
                    return@map txn.copy(category = newCat, partyName = newParty)
                }
            }

            txn
        }

        // 3. Multi-batch Cloud Smart Assist for remaining ambiguous "Others" narrations (up to 105 rows)
        var aiReclassifiedCount = 0
        var cloudNote = if (!cloudAiAssistEnabled) {
            "Cloud Smart Assist disabled in Settings (RBI IFSC, UPI Handles, Merchants & Holidays active)."
        } else {
            "All transactions matched deterministically or via online directories."
        }

        if (cloudAiAssistEnabled && smartAssistProvider.isAvailable) {
            val ambiguousBatches = updatedTxns.filter { it.category == "Others" }.take(105).chunked(35)
            val allPatches = linkedMapOf<Int, SmartClassificationPatch>()
            val notes = mutableListOf<String>()
            ambiguousBatches.forEachIndexed { batchIdx, batch ->
                onStageUpdate("Online Hybrid Boost: AI narration batch ${batchIdx + 1}/${ambiguousBatches.size} (${batch.size} rows)...")
                val aiOutcome = smartAssistProvider.classifyAmbiguousTransactions(
                    holderName = updatedMeta.holderName,
                    ambiguousTxns = batch
                )
                allPatches.putAll(aiOutcome.patches)
                if (aiOutcome.statusNote.isNotBlank()) notes.add(aiOutcome.statusNote)
            }
            if (notes.isNotEmpty()) {
                cloudNote = if (allPatches.isNotEmpty()) {
                    "Cloud Smart Assist refined ${allPatches.size} ambiguous narration(s) across ${ambiguousBatches.size} batch(es)."
                } else {
                    notes.first()
                }
            }
            if (allPatches.isNotEmpty()) {
                updatedTxns = updatedTxns.map { t ->
                    val patch = allPatches[t.slNo]
                    if (patch != null) {
                        aiReclassifiedCount++
                        t.copy(
                            category = patch.category,
                            partyName = patch.partyName,
                            isSelfTransfer = t.isSelfTransfer || patch.isSelfTransfer
                        )
                    } else t
                }
            }
        }

        // 4. Deep Cloud Credit Risk Synthesis (complex multi-factor online narrative & covenants)
        var deepResult = DeepAiCreditResult()
        if (cloudAiAssistEnabled && smartAssistProvider.isAvailable && updatedTxns.isNotEmpty()) {
            onStageUpdate("Online Hybrid Boost: Running Deep Cloud Credit Risk Synthesis...")
            val deepCtx = buildDeepCreditPromptContext(
                metadata = updatedMeta,
                transactions = updatedTxns,
                config = config
            )
            deepResult = smartAssistProvider.analyzeDeepCreditProfile(deepCtx)
            if (deepResult.cashflowDiagnosis.isNotBlank()) {
                cloudNote = "$cloudNote • ${deepResult.statusNote}"
            }
        }

        // 5. Live Year & State-Aware Indian Bank Holiday Resolution
        val years = updatedTxns.mapNotNull { it.dateIso.take(4).toIntOrNull() }.distinct().sorted()
        val holidayMap = linkedMapOf<String, String>()
        if (years.isNotEmpty()) {
            onStageUpdate("Online Boost: Syncing Indian bank holiday calendar (${years.joinToString(", ")})...")
            for (year in years) {
                holidayMap.putAll(lookupIndianPublicHolidays(year))
                val branchState = verifiedAccountIfsc?.state?.uppercase(Locale.ROOT).orEmpty()
                STATE_BANK_HOLIDAYS[branchState]?.forEach { (mmDd, name) ->
                    holidayMap["$year-$mmDd"] = "$name ($branchState)"
                }
            }
        }

        val totalEnriched = ifscEnrichedCount + upiHandleResolvedCount + merchantEnrichedCount + aiReclassifiedCount
        val anyLiveHit = verifiedAccountIfsc != null ||
            resolvedCounterparties.isNotEmpty() ||
            upiHandleResolvedCount > 0 ||
            merchantEnrichedCount > 0 ||
            holidayMap.isNotEmpty() ||
            aiReclassifiedCount > 0 ||
            recoveredRowsCount > 0 ||
            deepResult.cashflowDiagnosis.isNotBlank()

        val modeLabel = when {
            anyLiveHit && (aiReclassifiedCount > 0 || recoveredRowsCount > 0 || deepResult.cashflowDiagnosis.isNotBlank()) ->
                "Online Hybrid Complex Engine (RBI IFSC + UPI + Holidays + Deep AI)"
            anyLiveHit ->
                "Online Accuracy Boost (RBI IFSC + UPI + Merchants + Holidays)"
            else ->
                "Online Attempted (Fell Back to Offline Engine)"
        }

        OnlineEnrichmentOutcome(
            metadata = updatedMeta,
            transactions = updatedTxns,
            verifiedHolidaysByIso = holidayMap,
            summary = OnlineEnrichmentSummary(
                usedOnlineBoost = anyLiveHit,
                modeLabel = modeLabel,
                accountIfscInfo = verifiedAccountIfsc,
                resolvedCounterpartyIfscCount = resolvedCounterparties.size,
                resolvedUpiHandlesCount = upiHandleResolvedCount,
                merchantKeywordsEnrichedCount = merchantEnrichedCount,
                enrichedTransactionsCount = totalEnriched,
                aiRecoveredRowsCount = recoveredRowsCount,
                aiReclassifiedCount = aiReclassifiedCount,
                verifiedHolidayCount = holidayMap.size,
                verifiedBranchState = verifiedAccountIfsc?.state ?: "",
                cloudAiStatusNote = cloudNote,
                deepSectorClassification = deepResult.industrySector,
                deepCashflowDiagnosis = deepResult.cashflowDiagnosis,
                deepConfidenceLevel = deepResult.confidenceLevel,
                deepRiskSignals = deepResult.riskSignals,
                deepPositiveStrengths = deepResult.positiveStrengths,
                deepRecommendedCovenants = deepResult.recommendedCovenants
            )
        )
    }

    private fun buildDeepCreditPromptContext(
        metadata: AccountMetadata,
        transactions: List<BankTransaction>,
        config: ApplicantConfig?
    ): DeepCreditPromptContext {
        val totalIn = transactions.filter { it.amount > 0 }.sumOf { it.amount }
        val totalOut = transactions.filter { it.amount < 0 }.sumOf { -it.amount }
        val selfCr = transactions.filter { it.amount > 0 && it.isSelfTransfer }.sumOf { it.amount }
        val avgBal = if (transactions.isNotEmpty()) transactions.map { it.balance }.average() else 0.0
        val bounceCount = transactions.count {
            it.category == "Reversal" ||
                it.description.contains("BOUNCE", true) ||
                it.description.contains("CHQ RET", true) ||
                it.description.contains("ECS RET", true) ||
                it.description.contains("NACH RET", true)
        }
        val monthlyLines = transactions
            .filter { it.dateIso.length >= 7 }
            .groupBy { it.dateIso.substring(0, 7) }
            .toSortedMap()
            .entries
            .map { (ym, list) ->
                val cr = list.filter { it.amount > 0 }.sumOf { it.amount }
                val dr = list.filter { it.amount < 0 }.sumOf { -it.amount }
                val endBal = list.lastOrNull()?.balance ?: 0.0
                "$ym: Credits=INR ${"%.0f".format(cr)} | Debits=INR ${"%.0f".format(dr)} | Closing=INR ${"%.0f".format(endBal)} (${list.size} txns)"
            }
        val topCounterpartyLines = transactions
            .filter { !it.isSelfTransfer }
            .groupBy { it.partyName.ifBlank { it.category } }
            .entries
            .sortedByDescending { (_, list) -> list.sumOf { kotlin.math.abs(it.amount) } }
            .take(10)
            .map { (name, list) ->
                val cr = list.filter { it.amount > 0 }.sumOf { it.amount }
                val dr = list.filter { it.amount < 0 }.sumOf { -it.amount }
                "$name: ${list.size} txns | Cr INR ${"%.0f".format(cr)} | Dr INR ${"%.0f".format(dr)}"
            }
        val loanTrackLines = transactions
            .filter { it.amount < 0 && (it.category == "Loan" || it.category == "Home Loan") }
            .groupBy { it.partyName.ifBlank { it.description.take(24) } }
            .entries
            .take(8)
            .map { (lender, list) ->
                val avgAmt = list.sumOf { -it.amount } / list.size.coerceAtLeast(1)
                "$lender: ${list.size} EMI(s), avg INR ${"%.0f".format(avgAmt)}"
            }
        val flaggedLines = buildList {
            if (bounceCount > 0) add("Cheque/NACH/ECS return or bounce entries detected: $bounceCount")
            val ccSpend = transactions.filter { it.category == "Credit Card Payment" }.sumOf { -it.amount }
            if (ccSpend > 0) add("Credit card repayments observed: INR ${"%.0f".format(ccSpend)}")
            val odInt = transactions.filter { it.category == "OD Interest / Servicing" }.sumOf { -it.amount }
            if (odInt > 0) add("OD/CC monthly interest servicing: INR ${"%.0f".format(odInt)}")
        }

        return DeepCreditPromptContext(
            holderName = metadata.holderName,
            bankName = metadata.bankName,
            productType = config?.productType?.displayName ?: "Multi-Segment Underwriting",
            facilityType = config?.facilityType?.label ?: "Savings / Current",
            statementPeriod = metadata.statementPeriod,
            transactionCount = transactions.size,
            totalInflow = totalIn,
            totalOutflow = totalOut,
            internalSelfCredits = selfCr,
            averageBalance = avgBal,
            bounceCount = bounceCount,
            monthlyLines = monthlyLines,
            topCounterpartyLines = topCounterpartyLines,
            flaggedIndicatorLines = flaggedLines,
            loanTrackLines = loanTrackLines
        )
    }

    fun lookupIfsc(ifscCode: String): IfscVerificationInfo? {
        val clean = ifscCode.trim().uppercase(Locale.ROOT)
        if (!IFSC_REGEX.matches(clean)) return null
        ifscCache[clean]?.let { return it }

        val raw = httpFetcher.get("https://ifsc.razorpay.com/$clean") ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val info = IfscVerificationInfo(
                ifsc = obj.optString("IFSC", clean),
                bank = obj.optString("BANK", "").trim(),
                branch = obj.optString("BRANCH", "").trim(),
                city = obj.optString("CITY", "").trim(),
                state = obj.optString("STATE", "").trim(),
                micr = obj.optString("MICR", "").trim(),
                rtgs = obj.optBoolean("RTGS", true),
                neft = obj.optBoolean("NEFT", true),
                imps = obj.optBoolean("IMPS", true),
                upi = obj.optBoolean("UPI", true)
            )
            if (info.bank.isNotBlank()) {
                ifscCache[clean] = info
                info
            } else null
        }.getOrNull()
    }

    fun lookupIndianPublicHolidays(year: Int): Map<String, String> {
        yearlyHolidayCache[year]?.let { return it }
        val raw = httpFetcher.get("https://date.nager.at/api/v3/PublicHolidays/$year/IN") ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = linkedMapOf<String, String>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val date = obj.optString("date", "").trim()
                val name = obj.optString("localName", obj.optString("name", "Public Holiday")).trim()
                if (date.length == 10 && name.isNotBlank()) {
                    map[date] = name
                }
            }
            if (map.isNotEmpty()) {
                yearlyHolidayCache[year] = map
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun extractValidIfsc(text: String): String? {
        if (text.isBlank()) return null
        return IFSC_REGEX.find(text.uppercase(Locale.ROOT))?.groupValues?.getOrNull(1)
    }

    private fun shortBankName(officialBank: String): String {
        return com.example.bsa.engine.IndianBankRegistry.normalizeBankName(officialBank)
    }
}

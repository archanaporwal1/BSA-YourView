package com.example.bsa.engine

import com.example.bsa.model.AnalysisReport
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow

data class AmortizationScheduleRow(
    val monthNumber: Int,
    val openingPrincipal: Double,
    val emiPaid: Double,
    val principalComponent: Double,
    val interestComponent: Double,
    val extraPrepayment: Double,
    val closingPrincipal: Double
)

data class AmortizationSummary(
    val principal: Double,
    val annualRatePct: Double,
    val tenureMonths: Int,
    val baseMonthlyEmi: Double,
    val baseTotalInterest: Double,
    val baseTotalPayment: Double,
    val acceleratedMonths: Int,
    val acceleratedTotalInterest: Double,
    val interestSaved: Double,
    val monthsSaved: Int,
    val schedulePreview: List<AmortizationScheduleRow>
)

data class BalanceTransferResult(
    val currentMonthlyEmi: Double,
    val newBaseMonthlyEmi: Double,
    val newCombinedMonthlyEmi: Double,
    val monthlyEmiSavingsBase: Double,
    val oldRemainingInterest: Double,
    val newBaseInterest: Double,
    val processingFeeAmount: Double,
    val netInterestSavingsAfterFee: Double,
    val breakEvenMonths: Int,
    val recommendation: String
)

data class OdInterestResult(
    val sanctionedLimit: Double,
    val avgUtilizedAmount: Double,
    val utilizationPct: Double,
    val unutilizedLimit: Double,
    val annualRatePct: Double,
    val billingDays: Int,
    val overlimitAmount: Double,
    val penalOverlimitRatePct: Double,
    val commitmentFeePct: Double,
    val dailyRegularInterest: Double,
    val periodRegularInterest: Double,
    val periodOverlimitPenalInterest: Double,
    val periodCommitmentFee: Double,
    val totalPeriodOdCharge: Double,
    val annualizedOdCost: Double,
    val effectiveAnnualCostPct: Double,
    val compareTermTenureMonths: Int,
    val equivalentTermEmiOnSanctioned: Double,
    val equivalentTermEmiOnUtilized: Double,
    val monthlyCashOutflowSavingsVsSanctionedEmi: Double
)

data class WorkingCapitalMpbfResult(
    val annualTurnover: Double,
    val nayakGrossWorkingCapital: Double,      // 25% of projected turnover
    val nayakMinimumMargin: Double,            // 5% of projected turnover
    val nayakEligibleBankLimit: Double,        // 20% of projected turnover
    val totalCurrentAssets: Double,
    val nonBankCurrentLiabilities: Double,
    val workingCapitalGap: Double,             // CA - Non-bank CL
    val tandonMethod2MaxLimit: Double,         // 0.75 * CA - Non-bank CL
    val currentRatio: Double,
    val recommendedLimit: Double
)

data class GstinValidationResult(
    val input: String,
    val isValidFormat: Boolean,
    val isChecksumValid: Boolean,
    val stateCode: String,
    val stateName: String,
    val embeddedPan: String,
    val panEntityType: String,
    val message: String
)

data class PanValidationResult(
    val input: String,
    val isValid: Boolean,
    val holderTypeCode: String,
    val holderTypeName: String,
    val message: String
)

data class IfscValidationResult(
    val input: String,
    val isValid: Boolean,
    val bankPrefix: String,
    val resolvedBankName: String,
    val branchCode: String,
    val message: String
)

data class GstCalculationResult(
    val inputAmount: Double,
    val gstRatePct: Double,
    val isInclusive: Boolean,
    val taxableValue: Double,
    val cgstAmount: Double,
    val sgstAmount: Double,
    val igstAmount: Double,
    val totalInvoiceAmount: Double
)

data class ReportIdentifiersFootprint(
    val detectedGstins: List<GstinValidationResult>,
    val detectedPans: List<PanValidationResult>,
    val detectedIfscs: List<IfscValidationResult>,
    val uniqueUpiHandles: List<String>
)

/**
 * 100% Offline Financial, Credit Appraisal, GST & Indian KYC Utility Engine.
 * Eliminates reliance on external EMI, Balance Transfer, Working Capital, GST, or Validator apps.
 */
object FinancialToolkitEngine {

    private val GSTIN_CHARSET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private val GSTIN_REGEX = Regex("""\b([0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z])\b""")
    private val PAN_REGEX = Regex("""\b([A-Z]{5}[0-9]{4}[A-Z])\b""")
    private val IFSC_REGEX = Regex("""\b([A-Z]{4}0[A-Z0-9]{6})\b""")
    private val UPI_HANDLE_REGEX = Regex("""[A-Za-z0-9._-]+@[A-Za-z0-9]+""")

    private val STATE_CODES = mapOf(
        "01" to "Jammu & Kashmir",
        "02" to "Himachal Pradesh",
        "03" to "Punjab",
        "04" to "Chandigarh",
        "05" to "Uttarakhand",
        "06" to "Haryana",
        "07" to "Delhi",
        "08" to "Rajasthan",
        "09" to "Uttar Pradesh",
        "10" to "Bihar",
        "11" to "Sikkim",
        "12" to "Arunachal Pradesh",
        "13" to "Nagaland",
        "14" to "Manipur",
        "15" to "Mizoram",
        "16" to "Tripura",
        "17" to "Meghalaya",
        "18" to "Assam",
        "19" to "West Bengal",
        "20" to "Jharkhand",
        "21" to "Odisha",
        "22" to "Chhattisgarh",
        "23" to "Madhya Pradesh",
        "24" to "Gujarat",
        "26" to "Dadra & Nagar Haveli and Daman & Diu",
        "27" to "Maharashtra",
        "29" to "Karnataka",
        "30" to "Goa",
        "31" to "Lakshadweep",
        "32" to "Kerala",
        "33" to "Tamil Nadu",
        "34" to "Puducherry",
        "35" to "Andaman & Nicobar Islands",
        "36" to "Telangana",
        "37" to "Andhra Pradesh",
        "38" to "Ladakh",
        "97" to "Other Territory"
    )

    private val PAN_ENTITY_TYPES = mapOf(
        'P' to "Individual / Proprietor",
        'C' to "Company (Pvt Ltd / Ltd)",
        'H' to "Hindu Undivided Family (HUF)",
        'F' to "Partnership Firm / LLP",
        'A' to "Association of Persons (AOP)",
        'T' to "Trust",
        'B' to "Body of Individuals (BOI)",
        'L' to "Local Authority",
        'J' to "Artificial Juridical Person",
        'G' to "Government"
    )

    fun computeAmortization(
        principal: Double,
        annualRatePct: Double,
        tenureMonths: Int,
        extraMonthlyPrepayment: Double = 0.0,
        annualLumpSumPrepayment: Double = 0.0
    ): AmortizationSummary {
        val safeP = principal.coerceAtLeast(0.0)
        val safeRate = annualRatePct.coerceIn(0.0, 60.0)
        val safeTenure = tenureMonths.coerceIn(1, 480)
        val monthlyRate = (safeRate / 12.0) / 100.0
        val baseEmi = CreditIntelligenceEngine.calculateMonthlyEmi(safeP, safeRate, safeTenure)
        val baseTotalPayment = baseEmi * safeTenure
        val baseTotalInterest = (baseTotalPayment - safeP).coerceAtLeast(0.0)

        var balance = safeP
        var totalInterestAcc = 0.0
        var month = 0
        val rows = mutableListOf<AmortizationScheduleRow>()

        while (balance > 0.5 && month < safeTenure) {
            month++
            val opening = balance
            val interest = opening * monthlyRate
            val scheduledPrincipal = (baseEmi - interest).coerceAtLeast(0.0)
            val actualScheduledPrincipal = scheduledPrincipal.coerceAtMost(opening)
            val regularPaid = actualScheduledPrincipal + interest
            var remainingAfterEmi = (opening - actualScheduledPrincipal).coerceAtLeast(0.0)

            val annualExtra = if (annualLumpSumPrepayment > 0.0 && month % 12 == 0) annualLumpSumPrepayment else 0.0
            val desiredExtra = (extraMonthlyPrepayment.coerceAtLeast(0.0) + annualExtra)
            val actualExtra = desiredExtra.coerceAtMost(remainingAfterEmi)
            remainingAfterEmi = (remainingAfterEmi - actualExtra).coerceAtLeast(0.0)

            totalInterestAcc += interest
            balance = remainingAfterEmi

            if (rows.size < 120) {
                rows.add(
                    AmortizationScheduleRow(
                        monthNumber = month,
                        openingPrincipal = opening,
                        emiPaid = regularPaid,
                        principalComponent = actualScheduledPrincipal,
                        interestComponent = interest,
                        extraPrepayment = actualExtra,
                        closingPrincipal = balance
                    )
                )
            }
        }

        val monthsSaved = (safeTenure - month).coerceAtLeast(0)
        val interestSaved = (baseTotalInterest - totalInterestAcc).coerceAtLeast(0.0)

        return AmortizationSummary(
            principal = safeP,
            annualRatePct = safeRate,
            tenureMonths = safeTenure,
            baseMonthlyEmi = baseEmi,
            baseTotalInterest = baseTotalInterest,
            baseTotalPayment = baseTotalPayment,
            acceleratedMonths = month,
            acceleratedTotalInterest = totalInterestAcc,
            interestSaved = interestSaved,
            monthsSaved = monthsSaved,
            schedulePreview = rows
        )
    }

    fun buildAmortizationScheduleText(summary: AmortizationSummary): String = buildString {
        appendLine("BSA-YourView | LOAN AMORTIZATION & PREPAYMENT SCHEDULE")
        appendLine("Principal: Rs.${fmt(summary.principal)} | Rate: ${summary.annualRatePct}% p.a. | Tenure: ${summary.tenureMonths}m")
        appendLine("Base Monthly EMI: Rs.${fmt(summary.baseMonthlyEmi)} | Base Interest: Rs.${fmt(summary.baseTotalInterest)}")
        if (summary.interestSaved > 1.0) {
            appendLine("With Prepayment -> Tenure: ${summary.acceleratedMonths}m (${summary.monthsSaved}m saved) | Interest Saved: Rs.${fmt(summary.interestSaved)}")
        }
        appendLine("------------------------------------------------------------")
        appendLine("Mo | Opening | EMI | Principal | Interest | Prepay | Closing")
        summary.schedulePreview.take(36).forEach { r ->
            appendLine(
                "${r.monthNumber} | ${fmt(r.openingPrincipal)} | ${fmt(r.emiPaid)} | ${fmt(r.principalComponent)} | ${fmt(r.interestComponent)} | ${fmt(r.extraPrepayment)} | ${fmt(r.closingPrincipal)}"
            )
        }
    }.trim()

    fun analyzeBalanceTransfer(
        outstandingPrincipal: Double,
        currentRatePct: Double,
        remainingMonths: Int,
        newRatePct: Double,
        topUpAmount: Double = 0.0,
        processingFeePct: Double = 0.5
    ): BalanceTransferResult {
        val safePrincipal = outstandingPrincipal.coerceAtLeast(0.0)
        val safeMonths = remainingMonths.coerceIn(1, 480)
        val safeTopUp = topUpAmount.coerceAtLeast(0.0)

        val oldEmi = CreditIntelligenceEngine.calculateMonthlyEmi(safePrincipal, currentRatePct, safeMonths)
        val newBaseEmi = CreditIntelligenceEngine.calculateMonthlyEmi(safePrincipal, newRatePct, safeMonths)
        val newCombinedEmi = CreditIntelligenceEngine.calculateMonthlyEmi(safePrincipal + safeTopUp, newRatePct, safeMonths)

        val oldInterest = (oldEmi * safeMonths - safePrincipal).coerceAtLeast(0.0)
        val newBaseInterest = (newBaseEmi * safeMonths - safePrincipal).coerceAtLeast(0.0)
        val feeAmt = (safePrincipal + safeTopUp) * (processingFeePct.coerceIn(0.0, 5.0) / 100.0)
        val netSavings = oldInterest - newBaseInterest - feeAmt
        val monthlySavings = oldEmi - newBaseEmi
        val breakEven = if (monthlySavings > 1.0 && feeAmt > 0.0) ceil(feeAmt / monthlySavings).toInt() else 0

        val rec = when {
            netSavings > 25_000.0 && monthlySavings > 0.0 -> "Recommended BT: Saves Rs.${fmt(netSavings)} net over ${safeMonths}m"
            netSavings > 0.0 && monthlySavings > 0.0 -> "Marginal BT Benefit: Check foreclosure charges before switching"
            else -> "Not Viable: Switching cost exceeds rate arbitrage"
        }

        return BalanceTransferResult(
            currentMonthlyEmi = oldEmi,
            newBaseMonthlyEmi = newBaseEmi,
            newCombinedMonthlyEmi = newCombinedEmi,
            monthlyEmiSavingsBase = monthlySavings,
            oldRemainingInterest = oldInterest,
            newBaseInterest = newBaseInterest,
            processingFeeAmount = feeAmt,
            netInterestSavingsAfterFee = netSavings,
            breakEvenMonths = breakEven,
            recommendation = rec
        )
    }

    /**
     * Computes Indian banking Overdraft / Cash Credit (OD/CC) daily-product interest,
     * penal overlimit charges, unutilized commitment fees, effective annualized cost,
     * and side-by-side monthly cashflow comparison against a standard Term Loan EMI.
     */
    fun computeOdInterest(
        sanctionedLimit: Double,
        avgUtilizedAmount: Double,
        annualRatePct: Double,
        billingDays: Int = 30,
        overlimitAmount: Double = 0.0,
        penalOverlimitRatePct: Double = 2.0,
        commitmentFeePct: Double = 0.0,
        compareTermTenureMonths: Int = 36
    ): OdInterestResult {
        val safeLimit = sanctionedLimit.coerceAtLeast(0.0)
        val safeUtilized = avgUtilizedAmount.coerceAtLeast(0.0)
        val safeRate = annualRatePct.coerceIn(0.0, 60.0)
        val safeDays = billingDays.coerceIn(1, 366)
        val safeOverlimit = overlimitAmount.coerceAtLeast(0.0)
        val safePenalRate = penalOverlimitRatePct.coerceIn(0.0, 24.0)
        val safeCommitPct = commitmentFeePct.coerceIn(0.0, 10.0)
        val safeCompareTenure = compareTermTenureMonths.coerceIn(6, 360)

        val utilizationPct = if (safeLimit > 0.0) ((safeUtilized / safeLimit) * 100.0).coerceAtLeast(0.0) else 0.0
        val unutilized = (safeLimit - safeUtilized).coerceAtLeast(0.0)

        // Indian banks compute OD/CC interest on daily closing debit balances on a 365-day basis
        val dailyRegular = safeUtilized * (safeRate / 100.0) / 365.0
        val periodRegular = dailyRegular * safeDays
        val periodOverlimit = safeOverlimit * ((safeRate + safePenalRate) / 100.0 / 365.0) * safeDays
        val periodCommitment = unutilized * (safeCommitPct / 100.0 / 365.0) * safeDays
        val totalPeriodCharge = periodRegular + periodOverlimit + periodCommitment
        val annualizedCost = totalPeriodCharge * (365.0 / safeDays.toDouble())
        val effectiveRatePct = if (safeUtilized > 0.0) (annualizedCost / safeUtilized) * 100.0 else 0.0

        val emiOnSanctioned = CreditIntelligenceEngine.calculateMonthlyEmi(safeLimit, safeRate, safeCompareTenure)
        val emiOnUtilized = CreditIntelligenceEngine.calculateMonthlyEmi(safeUtilized, safeRate, safeCompareTenure)
        val outflowSavings = emiOnSanctioned - totalPeriodCharge

        return OdInterestResult(
            sanctionedLimit = safeLimit,
            avgUtilizedAmount = safeUtilized,
            utilizationPct = utilizationPct,
            unutilizedLimit = unutilized,
            annualRatePct = safeRate,
            billingDays = safeDays,
            overlimitAmount = safeOverlimit,
            penalOverlimitRatePct = safePenalRate,
            commitmentFeePct = safeCommitPct,
            dailyRegularInterest = dailyRegular,
            periodRegularInterest = periodRegular,
            periodOverlimitPenalInterest = periodOverlimit,
            periodCommitmentFee = periodCommitment,
            totalPeriodOdCharge = totalPeriodCharge,
            annualizedOdCost = annualizedCost,
            effectiveAnnualCostPct = effectiveRatePct,
            compareTermTenureMonths = safeCompareTenure,
            equivalentTermEmiOnSanctioned = emiOnSanctioned,
            equivalentTermEmiOnUtilized = emiOnUtilized,
            monthlyCashOutflowSavingsVsSanctionedEmi = outflowSavings
        )
    }

    fun buildOdInterestSummaryText(res: OdInterestResult): String = buildString {
        appendLine("BSA-YourView | OD / CC INTEREST & EMI COMPARISON")
        appendLine("Sanctioned OD Limit : Rs.${fmt(res.sanctionedLimit)}")
        appendLine("Avg Daily Utilized  : Rs.${fmt(res.avgUtilizedAmount)} (${String.format(Locale.ROOT, "%.1f%%", res.utilizationPct)} util)")
        appendLine("Interest Rate       : ${String.format(Locale.ROOT, "%.2f%%", res.annualRatePct)} p.a. (${res.billingDays}-day billing cycle)")
        appendLine("------------------------------------------------------------")
        appendLine("Daily OD Interest   : Rs.${fmt(res.dailyRegularInterest)} / day")
        appendLine("Period OD Interest  : Rs.${fmt(res.periodRegularInterest)}")
        if (res.periodOverlimitPenalInterest > 0.0) {
            appendLine("Overlimit Penal Int : Rs.${fmt(res.periodOverlimitPenalInterest)} (Excess Rs.${fmt(res.overlimitAmount)})")
        }
        if (res.periodCommitmentFee > 0.0) {
            appendLine("Unutilized Fee      : Rs.${fmt(res.periodCommitmentFee)}")
        }
        appendLine("Total Period OD Cost: Rs.${fmt(res.totalPeriodOdCharge)} (Annualized: Rs.${fmt(res.annualizedOdCost)})")
        appendLine("Equiv. ${res.compareTermTenureMonths}m Term EMI (Full Limit): Rs.${fmt(res.equivalentTermEmiOnSanctioned)}/mo")
        appendLine("Equiv. ${res.compareTermTenureMonths}m Term EMI (Utilized)  : Rs.${fmt(res.equivalentTermEmiOnUtilized)}/mo")
    }.trim()

    fun computeWorkingCapitalMpbf(
        annualTurnover: Double,
        inventoryStock: Double,
        receivablesDebtors: Double,
        otherCurrentAssets: Double,
        tradeCreditors: Double,
        otherCurrentLiabilities: Double
    ): WorkingCapitalMpbfResult {
        val safeTurnover = annualTurnover.coerceAtLeast(0.0)
        val nayakGross = safeTurnover * 0.25
        val nayakMargin = safeTurnover * 0.05
        val nayakLimit = safeTurnover * 0.20

        val totalCa = (inventoryStock + receivablesDebtors + otherCurrentAssets).coerceAtLeast(0.0)
        val nonBankCl = (tradeCreditors + otherCurrentLiabilities).coerceAtLeast(0.0)
        val wcGap = (totalCa - nonBankCl).coerceAtLeast(0.0)
        val tandon2 = ((0.75 * totalCa) - nonBankCl).coerceAtLeast(0.0)
        val currentRatio = if (nonBankCl > 0.0) totalCa / nonBankCl else 0.0

        val recommended = when {
            totalCa > 0.0 && safeTurnover > 0.0 -> minOf(nayakLimit, tandon2).coerceAtLeast(0.0)
            safeTurnover > 0.0 -> nayakLimit
            else -> tandon2
        }

        return WorkingCapitalMpbfResult(
            annualTurnover = safeTurnover,
            nayakGrossWorkingCapital = nayakGross,
            nayakMinimumMargin = nayakMargin,
            nayakEligibleBankLimit = nayakLimit,
            totalCurrentAssets = totalCa,
            nonBankCurrentLiabilities = nonBankCl,
            workingCapitalGap = wcGap,
            tandonMethod2MaxLimit = tandon2,
            currentRatio = currentRatio,
            recommendedLimit = recommended
        )
    }

    fun validateGstin(raw: String): GstinValidationResult {
        val clean = raw.trim().uppercase(Locale.ROOT)
        val isFormatOk = GSTIN_REGEX.matches(clean)
        if (!isFormatOk) {
            return GstinValidationResult(
                input = clean,
                isValidFormat = false,
                isChecksumValid = false,
                stateCode = clean.take(2),
                stateName = STATE_CODES[clean.take(2)] ?: "Unknown State",
                embeddedPan = if (clean.length >= 12) clean.substring(2, 12) else "",
                panEntityType = "Invalid",
                message = "Expected 15-character GSTIN (e.g., 27AABCU9603R1ZM)."
            )
        }
        val stateCode = clean.substring(0, 2)
        val stateName = STATE_CODES[stateCode] ?: "Invalid State Code ($stateCode)"
        val pan = clean.substring(2, 12)
        val panType = PAN_ENTITY_TYPES[pan[3]] ?: "Other Entity"
        val checksumOk = verifyGstinCheckDigit(clean)
        val msg = when {
            stateCode !in STATE_CODES -> "Valid structure, but state code '$stateCode' is unmapped."
            checksumOk -> "Valid GSTIN ($stateName • $panType • Checksum Verified)"
            else -> "15-char GSTIN format matched ($stateName), but check digit '${clean[14]}' failed Mod-36 verification."
        }
        return GstinValidationResult(
            input = clean,
            isValidFormat = true,
            isChecksumValid = checksumOk,
            stateCode = stateCode,
            stateName = stateName,
            embeddedPan = pan,
            panEntityType = panType,
            message = msg
        )
    }

    private fun verifyGstinCheckDigit(gstin15: String): Boolean {
        if (gstin15.length != 15) return false
        var sum = 0
        for (i in 0 until 14) {
            val codePoint = GSTIN_CHARSET.indexOf(gstin15[i])
            if (codePoint < 0) return false
            val factor = if (i % 2 == 0) 1 else 2
            val product = codePoint * factor
            val addend = (product / 36) + (product % 36)
            sum += addend
        }
        val checkIndex = (36 - (sum % 36)) % 36
        return GSTIN_CHARSET[checkIndex] == gstin15[14]
    }

    fun validatePan(raw: String): PanValidationResult {
        val clean = raw.trim().uppercase(Locale.ROOT)
        val ok = PAN_REGEX.matches(clean)
        if (!ok) {
            return PanValidationResult(
                input = clean,
                isValid = false,
                holderTypeCode = "",
                holderTypeName = "Invalid",
                message = "Expected 10-character PAN (AAAAA9999A)."
            )
        }
        val codeChar = clean[3]
        val typeName = PAN_ENTITY_TYPES[codeChar] ?: "Unrecognized Entity Code ($codeChar)"
        return PanValidationResult(
            input = clean,
            isValid = codeChar in PAN_ENTITY_TYPES,
            holderTypeCode = codeChar.toString(),
            holderTypeName = typeName,
            message = if (codeChar in PAN_ENTITY_TYPES) "Valid PAN • Constitution: $typeName" else "Format valid, unknown 4th-char entity '$codeChar'."
        )
    }

    fun validateIfsc(raw: String): IfscValidationResult {
        val clean = raw.trim().uppercase(Locale.ROOT)
        if (!IFSC_REGEX.matches(clean)) {
            return IfscValidationResult(
                input = clean,
                isValid = false,
                bankPrefix = clean.take(4),
                resolvedBankName = "Invalid",
                branchCode = "",
                message = "Expected 11-character RBI IFSC (e.g., HDFC0000123)."
            )
        }
        val bankName = IndianBankRegistry.normalizeBankName(clean)
        val branch = clean.substring(5)
        return IfscValidationResult(
            input = clean,
            isValid = true,
            bankPrefix = clean.substring(0, 4),
            resolvedBankName = bankName,
            branchCode = branch,
            message = "Valid IFSC • Bank: $bankName • Branch Code: $branch"
        )
    }

    fun computeGstBreakdown(
        amount: Double,
        gstRatePct: Double,
        isInclusive: Boolean
    ): GstCalculationResult {
        val safeAmt = amount.coerceAtLeast(0.0)
        val rate = gstRatePct.coerceIn(0.0, 40.0)
        val taxable: Double
        val total: Double
        if (isInclusive) {
            total = safeAmt
            taxable = safeAmt / (1.0 + rate / 100.0)
        } else {
            taxable = safeAmt
            total = safeAmt * (1.0 + rate / 100.0)
        }
        val igst = (total - taxable).coerceAtLeast(0.0)
        return GstCalculationResult(
            inputAmount = safeAmt,
            gstRatePct = rate,
            isInclusive = isInclusive,
            taxableValue = taxable,
            cgstAmount = igst / 2.0,
            sgstAmount = igst / 2.0,
            igstAmount = igst,
            totalInvoiceAmount = total
        )
    }

    fun scanReportIdentifiers(report: AnalysisReport): ReportIdentifiersFootprint {
        val corpus = buildString {
            append(report.metadata.ifscCode).append(' ')
            append(report.metadata.address).append(' ')
            append(report.metadata.holderName).append(' ')
            report.transactions.forEach { t ->
                append(t.description).append(' ')
                append(t.partyName).append(' ')
            }
        }.uppercase(Locale.ROOT)

        val gstins = GSTIN_REGEX.findAll(corpus)
            .map { it.groupValues[1] }
            .distinct()
            .take(10)
            .map { validateGstin(it) }
            .toList()

        val embeddedPanSet = gstins.map { it.embeddedPan }.toSet()
        val pans = PAN_REGEX.findAll(corpus)
            .map { it.groupValues[1] }
            .filter { it !in embeddedPanSet }
            .distinct()
            .take(10)
            .map { validatePan(it) }
            .toList()

        val ifscs = IFSC_REGEX.findAll(corpus)
            .map { it.groupValues[1] }
            .distinct()
            .take(12)
            .map { validateIfsc(it) }
            .toList()

        val upiHandles = UPI_HANDLE_REGEX.findAll(corpus)
            .map { it.value.lowercase(Locale.ROOT) }
            .filter { handle ->
                val domain = handle.substringAfter('@')
                domain.length in 2..15 && !domain.contains('.')
            }
            .distinct()
            .take(12)
            .toList()

        return ReportIdentifiersFootprint(
            detectedGstins = gstins,
            detectedPans = pans,
            detectedIfscs = ifscs,
            uniqueUpiHandles = upiHandles
        )
    }

    private fun fmt(v: Double): String = String.format(Locale.ROOT, "%,.0f", abs(v))
}

package com.example.bsa.service

import com.example.bsa.engine.EligibilityStatus
import com.example.bsa.engine.SegmentEligibilityResult
import com.example.bsa.model.AnalysisReport
import com.example.bsa.model.BusinessType
import com.example.bsa.model.ProductType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Summarized transaction metrics input for initial multi-segment funding eligibility calculation.
 * Can be populated directly from an [AnalysisReport] or entered/adjusted manually by an underwriter.
 */
data class SummarizedMetricsInput(
    val totalInflow: Double,
    val totalOutflow: Double,
    val averageBalance: Double,
    val odUtilizationPct: Double = 0.0,
    val sanctionedOdLimit: Double = 0.0,
    val monthlyEmiObligation: Double = 0.0,
    val monthCount: Int = 6,
    val internalCreditsTotal: Double = 0.0,
    val chequeBounceCount: Int = 0,
    val emiReturnCount: Int = 0,
    val isSalaried: Boolean = false,
    val businessType: BusinessType = BusinessType.UNSPECIFIED
)

/**
 * Structured output returned by [EligibilityCalculatorService] across all 8 Indian lending segments.
 */
data class QuickEligibilityReport(
    val input: SummarizedMetricsInput,
    val adjustedTotalInflow: Double,
    val monthlyAdjustedInflow: Double,
    val monthlyOutflow: Double,
    val monthlyNetSurplus: Double,
    val annualizedTurnover: Double,
    val riskHaircutPct: Int,
    val riskHaircutSummary: String,
    val segments: List<SegmentEligibilityResult>
) {
    fun segmentFor(type: ProductType): SegmentEligibilityResult? =
        segments.firstOrNull { it.productType == type }
}

/**
 * Dedicated Eligibility Calculator Service for BSA-YourView.
 *
 * Accepts summarized transaction metrics (Total Inflow, Total Outflow, Average Balance,
 * OD Utilization %, Internal Credits, Cheque Bounces, and EMI Returns) and applies
 * industry-standard Indian NBFC / Bank underwriting formulas across all 8 segments:
 *   1. Auto Loan
 *   2. Personal Loan
 *   3. Business Loan
 *   4. Working Capital
 *   5. Home Loan
 *   6. Loan Against Property
 *   7. Education Loan
 *   8. Equipment Loan
 */
object EligibilityCalculatorService {

    private const val AUTO_RATE = 9.25
    private const val AUTO_TENURE = 84

    private const val PERSONAL_RATE_SALARIED = 12.25
    private const val PERSONAL_RATE_SE = 13.75
    private const val PERSONAL_TENURE_SALARIED = 60
    private const val PERSONAL_TENURE_SE = 48

    private const val BUSINESS_RATE = 15.0
    private const val BUSINESS_TENURE = 48

    private const val WC_RATE = 11.25
    private const val WC_TENURE = 12

    private const val HOME_RATE = 8.75
    private const val HOME_TENURE = 240

    private const val LAP_RATE = 9.75
    private const val LAP_TENURE = 180

    private const val EDUCATION_RATE = 9.25
    private const val EDUCATION_TENURE = 120

    private const val EQUIPMENT_RATE = 11.00
    private const val EQUIPMENT_TENURE = 60

    fun calculateFromReport(report: AnalysisReport): QuickEligibilityReport {
        val monthCount = max(1, report.monthlyMetrics.size)
        val totalInflow = report.totalInflow
        val totalOutflow = report.totalOutflow
        val avgBal = report.averageMonthlyBalance
        val avgOdUtilPct = if (report.monthlyMetrics.isNotEmpty()) {
            report.monthlyMetrics.map { it.avgOdUtilizationPct }.average()
        } else 0.0
        val peakOdUtilPct = report.peakOdUtilizationPct
        val effectiveOdUtil = max(avgOdUtilPct, peakOdUtilPct * 0.90)
        val monthlyEmi = report.totalEmiOutflow / monthCount.toDouble()
        val salaryCredits = report.transactions
            .filter { it.amount > 0 && it.category.equals("Salary / Payroll", ignoreCase = true) }
            .sumOf { it.amount }
        val isSalaried = totalInflow > 0.0 && (salaryCredits / totalInflow) >= 0.45

        return calculateFromMetrics(
            SummarizedMetricsInput(
                totalInflow = totalInflow,
                totalOutflow = totalOutflow,
                averageBalance = avgBal,
                odUtilizationPct = effectiveOdUtil,
                sanctionedOdLimit = report.config.sanctionedOdLimit,
                monthlyEmiObligation = monthlyEmi,
                monthCount = monthCount,
                internalCreditsTotal = report.totalInternalCredits,
                chequeBounceCount = report.totalChequeBounceCount,
                emiReturnCount = report.totalEmiReturnCount,
                isSalaried = isSalaried,
                businessType = report.config.businessType
            )
        )
    }

    fun calculateFromMetrics(input: SummarizedMetricsInput): QuickEligibilityReport {
        val safeMonths = input.monthCount.coerceIn(1, 36)
        val safeInflow = input.totalInflow.coerceAtLeast(0.0)
        val safeOutflow = input.totalOutflow.coerceAtLeast(0.0)
        val safeInternal = input.internalCreditsTotal.coerceIn(0.0, safeInflow)
        val adjustedInflow = (safeInflow - safeInternal).coerceAtLeast(0.0)
        val monthlyAdjustedInflow = adjustedInflow / safeMonths.toDouble()
        val monthlyOutflow = safeOutflow / safeMonths.toDouble()
        val monthlySurplus = (monthlyAdjustedInflow - monthlyOutflow).coerceAtLeast(0.0)
        val annualizedTurnover = monthlyAdjustedInflow * 12.0
        val positiveAbb = input.averageBalance.coerceAtLeast(0.0)
        val existingEmi = input.monthlyEmiObligation.coerceAtLeast(0.0)
        val odUtil = input.odUtilizationPct.coerceIn(0.0, 150.0)
        val sanctionedOd = input.sanctionedOdLimit.coerceAtLeast(0.0)

        // Risk Haircut Computation (Cheque Bounces + EMI Returns + OD Stress)
        val haircutReasons = mutableListOf<String>()
        var haircutPct = 0
        if (input.emiReturnCount >= 2) {
            haircutPct += 35
            haircutReasons += "${input.emiReturnCount} EMI returns (-35%)"
        } else if (input.emiReturnCount == 1) {
            haircutPct += 20
            haircutReasons += "1 EMI return (-20%)"
        }
        if (input.chequeBounceCount >= 3) {
            haircutPct += 25
            haircutReasons += "${input.chequeBounceCount} cheque bounces (-25%)"
        } else if (input.chequeBounceCount in 1..2) {
            haircutPct += 12
            haircutReasons += "${input.chequeBounceCount} cheque bounce(s) (-12%)"
        }
        if (odUtil >= 95.0) {
            haircutPct += 20
            haircutReasons += "OD util ${odUtil.toInt()}% (-20%)"
        } else if (odUtil >= 85.0) {
            haircutPct += 10
            haircutReasons += "OD util ${odUtil.toInt()}% (-10%)"
        }
        haircutPct = haircutPct.coerceAtMost(65)
        val riskFactor = (100.0 - haircutPct) / 100.0
        val haircutSummary = if (haircutReasons.isEmpty()) {
            "0% (Clean banking conduct)"
        } else {
            "$haircutPct% (${haircutReasons.joinToString(", ")})"
        }

        val autoLoan = computeAutoLoan(
            monthlyInflow = monthlyAdjustedInflow,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            odUtil = odUtil,
            isSalaried = input.isSalaried,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val personalLoan = computePersonalLoan(
            annualizedTurnover = annualizedTurnover,
            monthlyInflow = monthlyAdjustedInflow,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            odUtil = odUtil,
            isSalaried = input.isSalaried,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val businessLoan = computeBusinessLoan(
            annualizedTurnover = annualizedTurnover,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            odUtil = odUtil,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val workingCapital = computeWorkingCapital(
            annualizedTurnover = annualizedTurnover,
            positiveAbb = positiveAbb,
            odUtil = odUtil,
            sanctionedOd = sanctionedOd,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val homeLoan = computeHomeLoan(
            annualizedTurnover = annualizedTurnover,
            monthlyInflow = monthlyAdjustedInflow,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            odUtil = odUtil,
            isSalaried = input.isSalaried,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val lapLoan = computeLoanAgainstProperty(
            annualizedTurnover = annualizedTurnover,
            monthlyInflow = monthlyAdjustedInflow,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            odUtil = odUtil,
            isSalaried = input.isSalaried,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val educationLoan = computeEducationLoan(
            monthlyInflow = monthlyAdjustedInflow,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            isSalaried = input.isSalaried,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )
        val equipmentLoan = computeEquipmentLoan(
            annualizedTurnover = annualizedTurnover,
            monthlySurplus = monthlySurplus,
            positiveAbb = positiveAbb,
            existingEmi = existingEmi,
            odUtil = odUtil,
            businessType = input.businessType,
            riskFactor = riskFactor,
            haircutSummary = haircutSummary,
            emiReturns = input.emiReturnCount,
            chequeBounces = input.chequeBounceCount
        )

        return QuickEligibilityReport(
            input = input,
            adjustedTotalInflow = adjustedInflow,
            monthlyAdjustedInflow = monthlyAdjustedInflow,
            monthlyOutflow = monthlyOutflow,
            monthlyNetSurplus = monthlySurplus,
            annualizedTurnover = annualizedTurnover,
            riskHaircutPct = haircutPct,
            riskHaircutSummary = haircutSummary,
            segments = listOf(
                autoLoan,
                personalLoan,
                businessLoan,
                workingCapital,
                homeLoan,
                lapLoan,
                educationLoan,
                equipmentLoan
            )
        )
    }

    private fun computeAutoLoan(
        monthlyInflow: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        odUtil: Double,
        isSalaried: Boolean,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val assessedMonthlyIncome = if (isSalaried) {
            monthlyInflow
        } else {
            max(monthlyInflow * 0.18, monthlySurplus * 0.65)
        }
        val baseFoirRatio = if (isSalaried) 0.55 else 0.50
        val maxFoirRatio = (baseFoirRatio + businessType.foirBonusPctForSegment(ProductType.AUTO_LOAN) / 100.0).coerceIn(0.45, 0.65)
        val entityMultiplier = businessType.multiplierForSegment(ProductType.AUTO_LOAN)
        val currentFoirPct = if (assessedMonthlyIncome > 0.0) (existingEmi / assessedMonthlyIncome) * 100.0 else 0.0
        val availableEmi = (assessedMonthlyIncome * maxFoirRatio - existingEmi).coerceAtLeast(0.0)
        val foirLoan = loanPrincipalFromEmi(availableEmi, AUTO_RATE, AUTO_TENURE)
        val abbLoan = positiveAbb * 5.0
        val odAdjustment = if (odUtil >= 90.0) 0.80 else 1.0
        val baseAmount = max(foirLoan, abbLoan * 0.65) * odAdjustment * entityMultiplier
        val finalAmount = roundToNearestTenThousand(min(baseAmount * riskFactor, 15_000_000.0 * entityMultiplier))
        val conservative = roundToNearestTenThousand(finalAmount * 0.80)
        val maxEligible = roundToNearestTenThousand(min(baseAmount * 1.10, 15_000_000.0 * entityMultiplier))

        val status = when {
            finalAmount < 150_000.0 || emiReturns >= 3 -> EligibilityStatus.INELIGIBLE
            emiReturns >= 1 || chequeBounces >= 2 || odUtil >= 90.0 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }

        val limiting = when {
            emiReturns >= 1 -> "EMI / NACH return conduct"
            odUtil >= 90.0 -> "High OD utilization (${odUtil.toInt()}%)"
            foirLoan >= abbLoan * 0.65 -> "FOIR ${(maxFoirRatio * 100).toInt()}% net income capacity"
            else -> "5x Average Bank Balance surrogate"
        }

        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.AUTO_LOAN)?.let { notes += it }
        if (emiReturns > 0) notes += "$emiReturns EMI return(s) detected — require fresh NACH & 6m clean track."
        if (chequeBounces > 0) notes += "$chequeBounces cheque bounce(s) applied in conduct haircut."
        if (odUtil >= 85.0) notes += "High OD utilization (${odUtil.toInt()}%) reduces vehicle loan headroom."
        if (notes.isEmpty()) notes += "Strong cash-flow & ABB coverage for Auto Loan (up to 85%–90% on-road LTV)."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("Assessed Monthly Income" to formatRupee(assessedMonthlyIncome))
            add("Net Available EMI (FOIR)" to formatRupee(availableEmi))
            add("FOIR Principal (${AUTO_TENURE}m)" to formatRupee(foirLoan))
            add("ABB Surrogate (5x Avg Bal)" to formatRupee(abbLoan))
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.AUTO_LOAN,
            programName = if (isSalaried) "Salaried FOIR + ABB Auto Program" else "Banking Surrogate Auto Program",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, AUTO_RATE, AUTO_TENURE),
            isRevolvingFacility = false,
            benchmarkRatePct = AUTO_RATE,
            benchmarkTenureMonths = AUTO_TENURE,
            maxAllowedFoirPct = maxFoirRatio * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    private fun computeBusinessLoan(
        annualizedTurnover: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        odUtil: Double,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val entityMultiplier = businessType.multiplierForSegment(ProductType.BUSINESS_LOAN)
        val maxFoirRatio = (0.55 + businessType.foirBonusPctForSegment(ProductType.BUSINESS_LOAN) / 100.0).coerceIn(0.45, 0.65)
        val turnoverMethod = annualizedTurnover * 0.12
        val abbMethod = positiveAbb * 5.0
        val assessedMonthlyProfit = max(annualizedTurnover / 12.0 * 0.12, monthlySurplus)
        val currentFoirPct = if (assessedMonthlyProfit > 0.0) (existingEmi / assessedMonthlyProfit) * 100.0 else 0.0
        val surplusMonthlyCapacity = (assessedMonthlyProfit * maxFoirRatio - existingEmi).coerceAtLeast(0.0)
        val dscrMethod = loanPrincipalFromEmi(surplusMonthlyCapacity, BUSINESS_RATE, BUSINESS_TENURE)

        val blendedBase = (listOf(turnoverMethod, max(abbMethod, dscrMethod)).filter { it > 0.0 }.minOrNull() ?: 0.0) * entityMultiplier
        val odMultiplier = when {
            odUtil >= 95.0 -> 0.50
            odUtil >= 85.0 -> 0.75
            else -> 1.0
        }
        val segmentCap = 7_500_000.0 * entityMultiplier
        val finalAmount = roundToNearestTenThousand(min(blendedBase * odMultiplier * riskFactor, segmentCap))
        val conservative = roundToNearestTenThousand(finalAmount * 0.80)
        val maxEligible = roundToNearestTenThousand(min(max(turnoverMethod, abbMethod) * entityMultiplier * odMultiplier, segmentCap))

        val status = when {
            finalAmount < 200_000.0 || emiReturns >= 2 -> EligibilityStatus.INELIGIBLE
            emiReturns == 1 || chequeBounces >= 2 || odUtil >= 85.0 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }

        val limiting = when {
            odUtil >= 85.0 -> "OD utilization stress (${odUtil.toInt()}%)"
            turnoverMethod <= max(abbMethod, dscrMethod) -> "12% Adjusted Annual Turnover cap"
            else -> "ABB / DSCR repayment headroom"
        }

        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.BUSINESS_LOAN)?.let { notes += it }
        if (odUtil >= 85.0) notes += "OD utilization at ${odUtil.toInt()}% signals working-capital tightness — unsecured cap moderated."
        if (emiReturns > 0 || chequeBounces > 0) notes += "Conduct stress ($chequeBounces cheque bounce(s), $emiReturns EMI return(s)) — verify GST 3B & bureau."
        if (notes.isEmpty()) notes += "Eligible under Unsecured Banking-Turnover (12% BTO) + 5x ABB Business Loan matrix."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("Adjusted Annual Turnover" to formatRupee(annualizedTurnover))
            add("12% Turnover Eligibility" to formatRupee(turnoverMethod))
            add("5x Average Balance Cap" to formatRupee(abbMethod))
            add("Surplus EMI Principal" to formatRupee(dscrMethod))
            add("OD Utilization Factor" to "${(odMultiplier * 100).toInt()}% (OD Util ${odUtil.toInt()}%)")
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.BUSINESS_LOAN,
            programName = "Unsecured BTO + ABB Surrogate",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, BUSINESS_RATE, BUSINESS_TENURE),
            isRevolvingFacility = false,
            benchmarkRatePct = BUSINESS_RATE,
            benchmarkTenureMonths = BUSINESS_TENURE,
            maxAllowedFoirPct = maxFoirRatio * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    private fun computeWorkingCapital(
        annualizedTurnover: Double,
        positiveAbb: Double,
        odUtil: Double,
        sanctionedOd: Double,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val entityMultiplier = businessType.multiplierForSegment(ProductType.WORKING_CAPITAL)
        // Nayak Committee: 20% of projected/adjusted annual banking turnover
        val nayakLimit = annualizedTurnover * 0.20
        val abbSupport = positiveAbb * 6.0
        val grossLimit = (if (nayakLimit > 0.0) nayakLimit else abbSupport) * entityMultiplier

        val odBehaviorFactor = when {
            odUtil >= 98.0 -> 0.70
            odUtil >= 90.0 -> 0.85
            else -> 1.0
        }
        val segmentCap = 50_000_000.0 * entityMultiplier
        val totalAssessedLimit = roundToNearestTenThousand(min(grossLimit * odBehaviorFactor * riskFactor, segmentCap))
        val conservative = roundToNearestTenThousand(totalAssessedLimit * 0.80)
        val maxEligible = roundToNearestTenThousand(min(grossLimit, segmentCap))
        val enhancementGap = if (sanctionedOd > 0.0) (totalAssessedLimit - sanctionedOd).coerceAtLeast(0.0) else null
        val monthlyInterestCost = (totalAssessedLimit * (WC_RATE / 100.0)) / 12.0

        val status = when {
            totalAssessedLimit < 500_000.0 || emiReturns >= 3 -> EligibilityStatus.INELIGIBLE
            odUtil >= 92.0 || chequeBounces >= 2 || emiReturns >= 1 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }

        val limiting = when {
            odUtil >= 90.0 -> "OD utilization saturation (${odUtil.toInt()}%)"
            else -> "Nayak Committee 20% Adjusted Turnover"
        }

        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.WORKING_CAPITAL)?.let { notes += it }
        if (sanctionedOd > 0.0) {
            val gap = enhancementGap ?: 0.0
            notes += if (gap > 0.0) {
                "Existing OD ${formatRupeeCompact(sanctionedOd)} — supports enhancement up to ${formatRupeeCompact(gap)}."
            } else {
                "Existing OD ${formatRupeeCompact(sanctionedOd)} fully covers assessed Nayak Committee requirement."
            }
        }
        if (odUtil >= 90.0) notes += "OD utilization ${odUtil.toInt()}% signals limit saturation — check stock/debtors & interest servicing."
        if (notes.isEmpty()) notes += "Qualifies under RBI Nayak Committee (20% of adjusted annual turnover) revolving CC/OD assessment."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("Adjusted Annual Turnover" to formatRupee(annualizedTurnover))
            add("Nayak 20% Gross Limit" to formatRupee(nayakLimit))
            add("Existing Sanctioned OD" to formatRupee(sanctionedOd))
            add("OD Utilization Observed" to "${odUtil.toInt()}%")
            add("Est. Monthly Interest" to formatRupee(monthlyInterestCost))
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.WORKING_CAPITAL,
            programName = "Nayak Committee 20% Turnover CC/OD",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else totalAssessedLimit,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else monthlyInterestCost,
            isRevolvingFacility = true,
            benchmarkRatePct = WC_RATE,
            benchmarkTenureMonths = WC_TENURE,
            maxAllowedFoirPct = 65.0,
            currentFoirPct = odUtil.coerceAtMost(100.0),
            existingFacilityGap = enhancementGap,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    private fun computeHomeLoan(
        annualizedTurnover: Double,
        monthlyInflow: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        odUtil: Double,
        isSalaried: Boolean,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val entityMultiplier = businessType.multiplierForSegment(ProductType.HOME_LOAN)
        val assessedMonthlyIncome = if (isSalaried) {
            monthlyInflow
        } else {
            max(monthlyInflow * 0.16, monthlySurplus * 0.70)
        }
        val baseFoirCap = if (isSalaried) 0.65 else 0.60
        val foirCap = (baseFoirCap + businessType.foirBonusPctForSegment(ProductType.HOME_LOAN) / 100.0).coerceIn(0.50, 0.70)
        val currentFoirPct = if (assessedMonthlyIncome > 0.0) (existingEmi / assessedMonthlyIncome) * 100.0 else 0.0
        val availableEmi = (assessedMonthlyIncome * foirCap - existingEmi).coerceAtLeast(0.0)
        val foirPrincipal = loanPrincipalFromEmi(availableEmi, HOME_RATE, HOME_TENURE)
        val abbSurrogate = positiveAbb * 12.0
        val turnoverSurrogate = annualizedTurnover * 0.55

        val baseAmount = (if (isSalaried) {
            foirPrincipal
        } else {
            max(foirPrincipal, min(turnoverSurrogate, abbSurrogate * 1.5))
        }) * entityMultiplier
        val odFactor = if (odUtil >= 92.0) 0.85 else 1.0
        val segmentCap = 75_000_000.0 * entityMultiplier
        val finalAmount = roundToNearestTenThousand(min(baseAmount * odFactor * riskFactor, segmentCap))
        val conservative = roundToNearestTenThousand(finalAmount * 0.85)
        val maxEligible = roundToNearestTenThousand(min(baseAmount * 1.08, segmentCap))

        val status = when {
            finalAmount < 500_000.0 || emiReturns >= 3 -> EligibilityStatus.INELIGIBLE
            emiReturns >= 1 || chequeBounces >= 3 || odUtil >= 92.0 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }

        val limiting = when {
            emiReturns >= 1 -> "EMI / NACH return conduct"
            isSalaried -> "${(foirCap * 100).toInt()}% Salaried FOIR @ $HOME_RATE% / 20Y"
            else -> "${(foirCap * 100).toInt()}% FOIR & Self-Employed Banking Surrogate"
        }

        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.HOME_LOAN)?.let { notes += it }
        if (emiReturns > 0) notes += "$emiReturns EMI return(s) require explanation & 6m clean repayment conduct for prime Home Loan rate."
        if (odUtil >= 90.0) notes += "High OD utilization (${odUtil.toInt()}%) factored into prudent repayment margin."
        if (notes.isEmpty()) notes += "Strong 20-year repayment headroom (up to 75%–80% property LTV subject to legal/technical valuation)."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("Assessed Monthly Income" to formatRupee(assessedMonthlyIncome))
            add("Max Permissible EMI" to formatRupee(availableEmi))
            add("FOIR 20Y Principal" to formatRupee(foirPrincipal))
            add("ABB Surrogate (12x)" to formatRupee(abbSurrogate))
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.HOME_LOAN,
            programName = if (isSalaried) "Salaried ${(foirCap * 100).toInt()}% FOIR Home Loan" else "Self-Employed Banking + FOIR Home Loan",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, HOME_RATE, HOME_TENURE),
            isRevolvingFacility = false,
            benchmarkRatePct = HOME_RATE,
            benchmarkTenureMonths = HOME_TENURE,
            maxAllowedFoirPct = foirCap * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    private fun computePersonalLoan(
        annualizedTurnover: Double,
        monthlyInflow: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        odUtil: Double,
        isSalaried: Boolean,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val rate = if (isSalaried) PERSONAL_RATE_SALARIED else PERSONAL_RATE_SE
        val tenure = if (isSalaried) PERSONAL_TENURE_SALARIED else PERSONAL_TENURE_SE
        val assessedIncome = if (isSalaried) monthlyInflow else max(monthlyInflow * 0.20, monthlySurplus * 0.65)
        val foirCap = if (isSalaried && assessedIncome >= 75_000.0) 0.55 else 0.50
        val currentFoirPct = if (assessedIncome > 0.0) (existingEmi / assessedIncome) * 100.0 else 0.0
        val availableEmi = (assessedIncome * foirCap - existingEmi).coerceAtLeast(0.0)
        val foirLoan = loanPrincipalFromEmi(availableEmi, rate, tenure)
        val multiplierCap = if (isSalaried) assessedIncome * 24.0 else annualizedTurnover * 0.14
        val abbCap = positiveAbb * 4.5
        val odFactor = if (odUtil >= 90.0) 0.70 else 1.0
        val baseAmount = if (isSalaried) {
            min(foirLoan, multiplierCap)
        } else {
            min(max(foirLoan, abbCap * 0.85), max(multiplierCap, abbCap)) * odFactor
        }
        val finalAmount = roundToNearestTenThousand(min(baseAmount * riskFactor, 4_000_000.0))
        val conservative = roundToNearestTenThousand(finalAmount * 0.80)
        val maxEligible = roundToNearestTenThousand(min(baseAmount * 1.12, 4_500_000.0))

        val status = when {
            finalAmount < 50_000.0 || emiReturns >= 2 -> EligibilityStatus.INELIGIBLE
            emiReturns == 1 || chequeBounces >= 1 || odUtil >= 90.0 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }
        val limiting = when {
            emiReturns >= 2 -> "Unsecured PL bounce limit (2+ EMI returns)"
            availableEmi <= 0.0 -> "FOIR capacity exhausted by existing EMIs"
            isSalaried && foirLoan > multiplierCap -> "24x Net Take-Home Salary ceiling"
            else -> "${(foirCap * 100).toInt()}% FOIR @ $rate% / ${tenure}m"
        }
        val notes = mutableListOf<String>()
        if (emiReturns > 0 || chequeBounces > 0) notes += "Zero-bounce conduct preferred for prime Personal Loan rates."
        if (notes.isEmpty()) notes += "Qualifies for collateral-free Personal Loan (${tenure}m @ $rate% p.a.)."

        return SegmentEligibilityResult(
            productType = ProductType.PERSONAL_LOAN,
            programName = if (isSalaried) "Salaried NTH FOIR (24x Cap)" else "Self-Employed Margin + ABB Surrogate",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, rate, tenure),
            isRevolvingFacility = false,
            benchmarkRatePct = rate,
            benchmarkTenureMonths = tenure,
            maxAllowedFoirPct = foirCap * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = listOf(
                "Assessed Monthly Base" to formatRupee(assessedIncome),
                "FOIR Principal (${tenure}m)" to formatRupee(foirLoan),
                "Income Multiplier Cap" to formatRupee(multiplierCap),
                "ABB Surrogate (4.5x)" to formatRupee(abbCap),
                "Risk Haircut" to haircutSummary
            ),
            policyNotes = notes
        )
    }

    private fun computeLoanAgainstProperty(
        annualizedTurnover: Double,
        monthlyInflow: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        odUtil: Double,
        isSalaried: Boolean,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val entityMultiplier = businessType.multiplierForSegment(ProductType.LOAN_AGAINST_PROPERTY)
        val assessedIncome = if (isSalaried) monthlyInflow else max(monthlyInflow * 0.22, monthlySurplus * 0.72)
        val baseFoirCap = if (assessedIncome >= 100_000.0) 0.65 else 0.60
        val foirCap = (baseFoirCap + businessType.foirBonusPctForSegment(ProductType.LOAN_AGAINST_PROPERTY) / 100.0).coerceIn(0.52, 0.72)
        val currentFoirPct = if (assessedIncome > 0.0) (existingEmi / assessedIncome) * 100.0 else 0.0
        val availableEmi = (assessedIncome * foirCap - existingEmi).coerceAtLeast(0.0)
        val foirLoan = loanPrincipalFromEmi(availableEmi, LAP_RATE, LAP_TENURE)
        val btoCap = annualizedTurnover * 0.35
        val abbCap = positiveAbb * 10.0
        val odFactor = if (odUtil >= 92.0) 0.85 else 1.0
        val baseAmount = (if (isSalaried) foirLoan else max(foirLoan, min(btoCap, max(abbCap, foirLoan * 1.15)))) * entityMultiplier
        val segmentCap = 60_000_000.0 * entityMultiplier
        val finalAmount = roundToNearestTenThousand(min(baseAmount * odFactor * riskFactor, segmentCap))
        val conservative = roundToNearestTenThousand(finalAmount * 0.82)
        val maxEligible = roundToNearestTenThousand(min(baseAmount * 1.12, 65_000_000.0 * entityMultiplier))

        val status = when {
            finalAmount < 500_000.0 || emiReturns >= 3 -> EligibilityStatus.INELIGIBLE
            emiReturns >= 1 || chequeBounces >= 3 || odUtil >= 92.0 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }
        val limiting = when {
            emiReturns >= 1 -> "EMI / NACH return conduct"
            isSalaried -> "${(foirCap * 100).toInt()}% Mortgage FOIR (15Y)"
            else -> "35% BTO + 15Y LAP Cash-Flow FOIR"
        }
        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.LOAN_AGAINST_PROPERTY)?.let { notes += it }
        notes += "Secured Loan Against Property (15Y @ $LAP_RATE%); subject to 60%–70% Property Market LTV."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("Assessed Monthly Base" to formatRupee(assessedIncome))
            add("FOIR 15Y Principal" to formatRupee(foirLoan))
            add("35% BTO Surrogate" to formatRupee(btoCap))
            add("10x ABB Buffer" to formatRupee(abbCap))
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.LOAN_AGAINST_PROPERTY,
            programName = if (isSalaried) "15-Yr Salaried Mortgage FOIR" else "15-Yr LAP (Cash-Flow + 35% BTO)",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, LAP_RATE, LAP_TENURE),
            isRevolvingFacility = false,
            benchmarkRatePct = LAP_RATE,
            benchmarkTenureMonths = LAP_TENURE,
            maxAllowedFoirPct = foirCap * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    private fun computeEducationLoan(
        monthlyInflow: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        isSalaried: Boolean,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val entityMultiplier = businessType.multiplierForSegment(ProductType.EDUCATION_LOAN)
        val coAppIncome = if (isSalaried) monthlyInflow else max(monthlyInflow * 0.22, monthlySurplus * 0.70)
        val foirCap = (0.60 + businessType.foirBonusPctForSegment(ProductType.EDUCATION_LOAN) / 100.0).coerceIn(0.52, 0.68)
        val currentFoirPct = if (coAppIncome > 0.0) (existingEmi / coAppIncome) * 100.0 else 0.0
        val availableEmi = (coAppIncome * foirCap - existingEmi).coerceAtLeast(0.0)
        val foirLoan = loanPrincipalFromEmi(availableEmi, EDUCATION_RATE, EDUCATION_TENURE)
        val liquidAbb = positiveAbb * 8.0
        val baseAmount = max(foirLoan, liquidAbb * 0.75) * entityMultiplier
        val finalAmount = roundToNearestTenThousand(min(baseAmount * riskFactor, 20_000_000.0 * entityMultiplier))
        val conservative = roundToNearestTenThousand(finalAmount * 0.80)
        val maxEligible = roundToNearestTenThousand(min(baseAmount * 1.15, 25_000_000.0 * entityMultiplier))

        val status = when {
            finalAmount < 200_000.0 || emiReturns >= 3 -> EligibilityStatus.INELIGIBLE
            emiReturns >= 1 || chequeBounces >= 2 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }
        val limiting = if (liquidAbb * 0.75 > foirLoan) "8x Co-Applicant Liquid ABB" else "${(foirCap * 100).toInt()}% Co-Applicant FOIR (10Y)"

        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.EDUCATION_LOAN)?.let { notes += it }
        notes += "RBI Model Education Loan: non-collateral up to ₹7.5L; study-period moratorium applies."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("Co-Applicant Income" to formatRupee(coAppIncome))
            add("FOIR 10Y Principal" to formatRupee(foirLoan))
            add("8x Liquid ABB Cover" to formatRupee(liquidAbb))
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.EDUCATION_LOAN,
            programName = "Co-Applicant ${(foirCap * 100).toInt()}% FOIR + Moratorium",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, EDUCATION_RATE, EDUCATION_TENURE),
            isRevolvingFacility = false,
            benchmarkRatePct = EDUCATION_RATE,
            benchmarkTenureMonths = EDUCATION_TENURE,
            maxAllowedFoirPct = foirCap * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    private fun computeEquipmentLoan(
        annualizedTurnover: Double,
        monthlySurplus: Double,
        positiveAbb: Double,
        existingEmi: Double,
        odUtil: Double,
        businessType: BusinessType,
        riskFactor: Double,
        haircutSummary: String,
        emiReturns: Int,
        chequeBounces: Int
    ): SegmentEligibilityResult {
        val entityMultiplier = businessType.multiplierForSegment(ProductType.EQUIPMENT_LOAN)
        val foirRatio = (0.55 + businessType.foirBonusPctForSegment(ProductType.EQUIPMENT_LOAN) / 100.0).coerceIn(0.48, 0.65)
        val btoCap = annualizedTurnover * 0.18
        val abbCap = positiveAbb * 5.5
        val assessedMargin = max(annualizedTurnover / 12.0 * 0.24, monthlySurplus)
        val currentFoirPct = if (assessedMargin > 0.0) (existingEmi / assessedMargin) * 100.0 else 0.0
        val availEmi = (assessedMargin * foirRatio - existingEmi).coerceAtLeast(0.0)
        val dscrLoan = loanPrincipalFromEmi(availEmi, EQUIPMENT_RATE, EQUIPMENT_TENURE)
        val odFactor = if (odUtil >= 92.0) 0.75 else 1.0
        val commercialCeiling = max(btoCap, abbCap)
        val baseAmount = min(commercialCeiling, max(dscrLoan, btoCap * 0.70)) * odFactor * entityMultiplier
        val segmentCap = 25_000_000.0 * entityMultiplier
        val finalAmount = roundToNearestTenThousand(min(baseAmount * riskFactor, segmentCap))
        val conservative = roundToNearestTenThousand(finalAmount * 0.80)
        val maxEligible = roundToNearestTenThousand(min(max(btoCap * 1.22, abbCap * 1.15) * entityMultiplier, segmentCap))

        val status = when {
            finalAmount < 250_000.0 || emiReturns >= 3 -> EligibilityStatus.INELIGIBLE
            emiReturns >= 1 || chequeBounces >= 2 || odUtil >= 90.0 -> EligibilityStatus.CONDITIONAL
            else -> EligibilityStatus.ELIGIBLE
        }
        val limiting = when {
            dscrLoan < btoCap -> "CAPEX DSCR servicing capacity"
            btoCap <= abbCap -> "18% Adjusted Annual BTO CAPEX norm"
            else -> "5.5x ABB + Asset Hypothecation"
        }

        val notes = mutableListOf<String>()
        businessType.policyNoteFor(ProductType.EQUIPMENT_LOAN)?.let { notes += it }
        notes += "Machinery / Medical Equipment loan up to 80%–85% OEM invoice LTV under hypothecation."

        val breakdown = buildList {
            if (businessType != BusinessType.UNSPECIFIED) {
                add("Business Type (${businessType.shortLabel})" to String.format(java.util.Locale.ROOT, "%.2fx entity weight", entityMultiplier))
            }
            add("18% BTO CAPEX Cap" to formatRupee(btoCap))
            add("5.5x ABB Surrogate" to formatRupee(abbCap))
            add("Asset DSCR Principal" to formatRupee(dscrLoan))
            add("Risk Haircut" to haircutSummary)
        }

        return SegmentEligibilityResult(
            productType = ProductType.EQUIPMENT_LOAN,
            programName = "MSME CAPEX (18% BTO + Asset DSCR)",
            status = status,
            conservativeAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else conservative,
            recommendedAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else finalAmount,
            maxEligibleAmount = if (status == EligibilityStatus.INELIGIBLE) 0.0 else maxEligible,
            maxMonthlyServicing = if (status == EligibilityStatus.INELIGIBLE) 0.0 else emiForPrincipal(finalAmount, EQUIPMENT_RATE, EQUIPMENT_TENURE),
            isRevolvingFacility = false,
            benchmarkRatePct = EQUIPMENT_RATE,
            benchmarkTenureMonths = EQUIPMENT_TENURE,
            maxAllowedFoirPct = foirRatio * 100.0,
            currentFoirPct = currentFoirPct,
            limitingFactor = limiting,
            breakdownRows = breakdown,
            policyNotes = notes
        )
    }

    fun loanPrincipalFromEmi(monthlyEmi: Double, annualRatePct: Double, tenureMonths: Int): Double {
        if (monthlyEmi <= 0.0 || tenureMonths <= 0) return 0.0
        val r = (annualRatePct / 100.0) / 12.0
        if (r <= 0.0) return monthlyEmi * tenureMonths
        val factor = (1.0 + r).pow(tenureMonths)
        return monthlyEmi * ((factor - 1.0) / (r * factor))
    }

    fun emiForPrincipal(principal: Double, annualRatePct: Double, tenureMonths: Int): Double {
        if (principal <= 0.0 || tenureMonths <= 0) return 0.0
        val r = (annualRatePct / 100.0) / 12.0
        if (r <= 0.0) return principal / tenureMonths
        val factor = (1.0 + r).pow(tenureMonths)
        return principal * r * factor / (factor - 1.0)
    }

    private fun roundToNearestTenThousand(amount: Double): Double {
        if (amount <= 0.0) return 0.0
        return ((amount / 10_000.0).roundToLong() * 10_000L).toDouble()
    }

    private fun formatRupee(amount: Double): String {
        val sign = if (amount < 0) "-" else ""
        val absVal = abs(amount).roundToLong()
        val s = absVal.toString()
        val formatted = if (s.length <= 3) s else {
            val last3 = s.takeLast(3)
            val rest = s.dropLast(3)
            val grouped = rest.reversed().chunked(2).joinToString(",").reversed()
            "$grouped,$last3"
        }
        return "${sign}₹$formatted"
    }

    private fun formatRupeeCompact(amount: Double): String {
        val absVal = abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            absVal >= 10_000_000.0 -> "${sign}₹%.2f Cr".format(java.util.Locale.ROOT, absVal / 10_000_000.0)
            absVal >= 100_000.0 -> "${sign}₹%.2f L".format(java.util.Locale.ROOT, absVal / 100_000.0)
            else -> formatRupee(amount)
        }
    }
}

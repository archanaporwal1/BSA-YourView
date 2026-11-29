package com.example.bsa.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bsa.engine.CreditIntelligenceEngine
import com.example.bsa.engine.FinancialToolkitEngine
import com.example.bsa.model.AnalysisReport
import com.example.bsa.model.UnderwriterCamProfile
import com.example.bsa.ui.components.*
import com.example.ui.theme.JetBrainsMono
import java.util.Locale

private enum class ToolkitMode(val label: String) {
    EMI_PREPAY("EMI & Prepay"),
    OD_INTEREST("OD Interest"),
    BT_TOPUP("BT + Top-Up"),
    WC_MPBF("WC / MPBF"),
    KYC_GST("KYC & GST")
}

@Composable
fun ToolkitScreen(
    activeReport: AnalysisReport?,
    activeCamProfile: UnderwriterCamProfile,
    useCompactCurrency: Boolean,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(ToolkitMode.EMI_PREPAY) }

    // 1. EMI & Prepayment State
    var principalStr by remember { mutableStateOf("2500000") }
    var rateStr by remember { mutableStateOf("10.25") }
    var tenureMonthsStr by remember { mutableStateOf("60") }
    var extraMonthlyStr by remember { mutableStateOf("5000") }
    var annualLumpStr by remember { mutableStateOf("0") }
    var showScheduleRows by remember { mutableStateOf(false) }

    // 2. OD / CC Interest & EMI Comparison State
    var odLimitStr by remember { mutableStateOf("2500000") }
    var odUtilizedStr by remember { mutableStateOf("1875000") }
    var odRateStr by remember { mutableStateOf("11.50") }
    var odBillingDaysStr by remember { mutableStateOf("30") }
    var odOverlimitStr by remember { mutableStateOf("0") }
    var odPenalRateStr by remember { mutableStateOf("2.0") }
    var odCommitFeeStr by remember { mutableStateOf("0.0") }
    var odCompareTenureStr by remember { mutableStateOf("36") }

    // 3. Balance Transfer + Top-Up State
    var btPrincipalStr by remember { mutableStateOf("2000000") }
    var btOldRateStr by remember { mutableStateOf("12.5") }
    var btMonthsStr by remember { mutableStateOf("48") }
    var btNewRateStr by remember { mutableStateOf("9.25") }
    var btTopUpStr by remember { mutableStateOf("500000") }
    var btFeePctStr by remember { mutableStateOf("0.5") }

    // 4. Working Capital MPBF State (Nayak & Tandon Method II)
    var wcTurnoverStr by remember { mutableStateOf("18000000") }
    var wcStockStr by remember { mutableStateOf("2400000") }
    var wcDebtorsStr by remember { mutableStateOf("2200000") }
    var wcOtherCaStr by remember { mutableStateOf("400000") }
    var wcCreditorsStr by remember { mutableStateOf("1200000") }
    var wcOtherClStr by remember { mutableStateOf("300000") }

    // 5. KYC (GSTIN / PAN / IFSC) & GST Calculator State
    var kycIdentifierInput by remember { mutableStateOf(activeReport?.metadata?.ifscCode?.takeIf { it.length == 11 } ?: "") }
    var gstAmountStr by remember { mutableStateOf("100000") }
    var gstRatePct by remember { mutableDoubleStateOf(18.0) }
    var gstInclusive by remember { mutableStateOf(false) }

    val prefillFromActiveReport: () -> Unit = {
        activeReport?.let { rep ->
            val intel = CreditIntelligenceEngine.evaluate(rep)
            val eligibleAmt = intel.primarySegmentEligibility.recommendedAmount
                .takeIf { it > 0.0 } ?: rep.config.sanctionedOdLimit.takeIf { it > 0.0 } ?: 1_500_000.0
            principalStr = String.format(Locale.ROOT, "%.0f", eligibleAmt)
            rateStr = String.format(Locale.ROOT, "%.2f", intel.primarySegmentEligibility.benchmarkRatePct)
            tenureMonthsStr = intel.primarySegmentEligibility.benchmarkTenureMonths.toString()

            val odLimitPrefill = rep.config.sanctionedOdLimit.takeIf { it > 0.0 }
                ?: intel.segmentEligibilities.firstOrNull { it.isRevolvingFacility }?.recommendedAmount?.takeIf { it > 0.0 }
                ?: eligibleAmt
            val avgMonthlyOdUtil = rep.monthlyMetrics
                .map { it.avgOdUtilizationAmt }
                .filter { it > 0.0 }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?: (odLimitPrefill * 0.75)
            val overlimitPeak = (rep.peakOdUtilizationAmt - odLimitPrefill).coerceAtLeast(0.0)
            odLimitStr = String.format(Locale.ROOT, "%.0f", odLimitPrefill)
            odUtilizedStr = String.format(Locale.ROOT, "%.0f", avgMonthlyOdUtil)
            odRateStr = String.format(
                Locale.ROOT,
                "%.2f",
                intel.segmentEligibilities.firstOrNull { it.isRevolvingFacility }?.benchmarkRatePct ?: 11.50
            )
            odOverlimitStr = String.format(Locale.ROOT, "%.0f", overlimitPeak)

            btPrincipalStr = String.format(Locale.ROOT, "%.0f", eligibleAmt)
            val annualizedTurnover = (intel.avgMonthlyBusinessCredits * 12.0)
                .takeIf { it > 0.0 } ?: activeCamProfile.annualGstTurnover
            if (annualizedTurnover > 0.0) {
                wcTurnoverStr = String.format(Locale.ROOT, "%.0f", annualizedTurnover)
            }
            if (activeCamProfile.stockInventoryValue > 0.0) {
                wcStockStr = String.format(Locale.ROOT, "%.0f", activeCamProfile.stockInventoryValue)
            }
            if (activeCamProfile.debtorsUnder90Days > 0.0) {
                wcDebtorsStr = String.format(Locale.ROOT, "%.0f", activeCamProfile.debtorsUnder90Days)
            }
            if (activeCamProfile.tradeCreditors > 0.0) {
                wcCreditorsStr = String.format(Locale.ROOT, "%.0f", activeCamProfile.tradeCreditors)
            }
            if (rep.metadata.ifscCode.length >= 11) {
                kycIdentifierInput = rep.metadata.ifscCode.trim().uppercase(Locale.ROOT)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("toolkit_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            LedgerCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Calculate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "All-in-One Underwriter & KYC Toolkit",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "EMI Prepayment • OD Interest • BT + Top-Up • MPBF • KYC/GST",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (activeReport != null) {
                    Spacer(Modifier.height(10.dp))
                    YourViewSecondaryButton(
                        text = "Pre-fill from Active Case (${activeReport.config.applicantId})",
                        icon = Icons.Filled.AutoFixHigh,
                        onClick = prefillFromActiveReport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prefill_from_active_case_button")
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolkitMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("toolkit_mode_${m.name.lowercase()}")
                        )
                    }
                }
            }
        }

        when (mode) {
            ToolkitMode.EMI_PREPAY -> {
                val principal = principalStr.toDoubleOrNull() ?: 0.0
                val rate = rateStr.toDoubleOrNull() ?: 0.0
                val tenure = (tenureMonthsStr.toIntOrNull() ?: 60).coerceIn(1, 480)
                val extraMonthly = extraMonthlyStr.toDoubleOrNull() ?: 0.0
                val annualLump = annualLumpStr.toDoubleOrNull() ?: 0.0

                val summary = FinancialToolkitEngine.computeAmortization(
                    principal = principal,
                    annualRatePct = rate,
                    tenureMonths = tenure,
                    extraMonthlyPrepayment = extraMonthly,
                    annualLumpSumPrepayment = annualLump
                )

                item {
                    LedgerCard(modifier = Modifier.testTag("emi_prepay_card")) {
                        Text("Loan Amortization & Prepayment Optimizer", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Loan Amount (₹)", principalStr, { principalStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Interest (% p.a.)", rateStr, { rateStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Tenure (Months)", tenureMonthsStr, { tenureMonthsStr = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
                            ToolDecimalField("Extra EMI / Mo (₹)", extraMonthlyStr, { extraMonthlyStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        ToolDecimalField("Annual Lump-Sum Prepay (₹)", annualLumpStr, { annualLumpStr = it }, Modifier.fillMaxWidth())

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Monthly Base EMI",
                                value = BsaFormatters.formatCurrency(summary.baseMonthlyEmi, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Interest Saved",
                                value = BsaFormatters.formatCurrency(summary.interestSaved, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Revised Tenure",
                                value = "${summary.acceleratedMonths} mo (${summary.monthsSaved}m saved)",
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Net Total Interest",
                                value = BsaFormatters.formatCurrency(summary.acceleratedTotalInterest, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val odEquivAt80 = FinancialToolkitEngine.computeOdInterest(
                            sanctionedLimit = principal,
                            avgUtilizedAmount = principal * 0.80,
                            annualRatePct = rate,
                            billingDays = 30,
                            compareTermTenureMonths = tenure
                        )
                        val odEquivAt100 = FinancialToolkitEngine.computeOdInterest(
                            sanctionedLimit = principal,
                            avgUtilizedAmount = principal,
                            annualRatePct = rate,
                            billingDays = 30,
                            compareTermTenureMonths = tenure
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Same Facility as Revolving OD (30d)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(
                                        onClick = {
                                            odLimitStr = principalStr
                                            odUtilizedStr = String.format(Locale.ROOT, "%.0f", principal * 0.80)
                                            odRateStr = rateStr
                                            odCompareTenureStr = tenureMonthsStr
                                            mode = ToolkitMode.OD_INTEREST
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("switch_emi_to_od_calc_button")
                                    ) {
                                        Text("Open OD Calc", maxLines = 1, softWrap = false)
                                    }
                                }
                                Text(
                                    text = "80% Util OD Interest: ${BsaFormatters.formatCurrency(odEquivAt80.totalPeriodOdCharge, useCompactCurrency)}/mo  •  100% Util: ${BsaFormatters.formatCurrency(odEquivAt100.totalPeriodOdCharge, useCompactCurrency)}/mo",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable { showScheduleRows = !showScheduleRows },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (showScheduleRows) "Hide Monthly Schedule" else "View Monthly Amortization Table (${summary.schedulePreview.size}m)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (showScheduleRows) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = "Toggle amortization schedule"
                            )
                        }

                        AnimatedVisibility(visible = showScheduleRows) {
                            Column(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                summary.schedulePreview.take(18).forEach { r ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("M${r.monthNumber}", fontFamily = JetBrainsMono, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                "Pr: ${BsaFormatters.formatCurrency(r.principalComponent, true)} | Int: ${BsaFormatters.formatCurrency(r.interestComponent, true)}",
                                                fontFamily = JetBrainsMono,
                                                fontSize = 10.5.sp
                                            )
                                            Text(
                                                "Bal: ${BsaFormatters.formatCurrency(r.closingPrincipal, true)}",
                                                fontFamily = JetBrainsMono,
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        YourViewSecondaryButton(
                            text = "Copy Amortization Schedule",
                            icon = Icons.Filled.ContentCopy,
                            onClick = {
                                val text = FinancialToolkitEngine.buildAmortizationScheduleText(summary)
                                onCopyText("BSA-YourView Amortization Schedule", text)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("copy_amortization_button")
                        )
                    }
                }
            }

            ToolkitMode.OD_INTEREST -> {
                val limit = odLimitStr.toDoubleOrNull() ?: 0.0
                val utilized = odUtilizedStr.toDoubleOrNull() ?: 0.0
                val rate = odRateStr.toDoubleOrNull() ?: 0.0
                val billingDays = (odBillingDaysStr.toIntOrNull() ?: 30).coerceIn(1, 366)
                val overlimit = odOverlimitStr.toDoubleOrNull() ?: 0.0
                val penalRate = odPenalRateStr.toDoubleOrNull() ?: 0.0
                val commitFee = odCommitFeeStr.toDoubleOrNull() ?: 0.0
                val compareTenure = (odCompareTenureStr.toIntOrNull() ?: 36).coerceIn(6, 360)

                val odResult = FinancialToolkitEngine.computeOdInterest(
                    sanctionedLimit = limit,
                    avgUtilizedAmount = utilized,
                    annualRatePct = rate,
                    billingDays = billingDays,
                    overlimitAmount = overlimit,
                    penalOverlimitRatePct = penalRate,
                    commitmentFeePct = commitFee,
                    compareTermTenureMonths = compareTenure
                )

                item {
                    LedgerCard(modifier = Modifier.testTag("od_interest_card")) {
                        Text(
                            text = "OD / CC Daily Interest & Term EMI Comparison",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Daily-product banking interest (Balance × Rate ÷ 365 × Days) with overlimit penal spread & EMI benchmark",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Sanctioned OD Limit (₹)", odLimitStr, { odLimitStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Avg Utilized Bal (₹)", odUtilizedStr, { odUtilizedStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(50, 75, 80, 90, 100).forEach { pct ->
                                FilterChip(
                                    selected = limit > 0.0 && kotlin.math.abs((utilized / limit * 100.0) - pct) < 1.5,
                                    onClick = {
                                        odUtilizedStr = String.format(Locale.ROOT, "%.0f", limit * pct / 100.0)
                                    },
                                    label = { Text("$pct% Util", maxLines = 1, softWrap = false) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("od_util_chip_$pct")
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("OD Rate (% p.a.)", odRateStr, { odRateStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Billing Days", odBillingDaysStr, { odBillingDaysStr = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(28, 30, 31, 365).forEach { d ->
                                FilterChip(
                                    selected = billingDays == d,
                                    onClick = { odBillingDaysStr = d.toString() },
                                    label = { Text(if (d == 365) "365d Annual" else "${d}d Month", maxLines = 1, softWrap = false) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Overlimit Excess (₹)", odOverlimitStr, { odOverlimitStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Penal Spread (%)", odPenalRateStr, { odPenalRateStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Unutilized Fee (%)", odCommitFeeStr, { odCommitFeeStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Compare EMI (Mo)", odCompareTenureStr, { odCompareTenureStr = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Daily OD Interest",
                                value = BsaFormatters.formatCurrency(odResult.dailyRegularInterest, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "${odResult.billingDays}-Day OD Interest",
                                value = BsaFormatters.formatCurrency(odResult.totalPeriodOdCharge, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Annualized OD Cost",
                                value = BsaFormatters.formatCurrency(odResult.annualizedOdCost, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Utilization / Eff. Rate",
                                value = "${String.format(Locale.ROOT, "%.1f%%", odResult.utilizationPct)} • ${String.format(Locale.ROOT, "%.2f%%", odResult.effectiveAnnualCostPct)}",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (odResult.periodOverlimitPenalInterest > 0.0 || odResult.periodCommitmentFee > 0.0) {
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ToolMetricTile(
                                    label = "Overlimit Penal Int",
                                    value = BsaFormatters.formatCurrency(odResult.periodOverlimitPenalInterest, useCompactCurrency),
                                    accent = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                                ToolMetricTile(
                                    label = "Commitment Fee",
                                    value = BsaFormatters.formatCurrency(odResult.periodCommitmentFee, useCompactCurrency),
                                    accent = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "OD Interest vs ${odResult.compareTermTenureMonths}m Term Loan EMI Comparison",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("OD Monthly Interest (${odResult.billingDays}d)", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${BsaFormatters.formatCurrency(odResult.totalPeriodOdCharge, useCompactCurrency)}/mo",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Term EMI (on Utilized Bal)", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${BsaFormatters.formatCurrency(odResult.equivalentTermEmiOnUtilized, useCompactCurrency)}/mo",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Term EMI (on Full Limit)", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${BsaFormatters.formatCurrency(odResult.equivalentTermEmiOnSanctioned, useCompactCurrency)}/mo",
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                val diff = odResult.monthlyCashOutflowSavingsVsSanctionedEmi
                                Text(
                                    text = if (diff >= 0.0) {
                                        "Monthly Cashflow Relief vs Full-Limit Term EMI: +${BsaFormatters.formatCurrency(diff, useCompactCurrency)}/mo"
                                    } else {
                                        "OD Outflow Exceeds Full-Limit Term EMI by ${BsaFormatters.formatCurrency(-diff, useCompactCurrency)}/mo"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (diff >= 0.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YourViewOutlinedButton(
                                text = "Run in EMI Calc",
                                icon = Icons.Filled.Calculate,
                                onClick = {
                                    principalStr = odUtilizedStr
                                    rateStr = odRateStr
                                    tenureMonthsStr = odCompareTenureStr
                                    mode = ToolkitMode.EMI_PREPAY
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("switch_od_to_emi_calc_button")
                            )
                            YourViewSecondaryButton(
                                text = "Copy OD Sheet",
                                icon = Icons.Filled.ContentCopy,
                                onClick = {
                                    val text = FinancialToolkitEngine.buildOdInterestSummaryText(odResult)
                                    onCopyText("BSA-YourView OD Interest & EMI Sheet", text)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_od_interest_button")
                            )
                        }
                    }
                }
            }

            ToolkitMode.BT_TOPUP -> {
                val outP = btPrincipalStr.toDoubleOrNull() ?: 0.0
                val oldR = btOldRateStr.toDoubleOrNull() ?: 0.0
                val remM = (btMonthsStr.toIntOrNull() ?: 48).coerceIn(1, 480)
                val newR = btNewRateStr.toDoubleOrNull() ?: 0.0
                val topUp = btTopUpStr.toDoubleOrNull() ?: 0.0
                val feePct = btFeePctStr.toDoubleOrNull() ?: 0.5

                val bt = FinancialToolkitEngine.analyzeBalanceTransfer(
                    outstandingPrincipal = outP,
                    currentRatePct = oldR,
                    remainingMonths = remM,
                    newRatePct = newR,
                    topUpAmount = topUp,
                    processingFeePct = feePct
                )

                item {
                    LedgerCard(modifier = Modifier.testTag("bt_topup_card")) {
                        Text("Loan Takeover / Balance Transfer + Top-Up", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Existing O/S (₹)", btPrincipalStr, { btPrincipalStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Old Rate (%)", btOldRateStr, { btOldRateStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Bal Months", btMonthsStr, { btMonthsStr = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f))
                            ToolDecimalField("New Rate (%)", btNewRateStr, { btNewRateStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Fresh Top-Up (₹)", btTopUpStr, { btTopUpStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Proc. Fee (%)", btFeePctStr, { btFeePctStr = it }, Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Old vs New Base EMI",
                                value = "${BsaFormatters.formatCurrency(bt.currentMonthlyEmi, true)} -> ${BsaFormatters.formatCurrency(bt.newBaseMonthlyEmi, true)}",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Combined BT+TopUp EMI",
                                value = BsaFormatters.formatCurrency(bt.newCombinedMonthlyEmi, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Net Savings After Fee",
                                value = BsaFormatters.formatCurrency(bt.netInterestSavingsAfterFee, useCompactCurrency),
                                accent = if (bt.netInterestSavingsAfterFee > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Fee Break-Even",
                                value = if (bt.breakEvenMonths > 0) "${bt.breakEvenMonths} months" else "Immediate / N.A.",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (bt.netInterestSavingsAfterFee > 0) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            }
                        ) {
                            Text(
                                text = bt.recommendation,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            )
                        }
                    }
                }
            }

            ToolkitMode.WC_MPBF -> {
                val mpbf = FinancialToolkitEngine.computeWorkingCapitalMpbf(
                    annualTurnover = wcTurnoverStr.toDoubleOrNull() ?: 0.0,
                    inventoryStock = wcStockStr.toDoubleOrNull() ?: 0.0,
                    receivablesDebtors = wcDebtorsStr.toDoubleOrNull() ?: 0.0,
                    otherCurrentAssets = wcOtherCaStr.toDoubleOrNull() ?: 0.0,
                    tradeCreditors = wcCreditorsStr.toDoubleOrNull() ?: 0.0,
                    otherCurrentLiabilities = wcOtherClStr.toDoubleOrNull() ?: 0.0
                )

                item {
                    LedgerCard(modifier = Modifier.testTag("wc_mpbf_card")) {
                        Text("CC / OD Working Capital MPBF (Nayak & Tandon II)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))

                        ToolDecimalField("Projected Annual Turnover (₹)", wcTurnoverStr, { wcTurnoverStr = it }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Stock Inventory (₹)", wcStockStr, { wcStockStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Debtors <90d (₹)", wcDebtorsStr, { wcDebtorsStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolDecimalField("Other Current Assets", wcOtherCaStr, { wcOtherCaStr = it }, Modifier.weight(1f))
                            ToolDecimalField("Trade Creditors (₹)", wcCreditorsStr, { wcCreditorsStr = it }, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        ToolDecimalField("Other Non-Bank Current Liab (₹)", wcOtherClStr, { wcOtherClStr = it }, Modifier.fillMaxWidth())

                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Nayak 20% Bank Limit",
                                value = BsaFormatters.formatCurrency(mpbf.nayakEligibleBankLimit, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Tandon II MPBF",
                                value = BsaFormatters.formatCurrency(mpbf.tandonMethod2MaxLimit, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Recommended CC/OD",
                                value = BsaFormatters.formatCurrency(mpbf.recommendedLimit, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Current Ratio / 5% Margin",
                                value = "${String.format(Locale.ROOT, "%.2fx", mpbf.currentRatio)} • ${BsaFormatters.formatCurrency(mpbf.nayakMinimumMargin, true)}",
                                accent = if (mpbf.currentRatio >= 1.33) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            ToolkitMode.KYC_GST -> {
                val trimmedId = kycIdentifierInput.trim().uppercase(Locale.ROOT)
                val gstCalc = FinancialToolkitEngine.computeGstBreakdown(
                    amount = gstAmountStr.toDoubleOrNull() ?: 0.0,
                    gstRatePct = gstRatePct,
                    isInclusive = gstInclusive
                )

                item {
                    LedgerCard(modifier = Modifier.testTag("kyc_validator_card")) {
                        Text("Offline GSTIN / PAN / IFSC Checksum & Registry", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = kycIdentifierInput,
                            onValueChange = { kycIdentifierInput = it.uppercase(Locale.ROOT).take(16) },
                            label = { Text("Enter 15-char GSTIN, 10-char PAN, or 11-char IFSC") },
                            placeholder = { Text("e.g., 27AABCU9603R1ZM / AABCU9603R / HDFC0000123") },
                            singleLine = true,
                            trailingIcon = {
                                if (kycIdentifierInput.isNotEmpty()) {
                                    IconButton(onClick = { kycIdentifierInput = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear identifier")
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("kyc_identifier_input")
                        )

                        Spacer(Modifier.height(8.dp))
                        if (trimmedId.isNotEmpty()) {
                            val (isValid, title, detail) = when {
                                trimmedId.length == 15 -> {
                                    val r = FinancialToolkitEngine.validateGstin(trimmedId)
                                    Triple(
                                        r.isValidFormat && r.isChecksumValid,
                                        if (r.isChecksumValid) "GSTIN Verified (${r.stateName})" else "GSTIN Check Failed",
                                        "${r.message}\nEmbedded PAN: ${r.embeddedPan.ifEmpty { "N/A" }} (${r.panEntityType})"
                                    )
                                }
                                trimmedId.length == 10 -> {
                                    val r = FinancialToolkitEngine.validatePan(trimmedId)
                                    Triple(r.isValid, if (r.isValid) "Valid PAN Structure" else "Invalid PAN", r.message)
                                }
                                trimmedId.length == 11 -> {
                                    val r = FinancialToolkitEngine.validateIfsc(trimmedId)
                                    Triple(r.isValid, if (r.isValid) r.resolvedBankName else "Invalid IFSC", r.message)
                                }
                                else -> Triple(
                                    false,
                                    "Length ${trimmedId.length} chars",
                                    "Enter 10 chars for PAN, 11 chars for RBI IFSC, or 15 chars for GSTIN."
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isValid) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isValid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                )
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(detail, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                item {
                    LedgerCard(modifier = Modifier.testTag("gst_calculator_card")) {
                        Text("GST Tax Split Calculator (CGST + SGST / IGST)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        ToolDecimalField("Invoice / Base Amount (₹)", gstAmountStr, { gstAmountStr = it }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3.0, 5.0, 12.0, 18.0, 28.0).forEach { r ->
                                FilterChip(
                                    selected = gstRatePct == r,
                                    onClick = { gstRatePct = r },
                                    label = { Text("${r.toInt()}% GST", maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Amount Includes GST (Reverse Calc)", style = MaterialTheme.typography.bodySmall)
                            Switch(checked = gstInclusive, onCheckedChange = { gstInclusive = it })
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Taxable Value",
                                value = BsaFormatters.formatCurrency(gstCalc.taxableValue, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "CGST + SGST",
                                value = "${BsaFormatters.formatCurrency(gstCalc.cgstAmount, true)} + ${BsaFormatters.formatCurrency(gstCalc.sgstAmount, true)}",
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolMetricTile(
                                label = "Total IGST (${gstRatePct.toInt()}%)",
                                value = BsaFormatters.formatCurrency(gstCalc.igstAmount, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.weight(1f)
                            )
                            ToolMetricTile(
                                label = "Total Invoice",
                                value = BsaFormatters.formatCurrency(gstCalc.totalInvoiceAmount, useCompactCurrency),
                                accent = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item {
            YvBrandEndorsementFooter()
        }
    }
}

@Composable
private fun ToolDecimalField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            onValueChange(raw.filter { it.isDigit() || it == '.' }.take(13))
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
private fun ToolMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

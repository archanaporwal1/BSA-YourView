package com.example.bsa.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.bsa.engine.*
import com.example.ui.theme.JetBrainsMono
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Compact Rank-1 Forensic Radar Strip shown inside Overview & Eligibility tab
 * with quick drill-down into Deep Analytics and 1-tap PD Query Sheet copy.
 */
@Composable
fun RankOneForensicPulseCard(
    summary: RankOneUnderwritingSummary,
    useCompactCurrency: Boolean,
    onOpenDeepForensics: () -> Unit,
    onCopyPdSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cf = summary.cashFlow
    val cb = summary.circularAndBenford
    val cm = summary.commitments
    val highPdCount = summary.pdQueries.count { it.priority == PdQueryPriority.HIGH }

    val statusColor = when {
        summary.forensicReadinessScore >= 80 -> MaterialTheme.colorScheme.secondary
        summary.forensicReadinessScore >= 60 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }

    LedgerCard(
        modifier = modifier.testTag("rank_one_forensic_pulse_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Radar,
                contentDescription = "Forensic Radar",
                tint = statusColor,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Forensic Integrity & Cash Flow Radar",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Window-Dressing • Benford's Law • Circular Trading • PD Queries",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = statusColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "${summary.forensicReadinessScore}/100",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PulseStatBox(
                label = "Core Median Bal",
                value = BsaFormatters.formatCurrency(cf.coreOperatingBalance, useCompactCurrency),
                sub = cf.windowDressingVerdict,
                accent = if (cf.windowDressingRatio >= 1.45 || cf.monthEndSpikeDetected) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.secondary
                },
                modifier = Modifier.weight(1f)
            )
            PulseStatBox(
                label = "Circular / Benford",
                value = if (cb.roundTripPairs.isEmpty()) "0 Pairs" else "${cb.roundTripPairs.size} Pairs",
                sub = if (cb.benfordSampleSize >= 25) "MAD ${String.format(Locale.ROOT, "%.2f%%", cb.benfordMadPct)}" else cb.benfordVerdict,
                accent = if (cb.roundTripPairs.isNotEmpty() || (cb.benfordSampleSize >= 25 && cb.benfordMadPct >= 2.2)) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PulseStatBox(
                label = "Undisclosed Burn",
                value = BsaFormatters.formatCurrency(cm.undisclosedLoanLikeMonthly, useCompactCurrency),
                sub = "Free Cash ${BsaFormatters.formatCurrency(cm.freeDisposableCashMonthly, useCompactCurrency)}/m",
                accent = if (cm.undisclosedLoanLikeMonthly > 0.0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            PulseStatBox(
                label = "PD Action Items",
                value = "${summary.pdQueries.size} Queries",
                sub = if (highPdCount > 0) "$highPdCount High Priority" else "Standard Verification",
                accent = if (highPdCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenDeepForensics,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("open_deep_forensics_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.QueryStats, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Inspect Forensics", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = onCopyPdSheet,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("copy_pd_queries_quick_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy PD Sheet", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * 1. Cash Flow Volatility, Seasonality & ABB Window-Dressing Card with EOD Sparkline Canvas.
 */
@Composable
fun CashFlowWindowDressingCard(
    data: CashFlowForensicsResult,
    useCompactCurrency: Boolean,
    modifier: Modifier = Modifier
) {
    val wdColor = when {
        data.monthEndSpikeDetected || data.windowDressingRatio >= 1.45 -> MaterialTheme.colorScheme.error
        data.windowDressingRatio >= 1.22 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondary
    }
    val lineColor = MaterialTheme.colorScheme.primary
    val baselineColor = MaterialTheme.colorScheme.secondary
    val stressColor = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    LedgerCard(modifier = modifier.testTag("cash_flow_window_dressing_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Timeline,
                contentDescription = null,
                tint = lineColor,
                modifier = Modifier.size(21.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cash Flow & Window-Dressing Radar",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Daily EOD Liquidity Sparkline vs Core Operating Floor",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = wdColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = String.format(Locale.ROOT, "%.2fx Skew", data.windowDressingRatio),
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = wdColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (data.dailyEodSeries.size >= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LegendDot("Daily EOD Bal", lineColor)
                LegendDot("Core Median", baselineColor)
                LegendDot("Stress Line", stressColor)
            }
            Spacer(Modifier.height(8.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .testTag("daily_eod_sparkline_canvas")
            ) {
                val points = data.dailyEodSeries
                val minVal = min(points.minOf { it.balance }, data.stressThresholdAmount)
                val maxVal = max(points.maxOf { it.balance }, data.coreOperatingBalance)
                val span = (maxVal - minVal).coerceAtLeast(1.0)

                fun yFor(value: Double): Float {
                    val norm = ((value - minVal) / span).toFloat().coerceIn(0f, 1f)
                    return size.height - 10.dp.toPx() - norm * (size.height - 20.dp.toPx())
                }

                // Grid baseline
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height - 4.dp.toPx()),
                    end = Offset(size.width, size.height - 4.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )

                // Core Operating Median dashed line
                val coreY = yFor(data.coreOperatingBalance)
                drawLine(
                    color = baselineColor.copy(alpha = 0.75f),
                    start = Offset(0f, coreY),
                    end = Offset(size.width, coreY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                // Stress threshold dashed line
                val stressY = yFor(data.stressThresholdAmount)
                drawLine(
                    color = stressColor.copy(alpha = 0.7f),
                    start = Offset(0f, stressY),
                    end = Offset(size.width, stressY),
                    strokeWidth = 1.3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )

                val stepX = size.width / (points.size - 1).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val y = yFor(pt.balance)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height - 4.dp.toPx())
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo((points.size - 1) * stepX, size.height - 4.dp.toPx())
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.24f), lineColor.copy(alpha = 0.02f))
                    )
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Highlight dip points below stress threshold
                points.forEachIndexed { idx, pt ->
                    if (pt.balance < data.stressThresholdAmount) {
                        drawCircle(
                            color = stressColor,
                            radius = 3.2.dp.toPx(),
                            center = Offset(idx * stepX, yFor(pt.balance))
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PulseStatBox(
                    label = "Checkpoint ABB (2/10/20/End)",
                    value = BsaFormatters.formatCurrency(data.checkpointAvgBalance, useCompactCurrency),
                    sub = "vs Non-Ckpt ${BsaFormatters.formatCurrency(data.nonCheckpointMedianBalance, useCompactCurrency)}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                PulseStatBox(
                    label = "Window-Dressing Verdict",
                    value = data.windowDressingVerdict,
                    sub = if (data.monthEndSpikeCount > 0) "${data.monthEndSpikeCount} spike-drain month(s)" else "Organic daily progression",
                    accent = wdColor,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PulseStatBox(
                    label = "Turnover Seasonality (CV%)",
                    value = "${String.format(Locale.ROOT, "%.1f%%", data.monthlyTurnoverCvPct)} (${data.seasonalityVerdict})",
                    sub = "Peak-to-Trough ${String.format(Locale.ROOT, "%.2fx", data.peakToTroughRatio)}",
                    accent = if (data.monthlyTurnoverCvPct >= 40.0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                PulseStatBox(
                    label = "Low-Cushion Stress Days",
                    value = "${data.lowCushionStressDays} / ${data.totalObservedDays}d",
                    sub = data.salaryCadenceLabel,
                    accent = if (data.lowCushionStressDays > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 2. Circular Trading, Rapid Pass-Through & Benford's Law First-Digit Audit Card.
 */
@Composable
fun BenfordAndCircularRadarCard(
    data: CircularAndBenfordResult,
    useCompactCurrency: Boolean,
    modifier: Modifier = Modifier
) {
    var showEvidence by remember(data) {
        mutableStateOf(data.roundTripPairs.isNotEmpty() || data.passThroughEvents.isNotEmpty())
    }
    val benfordColor = when {
        data.benfordSampleSize < 25 -> MaterialTheme.colorScheme.onSurfaceVariant
        data.benfordMadPct <= 1.8 -> MaterialTheme.colorScheme.secondary
        data.benfordMadPct <= 2.4 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val barColor = MaterialTheme.colorScheme.primary
    val expectedCurveColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    LedgerCard(modifier = modifier.testTag("benford_and_circular_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = benfordColor,
                modifier = Modifier.size(21.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Circular Trading & Benford's Law Audit",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Round-Tripping • 48h Pass-Through • First-Digit Conformity",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = benfordColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (data.benfordSampleSize >= 25) {
                        "MAD ${String.format(Locale.ROOT, "%.2f%%", data.benfordMadPct)}"
                    } else {
                        "N=${data.benfordSampleSize}"
                    },
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = benfordColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Summary metrics row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PulseStatBox(
                label = "Same-Party Round Trips",
                value = "${data.roundTripPairs.size} Pair(s)",
                sub = "Within 7d & +/-2.5%",
                accent = if (data.roundTripPairs.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            PulseStatBox(
                label = "48h Pass-Through (>=1L)",
                value = "${data.passThroughEvents.size} Event(s)",
                sub = ">= 90% rapid exit",
                accent = if (data.passThroughEvents.isNotEmpty()) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Benford Digits (1–9): ${data.benfordVerdict}",
                style = MaterialTheme.typography.labelMedium,
                color = benfordColor,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot("Observed %", barColor)
                LegendDot("Benford Norm", expectedCurveColor)
            }
        }

        Spacer(Modifier.height(8.dp))
        val maxPct = max(
            35.0,
            data.benfordDigits.maxOfOrNull { max(it.observedPct, it.expectedPct) } ?: 35.0
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .testTag("benford_chart_canvas")
        ) {
            val count = data.benfordDigits.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.48f).coerceAtMost(24.dp.toPx())
            drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())

            val normPath = Path()
            data.benfordDigits.forEachIndexed { idx, stat ->
                val cx = slotW * idx + slotW / 2f
                val obsH = ((stat.observedPct / maxPct) * (size.height - 10.dp.toPx())).toFloat().coerceAtLeast(2f)
                val expY = size.height - ((stat.expectedPct / maxPct) * (size.height - 10.dp.toPx())).toFloat()

                drawRoundRect(
                    color = barColor.copy(alpha = 0.85f),
                    topLeft = Offset(cx - barW / 2f, size.height - obsH),
                    size = Size(barW, obsH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                if (idx == 0) normPath.moveTo(cx, expY) else normPath.lineTo(cx, expY)
            }
            drawPath(
                path = normPath,
                color = expectedCurveColor,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
            data.benfordDigits.forEachIndexed { idx, stat ->
                val cx = slotW * idx + slotW / 2f
                val expY = size.height - ((stat.expectedPct / maxPct) * (size.height - 10.dp.toPx())).toFloat()
                drawCircle(color = expectedCurveColor, radius = 3.2.dp.toPx(), center = Offset(cx, expY))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            data.benfordDigits.forEach { stat ->
                Text(
                    text = "${stat.digit}",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
            }
        }

        if (data.roundTripPairs.isNotEmpty() || data.passThroughEvents.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { showEvidence = !showEvidence },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (showEvidence) "Hide Forensic Pair Evidence" else "Inspect Forensic Pair Evidence",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Icon(
                    imageVector = if (showEvidence) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Toggle forensic pair evidence"
                )
            }

            AnimatedVisibility(visible = showEvidence) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    data.roundTripPairs.take(5).forEach { rt ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(9.dp)) {
                                Text(
                                    text = "Round-Trip: ${rt.counterparty} (${rt.daysApart}d apart)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = "Cr ${BsaFormatters.formatCurrency(rt.creditAmount, useCompactCurrency)} (${rt.creditDate}) <-> Dr ${BsaFormatters.formatCurrency(rt.debitAmount, useCompactCurrency)} (${rt.debitDate})",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    data.passThroughEvents.take(5).forEach { pt ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(9.dp)) {
                                Text(
                                    text = "Pass-Through (${pt.displayDate}): ${pt.sourceNarration}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Inflow ${BsaFormatters.formatCurrency(pt.inflowAmount, useCompactCurrency)} -> 48h Outflow ${BsaFormatters.formatCurrency(pt.rapidOutflowAmount, useCompactCurrency)} (${String.format(Locale.ROOT, "%.0f%%", pt.passThroughPct)})",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3. Hidden / Undisclosed Recurring Obligations & Committed Monthly Burn Card.
 */
@Composable
fun HiddenCommitmentsBurnCard(
    data: RecurringCommitmentsResult,
    useCompactCurrency: Boolean,
    modifier: Modifier = Modifier
) {
    val undisclosedColor = if (data.undisclosedLoanLikeMonthly > 0.0) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.secondary
    }
    val surplusColor = if (data.freeDisposableCashMonthly > 0.0) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.error
    }

    LedgerCard(modifier = modifier.testTag("hidden_commitments_burn_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Repeat,
                contentDescription = null,
                tint = undisclosedColor,
                modifier = Modifier.size(21.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Undisclosed Obligations & Monthly Burn",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Detects off-EMI recurring debits & true free cash surplus",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PulseStatBox(
                label = "Declared Bank EMI/m",
                value = BsaFormatters.formatCurrency(data.declaredEmiMonthly, useCompactCurrency),
                sub = "Tagged Loan / EMI",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            PulseStatBox(
                label = "Undisclosed Loan/Chit/m",
                value = BsaFormatters.formatCurrency(data.undisclosedLoanLikeMonthly, useCompactCurrency),
                sub = "Monthly recurring cadence",
                accent = undisclosedColor,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PulseStatBox(
                label = "Fixed Operating Burn/m",
                value = BsaFormatters.formatCurrency(data.fixedOperatingMonthly, useCompactCurrency),
                sub = "Rent, Payroll, Utilities",
                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            PulseStatBox(
                label = "Free Disposable Surplus/m",
                value = BsaFormatters.formatCurrency(data.freeDisposableCashMonthly, useCompactCurrency),
                sub = "After ${BsaFormatters.formatCurrency(data.totalCommittedMonthlyBurn, useCompactCurrency)} burn",
                accent = surplusColor,
                modifier = Modifier.weight(1f)
            )
        }

        if (data.items.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            data.items.take(6).forEach { item ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.partyOrLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.kind.label} • ${item.cadenceDescription}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${BsaFormatters.formatCurrency(item.medianAmount, useCompactCurrency)}/m",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (item.kind == CommitmentKind.UNDISCLOSED_LOAN_OR_CHIT) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 4. Auto-Generated Credit Officer PD Queries & Verification Checklist Card.
 */
@Composable
fun AutoPdQueriesCard(
    queries: List<UnderwriterPdQuery>,
    onCopyPdSheet: () -> Unit,
    onSharePdSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    var checkedIds by remember(queries) { mutableStateOf(emptySet<String>()) }

    LedgerCard(modifier = modifier.testTag("auto_pd_queries_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Checklist,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Credit Officer PD Queries (${queries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Auto-generated Personal Discussion & document checklist",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        queries.forEach { q ->
            val checked = q.id in checkedIds
            val prioColor = when (q.priority) {
                PdQueryPriority.HIGH -> MaterialTheme.colorScheme.error
                PdQueryPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
                PdQueryPriority.INFO -> MaterialTheme.colorScheme.secondary
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (checked) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                },
                border = BorderStroke(1.dp, prioColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .minimumInteractiveComponentSize()
                    .clickable {
                        checkedIds = if (checked) checkedIds - q.id else checkedIds + q.id
                    }
                    .testTag("pd_query_item_${q.id}")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            checkedIds = if (isChecked) checkedIds + q.id else checkedIds - q.id
                        }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = prioColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = q.priority.label,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = prioColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = q.category,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = q.question,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Why: ${q.rationale}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCopyPdSheet,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("copy_pd_sheet_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy PD Sheet", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onSharePdSheet,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("share_pd_sheet_button")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share PD Sheet", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * 5. Holiday Branch Entry & Entity KYC/Tax Identifier Footprint Audit Card.
 */
@Composable
fun EntityAndHolidayAuditCard(
    holidayAlerts: List<WeekendHolidayAlert>,
    footprint: ReportIdentifiersFootprint,
    useCompactCurrency: Boolean,
    modifier: Modifier = Modifier
) {
    val totalEntities = footprint.detectedGstins.size +
        footprint.detectedPans.size +
        footprint.detectedIfscs.size +
        footprint.uniqueUpiHandles.size
    val alertAccent = if (holidayAlerts.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary

    LedgerCard(modifier = modifier.testTag("entity_and_holiday_audit_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Badge,
                contentDescription = null,
                tint = alertAccent,
                modifier = Modifier.size(21.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Holiday Branch & Entity KYC Footprint",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Sunday/Holiday Branch Entries & Auto-Scanned GSTIN/PAN/IFSC/UPI",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = alertAccent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (holidayAlerts.isEmpty()) "0 Holiday Flags" else "${holidayAlerts.size} Alert(s)",
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = alertAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (holidayAlerts.isEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
            ) {
                Text(
                    text = "Clean: No high-value non-electronic branch cash/cheque entries dated on Sundays or Fixed National Holidays.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(9.dp)
                )
            }
        } else {
            holidayAlerts.take(5).forEach { alert ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                ) {
                    Column(modifier = Modifier.padding(9.dp)) {
                        Text(
                            text = "${alert.displayDate} (${alert.reason}) • ${BsaFormatters.formatCurrency(alert.amount, useCompactCurrency)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = alert.description,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "Statement Entity Identifiers Found ($totalEntities)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        if (totalEntities == 0) {
            Text(
                text = "No embedded GSTIN, PAN, counterparty IFSC, or UPI VPAs surfaced in statement narrations.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                footprint.detectedGstins.forEach { g ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
                        Text(
                            text = "GSTIN ${g.input} • ${g.stateName} • ${if (g.isChecksumValid) "Checksum OK" else "Checksum Alert"}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth().padding(8.dp)
                        )
                    }
                }
                footprint.detectedPans.forEach { p ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
                        Text(
                            text = "PAN ${p.input} • ${p.holderTypeName}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth().padding(8.dp)
                        )
                    }
                }
                footprint.detectedIfscs.forEach { i ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
                        Text(
                            text = "IFSC ${i.input} • ${i.resolvedBankName}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth().padding(8.dp)
                        )
                    }
                }
                if (footprint.uniqueUpiHandles.isNotEmpty()) {
                    Text(
                        text = "UPI Handles: ${footprint.uniqueUpiHandles.joinToString(", ")}",
                        fontFamily = JetBrainsMono,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * 6. Side-by-Side Case Comparison Modal Dialog for saved cases.
 */
@Composable
fun CaseComparisonDialog(
    comparison: CaseComparisonResult,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 680.dp)
                .heightIn(max = 680.dp)
                .testTag("case_comparison_dialog"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Side-by-Side Case Comparison",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_comparison_dialog_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close comparison")
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("CASE A (Baseline)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(comparison.baselineApplicant, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${comparison.baselineBank} • ${comparison.baselinePeriod}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("CASE B (Target)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(comparison.targetApplicant, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${comparison.targetBank} • ${comparison.targetPeriod}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = comparison.summaryNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    comparison.metrics.forEach { m ->
                        val deltaColor = when (m.isImprovement) {
                            true -> MaterialTheme.colorScheme.secondary
                            false -> MaterialTheme.colorScheme.error
                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = m.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Delta: ${m.deltaDisplay}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = deltaColor
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "A: ${m.baselineDisplay}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "B: ${m.targetDisplay}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun PulseStatBox(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

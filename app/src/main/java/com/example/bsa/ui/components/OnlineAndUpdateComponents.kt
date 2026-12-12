package com.example.bsa.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.bsa.model.OfflineVsOnlineDiff
import com.example.bsa.model.OnlineEnrichmentSummary
import com.example.ui.theme.JetBrainsMono

/**
 * Dashboard card showing Connectivity-Aware Hybrid Online Accuracy enrichment results,
 * live Offline Baseline vs Online Hybrid diff metrics, Deep Cloud Credit Synthesis,
 * and an interactive Offline-vs-Online capabilities comparison matrix with live re-run switch.
 */
@Composable
fun OnlineEnrichmentSummaryCard(
    enrichment: OnlineEnrichmentSummary,
    isDeviceOnline: Boolean = false,
    cloudAiAssistEnabled: Boolean = false,
    useCompactCurrency: Boolean = true,
    onSwitchProcessingMode: ((strictOffline: Boolean) -> Unit)? = null,
    onEnableCloudAiAssist: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val active = enrichment.usedOnlineBoost
    val accent = if (active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
    val badgeBg = if (active) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = if (active) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    var showCapabilitiesMatrix by remember { mutableStateOf(false) }

    LedgerCard(modifier = modifier.testTag("online_enrichment_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (active) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Processing Accuracy Engine",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = enrichment.modeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(shape = RoundedCornerShape(16.dp), color = badgeBg) {
                Text(
                    text = if (active) "HYBRID" else "OFFLINE",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        enrichment.accountIfscInfo?.let { info ->
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RBI Verified IFSC: ${info.ifsc}",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (info.micr.isNotBlank()) {
                            Text(
                                text = "MICR ${info.micr}",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${info.bank} — ${listOf(info.branch, info.city, info.state).filter { it.isNotBlank() }.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val rails = buildList {
                        if (info.rtgs) add("RTGS")
                        if (info.neft) add("NEFT")
                        if (info.imps) add("IMPS")
                        if (info.upi) add("UPI")
                    }
                    if (rails.isNotEmpty()) {
                        Text(
                            text = "Verified Rails: ${rails.joinToString(" • ")}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        if (active) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniStatPill(
                    label = "IFSCs",
                    value = "${enrichment.resolvedCounterpartyIfscCount}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatPill(
                    label = "UPI VPAs",
                    value = "${enrichment.resolvedUpiHandlesCount}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatPill(
                    label = "Enriched",
                    value = "${enrichment.enrichedTransactionsCount}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatPill(
                    label = "Holidays",
                    value = "${enrichment.verifiedHolidayCount}",
                    modifier = Modifier.weight(1f)
                )
            }
            if (enrichment.merchantKeywordsEnrichedCount > 0 ||
                enrichment.aiRecoveredRowsCount > 0 ||
                enrichment.aiReclassifiedCount > 0
            ) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Complex Boost: ${enrichment.merchantKeywordsEnrichedCount} merchant/statutory rules • ${enrichment.aiReclassifiedCount} AI narrations • ${enrichment.aiRecoveredRowsCount} layout rows",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        // Deep Cloud Credit Risk Synthesis Card (when AI opted in & online)
        if (enrichment.deepCashflowDiagnosis.isNotBlank() || enrichment.deepSectorClassification.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Deep Cloud Credit Synthesis",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (enrichment.deepConfidenceLevel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondary
                            ) {
                                Text(
                                    text = "${enrichment.deepConfidenceLevel.uppercase()} CONF.",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (enrichment.deepSectorClassification.isNotBlank()) {
                        Text(
                            text = "Sector: ${enrichment.deepSectorClassification}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (enrichment.deepCashflowDiagnosis.isNotBlank()) {
                        Text(
                            text = enrichment.deepCashflowDiagnosis,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (enrichment.deepPositiveStrengths.isNotEmpty()) {
                        Text(
                            text = "Strengths: ${enrichment.deepPositiveStrengths.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (enrichment.deepRiskSignals.isNotEmpty()) {
                        Text(
                            text = "Risk Signals: ${enrichment.deepRiskSignals.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (enrichment.deepRecommendedCovenants.isNotEmpty()) {
                        Text(
                            text = "Recommended Covenants: ${enrichment.deepRecommendedCovenants.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Live Offline Baseline vs Online Hybrid Diff Matrix
        enrichment.offlineVsOnlineDiff?.let { diff ->
            Spacer(Modifier.height(10.dp))
            OfflineVsOnlineLiveDiffPanel(
                diff = diff,
                usedOnlineBoost = active,
                useCompactCurrency = useCompactCurrency
            )
        }

        if (enrichment.cloudAiStatusNote.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = enrichment.cloudAiStatusNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Expandable Offline Mode vs Online Hybrid Mode Capabilities Comparison
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { showCapabilitiesMatrix = !showCapabilitiesMatrix }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Offline Mode vs Online Hybrid Mode Differences",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (showCapabilitiesMatrix) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = "Toggle offline vs online comparison",
                tint = MaterialTheme.colorScheme.primary
            )
        }

        AnimatedVisibility(visible = showCapabilitiesMatrix) {
            OfflineVsOnlineCapabilitiesTable(
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        // Live Mode Switch & Opt-In Actions
        if (onSwitchProcessingMode != null || (isDeviceOnline && !cloudAiAssistEnabled && onEnableCloudAiAssist != null)) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onSwitchProcessingMode != null) {
                    if (active) {
                        YourViewOutlinedButton(
                            text = "Re-Run Strictly Offline (Compare Mode)",
                            icon = Icons.Filled.CloudOff,
                            onClick = { onSwitchProcessingMode(true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("switch_to_offline_mode_button")
                        )
                    } else if (isDeviceOnline) {
                        YourViewSecondaryButton(
                            text = "Re-Run with Online Hybrid Complex Mode",
                            icon = Icons.Filled.CloudSync,
                            onClick = { onSwitchProcessingMode(false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("switch_to_online_mode_button")
                        )
                    }
                }
                if (isDeviceOnline && !cloudAiAssistEnabled && onEnableCloudAiAssist != null) {
                    TextButton(
                        onClick = onEnableCloudAiAssist,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("enable_cloud_ai_from_dashboard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Enable Opt-In Cloud AI Narration & Deep Credit Synthesis")
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineVsOnlineLiveDiffPanel(
    diff: OfflineVsOnlineDiff,
    usedOnlineBoost: Boolean,
    useCompactCurrency: Boolean
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag("offline_vs_online_diff_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Diff: Offline Baseline vs Active Output",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (usedOnlineBoost) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ) {
                    Text(
                        text = if (usedOnlineBoost) "ENRICHED" else "BASELINE",
                        fontFamily = JetBrainsMono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (usedOnlineBoost) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Column headers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Metric",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.35f)
                )
                Text(
                    text = "Offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.95f)
                )
                Text(
                    text = if (usedOnlineBoost) "Online" else "Active",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (usedOnlineBoost) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.95f)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            DiffMetricRow(
                label = "Uncategorized (Others)",
                offlineVal = "${diff.offlineOthersCount}",
                onlineVal = "${diff.onlineOthersCount}",
                changed = diff.offlineOthersCount != diff.onlineOthersCount,
                highlightColor = MaterialTheme.colorScheme.secondary
            )
            DiffMetricRow(
                label = "Identified Parties",
                offlineVal = "${diff.offlineIdentifiedPartiesCount}",
                onlineVal = "${diff.onlineIdentifiedPartiesCount}",
                changed = diff.offlineIdentifiedPartiesCount != diff.onlineIdentifiedPartiesCount,
                highlightColor = MaterialTheme.colorScheme.secondary
            )
            DiffMetricRow(
                label = "Self / Contra Flags",
                offlineVal = "${diff.offlineSelfTransfersCount}",
                onlineVal = "${diff.onlineSelfTransfersCount}",
                changed = diff.offlineSelfTransfersCount != diff.onlineSelfTransfersCount,
                highlightColor = MaterialTheme.colorScheme.primary
            )
            DiffMetricRow(
                label = "Holiday Alerts",
                offlineVal = "${diff.offlineHolidayFlaggedCount}",
                onlineVal = "${diff.onlineHolidayFlaggedCount}",
                changed = diff.offlineHolidayFlaggedCount != diff.onlineHolidayFlaggedCount,
                highlightColor = MaterialTheme.colorScheme.tertiary
            )
            DiffMetricRow(
                label = "Net True BTO",
                offlineVal = BsaFormatters.formatCurrency(diff.offlineNetTrueBto, useCompactCurrency),
                onlineVal = BsaFormatters.formatCurrency(diff.onlineNetTrueBto, useCompactCurrency),
                changed = kotlin.math.abs(diff.offlineNetTrueBto - diff.onlineNetTrueBto) >= 1.0,
                highlightColor = MaterialTheme.colorScheme.primary
            )
            DiffMetricRow(
                label = "Credit Score",
                offlineVal = "${diff.offlineCreditHealthScore}/100",
                onlineVal = "${diff.onlineCreditHealthScore}/100",
                changed = diff.offlineCreditHealthScore != diff.onlineCreditHealthScore,
                highlightColor = MaterialTheme.colorScheme.primary
            )
            DiffMetricRow(
                label = "Primary Eligibility",
                offlineVal = BsaFormatters.formatCurrency(diff.offlinePrimaryEligibility, useCompactCurrency),
                onlineVal = BsaFormatters.formatCurrency(diff.onlinePrimaryEligibility, useCompactCurrency),
                changed = kotlin.math.abs(diff.offlinePrimaryEligibility - diff.onlinePrimaryEligibility) >= 1.0,
                highlightColor = MaterialTheme.colorScheme.secondary
            )

            if (diff.enhancementsApplied.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                diff.enhancementsApplied.forEach { line ->
                    Text(
                        text = "• $line",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DiffMetricRow(
    label: String,
    offlineVal: String,
    onlineVal: String,
    changed: Boolean,
    highlightColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.35f)
        )
        Text(
            text = offlineVal,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(0.95f)
        )
        Text(
            text = onlineVal,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            fontWeight = if (changed) FontWeight.Bold else FontWeight.Medium,
            color = if (changed) highlightColor else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(0.95f)
        )
    }
}

/**
 * Reusable structured matrix showing the exact architectural differences between
 * 100% Offline Deterministic Mode and Online Hybrid Complex Mode.
 */
@Composable
fun OfflineVsOnlineCapabilitiesTable(modifier: Modifier = Modifier) {
    val rows = remember {
        listOf(
            Triple(
                "PDF & Layout Parsing",
                "100% on-device PDFBox parser (130+ RBI banks & Universal any-bank formats).",
                "On-device PDFBox + AI layout recovery when non-standard PDFs yield 0 rows."
            ),
            Triple(
                "Bank & IFSC Resolution",
                "Offline pattern match on bank name & IFSC prefix codes.",
                "Live RBI IFSC API verification for up to 40 counterparty IFSCs + branch MICR, state, RTGS/NEFT/UPI rails."
            ),
            Triple(
                "UPI & Narration Enrichment",
                "Local regex taxonomy, cheque bounce, EMI & fuzzy self-transfer matching.",
                "Adds 22+ UPI VPA PSP handle bank resolution, merchant/gateway/statutory rules & 105-row Cloud AI reclassification."
            ),
            Triple(
                "Bank Holiday Fraud Check",
                "Fixed Indian national holidays & Sundays offline.",
                "Live national + branch-state RBI/gazetted holiday API calendar per year."
            ),
            Triple(
                "Credit Synthesis & Privacy",
                "100% air-gapped; zero bytes leave your phone.",
                "Optional opt-in Deep Cloud Credit Risk Diagnosis, sector detection & covenants via Firebase AI Logic."
            )
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "OFFLINE DETERMINISTIC",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "ONLINE HYBRID COMPLEX",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            rows.forEachIndexed { idx, (feature, offlineDesc, onlineDesc) ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = feature,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = offlineDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = onlineDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

/**
 * Explicit opt-in consent modal shown before enabling optional Cloud Smart Assist (default OFF),
 * satisfying Google Play User Data & Financial Data Safety disclosure requirements.
 */
@Composable
fun CloudAiConsentDialog(
    onConfirmEnable: () -> Unit,
    onViewPrivacyPolicy: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("cloud_ai_consent_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.PrivacyTip,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.cloud_ai_consent_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.cloud_ai_consent_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = stringResource(R.string.cloud_ai_consent_guarantees),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                TextButton(
                    onClick = onViewPrivacyPolicy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("consent_privacy_policy_button")
                ) {
                    Text(stringResource(R.string.btn_view_privacy_policy))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmEnable,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_cloud_ai_consent")
            ) {
                Text(stringResource(R.string.btn_enable_cloud_assist))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(stringResource(R.string.btn_keep_offline_only))
            }
        }
    )
}

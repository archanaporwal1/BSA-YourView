package com.example.bsa.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.bsa.model.OnlineEnrichmentSummary
import com.example.ui.theme.JetBrainsMono

/**
 * Dashboard card showing Connectivity-Aware Hybrid Online Accuracy enrichment results:
 * Verified RBI IFSC Bank/Branch/State/MICR, counterparty IFSCs resolved, Cloud Smart Assist
 * layout/narration refinement counts, and synced Indian bank holidays for Trigger #3.
 */
@Composable
fun OnlineEnrichmentSummaryCard(
    enrichment: OnlineEnrichmentSummary,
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
                    label = "IFSCs Resolved",
                    value = "${enrichment.resolvedCounterpartyIfscCount}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatPill(
                    label = "Txns Enriched",
                    value = "${enrichment.enrichedTransactionsCount}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatPill(
                    label = "Holidays Synced",
                    value = "${enrichment.verifiedHolidayCount}",
                    modifier = Modifier.weight(1f)
                )
            }
            if (enrichment.aiRecoveredRowsCount > 0 || enrichment.aiReclassifiedCount > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Smart Assist: ${enrichment.aiRecoveredRowsCount} layout row(s) recovered • ${enrichment.aiReclassifiedCount} ambiguous narration(s) refined",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        if (enrichment.cloudAiStatusNote.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = enrichment.cloudAiStatusNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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

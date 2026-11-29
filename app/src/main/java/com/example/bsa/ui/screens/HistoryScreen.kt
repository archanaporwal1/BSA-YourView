package com.example.bsa.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bsa.data.SavedCaseSummary
import com.example.bsa.model.ForensicStatus
import com.example.bsa.ui.components.BsaFormatters
import com.example.bsa.ui.components.ForensicStatusPill
import com.example.bsa.ui.components.LedgerCard
import com.example.bsa.ui.components.YvBrandEndorsementFooter
import com.example.bsa.ui.components.YvBrandLogoBadge

@Composable
fun HistoryScreen(
    cases: List<SavedCaseSummary>,
    onOpenCase: (String) -> Unit,
    onDeleteCase: (String) -> Unit,
    onCompareCases: (String, String) -> Unit = { _, _ -> },
    isLoadingComparison: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isCompareMode by remember { mutableStateOf(false) }
    var selectedCompareIds by remember { mutableStateOf<List<String>>(emptyList()) }

    if (cases.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            LedgerCard(modifier = Modifier.widthIn(max = 460.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    YvBrandLogoBadge(size = 56.dp, cornerRadius = 14.dp)
                    Text(
                        text = stringResource(R.string.empty_history_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = stringResource(R.string.empty_history_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    YvBrandEndorsementFooter()
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Offline Underwriting Cases (${cases.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (cases.size >= 2) {
                    FilledTonalButton(
                        onClick = {
                            isCompareMode = !isCompareMode
                            selectedCompareIds = emptyList()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("compare_cases_toggle")
                    ) {
                        Icon(
                            imageVector = if (isCompareMode) Icons.Filled.Close else Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isCompareMode) "Cancel Compare" else "Compare 2 Cases")
                    }
                }
            }
        }

        if (isCompareMode) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when (selectedCompareIds.size) {
                                0 -> "Select Case A (Baseline) and Case B (Target)"
                                1 -> "Case A selected. Tap Case B to compare."
                                else -> "Ready to compare Case A vs Case B"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = selectedCompareIds.size == 2 && !isLoadingComparison,
                            onClick = {
                                if (selectedCompareIds.size == 2) {
                                    onCompareCases(selectedCompareIds[0], selectedCompareIds[1])
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("compare_selected_button")
                        ) {
                            Text(if (isLoadingComparison) "Loading…" else "Compare (${selectedCompareIds.size}/2)")
                        }
                    }
                }
            }
        }

        items(cases, key = { it.reportId }) { item ->
            val status = runCatching { ForensicStatus.valueOf(item.forensicStatus) }
                .getOrDefault(ForensicStatus.VERIFIED)
            val selIdx = selectedCompareIds.indexOf(item.reportId)
            val isSelected = selIdx >= 0

            LedgerCard(
                modifier = Modifier
                    .clickable {
                        if (isCompareMode) {
                            selectedCompareIds = when {
                                isSelected -> selectedCompareIds - item.reportId
                                selectedCompareIds.size < 2 -> selectedCompareIds + item.reportId
                                else -> listOf(selectedCompareIds[1], item.reportId)
                            }
                        } else {
                            onOpenCase(item.reportId)
                        }
                    }
                    .testTag("history_case_card_${item.reportId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.applicantId} • ${item.holderName}",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.bankName} • ${item.accountNumber}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isCompareMode && isSelected) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = if (selIdx == 0) "Case A" else "Case B",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        ForensicStatusPill(status)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "${item.productType} (${item.facilityType}) • ${item.statementPeriod}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${item.transactionCount} txns • ${item.flaggedCount} flag(s) • ${BsaFormatters.formatTimestamp(item.generatedAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!isCompareMode) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onOpenCase(item.reportId) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Filled.FolderOpen,
                                    contentDescription = "Open case report",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { onDeleteCase(item.reportId) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_case),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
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

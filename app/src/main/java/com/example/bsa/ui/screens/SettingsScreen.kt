package com.example.bsa.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.bsa.model.AppSettings
import com.example.bsa.model.ThemeMode
import com.example.bsa.ui.components.CloudAiConsentDialog
import com.example.bsa.ui.components.LedgerCard
import com.example.bsa.ui.components.OfflineVsOnlineCapabilitiesTable
import com.example.bsa.ui.components.YourViewDangerButton
import com.example.bsa.ui.components.YourViewOutlinedButton
import com.example.bsa.ui.components.YourViewSecondaryButton
import com.example.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    savedCaseCount: Int,
    isDeviceOnline: Boolean,
    currentAppVersion: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onStrictForensicChange: (Boolean) -> Unit,
    onAutoSuppressOdChange: (Boolean) -> Unit,
    onFuzzyThresholdChange: (Int) -> Unit,
    onCompactCurrencyChange: (Boolean) -> Unit,
    onOnlineBoostChange: (Boolean) -> Unit,
    onCloudAiAssistChange: (Boolean) -> Unit,
    onOpenPlayStoreUpdates: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenTermsOfService: () -> Unit = {},
    onOpenHelpGuide: () -> Unit = {},
    onContactSupport: () -> Unit = {},
    onOpenExcelConfig: () -> Unit,
    onClearAllCases: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var showCloudAiConsentDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Appearance & Display Mode
            LedgerCard {
                SectionHeading(
                    icon = Icons.Filled.Palette,
                    title = "Appearance & Display"
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Color Theme Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = settings.themeMode == mode
                        val icon = when (mode) {
                            ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Filled.LightMode
                            ThemeMode.DARK -> Icons.Filled.DarkMode
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onThemeModeChange(mode) }
                                .testTag("theme_mode_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                SettingSwitchRow(
                    title = "Compact INR Display",
                    description = "Format KPI totals as ₹12.45 L / ₹1.20 Cr instead of full ₹12,45,000.00 figures.",
                    checked = settings.useCompactCurrency,
                    onCheckedChange = onCompactCurrencyChange,
                    testTag = "setting_compact_currency"
                )
            }

            // 1b. 18-Tab Excel Output Configuration Card
            LedgerCard {
                val excelCfg = settings.excelExportConfig
                val activeCols = excelCfg.activeLedgerColumnHeaders().size
                SectionHeading(
                    icon = Icons.Filled.TableChart,
                    title = "18-Tab Excel Output Configuration"
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Customize preferred date formats, ledger columns, split Debit/Credit layout, live Excel formulas, and header freeze panes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "Date: ${excelCfg.dateFormat.sampleDisplay} (${excelCfg.dateFormat.pattern}) • $activeCols Ledger Cols • ${if (excelCfg.includeFormulas) "=SUM() Live" else "Static Values"} • Top ${excelCfg.topTransactionsLimit}",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                YourViewSecondaryButton(
                    text = "Configure Excel Columns & Date",
                    icon = Icons.Filled.Tune,
                    onClick = onOpenExcelConfig,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_excel_config")
                )
            }

            // 1c. Connectivity-Aware Online Hybrid Accuracy Boost
            LedgerCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Online Accuracy Boost",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isDeviceOnline) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = if (isDeviceOnline) "ONLINE" else "OFFLINE",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (isDeviceOnline) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Live RBI IFSC & Bank Holiday Boost",
                    description = "When internet is active, verify account & counterparty IFSCs against RBI master data and sync state-specific Indian bank holidays. Falls back 100% offline automatically.",
                    checked = settings.onlineAccuracyBoostEnabled,
                    onCheckedChange = onOnlineBoostChange,
                    testTag = "setting_online_boost"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                SettingSwitchRow(
                    title = "Cloud Smart Layout & Narration Assist",
                    description = "Off by default. Requires opt-in consent; when online, sends only uncategorized narration snippets via Firebase AI Logic to improve classification.",
                    checked = settings.cloudAiAssistEnabled && settings.onlineAccuracyBoostEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            showCloudAiConsentDialog = true
                        } else {
                            onCloudAiAssistChange(false)
                        }
                    },
                    testTag = "setting_cloud_ai_assist"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = "Offline vs Online Hybrid Engine Differences",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                OfflineVsOnlineCapabilitiesTable()
            }

            // 1d. Google Play Store Updates Card (Compliant Store-Managed Updates)
            LedgerCard {
                SectionHeading(
                    icon = Icons.Filled.SystemUpdate,
                    title = "App Updates"
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Installed Version: $currentAppVersion • Updates for BSA-YourView are delivered and verified exclusively through Google Play Store.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                YourViewOutlinedButton(
                    text = stringResource(R.string.btn_open_play_store_updates),
                    icon = Icons.Filled.Storefront,
                    onClick = onOpenPlayStoreUpdates,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("open_play_store_updates_button")
                )
            }

            // 1e. Privacy, Data Safety & Financial Notice Card
            LedgerCard {
                SectionHeading(
                    icon = Icons.Filled.Policy,
                    title = stringResource(R.string.privacy_section_title)
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.privacy_non_lender_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.privacy_backup_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Email,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Support Mail: ${stringResource(R.string.support_email)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    YourViewSecondaryButton(
                        text = stringResource(R.string.btn_view_privacy_policy),
                        icon = Icons.Filled.PrivacyTip,
                        onClick = onOpenPrivacyPolicy,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("privacy_policy_button")
                    )
                    YourViewOutlinedButton(
                        text = stringResource(R.string.btn_view_terms),
                        icon = Icons.Filled.Gavel,
                        onClick = onOpenTermsOfService,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("terms_of_service_button")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    YourViewOutlinedButton(
                        text = "Help & Guide",
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        onClick = onOpenHelpGuide,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("help_guide_button")
                    )
                    YourViewSecondaryButton(
                        text = "Support Mail",
                        icon = Icons.Filled.Email,
                        onClick = onContactSupport,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("support_email_button")
                    )
                }
            }

            // 2. Forensic Gatekeeper & Underwriting Engine Rules
            LedgerCard {
                SectionHeading(
                    icon = Icons.Filled.Security,
                    title = "Forensic & Underwriting Engine"
                )
                Spacer(Modifier.height(12.dp))

                SettingSwitchRow(
                    title = "Strict Forensic Gatekeeper",
                    description = "Block analysis if an uploaded PDF is scanned/image-only or contains tampered editing metadata (Photoshop, iLovePDF, Print-to-PDF).",
                    checked = settings.strictForensicBlocking,
                    onCheckedChange = onStrictForensicChange,
                    testTag = "setting_strict_forensic"
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                SettingSwitchRow(
                    title = "Auto-Suppress Negative EOD for OD/CC",
                    description = "Automatically suppress Fraud Trigger #7 (Negative EOD Balance) when analyzing Overdraft or Cash Credit facilities.",
                    checked = settings.autoSuppressOdNegativeEod,
                    onCheckedChange = onAutoSuppressOdChange,
                    testTag = "setting_auto_suppress_od"
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fuzzy Self-Transfer Match Sensitivity",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Token-set similarity threshold against Account Holder Name for tagging Transfer To/From Self.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${settings.fuzzySelfMatchThreshold}%",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Slider(
                    value = settings.fuzzySelfMatchThreshold.toFloat(),
                    onValueChange = { onFuzzyThresholdChange(it.roundToInt()) },
                    valueRange = 70f..95f,
                    steps = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setting_fuzzy_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("70% (Broad)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("82% (Balanced)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("95% (Strict)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // 3. Offline Device Storage & Data Controls
            LedgerCard {
                SectionHeading(
                    icon = Icons.Filled.Storage,
                    title = "Offline Case Storage"
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "All parsed statements, fraud audits, and 18-tab Excel workbooks stay 100% on your device. Currently $savedCaseCount saved case(s) stored offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                YourViewDangerButton(
                    text = "Clear Saved Cases ($savedCaseCount)",
                    icon = Icons.Filled.DeleteSweep,
                    onClick = { showClearConfirm = true },
                    enabled = savedCaseCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clear_all_cases_button")
                )
            }

            // 4. Exclusive Brand Card (BSA-YourView / YourView / yourview.in)
            LedgerCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    com.example.bsa.ui.components.YvBrandLogoBadge(size = 48.dp, cornerRadius = 12.dp)
                    Column {
                        Text(
                            text = "BSA-YourView",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "YourView • yourview.in • in.bsa.yourview",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Exclusively built for YourView (yourview.in). Runs a 100% offline deterministic Indian Bank Statement Analysis engine with optional Online Accuracy Boost & opt-in Cloud Smart Assist when connected. Support: yourview.in@gmail.com",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showCloudAiConsentDialog) {
        CloudAiConsentDialog(
            onConfirmEnable = {
                showCloudAiConsentDialog = false
                if (!settings.onlineAccuracyBoostEnabled) {
                    onOnlineBoostChange(true)
                }
                onCloudAiAssistChange(true)
            },
            onViewPrivacyPolicy = onOpenPrivacyPolicy,
            onDismiss = { showCloudAiConsentDialog = false }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            icon = {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            },
            title = { Text("Clear Offline Case History?") },
            text = {
                Text("This will permanently remove all $savedCaseCount saved analysis reports stored locally on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAllCases()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SectionHeading(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(text = title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

package com.example.bsa.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bsa.model.BusinessType
import com.example.bsa.model.FacilityType
import com.example.bsa.model.ProductType
import com.example.bsa.ui.BsaUiState
import com.example.bsa.ui.components.DateRangePickerRow
import com.example.bsa.ui.components.LedgerCard
import com.example.bsa.ui.components.StatementQueueSection
import com.example.bsa.ui.components.YourViewAccentButton
import com.example.bsa.ui.components.YvBrandEndorsementFooter
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntakeScreen(
    uiState: BsaUiState,
    onPickPdfsForSlot: (String) -> Unit,
    onLoadSamplePdfs: () -> Unit,
    onLoadMultiAccountPortfolio: () -> Unit = {},
    onSelectAccountSlot: (String) -> Unit = {},
    onAddAccountSlot: () -> Unit = {},
    onRenameAccountSlot: (String, String) -> Unit = { _, _ -> },
    onRemoveAccountSlot: (String) -> Unit = {},
    onClearAccountSlot: (String) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onAssignFileToSlot: (String, String) -> Unit = { _, _ -> },
    onMoveFileInQueue: (String, Int) -> Unit = { _, _ -> },
    onUnlockNextLocked: () -> Unit = {},
    onRetryFailed: () -> Unit = {},
    onOpenPasswordPrompt: (String) -> Unit,
    onRemoveFile: (String) -> Unit,
    onApplicantIdChange: (String) -> Unit,
    onSourceNameChange: (String) -> Unit,
    onApplicantNameChange: (String) -> Unit = {},
    onBusinessNameChange: (String) -> Unit = {},
    onBusinessTypeChange: (BusinessType) -> Unit = {},
    onExcludeInternalFromAbbAndTxnsChange: (Boolean) -> Unit = {},
    onProductTypeChange: (ProductType) -> Unit,
    onFacilityTypeChange: (FacilityType) -> Unit,
    onSanctionedLimitChange: (String) -> Unit,
    onDrawingPowerChange: (String) -> Unit,
    onStartDateChange: (String?) -> Unit,
    onEndDateChange: (String?) -> Unit,
    onClearDates: () -> Unit,
    onForceOfflineModeChange: (Boolean) -> Unit = {},
    onRunAnalysis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 820.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = if (isWide) 1120.dp else 680.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Error Banner
                AnimatedVisibility(visible = !uiState.errorBanner.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = uiState.errorBanner.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                // Analyzing Staged Progress Card with Determinate Percentage
                AnimatedVisibility(visible = uiState.isAnalyzing) {
                    val pct = (uiState.analysisProgress * 100f).toInt().coerceIn(0, 100)
                    LedgerCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val isHybridActive = uiState.isDeviceOnline && uiState.settings.onlineAccuracyBoostEnabled
                                Text(
                                    text = if (isHybridActive) {
                                        "Running Online Hybrid Engine"
                                    } else {
                                        "Running Deterministic Offline Engine"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = uiState.analysisStageMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "$pct%",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { uiState.analysisProgress.coerceIn(0.03f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        StatementQueueSection(
                            stagedFiles = uiState.stagedFiles,
                            activeAccountSlot = uiState.activeAccountSlot,
                            availableAccountSlots = uiState.availableAccountSlots,
                            isAnalyzing = uiState.isAnalyzing,
                            onSelectAccountSlot = onSelectAccountSlot,
                            onAddAccountSlot = onAddAccountSlot,
                            onRenameAccountSlot = onRenameAccountSlot,
                            onRemoveAccountSlot = onRemoveAccountSlot,
                            onClearAccountSlot = onClearAccountSlot,
                            onClearQueue = onClearQueue,
                            onAssignFileToSlot = onAssignFileToSlot,
                            onMoveFileInQueue = onMoveFileInQueue,
                            onUnlockNextLocked = onUnlockNextLocked,
                            onRetryFailed = onRetryFailed,
                            onPickPdfsForSlot = onPickPdfsForSlot,
                            onLoadSamplePdfs = onLoadSamplePdfs,
                            onLoadMultiAccountPortfolio = onLoadMultiAccountPortfolio,
                            onOpenPasswordPrompt = onOpenPasswordPrompt,
                            onRemoveFile = onRemoveFile,
                            modifier = Modifier.weight(1f)
                        )
                        ApplicantFacilityFormSection(
                            uiState = uiState,
                            onApplicantIdChange = onApplicantIdChange,
                            onSourceNameChange = onSourceNameChange,
                            onApplicantNameChange = onApplicantNameChange,
                            onBusinessNameChange = onBusinessNameChange,
                            onBusinessTypeChange = onBusinessTypeChange,
                            onExcludeInternalFromAbbAndTxnsChange = onExcludeInternalFromAbbAndTxnsChange,
                            onProductTypeChange = onProductTypeChange,
                            onFacilityTypeChange = onFacilityTypeChange,
                            onSanctionedLimitChange = onSanctionedLimitChange,
                            onDrawingPowerChange = onDrawingPowerChange,
                            onStartDateChange = onStartDateChange,
                            onEndDateChange = onEndDateChange,
                            onClearDates = onClearDates,
                            onForceOfflineModeChange = onForceOfflineModeChange,
                            onRunAnalysis = onRunAnalysis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    StatementQueueSection(
                        stagedFiles = uiState.stagedFiles,
                        activeAccountSlot = uiState.activeAccountSlot,
                        availableAccountSlots = uiState.availableAccountSlots,
                        isAnalyzing = uiState.isAnalyzing,
                        onSelectAccountSlot = onSelectAccountSlot,
                        onAddAccountSlot = onAddAccountSlot,
                        onRenameAccountSlot = onRenameAccountSlot,
                        onRemoveAccountSlot = onRemoveAccountSlot,
                        onClearAccountSlot = onClearAccountSlot,
                        onClearQueue = onClearQueue,
                        onAssignFileToSlot = onAssignFileToSlot,
                        onMoveFileInQueue = onMoveFileInQueue,
                        onUnlockNextLocked = onUnlockNextLocked,
                        onRetryFailed = onRetryFailed,
                        onPickPdfsForSlot = onPickPdfsForSlot,
                        onLoadSamplePdfs = onLoadSamplePdfs,
                        onLoadMultiAccountPortfolio = onLoadMultiAccountPortfolio,
                        onOpenPasswordPrompt = onOpenPasswordPrompt,
                        onRemoveFile = onRemoveFile
                    )
                    ApplicantFacilityFormSection(
                        uiState = uiState,
                        onApplicantIdChange = onApplicantIdChange,
                        onSourceNameChange = onSourceNameChange,
                        onApplicantNameChange = onApplicantNameChange,
                        onBusinessNameChange = onBusinessNameChange,
                        onBusinessTypeChange = onBusinessTypeChange,
                        onExcludeInternalFromAbbAndTxnsChange = onExcludeInternalFromAbbAndTxnsChange,
                        onProductTypeChange = onProductTypeChange,
                        onFacilityTypeChange = onFacilityTypeChange,
                        onSanctionedLimitChange = onSanctionedLimitChange,
                        onDrawingPowerChange = onDrawingPowerChange,
                        onStartDateChange = onStartDateChange,
                        onEndDateChange = onEndDateChange,
                        onClearDates = onClearDates,
                        onForceOfflineModeChange = onForceOfflineModeChange,
                        onRunAnalysis = onRunAnalysis
                    )
                }

                // Exclusive YourView Brand Footer with YV Emblem
                YvBrandEndorsementFooter()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApplicantFacilityFormSection(
    uiState: BsaUiState,
    onApplicantIdChange: (String) -> Unit,
    onSourceNameChange: (String) -> Unit,
    onApplicantNameChange: (String) -> Unit,
    onBusinessNameChange: (String) -> Unit,
    onBusinessTypeChange: (BusinessType) -> Unit,
    onExcludeInternalFromAbbAndTxnsChange: (Boolean) -> Unit,
    onProductTypeChange: (ProductType) -> Unit,
    onFacilityTypeChange: (FacilityType) -> Unit,
    onSanctionedLimitChange: (String) -> Unit,
    onDrawingPowerChange: (String) -> Unit,
    onStartDateChange: (String?) -> Unit,
    onEndDateChange: (String?) -> Unit,
    onClearDates: () -> Unit,
    onForceOfflineModeChange: (Boolean) -> Unit,
    onRunAnalysis: () -> Unit,
    modifier: Modifier = Modifier
) {
    LedgerCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.AccountBalance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "2. ${stringResource(R.string.section_applicant_facility)}",
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(Modifier.height(14.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth >= 420.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.config.applicantId,
                        onValueChange = onApplicantIdChange,
                        label = { Text(stringResource(R.string.label_applicant_id), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("applicant_id_input")
                    )
                    OutlinedTextField(
                        value = uiState.config.sourceName,
                        onValueChange = onSourceNameChange,
                        label = { Text(stringResource(R.string.label_source_name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("source_name_input")
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.config.applicantId,
                        onValueChange = onApplicantIdChange,
                        label = { Text(stringResource(R.string.label_applicant_id), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("applicant_id_input")
                    )
                    OutlinedTextField(
                        value = uiState.config.sourceName,
                        onValueChange = onSourceNameChange,
                        label = { Text(stringResource(R.string.label_source_name), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("source_name_input")
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Optional Applicant Name + Business / Sister Company Name(s) for accurate internal/sister transfer detection
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (maxWidth >= 420.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.config.applicantName,
                        onValueChange = onApplicantNameChange,
                        label = { Text("Applicant Name (Optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("e.g., Rajesh Sharma") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("applicant_name_input")
                    )
                    OutlinedTextField(
                        value = uiState.config.businessName,
                        onValueChange = onBusinessNameChange,
                        label = { Text("Business / Sister Co. Name(s) (Optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("Comma-separated sister entities") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("business_name_input")
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.config.applicantName,
                        onValueChange = onApplicantNameChange,
                        label = { Text("Applicant Name (Optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("e.g., Rajesh Sharma") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("applicant_name_input")
                    )
                    OutlinedTextField(
                        value = uiState.config.businessName,
                        onValueChange = onBusinessNameChange,
                        label = { Text("Business / Sister Co. Name(s) (Optional)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("Comma-separated sister entities") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("business_name_input")
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "Business Type (Optional — refines eligibility except Personal Loan)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BusinessType.entries.forEach { bt ->
                val selected = uiState.config.businessType == bt
                FilterChip(
                    selected = selected,
                    onClick = {
                        val next = if (selected && bt != BusinessType.UNSPECIFIED) {
                            BusinessType.UNSPECIFIED
                        } else bt
                        onBusinessTypeChange(next)
                    },
                    label = { Text(bt.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = if (selected && bt != BusinessType.UNSPECIFIED) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.testTag("business_type_chip_${bt.name.lowercase()}")
                )
            }
        }
        if (uiState.config.businessType != BusinessType.UNSPECIFIED) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = uiState.config.businessType.policySummary + " (Personal Loan unchanged)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable {
                        onExcludeInternalFromAbbAndTxnsChange(!uiState.config.excludeInternalFromAbbAndTxns)
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FilterAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Remove Internal & Sister Credits from ABB & Txns",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Strips matching self & sister-company credits from Checkpoint ABB, Top Credits, and True BTO while preserving audit trail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.config.excludeInternalFromAbbAndTxns,
                    onCheckedChange = onExcludeInternalFromAbbAndTxnsChange,
                    modifier = Modifier.testTag("exclude_internal_abb_txns_switch")
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.label_product_type),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProductType.entries.forEach { pt ->
                FilterChip(
                    selected = uiState.config.productType == pt,
                    onClick = { onProductTypeChange(pt) },
                    label = { Text(pt.displayName) }
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.label_facility_type),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FacilityType.entries.forEach { ft ->
                FilterChip(
                    selected = uiState.config.facilityType == ft,
                    onClick = { onFacilityTypeChange(ft) },
                    label = { Text("${ft.code} (${ft.label})") },
                    leadingIcon = if (uiState.config.facilityType == ft) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    modifier = Modifier.testTag("facility_chip_${ft.code.lowercase()}")
                )
            }
        }

        // Mandatory OD / CC Limit Entry Section (only shown for OD or CC facilities)
        val isOdOrCc = uiState.config.facilityType != FacilityType.NONE
        AnimatedVisibility(visible = isOdOrCc) {
            Column {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.odLimitError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${uiState.config.facilityType.code} Facility Limit Configuration (Required)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = uiState.sanctionedLimitInput,
                                onValueChange = onSanctionedLimitChange,
                                label = { Text("Sanctioned ${uiState.config.facilityType.code} Limit *", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                prefix = { Text("₹", fontFamily = JetBrainsMono) },
                                singleLine = true,
                                isError = uiState.odLimitError != null,
                                supportingText = uiState.odLimitError?.let { err -> { Text(err) } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sanctioned_limit_input")
                            )
                            OutlinedTextField(
                                value = uiState.drawingPowerInput,
                                onValueChange = onDrawingPowerChange,
                                label = { Text(stringResource(R.string.label_drawing_power), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                prefix = { Text("₹", fontFamily = JetBrainsMono) },
                                singleLine = true,
                                supportingText = { Text("Optional — defaults to Sanctioned ${uiState.config.facilityType.code} Limit") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drawing_power_input")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Dr balances normalize to negative, daily OD utilization tracks against Drawing Power, and Trigger #7 auto-suppresses.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(14.dp))

        // 3. Exact Date Range Filter Section
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.DateRange,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column {
                Text(
                    text = "3. ${stringResource(R.string.section_date_range)} (Optional)",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Pick exact From / To dates to restrict all KPIs, fraud checks, and 18-tab Excel workbook strictly to those dates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        DateRangePickerRow(
            startDateIso = uiState.config.filterStartDateIso,
            endDateIso = uiState.config.filterEndDateIso,
            onStartDateSelected = onStartDateChange,
            onEndDateSelected = onEndDateChange,
            onClearDates = onClearDates
        )

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(14.dp))

        // 4. Processing Engine Mode Selector (Online Hybrid Complex vs 100% Strict Offline)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (!uiState.forceOfflineAnalysisMode && uiState.isDeviceOnline) {
                        Icons.Filled.CloudDone
                    } else {
                        Icons.Filled.CloudOff
                    },
                    contentDescription = null,
                    tint = if (!uiState.forceOfflineAnalysisMode && uiState.isDeviceOnline) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
                Text(
                    text = "4. Processing Engine Mode",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (uiState.isDeviceOnline) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = if (uiState.isDeviceOnline) "NET ONLINE" else "NET OFFLINE",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (uiState.isDeviceOnline) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val onlineSelected = !uiState.forceOfflineAnalysisMode
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onForceOfflineModeChange(false) }
                    .testTag("engine_mode_online_hybrid"),
                shape = RoundedCornerShape(10.dp),
                color = if (onlineSelected) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                },
                border = BorderStroke(
                    width = if (onlineSelected) 1.5.dp else 1.dp,
                    color = if (onlineSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudSync,
                            contentDescription = null,
                            tint = if (onlineSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Online Hybrid",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (uiState.isDeviceOnline) {
                            "RBI IFSC + UPI + Holidays + AI"
                        } else {
                            "Auto-falls back offline"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onForceOfflineModeChange(true) }
                    .testTag("engine_mode_strict_offline"),
                shape = RoundedCornerShape(10.dp),
                color = if (!onlineSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                },
                border = BorderStroke(
                    width = if (!onlineSelected) 1.5.dp else 1.dp,
                    color = if (!onlineSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = if (!onlineSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Strict Offline",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "100% local on-device",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (!uiState.forceOfflineAnalysisMode && uiState.isDeviceOnline) {
                "Online Hybrid Complex Mode verifies up to 40 IFSCs, maps 22+ UPI VPA handles, enriches merchant/statutory narrations, syncs state RBI holidays & computes live Offline-vs-Online diffs."
            } else {
                "100% Offline Deterministic Mode audits all 130+ RBI banks & universal Indian ePDFs locally on-device with zero network calls and still shows the full Offline-vs-Online capability breakdown."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(18.dp))

        YourViewAccentButton(
            text = if (uiState.isAnalyzing) "Analyzing Statements..." else stringResource(R.string.btn_run_analysis),
            icon = Icons.Filled.Analytics,
            onClick = onRunAnalysis,
            enabled = !uiState.isAnalyzing,
            isLoading = uiState.isAnalyzing,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("run_analysis_button")
        )
    }
}

package com.example.bsa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.bsa.model.ThemeMode
import com.example.bsa.service.PlayStoreUpdateService
import com.example.bsa.ui.AppDestination
import com.example.bsa.ui.BsaViewModel
import com.example.bsa.ui.components.BrandTopHeader
import com.example.bsa.ui.components.CaseComparisonDialog
import com.example.bsa.ui.components.CloudAiConsentDialog
import com.example.bsa.ui.components.LegalAndHelpDialog
import com.example.bsa.ui.components.LegalHelpTab
import com.example.bsa.ui.components.PasswordPromptDialog
import com.example.bsa.ui.screens.DashboardScreen
import com.example.bsa.ui.screens.ExcelConfigScreen
import com.example.bsa.ui.screens.HistoryScreen
import com.example.bsa.ui.screens.IntakeScreen
import com.example.bsa.ui.screens.SettingsScreen
import com.example.bsa.ui.screens.ToolkitScreen
import com.example.bsa.ui.screens.WelcomeScreen
import com.example.ui.theme.BankAnalysierTheme
import java.io.File

@Composable
fun BankAnalysierApp(
    viewModel: BsaViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedCases by viewModel.savedCases.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showWelcome by rememberSaveable { mutableStateOf(true) }
    var showDashboardCloudConsent by remember { mutableStateOf(false) }
    var activeLegalTab by remember { mutableStateOf<LegalHelpTab?>(null) }

    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (uiState.settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    // Keep system status & navigation bars in crisp contrast when toggling Light / Dark theme
    DisposableEffect(isDarkTheme, showWelcome) {
        val activity = context as? ComponentActivity
        if (activity != null) {
            val navStyle = if (isDarkTheme) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
            val statusStyle = if (showWelcome && !isDarkTheme) {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            } else {
                SystemBarStyle.dark(Color.TRANSPARENT)
            }
            activity.enableEdgeToEdge(
                statusBarStyle = statusStyle,
                navigationBarStyle = navStyle
            )
        }
        onDispose {}
    }

    val copySupportEmail: () -> Unit = {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("YourView Support Email", PlayStoreUpdateService.SUPPORT_EMAIL))
        viewModel.notifyStatus("Support email ${PlayStoreUpdateService.SUPPORT_EMAIL} copied to clipboard.")
    }

    val contactSupport: () -> Unit = {
        PlayStoreUpdateService.openSupportEmail(
            context = context,
            appVersion = viewModel.currentAppVersionDisplay()
        ).onFailure {
            copySupportEmail()
        }
    }

    val openExternalLegalUrl: (LegalHelpTab) -> Unit = { tab ->
        val result = when (tab) {
            LegalHelpTab.PRIVACY -> PlayStoreUpdateService.openPrivacyPolicy(context)
            LegalHelpTab.TERMS -> PlayStoreUpdateService.openTermsOfService(context)
            LegalHelpTab.HELP -> PlayStoreUpdateService.openHelpCenter(context)
        }
        val fallbackUrl = when (tab) {
            LegalHelpTab.PRIVACY -> PlayStoreUpdateService.PRIVACY_POLICY_URL
            LegalHelpTab.TERMS -> PlayStoreUpdateService.TERMS_OF_SERVICE_URL
            LegalHelpTab.HELP -> PlayStoreUpdateService.HELP_CENTER_URL
        }
        result.onFailure {
            viewModel.notifyStatus("No browser found. Visit $fallbackUrl or email ${PlayStoreUpdateService.SUPPORT_EMAIL}")
        }
    }

    // Multi-PDF SAF Document Picker (zero storage permissions required)
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSelectedUris(uris)
        }
    }

    // SAF CreateDocument for saving 18-Tab Excel Workbook (.xlsx)
    val excelSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        if (uri != null) {
            viewModel.exportActiveReportToUri(uri)
        }
    }

    // SAF CreateDocument for saving branded Client PDF Summary (.pdf)
    val pdfSummarySaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.exportPdfSummaryToUri(uri)
        }
    }

    // SAF CreateDocument for saving Tally/Sheets CSV Ledger (.csv)
    val csvSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsvToUri(uri)
        }
    }

    // Trigger Android ShareSheet via FileProvider when Excel, PDF, or CSV share file is ready
    LaunchedEffect(uiState.pendingShareFile) {
        val file: File = uiState.pendingShareFile ?: return@LaunchedEffect
        try {
            runCatching {
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = uiState.pendingShareMimeType
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, "BSA-YourView Underwriting Report (yourview.in)")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, uiState.pendingShareTitle))
            }.onFailure {
                viewModel.notifyStatus("No compatible app found to share this file.")
            }
        } finally {
            viewModel.consumePendingShareFile()
        }
    }

    // Show transient status messages in Snackbar
    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        viewModel.clearTransientMessages()
    }

    // Handle system back press when on Report, History, Tools, or Settings sub-destinations
    BackHandler(enabled = !showWelcome && uiState.activeDestination != AppDestination.ANALYZE && !uiState.isExcelConfigOpen) {
        viewModel.selectDestination(AppDestination.ANALYZE)
    }

    // Handle system back press when Excel Output Configuration overlay screen is open
    BackHandler(enabled = !showWelcome && uiState.isExcelConfigOpen) {
        viewModel.closeExcelConfig()
    }

    BankAnalysierTheme(darkTheme = isDarkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = showWelcome,
                animationSpec = tween(durationMillis = 320),
                label = "welcome_workspace_crossfade"
            ) { onWelcome ->
                if (onWelcome) {
                    WelcomeScreen(
                        isDarkTheme = isDarkTheme,
                        appVersion = viewModel.currentAppVersionDisplay(),
                        isAutoAdvancePaused = activeLegalTab != null,
                        onToggleTheme = { viewModel.toggleDarkLightMode(isDarkTheme) },
                        onContinueToWorkspace = { showWelcome = false },
                        onOpenLegalHelp = { tab -> activeLegalTab = tab },
                        onContactSupport = contactSupport
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useNavRail = maxWidth >= 820.dp

                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            containerColor = MaterialTheme.colorScheme.background,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            topBar = {
                                BrandTopHeader(
                                    isDarkTheme = isDarkTheme,
                                    onToggleTheme = { viewModel.toggleDarkLightMode(isDarkTheme) },
                                    isOnlineBoostActive = uiState.isDeviceOnline && uiState.settings.onlineAccuracyBoostEnabled
                                )
                            },
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (!useNavRail) {
                                    NavigationBar(
                                        windowInsets = WindowInsets.navigationBars,
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        AppDestination.entries.forEach { dest ->
                                            val selected = uiState.activeDestination == dest
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { viewModel.selectDestination(dest) },
                                                icon = { DestinationIcon(dest, selected) },
                                                label = { Text(dest.label) },
                                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useNavRail) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        AppDestination.entries.forEach { dest ->
                                            val selected = uiState.activeDestination == dest
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { viewModel.selectDestination(dest) },
                                                icon = { DestinationIcon(dest, selected) },
                                                label = { Text(dest.label) },
                                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    if (uiState.isExcelConfigOpen) {
                                        ExcelConfigScreen(
                                            config = uiState.settings.excelExportConfig,
                                            hasActiveReport = uiState.activeReport != null,
                                            isExporting = uiState.isExporting,
                                            onDateFormatChange = viewModel::updateExcelDateFormat,
                                            onConfigChange = viewModel::updateExcelExportConfig,
                                            onResetDefaults = viewModel::resetExcelExportConfig,
                                            onBack = viewModel::closeExcelConfig,
                                            onExportNow = {
                                                viewModel.closeExcelConfig()
                                                excelSaveLauncher.launch(viewModel.defaultExportFilename())
                                            }
                                        )
                                    } else {
                                        when (uiState.activeDestination) {
                                            AppDestination.ANALYZE -> IntakeScreen(
                                                uiState = uiState,
                                                onPickPdfsForSlot = { slot ->
                                                    viewModel.selectAccountSlot(slot)
                                                    pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                                },
                                                onLoadSamplePdfs = viewModel::loadSampleStatements,
                                                onLoadMultiAccountPortfolio = viewModel::loadMultiAccountPortfolio,
                                                onSelectAccountSlot = viewModel::selectAccountSlot,
                                                onAddAccountSlot = viewModel::addAccountSlot,
                                                onRenameAccountSlot = viewModel::renameAccountSlot,
                                                onRemoveAccountSlot = viewModel::removeAccountSlot,
                                                onClearAccountSlot = viewModel::clearAccountSlot,
                                                onClearQueue = viewModel::clearQueue,
                                                onAssignFileToSlot = viewModel::assignFileToAccountSlot,
                                                onMoveFileInQueue = viewModel::moveFileInQueue,
                                                onUnlockNextLocked = viewModel::unlockNextLockedFile,
                                                onRetryFailed = viewModel::retryFailedFiles,
                                                onOpenPasswordPrompt = { fileId ->
                                                    viewModel.openPasswordPrompt(fileId, resumeAnalysis = false)
                                                },
                                                onRemoveFile = viewModel::removeStagedFile,
                                                onApplicantIdChange = viewModel::updateApplicantId,
                                                onSourceNameChange = viewModel::updateSourceName,
                                                onApplicantNameChange = viewModel::updateApplicantName,
                                                onBusinessNameChange = viewModel::updateBusinessName,
                                                onBusinessTypeChange = viewModel::updateBusinessType,
                                                onExcludeInternalFromAbbAndTxnsChange = viewModel::updateExcludeInternalFromAbbAndTxns,
                                                onProductTypeChange = viewModel::updateProductType,
                                                onFacilityTypeChange = viewModel::updateFacilityType,
                                                onSanctionedLimitChange = viewModel::updateSanctionedLimit,
                                                onDrawingPowerChange = viewModel::updateDrawingPower,
                                                onStartDateChange = viewModel::updateIntakeStartDate,
                                                onEndDateChange = viewModel::updateIntakeEndDate,
                                                onClearDates = viewModel::clearIntakeDateFilter,
                                                onForceOfflineModeChange = viewModel::updateForceOfflineAnalysisMode,
                                                onRunAnalysis = viewModel::runForensicAnalysis
                                            )

                                            AppDestination.REPORT -> DashboardScreen(
                                                uiState = uiState,
                                                onSelectSubTab = viewModel::selectReportSubTab,
                                                onExportExcel = { excelSaveLauncher.launch(viewModel.defaultExportFilename()) },
                                                onShareExcel = viewModel::prepareShareExcel,
                                                onExportPdfSummary = { pdfSummarySaveLauncher.launch(viewModel.defaultPdfSummaryFilename()) },
                                                onSharePdfSummary = viewModel::prepareSharePdfSummary,
                                                onExportCsv = { csvSaveLauncher.launch(viewModel.defaultCsvFilename()) },
                                                onShareCsv = viewModel::prepareShareCsv,
                                                onOpenExcelConfig = viewModel::openExcelConfig,
                                                onCopyBrief = {
                                                    val brief = viewModel.buildExecutiveBriefText()
                                                    if (brief != null) {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("BSA-YourView Credit Brief", brief))
                                                        viewModel.notifyStatus("Executive Credit Brief copied to clipboard.")
                                                    }
                                                },
                                                onShareBrief = {
                                                    val brief = viewModel.buildExecutiveBriefText()
                                                    if (brief != null) {
                                                        runCatching {
                                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_SUBJECT, "BSA-YourView Credit Brief (${uiState.activeReport?.config?.applicantId.orEmpty()})")
                                                                putExtra(Intent.EXTRA_TEXT, brief)
                                                            }
                                                            context.startActivity(Intent.createChooser(shareIntent, "Share Credit Brief"))
                                                        }.onFailure {
                                                            viewModel.notifyStatus("No compatible app found to share text.")
                                                        }
                                                    }
                                                },
                                                onCopySanctionNote = {
                                                    val note = viewModel.buildSanctionNoteText()
                                                    if (note != null) {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("BSA-YourView Sanction Note", note))
                                                        viewModel.notifyStatus("Formal Sanction Recommendation Note copied to clipboard.")
                                                    }
                                                },
                                                onCopyPdSheet = {
                                                    val sheet = viewModel.buildPdQuerySheetText()
                                                    if (sheet != null) {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        cm?.setPrimaryClip(ClipData.newPlainText("BSA-YourView PD Query Sheet", sheet))
                                                        viewModel.notifyStatus("PD Query Sheet copied to clipboard.")
                                                    }
                                                },
                                                onSharePdSheet = {
                                                    val sheet = viewModel.buildPdQuerySheetText()
                                                    if (sheet != null) {
                                                        runCatching {
                                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(Intent.EXTRA_SUBJECT, "BSA-YourView PD Query Sheet (${uiState.activeReport?.config?.applicantId.orEmpty()})")
                                                                putExtra(Intent.EXTRA_TEXT, sheet)
                                                            }
                                                            context.startActivity(Intent.createChooser(shareIntent, "Share PD Query Sheet"))
                                                        }.onFailure {
                                                            viewModel.notifyStatus("No compatible app found to share text.")
                                                        }
                                                    }
                                                },
                                                onApplyDateFilter = viewModel::applyDashboardDateFilter,
                                                onApplyQuickDatePreset = viewModel::applyQuickDatePreset,
                                                onLedgerSearchChange = viewModel::updateLedgerSearch,
                                                onLedgerCategoryChange = viewModel::updateLedgerCategoryFilter,
                                                onLedgerQuickFilterChange = viewModel::updateLedgerQuickFilter,
                                                onLedgerSortOptionChange = viewModel::updateLedgerSortOption,
                                                onOverrideTransactionCategory = viewModel::overrideTransactionCategory,
                                                onUpdateCamProfile = viewModel::updateActiveCamProfile,
                                                onSwitchProcessingMode = viewModel::rerunReportWithMode,
                                                onEnableCloudAiAssist = { showDashboardCloudConsent = true },
                                                onGoToAnalyze = { viewModel.selectDestination(AppDestination.ANALYZE) }
                                            )

                                            AppDestination.TOOLS -> ToolkitScreen(
                                                activeReport = uiState.activeReport,
                                                activeCamProfile = uiState.activeCamProfile,
                                                useCompactCurrency = uiState.settings.useCompactCurrency,
                                                onCopyText = { label, text ->
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
                                                    viewModel.notifyStatus("$label copied to clipboard.")
                                                }
                                            )

                                            AppDestination.HISTORY -> HistoryScreen(
                                                cases = savedCases,
                                                onOpenCase = viewModel::openSavedCase,
                                                onDeleteCase = viewModel::deleteSavedCase,
                                                onCompareCases = viewModel::loadCasesForComparison,
                                                isLoadingComparison = uiState.isLoadingComparison
                                            )

                                            AppDestination.SETTINGS -> SettingsScreen(
                                                settings = uiState.settings,
                                                savedCaseCount = savedCases.size,
                                                isDeviceOnline = uiState.isDeviceOnline,
                                                currentAppVersion = viewModel.currentAppVersionDisplay(),
                                                onThemeModeChange = viewModel::updateThemeMode,
                                                onStrictForensicChange = viewModel::updateStrictForensicBlocking,
                                                onAutoSuppressOdChange = viewModel::updateAutoSuppressOdNegativeEod,
                                                onFuzzyThresholdChange = viewModel::updateFuzzyThreshold,
                                                onCompactCurrencyChange = viewModel::updateUseCompactCurrency,
                                                onOnlineBoostChange = viewModel::updateOnlineAccuracyBoost,
                                                onCloudAiAssistChange = viewModel::updateCloudAiAssist,
                                                onOpenPlayStoreUpdates = {
                                                    PlayStoreUpdateService.openPlayStoreListing(context).onFailure {
                                                        viewModel.notifyStatus("Google Play Store or browser is unavailable on this device.")
                                                    }
                                                },
                                                onOpenPrivacyPolicy = { activeLegalTab = LegalHelpTab.PRIVACY },
                                                onOpenTermsOfService = { activeLegalTab = LegalHelpTab.TERMS },
                                                onOpenHelpGuide = { activeLegalTab = LegalHelpTab.HELP },
                                                onContactSupport = contactSupport,
                                                onOpenExcelConfig = viewModel::openExcelConfig,
                                                onClearAllCases = viewModel::clearAllSavedCases
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Snackbar overlay for Welcome screen when Scaffold isn't mounted yet
            if (showWelcome) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(16.dp)
                )
            }

            // Password-Protected PDF Entry Popup Dialog
            if (uiState.passwordPromptFileId != null) {
                PasswordPromptDialog(
                    fileName = uiState.passwordPromptFileName,
                    passwordInput = uiState.passwordPromptInput,
                    errorText = uiState.passwordPromptError,
                    isVerifying = uiState.isVerifyingPassword,
                    onPasswordChange = viewModel::updatePasswordPromptInput,
                    onSubmit = viewModel::submitPasswordPrompt,
                    onDismiss = viewModel::dismissPasswordPrompt
                )
            }

            // Side-by-Side Case Comparison Dialog
            uiState.activeCaseComparison?.let { comparison ->
                CaseComparisonDialog(
                    comparison = comparison,
                    onDismiss = viewModel::dismissCaseComparison
                )
            }

            // Dashboard Cloud AI Opt-In Consent Dialog
            if (showDashboardCloudConsent) {
                CloudAiConsentDialog(
                    onConfirmEnable = {
                        showDashboardCloudConsent = false
                        viewModel.updateOnlineAccuracyBoost(true)
                        viewModel.updateCloudAiAssist(true)
                        viewModel.rerunReportWithMode(strictOffline = false)
                    },
                    onViewPrivacyPolicy = { activeLegalTab = LegalHelpTab.PRIVACY },
                    onDismiss = { showDashboardCloudConsent = false }
                )
            }

            // In-App Google Play Compliant Privacy Policy, Terms & Help/Support Dialog
            activeLegalTab?.let { tab ->
                LegalAndHelpDialog(
                    initialTab = tab,
                    appVersion = viewModel.currentAppVersionDisplay(),
                    onOpenExternalUrl = openExternalLegalUrl,
                    onEmailSupport = contactSupport,
                    onCopySupportEmail = copySupportEmail,
                    onDismiss = { activeLegalTab = null }
                )
            }
        }
    }
}

@Composable
private fun DestinationIcon(dest: AppDestination, selected: Boolean) {
    val icon = when (dest) {
        AppDestination.ANALYZE -> if (selected) Icons.Filled.UploadFile else Icons.Outlined.UploadFile
        AppDestination.REPORT -> if (selected) Icons.Filled.Assessment else Icons.Outlined.Assessment
        AppDestination.TOOLS -> if (selected) Icons.Filled.Calculate else Icons.Outlined.Calculate
        AppDestination.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
        AppDestination.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
    }
    Icon(imageVector = icon, contentDescription = dest.label)
}

package com.example.bsa.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.bsa.service.PlayStoreUpdateService
import com.example.ui.theme.JetBrainsMono

enum class LegalHelpTab(val label: String) {
    PRIVACY("Privacy"),
    TERMS("Terms"),
    HELP("Help & Support")
}

/**
 * In-app Google Play compliant Privacy Policy, Terms of Service, and Help & User Guide dialog.
 * Ensures 100% alignment between offline documentation, app behavior, and external support contact
 * (yourview.in@gmail.com) even when the user is completely offline.
 */
@Composable
fun LegalAndHelpDialog(
    initialTab: LegalHelpTab,
    appVersion: String,
    onOpenExternalUrl: (LegalHelpTab) -> Unit,
    onEmailSupport: () -> Unit,
    onCopySupportEmail: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .testTag("legal_help_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        YvBrandLogoBadge(size = 38.dp, cornerRadius = 10.dp)
                        Column {
                            Text(
                                text = "BSA-YourView Legal & Help",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "YourView • $appVersion • ${PlayStoreUpdateService.SUPPORT_EMAIL}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("close_legal_help_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_legal_dialog)
                        )
                    }
                }

                // Tab Switcher
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LegalHelpTab.entries.forEachIndexed { index, tab ->
                        SegmentedButton(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = LegalHelpTab.entries.size
                            ),
                            modifier = Modifier.testTag("legal_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Scrollable Policy / Terms / Help Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedTab) {
                        LegalHelpTab.PRIVACY -> PrivacyPolicyContent()
                        LegalHelpTab.TERMS -> TermsOfServiceContent()
                        LegalHelpTab.HELP -> HelpAndSupportContent(
                            onEmailSupport = onEmailSupport,
                            onCopySupportEmail = onCopySupportEmail
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onOpenExternalUrl(selectedTab) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("legal_open_web_button")
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when (selectedTab) {
                                LegalHelpTab.PRIVACY -> "yourview.in/privacy"
                                LegalHelpTab.TERMS -> "yourview.in/terms"
                                LegalHelpTab.HELP -> "yourview.in/help"
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("legal_done_button")
                    ) {
                        Text(stringResource(R.string.btn_done))
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyPolicyContent() {
    LegalSectionCard(
        icon = Icons.Filled.Shield,
        title = "1. On-Device Processing & Zero PDF Upload",
        body = "BSA-YourView (package in.bsa.yourview) parses Indian bank statement PDFs locally on your phone using PDFBox. Uploaded PDFs, password-protected unlock credentials, parsed transactions, CAM profiles, saved Room cases, and 18-tab Excel/PDF/CSV exports never leave your device unless you explicitly share them using Android's Share sheet."
    )
    LegalSectionCard(
        icon = Icons.Filled.Lock,
        title = "2. Backup & Device Storage Security",
        body = "Android cloud/USB backup is strictly disabled (allowBackup=\"false\") and private case storage is excluded from device migration rules. Temporary share files are written exclusively to app-scoped cache via FileProvider."
    )
    LegalSectionCard(
        icon = Icons.Filled.CloudSync,
        title = "3. Optional Online Boost & Cloud Smart Assist",
        body = "Online Accuracy Boost verifies bank/branch IFSC codes against public RBI directory data and fetches Indian bank holiday calendars when internet is available. Cloud Smart Assist (Firebase AI Logic) is OFF by default and activates only after your explicit in-app consent — transmitting solely uncategorized narration snippets and aggregate cashflow counts (never raw PDF files, passwords, or full account numbers)."
    )
    LegalSectionCard(
        icon = Icons.Filled.DeleteSweep,
        title = "4. Permissions, Ads & Data Deletion",
        body = "BSA-YourView contains zero advertisements, zero third-party ad trackers, and requires zero broad storage permissions (documents are opened only via Android Storage Access Framework). You can delete individual cases in the Cases tab, wipe all stored reports in Settings -> Clear Saved Cases, or uninstall the app to erase all data permanently."
    )
    LegalSectionCard(
        icon = Icons.Filled.Email,
        title = "5. Privacy & Grievance Contact",
        body = "For any privacy request, Play Store data safety question, or deletion inquiry, contact YourView Support at ${PlayStoreUpdateService.SUPPORT_EMAIL} or visit ${PlayStoreUpdateService.PRIVACY_POLICY_URL}."
    )
}

@Composable
private fun TermsOfServiceContent() {
    LegalSectionCard(
        icon = Icons.Filled.Gavel,
        title = "1. Analytical Underwriting Utility Only",
        body = "BSA-YourView is an analytical software tool provided by YourView (yourview.in) for inspecting bank statements, cash flows, FOIR, OD/CC interest, Term Loan EMI, and 8-segment eligibility benchmarks. BSA-YourView is NOT a bank, NBFC, DSA lender, or credit bureau, and does not originate, sanction, or disburse loans."
    )
    LegalSectionCard(
        icon = Icons.Filled.Assessment,
        title = "2. Estimate & Human Verification Disclaimer",
        body = "All FOIR ratios, ABB figures, fraud/behavioural flags, risk scores, and loan eligibility limits generated by the engine are automated decision-support estimates. Final credit decisions depend solely on the lending institution's internal underwriting policy, bureau verification, and original document checks."
    )
    LegalSectionCard(
        icon = Icons.Filled.VerifiedUser,
        title = "3. Authorized Statement Usage",
        body = "You represent that you have lawful consent or authority from the account holder before importing, unlocking, analyzing, or exporting any bank statement ePDF through BSA-YourView."
    )
    LegalSectionCard(
        icon = Icons.Filled.Copyright,
        title = "4. Intellectual Property & Distribution",
        body = "The BSA-YourView name, YourView brand, original YV emblem, underwriting templates, and 18-tab Excel generator are proprietary to YourView. Official Android builds and updates are distributed exclusively via Google Play Store."
    )
    LegalSectionCard(
        icon = Icons.Filled.SupportAgent,
        title = "5. Support & Terms Contact",
        body = "For licensing, commercial inquiries, or legal questions under these Terms, email ${PlayStoreUpdateService.SUPPORT_EMAIL} or review ${PlayStoreUpdateService.TERMS_OF_SERVICE_URL}."
    )
}

@Composable
private fun HelpAndSupportContent(
    onEmailSupport: () -> Unit,
    onCopySupportEmail: () -> Unit
) {
    // Support Mail CTA Card
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Official Support Mail",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = PlayStoreUpdateService.SUPPORT_EMAIL,
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onEmailSupport,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("help_email_support_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Email Us", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onCopySupportEmail,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("help_copy_email_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Email", maxLines = 1, softWrap = false)
                }
            }
        }
    }

    LegalSectionCard(
        icon = Icons.Filled.UploadFile,
        title = "Step 1: Analyze & Multi-Account Queue",
        body = "Attach one or multiple bank ePDFs under Account Slots (e.g., OD/CC + Current + Savings). Password-protected statements trigger a secure in-memory unlock popup. Supports 130+ Indian RBI banks plus our Universal Adaptive Parser for any unlisted co-operative or regional bank."
    )
    LegalSectionCard(
        icon = Icons.Filled.Business,
        title = "Step 2: Applicant, Sister Companies & Entity Type",
        body = "Optionally enter Applicant Name, Business/Sister Company names, and Business Entity Type (Proprietary, Partnership, LLP, Pvt Ltd, Ltd, HUF) to exclude internal/sister credits from ABB & Net Credits across Business, Home & commercial loan segments (Personal Loan stays unaffected)."
    )
    LegalSectionCard(
        icon = Icons.Filled.TableChart,
        title = "Step 3: 360° Report & 18-Tab Excel Export",
        body = "Inspect Overview, 8 Loan Segments, Underwriter 360° CAM, Deep Analytics, 10 Fraud/Behavioural Triggers, and interactive Transactions (tap any row to reclassify). Export a formatted 18-tab .xlsx workbook, 2-page client PDF brief, or Tally CSV."
    )
    LegalSectionCard(
        icon = Icons.Filled.Calculate,
        title = "Step 4: Dual OD Interest & Term Loan EMI Tools",
        body = "Open the Tools tab for Term Loan EMI & Prepayment, OD/CC Daily-Product Interest (with overlimit penal spread, commitment fee & EMI comparison), Balance Transfer + Top-Up, Working Capital MPBF, and KYC/GST calculators."
    )
    LegalSectionCard(
        icon = Icons.Filled.Palette,
        title = "Step 5: Dark/Light Mode & Offline vs Online",
        body = "Toggle Dark, Light, or System theme anytime from the top header sun/moon icon or Settings. Run 100% Strict Offline or enable Online Hybrid Mode for live RBI IFSC, UPI VPA, holiday checks, and opt-in Cloud Smart Assist."
    )
}

@Composable
private fun LegalSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

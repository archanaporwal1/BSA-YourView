package com.example.bsa.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.bsa.service.PlayStoreUpdateService
import com.example.bsa.ui.components.LegalHelpTab
import com.example.bsa.ui.components.YourViewAccentButton
import com.example.bsa.ui.components.YvBrandLogoBadge
import com.example.ui.theme.JetBrainsMono
import kotlinx.coroutines.delay

/**
 * Theme-aware Welcome & Workspace Warm-Up screen displayed on launch before entering the main desk.
 * Features the YV-watermarked brand emblem, Dark/Light quick toggle, Play-compliant privacy/offline
 * disclosure, animated startup progress, instant Continue CTA, and direct Privacy/Terms/Help/Support links.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    isDarkTheme: Boolean,
    appVersion: String,
    isAutoAdvancePaused: Boolean,
    onToggleTheme: () -> Unit,
    onContinueToWorkspace: () -> Unit,
    onOpenLegalHelp: (LegalHelpTab) -> Unit,
    onContactSupport: () -> Unit,
    modifier: Modifier = Modifier
) {
    var entered by remember { mutableStateOf(false) }
    var progressTarget by remember { mutableFloatStateOf(0.15f) }
    var stageLabel by remember { mutableStateOf("Initializing offline PDFBox forensic gatekeeper...") }
    var userInteracted by remember { mutableStateOf(false) }

    val logoScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.78f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "welcome_logo_scale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "welcome_alpha"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "welcome_progress"
    )

    LaunchedEffect(Unit) {
        entered = true
        delay(280L)
        progressTarget = 0.48f
        stageLabel = "Loading 130+ RBI bank templates & 8 loan engines..."
        delay(360L)
        progressTarget = 0.82f
        stageLabel = "Preparing 18-tab Excel & OD/EMI toolkits..."
        delay(360L)
        progressTarget = 1.0f
        stageLabel = "Offline workspace ready"
        delay(550L)
        if (!isAutoAdvancePaused && !userInteracted) {
            onContinueToWorkspace()
        }
    }

    val bgPrimaryGlow = MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme) 0.22f else 0.08f)
    val bgSecondaryGlow = MaterialTheme.colorScheme.secondary.copy(alpha = if (isDarkTheme) 0.16f else 0.07f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("welcome_screen")
    ) {
        // Subtle ambient fintech grid/radial depth using theme tokens
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(bgPrimaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.18f),
                    radius = size.maxDimension * 0.55f
                ),
                radius = size.maxDimension * 0.55f,
                center = Offset(size.width * 0.2f, size.height * 0.18f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(bgSecondaryGlow, Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.82f),
                    radius = size.maxDimension * 0.5f
                ),
                radius = size.maxDimension * 0.5f,
                center = Offset(size.width * 0.85f, size.height * 0.82f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Utility Row: Version + Theme Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Text(
                            text = "yourview.in • $appVersion",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = {
                        userInteracted = true
                        onToggleTheme()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("welcome_theme_toggle")
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                        contentDescription = stringResource(R.string.cd_toggle_theme),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Scrollable Center Hero Card
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                YvBrandLogoBadge(
                    size = 104.dp,
                    cornerRadius = 26.dp,
                    modifier = Modifier
                        .scale(logoScale)
                        .alpha(contentAlpha)
                        .testTag("welcome_brand_logo")
                )

                Spacer(Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.welcome_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(contentAlpha)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.welcome_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.alpha(contentAlpha)
                )

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier.alpha(contentAlpha)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.welcome_privacy_pill),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(contentAlpha)
                ) {
                    WelcomeCapabilityBadge(Icons.Filled.AccountBalance, "130+ RBI Banks + Universal")
                    WelcomeCapabilityBadge(Icons.Filled.TableChart, "18-Tab Excel & PDF")
                    WelcomeCapabilityBadge(Icons.Filled.Calculate, "8 Loan Segments & OD/EMI")
                    WelcomeCapabilityBadge(Icons.Filled.Shield, "10-Point Forensic Audit")
                }

                Spacer(Modifier.height(24.dp))

                // Loading Progress Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(contentAlpha)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stageLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${(animatedProgress * 100).toInt()}%",
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .testTag("welcome_loading_progress"),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                        Text(
                            text = stringResource(R.string.privacy_non_lender_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                YourViewAccentButton(
                    text = stringResource(R.string.welcome_btn_continue),
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    onClick = onContinueToWorkspace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("welcome_continue_button")
                )
            }

            // Bottom Legal & Official Support Bar
            HorizontalDivider(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            FlowRow(
                modifier = Modifier.widthIn(max = 560.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.Center
            ) {
                TextButton(
                    onClick = {
                        userInteracted = true
                        onOpenLegalHelp(LegalHelpTab.PRIVACY)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("welcome_privacy_link")
                ) {
                    Text("Privacy", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = {
                        userInteracted = true
                        onOpenLegalHelp(LegalHelpTab.TERMS)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("welcome_terms_link")
                ) {
                    Text("Terms", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = {
                        userInteracted = true
                        onOpenLegalHelp(LegalHelpTab.HELP)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("welcome_help_link")
                ) {
                    Text("Help", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = {
                        userInteracted = true
                        onContactSupport()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("welcome_support_email_link")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = PlayStoreUpdateService.SUPPORT_EMAIL,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeCapabilityBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

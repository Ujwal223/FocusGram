package com.ujwal.focusgram.pages.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ujwal.focusgram.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import android.widget.Toast
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.CircularProgressIndicator
import com.ujwal.focusgram.core.utils.AppIconManager
import com.ujwal.focusgram.core.utils.TimeFormatters
import com.ujwal.focusgram.core.security.EncryptedStorage
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Brush
import com.ujwal.focusgram.core.ui.components.FocusGramCard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.SystemUpdate
import com.ujwal.focusgram.features.updates.UpdateCheckResult
import com.ujwal.focusgram.features.updates.UpdateCheckerService
import com.ujwal.focusgram.features.updates.UpdateInfo
import androidx.compose.material.icons.filled.Person
import com.ujwal.focusgram.core.database.ScreenTimeDao
import com.ujwal.focusgram.core.datastore.SettingsRepository
import com.ujwal.focusgram.core.model.FocusSettings
import com.ujwal.focusgram.core.ui.components.CupertinoOptionWheelPicker
import com.ujwal.focusgram.core.ui.components.IOSBg
import com.ujwal.focusgram.core.ui.components.IOSBlue
import com.ujwal.focusgram.core.ui.components.IOSDivider
import com.ujwal.focusgram.core.ui.components.IOSGreen
import com.ujwal.focusgram.core.ui.components.IOSGroupBg
import com.ujwal.focusgram.core.ui.components.IOSGroupedCard
import com.ujwal.focusgram.core.ui.components.IOSOrange
import com.ujwal.focusgram.core.ui.components.IOSPurple
import com.ujwal.focusgram.core.ui.components.IOSRed
import com.ujwal.focusgram.core.ui.components.IOSSectionTitle
import com.ujwal.focusgram.core.ui.components.IOSSettingsRow
import com.ujwal.focusgram.core.ui.components.IOSTeal
import com.ujwal.focusgram.core.ui.components.IOSTextPrimary
import com.ujwal.focusgram.core.ui.components.IOSTextSecondary
import com.ujwal.focusgram.features.history.ReelHistory
import com.ujwal.focusgram.features.session.AppSessionPicker
import com.ujwal.focusgram.feature.settings.SettingsSubpage
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Root settings coordinator displaying grouped preference sections and nested subpages.
 *
 * Dispatches mutations directly to [SettingsRepository] flows while delegating deep routes
 * (history, screen time, biometric app lock) to top-level navigation callbacks.
 */
@Composable
fun SettingsScreen(
    repository: SettingsRepository,
    inputSettings: FocusSettings? = null,
    onBack: () -> Unit,
    onNavigateReelsHistory: () -> Unit,
    onNavigateFollowInsights: () -> Unit = {},
    onNavigateScreenTime: () -> Unit,
    onNavigateAppLock: () -> Unit,
    modifier: Modifier = Modifier,
    onWatchAd: () -> Unit = {},
    onWatchAdWithReward: (((suspend () -> Unit) -> Unit))? = null,
    onNavigateUrl: (String) -> Unit = {},
    screenTimeDao: ScreenTimeDao? = null,
    reelHistory: ReelHistory? = null,
    currentSubpage: SettingsSubpage = SettingsSubpage.MAIN,
    onSubpageChange: (SettingsSubpage) -> Unit = {},
    encryptedStorage: EncryptedStorage? = null,
    onNavigateChatPinSetup: () -> Unit = {},
    onNavigateOnboarding: () -> Unit = {},
    onNavigateDebugMenu: () -> Unit = {}
) {
    val collectedSettings by repository.settingsFlow.collectAsState(initial = inputSettings ?: FocusSettings())
    val settings = inputSettings ?: collectedSettings
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val mainListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    var activeSubpage by remember(currentSubpage) { mutableStateOf(currentSubpage) }
    val setSubpage: (SettingsSubpage) -> Unit = { page ->
        activeSubpage = page
        onSubpageChange(page)
    }
    var showLegalDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    var pendingRewardAction by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    var adDialogReason by remember { mutableStateOf<String?>(null) }
    var showSupportAdDialog by remember { mutableStateOf(false) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }

    val onRequestAdReward: (action: suspend () -> Unit, reason: String) -> Unit = { action, reason ->
        if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {
            pendingRewardAction = action
            adDialogReason = reason
            showSupportAdDialog = true
        } else {
            scope.launch { action() }
        }
    }

    var versionTapCount by remember { mutableIntStateOf(0) }
    var lastVersionTapTime by remember { mutableStateOf(0L) }
    val onVersionTap: () -> Unit = {
        val now = System.currentTimeMillis()
        if (now - lastVersionTapTime > 2500L) {
            versionTapCount = 0
        }
        lastVersionTapTime = now
        val next = versionTapCount + 1
        versionTapCount = next
        if (!settings.developerOptionsEnabled) {
            if (next in 3..6) {
                val remaining = 7 - next
                Toast.makeText(context, "You are now $remaining steps away from being a developer", Toast.LENGTH_SHORT).show()
            } else if (next >= 7) {
                scope.launch { repository.setDeveloperOptionsEnabled(true) }
                Toast.makeText(context, "Developer options unlocked!", Toast.LENGTH_SHORT).show()
                versionTapCount = 0
            }
        } else {
            Toast.makeText(context, "Developer options already enabled", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler {
        if (activeSubpage == SettingsSubpage.CHOOSE_APP_ICON) {
            setSubpage(SettingsSubpage.EXTRAS)
        } else if (activeSubpage != SettingsSubpage.MAIN) {
            setSubpage(SettingsSubpage.MAIN)
        } else {
            onBack()
        }
    }

    if (showLegalDialog) {
        AlertDialog(
            onDismissRequest = { showLegalDialog = false },
            containerColor = Color(0xFF1C1C1E),
            title = {
                Text(
                    text = "Legal Disclaimer",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "FocusGram is an independent digital wellness and focus tool. " +
                            "It is NOT affiliated with, sponsored by, or endorsed by Meta Platforms, Inc. or Instagram.\n\n" +
                            "FocusGram operates entirely client-side via Android System WebView technology. " +
                            "No private APIs, authentication bypasses, or credentials interception are used. " +
                            "All preferences are stored strictly on-device.",
                    color = Color(0xFF8E8E93),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showLegalDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("Understood", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = Color(0xEB1C1C1E),
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .border(
                    BorderStroke(
                        1.dp,
                        Brush.verticalGradient(listOf(Color(0x38FFFFFF), Color(0x10FFFFFF)))
                    ),
                    RoundedCornerShape(24.dp)
                ),
            text = {
                val appIconBitmap = remember(context) {
                    AppIconManager.getIconBitmap(context, R.mipmap.ic_launcher)
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (appIconBitmap != null) {
                        Image(
                            bitmap = appIconBitmap.asImageBitmap(),
                            contentDescription = "FocusGram App Logo",
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "FocusGram App Logo",
                            tint = Color.White,
                            modifier = Modifier.size(54.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "FocusGram",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "v${com.ujwal.focusgram.BuildConfig.VERSION_NAME}",
                        color = Color(0xFF8E8E93),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onVersionTap() }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "A digital wellness and intentionality client for Instagram built with native performance. FocusGram helps you stay in control of your time with custom friction gates, mindful limits, client-side content hiders, and ad blocking. 100% private and on-device.",
                        color = Color(0xFFC7C7CC),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))

                    FocusGramCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = Color(0xFF242428),
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Ujwal223"))
                            context.startActivity(intent)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3A3A3C)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Developer",
                                    color = Color(0xFF8E8E93),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Ujwal (@Ujwal223)",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                tint = Color(0xFF8E8E93),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    FocusGramCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = Color(0xFF242428),
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Ujwal223/FocusGram"))
                            context.startActivity(intent)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3A3A3C)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = IOSBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "GitHub Repository",
                                    color = Color(0xFF8E8E93),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Ujwal223/FocusGram",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                tint = Color(0xFF8E8E93),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    FocusGramCard(
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = Color(0xFF242428),
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://focusgram.pages.dev"))
                            context.startActivity(intent)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3A3A3C)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = IOSBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Website",
                                    color = Color(0xFF8E8E93),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "focusgram.pages.dev",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                tint = Color(0xFF8E8E93),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAboutDialog = false }
                ) {
                    Text("Close", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showSupportAdDialog && adDialogReason != null) {
        AlertDialog(
            onDismissRequest = {
                showSupportAdDialog = false
                pendingRewardAction = null
            },
            containerColor = Color(0xFF1C1C1E),
            title = {
                Text(
                    text = "Support FocusGram",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = adDialogReason ?: "Please watch an ad in order to toggle this setting.",
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Your 20 seconds provides a meaningful contribution to the continuous open-source development of FocusGram.\n\nThank you for supporting this project.",
                        color = Color(0xFF8E8E93),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSupportAdDialog = false
                        val action = pendingRewardAction
                        pendingRewardAction = null
                        if (action != null) {
                            if (onWatchAdWithReward != null) {
                                onWatchAdWithReward(action)
                            } else {
                                scope.launch { action() }
                                onWatchAd()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("Watch Ad & Continue", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showSupportAdDialog = false
                        pendingRewardAction = null
                    },
                    border = BorderStroke(1.dp, Color(0xFF3A3A3C)),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IOSBg)
            .padding(WindowInsets.statusBars.asPaddingValues())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (activeSubpage == SettingsSubpage.CHOOSE_APP_ICON) {
                    setSubpage(SettingsSubpage.EXTRAS)
                } else if (activeSubpage != SettingsSubpage.MAIN) {
                    setSubpage(SettingsSubpage.MAIN)
                } else {
                    onBack()
                }
            }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = IOSTextPrimary
                )
            }
            Text(
                text = when (activeSubpage) {
                    SettingsSubpage.MAIN -> "Settings and activity"
                    SettingsSubpage.FOCUS -> "Focus Mode"
                    SettingsSubpage.GUARDRAILS -> "Time Control & Guardrails"
                    SettingsSubpage.EXTRAS -> "Extras"
                    SettingsSubpage.CHOOSE_APP_ICON -> "Choose App Icon"
                    SettingsSubpage.NOTIFICATIONS -> "Privacy & Notifications"
                    SettingsSubpage.GHOST -> "Ghost Mode"
                    SettingsSubpage.LICENSES -> "Open Source Licenses & Acknowledgements"
                    SettingsSubpage.CHAT_SECURITY -> "Chat/DM Lock"
                    SettingsSubpage.DEVELOPER -> "Developer Options"
                },
                color = IOSTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        when (activeSubpage) {
            SettingsSubpage.MAIN -> {
                MainSettingsContent(
                    settings = settings,
                    listState = mainListState,
                    onNavigateSubpage = { setSubpage(it) },
                    onNavigateAppLock = onNavigateAppLock,
                    onNavigateScreenTime = onNavigateScreenTime,
                    onNavigateReelsHistory = onNavigateReelsHistory,
                    onNavigateFollowInsights = onNavigateFollowInsights,
                    onWatchAd = onWatchAd,
                    onShowLegal = { showLegalDialog = true },
                    onShowAbout = { showAboutDialog = true },
                    onNavigateOnboarding = onNavigateOnboarding,
                    onNavigateDebugMenu = onNavigateDebugMenu,
                    onCheckUpdates = {
                        if (!isCheckingUpdate) {
                            isCheckingUpdate = true
                            scope.launch {
                                val service = UpdateCheckerService(context, repository)
                                when (val res = service.checkForUpdates(ignoreDismissed = true)) {
                                    is UpdateCheckResult.Available -> {
                                        availableUpdate = res.updateInfo
                                    }
                                    is UpdateCheckResult.UpToDate -> {
                                        Toast.makeText(context, "FocusGram is up to date!", Toast.LENGTH_SHORT).show()
                                    }
                                    is UpdateCheckResult.Failed -> {
                                        Toast.makeText(context, "Could not check updates: ${res.reason}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                isCheckingUpdate = false
                            }
                        }
                    },
                    onVersionTap = onVersionTap,
                    screenTimeDao = screenTimeDao,
                    reelHistory = reelHistory
                )
            }
            SettingsSubpage.FOCUS -> {
                FocusModeSubpage(
                    repository = repository,
                    settings = settings,
                    onRequestAdReward = onRequestAdReward
                )
            }
            SettingsSubpage.GUARDRAILS -> {
                GuardrailsSubpage(
                    repository = repository,
                    settings = settings,
                    screenTimeDao = screenTimeDao,
                    onWatchAd = onWatchAd
                )
            }
            SettingsSubpage.EXTRAS -> {
                ExtrasSubpage(
                    repository = repository,
                    settings = settings,
                    onRequestAdReward = onRequestAdReward,
                    onNavigateUrl = { url ->
                        onNavigateUrl(url)
                        onBack()
                    },
                    onNavigateChooseIcon = { setSubpage(SettingsSubpage.CHOOSE_APP_ICON) }
                )
            }
            SettingsSubpage.CHOOSE_APP_ICON -> {
                ChooseAppIconSubpage(
                    repository = repository,
                    settings = settings,
                    onBack = { setSubpage(SettingsSubpage.EXTRAS) }
                )
            }
            SettingsSubpage.NOTIFICATIONS -> {
                NotificationsSubpage(repository = repository, settings = settings)
            }
            SettingsSubpage.GHOST -> {
                GhostModeSubpage(
                    repository = repository,
                    settings = settings,
                    onRequestAdReward = onRequestAdReward
                )
            }
            SettingsSubpage.LICENSES -> {
                LicensesSubpage()
            }
            SettingsSubpage.CHAT_SECURITY -> {
                ChatSecuritySubpage(
                    repository = repository,
                    settings = settings,
                    encryptedStorage = encryptedStorage,
                    onNavigateChatPinSetup = onNavigateChatPinSetup
                )
            }
            SettingsSubpage.DEVELOPER -> {
                DeveloperSubpage(
                    repository = repository,
                    settings = settings,
                    onNavigateDebugMenu = onNavigateDebugMenu,
                    onWatchAd = onWatchAd
                )
            }
        }

        availableUpdate?.let { update ->
            AlertDialog(
                onDismissRequest = { availableUpdate = null },
                title = {
                    Text(
                        text = "FocusGram v${update.latestVersion} Available",
                        color = IOSTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "A new release is available on GitHub.",
                            color = IOSTextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = update.whatsNew.ifBlank { "Performance improvements and bug fixes." },
                            color = IOSTextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val targetUrl = update.downloadUrl ?: update.releaseUrl
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                            availableUpdate = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = IOSBlue)
                    ) {
                        Text("Download", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    OutlinedButton(onClick = { availableUpdate = null }) {
                        Text("Later", color = IOSTextSecondary)
                    }
                },
                containerColor = IOSGroupBg
            )
        }
    }
}

@Composable
private fun MainSettingsContent(
    settings: FocusSettings,
    listState: LazyListState,
    onNavigateSubpage: (SettingsSubpage) -> Unit,
    onNavigateAppLock: () -> Unit,
    onNavigateScreenTime: () -> Unit,
    onNavigateReelsHistory: () -> Unit,
    onNavigateFollowInsights: () -> Unit = {},
    onWatchAd: () -> Unit,
    onShowLegal: () -> Unit,
    onShowAbout: () -> Unit,
    onNavigateOnboarding: () -> Unit,
    onNavigateDebugMenu: () -> Unit,
    onCheckUpdates: () -> Unit,
    onVersionTap: () -> Unit = {},
    screenTimeDao: ScreenTimeDao? = null,
    reelHistory: ReelHistory? = null
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayStr = remember { dateFormat.format(Date()) }
    val todayRecord by (screenTimeDao?.getForDate(todayStr) ?: flowOf(null)).collectAsState(initial = null)
    val todayWatchedFromHistory by (reelHistory?.todayCount ?: flowOf(0)).collectAsState(initial = 0)

    val todaySeconds = todayRecord?.seconds ?: 0
    val todayReelsSeconds = todayRecord?.reelsSeconds ?: 0
    val todayReelsWatched = if (reelHistory != null) todayWatchedFromHistory else (todayRecord?.reelsWatched ?: 0)

    val appTimeText = when {
        todaySeconds < 60 -> "${todaySeconds}s"
        todaySeconds % 60 == 0 -> "${todaySeconds / 60}m"
        else -> "${todaySeconds / 60}m ${todaySeconds % 60}s"
    }
    val reelsTimeText = when {
        todayReelsSeconds < 60 -> "${todayReelsSeconds}s"
        todayReelsSeconds % 60 == 0 -> "${todayReelsSeconds / 60}m"
        else -> "${todayReelsSeconds / 60}m ${todayReelsSeconds % 60}s"
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        val showSupportBanner = !settings.hideSupportBanner &&
            (!com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS || settings.adRewardsEnabled)
        if (showSupportBanner) {
            item {
                IOSGroupedCard(modifier = Modifier.padding(top = 10.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2C2C2E))
                                .border(0.5.dp, Color(0xFF3A3A3C), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Support FocusGram",
                                color = IOSTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "100% free and open-source. Help support development voluntarily!",
                                color = IOSTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS) {
                            Button(
                                onClick = onWatchAd,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(21.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = Color.Black
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Watch Ad",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://buymemomo.com/ujwal"))
                                context.startActivity(intent)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(21.dp),
                            border = BorderStroke(1.dp, Color(0xFF3A3A3C)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color(0xFF1C1C1E),
                                contentColor = Color.White
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = Color.White
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Donate",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        item {
            IOSGroupedCard(modifier = Modifier.padding(top = 10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = appTimeText, color = IOSTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(text = "App Time", color = Color(0xFF8E8E93), fontSize = 11.sp)
                    }
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color(0xFF2C2C2E)))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = reelsTimeText, color = IOSTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(text = "Reels Time", color = Color(0xFF8E8E93), fontSize = 11.sp)
                    }
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color(0xFF2C2C2E)))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "$todayReelsWatched", color = IOSTextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(text = "Reels Watched", color = Color(0xFF8E8E93), fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            IOSSectionTitle(title = "FOCUS & DIGITAL WELLBEING")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Focus Mode",
                    subtitle = if (settings.minimalModeEnabled) "Minimal mode enabled" else "Minimal mode, feed blur, autoplay and distraction blockers",
                    icon = Icons.Default.Block,
                    iconBgColor = IOSRed,
                    onClick = { onNavigateSubpage(SettingsSubpage.FOCUS) }
                )
                IOSSettingsRow(
                    title = "Time Control & Guardrails",
                    subtitle = "Daily limit timer, cooldown between sessions, mindful gates",
                    icon = Icons.Default.Timer,
                    iconBgColor = IOSOrange,
                    onClick = { onNavigateSubpage(SettingsSubpage.GUARDRAILS) },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "EXTRAS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Extras",
                    subtitle = if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {
                        "Launch page, custom bio fonts, grayscale, app icons & media downloader"
                    } else {
                        "Launch page, custom bio fonts, grayscale & app icons"
                    },
                    icon = Icons.Default.Star,
                    iconBgColor = IOSBlue,
                    onClick = { onNavigateSubpage(SettingsSubpage.EXTRAS) },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "SECURITY & PRIVACY")
            IOSGroupedCard {
                val isBiometricsActive = settings.appLockEnabled && settings.biometricEnabled
                IOSSettingsRow(
                    title = "App Lock",
                    subtitle = when {
                        !settings.appLockEnabled -> "Off"
                        isBiometricsActive -> "PIN & Biometrics enabled"
                        else -> "4-Digit PIN enabled"
                    },
                    icon = if (isBiometricsActive) Icons.Default.Fingerprint else Icons.Default.Lock,
                    iconBgColor = if (isBiometricsActive) IOSGreen else IOSOrange,
                    trailingText = if (settings.appLockEnabled) "Enabled" else "Off",
                    onClick = onNavigateAppLock
                )
                IOSSettingsRow(
                    title = "Chat/DM Lock",
                    subtitle = if (settings.chatLockAll || settings.lockedChatIds.isNotEmpty()) "Active · Locked conversations" else "Lock inbox & chats with PIN/Biometrics",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    iconBgColor = IOSBlue,
                    onClick = { onNavigateSubpage(SettingsSubpage.CHAT_SECURITY) }
                )
                val ghostAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                IOSSettingsRow(
                    title = "Ghost Mode (Stealth)",
                    subtitle = when {
                        !com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS -> "Not available in F-Droid flavour"
                        !settings.adRewardsEnabled -> "Feature Unavailable: Something is turned off in developer setting."
                        settings.ghostModeEnabled -> "Active · Hiding story seen & read receipts"
                        else -> "Off · Browse with privacy and stealth"
                    },
                    icon = Icons.Default.VisibilityOff,
                    iconBgColor = IOSPurple,
                    trailingText = if (!ghostAvailable) "Unavailable" else if (settings.ghostModeEnabled) "On" else "Off",
                    onClick = if (ghostAvailable) ({ onNavigateSubpage(SettingsSubpage.GHOST) }) else null,
                    enabled = ghostAvailable
                )
                IOSSettingsRow(
                    title = "Privacy & Notifications",
                    subtitle = "Link tracking parameter stripper & session timer alerts",
                    icon = Icons.Default.Notifications,
                    iconBgColor = IOSTeal,
                    onClick = { onNavigateSubpage(SettingsSubpage.NOTIFICATIONS) },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "STATS & HISTORY")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Screen Time Dashboard",
                    subtitle = "Daily & weekly usage breakdown, reels statistics, and charts",
                    icon = Icons.Default.Timer,
                    iconBgColor = IOSGreen,
                    onClick = onNavigateScreenTime
                )
                IOSSettingsRow(
                    title = "Reels Watch History",
                    subtitle = "Search, review, and manage reels you previously watched",
                    icon = Icons.Default.History,
                    iconBgColor = IOSBlue,
                    onClick = onNavigateReelsHistory,
                    showDivider = true
                )
                val followInsightsAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                IOSSettingsRow(
                    title = "Follow Insights",
                    subtitle = when {
                        followInsightsAvailable -> "Track follower & following changes locally on-device"
                        !com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS -> "Not available in F-Droid flavour"
                        else -> "Feature Unavailable: Something is turned off in developer setting."
                    },
                    icon = Icons.Default.Group,
                    iconBgColor = IOSPurple,
                    onClick = if (followInsightsAvailable) onNavigateFollowInsights else null,
                    showDivider = false,
                    enabled = followInsightsAvailable
                )
            }
        }

        item {
            IOSSectionTitle(title = "ABOUT")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "About FocusGram",
                    subtitle = "Overview, developer, and source repository",
                    icon = Icons.Default.Info,
                    iconBgColor = Color(0xFF007AFF),
                    onClick = onShowAbout
                )
                IOSSettingsRow(
                    title = "Legal Disclaimer",
                    subtitle = "Client-side non-affiliated focus tool",
                    icon = Icons.Default.Info,
                    iconBgColor = Color(0xFF3A3A3C),
                    onClick = onShowLegal
                )
                val showUpdateRow = com.ujwal.focusgram.BuildConfig.ENABLE_IN_APP_UPDATER && !settings.disableAutoUpdateCheck
                IOSSettingsRow(
                    title = "Open Source Licenses & Acknowledgements",
                    subtitle = "AGPL-3.0 and third-party dependencies",
                    icon = Icons.Default.Security,
                    iconBgColor = Color(0xFF3A3A3C),
                    trailingText = "v${com.ujwal.focusgram.BuildConfig.VERSION_NAME}",
                    onClick = {
                        onVersionTap()
                        onNavigateSubpage(SettingsSubpage.LICENSES)
                    },
                    showDivider = com.ujwal.focusgram.BuildConfig.DEBUG || showUpdateRow || settings.developerOptionsEnabled
                )
                if (com.ujwal.focusgram.BuildConfig.DEBUG) {
                    IOSSettingsRow(
                        title = "Welcome & Privacy Guide",
                        subtitle = "Revisit setup, login security & link preferences",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        iconBgColor = Color(0xFF34C759),
                        onClick = onNavigateOnboarding,
                        showDivider = showUpdateRow || settings.developerOptionsEnabled
                    )
                }
                if (showUpdateRow) {
                    IOSSettingsRow(
                        title = "Check for Updates",
                        subtitle = "Look for newer FocusGram releases on GitHub",
                        icon = Icons.Default.SystemUpdate,
                        iconBgColor = Color(0xFF34C759),
                        onClick = onCheckUpdates,
                        showDivider = settings.developerOptionsEnabled
                    )
                }
                if (settings.developerOptionsEnabled) {
                    IOSSettingsRow(
                        title = "Developer Options",
                        subtitle = "Overrides, debug triggers, and engine controls",
                        icon = Icons.Default.Build,
                        iconBgColor = Color(0xFF5856D6),
                        onClick = { onNavigateSubpage(SettingsSubpage.DEVELOPER) },
                        showDivider = false
                    )
                }
            }
        }

        if (com.ujwal.focusgram.BuildConfig.DEBUG || settings.enableDebugMenu) {
            item {
                IOSSectionTitle(title = "DEVELOPER DIAGNOSTICS")
                IOSGroupedCard {
                    IOSSettingsRow(
                        title = "Debug Diagnostics Menu",
                        subtitle = "Adjust session time, skip cooldowns & limits, simulate notices",
                        icon = Icons.Default.BugReport,
                        iconBgColor = IOSOrange,
                        onClick = onNavigateDebugMenu,
                        showDivider = false
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun FocusModeSubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    onRequestAdReward: (action: suspend () -> Unit, reason: String) -> Unit = { _, _ -> }
) {
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "MINIMALIST EXPERIENCE")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Minimal Mode",
                    subtitle = "Only DMs and your Profile are accessible. Reels, Explore, and feed posts are strictly disabled. Friends' sent reels work in DMs via Reel Lock; posts sent by friends will not load.",
                    icon = Icons.Default.DarkMode,
                    iconBgColor = Color(0xFF636366),
                    checked = settings.minimalModeEnabled,
                    onCheckedChange = { scope.launch { repository.setMinimalMode(it) } }
                )
                IOSSettingsRow(
                    title = "Hide Feed Posts",
                    subtitle = "Eliminate all posts on the home feed to stop doomscrolling",
                    icon = Icons.Default.VisibilityOff,
                    iconBgColor = IOSRed,
                    checked = settings.hideFeedPosts,
                    onCheckedChange = { scope.launch { repository.setHideFeedPosts(it) } },
                    showDivider = true
                )
                IOSSettingsRow(
                    title = "Block Direct Messages",
                    subtitle = "Disable DM access for deep focus sessions",
                    icon = Icons.Default.Block,
                    iconBgColor = IOSRed,
                    checked = settings.noDMs,
                    onCheckedChange = { scope.launch { repository.setNoDMs(it) } },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "CONTENT FILTERING")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Blur Home Feed",
                    subtitle = "Blur all posts, videos, and multi-image carousels on the home feed",
                    icon = Icons.Default.Visibility,
                    iconBgColor = IOSTeal,
                    checked = settings.blurFeed,
                    onCheckedChange = { scope.launch { repository.setBlurFeed(it) } }
                )
                IOSSettingsRow(
                    title = "Blur Explore Grid",
                    subtitle = "Blur explore grid thumbnails until tapped",
                    icon = Icons.Default.Visibility,
                    iconBgColor = IOSTeal,
                    checked = settings.blurExplore,
                    onCheckedChange = { scope.launch { repository.setBlurExplore(it) } }
                )
                IOSSettingsRow(
                    title = "Blur Videos",
                    subtitle = "Blur video thumbnails until revealed",
                    icon = Icons.Default.Visibility,
                    iconBgColor = IOSTeal,
                    checked = settings.blurReels,
                    onCheckedChange = { scope.launch { repository.setBlurReels(it) } }
                )
                IOSSettingsRow(
                    title = "Unblur Mode",
                    subtitle = if (settings.unblurMode == "hold") "Hold 350ms to reveal post (stays revealed)" else "Single tap reveals post (stays revealed)",
                    icon = Icons.Default.Visibility,
                    iconBgColor = IOSBlue,
                    trailingText = if (settings.unblurMode == "hold") "Hold (350ms)" else "Tap",
                    onClick = {
                        val nextMode = if (settings.unblurMode == "hold") "tap" else "hold"
                        scope.launch { repository.setUnblurMode(nextMode) }
                    },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "DISTRACTION BLOCKERS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Hide Stories Tray",
                    subtitle = "Eliminate stories carousel at the top of the feed",
                    icon = Icons.Default.PlayArrow,
                    iconBgColor = IOSRed,
                    checked = settings.noStories,
                    onCheckedChange = { scope.launch { repository.setNoStories(it) } }
                )
                IOSSettingsRow(
                    title = "Hide Notes Tray",
                    subtitle = "Eliminate notes carousel at the top of direct messages",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    iconBgColor = IOSBlue,
                    checked = settings.hideNotesTray,
                    onCheckedChange = { scope.launch { repository.setHideNotesTray(it) } }
                )
                IOSSettingsRow(
                    title = "Block Video Autoplay",
                    subtitle = "Stop videos and reels from playing automatically until tapped",
                    icon = Icons.Default.PlayArrow,
                    iconBgColor = IOSBlue,
                    checked = settings.noAutoplay,
                    onCheckedChange = { scope.launch { repository.setNoAutoplay(it) } }
                )
                IOSSettingsRow(
                    title = "Block Reels & Short Videos",
                    subtitle = "Remove addictive short-form algorithmic reels tab & clips",
                    icon = Icons.Default.Block,
                    iconBgColor = IOSRed,
                    checked = settings.noReels,
                    onCheckedChange = { scope.launch { repository.setNoReels(it) } }
                )
                IOSSettingsRow(
                    title = "Block Reels Swiping in DMs",
                    subtitle = "Watch reels sent to you in DMs without doomscrolling into suggested reels feeds",
                    icon = Icons.Default.Lock,
                    iconBgColor = IOSPurple,
                    checked = settings.blockDmReelsSwiping,
                    onCheckedChange = { scope.launch { repository.setBlockDmReelsSwiping(it) } },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "VANITY METRICS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Hide Like Counts",
                    subtitle = "Remove like numbers across posts and reels",
                    icon = Icons.Default.Favorite,
                    iconBgColor = IOSRed,
                    checked = settings.hideLikeCounts,
                    onCheckedChange = { scope.launch { repository.setHideLikeCounts(it) } }
                )
                IOSSettingsRow(
                    title = "Hide Follower Counts",
                    subtitle = "Conceal follower statistics on profile views",
                    icon = Icons.Default.Star,
                    iconBgColor = IOSOrange,
                    checked = settings.hideFollowerCounts,
                    onCheckedChange = { scope.launch { repository.setHideFollowerCounts(it) } },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "AD BLOCKING")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Ad Blocker",
                    subtitle = "Block sponsored ads, tracking banners, and promo tiles",
                    icon = Icons.Default.Block,
                    iconBgColor = IOSGreen,
                    checked = settings.noAds,
                    onCheckedChange = { willEnable ->
                        if (willEnable && com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS) {
                            onRequestAdReward(
                                { repository.setNoAds(true) },
                                "Please watch an ad in order to re-enable Ad Blocking."
                            )
                        } else {
                            scope.launch { repository.setNoAds(willEnable) }
                        }
                    },
                    showDivider = false
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun GuardrailsSubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    screenTimeDao: ScreenTimeDao? = null,
    onWatchAd: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayStr = remember { dateFormat.format(Date()) }
    val todayRecord by (screenTimeDao?.getForDate(todayStr) ?: flowOf(null)).collectAsState(initial = null)
    val todaySeconds = todayRecord?.seconds ?: 0
    val baseDailyLimitSec = settings.dailyLimitMinutes * 60
    val isDailyLimitHit = settings.dailyLimitMinutes > 0 && todaySeconds >= baseDailyLimitSec
    val isNearDailyLimit = settings.dailyLimitMinutes > 15 && (baseDailyLimitSec - todaySeconds) in 0..300
    val isDailyLimitLocked = settings.dailyLimitMinutes > 0 && (isDailyLimitHit || isNearDailyLimit)

    val lastSessionEndTimestamp by repository.lastSessionEndTimestampFlow.collectAsState(initial = 0L)
    val isCooldownActive = settings.cooldownMinutes > 0 && lastSessionEndTimestamp > 0L &&
            (System.currentTimeMillis() - lastSessionEndTimestamp < settings.cooldownMinutes.toLong() * 60L * 1000L)

    var showDailyLimitModal by remember { mutableStateOf(false) }
    var showCooldownModal by remember { mutableStateOf(false) }
    var showBreathModal by remember { mutableStateOf(false) }
    var showFrictionModal by remember { mutableStateOf(false) }
    var showDailyLimitExhaustedDialog by remember { mutableStateOf(false) }
    var showCooldownActiveDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "SESSION LIMITS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Daily Limit Timer",
                    subtitle = if (isDailyLimitLocked) "Limit locked to preserve digital discipline" else "Max daily usage before Instagram locks",
                    icon = Icons.Default.Timer,
                    iconBgColor = if (isDailyLimitLocked) Color(0xFF636366) else IOSOrange,
                    trailingText = if (settings.dailyLimitMinutes > 0) TimeFormatters.formatMinutes(settings.dailyLimitMinutes) else "Off",
                    onClick = {
                        if (isDailyLimitLocked) {
                            showDailyLimitExhaustedDialog = true
                        } else {
                            showDailyLimitModal = true
                        }
                    }
                )
                IOSSettingsRow(
                    title = "Cooldown Between Sessions",
                    subtitle = if (isCooldownActive) "Cooldown currently active (Locked)" else "Mandatory resting pause between sessions",
                    icon = Icons.Default.Timer,
                    iconBgColor = if (isCooldownActive) Color(0xFF636366) else IOSBlue,
                    trailingText = if (settings.cooldownMinutes > 0) TimeFormatters.formatMinutes(settings.cooldownMinutes) else "Off",
                    onClick = {
                        if (isCooldownActive) {
                            showCooldownActiveDialog = true
                        } else {
                            showCooldownModal = true
                        }
                    },
                    showDivider = true
                )
                IOSSettingsRow(
                    title = "Reels Session Timer",
                    subtitle = "Ask for a time or reel-count limit before watching Reels",
                    icon = Icons.Default.PlayArrow,
                    iconBgColor = IOSPurple,
                    checked = settings.reelsSessionTimerEnabled,
                    onCheckedChange = { scope.launch { repository.setReelsSessionTimerEnabled(it) } },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "MINDFUL GATES")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Mindful Breath Gate",
                    subtitle = "Deep breath meditation before Instagram opens",
                    icon = Icons.Default.Notifications,
                    iconBgColor = IOSTeal,
                    trailingText = if (settings.showBreathGate && settings.breathGateSeconds > 0) "${settings.breathGateSeconds}s" else "Off",
                    onClick = { showBreathModal = true }
                )
                IOSSettingsRow(
                    title = "Effort Friction Challenge",
                    subtitle = "Type a mindful reflection phrase before unlock",
                    icon = Icons.Default.Lock,
                    iconBgColor = IOSPurple,
                    trailingText = if (settings.effortFrictionEnabled && settings.wordChallengeCount > 0) "${settings.wordChallengeCount} words" else "Off",
                    onClick = { showFrictionModal = true },
                    showDivider = false
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    if (showDailyLimitModal) {
        val dailyLimitOptions = remember { listOf(0, 15, 30, 45, 60, 90, 120, 180, 240) }
        val selectedDailyIndex = remember(settings.dailyLimitMinutes) {
            dailyLimitOptions.indexOf(settings.dailyLimitMinutes).takeIf { it >= 0 }
                ?: dailyLimitOptions.indexOfFirst { it >= settings.dailyLimitMinutes }.coerceAtLeast(0)
        }
        WheelPickerModalDialog(
            title = "Daily Limit Timer",
            subtitle = "Choose maximum daily allowed usage time before Instagram locks",
            options = dailyLimitOptions,
            initialIndex = selectedDailyIndex,
            onDismiss = { showDailyLimitModal = false },
            onConfirm = { mins -> scope.launch { repository.setDailyLimitMinutes(mins) } },
            labelProvider = { mins -> if (mins == 0) "Off" else TimeFormatters.formatMinutes(mins) }
        )
    }

    if (showCooldownModal) {
        val cooldownOptions = remember { listOf(0, 1, 2, 5, 10, 15, 30, 45, 60) }
        val selectedCooldownIndex = remember(settings.cooldownMinutes) {
            cooldownOptions.indexOf(settings.cooldownMinutes).takeIf { it >= 0 }
                ?: cooldownOptions.indexOfFirst { it >= settings.cooldownMinutes }.coerceAtLeast(0)
        }
        WheelPickerModalDialog(
            title = "Cooldown Between Sessions",
            subtitle = "Choose mandatory resting period after completing a session",
            options = cooldownOptions,
            initialIndex = selectedCooldownIndex,
            onDismiss = { showCooldownModal = false },
            onConfirm = { mins -> scope.launch { repository.setCooldownMinutes(mins) } },
            labelProvider = { mins ->
                when {
                    mins == 0 -> "Off"
                    mins < 60 -> "$mins min"
                    else -> "1 hour"
                }
            }
        )
    }

    if (showBreathModal) {
        val breathOptions = remember { listOf(0, 3, 5, 10, 15, 20, 30, 60) }
        val currentBreathVal = if (settings.showBreathGate) settings.breathGateSeconds else 0
        val selectedBreathIndex = remember(currentBreathVal) {
            breathOptions.indexOf(currentBreathVal).takeIf { it >= 0 }
                ?: breathOptions.indexOfFirst { it >= currentBreathVal }.coerceAtLeast(0)
        }
        WheelPickerModalDialog(
            title = "Mindful Breath Gate",
            subtitle = "Choose breath pause length before opening Instagram",
            options = breathOptions,
            initialIndex = selectedBreathIndex,
            onDismiss = { showBreathModal = false },
            onConfirm = { sec ->
                scope.launch {
                    if (sec == 0) repository.setBreathGate(false, 0)
                    else repository.setBreathGate(true, sec)
                }
            },
            labelProvider = { sec -> if (sec == 0) "Off" else "$sec seconds" }
        )
    }

    if (showFrictionModal) {
        val frictionOptions = remember { listOf(0, 10, 15, 20, 30, 50) }
        val currentFrictionVal = if (settings.effortFrictionEnabled) settings.wordChallengeCount else 0
        val selectedFrictionIndex = remember(currentFrictionVal) {
            frictionOptions.indexOf(currentFrictionVal).takeIf { it >= 0 }
                ?: frictionOptions.indexOfFirst { it >= currentFrictionVal }.coerceAtLeast(0)
        }
        WheelPickerModalDialog(
            title = "Effort Friction Challenge",
            subtitle = "Choose phrase word challenge length to bypass lock",
            options = frictionOptions,
            initialIndex = selectedFrictionIndex,
            onDismiss = { showFrictionModal = false },
            onConfirm = { words ->
                scope.launch {
                    if (words == 0) repository.setEffortFriction(false, 0)
                    else repository.setEffortFriction(true, words)
                }
            },
            labelProvider = { words -> if (words == 0) "Off" else "$words words" }
        )
    }

    if (showDailyLimitExhaustedDialog) {
        AlertDialog(
            onDismissRequest = { showDailyLimitExhaustedDialog = false },
            containerColor = Color(0xFF1C1C1E),
            title = {
                Text(
                    text = "Daily Limit Locked",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                val message = if (isDailyLimitHit) {
                    "Your daily screen time limit (${TimeFormatters.formatMinutes(settings.dailyLimitMinutes)}) has already been reached today. To protect your digital discipline, this limit cannot be changed or increased today."
                } else {
                    "You are within 5 minutes of reaching your daily limit (${TimeFormatters.formatMinutes(settings.dailyLimitMinutes)}). To prevent impulsive limit increases, the setting is locked while near the limit."
                }
                Text(
                    text = message,
                    color = Color(0xFF8E8E93),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showDailyLimitExhaustedDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showCooldownActiveDialog) {
        AlertDialog(
            onDismissRequest = { showCooldownActiveDialog = false },
            containerColor = Color(0xFF1C1C1E),
            title = {
                Text(
                    text = "Cooldown Active",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "A mandatory resting pause between sessions is currently active. You cannot change this setting until the active cooldown expires.",
                    color = Color(0xFF8E8E93),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showCooldownActiveDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun <T> WheelPickerModalDialog(
    title: String,
    subtitle: String,
    options: List<T>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onConfirm: (T) -> Unit,
    labelProvider: (T) -> String
) {
    var selectedIdx by remember { mutableStateOf(initialIndex.coerceIn(0, options.lastIndex)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C1E),
        title = {
            Column {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                CupertinoOptionWheelPicker(
                    options = options,
                    selectedIndex = selectedIdx,
                    onOptionSelected = { idx, _ -> selectedIdx = idx },
                    labelProvider = labelProvider,
                    visibleItemsCount = 3,
                    itemHeight = 40.dp,
                    showGradientShadows = false
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(options[selectedIdx])
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, Color(0xFF3A3A3C)),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color.White
                )
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun GhostModeSubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    onRequestAdReward: (action: suspend () -> Unit, reason: String) -> Unit = { _, _ -> }
) {
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "GHOST MODE (STEALTH)")
            IOSGroupedCard {
                val ghostAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                IOSSettingsRow(
                    title = "Ghost Mode",
                    subtitle = when {
                        ghostAvailable -> "Browse Instagram without leaving footprints or read receipts"
                        !com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS -> "Not available in F-Droid flavour"
                        else -> "Feature Unavailable: Something is turned off in developer setting."
                    },
                    icon = Icons.Default.VisibilityOff,
                    iconBgColor = IOSPurple,
                    checked = if (ghostAvailable) settings.ghostModeEnabled else false,
                    onCheckedChange = { newState ->
                        if (ghostAvailable) {
                            val actionDesc = if (newState) "enable" else "disable"
                            onRequestAdReward(
                                { repository.setGhostMode(newState) },
                                "Please watch an ad in order to $actionDesc Ghost Mode."
                            )
                        }
                    },
                    showDivider = ghostAvailable && settings.ghostModeEnabled,
                    enabled = ghostAvailable
                )

                if (ghostAvailable && settings.ghostModeEnabled) {
                    IOSSettingsRow(
                        title = "Hide Story Seen",
                        subtitle = "View stories without appearing in creator viewer lists",
                        icon = Icons.Default.VisibilityOff,
                        iconBgColor = IOSBlue,
                        checked = settings.ghostHideStorySeen,
                        onCheckedChange = { scope.launch { repository.setGhostHideStorySeen(it) } },
                        isDependent = true
                    )
                    IOSSettingsRow(
                        title = "Hide DM Read Receipts",
                        subtitle = "Open direct messages without triggering Seen notifications",
                        icon = Icons.Default.VisibilityOff,
                        iconBgColor = IOSTeal,
                        checked = settings.ghostHideDirectSeen,
                        onCheckedChange = { scope.launch { repository.setGhostHideDirectSeen(it) } },
                        isDependent = true
                    )
                    IOSSettingsRow(
                        title = "Suppress Typing Indicator",
                        subtitle = "Conceal typing status while composing in direct messages",
                        icon = Icons.Default.VisibilityOff,
                        iconBgColor = IOSOrange,
                        checked = settings.ghostHideTypingIndicator,
                        onCheckedChange = { scope.launch { repository.setGhostHideTypingIndicator(it) } },
                        showDivider = false,
                        isDependent = true
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Ghost Mode silently hooks in-browser dispatchers to prevent seen beacons from reaching Instagram servers. No account modifications or API alterations are performed.",
                color = Color(0xFF8E8E93),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun ExtrasSubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    onRequestAdReward: (action: suspend () -> Unit, reason: String) -> Unit = { _, _ -> },
    onNavigateUrl: (String) -> Unit = {},
    onNavigateChooseIcon: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var showLaunchPageModal by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "DISPLAY")
            IOSGroupedCard {
                val isCustomLaunch = settings.startupPage != "home"
                IOSSettingsRow(
                    title = "Launch Page",
                    subtitle = if (isCustomLaunch) "Start on ${when (settings.startupPage) { "following" -> "Following Feed"; "favorites" -> "Favorites Feed"; "direct" -> "Direct Messages"; else -> "Home Feed" }}" else "Choose which page to open on app launch",
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    iconBgColor = IOSBlue,
                    checked = isCustomLaunch,
                    onCheckedChange = { isChecked ->
                        scope.launch {
                            if (isChecked) {
                                repository.setStartupPage("following")
                                showLaunchPageModal = true
                            } else {
                                repository.setStartupPage("home")
                            }
                        }
                    },
                    showDivider = true
                )
                if (isCustomLaunch) {
                    IOSSettingsRow(
                        title = "Selected Target",
                        subtitle = "Choose screen to open upon launch",
                        trailingText = when (settings.startupPage) {
                            "following" -> "Following Feed"
                            "favorites" -> "Favorites Feed"
                            "direct" -> "Direct Messages"
                            else -> "Home Feed"
                        },
                        onClick = { showLaunchPageModal = true },
                        showDivider = true,
                        isDependent = true
                    )
                }

                IOSSettingsRow(
                    title = "Extended DM File Uploads & Downloads",
                    subtitle = "Upload & download documents, fonts, e-books, code, archives & more in DMs",
                    icon = Icons.Default.Edit,
                    iconBgColor = IOSTeal,
                    checked = settings.dmExtendedFileUploadEnabled,
                    onCheckedChange = { enabled -> scope.launch { repository.setDmExtendedFileUploadEnabled(enabled) } },
                    showDivider = true
                )

                IOSSettingsRow(
                    title = "Custom Bio Fonts",
                    subtitle = "Interactive font transformation toolbar on profile edit",
                    icon = Icons.Default.Edit,
                    iconBgColor = IOSTeal,
                    checked = settings.customBioFontsEnabled,
                    onCheckedChange = { isChecked ->
                        scope.launch {
                            repository.setCustomBioFontsEnabled(isChecked)
                        }
                    },
                    showDivider = true
                )

                IOSSettingsRow(
                    title = "Grayscale Mode",
                    subtitle = "Strip high-dopamine saturated feed colors to curb addiction",
                    icon = Icons.Default.DarkMode,
                    iconBgColor = Color(0xFF636366),
                    checked = settings.grayscaleEnabled,
                    onCheckedChange = { scope.launch { repository.setGrayscale(it) } },
                    showDivider = true
                )

                IOSSettingsRow(
                    title = "Custom Icons",
                    subtitle = "Enable custom launcher and era icons",
                    icon = Icons.Default.Palette,
                    iconBgColor = IOSPurple,
                    checked = settings.customIconsEnabled,
                    onCheckedChange = { isChecked ->
                        scope.launch { repository.setCustomIconsEnabled(isChecked) }
                    },
                    showDivider = settings.customIconsEnabled
                )
                if (settings.customIconsEnabled) {
                    val activeOption = AppIconManager.IconOption.fromId(settings.appIcon)
                    IOSSettingsRow(
                        title = "Choose App Icon",
                        subtitle = "Select launcher icon style",
                        icon = Icons.Default.Palette,
                        iconBgColor = IOSBlue,
                        trailingText = activeOption.displayName,
                        onClick = onNavigateChooseIcon,
                        showDivider = false,
                        isDependent = true
                    )
                }
            }
        }

        item {
            IOSSectionTitle(title = "MEDIA & TOOLS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Search Story Viewer List",
                    subtitle = "Real-time search bar inside story viewers modal",
                    icon = Icons.Default.Search,
                    iconBgColor = IOSBlue,
                    checked = settings.storySearchEnabled,
                    onCheckedChange = { isChecked ->
                        scope.launch {
                            repository.setStorySearchEnabled(isChecked)
                        }
                    },
                    showDivider = true
                )

                val mediaDownloaderAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                IOSSettingsRow(
                    title = "Media Downloader",
                    subtitle = when {
                        mediaDownloaderAvailable -> "Download media from Feed, Reels, and Profiles"
                        !com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS -> "Not available in F-Droid flavour"
                        else -> "Feature Unavailable: Something is turned off in developer setting."
                    },
                    icon = Icons.Default.Star,
                    iconBgColor = IOSOrange,
                    checked = if (mediaDownloaderAvailable) settings.videoDownloadEnabled else false,
                    onCheckedChange = { newState ->
                        if (mediaDownloaderAvailable) {
                            val actionDesc = if (newState) "enable" else "disable"
                            onRequestAdReward(
                                { repository.setVideoDownloadEnabled(newState) },
                                "Please watch an ad in order to $actionDesc the Media Downloader."
                            )
                        }
                    },
                    showDivider = false,
                    enabled = mediaDownloaderAvailable
                )
            }
        }

        item {
            IOSSectionTitle(title = "OTHERS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Portrait Only",
                    subtitle = "Lock app orientation to portrait mode",
                    icon = Icons.Default.StayCurrentPortrait,
                    iconBgColor = IOSBlue,
                    checked = settings.portraitOnly,
                    onCheckedChange = { isChecked ->
                        scope.launch {
                            repository.setPortraitOnly(isChecked)
                        }
                    },
                    showDivider = true
                )

                IOSSettingsRow(
                    title = "Show session time in bottom bar",
                    subtitle = "Render animated golden perimeter progress with sunset color transition on bottom navigation bar",
                    icon = Icons.Default.Timer,
                    iconBgColor = IOSOrange,
                    checked = settings.showSessionTimeInBottomBar,
                    onCheckedChange = { isChecked ->
                        scope.launch {
                            repository.setShowSessionTimeInBottomBar(isChecked)
                        }
                    },
                    showDivider = true
                )

                IOSSettingsRow(
                    title = "Instagram Account Settings",
                    subtitle = "Open official Instagram settings",
                    icon = Icons.Default.Settings,
                    iconBgColor = IOSPurple,
                    onClick = {
                        onNavigateUrl("https://www.instagram.com/accounts/settings/?entrypoint=profile")
                    },
                    showDivider = false
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    if (showLaunchPageModal) {
        val launchPages = remember {
            listOf(
                "home" to "Home Feed",
                "following" to "Following Feed",
                "favorites" to "Favorites Feed",
                "direct" to "Direct Messages"
            )
        }
        val currentIdx = remember(settings.startupPage) {
            launchPages.indexOfFirst { it.first == settings.startupPage }.coerceAtLeast(0)
        }
        WheelPickerModalDialog(
            title = "Launch Page",
            subtitle = "Choose which page opens when you launch FocusGram",
            options = launchPages,
            initialIndex = currentIdx,
            onDismiss = { showLaunchPageModal = false },
            onConfirm = { option ->
                scope.launch { repository.setStartupPage(option.first) }
            },
            labelProvider = { it.second }
        )
    }
}

@Composable
private fun ChooseAppIconSubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentIconId = settings.appIcon.ifEmpty { "default" }

    val coreOptions = remember {
        AppIconManager.IconOption.values().filter { it.category == "Core" }
    }
    val originalOptions = remember {
        AppIconManager.IconOption.values().filter { it.category == "Originals" }
    }
    val redesignOptions = remember {
        AppIconManager.IconOption.values().filter { it.category == "Redesigns" }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "CORE ICONS")
            IOSGroupedCard {
                coreOptions.forEachIndexed { index, option ->
                    val isSelected = currentIconId == option.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    repository.setAppIcon(option.id)
                                    AppIconManager.setAppIcon(context, option.id)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val iconBitmap = remember(option.iconRes) {
                            AppIconManager.getIconBitmap(context, option.iconRes)
                        }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) IOSBlue else Color.White.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (iconBitmap != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = iconBitmap.asImageBitmap(),
                                    contentDescription = option.displayName,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = IOSTextPrimary
                            )
                            Text(
                                text = option.subtitle,
                                fontSize = 12.sp,
                                color = IOSTextSecondary,
                                lineHeight = 16.sp
                            )
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Active",
                                tint = IOSBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (index < coreOptions.size - 1) {
                        androidx.compose.material3.HorizontalDivider(
                            color = IOSDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 80.dp)
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            IOSSectionTitle(title = "ORIGINALS")
            IOSGroupedCard {
                if (!com.ujwal.focusgram.BuildConfig.INCLUDE_ORIGINAL_ICONS) {
                    Text(
                        text = "For original icons, download GitHub version of the app",
                        fontSize = 14.sp,
                        color = IOSTextSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                } else {
                    originalOptions.forEachIndexed { index, option ->
                        val isSelected = currentIconId == option.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        repository.setAppIcon(option.id)
                                        AppIconManager.setAppIcon(context, option.id)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val iconBitmap = remember(option.iconRes) {
                                AppIconManager.getIconBitmap(context, option.iconRes)
                            }
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) IOSBlue else Color.White.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (iconBitmap != null) {
                                    androidx.compose.foundation.Image(
                                        bitmap = iconBitmap.asImageBitmap(),
                                        contentDescription = option.displayName,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.displayName,
                                    fontSize = 16.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = IOSTextPrimary
                                )
                                Text(
                                    text = option.subtitle,
                                    fontSize = 12.sp,
                                    color = IOSTextSecondary,
                                    lineHeight = 16.sp
                                )
                            }

                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Active",
                                    tint = IOSBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (index < originalOptions.size - 1) {
                            androidx.compose.material3.HorizontalDivider(
                                color = IOSDivider,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 80.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
            IOSSectionTitle(title = "REDESIGNS")
            IOSGroupedCard {
                redesignOptions.forEachIndexed { index, option ->
                    val isSelected = currentIconId == option.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    repository.setAppIcon(option.id)
                                    AppIconManager.setAppIcon(context, option.id)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val iconBitmap = remember(option.iconRes) {
                            AppIconManager.getIconBitmap(context, option.iconRes)
                        }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) IOSBlue else Color.White.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (iconBitmap != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = iconBitmap.asImageBitmap(),
                                    contentDescription = option.displayName,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                fontSize = 16.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = IOSTextPrimary
                            )
                            Text(
                                text = option.subtitle,
                                fontSize = 12.sp,
                                color = IOSTextSecondary,
                                lineHeight = 16.sp
                            )
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Active",
                                tint = IOSBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (index < redesignOptions.size - 1) {
                        androidx.compose.material3.HorizontalDivider(
                            color = IOSDivider,
                            thickness = 0.5.dp,
                            modifier = Modifier.padding(start = 80.dp)
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (com.ujwal.focusgram.BuildConfig.INCLUDE_ORIGINAL_ICONS) {
                    "Core, Original, and Redesign icons replace the application icon system-wide across Home Screen, App Drawer, and Recents."
                } else {
                    "Core and Redesign icons replace the application icon system-wide across Home Screen, App Drawer, and Recents."
                },
                color = Color(0xFF8E8E93),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun NotificationsSubpage(
    repository: SettingsRepository,
    settings: FocusSettings
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    var showDmWarningDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            scope.launch {
                repository.setDmNotificationsEnabled(true)
                com.ujwal.focusgram.feature.notifications.DmNotificationService.start(context)
                com.ujwal.focusgram.core.utils.BatteryOptimizationHelper.openBatteryOptimizationSettings(context)
            }
        }
    }

    val checkAndRequestNotificationPermission = { onGranted: () -> Unit ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onGranted()
            }
        } else {
            onGranted()
        }
    }

    if (showDmWarningDialog) {
        AlertDialog(
            onDismissRequest = { showDmWarningDialog = false },
            containerColor = if (isDark) Color(0xFF1C1C1E) else Color.White,
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    tint = IOSBlue,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Enable Message Notifications?",
                    color = if (isDark) Color.White else Color.Black,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• A persistent notification will remain active in the background.\n" +
                                "• Background listening may consume slightly more battery than usual.\n" +
                                "• Instagram may show your status as \"Active\".\n" +
                                "• Your messages are processed locally on-device and never stored or sent anywhere.",
                        color = if (isDark) Color(0xFFD1D5DB) else Color(0xFF3C3C43),
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDmWarningDialog = false
                        checkAndRequestNotificationPermission {
                            scope.launch {
                                repository.setDmNotificationsEnabled(true)
                                repository.setDmNotificationPreview(true)
                                com.ujwal.focusgram.feature.notifications.DmNotificationService.start(context)
                                com.ujwal.focusgram.core.utils.BatteryOptimizationHelper.openBatteryOptimizationSettings(context)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IOSBlue)
                ) {
                    Text("Turn On", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDmWarningDialog = false }) {
                    Text("Cancel", color = if (isDark) Color(0xFF8E8E93) else Color(0xFF6C6C70))
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "LINK PRIVACY")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Sanitize Shared Links",
                    subtitle = "Automatically strip tracking parameters (igsh, utm_*, fbclid) from URLs when opening or sharing",
                    icon = Icons.Default.Security,
                    iconBgColor = IOSGreen,
                    checked = settings.sanitizeLinks,
                    onCheckedChange = { scope.launch { repository.setSanitizeLinks(it) } },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "SESSION ALERTS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Session Expired Alerts",
                    subtitle = "Notify you immediately when your focus session timer finishes",
                    icon = Icons.Default.Notifications,
                    iconBgColor = IOSTeal,
                    checked = settings.notifySessionEnd,
                    onCheckedChange = { willEnable ->
                        if (willEnable) {
                            checkAndRequestNotificationPermission {
                                scope.launch { repository.setNotifySessionEnd(true) }
                            }
                            scope.launch { repository.setNotifySessionEnd(true) }
                        } else {
                            scope.launch { repository.setNotifySessionEnd(false) }
                        }
                    }
                )
                IOSSettingsRow(
                    title = "Live Session Time Counter",
                    subtitle = "Display live session elapsed time in Android notification shade",
                    icon = Icons.Default.Timer,
                    iconBgColor = IOSBlue,
                    checked = settings.notifyPersistent,
                    onCheckedChange = { willEnable ->
                        if (willEnable) {
                            checkAndRequestNotificationPermission {
                                scope.launch { repository.setNotifyPersistent(true) }
                            }
                            scope.launch { repository.setNotifyPersistent(true) }
                        } else {
                            scope.launch { repository.setNotifyPersistent(false) }
                        }
                    },
                    showDivider = settings.notifyPersistent
                )
                if (settings.notifyPersistent) {
                    IOSSettingsRow(
                        title = "Interval Alerts (Every 5 min)",
                        subtitle = "Play sound and show popup notification every 5 minutes",
                        icon = Icons.Default.NotificationsActive,
                        iconBgColor = IOSOrange,
                        checked = settings.notifyEvery5Minutes,
                        onCheckedChange = { willEnable ->
                            if (willEnable) {
                                checkAndRequestNotificationPermission {
                                    scope.launch { repository.setNotifyEvery5Minutes(true) }
                                }
                                scope.launch { repository.setNotifyEvery5Minutes(true) }
                            } else {
                                scope.launch { repository.setNotifyEvery5Minutes(false) }
                            }
                        },
                        showDivider = false,
                        isDependent = true
                    )
                }
            }
        }

        item {
            IOSSectionTitle(title = "DIRECT MESSAGE NOTIFICATIONS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Message Notifications",
                    subtitle = "Receive notifications when new direct messages arrive",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    iconBgColor = IOSBlue,
                    checked = settings.dmNotificationsEnabled,
                    onCheckedChange = { willEnable ->
                        if (willEnable) {
                            showDmWarningDialog = true
                        } else {
                            scope.launch {
                                repository.setDmNotificationsEnabled(false)
                                repository.setDmNotificationPreview(false)
                                com.ujwal.focusgram.feature.notifications.DmNotificationService.stop(context)
                            }
                        }
                    },
                    showDivider = settings.dmNotificationsEnabled
                )
                if (settings.dmNotificationsEnabled) {
                    IOSSettingsRow(
                        title = "Ignore Battery Optimization",
                        subtitle = "Prevent your phone from killing background message notifications",
                        icon = Icons.Default.Security,
                        iconBgColor = IOSOrange,
                        onClick = {
                            com.ujwal.focusgram.core.utils.BatteryOptimizationHelper.openBatteryOptimizationSettings(context)
                        },
                        showDivider = false,
                        isDependent = true
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun LicensesSubpage() {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "FOCUSGRAM LICENSE")
            IOSGroupedCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "GNU Affero General Public License v3.0 (AGPL-3.0)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "FocusGram is 100% free and open-source software. You are entitled to inspect, modify, study, and redistribute the application code under the terms of AGPL-3.0.\n\n" +
                                "Core Privacy Guarantees:\n" +
                                "• 100% Client-side execution\n" +
                                "• Zero analytics trackers, telemetry, or profiling\n" +
                                "• Zero proprietary ad SDKs or background tracking",
                        color = Color(0xFF8E8E93),
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        item {
            IOSSectionTitle(title = "DEVELOPER")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Ujwal (@Ujwal223)",
                    subtitle = "Creator & maintainer of FocusGram · Independent open-source developer",
                    icon = Icons.Default.Person,
                    iconUrl = "https://avatars.githubusercontent.com/u/74640103?s=120",
                    iconBgColor = IOSPurple,
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Ujwal223"))
                        context.startActivity(intent)
                    },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "THIRD-PARTY OPEN SOURCE LIBRARIES")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Mozilla GeckoView",
                    subtitle = "Mozilla Public License 2.0 · Independent privacy-focused Android browser engine",
                    iconRes = R.drawable.ic_credit_geckoview,
                    iconBgColor = Color(0xFF008787),
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://mozilla.github.io/geckoview/"))
                        context.startActivity(intent)
                    }
                )
                IOSSettingsRow(
                    title = "Ghostify",
                    subtitle = "MIT License · Groundbreaking research & telemetry suppression architecture",
                    icon = Icons.Default.VisibilityOff,
                    iconUrl = "https://lh3.googleusercontent.com/or_aQHbJ4j41UjtaQ9rsNZk93tPH9Xw_YASD3l-27SW3A_z8Qu1va8JOEcRKyDCRpcVdo1MncJta70iMqSBTmypRbtQ=s60",
                    iconBgColor = IOSPurple,
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Hendrizzzz/Ghostify"))
                        context.startActivity(intent)
                    }
                )
                IOSSettingsRow(
                    title = "Iconify",
                    subtitle = "Apache 2.0 · Universal icon framework powering bottom nav and system icons",
                    iconRes = R.drawable.ic_credit_iconify,
                    iconBgColor = Color(0xFF026C9C),
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://icon-sets.iconify.design/"))
                        context.startActivity(intent)
                    }
                )
                IOSSettingsRow(
                    title = "Android Jetpack & Compose",
                    subtitle = "Apache 2.0 · Declarative UI framework, Navigation, and Lifecycle libraries",
                    iconRes = R.drawable.ic_credit_jetpack_compose,
                    iconBgColor = Color(0xFF1C1C1E),
                    onClick = {}
                )
                IOSSettingsRow(
                    title = "Room Database & SQLite",
                    subtitle = "Apache 2.0 · On-device SQLite persistence and screen time tracking",
                    iconRes = R.drawable.ic_credit_sqlite,
                    iconBgColor = Color(0xFFE8F4FC),
                    onClick = {}
                )
                IOSSettingsRow(
                    title = "Jetpack DataStore & Coroutines",
                    subtitle = "Apache 2.0 · Reactive asynchronous persistence and state management",
                    icon = Icons.Default.Star,
                    iconBgColor = IOSBlue,
                    onClick = {},
                    showDivider = false
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun ChatSecuritySubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    encryptedStorage: EncryptedStorage?,
    onNavigateChatPinSetup: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showLockModeModal by remember { mutableStateOf(false) }

    val lockModeOptions = remember {
        listOf(
            "off" to "Off",
            "individual" to "Individual DMs",
            "whole_dm" to "Whole DM"
        )
    }
    val currentLockModeIdx = remember(settings.chatLockMode) {
        lockModeOptions.indexOfFirst { it.first == settings.chatLockMode }.coerceAtLeast(0)
    }
    val lockModeLabel = when (settings.chatLockMode) {
        "whole_dm" -> "Whole DM"
        "individual" -> "Individual DMs"
        else -> "Off"
    }
    val lockModeSubtitle = when (settings.chatLockMode) {
        "whole_dm" -> "Require authentication to open your DM inbox and any chat"
        "individual" -> "Protect selected chats individually with lock button in header"
        else -> "Direct messages protection disabled"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "DIRECT MESSAGE PRIVACY")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Messages Lock Mode",
                    subtitle = lockModeSubtitle,
                    trailingText = lockModeLabel,
                    icon = Icons.AutoMirrored.Filled.Chat,
                    iconBgColor = IOSBlue,
                    onClick = { showLockModeModal = true },
                    showDivider = false
                )
            }
        }

        item {
            IOSSectionTitle(title = "AUTHENTICATION METHOD")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Biometric Unlock",
                    subtitle = "Use fingerprint or face recognition for chat locks",
                    icon = Icons.Default.Fingerprint,
                    iconBgColor = IOSGreen,
                    checked = settings.chatBiometricEnabled,
                    onCheckedChange = { scope.launch { repository.setChatBiometricEnabled(it) } }
                )
                IOSSettingsRow(
                    title = "Use Separate Chat PIN",
                    subtitle = if (settings.useSeparateChatPin) {
                        if (encryptedStorage?.hasChatPin() == true) "Dedicated Chat PIN configured" else "Tap below to set dedicated PIN"
                    } else {
                        "Uses the main App Lock PIN"
                    },
                    icon = Icons.Default.Lock,
                    iconBgColor = IOSOrange,
                    checked = settings.useSeparateChatPin,
                    onCheckedChange = { isChecked ->
                        scope.launch { repository.setUseSeparateChatPin(isChecked) }
                        if (isChecked && encryptedStorage?.hasChatPin() != true) {
                            onNavigateChatPinSetup()
                        }
                    },
                    showDivider = settings.useSeparateChatPin
                )
                if (settings.useSeparateChatPin) {
                    IOSSettingsRow(
                        title = if (encryptedStorage?.hasChatPin() == true) "Change Chat PIN" else "Set Chat PIN",
                        subtitle = "Configure dedicated 4-digit PIN for chats",
                        icon = Icons.Default.Lock,
                        iconBgColor = Color(0xFF636366),
                        onClick = onNavigateChatPinSetup,
                        showDivider = false,
                        isDependent = true
                    )
                }
            }
        }

        item {
            IOSSectionTitle(title = "LOCKED CONVERSATIONS")
            IOSGroupedCard {
                if (settings.lockedChatIds.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No individual conversations locked yet. Open any chat on Instagram and tap the Lock icon in the header to protect it.",
                            color = IOSTextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                } else {
                    settings.lockedChatIds.toList().forEachIndexed { index, id ->
                        val username = settings.lockedChatUsernames[id]
                        val displayTitle = if (!username.isNullOrBlank()) {
                            "@${username.removePrefix("@")}"
                        } else if (!id.all { it.isDigit() }) {
                            "@${id.removePrefix("@")}"
                        } else {
                            "Conversation (@$id)"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2C2C2E)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = IOSPurple,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    color = IOSTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (!username.isNullOrBlank()) "Protected direct message" else if (!id.all { it.isDigit() }) "Protected direct message" else "Direct conversation · $id",
                                    color = IOSTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch { repository.removeLockedChatId(id) }
                                    Toast.makeText(context, "Unlocked $displayTitle", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove lock",
                                    tint = IOSRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (index < settings.lockedChatIds.size - 1) {
                            androidx.compose.material3.HorizontalDivider(
                                color = IOSDivider,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 64.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            IOSGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = IOSBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "To lock a conversation, open the chat in Direct Messages and tap the Lock icon next to the conversation details (i) in the top bar.",
                        color = IOSTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    if (showLockModeModal) {
        WheelPickerModalDialog(
            title = "Messages Lock Mode",
            subtitle = "Choose lock protection mode for Instagram direct messages",
            options = lockModeOptions,
            initialIndex = currentLockModeIdx,
            onDismiss = { showLockModeModal = false },
            onConfirm = { option ->
                scope.launch { repository.setChatLockMode(option.first) }
            },
            labelProvider = { it.second }
        )
    }
}

@Composable
private fun DeveloperSubpage(
    repository: SettingsRepository,
    settings: FocusSettings,
    onNavigateDebugMenu: () -> Unit,
    onWatchAd: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()

    var showWarningDialog by remember { mutableStateOf(false) }
    var showOneLastAdDialog by remember { mutableStateOf(false) }

    var warningCountdown by remember { mutableIntStateOf(10) }
    var oneLastAdCountdown by remember { mutableIntStateOf(8) }

    LaunchedEffect(showWarningDialog) {
        if (showWarningDialog) {
            warningCountdown = 10
            while (warningCountdown > 0) {
                delay(1000L)
                warningCountdown--
            }
        }
    }

    LaunchedEffect(showOneLastAdDialog) {
        if (showOneLastAdDialog) {
            oneLastAdCountdown = 8
            while (oneLastAdCountdown > 0) {
                delay(1000L)
                oneLastAdCountdown--
            }
        }
    }

    if (showWarningDialog) {
        AlertDialog(
            onDismissRequest = { showWarningDialog = false },
            containerColor = if (isDark) Color(0xFF1C1C1E) else Color.White,
            title = {
                Text(
                    text = "Withdraw Project Support?",
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) Color.White else Color.Black
                )
            },
            text = {
                Text(
                    text = "This will completely turn off all ad engines, ad buttons, EVERYTHING. Time extensions in cooldowns will not be allowed and this will remove your support from the project.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (isDark) Color(0xFFC7C7CC) else Color(0xFF3C3C43)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWarningDialog = false
                        showOneLastAdDialog = true
                    },
                    enabled = warningCountdown == 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF3B30),
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (warningCountdown > 0) "Turn Off Anyway (${warningCountdown}s)" else "Turn Off Anyway",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showWarningDialog = false }) {
                    Text("Keep Supported", color = if (isDark) Color(0xFF8E8E93) else Color(0xFF6C6C70))
                }
            }
        )
    }

    if (showOneLastAdDialog) {
        AlertDialog(
            onDismissRequest = { /* forced choice */ },
            containerColor = if (isDark) Color(0xFF1C1C1E) else Color.White,
            title = {
                Text(
                    text = "One Last Favor",
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) Color.White else Color.Black
                )
            },
            text = {
                Text(
                    text = "Please watch the ad one last time to turn this off completely 🤪",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (isDark) Color(0xFFC7C7CC) else Color(0xFF3C3C43)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOneLastAdDialog = false
                        scope.launch { repository.setAdRewardsEnabled(false) }
                        onWatchAd()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IOSBlue,
                        contentColor = Color.White
                    )
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showOneLastAdDialog = false
                        scope.launch { repository.setAdRewardsEnabled(false) }
                    },
                    enabled = oneLastAdCountdown == 0
                ) {
                    Text(
                        text = if (oneLastAdCountdown > 0) "No (${oneLastAdCountdown}s)" else "No",
                        color = if (oneLastAdCountdown == 0) Color(0xFFFF3B30) else Color(0xFF8E8E93)
                    )
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        item {
            IOSSectionTitle(title = "DEBUG & DIAGNOSTICS")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Enable Debug Diagnostics Menu",
                    subtitle = "Expose simulation triggers and runtime state inspectors",
                    icon = Icons.Default.BugReport,
                    iconBgColor = IOSOrange,
                    checked = settings.enableDebugMenu,
                    onCheckedChange = { scope.launch { repository.setEnableDebugMenu(it) } },
                    showDivider = settings.enableDebugMenu
                )
                if (settings.enableDebugMenu) {
                    IOSSettingsRow(
                        title = "Open Diagnostics Menu",
                        subtitle = "Launch full-screen diagnostics dashboard",
                        icon = Icons.Default.Settings,
                        iconBgColor = Color(0xFF636366),
                        onClick = onNavigateDebugMenu,
                        showDivider = false,
                        isDependent = true
                    )
                }
            }
        }

        item {
            IOSSectionTitle(title = "INTERFACE & UPDATES")
            IOSGroupedCard {
                IOSSettingsRow(
                    title = "Remove Support Banner",
                    subtitle = "Hide the voluntary support card in main settings",
                    icon = Icons.Default.Favorite,
                    iconBgColor = Color(0xFF8E8E93),
                    checked = settings.hideSupportBanner,
                    onCheckedChange = { scope.launch { repository.setHideSupportBanner(it) } }
                )
                IOSSettingsRow(
                    title = if (com.ujwal.focusgram.BuildConfig.ENABLE_IN_APP_UPDATER) {
                        "Disable Automatic Update Checks"
                    } else {
                        "Disable Remote Popup Notices"
                    },
                    subtitle = if (com.ujwal.focusgram.BuildConfig.ENABLE_IN_APP_UPDATER) {
                        "Disable startup GitHub requests (release updates and remote popup notices)"
                    } else {
                        "Disable startup network requests to GitHub for remote popup notices"
                    },
                    icon = Icons.Default.SystemUpdate,
                    iconBgColor = Color(0xFF5856D6),
                    checked = settings.disableAutoUpdateCheck,
                    onCheckedChange = { scope.launch { repository.setDisableAutoUpdateCheck(it) } },
                    showDivider = false
                )
            }
        }

        if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS) {
            item {
                IOSSectionTitle(title = "PROJECT SUPPORT & REWARD ENGINES")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141416), RoundedCornerShape(4.dp))
                        .border(0.5.dp, Color(0xFF2C2C2E), RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sever Developer Support & Hard-Disable Reward Engines",
                                color = Color(0xFF9E9E9E),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                            Text(
                                text = "Completely suppress all ad engines, extension buttons, and voluntary support mechanisms. Removes your contribution to the project.",
                                color = Color(0xFF616161),
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = settings.adRewardsEnabled,
                            onCheckedChange = { checked ->
                                if (!checked) {
                                    showWarningDialog = true
                                } else {
                                    scope.launch { repository.setAdRewardsEnabled(true) }
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF757575),
                                checkedTrackColor = Color(0xFF303030),
                                uncheckedThumbColor = Color(0xFF424242),
                                uncheckedTrackColor = Color(0xFF212121)
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

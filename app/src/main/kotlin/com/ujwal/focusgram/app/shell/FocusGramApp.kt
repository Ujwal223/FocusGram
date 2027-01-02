package com.ujwal.focusgram.app.shell

import android.app.Activity
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import com.ujwal.focusgram.MainActivity
import com.ujwal.focusgram.R
import com.ujwal.focusgram.core.utils.HapticHelper
import com.ujwal.focusgram.core.utils.MediaDownloadHelper
import com.ujwal.focusgram.feature.screentime.ScreenTimeService
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import android.widget.Toast
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ujwal.focusgram.core.database.FocusGramDatabase
import com.ujwal.focusgram.core.datastore.SettingsRepository
import com.ujwal.focusgram.core.engine.FocusGramNavigationDelegate
import com.ujwal.focusgram.core.engine.FocusGramPermissionDelegate
import com.ujwal.focusgram.core.engine.FocusGramPromptDelegate
import com.ujwal.focusgram.core.engine.GeckoRuntimeManager
import com.ujwal.focusgram.core.engine.GeckoSessionManager
import com.ujwal.focusgram.core.engine.UserScriptManager
import com.ujwal.focusgram.core.engine.findActivity
import com.ujwal.focusgram.core.model.FocusSettings
import com.ujwal.focusgram.core.model.IslandMode
import com.ujwal.focusgram.core.security.EncryptedStorage
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite
import com.ujwal.focusgram.ui.AppDestination
import com.ujwal.focusgram.pages.app_lock.AppLockScreen
import com.ujwal.focusgram.pages.app_lock_settings.AppLockSettingsPage
import com.ujwal.focusgram.pages.app_lock_setup.AppLockSetupScreen
import com.ujwal.focusgram.pages.chat_lock.ChatLockScreen
import com.ujwal.focusgram.pages.debug_menu.DebugMenuScreen
import com.ujwal.focusgram.features.followtracker.ActiveFollowScanState
import com.ujwal.focusgram.features.followtracker.FollowDiffResult
import com.ujwal.focusgram.features.followtracker.FollowDiffResultsSheet
import com.ujwal.focusgram.pages.follow_insights.FollowInsightsScreen
import com.ujwal.focusgram.features.followtracker.FollowTrackerBar
import com.ujwal.focusgram.features.followtracker.FollowTrackerRepository
import com.ujwal.focusgram.features.followtracker.FollowUserSnapshot
import com.ujwal.focusgram.features.history.ReelsHistoryRepository
import com.ujwal.focusgram.pages.reels_history.ReelsHistoryScreen
import com.ujwal.focusgram.app.navigation.NativeBottomNavBar
import com.ujwal.focusgram.app.navigation.ReelsTopBar
import com.ujwal.focusgram.features.session.AppSessionPicker
import com.ujwal.focusgram.features.session.ReelsSessionExhaustedDialog
import com.ujwal.focusgram.features.session.ReelsSessionLimits
import com.ujwal.focusgram.features.session.ReelsSessionPicker
import com.ujwal.focusgram.pages.daily_limit_gate.DailyLimitGateScreen
import com.ujwal.focusgram.pages.session_exhausted.SessionExhaustedScreen
import com.ujwal.focusgram.core.utils.TimeFormatters
import com.ujwal.focusgram.features.webview.GeckoViewContainer
import com.ujwal.focusgram.pages.screen_time.ScreenTimeScreen
import com.ujwal.focusgram.pages.rewarded_ad.RewardedAdHost
import com.ujwal.focusgram.pages.breath_gate.BreathGateScreen
import com.ujwal.focusgram.pages.cooldown_gate.CooldownGateScreen
import com.ujwal.focusgram.pages.effort_friction_gate.EffortFrictionGate
import com.ujwal.focusgram.pages.onboarding.OnboardingScreen
import com.ujwal.focusgram.features.updates.UpdateBanner
import com.ujwal.focusgram.features.updates.UpdateCheckResult
import com.ujwal.focusgram.features.updates.UpdateCheckerService
import com.ujwal.focusgram.features.updates.UpdateInfo
import com.ujwal.focusgram.features.updates.RemoteNotice
import com.ujwal.focusgram.features.updates.RemoteNoticeService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

data class PendingChatUnlock(
    val threadId: String,
    val username: String?,
    val targetUrl: String?
)

/**
 * Root composable binding Mozilla GeckoView, client-side content blocker rules,
 * biometric gates, usage tracking, and the floating navigation shell.
 */
@Composable
fun FocusGramApp() {
    val context = LocalContext.current
    val activity = remember(context) {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) break
            ctx = ctx.baseContext
        }
        ctx as? Activity
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val settingsRepository = remember { SettingsRepository(context) }
    val initialSettings = remember { settingsRepository.getSettingsSync() }
    val settings by settingsRepository.settingsFlow.collectAsState(initial = initialSettings)
    val encryptedStorage = remember { EncryptedStorage(context) }
    val database = remember { FocusGramDatabase.getInstance(context) }
    val reelsRepository = remember { ReelsHistoryRepository(database.reelsHistoryDao()) }
    val followTrackerRepository = remember { FollowTrackerRepository(database.followTrackerDao()) }
    val trackedFollowTargets by followTrackerRepository.observeTargets().collectAsState(initial = emptyList())

    val geckoManager = remember { GeckoRuntimeManager.getInstance(context) }
    val extensionManager = geckoManager.extensionManager
    val reelHistory = remember {
        geckoManager.reelHistory.apply {
            if (initialSettings.activeSessionIsActive && initialSettings.activeSessionRemainingSeconds > 0) {
                restoreSession(initialSettings.activeSessionReelCodes, initialSettings.activeSessionReelsWatched)
            }
        }
    }
    val reelsWatchedSessionCount by reelHistory.sessionCount.collectAsState()
    val userScriptManager = remember { UserScriptManager(context) }
    val sessionManager = remember {
        geckoManager.sessionManager.apply {
            this.userScriptManager = userScriptManager
            this.extensionManager = extensionManager
            attachDownloadResponseHandler(context)
        }
    }

    val currentUrl by sessionManager.currentUrl.collectAsState()
    val canGoBack by sessionManager.canGoBack.collectAsState()
    val parsedFollowRoute = remember(currentUrl) { FollowTrackerRepository.parseFollowListUrl(currentUrl) }
    val followScanBuffer = remember { LinkedHashMap<String, FollowUserSnapshot>() }
    var activeFollowScan by remember { mutableStateOf<ActiveFollowScanState?>(null) }
    var pendingIncompleteScanConfirm by remember { mutableStateOf<ActiveFollowScanState?>(null) }
    var activeFollowDiffResult by remember { mutableStateOf<FollowDiffResult?>(null) }
    var activeCombinedFollowDiffResults by remember { mutableStateOf<List<FollowDiffResult>>(emptyList()) }
    var destination by rememberSaveable { mutableStateOf(AppDestination.MAIN_WEBVIEW) }
    val trackedTargetForRoute = trackedFollowTargets.firstOrNull { it.targetKey == parsedFollowRoute?.targetKey }

    val finalizeFollowScan: (ActiveFollowScanState) -> Unit = { scan ->
        val snapshotUsers = followScanBuffer.values.toList()
        scope.launch {
            val result = followTrackerRepository.saveAndCompareScan(
                username = scan.username,
                listType = scan.listType,
                targetIgId = scan.targetIgId,
                scannedUsers = snapshotUsers
            )
            activeFollowDiffResult = result
            val changedUsers = result.removedUsers + result.addedUsers + result.renamedUsers
            if (changedUsers.isNotEmpty()) extensionManager.hydrateFollowAvatars(result.targetKey, result.checkedAt, changedUsers)
            destination = AppDestination.FOLLOW_INSIGHTS
        }
    }

    LaunchedEffect(parsedFollowRoute) {
        if (parsedFollowRoute == null) {
            followScanBuffer.clear()
            activeFollowScan = null
        } else if (activeFollowScan?.targetKey != parsedFollowRoute.targetKey) {
            followScanBuffer.clear()
            activeFollowScan = ActiveFollowScanState(
                targetKey = parsedFollowRoute.targetKey,
                username = parsedFollowRoute.username,
                listType = parsedFollowRoute.listType
            )
        }
    }
    var isAppInForeground by remember { mutableStateOf(true) }
    var guideStep by rememberSaveable { mutableStateOf(com.ujwal.focusgram.feature.guide.GestureGuideStep.IDLE) }
    val isViewingReels = destination == AppDestination.MAIN_WEBVIEW && currentUrl.lowercase().contains("/reel")
    val hasPin = remember { encryptedStorage.hasPin() }
    var isAppUnlocked by rememberSaveable { mutableStateOf(false) }
    val shouldShowLock = settings.appLockEnabled && hasPin && !isAppUnlocked

    val updateCheckerService = remember { UpdateCheckerService(context, settingsRepository) }
    var activeUpdateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    val remoteNoticeService = remember { RemoteNoticeService(context) }
    var activeRemoteNotice by remember { mutableStateOf<RemoteNotice?>(null) }

    LaunchedEffect(Unit) {
        sessionManager.attachActivity(context.findActivity())
        if (!settings.isFirstRun) {
            val currentVersionCode = com.ujwal.focusgram.BuildConfig.VERSION_CODE
            if (settings.lastKnownVersionCode != currentVersionCode) {
                settingsRepository.setLastKnownVersionCode(currentVersionCode)
            }
        }
        if (!settings.disableAutoUpdateCheck) {
            if (com.ujwal.focusgram.BuildConfig.ENABLE_IN_APP_UPDATER) {
                when (val res = updateCheckerService.checkForUpdates(ignoreDismissed = false)) {
                    is UpdateCheckResult.Available -> {
                        activeUpdateInfo = res.updateInfo
                    }
                    else -> {}
                }
            }
            val notice = remoteNoticeService.fetchNotice()
            if (notice != null && remoteNoticeService.shouldShow(notice)) {
                activeRemoteNotice = notice
            }
        }
    }

    LaunchedEffect(settings.dmNotificationsEnabled) {
        com.ujwal.focusgram.feature.notifications.DmNotificationManager
            .getInstance(context)
            .setDmNotificationsEnabledSync(settings.dmNotificationsEnabled)
    }

    val threadToUsernameMap = remember { androidx.compose.runtime.mutableStateMapOf<String, Set<String>>() }
    var unlockedChatThreadIds by remember { mutableStateOf(emptySet<String>()) }
    var isDirectAllUnlocked by remember { mutableStateOf(false) }
    var pendingUnlockChat by remember { mutableStateOf<PendingChatUnlock?>(null) }
    var pinSetupReturnDestination by rememberSaveable { mutableStateOf<AppDestination?>(null) }
    var pendingChatLockThreadId by rememberSaveable { mutableStateOf<String?>(null) }

    val pendingIntentUrl by MainActivity.pendingNavigationUrl.collectAsState()
    LaunchedEffect(pendingIntentUrl) {
        pendingIntentUrl?.let { url ->
            destination = AppDestination.MAIN_WEBVIEW
            MainActivity.pendingNavigationUrl.value = null

            val lowerUrl = url.lowercase()
            val blockedMessage = when {
                settings.noDMs && (lowerUrl.contains("/direct") || lowerUrl.contains("/messages")) -> "Direct Messages are blocked"
                settings.noReels && (lowerUrl.contains("/reel/") || lowerUrl.contains("/reels")) -> "Reels are blocked"
                settings.noStories && lowerUrl.contains("/stories") -> "Stories are blocked"
                else -> null
            }

            if (blockedMessage != null) {
                android.widget.Toast.makeText(context, blockedMessage, android.widget.Toast.LENGTH_SHORT).show()
                sessionManager.navigateTo("https://www.instagram.com/")
                return@LaunchedEffect
            }

            val targetThreadId = if (url.contains("/direct/t/")) {
                url.substringAfter("/direct/t/").trim('/').split('/').firstOrNull()?.lowercase()?.trim()
            } else null

            val isWholeDmLocked = settings.chatLockMode == "whole_dm" || settings.chatLockAll
            val isLocked = isWholeDmLocked || (targetThreadId != null && (
                settings.lockedChatIds.any { locked ->
                    val cleanLocked = locked.trim().lowercase().removePrefix("@")
                    cleanLocked.equals(targetThreadId, ignoreCase = true) ||
                    cleanLocked.equals(settings.lockedChatUsernames[targetThreadId]?.lowercase()?.removePrefix("@"), ignoreCase = true) ||
                    (threadToUsernameMap[targetThreadId]?.any { it.equals(cleanLocked, ignoreCase = true) } == true)
                }
            ))

            // If incoming notification targets a locked chat or whole DM is locked, intercept with PIN challenge
            if (isLocked && (targetThreadId == null || !unlockedChatThreadIds.contains(targetThreadId))) {
                val cleanUser = settings.lockedChatUsernames[targetThreadId]
                    ?: threadToUsernameMap[targetThreadId]?.firstOrNull()
                val safeThreadId = targetThreadId ?: "all"
                pendingUnlockChat = PendingChatUnlock(safeThreadId, cleanUser, url)
                sessionManager.loadUri("https://www.instagram.com/direct/inbox/")
            } else {
                sessionManager.loadUri(url)
            }
        }
    }

    LaunchedEffect(extensionManager) {
        extensionManager.onThreadUsernameMapped = { threadId, usernames ->
            val cleanThreadId = threadId.lowercase().trim()
            val existing = threadToUsernameMap[cleanThreadId] ?: emptySet()
            threadToUsernameMap[cleanThreadId] = existing + usernames.map { it.lowercase().trim().removePrefix("@") }
            scope.launch {
                usernames.firstOrNull()?.let { user ->
                    settingsRepository.mapThreadUsername(threadId, user)
                }
            }
        }
        extensionManager.onRequestUnlockChat = { threadId, username, targetUrl ->
            val cleanThreadId = threadId.lowercase().trim()
            val cleanUser = username?.lowercase()?.trim()?.removePrefix("@")
                ?: threadToUsernameMap[cleanThreadId]?.firstOrNull()
                ?: settings.lockedChatUsernames[cleanThreadId]
            pendingUnlockChat = PendingChatUnlock(cleanThreadId, cleanUser, targetUrl)
            sessionManager.loadUri("https://www.instagram.com/direct/inbox/")
        }
        extensionManager.onToggleChatLock = { threadId, username ->
            scope.launch {
                val isNowLocked = settingsRepository.toggleLockedChat(threadId, username)
                val label = if (!username.isNullOrBlank()) "@$username" else "Conversation"
                val msg = if (isNowLocked) "Locked $label" else "Unlocked $label"
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val currentUri = remember(currentUrl) { try { Uri.parse(currentUrl) } catch (_: Exception) { null } }
    val currentPath = currentUri?.path?.lowercase() ?: ""
    val isDirectRoute = currentPath.startsWith("/direct")
    val currentThreadId = remember(currentPath) {
        when {
            currentPath.startsWith("/direct/t/") -> currentPath.removePrefix("/direct/t/").trim('/').split('/').firstOrNull()?.trim()
            currentPath.startsWith("/direct/threads/") -> currentPath.removePrefix("/direct/threads/").trim('/').split('/').firstOrNull()?.trim()
            else -> null
        }
    }

    var activeThreadId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentThreadId) {
        val dmManager = com.ujwal.focusgram.feature.notifications.DmNotificationManager.getInstance(context)
        dmManager.activeChatThreadId = currentThreadId
        if (!currentThreadId.isNullOrBlank()) {
            dmManager.cancelNotificationForThread(currentThreadId)
        }
        if (activeThreadId != null && activeThreadId != currentThreadId) {
            val closedThreadId = activeThreadId!!
            unlockedChatThreadIds = unlockedChatThreadIds - closedThreadId
            extensionManager.notifyChatLocked(closedThreadId)
            sessionManager.userScriptManager?.evaluate(sessionManager.session, """
                if (window.__fgUnlockedThreads && Array.isArray(window.__fgUnlockedThreads)) {
                    window.__fgUnlockedThreads = window.__fgUnlockedThreads.filter(function(id) { return id !== '${closedThreadId.lowercase().trim()}'; });
                }
                window.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', {
                    detail: { unlockedThreads: window.__fgUnlockedThreads || [] }
                }));
            """)
        }
        activeThreadId = currentThreadId
    }

    LaunchedEffect(isDirectRoute) {
        if (!isDirectRoute) {
            isDirectAllUnlocked = false
            unlockedChatThreadIds = emptySet()
            extensionManager.notifyChatLocked("")
            sessionManager.userScriptManager?.evaluate(sessionManager.session, """
                window.__fgUnlockedThreads = [];
                window.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', {
                    detail: { unlockedThreads: [] }
                }));
            """)
        }
    }

    val isChatLockActive = remember(
        currentUrl,
        currentPath,
        currentThreadId,
        settings,
        unlockedChatThreadIds,
        isDirectAllUnlocked,
        threadToUsernameMap.size,
        pendingUnlockChat,
        settings.lockedChatUsernames.size
    ) {
        if (pendingUnlockChat != null) return@remember true
        if (!isDirectRoute) return@remember false
        if (settings.chatLockMode == "off") return@remember false
        if (settings.chatLockMode == "whole_dm" || settings.chatLockAll) {
            if (isDirectAllUnlocked) return@remember false
            return@remember true
        }
        if (currentThreadId != null) {
            if (unlockedChatThreadIds.contains(currentThreadId)) return@remember false
            val associatedUsers = threadToUsernameMap[currentThreadId] ?: emptySet()
            val mappedName = settings.lockedChatUsernames[currentThreadId]
            val isLocked = settings.lockedChatIds.any { lockedId ->
                val clean = lockedId.trim().lowercase().removePrefix("@")
                clean.equals(currentThreadId, ignoreCase = true) ||
                currentUrl.contains(clean, ignoreCase = true) ||
                associatedUsers.any { it.equals(clean, ignoreCase = true) } ||
                (!mappedName.isNullOrBlank() && clean.equals(mappedName.lowercase().trim().removePrefix("@"), ignoreCase = true))
            }
            return@remember isLocked
        }
        false
    }

    LaunchedEffect(isChatLockActive, currentThreadId) {
        if (isChatLockActive && currentThreadId != null && pendingUnlockChat == null) {
            val cleanThreadId = currentThreadId.lowercase().trim()
            val cleanUser = threadToUsernameMap[cleanThreadId]?.firstOrNull()
                ?: settings.lockedChatUsernames[cleanThreadId]
            val targetUrl = currentUrl
            pendingUnlockChat = PendingChatUnlock(cleanThreadId, cleanUser, targetUrl)
            sessionManager.loadUri("https://www.instagram.com/direct/inbox/")
        }
    }
    var hasPassedSessionPicker by rememberSaveable {
        mutableStateOf(initialSettings.activeSessionIsActive && initialSettings.activeSessionRemainingSeconds > 0)
    }
    var hasPassedBreathGate by rememberSaveable { mutableStateOf(!initialSettings.showBreathGate || initialSettings.breathGateSeconds <= 0) }
    var hasPassedEffortFriction by rememberSaveable { mutableStateOf(!initialSettings.effortFrictionEnabled || initialSettings.wordChallengeCount <= 0) }
    val lastSessionEndTimestamp by settingsRepository.lastSessionEndTimestampFlow.collectAsState(initial = 0L)
    var hasPassedCooldownGate by rememberSaveable { mutableStateOf(false) }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val today = remember { dateFormat.format(Date()) }
    val todayRecord by database.screenTimeDao().getForDate(today).collectAsState(initial = null)
    val todayDailySeconds = todayRecord?.seconds ?: 0
    val dailyExtensionsUsed = if (settings.dailyLimitAdClaimedDate == today) settings.dailyLimitExtensionsCount else 0
    val effectiveDailyLimitMinutes = settings.dailyLimitMinutes + (dailyExtensionsUsed * 5)
    var isDebugDailyLimitBypassed by rememberSaveable { mutableStateOf(false) }
    val isDailyLimitExhausted = !isDebugDailyLimitBypassed && settings.dailyLimitMinutes > 0 && (todayDailySeconds >= effectiveDailyLimitMinutes * 60)
    val dailyExtensionsRemaining = (2 - dailyExtensionsUsed).coerceAtLeast(0)

    val targetExpiryMillis = remember(lastSessionEndTimestamp, settings.cooldownMinutes) {
        if (settings.cooldownMinutes > 0 && lastSessionEndTimestamp > 0L) {
            lastSessionEndTimestamp + (settings.cooldownMinutes.toLong() * 60L * 1000L)
        } else {
            0L
        }
    }

    var remainingCooldownSeconds by remember {
        val initialRemaining = if (targetExpiryMillis > 0L) {
            val rem = targetExpiryMillis - System.currentTimeMillis()
            if (rem > 0) ((rem + 999) / 1000).toInt() else 0
        } else 0
        mutableIntStateOf(initialRemaining)
    }

    LaunchedEffect(targetExpiryMillis, isAppInForeground) {
        if (targetExpiryMillis <= 0L) {
            remainingCooldownSeconds = 0
            return@LaunchedEffect
        }
        while (isActive) {
            val remainingMillis = targetExpiryMillis - System.currentTimeMillis()
            val remainingSec = if (remainingMillis > 0) ((remainingMillis + 999) / 1000).toInt() else 0
            remainingCooldownSeconds = remainingSec
            if (remainingSec <= 0) break
            delay(1000L)
        }
    }

    var isWebInputFocused by remember { mutableStateOf(false) }
    var isBioFocused by remember { mutableStateOf(false) }
    var selectedBioStyle by remember { mutableStateOf("bold") }
    var isModalActive by remember { mutableStateOf(false) }
    var isUserAuthenticated: Boolean by remember { mutableStateOf(initialSettings.hasLoggedIn) }
    var isAuthPage: Boolean by remember { mutableStateOf(GeckoSessionManager.isAuthUrl(sessionManager.currentUrl.value)) }

    var sessionDurationMinutes by rememberSaveable {
        mutableIntStateOf(if (initialSettings.activeSessionIsActive && initialSettings.activeSessionDurationMinutes > 0) initialSettings.activeSessionDurationMinutes else 15)
    }
    var sessionRemainingSeconds by rememberSaveable {
        mutableIntStateOf(if (initialSettings.activeSessionIsActive && initialSettings.activeSessionRemainingSeconds > 0) initialSettings.activeSessionRemainingSeconds else 15 * 60)
    }
    var totalElapsedSeconds by rememberSaveable {
        mutableIntStateOf(if (initialSettings.activeSessionIsActive) initialSettings.activeSessionElapsedSeconds else 0)
    }
    var sessionExtensionsUsed by remember { mutableIntStateOf(0) }
    val sessionExtensionsRemaining = (3 - sessionExtensionsUsed).coerceAtLeast(0)
    var isSessionExhausted by remember { mutableStateOf(false) }

    val shouldRestoreReels = initialSettings.activeSessionIsActive && initialSettings.activeSessionRemainingSeconds > 0
    var reelsSessionStatus by rememberSaveable {
        mutableStateOf(if (shouldRestoreReels) initialSettings.reelsSessionStatus else "not_started")
    }
    var reelsSessionMode by rememberSaveable {
        mutableStateOf(if (shouldRestoreReels) initialSettings.reelsSessionMode else "time")
    }
    var reelsSessionLimitMinutes by rememberSaveable {
        mutableIntStateOf(if (shouldRestoreReels) initialSettings.reelsSessionLimitMinutes else 0)
    }
    var reelsSessionRemainingSeconds by rememberSaveable {
        mutableIntStateOf(if (shouldRestoreReels) initialSettings.reelsSessionRemainingSeconds else 0)
    }
    var reelsSessionElapsedSeconds by rememberSaveable {
        mutableIntStateOf(if (shouldRestoreReels) initialSettings.reelsSessionElapsedSeconds else 0)
    }
    var reelsSessionLimitCount by rememberSaveable {
        mutableIntStateOf(if (shouldRestoreReels) initialSettings.reelsSessionLimitCount else 0)
    }
    var reelsSessionBaseWatchedCount by rememberSaveable {
        mutableIntStateOf(if (shouldRestoreReels) initialSettings.reelsSessionBaseWatchedCount else 0)
    }
    var reelsSessionExtensionsUsed by rememberSaveable {
        mutableIntStateOf(if (shouldRestoreReels) initialSettings.reelsSessionExtensionsUsed else 0)
    }
    val reelsSessionExtensionsRemaining = (ReelsSessionLimits.MAX_EXTENSIONS - reelsSessionExtensionsUsed).coerceAtLeast(0)
    val reelsWatchedInReelsSession = (reelsWatchedSessionCount - reelsSessionBaseWatchedCount).coerceAtLeast(0)
    var showReelsSessionPicker by remember { mutableStateOf(false) }
    var showReelsExhaustedDialog by remember { mutableStateOf(false) }
    var isReelsExtensionAdPending by rememberSaveable { mutableStateOf(false) }

    val persistReelsSession: (String) -> Unit = { status ->
        scope.launch {
            settingsRepository.saveReelsSession(
                status = status,
                mode = reelsSessionMode,
                limitMinutes = reelsSessionLimitMinutes,
                remainingSeconds = reelsSessionRemainingSeconds,
                elapsedSeconds = reelsSessionElapsedSeconds,
                limitCount = reelsSessionLimitCount,
                baseWatchedCount = reelsSessionBaseWatchedCount,
                extensionsUsed = reelsSessionExtensionsUsed
            )
        }
    }

    val resetReelsSessionState: () -> Unit = {
        reelsSessionStatus = "not_started"
        reelsSessionMode = "time"
        reelsSessionLimitMinutes = 0
        reelsSessionRemainingSeconds = 0
        reelsSessionElapsedSeconds = 0
        reelsSessionLimitCount = 0
        reelsSessionBaseWatchedCount = 0
        reelsSessionExtensionsUsed = 0
        showReelsSessionPicker = false
        showReelsExhaustedDialog = false
        isReelsExtensionAdPending = false
    }

    var adRewardAction by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    var settingsSubpage by rememberSaveable { mutableStateOf(com.ujwal.focusgram.feature.settings.SettingsSubpage.MAIN) }

    val isGateActive = destination != AppDestination.ADSTERRA_REWARDED && isUserAuthenticated && !isAuthPage && (
            shouldShowLock ||
            isDailyLimitExhausted || isSessionExhausted ||
            (!hasPassedSessionPicker && remainingCooldownSeconds > 0 && !hasPassedCooldownGate) ||
            (settings.showBreathGate && settings.breathGateSeconds > 0 && !hasPassedBreathGate) ||
            (settings.effortFrictionEnabled && settings.wordChallengeCount > 0 && !hasPassedEffortFriction) ||
            !hasPassedSessionPicker
    )

    val pendingFilePickerCallback = remember { AtomicReference<((List<Uri>) -> Unit)?>(null) }
    val pendingCameraCaptureUri = remember { AtomicReference<Uri?>(null) }
    var isLaunchingSystemFilePicker by remember { mutableStateOf(false) }

    // AndroidX Photo Picker delegates across Android 11+ without storage permissions.
    val singlePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        isLaunchingSystemFilePicker = false
        val callback = pendingFilePickerCallback.getAndSet(null)
        Log.i("FocusGramApp", "Single PhotoPicker result: $uri")
        callback?.invoke(if (uri != null) listOf(uri) else emptyList())
    }

    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        isLaunchingSystemFilePicker = false
        val callback = pendingFilePickerCallback.getAndSet(null)
        Log.i("FocusGramApp", "Multi PhotoPicker result: ${uris.size} URIs: ${uris.joinToString()}")
        callback?.invoke(uris)
    }

    // FileProvider camera capture invoked when input element specifies capture attributes.
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        isLaunchingSystemFilePicker = false
        val callback = pendingFilePickerCallback.getAndSet(null)
        val uri = pendingCameraCaptureUri.getAndSet(null)
        Log.i("FocusGramApp", "TakePicture result: success=$success, uri=$uri")
        if (success && uri != null) {
            callback?.invoke(listOf(uri))
        } else {
            callback?.invoke(emptyList())
        }
    }

    // DocumentsUI / SAF fallback for older Android releases or third-party file managers.
    val fallbackFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isLaunchingSystemFilePicker = false
        val uris = mutableListOf<Uri>()
        val callback = pendingFilePickerCallback.getAndSet(null)
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val clipData = data?.clipData
            val dataUri = data?.data
            if (clipData != null && clipData.itemCount > 0) {
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i).uri?.let { uri ->
                        takePersistableReadPermissionBestEffort(context, data.flags, uri)
                        uris.add(uri)
                    }
                }
            } else if (dataUri != null) {
                takePersistableReadPermissionBestEffort(context, data.flags, dataUri)
                uris.add(dataUri)
            }
        }
        Log.i("FocusGramApp", "Fallback file picker result code: ${result.resultCode}, selected: ${uris.size} URIs")
        callback?.invoke(uris)
    }

    val pendingPermissionCallback = remember { AtomicReference<((Boolean) -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        val callback = pendingPermissionCallback.getAndSet(null)
        callback?.invoke(allGranted)
    }

    val filePickerHandler = remember {
        object : FocusGramPromptDelegate.FilePickerHandler {
            var launchChooser: ((Array<String>, Boolean, Int) -> Unit)? = null

            override fun onPickFiles(
                mimeTypes: Array<String>,
                allowMultiple: Boolean,
                capture: Int,
                onResult: (List<Uri>) -> Unit
            ) {
                pendingFilePickerCallback.set(onResult)
                try {
                    launchChooser?.invoke(mimeTypes, allowMultiple, capture) ?: run {
                        Log.w("FocusGramApp", "launchChooser was null, returning empty list")
                        pendingFilePickerCallback.getAndSet(null)?.invoke(emptyList())
                    }
                } catch (e: Exception) {
                    Log.e("FocusGramApp", "Error invoking launchChooser: ${e.message}", e)
                    pendingFilePickerCallback.getAndSet(null)?.invoke(emptyList())
                }
            }
        }
    }

    filePickerHandler.launchChooser = { mimes, allowMultiple, capture ->
        val mimeMap = android.webkit.MimeTypeMap.getSingleton()
        val rawTokens = mimes
            .flatMap { it.split(",") }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        var hasUnmappedNonMediaExtension = false
        val cleanMimes = rawTokens
            .mapNotNull { token ->
                if (token.startsWith(".")) {
                    val resolved = mimeMap.getMimeTypeFromExtension(token.removePrefix("."))
                    if (resolved == null) hasUnmappedNonMediaExtension = true
                    resolved
                } else if (token.contains("/")) {
                    token
                } else {
                    null
                }
            }
            .distinct()
            .toTypedArray()

        Log.i("FocusGramApp", "Launching file picker")

        val isAnyMedia = cleanMimes.isEmpty() || cleanMimes.contains("*/*")
        val hasImages = isAnyMedia || cleanMimes.any { it.startsWith("image/") }
        val hasVideos = isAnyMedia || cleanMimes.any { it.startsWith("video/") }
        val hasNonVisualMime = cleanMimes.isEmpty() ||
            hasUnmappedNonMediaExtension ||
            cleanMimes.contains("*/*") ||
            cleanMimes.any { !it.startsWith("image/") && !it.startsWith("video/") }

        val currentUrlLower = sessionManager.currentUrl.value.lowercase()
        val isProfilePictureEdit = currentUrlLower.contains("/accounts/edit")
        val useDocumentPicker = !isProfilePictureEdit && hasNonVisualMime

        // Instagram direct messages, stories, and feed posts accept videos (MP4, MOV, WebM).
        // Profile avatar uploads are the only route strictly limited to images.
        val allowsVideos = hasVideos || (!isProfilePictureEdit && hasImages)
        val allowsImages = hasImages || isAnyMedia

        var launched = false
        isLaunchingSystemFilePicker = true

        if (capture != org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt.Capture.NONE) {
            try {
                val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
                val photoFile = File(cameraDir, "camera_capture.jpg")
                if (photoFile.exists()) photoFile.delete()
                val photoUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    photoFile
                )
                pendingCameraCaptureUri.set(photoUri)
                takePictureLauncher.launch(photoUri)
                launched = true
            } catch (eCamera: Exception) {
                Log.w("FocusGramApp", "Direct camera launch failed: ${eCamera.message}, trying photo picker", eCamera)
            }
        }

        // Use Android's document picker for arbitrary DM attachments; the photo picker
        // only exposes images and videos, even when the web input accepts any file type.
        if (!launched && useDocumentPicker) {
            try {
                val openDocIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    type = "*/*"
                    if (allowMultiple) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                fallbackFilePickerLauncher.launch(openDocIntent)
                launched = true
            } catch (eOpenDoc: Exception) {
                Log.w("FocusGramApp", "ACTION_OPEN_DOCUMENT failed: ${eOpenDoc.message}, trying ACTION_GET_CONTENT", eOpenDoc)
            }
        }

        // PickVisualMedia delegates without storage permission prompts on Android 11+ and Samsung OneUI.
        if (!launched && !useDocumentPicker) {
            try {
                val visualMediaType = when {
                    allowsImages && !allowsVideos -> ActivityResultContracts.PickVisualMedia.ImageOnly
                    allowsVideos && !allowsImages -> ActivityResultContracts.PickVisualMedia.VideoOnly
                    else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
                }
                val request = PickVisualMediaRequest.Builder()
                    .setMediaType(visualMediaType)
                    .build()

                if (allowMultiple) {
                    multiPhotoPickerLauncher.launch(request)
                } else {
                    singlePhotoPickerLauncher.launch(request)
                }
                launched = true
            } catch (ePhotoPicker: Exception) {
                Log.w("FocusGramApp", "PickVisualMedia failed: ${ePhotoPicker.message}, attempting ACTION_GET_CONTENT", ePhotoPicker)
            }
        }

        // ACTION_GET_CONTENT with CATEGORY_OPENABLE handles AOSP DocumentsUI and custom ROM pickers.
        if (!launched) {
            try {
                val getContentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (allowMultiple) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                    if (useDocumentPicker) {
                        type = "*/*"
                    } else if (allowsImages && !allowsVideos) {
                        type = "image/*"
                        if (cleanMimes.isNotEmpty() && !cleanMimes.contains("image/*")) {
                            putExtra(Intent.EXTRA_MIME_TYPES, cleanMimes)
                        }
                    } else if (allowsVideos && !allowsImages) {
                        type = "video/*"
                        if (cleanMimes.isNotEmpty() && !cleanMimes.contains("video/*")) {
                            putExtra(Intent.EXTRA_MIME_TYPES, cleanMimes)
                        }
                    } else {
                        type = "*/*"
                        val fallbackTypes = if (cleanMimes.isNotEmpty() && allowsVideos && !hasVideos) {
                            (cleanMimes.toList() + listOf("video/*", "video/mp4")).toTypedArray()
                        } else if (cleanMimes.isNotEmpty()) {
                            cleanMimes
                        } else {
                            arrayOf("image/*", "video/*")
                        }
                        putExtra(Intent.EXTRA_MIME_TYPES, fallbackTypes)
                    }
                }
                fallbackFilePickerLauncher.launch(getContentIntent)
                launched = true
            } catch (eGetContent: Exception) {
                Log.w("FocusGramApp", "ACTION_GET_CONTENT failed: ${eGetContent.message}, attempting ACTION_PICK", eGetContent)
            }
        }

        // Final fallback targeting platform MediaStore URIs when DocumentsUI rejects the intent.
        if (!launched) {
            try {
                val pickIntent = if (allowsVideos && !allowsImages) {
                    Intent(Intent.ACTION_PICK, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                } else {
                    Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                }.apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                fallbackFilePickerLauncher.launch(pickIntent)
                launched = true
            } catch (ePick: Exception) {
                isLaunchingSystemFilePicker = false
                Log.e("FocusGramApp", "All file picker fallbacks failed: ${ePick.message}", ePick)
                pendingFilePickerCallback.getAndSet(null)?.invoke(emptyList())
            }
        }
        if (!launched) isLaunchingSystemFilePicker = false
    }

    // Foreground ticker decrementing session allocation and logging per-second screen time.
    // Pauses immediately when user navigates away from webview (e.g. Settings, Diagnostics).
    LaunchedEffect(hasPassedSessionPicker, isSessionExhausted, isDailyLimitExhausted, isAppInForeground, destination, isGateActive, isUserAuthenticated, isAuthPage) {
        if (isUserAuthenticated && !isAuthPage && hasPassedSessionPicker && !isSessionExhausted && !isDailyLimitExhausted && isAppInForeground && destination == AppDestination.MAIN_WEBVIEW && !isGateActive) {
            val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            var unsavedSeconds = 0
            var unsavedReelsSeconds = 0

            try {
                while (sessionRemainingSeconds > 0) {
                    delay(1000L)
                    totalElapsedSeconds += 1
                    sessionRemainingSeconds -= 1

                    val onReels = destination == AppDestination.MAIN_WEBVIEW &&
                            sessionManager.currentUrl.value.lowercase().contains("/reel")

                    unsavedSeconds += 1
                    if (onReels) {
                        unsavedReelsSeconds += 1
                    }

                    if (unsavedSeconds >= 1) {
                        val todayStr = dateFormat.format(java.util.Date())
                        database.screenTimeDao().addSeconds(todayStr, unsavedSeconds, unsavedReelsSeconds)
                        unsavedSeconds = 0
                        unsavedReelsSeconds = 0
                    }

                    if (totalElapsedSeconds % 5 == 0) {
                        settingsRepository.saveActiveSession(
                            durationMinutes = sessionDurationMinutes,
                            remainingSeconds = sessionRemainingSeconds,
                            elapsedSeconds = totalElapsedSeconds,
                            reelsWatched = reelsWatchedSessionCount,
                            reelCodes = reelHistory.getSessionCodes(),
                            isActive = true
                        )
                    }

                    if (sessionRemainingSeconds <= 0) {
                        isSessionExhausted = true
                        resetReelsSessionState()
                        reelHistory.resetSession()
                        settingsRepository.clearActiveSession()
                        HapticHelper.performSessionCompletionAlert(context)
                        if (settings.notifySessionEnd) {
                            postSessionExpiredNotification(context)
                        }
                        break
                    }
                }
            } finally {
                // Flush pending seconds on cancellation or app backgrounding.
                if (unsavedSeconds > 0) {
                    withContext(NonCancellable) {
                        val todayStr = dateFormat.format(java.util.Date())
                        database.screenTimeDao().addSeconds(todayStr, unsavedSeconds, unsavedReelsSeconds)
                    }
                }
                withContext(NonCancellable) {
                    settingsRepository.saveActiveSession(
                        durationMinutes = sessionDurationMinutes,
                        remainingSeconds = sessionRemainingSeconds,
                        elapsedSeconds = totalElapsedSeconds,
                        reelsWatched = reelsWatchedSessionCount,
                        reelCodes = reelHistory.getSessionCodes(),
                        isActive = sessionRemainingSeconds > 0
                    )
                }
            }
        }
    }

    // Independent Reels time-based ticker: runs only while actively viewing Reels in foreground.
    LaunchedEffect(
        settings.reelsSessionTimerEnabled,
        settings.noReels,
        reelsSessionStatus,
        reelsSessionMode,
        isViewingReels,
        hasPassedSessionPicker,
        isSessionExhausted,
        isDailyLimitExhausted,
        isAppInForeground,
        destination,
        isGateActive,
        isUserAuthenticated,
        isAuthPage
    ) {
        if (settings.reelsSessionTimerEnabled &&
            !settings.noReels &&
            reelsSessionStatus == "active" &&
            reelsSessionMode == "time" &&
            isUserAuthenticated &&
            !isAuthPage &&
            hasPassedSessionPicker &&
            !isSessionExhausted &&
            !isDailyLimitExhausted &&
            isAppInForeground &&
            destination == AppDestination.MAIN_WEBVIEW &&
            !isGateActive &&
            isViewingReels
        ) {
            try {
                while (reelsSessionRemainingSeconds > 0 && sessionRemainingSeconds > 0) {
                    delay(1000L)
                    reelsSessionElapsedSeconds += 1
                    reelsSessionRemainingSeconds = minOf(
                        reelsSessionRemainingSeconds - 1,
                        sessionRemainingSeconds
                    ).coerceAtLeast(0)

                    if (reelsSessionElapsedSeconds % 5 == 0) {
                        settingsRepository.saveReelsSession(
                            status = reelsSessionStatus,
                            mode = reelsSessionMode,
                            limitMinutes = reelsSessionLimitMinutes,
                            remainingSeconds = reelsSessionRemainingSeconds,
                            elapsedSeconds = reelsSessionElapsedSeconds,
                            limitCount = reelsSessionLimitCount,
                            baseWatchedCount = reelsSessionBaseWatchedCount,
                            extensionsUsed = reelsSessionExtensionsUsed
                        )
                    }

                    if (reelsSessionRemainingSeconds <= 0) {
                        reelsSessionStatus = "exhausted"
                        reelsSessionRemainingSeconds = 0
                        settingsRepository.saveReelsSession(
                            status = "exhausted",
                            mode = reelsSessionMode,
                            limitMinutes = reelsSessionLimitMinutes,
                            remainingSeconds = 0,
                            elapsedSeconds = reelsSessionElapsedSeconds,
                            limitCount = reelsSessionLimitCount,
                            baseWatchedCount = reelsSessionBaseWatchedCount,
                            extensionsUsed = reelsSessionExtensionsUsed
                        )
                        HapticHelper.performSessionCompletionAlert(context)
                        Toast.makeText(context, "Reels session ended", Toast.LENGTH_SHORT).show()
                        sessionManager.navigateTo("https://www.instagram.com/")
                        break
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    settingsRepository.saveReelsSession(
                        status = reelsSessionStatus,
                        mode = reelsSessionMode,
                        limitMinutes = reelsSessionLimitMinutes,
                        remainingSeconds = reelsSessionRemainingSeconds,
                        elapsedSeconds = reelsSessionElapsedSeconds,
                        limitCount = reelsSessionLimitCount,
                        baseWatchedCount = reelsSessionBaseWatchedCount,
                        extensionsUsed = reelsSessionExtensionsUsed
                    )
                }
            }
        }
    }

    // Independent Reels count-based limit enforcement using the live Reels counter.
    LaunchedEffect(
        reelsWatchedInReelsSession,
        settings.reelsSessionTimerEnabled,
        settings.noReels,
        reelsSessionStatus,
        reelsSessionMode,
        reelsSessionLimitCount,
        isViewingReels,
        destination,
        isGateActive,
        isUserAuthenticated,
        isAuthPage
    ) {
        if (settings.reelsSessionTimerEnabled &&
            !settings.noReels &&
            reelsSessionStatus == "active" &&
            reelsSessionMode == "count" &&
            reelsSessionLimitCount > 0 &&
            reelsWatchedInReelsSession >= reelsSessionLimitCount
        ) {
            reelsSessionStatus = "exhausted"
            settingsRepository.saveReelsSession(
                status = "exhausted",
                mode = reelsSessionMode,
                limitMinutes = reelsSessionLimitMinutes,
                remainingSeconds = reelsSessionRemainingSeconds,
                elapsedSeconds = reelsSessionElapsedSeconds,
                limitCount = reelsSessionLimitCount,
                baseWatchedCount = reelsSessionBaseWatchedCount,
                extensionsUsed = reelsSessionExtensionsUsed
            )
            HapticHelper.performSessionCompletionAlert(context)
            if (isUserAuthenticated && !isAuthPage && destination == AppDestination.MAIN_WEBVIEW && !isGateActive && isViewingReels) {
                Toast.makeText(context, "Reels limit reached ($reelsSessionLimitCount reels)", Toast.LENGTH_SHORT).show()
                sessionManager.navigateTo("https://www.instagram.com/")
            }
        }
    }

    // Intercept non-DM navigation into /reels or /reel/ when Reels session is not started or already exhausted.
    var lastNonReelsPath by remember { mutableStateOf("/") }
    LaunchedEffect(
        currentUrl,
        settings.reelsSessionTimerEnabled,
        settings.noReels,
        reelsSessionStatus,
        destination,
        isGateActive,
        isUserAuthenticated,
        isAuthPage
    ) {
        val path = IslandMode.extractPath(currentUrl)
        val isReelRoute = path.startsWith("/reels") || path.startsWith("/reel/")
        if (!isReelRoute) {
            lastNonReelsPath = path
            return@LaunchedEffect
        }
        if (!settings.reelsSessionTimerEnabled || settings.noReels || !isUserAuthenticated || isAuthPage || isGateActive || destination != AppDestination.MAIN_WEBVIEW) {
            return@LaunchedEffect
        }
        if (lastNonReelsPath.startsWith("/direct")) {
            return@LaunchedEffect
        }
        when (reelsSessionStatus) {
            "exhausted" -> {
                sessionManager.navigateTo("https://www.instagram.com/")
                showReelsExhaustedDialog = true
            }
            "not_started" -> {
                sessionManager.navigateTo("https://www.instagram.com/")
                showReelsSessionPicker = true
            }
        }
    }

    LaunchedEffect(reelsWatchedSessionCount) {
        if (hasPassedSessionPicker && !isSessionExhausted && sessionRemainingSeconds > 0) {
            settingsRepository.saveActiveSession(
                durationMinutes = sessionDurationMinutes,
                remainingSeconds = sessionRemainingSeconds,
                elapsedSeconds = totalElapsedSeconds,
                reelsWatched = reelsWatchedSessionCount,
                reelCodes = reelHistory.getSessionCodes(),
                isActive = true
            )
        }
    }

    LaunchedEffect(settings.notifyPersistent) {
        if (settings.notifyPersistent) {
            val areEnabled = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
            val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
            if (!areEnabled || !hasPermission) {
                settingsRepository.setNotifyPersistent(false)
            }
        }
    }

    LaunchedEffect(isViewingReels, settings.notifyPersistent, hasPassedSessionPicker, isSessionExhausted, isDailyLimitExhausted) {
        if (settings.notifyPersistent && hasPassedSessionPicker && !isSessionExhausted && !isDailyLimitExhausted) {
            ScreenTimeService.updateRoute(context, isViewingReels)
        }
    }

    LaunchedEffect(hasPassedSessionPicker, isSessionExhausted, isDailyLimitExhausted, settings.notifyPersistent, isAppInForeground, destination, isGateActive) {
        if (!settings.notifyPersistent || !hasPassedSessionPicker || isSessionExhausted || isDailyLimitExhausted) {
            ScreenTimeService.stopSession(context)
        } else if (isAppInForeground && destination == AppDestination.MAIN_WEBVIEW && !isGateActive) {
            ScreenTimeService.startSession(context, isViewingReels, totalElapsedSeconds, sessionDurationMinutes)
        } else {
            ScreenTimeService.pauseSession(context, totalElapsedSeconds, sessionDurationMinutes)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ScreenTimeService.stopSession(context)
        }
    }

    // Halt HTML5 media players when navigating away from webview or when security gates engage.
    // Keep the session active across in-app subscreens so Gecko does not trigger its 10s memory-pressure purge.
    LaunchedEffect(destination, isGateActive) {
        if (destination != AppDestination.MAIN_WEBVIEW || isGateActive) {
            sessionManager.pauseMedia(deactivateSession = isGateActive || destination == AppDestination.ADSTERRA_REWARDED)
        } else if (isAppInForeground) {
            sessionManager.resumeMedia()
        }
    }

    val currentDestination by rememberUpdatedState(destination)
    val currentHasPassedSessionPicker by rememberUpdatedState(hasPassedSessionPicker)
    val currentTotalElapsedSeconds by rememberUpdatedState(totalElapsedSeconds)
    val currentSessionRemainingSeconds by rememberUpdatedState(sessionRemainingSeconds)
    val currentSessionDurationMinutes by rememberUpdatedState(sessionDurationMinutes)
    val currentIsSessionExhausted by rememberUpdatedState(isSessionExhausted)
    val currentIsGateActive by rememberUpdatedState(isGateActive)

    DisposableEffect(lifecycleOwner, settings.appLockEnabled, settings.autoLockOnBackground) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                isAppInForeground = false
                ScreenTimeService.pauseSession(context, currentTotalElapsedSeconds, currentSessionDurationMinutes)
                sessionManager.pauseMedia()
                if (currentHasPassedSessionPicker && !currentIsSessionExhausted) {
                    scope.launch(NonCancellable) {
                        settingsRepository.saveActiveSession(
                            durationMinutes = currentSessionDurationMinutes,
                            remainingSeconds = currentSessionRemainingSeconds,
                            elapsedSeconds = currentTotalElapsedSeconds,
                            reelsWatched = reelsWatchedSessionCount,
                            reelCodes = reelHistory.getSessionCodes(),
                            isActive = currentSessionRemainingSeconds > 0
                        )
                    }
                }
                // Avoid relocking if user navigated out to an external browser tab to view an ad.
                if (currentDestination != AppDestination.ADSTERRA_REWARDED && !isLaunchingSystemFilePicker) {
                    if (settings.appLockEnabled && (settings.autoLockOnBackground || !currentHasPassedSessionPicker)) {
                        isAppUnlocked = false
                    }
                    if (settings.autoLockOnBackground) {
                        unlockedChatThreadIds = emptySet()
                        isDirectAllUnlocked = false
                    }
                }
            } else if (event == Lifecycle.Event.ON_START) {
                isAppInForeground = true
                isWebInputFocused = false
                isBioFocused = false
                val activeUrl = sessionManager.currentUrl.value
                val currentMode = IslandMode.fromUrl(activeUrl)
                isModalActive = currentMode == IslandMode.HIDDEN
                sessionManager.isModalActive = isModalActive
                if (!isAuthUrl(activeUrl) && settings.hasLoggedIn) {
                    isAuthPage = false
                    isUserAuthenticated = true
                    sessionManager.setAuthenticated(true)
                }
                if (currentDestination == AppDestination.MAIN_WEBVIEW && !currentIsGateActive) {
                    sessionManager.onResume()
                    sessionManager.resumeMedia()
                } else {
                    sessionManager.pauseMedia(deactivateSession = currentIsGateActive || currentDestination == AppDestination.ADSTERRA_REWARDED)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(sessionManager) {
        onDispose {
            sessionManager.close()
        }
    }

    LaunchedEffect(extensionManager) {
        extensionManager.onOpenSettings = {
            destination = AppDestination.SETTINGS
        }
        extensionManager.onInputFocused = { focused ->
            isWebInputFocused = focused
        }
        extensionManager.onBioInputFocused = { focused ->
            isBioFocused = focused
        }
        extensionManager.onUrlChanged = { newUrl ->
            val mode = IslandMode.fromUrl(newUrl)
            val isAuthRoute = isAuthUrl(newUrl)
            isAuthPage = isAuthRoute
            if (isAuthRoute) {
                isUserAuthenticated = false
                sessionManager.setAuthenticated(false)
                if (settings.hasLoggedIn) {
                    scope.launch { settingsRepository.setHasLoggedIn(false) }
                }
            }
            sessionManager.updateCurrentUrl(newUrl)
            sessionManager.updateIslandMode(mode)
            extensionManager.setIslandMode(mode)
            isWebInputFocused = false
            isBioFocused = false
            isModalActive = mode == IslandMode.HIDDEN
        }
        extensionManager.onModalOrChatActive = { active ->
            isModalActive = active
            sessionManager.isModalActive = active
            val currentMode = IslandMode.fromUrl(sessionManager.currentUrl.value)
            // On Reels, keep FLOATING layout so comments sheets position above the bottom bar.
            val mode = if (active && currentMode != IslandMode.FLOATING) IslandMode.HIDDEN else currentMode
            sessionManager.updateIslandMode(mode)
            extensionManager.setIslandMode(mode)
        }
        extensionManager.onThemeChanged = { theme ->
            sessionManager.updateTheme(theme)
        }
        extensionManager.onReelViewed = { url, title, author, thumb ->
            val code = if (url.contains("/reel/")) {
                url.substringAfter("/reel/").substringBefore("/").substringBefore("?")
            } else if (url.contains("/reels/")) {
                url.substringAfter("/reels/").substringBefore("/").substringBefore("?")
            } else {
                url.trimEnd('/').substringAfterLast('/')
            }
            val cleanCode = code.trim().removePrefix("/").removeSuffix("/")
            val ignoredCodes = setOf("reels", "reel", "videos", "audio", "clips", "home", "explore", "direct", "stories")
            val targetCode = if (cleanCode.length >= 5 && cleanCode.lowercase() !in ignoredCodes) {
                cleanCode
            } else {
                ""
            }
            if (targetCode.isNotBlank()) {
                reelHistory.onWatched(targetCode, author, title)
            }
            scope.launch {
                reelsRepository.addReel(url, title, thumb)
            }
        }
        extensionManager.onReelMeta = { url, title, author ->
            val code = if (url.contains("/reel/")) {
                url.substringAfter("/reel/").substringBefore("/").substringBefore("?")
            } else if (url.contains("/reels/")) {
                url.substringAfter("/reels/").substringBefore("/").substringBefore("?")
            } else {
                url.trimEnd('/').substringAfterLast('/')
            }
            val cleanCode = code.trim().removePrefix("/").removeSuffix("/")
            val ignoredCodes = setOf("reels", "reel", "videos", "audio", "clips", "home", "explore", "direct", "stories")
            val targetCode = if (cleanCode.length >= 5 && cleanCode.lowercase() !in ignoredCodes) {
                cleanCode
            } else {
                ""
            }
            if (targetCode.isNotBlank() && (title.isNotBlank() || author.isNotBlank())) {
                reelHistory.onMeta(targetCode, author, title)
            }
        }
        extensionManager.onDownloadStarted = { filename ->
            MediaDownloadHelper.startIndeterminateProgress(filename)
        }
        extensionManager.onDownloadRequested = { url, filename ->
            MediaDownloadHelper.download(context, url, filename)
        }
        extensionManager.onDownloadError = { error ->
            MediaDownloadHelper.triggerDownloadFailure(context, error)
        }
        extensionManager.onAuthStateChanged = { authenticated, authPage ->
            val authUrl = isAuthUrl(sessionManager.currentUrl.value)
            val effectiveAuth = authenticated && !authPage && !authUrl
            isUserAuthenticated = effectiveAuth
            isAuthPage = authPage || !authenticated || authUrl
            sessionManager.setAuthenticated(effectiveAuth)
            if (effectiveAuth && !settings.hasLoggedIn) {
                scope.launch { settingsRepository.setHasLoggedIn(true) }
            } else if ((authPage || authUrl) && settings.hasLoggedIn) {
                scope.launch { settingsRepository.setHasLoggedIn(false) }
            }
        }
        extensionManager.onFollowListBatch = { username, listType, targetIgId, hasMore, isFirstPage, users ->
            if (com.ujwal.focusgram.BuildConfig.DEBUG) {
                android.util.Log.d("FocusGramFollowTracker", "Scan buffer update: type=${listType.pathSegment}, users=${users.size}, first=$isFirstPage, hasMore=$hasMore")
            }
            val key = FollowTrackerRepository.targetKeyFor(username, listType)
            val current = activeFollowScan
            if (current == null || current.targetKey != key || isFirstPage) followScanBuffer.clear()
            users.forEach { followScanBuffer[it.userId] = it }
            val pages = if (current?.targetKey == key && !isFirstPage) current.pagesCaptured + 1 else 1
            activeFollowScan = ActiveFollowScanState(
                targetKey = key,
                username = username,
                listType = listType,
                targetIgId = targetIgId.ifBlank { current?.targetIgId.orEmpty() },
                capturedCount = followScanBuffer.size,
                hasMore = hasMore,
                pagesCaptured = pages,
                needsRefreshPrompt = if (isFirstPage) false else (current?.needsRefreshPrompt ?: false),
                isDismissedForVisit = current?.takeIf { it.targetKey == key }?.isDismissedForVisit ?: false
            )
        }
        extensionManager.onFollowAvatarsHydrated = { targetKey, checkedAt, avatars ->
            scope.launch {
                val updated = followTrackerRepository.updateDiffAvatars(targetKey, checkedAt, avatars)
                if (updated != null && activeFollowDiffResult?.targetKey == targetKey && activeFollowDiffResult?.checkedAt == checkedAt) {
                    activeFollowDiffResult = updated
                }
                if (updated != null) {
                    activeCombinedFollowDiffResults = activeCombinedFollowDiffResults.map { report ->
                        if (report.targetKey == targetKey && report.checkedAt == checkedAt) updated else report
                    }
                }
            }
        }
    }

    LaunchedEffect(reelHistory, database) {
        val todayStr = dateFormat.format(java.util.Date())
        reelHistory.todayCount.collect { count ->
            database.screenTimeDao().syncReelsWatched(todayStr, count)
        }
    }

    LaunchedEffect(Unit) {
        sessionManager.session.navigationDelegate = FocusGramNavigationDelegate(
            context = context,
            sessionManager = sessionManager,
            onRouteChanged = { newUrl ->
                val mode = IslandMode.fromUrl(newUrl)
                val isAuthRoute = isAuthUrl(newUrl)
                isAuthPage = isAuthRoute
                if (isAuthRoute) {
                    isUserAuthenticated = false
                    sessionManager.setAuthenticated(false)
                    if (settings.hasLoggedIn) {
                        scope.launch { settingsRepository.setHasLoggedIn(false) }
                    }
                }
                sessionManager.updateCurrentUrl(newUrl)
                sessionManager.updateIslandMode(mode)
                extensionManager.setIslandMode(mode)
                isWebInputFocused = false
                isBioFocused = false
                val modalOpen = mode == IslandMode.HIDDEN
                isModalActive = modalOpen
                sessionManager.isModalActive = modalOpen
            }
        )

        sessionManager.session.promptDelegate = FocusGramPromptDelegate(
            context = context,
            filePickerHandler = filePickerHandler
        )

        sessionManager.session.permissionDelegate = FocusGramPermissionDelegate(
            context = context,
            onAndroidPermissionRequest = { perms, callback ->
                pendingPermissionCallback.set(callback)
                permissionLauncher.launch(perms)
            }
        )

        val extensionResult = extensionManager.initializeContentBlocker()
        extensionResult.onSuccess {
            // Install the content-script native-message route before the first page
            // load so document_start messages cannot race session setup.
            extensionManager.attachContentMessageDelegate(sessionManager.session)
        }.onFailure { error ->
            android.util.Log.e("FocusGramApp", "Could not attach native messaging to the main GeckoSession", error)
        }

        sessionManager.setAuthenticated(initialSettings.hasLoggedIn)
        val initialUrl = GeckoSessionManager.resolveStartupUrl(settings)
        val isUpdateNoticePending = !settings.isMigrationCompleted &&
            !settings.isMigrationDeclined &&
            com.ujwal.focusgram.core.datastore.LegacyUpdateDetector.hasLegacyData(context)

        if (!isUpdateNoticePending && !settings.isFirstRun) {
            sessionManager.openAndLoad(initialUrl)
        } else {
            sessionManager.openSessionWithoutLoading()
        }
    }

    var previousReloadSettings by remember { mutableStateOf<FocusSettings?>(null) }
    val effectiveSettings = remember(settings) {
        if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {
            settings
        } else {
            settings.copy(
                videoDownloadEnabled = false,
                ghostModeEnabled = false,
                followTrackerEnabled = false,
                adRewardsEnabled = false
            )
        }
    }
    LaunchedEffect(effectiveSettings) {
        sessionManager.updateSettings(effectiveSettings)
        extensionManager.setRevealMode(effectiveSettings.unblurMode)
        extensionManager.setContentBlockerEnabled(effectiveSettings.noAds)

        val prev = previousReloadSettings
        if (prev != null) {
            val needsReload = prev.noAds != effectiveSettings.noAds
            if (needsReload) {
                sessionManager.session.reload()
            }
        }
        previousReloadSettings = effectiveSettings
    }

    LaunchedEffect(settings.portraitOnly, activity) {
        activity?.requestedOrientation = if (settings.portraitOnly) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Exit immediately on back press when locked behind an active mindful barrier or PIN gate.
    BackHandler(enabled = isGateActive && destination != AppDestination.ADSTERRA_REWARDED) {
        activity?.finish()
    }

    val currentUrlStr = currentUrl.lowercase()
    val cleanCurrentPath = remember(currentUrlStr) {
        IslandMode.extractPath(currentUrlStr).substringBefore('?').substringBefore('#').trimEnd('/').ifEmpty { "/" }
    }
    val isDmThread = cleanCurrentPath.startsWith("/direct/t/") || cleanCurrentPath.startsWith("/direct/threads/") || (cleanCurrentPath.startsWith("/direct/") && cleanCurrentPath != "/direct/inbox" && cleanCurrentPath != "/direct")
    val isDmInbox = cleanCurrentPath == "/direct" || cleanCurrentPath == "/direct/inbox"
    val isRootHome = cleanCurrentPath == "/"

    val islandMode by sessionManager.islandMode.collectAsState()

    LaunchedEffect(isUserAuthenticated, isAuthPage, isGateActive, isChatLockActive, settings.hasSeenGestureGuide, destination, isDmThread, isDmInbox, isModalActive, settings.minimalModeEnabled, islandMode, isRootHome) {
        if (!isUserAuthenticated || isAuthPage || isGateActive || isChatLockActive || islandMode == IslandMode.HIDDEN) {
            if (guideStep != com.ujwal.focusgram.feature.guide.GestureGuideStep.IDLE) {
                guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.IDLE
            }
            return@LaunchedEffect
        }
        if (!settings.hasSeenGestureGuide && destination == AppDestination.MAIN_WEBVIEW && isRootHome && !isDmThread && !isDmInbox && !isModalActive && !settings.minimalModeEnabled) {
            if (guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.IDLE) {
                delay(800L)
                guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.DOUBLE_TAP_REFRESH
            }
        }
    }

    var hasVisitedSettingsInGuide by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(destination) {
        if (destination == AppDestination.SETTINGS) {
            hasVisitedSettingsInGuide = true
        }
    }

    // Safety watchdog: If user visited Settings during guide and has now returned to MAIN_WEBVIEW, ensure guide completes
    LaunchedEffect(destination, guideStep, hasVisitedSettingsInGuide) {
        if (hasVisitedSettingsInGuide && destination == AppDestination.MAIN_WEBVIEW &&
            (guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_WAIT ||
             guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_PRESS_BACK)) {
            guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.COMPLETED
            settingsRepository.setHasSeenGestureGuide(true)
        }
    }

    // BackHandler dismissing chat lock veil and navigating securely to inbox
    BackHandler(enabled = destination == AppDestination.MAIN_WEBVIEW && !isGateActive && isChatLockActive) {
        pendingUnlockChat = null
        if (currentThreadId != null) {
            unlockedChatThreadIds = unlockedChatThreadIds - currentThreadId
        }
        sessionManager.userScriptManager?.evaluate(sessionManager.session, """
            if (typeof window.__fgRemovePrivacyVeil === 'function') {
                window.__fgRemovePrivacyVeil();
            }
        """)
        if (settings.chatLockMode == "whole_dm" || settings.chatLockAll) {
            sessionManager.navigateTo("https://www.instagram.com/")
        } else {
            sessionManager.loadUri("https://www.instagram.com/direct/inbox/")
        }
    }

    // Disabling BackHandler at root URL lets the system gesture invoke predictive back-to-home.
    val canHandleBack = !isGateActive && !isChatLockActive && (
            destination != AppDestination.MAIN_WEBVIEW ||
            isDmThread ||
            isDmInbox ||
            (!isRootHome && (canGoBack || (!currentUrlStr.endsWith("instagram.com/") && !currentUrlStr.endsWith("instagram.com"))))
    )

    BackHandler(enabled = canHandleBack) {
        when {
            destination == AppDestination.APP_LOCK_SETUP || destination == AppDestination.CHAT_LOCK_SETUP -> {
                val returnDest = pinSetupReturnDestination ?: AppDestination.APP_LOCK_SETTINGS
                pinSetupReturnDestination = null
                pendingChatLockThreadId = null
                destination = returnDest
            }
            destination in listOf(
                AppDestination.APP_LOCK_SETTINGS,
                AppDestination.SCREEN_TIME,
                AppDestination.REELS_HISTORY,
                AppDestination.FOLLOW_INSIGHTS,
                AppDestination.DEBUG_MENU,
                AppDestination.ONBOARDING
            ) -> {
                destination = AppDestination.SETTINGS
            }
            destination == AppDestination.ADSTERRA_REWARDED -> {
                val wasReelsExtend = isReelsExtensionAdPending
                isReelsExtensionAdPending = false
                if (isDailyLimitExhausted || isSessionExhausted || wasReelsExtend) {
                    destination = AppDestination.MAIN_WEBVIEW
                } else {
                    destination = AppDestination.SETTINGS
                }
            }
            destination == AppDestination.SETTINGS -> {
                if (guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_PRESS_BACK ||
                    guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_WAIT) {
                    guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.COMPLETED
                    scope.launch { settingsRepository.setHasSeenGestureGuide(true) }
                }
                destination = AppDestination.MAIN_WEBVIEW
            }
            destination == AppDestination.MAIN_WEBVIEW && isDmThread -> {
                isWebInputFocused = false
                isModalActive = false
                sessionManager.isModalActive = false
                // Override back action in user's DM to navigate strictly to /direct/inbox without history traversal
                sessionManager.loadUri("https://www.instagram.com/direct/inbox/")
            }
            destination == AppDestination.MAIN_WEBVIEW && isDmInbox -> {
                isWebInputFocused = false
                isModalActive = false
                sessionManager.isModalActive = false
                // Override back action in DM inbox to navigate strictly to home screen without history traversal
                sessionManager.navigateTo("https://www.instagram.com/")
            }
            destination == AppDestination.MAIN_WEBVIEW && !isRootHome -> {
                isWebInputFocused = false
                isModalActive = false
                sessionManager.isModalActive = false
                if (cleanCurrentPath == "/explore" || cleanCurrentPath == "/reels" || (!cleanCurrentPath.contains('/') && cleanCurrentPath.length > 1)) {
                    sessionManager.navigateTo("https://www.instagram.com/")
                } else if (sessionManager.canGoBack.value) {
                    sessionManager.goBack()
                } else {
                    sessionManager.navigateTo("https://www.instagram.com/")
                }
            }
        }
    }

    val isSystemDark = isSystemInDarkTheme()
    val instagramTheme by sessionManager.instagramTheme.collectAsState()
    val isAppLight = when (instagramTheme) {
        "light" -> true
        "dark" -> false
        else -> !isSystemDark
    }

    val isUpdateNoticePending = remember(settings.isMigrationCompleted, settings.isMigrationDeclined) {
        !settings.isMigrationCompleted &&
        !settings.isMigrationDeclined &&
        com.ujwal.focusgram.core.datastore.LegacyUpdateDetector.hasLegacyData(context)
    }

    if (isUpdateNoticePending) {
        com.ujwal.focusgram.pages.update_notice.UpdateNoticeScreen(
            onDismiss = {
                scope.launch {
                    settingsRepository.setFirstRunCompleted()
                    settingsRepository.setLastKnownVersionCode(com.ujwal.focusgram.BuildConfig.VERSION_CODE)
                    settingsRepository.setMigrationCompleted(true)
                    settingsRepository.setHasSeenGestureGuide(false)
                    com.ujwal.focusgram.core.datastore.LegacyUpdateDetector.purgeLegacyFiles(context)
                    hasPassedBreathGate = !settings.showBreathGate || settings.breathGateSeconds <= 0
                    hasPassedEffortFriction = true
                    hasPassedSessionPicker = false
                    hasPassedCooldownGate = true
                    sessionManager.openAndLoad("https://www.instagram.com/accounts/login/?mtn")
                }
            }
        )
        return
    }

    if (settings.isFirstRun) {
        OnboardingScreen(
            settings = settings,
            settingsRepository = settingsRepository,
            onComplete = {
                scope.launch {
                    settingsRepository.setFirstRunCompleted()
                    settingsRepository.setLastKnownVersionCode(com.ujwal.focusgram.BuildConfig.VERSION_CODE)
                    settingsRepository.setHasSeenGestureGuide(false)
                    hasPassedBreathGate = !settings.showBreathGate || settings.breathGateSeconds <= 0
                    hasPassedEffortFriction = true
                    hasPassedSessionPicker = false
                    hasPassedCooldownGate = true
                    sessionManager.openAndLoad("https://www.instagram.com/accounts/login/?mtn")
                }
            }
        )
        return
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = if (isAppLight) Color.White else PureBlack
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val isImeVisible = WindowInsets.ime.getBottom(density) > 0
            val isKeyboardOrInputActive = isImeVisible || isWebInputFocused

            val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val navBarTotalHeight = 64.dp + navBarBottomInset
            val trackerBottomPadding = if (islandMode == IslandMode.FLOATING) navBarTotalHeight + 8.dp else navBarBottomInset + 10.dp
            val bottomNavShift = if (islandMode == IslandMode.FLOATING && isUserAuthenticated && !isAuthPage) {
                if (!isKeyboardOrInputActive) navBarTotalHeight else 16.dp
            } else 0.dp

            // Keeps the GeckoView GPU compositor surface attached throughout transitions.
            // Under FLOATING mode (Reels), shifts padding so controls avoid bottom bar occlusion.
            val isWebviewVisible = destination == AppDestination.MAIN_WEBVIEW && !isGateActive
            GeckoViewContainer(
                sessionManager = sessionManager,
                grayscale = (settings.grayscaleEnabled || settings.isGrayscaleActive()) && isUserAuthenticated && !isAuthPage,
                isVisible = isWebviewVisible,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (islandMode != IslandMode.FLOATING) {
                            Modifier.statusBarsPadding()
                        } else {
                            Modifier.padding(bottom = bottomNavShift)
                        }
                    )
            )

            val reelsLimitLabel = remember(
                settings.reelsSessionTimerEnabled,
                reelsSessionStatus,
                reelsSessionMode,
                reelsSessionRemainingSeconds,
                reelsWatchedInReelsSession,
                reelsSessionLimitCount
            ) {
                if (!settings.reelsSessionTimerEnabled || reelsSessionStatus != "active") {
                    null
                } else if (reelsSessionMode == "time") {
                    "${TimeFormatters.formatSeconds(reelsSessionRemainingSeconds)} left"
                } else {
                    "$reelsWatchedInReelsSession / $reelsSessionLimitCount reels"
                }
            }
            ReelsTopBar(
                isVisible = !isGateActive &&
                        isUserAuthenticated &&
                        !isAuthPage &&
                        destination == AppDestination.MAIN_WEBVIEW &&
                        islandMode == IslandMode.FLOATING &&
                        !isModalActive &&
                        !isWebInputFocused,
                watchedCount = reelsWatchedSessionCount,
                isDownloadEnabled = effectiveSettings.videoDownloadEnabled,
                reelsLimitText = reelsLimitLabel,
                onReelsClick = {
                    sessionManager.refreshReels()
                },
                onDownloadClick = {
                    MediaDownloadHelper.startIndeterminateProgress("Preparing Reel download...")
                    extensionManager.triggerReelDownload()
                    sessionManager.userScriptManager?.evaluate(
                        sessionManager.session,
                        "if (typeof window.__fgDownloadActiveReel === 'function') { window.__fgDownloadActiveReel(); } else { window.dispatchEvent(new CustomEvent('focusgram:download-reel', { bubbles: true })); }"
                    )
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            if (activeUpdateInfo != null && !isGateActive && destination == AppDestination.MAIN_WEBVIEW && !isViewingReels) {
                UpdateBanner(
                    updateInfo = activeUpdateInfo!!,
                    onDismiss = {
                        val ver = activeUpdateInfo!!.latestVersion
                        activeUpdateInfo = null
                        scope.launch {
                            updateCheckerService.dismissVersion(ver)
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Overlay lock trigger positioned adjacent to Instagram's native (i) button in DM headers.
            if (!isGateActive && destination == AppDestination.MAIN_WEBVIEW && currentThreadId != null) {
                val isChatExplicitlyLocked = remember(currentThreadId, settings.lockedChatIds, threadToUsernameMap.size, settings.lockedChatUsernames.size) {
                    val associatedUsers = threadToUsernameMap[currentThreadId] ?: emptySet()
                    val mappedName = settings.lockedChatUsernames[currentThreadId]
                    settings.lockedChatIds.any { lockedId ->
                        val clean = lockedId.trim().lowercase().removePrefix("@")
                        clean.equals(currentThreadId, ignoreCase = true) ||
                        associatedUsers.any { it.equals(clean, ignoreCase = true) } ||
                        (!mappedName.isNullOrBlank() && clean.equals(mappedName.lowercase().trim().removePrefix("@"), ignoreCase = true))
                    }
                }
                val isCurrentlyLocked = isChatExplicitlyLocked

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(end = 52.dp, top = 2.dp)
                        .size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val iconTint = if (isCurrentlyLocked) {
                        Color(0xFFFF3B30)
                    } else if (isAppLight) {
                        Color(0xFF262626)
                    } else {
                        Color.White.copy(alpha = 0.9f)
                    }

                    IconButton(
                        onClick = {
                            if (settings.chatLockMode == "off") {
                                scope.launch { settingsRepository.setChatLockMode("individual") }
                            }
                            val hasUsablePin = encryptedStorage.hasPin() || encryptedStorage.hasChatPin()
                            if (!isCurrentlyLocked && !hasUsablePin) {
                                Toast.makeText(context, "Please set up a 4-digit PIN first to lock chats", Toast.LENGTH_LONG).show()
                                pinSetupReturnDestination = AppDestination.MAIN_WEBVIEW
                                pendingChatLockThreadId = currentThreadId
                                destination = if (settings.useSeparateChatPin) AppDestination.CHAT_LOCK_SETUP else AppDestination.APP_LOCK_SETUP
                                return@IconButton
                            }

                            var username = threadToUsernameMap[currentThreadId]?.firstOrNull()
                                ?: settings.lockedChatUsernames[currentThreadId]
                            scope.launch {
                                if (username.isNullOrBlank()) {
                                    try {
                                        sessionManager.userScriptManager?.evaluate(
                                             sessionManager.session,
                                            "if (typeof window.__fgGetThreadParticipant === 'function') { window.__fgGetThreadParticipant(); }"
                                        )
                                    } catch (_: Exception) {}
                                    username = threadToUsernameMap[currentThreadId]?.firstOrNull()
                                        ?: settings.lockedChatUsernames[currentThreadId]
                                }
                                val isNowLocked = settingsRepository.toggleLockedChat(currentThreadId, username)
                                if (isNowLocked) {
                                    unlockedChatThreadIds = unlockedChatThreadIds - currentThreadId
                                    extensionManager.notifyChatLocked(currentThreadId)
                                } else {
                                    unlockedChatThreadIds = unlockedChatThreadIds + currentThreadId
                                    extensionManager.notifyChatUnlocked(currentThreadId, isAll = false)
                                }
                                val label = if (!username.isNullOrBlank()) "@$username" else "Conversation"
                                val msg = if (isNowLocked) "Locked $label" else "Unlocked $label"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                HapticHelper.performClick(context)
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(
                                if (isCurrentlyLocked) com.ujwal.focusgram.R.drawable.ic_chat_lock_closed
                                else com.ujwal.focusgram.R.drawable.ic_chat_lock_open
                            ),
                            contentDescription = if (isCurrentlyLocked) "Unlock conversation" else "Lock conversation",
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Gradient fill beneath the floating navigation bar to smooth video edge transitions on Reels.
            if (!isGateActive && destination == AppDestination.MAIN_WEBVIEW && islandMode == IslandMode.FLOATING && !isKeyboardOrInputActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(navBarTotalHeight)
                        .blur(18.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = if (isAppLight) {
                                    listOf(
                                        Color(0x1F000000),
                                        Color(0x0A000000),
                                        Color.Transparent
                                    )
                                } else {
                                    listOf(
                                        Color(0x40181820),
                                        Color(0x80101014),
                                        Color(0xCC08080C),
                                        Color(0xFF040406)
                                    )
                                }
                            )
                        )
                )
            }

            if (!isGateActive && destination == AppDestination.MAIN_WEBVIEW && !isAuthPage && isUserAuthenticated) {
                val instagramTheme by sessionManager.instagramTheme.collectAsState()
                val downloadState by MediaDownloadHelper.downloadProgressFlow.collectAsState()
                val sessionTotalSec = sessionDurationMinutes * 60
                val sessionProgress = if (sessionTotalSec > 0 && hasPassedSessionPicker && !isSessionExhausted) {
                    (totalElapsedSeconds.toFloat() / sessionTotalSec.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                NativeBottomNavBar(
                    currentUrl = currentUrl,
                    settings = settings,
                    islandMode = islandMode,
                    instagramTheme = instagramTheme,
                    isWebInputFocused = isWebInputFocused,
                    isModalActive = isModalActive,
                    downloadProgress = downloadState.progress,
                    isDownloading = downloadState.isDownloading,
                    isDownloadCompleted = downloadState.isCompleted,
                    isDownloadFailed = downloadState.isFailed,
                    sessionProgress = sessionProgress,
                    isAuthenticated = isUserAuthenticated,
                    isAuthPage = isAuthPage,
                    onNavClick = { target ->
                        extensionManager.go(target)
                    },
                    onNavigate = { url ->
                        sessionManager.navigateTo(url)
                    },
                    onOpenProfile = {
                        sessionManager.openProfileSpa()
                    },
                    onOpenSettings = {
                        destination = AppDestination.SETTINGS
                    },
                    onRefreshHome = {
                        sessionManager.refreshHome()
                    },
                    onRefreshReels = {
                        sessionManager.refreshReels()
                    },
                    onRefreshPage = {
                        sessionManager.session.reload()
                    },
                    onDoubleTapTab = { tab ->
                        if (guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.DOUBLE_TAP_REFRESH) {
                            guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.LONG_PRESS_PROFILE
                        }
                    },
                    onProfileLongPress = {
                        if (guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.LONG_PRESS_PROFILE) {
                            guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_WAIT
                        }
                    },
                    onInterceptTabClick = { tab ->
                        if (tab == com.ujwal.focusgram.app.navigation.NavTab.REELS && settings.reelsSessionTimerEnabled && !settings.noReels) {
                            when (reelsSessionStatus) {
                                "not_started" -> {
                                    showReelsSessionPicker = true
                                    true
                                }
                                "exhausted" -> {
                                    showReelsExhaustedDialog = true
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            if (!isGateActive && destination == AppDestination.MAIN_WEBVIEW && !isAuthPage && isUserAuthenticated && showReelsSessionPicker) {
                ReelsSessionPicker(
                    appRemainingSeconds = sessionRemainingSeconds,
                    onStartTimeSession = { minutes ->
                        val clampedSeconds = minOf(minutes * 60, sessionRemainingSeconds).coerceAtLeast(0)
                        reelsSessionMode = "time"
                        reelsSessionLimitMinutes = minutes
                        reelsSessionRemainingSeconds = clampedSeconds
                        reelsSessionElapsedSeconds = 0
                        reelsSessionLimitCount = 0
                        reelsSessionBaseWatchedCount = reelsWatchedSessionCount
                        reelsSessionStatus = if (clampedSeconds > 0) "active" else "exhausted"
                        showReelsSessionPicker = false
                        persistReelsSession(reelsSessionStatus)
                        if (reelsSessionStatus == "active") {
                            sessionManager.navigateTo("https://www.instagram.com/reels/")
                            extensionManager.go("reels")
                        } else {
                            showReelsExhaustedDialog = true
                        }
                    },
                    onStartCountSession = { count ->
                        reelsSessionMode = "count"
                        reelsSessionLimitCount = count
                        reelsSessionLimitMinutes = 0
                        reelsSessionRemainingSeconds = 0
                        reelsSessionElapsedSeconds = 0
                        reelsSessionBaseWatchedCount = reelsWatchedSessionCount
                        reelsSessionStatus = "active"
                        showReelsSessionPicker = false
                        persistReelsSession("active")
                        sessionManager.navigateTo("https://www.instagram.com/reels/")
                        extensionManager.go("reels")
                    },
                    onDismiss = {
                        showReelsSessionPicker = false
                    }
                )
            }

            if (!isGateActive && destination == AppDestination.MAIN_WEBVIEW && !isAuthPage && isUserAuthenticated && showReelsExhaustedDialog) {
                val reelsAdsAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                ReelsSessionExhaustedDialog(
                    mode = reelsSessionMode,
                    limitMinutes = reelsSessionLimitMinutes,
                    limitCount = reelsSessionLimitCount,
                    extensionsRemaining = reelsSessionExtensionsRemaining,
                    appRemainingSeconds = sessionRemainingSeconds,
                    adRewardsEnabled = reelsAdsAvailable,
                    onDismiss = {
                        showReelsExhaustedDialog = false
                    },
                    onWatchAdToExtend = {
                        if (reelsAdsAvailable && reelsSessionExtensionsRemaining > 0) {
                            showReelsExhaustedDialog = false
                            isReelsExtensionAdPending = true
                            destination = AppDestination.ADSTERRA_REWARDED
                        }
                    },
                    onDebugBypass = {
                        if (reelsSessionMode == "time") {
                            val grantSec = ReelsSessionLimits.timeExtensionSeconds(sessionRemainingSeconds)
                            reelsSessionRemainingSeconds += grantSec
                            reelsSessionLimitMinutes += (grantSec + 59) / 60
                        } else {
                            val grantReels = ReelsSessionLimits.countExtensionReels(sessionRemainingSeconds)
                            reelsSessionLimitCount += grantReels
                        }
                        reelsSessionStatus = "active"
                        showReelsExhaustedDialog = false
                        persistReelsSession("active")
                        sessionManager.navigateTo("https://www.instagram.com/reels/")
                        extensionManager.go("reels")
                    }
                )
            }

            FollowTrackerBar(
                visible = effectiveSettings.followTrackerEnabled && parsedFollowRoute != null &&
                    !isKeyboardOrInputActive && !isChatLockActive &&
                    guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.IDLE &&
                    destination == AppDestination.MAIN_WEBVIEW,
                route = parsedFollowRoute,
                isTracked = trackedTargetForRoute != null,
                hasBaseline = (trackedTargetForRoute?.lastCheckedAt ?: 0L) > 0L,
                scanState = activeFollowScan,
                instagramTheme = instagramTheme,
                onStartTracking = {
                    val route = parsedFollowRoute ?: return@FollowTrackerBar
                    scope.launch {
                        followTrackerRepository.ensureTracked(route.username, route.listType)
                        extensionManager.resetFollowTrackerBuffer()
                        followScanBuffer.clear()
                        activeFollowScan = ActiveFollowScanState(
                            targetKey = route.targetKey,
                            username = route.username,
                            listType = route.listType,
                            needsRefreshPrompt = true
                        )
                        HapticHelper.performClick(context)
                    }
                },
                onDismissForVisit = {
                    activeFollowScan = activeFollowScan?.copy(isDismissedForVisit = true)
                        ?: parsedFollowRoute?.let { route ->
                            ActiveFollowScanState(route.targetKey, route.username, route.listType, isDismissedForVisit = true)
                        }
                },
                onRefreshClick = {
                    val route = parsedFollowRoute ?: return@FollowTrackerBar
                    extensionManager.resetFollowTrackerBuffer()
                    followScanBuffer.clear()
                    activeFollowScan = ActiveFollowScanState(
                        targetKey = route.targetKey,
                        username = route.username,
                        listType = route.listType
                    )
                    sessionManager.session.reload()
                    HapticHelper.performClick(context)
                },
                onDoneClick = {
                    val scan = activeFollowScan
                    val hasBaseline = (trackedTargetForRoute?.lastCheckedAt ?: 0L) > 0L
                    if (scan == null || scan.pagesCaptured == 0) {
                        Toast.makeText(context, "No list data captured yet. Tap Refresh and scroll to the bottom first.", Toast.LENGTH_SHORT).show()
                    } else if (scan.hasMore && hasBaseline) {
                        pendingIncompleteScanConfirm = scan
                    } else {
                        finalizeFollowScan(scan)
                    }
                },
                onOpenInsights = { destination = AppDestination.FOLLOW_INSIGHTS },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = trackerBottomPadding)
            )

            pendingIncompleteScanConfirm?.let { scan ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { pendingIncompleteScanConfirm = null },
                    title = { Text("End of List Not Reached") },
                    text = { Text("Only ${scan.capturedCount} accounts are loaded and more pages remain. Saving now may mark unloaded accounts as removed.") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick = {
                            pendingIncompleteScanConfirm = null
                            finalizeFollowScan(scan)
                        }) { Text("Save Anyway") }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(onClick = { pendingIncompleteScanConfirm = null }) {
                            Text("Keep Scrolling")
                        }
                    }
                )
            }

            activeFollowDiffResult?.let { result ->
                FollowDiffResultsSheet(
                    result = result,
                    onDismiss = { activeFollowDiffResult = null },
                    onOpenUserProfile = { username ->
                        activeFollowDiffResult = null
                        destination = AppDestination.MAIN_WEBVIEW
                        sessionManager.navigateTo("https://www.instagram.com/${username.removePrefix("@").trim()}/")
                    }
                )
            }
            if (activeCombinedFollowDiffResults.isNotEmpty()) {
                FollowDiffResultsSheet(
                    results = activeCombinedFollowDiffResults,
                    onDismiss = { activeCombinedFollowDiffResults = emptyList() },
                    onOpenUserProfile = { username ->
                        activeCombinedFollowDiffResults = emptyList()
                        destination = AppDestination.MAIN_WEBVIEW
                        sessionManager.navigateTo("https://www.instagram.com/${username.removePrefix("@").trim()}/")
                    }
                )
            }

            // Font transformation bar anchored above the soft keyboard on profile editing inputs.
            if (settings.customBioFontsEnabled && isBioFocused && !isGateActive && destination == AppDestination.MAIN_WEBVIEW) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = if (isAppLight) Color(0xF5FFFFFF) else Color(0xFA181820),
                    border = BorderStroke(1.dp, if (isAppLight) Color(0x1F000000) else Color(0x33FFFFFF)),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(
                            "normal" to "Normal",
                            "bold" to "Bold",
                            "sans" to "Sans",
                            "sans_italic" to "Italic",
                            "mono" to "Mono",
                            "gothic" to "Gothic",
                            "script" to "Script"
                        ).forEach { (id, label) ->
                            val isSelected = selectedBioStyle == id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) (if (isAppLight) PureBlack else Color.White) else (if (isAppLight) Color(0xFFE5E5EA) else Color(0xFF262626)))
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) (if (isAppLight) PureBlack else Color.White) else (if (isAppLight) Color(0x1F000000) else Color(0x33FFFFFF)),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        selectedBioStyle = id
                                        extensionManager.setBioStyle(id)
                                        HapticHelper.performClick(context)
                                        sessionManager.session.loadUri("javascript:(function(){window.__fgSetBioStyle&&window.__fgSetBioStyle('$id');})()")
                                    }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) (if (isAppLight) PureWhite else PureBlack) else (if (isAppLight) Color(0xFF3C3C43) else Color(0xFFD1D5DB)),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !isGateActive && destination != AppDestination.MAIN_WEBVIEW,
                enter = slideInHorizontally(animationSpec = tween(280)) { it } + fadeIn(animationSpec = tween(250)),
                exit = slideOutHorizontally(animationSpec = tween(280)) { it } + fadeOut(animationSpec = tween(220))
            ) {
                AnimatedContent(
                    targetState = destination,
                    transitionSpec = {
                        val isBackNav = (targetState == AppDestination.SETTINGS && initialState != AppDestination.MAIN_WEBVIEW) ||
                                (targetState == AppDestination.APP_LOCK_SETTINGS && initialState == AppDestination.APP_LOCK_SETUP)

                        if (isBackNav) {
                            (slideInHorizontally(animationSpec = tween(260)) { -it / 3 } + fadeIn(animationSpec = tween(240)))
                                .togetherWith(slideOutHorizontally(animationSpec = tween(260)) { it } + fadeOut(animationSpec = tween(200)))
                        } else {
                            (slideInHorizontally(animationSpec = tween(260)) { it } + fadeIn(animationSpec = tween(240)))
                                .togetherWith(slideOutHorizontally(animationSpec = tween(260)) { -it / 3 } + fadeOut(animationSpec = tween(200)))
                        }
                    },
                    label = "subscreenTransition"
                ) { currentDestination ->
                    when (currentDestination) {
                        AppDestination.MAIN_WEBVIEW -> {
                        }

                        AppDestination.SETTINGS -> {
                            com.ujwal.focusgram.pages.settings.SettingsScreen(
                                repository = settingsRepository,
                                inputSettings = settings,
                                onBack = {
                                    if (guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_PRESS_BACK ||
                                        guideStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.SETTINGS_WAIT) {
                                        guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.COMPLETED
                                        scope.launch { settingsRepository.setHasSeenGestureGuide(true) }
                                    }
                                    destination = AppDestination.MAIN_WEBVIEW
                                },
                                onNavigateReelsHistory = { destination = AppDestination.REELS_HISTORY },
                                onNavigateFollowInsights = {
                                    if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {
                                        destination = AppDestination.FOLLOW_INSIGHTS
                                    }
                                },
                                onNavigateScreenTime = { destination = AppDestination.SCREEN_TIME },
                                onNavigateAppLock = { destination = AppDestination.APP_LOCK_SETTINGS },
                                onWatchAd = {
                                    if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS) {
                                        destination = AppDestination.ADSTERRA_REWARDED
                                    }
                                },
                                onWatchAdWithReward = { action ->
                                    if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {
                                        adRewardAction = action
                                        destination = AppDestination.ADSTERRA_REWARDED
                                    } else {
                                        scope.launch { action() }
                                    }
                                },
                                onNavigateUrl = { url ->
                                    destination = AppDestination.MAIN_WEBVIEW
                                    sessionManager.navigateTo(url)
                                },
                                screenTimeDao = database.screenTimeDao(),
                                reelHistory = reelHistory,
                                currentSubpage = settingsSubpage,
                                onSubpageChange = { settingsSubpage = it },
                                encryptedStorage = encryptedStorage,
                                onNavigateChatPinSetup = {
                                    pinSetupReturnDestination = AppDestination.SETTINGS
                                    destination = AppDestination.CHAT_LOCK_SETUP
                                },
                                onNavigateOnboarding = { destination = AppDestination.ONBOARDING },
                                onNavigateDebugMenu = { destination = AppDestination.DEBUG_MENU }
                            )
                        }

                        AppDestination.REELS_HISTORY -> {
                            ReelsHistoryScreen(
                                reelHistory = reelHistory,
                                onBack = { destination = AppDestination.SETTINGS },
                                onOpenReel = { url ->
                                    destination = AppDestination.MAIN_WEBVIEW
                                    sessionManager.loadUrl(url)
                                }
                            )
                        }

                        AppDestination.FOLLOW_INSIGHTS -> {
                            FollowInsightsScreen(
                                settings = settings,
                                settingsRepository = settingsRepository,
                                repository = followTrackerRepository,
                                onBack = { destination = AppDestination.SETTINGS },
                                onOpenFollowList = { username, listType ->
                                    val url = FollowTrackerRepository.buildListUrl(username, listType)
                                    val key = FollowTrackerRepository.targetKeyFor(username, listType)
                                    extensionManager.resetFollowTrackerBuffer()
                                    followScanBuffer.clear()
                                    activeFollowScan = ActiveFollowScanState(
                                        targetKey = key,
                                        username = username,
                                        listType = listType,
                                        needsRefreshPrompt = false
                                    )
                                    destination = AppDestination.MAIN_WEBVIEW
                                    sessionManager.loadUrl(url)
                                },
                                onOpenReport = { report ->
                                    activeFollowDiffResult = report
                                    val changed = report.removedUsers + report.addedUsers + report.renamedUsers
                                    if (changed.isNotEmpty()) extensionManager.hydrateFollowAvatars(report.targetKey, report.checkedAt, changed)
                                },
                                onOpenReports = { reports ->
                                    activeFollowDiffResult = null
                                    activeCombinedFollowDiffResults = reports
                                    reports.forEach { report ->
                                        val changed = report.removedUsers + report.addedUsers + report.renamedUsers
                                        if (changed.isNotEmpty()) {
                                            extensionManager.hydrateFollowAvatars(report.targetKey, report.checkedAt, changed)
                                        }
                                    }
                                },
                                onWatchAdWithReward = { action ->
                                    if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {
                                        adRewardAction = action
                                        destination = AppDestination.ADSTERRA_REWARDED
                                    } else {
                                        scope.launch { action() }
                                    }
                                }
                            )
                        }

                        AppDestination.SCREEN_TIME -> {
                            ScreenTimeScreen(
                                screenTimeDao = database.screenTimeDao(),
                                dailyLimitMinutes = settings.dailyLimitMinutes,
                                onBack = { destination = AppDestination.SETTINGS },
                                reelHistory = reelHistory
                            )
                        }

                        AppDestination.APP_LOCK_SETUP -> {
                            AppLockSetupScreen(
                                encryptedStorage = encryptedStorage,
                                settingsRepository = settingsRepository,
                                onBack = {
                                    val returnDest = pinSetupReturnDestination ?: AppDestination.APP_LOCK_SETTINGS
                                    pinSetupReturnDestination = null
                                    pendingChatLockThreadId = null
                                    destination = returnDest
                                },
                                onSuccess = {
                                    val threadToLock = pendingChatLockThreadId
                                    if (threadToLock != null) {
                                        scope.launch {
                                            if (!settings.lockedChatIds.contains(threadToLock) && !settings.lockedChatUsernames.containsKey(threadToLock)) {
                                                val username = threadToUsernameMap[threadToLock]?.firstOrNull()
                                                    ?: settings.lockedChatUsernames[threadToLock]
                                                settingsRepository.toggleLockedChat(threadToLock, username)
                                                unlockedChatThreadIds = unlockedChatThreadIds - threadToLock
                                                extensionManager.notifyChatLocked(threadToLock)
                                            }
                                        }
                                    }
                                    val returnDest = pinSetupReturnDestination ?: AppDestination.APP_LOCK_SETTINGS
                                    pinSetupReturnDestination = null
                                    pendingChatLockThreadId = null
                                    destination = returnDest
                                }
                            )
                        }

                        AppDestination.APP_LOCK_SETTINGS -> {
                            AppLockSettingsPage(
                                repository = settingsRepository,
                                encryptedStorage = encryptedStorage,
                                onBack = { destination = AppDestination.SETTINGS },
                                onChangePin = {
                                    pinSetupReturnDestination = AppDestination.APP_LOCK_SETTINGS
                                    destination = AppDestination.APP_LOCK_SETUP
                                },
                                onChangeChatPin = {
                                    pinSetupReturnDestination = AppDestination.APP_LOCK_SETTINGS
                                    destination = AppDestination.CHAT_LOCK_SETUP
                                }
                            )
                        }

                        AppDestination.CHAT_LOCK_SETUP -> {
                            AppLockSetupScreen(
                                encryptedStorage = encryptedStorage,
                                settingsRepository = settingsRepository,
                                onBack = {
                                    val returnDest = pinSetupReturnDestination ?: AppDestination.APP_LOCK_SETTINGS
                                    pinSetupReturnDestination = null
                                    pendingChatLockThreadId = null
                                    destination = returnDest
                                },
                                onSuccess = {
                                    val threadToLock = pendingChatLockThreadId
                                    if (threadToLock != null) {
                                        scope.launch {
                                            if (!settings.lockedChatIds.contains(threadToLock) && !settings.lockedChatUsernames.containsKey(threadToLock)) {
                                                val username = threadToUsernameMap[threadToLock]?.firstOrNull()
                                                    ?: settings.lockedChatUsernames[threadToLock]
                                                settingsRepository.toggleLockedChat(threadToLock, username)
                                                unlockedChatThreadIds = unlockedChatThreadIds - threadToLock
                                                extensionManager.notifyChatLocked(threadToLock)
                                            }
                                        }
                                    }
                                    val returnDest = pinSetupReturnDestination ?: AppDestination.APP_LOCK_SETTINGS
                                    pinSetupReturnDestination = null
                                    pendingChatLockThreadId = null
                                    destination = returnDest
                                },
                                isChatPinSetup = true
                            )
                        }

                        AppDestination.DEBUG_MENU -> {
                            DebugMenuScreen(
                                repository = settingsRepository,
                                onBack = { destination = AppDestination.SETTINGS },
                                onSimulateUpdate = {
                                    if (com.ujwal.focusgram.BuildConfig.ENABLE_IN_APP_UPDATER) {
                                        activeUpdateInfo = UpdateCheckerService.getMockUpdateInfo()
                                        destination = AppDestination.MAIN_WEBVIEW
                                    }
                                },
                                onSimulateNotice = {
                                    activeRemoteNotice = RemoteNoticeService.getMockNotice()
                                },
                                isLimitsBypassed = isDebugDailyLimitBypassed && hasPassedCooldownGate,
                                onToggleLimitsBypass = {
                                    val willBypass = !(isDebugDailyLimitBypassed && hasPassedCooldownGate)
                                    isDebugDailyLimitBypassed = willBypass
                                    hasPassedCooldownGate = willBypass
                                    if (willBypass) {
                                        isSessionExhausted = false
                                    }
                                },
                                currentSessionDurationMinutes = sessionDurationMinutes,
                                currentSessionRemainingSeconds = sessionRemainingSeconds,
                                currentSessionElapsedSeconds = totalElapsedSeconds,
                                onAdjustSessionTime = { newDuration, newRemaining, newElapsed ->
                                    sessionDurationMinutes = newDuration
                                    sessionRemainingSeconds = newRemaining
                                    totalElapsedSeconds = newElapsed
                                    hasPassedSessionPicker = true
                                    isSessionExhausted = newRemaining <= 0
                                    scope.launch {
                                        settingsRepository.saveActiveSession(
                                            durationMinutes = newDuration,
                                            remainingSeconds = newRemaining,
                                            elapsedSeconds = newElapsed,
                                            reelsWatched = reelsWatchedSessionCount,
                                            reelCodes = reelHistory.getSessionCodes(),
                                            isActive = newRemaining > 0
                                        )
                                    }
                                    if (destination == AppDestination.MAIN_WEBVIEW && !isGateActive) {
                                        ScreenTimeService.startSession(context, isViewingReels, newElapsed, newDuration)
                                    } else {
                                        ScreenTimeService.pauseSession(context, newElapsed, newDuration)
                                    }
                                },
                                onTestGestureGuide = {
                                    scope.launch {
                                        settingsRepository.setHasSeenGestureGuide(false)
                                    }
                                    guideStep = com.ujwal.focusgram.feature.guide.GestureGuideStep.DOUBLE_TAP_REFRESH
                                    destination = AppDestination.MAIN_WEBVIEW
                                }
                            )
                        }

                        AppDestination.ADSTERRA_REWARDED -> {
                            if (!com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS || !settings.adRewardsEnabled) {
                                val wasReelsExtend = isReelsExtensionAdPending
                                isReelsExtensionAdPending = false
                                destination = if (isDailyLimitExhausted || isSessionExhausted || wasReelsExtend) AppDestination.MAIN_WEBVIEW else AppDestination.SETTINGS
                            } else {
                                RewardedAdHost(
                                    sessionType = when {
                                        adRewardAction != null -> "setting_toggle"
                                        isDailyLimitExhausted || isSessionExhausted || isReelsExtensionAdPending -> "session_extend"
                                        else -> "voluntary"
                                    },
                                    onRewardClaimed = {
                                        val pendingAction = adRewardAction
                                        adRewardAction = null
                                        if (pendingAction != null) {
                                            scope.launch {
                                                try {
                                                    pendingAction.invoke()
                                                } catch (e: Exception) {
                                                    Log.e("FocusGramApp", "Failed to apply rewarded setting action", e)
                                                } finally {
                                                    destination = AppDestination.SETTINGS
                                                }
                                            }
                                        } else if (isReelsExtensionAdPending) {
                                            isReelsExtensionAdPending = false
                                            reelsSessionExtensionsUsed += 1
                                            if (reelsSessionMode == "time") {
                                                val grantSec = ReelsSessionLimits.timeExtensionSeconds(sessionRemainingSeconds)
                                                if (grantSec > 0) {
                                                    reelsSessionRemainingSeconds += grantSec
                                                    reelsSessionLimitMinutes += (grantSec + 59) / 60
                                                    reelsSessionStatus = "active"
                                                }
                                            } else {
                                                val grantReels = ReelsSessionLimits.countExtensionReels(sessionRemainingSeconds)
                                                if (grantReels > 0) {
                                                    reelsSessionLimitCount += grantReels
                                                    reelsSessionStatus = "active"
                                                }
                                            }
                                            persistReelsSession(reelsSessionStatus)
                                            destination = AppDestination.MAIN_WEBVIEW
                                            if (reelsSessionStatus == "active") {
                                                sessionManager.navigateTo("https://www.instagram.com/reels/")
                                                extensionManager.go("reels")
                                            }
                                        } else if (isDailyLimitExhausted) {
                                            scope.launch { settingsRepository.extendDailyLimit5Minutes(today) }
                                            sessionRemainingSeconds += 5 * 60
                                            sessionDurationMinutes += 5
                                            isSessionExhausted = false
                                            destination = AppDestination.MAIN_WEBVIEW
                                        } else if (isSessionExhausted) {
                                            sessionExtensionsUsed += 1
                                            sessionRemainingSeconds += 3 * 60
                                            sessionDurationMinutes += 3
                                            isSessionExhausted = false
                                            destination = AppDestination.MAIN_WEBVIEW
                                        } else {
                                            destination = AppDestination.SETTINGS
                                        }
                                    },
                                    onCancel = {
                                        val wasReelsExtend = isReelsExtensionAdPending
                                        adRewardAction = null
                                        isReelsExtensionAdPending = false
                                        if (isDailyLimitExhausted || isSessionExhausted || wasReelsExtend) {
                                            destination = AppDestination.MAIN_WEBVIEW
                                        } else {
                                            destination = AppDestination.SETTINGS
                                        }
                                    }
                                )
                            }
                        }

                        AppDestination.ONBOARDING -> {
                            OnboardingScreen(
                                settings = settings,
                                settingsRepository = settingsRepository,
                                onComplete = { destination = AppDestination.SETTINGS }
                            )
                        }
                    }
                }
            }

            // Overlays rendered atop GeckoView so web assets continue loading in background.
            if (isGateActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isAppLight) Color(0xFFF2F2F7) else PureBlack)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                ) {
                    if (shouldShowLock) {
                        AppLockScreen(
                            encryptedStorage = encryptedStorage,
                            onUnlockSuccess = { isAppUnlocked = true },
                            isBiometricAllowed = settings.biometricEnabled
                        )
                    } else if (isDailyLimitExhausted && destination != AppDestination.ADSTERRA_REWARDED) {
                        val dailyAdsAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                        DailyLimitGateScreen(
                            dailyLimitMinutes = settings.dailyLimitMinutes,
                            todayMinutesUsed = (todayDailySeconds + 59) / 60,
                            extensionsRemaining = dailyExtensionsRemaining,
                            adRewardsEnabled = dailyAdsAvailable,
                            onExit = { activity?.finish() },
                            onWatchAdToExtend = {
                                if (dailyAdsAvailable && dailyExtensionsRemaining > 0) {
                                    destination = AppDestination.ADSTERRA_REWARDED
                                }
                            },
                            onDebugBypass = {
                                isDebugDailyLimitBypassed = true
                            }
                        )
                    } else if (isSessionExhausted && destination != AppDestination.ADSTERRA_REWARDED) {
                        val elapsedMins = max(sessionDurationMinutes, (totalElapsedSeconds + 59) / 60)
                        val sessionAdsAvailable = com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled
                        SessionExhaustedScreen(
                            elapsedMinutes = elapsedMins,
                            extensionsRemaining = sessionExtensionsRemaining,
                            adRewardsEnabled = sessionAdsAvailable,
                            onExit = {
                                isSessionExhausted = false
                                hasPassedSessionPicker = false
                                hasPassedCooldownGate = false
                                resetReelsSessionState()
                                reelHistory.resetSession()
                                scope.launch {
                                    settingsRepository.recordSessionEnd()
                                    settingsRepository.clearActiveSession()
                                }
                                activity?.finish()
                            },
                            onWatchAdToExtend = {
                                if (sessionAdsAvailable && sessionExtensionsRemaining > 0) {
                                    destination = AppDestination.ADSTERRA_REWARDED
                                }
                            },
                            onDebugBypass = {
                                isSessionExhausted = false
                                hasPassedSessionPicker = true
                            }
                        )
                    } else if (remainingCooldownSeconds > 0 && !hasPassedCooldownGate) {
                        CooldownGateScreen(
                            remainingSeconds = remainingCooldownSeconds,
                            onCooldownExpired = { hasPassedCooldownGate = true },
                            onExit = { activity?.finish() },
                            onDebugBypass = { hasPassedCooldownGate = true }
                        )
                    } else if (settings.showBreathGate && settings.breathGateSeconds > 0 && !hasPassedBreathGate) {
                        BreathGateScreen(
                            durationSeconds = settings.breathGateSeconds,
                            onFinish = { hasPassedBreathGate = true }
                        )
                    } else if (settings.effortFrictionEnabled && settings.wordChallengeCount > 0 && !hasPassedEffortFriction) {
                        EffortFrictionGate(
                            sessionType = "Instagram",
                            wordCount = settings.wordChallengeCount,
                            onProceed = { hasPassedEffortFriction = true },
                            onCancel = { activity?.finish() }
                        )
                    } else if (!hasPassedSessionPicker) {
                        AppSessionPicker(
                            onSessionSelected = { minutes ->
                                sessionDurationMinutes = minutes
                                sessionRemainingSeconds = minutes * 60
                                totalElapsedSeconds = 0
                                sessionExtensionsUsed = 0
                                isSessionExhausted = false
                                hasPassedSessionPicker = true
                                resetReelsSessionState()
                                reelHistory.resetSession()
                                scope.launch {
                                    settingsRepository.clearReelsSession()
                                    settingsRepository.saveActiveSession(
                                        durationMinutes = minutes,
                                        remainingSeconds = minutes * 60,
                                        elapsedSeconds = 0,
                                        reelsWatched = 0,
                                        reelCodes = emptySet(),
                                        isActive = true
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // Veil rendering background over DOM conversation content while awaiting biometric or PIN auth.
            if (destination == AppDestination.MAIN_WEBVIEW && !isGateActive && isChatLockActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isAppLight) Color(0xFFF2F2F7) else PureBlack)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                ) {
                    val activeThread = pendingUnlockChat?.threadId ?: currentThreadId
                    val lockedUsername = pendingUnlockChat?.username
                        ?: activeThread?.let { settings.lockedChatUsernames[it] }
                        ?: activeThread?.let { threadToUsernameMap[it]?.firstOrNull() }
                    val chatTitle = when {
                        settings.chatLockAll && activeThread == null -> "Direct Messages"
                        !lockedUsername.isNullOrBlank() -> "@$lockedUsername"
                        else -> "Locked Conversation"
                    }
                    ChatLockScreen(
                        encryptedStorage = encryptedStorage,
                        isBiometricAllowed = settings.chatBiometricEnabled,
                        title = chatTitle,
                        subtitle = "Enter 4-digit PIN to view conversation",
                        customVerifyPin = if (settings.useSeparateChatPin && encryptedStorage.hasChatPin()) {
                            { pin -> encryptedStorage.verifyChatPin(pin) }
                        } else null,
                        onSetupPin = {
                            pinSetupReturnDestination = AppDestination.MAIN_WEBVIEW
                            pendingChatLockThreadId = activeThread
                            destination = if (settings.useSeparateChatPin) AppDestination.CHAT_LOCK_SETUP else AppDestination.APP_LOCK_SETUP
                        },
                        onCancel = {
                            pendingUnlockChat = null
                            if (currentThreadId != null) {
                                unlockedChatThreadIds = unlockedChatThreadIds - currentThreadId
                            }
                            sessionManager.userScriptManager?.evaluate(sessionManager.session, """
                                if (typeof window.__fgRemovePrivacyVeil === 'function') {
                                    window.__fgRemovePrivacyVeil();
                                }
                            """)
                            if (settings.chatLockMode == "whole_dm" || settings.chatLockAll) {
                                sessionManager.navigateTo("https://www.instagram.com/")
                            } else {
                                sessionManager.loadUri("https://www.instagram.com/direct/inbox/")
                            }
                        },
                        onUnlockSuccess = {
                            val pending = pendingUnlockChat
                            if (pending != null) {
                                pendingUnlockChat = null
                                val unlockAllDm = settings.chatLockMode == "whole_dm" || settings.chatLockAll
                                if (unlockAllDm) {
                                    isDirectAllUnlocked = true
                                    extensionManager.notifyChatUnlocked("", isAll = true)
                                } else {
                                    unlockedChatThreadIds = unlockedChatThreadIds + pending.threadId
                                    extensionManager.notifyChatUnlocked(pending.threadId, isAll = false)
                                }

                                val cleanId = pending.threadId.lowercase().trim()
                                sessionManager.userScriptManager?.evaluate(sessionManager.session, """
                                    window.__fgUnlockedThreads = window.__fgUnlockedThreads || [];
                                    if (!window.__fgUnlockedThreads.includes('${if (unlockAllDm) "__all__" else cleanId}')) {
                                        window.__fgUnlockedThreads.push('${if (unlockAllDm) "__all__" else cleanId}');
                                    }
                                    if (typeof window.__fgRemovePrivacyVeil === 'function') {
                                        window.__fgRemovePrivacyVeil();
                                    }
                                    window.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', {
                                        detail: { unlockedThreads: window.__fgUnlockedThreads }
                                    }));
                                """)

                                val dest = pending.targetUrl ?: "https://www.instagram.com/direct/t/${pending.threadId}/"
                                val current = sessionManager.currentUrl.value
                                if (!current.contains(pending.threadId)) {
                                    sessionManager.navigateTo(dest)
                                }
                            } else if ((settings.chatLockMode == "whole_dm" || settings.chatLockAll) && currentThreadId == null) {
                                isDirectAllUnlocked = true
                                extensionManager.notifyChatUnlocked("", isAll = true)
                                sessionManager.userScriptManager?.evaluate(sessionManager.session, """
                                    window.__fgUnlockedThreads = window.__fgUnlockedThreads || [];
                                    if (!window.__fgUnlockedThreads.includes('__all__')) {
                                        window.__fgUnlockedThreads.push('__all__');
                                    }
                                    if (typeof window.__fgRemovePrivacyVeil === 'function') {
                                        window.__fgRemovePrivacyVeil();
                                    }
                                    window.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', {
                                        detail: { unlockedThreads: window.__fgUnlockedThreads }
                                    }));
                                """)
                            } else if (currentThreadId != null) {
                                val cleanId = currentThreadId.lowercase().trim()
                                unlockedChatThreadIds = unlockedChatThreadIds + currentThreadId
                                extensionManager.notifyChatUnlocked(currentThreadId, isAll = false)
                                sessionManager.userScriptManager?.evaluate(sessionManager.session, """
                                    window.__fgUnlockedThreads = window.__fgUnlockedThreads || [];
                                    if (!window.__fgUnlockedThreads.includes('$cleanId')) {
                                        window.__fgUnlockedThreads.push('$cleanId');
                                    }
                                    if (typeof window.__fgRemovePrivacyVeil === 'function') {
                                        window.__fgRemovePrivacyVeil();
                                    }
                                    window.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', {
                                        detail: { unlockedThreads: window.__fgUnlockedThreads }
                                    }));
                                """)
                            }
                        }
                    )
                }
            }

            if (isUserAuthenticated && !isAuthPage && !isGateActive && !isChatLockActive && (destination == AppDestination.MAIN_WEBVIEW || destination == AppDestination.SETTINGS)) {
                com.ujwal.focusgram.features.guide.GestureGuideOverlay(
                    currentStep = guideStep,
                    onStepAdvanced = { nextStep ->
                        guideStep = nextStep
                        if (nextStep == com.ujwal.focusgram.feature.guide.GestureGuideStep.IDLE) {
                            scope.launch { settingsRepository.setHasSeenGestureGuide(true) }
                        }
                    }
                )
            }
        }
    }

    if (activeRemoteNotice != null) {
        val notice = activeRemoteNotice!!
        AlertDialog(
            onDismissRequest = {
                remoteNoticeService.markShown(notice.id)
                activeRemoteNotice = null
            },
            containerColor = if (isAppLight) PureWhite else Color(0xEB1C1C1E),
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .border(
                    BorderStroke(
                        1.dp,
                        if (isAppLight)
                            Brush.verticalGradient(listOf(Color(0x20000000), Color(0x08000000)))
                        else
                            Brush.verticalGradient(listOf(Color(0x38FFFFFF), Color(0x10FFFFFF)))
                    ),
                    RoundedCornerShape(24.dp)
                ),
            title = {
                Text(
                    text = notice.header,
                    color = if (isAppLight) PureBlack else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = notice.body,
                    color = if (isAppLight) Color(0xFF3C3C43) else Color(0xFFC7C7CC),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        remoteNoticeService.markShown(notice.id)
                        activeRemoteNotice = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAppLight) PureBlack else Color.White,
                        contentColor = if (isAppLight) PureWhite else Color.Black
                    ),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(notice.buttonText.ifBlank { "OK" }, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

private fun postSessionExpiredNotification(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                android.util.Log.w("FocusGramApp", "POST_NOTIFICATIONS permission not granted; skipping notification.")
                return
            }
        }

        // Trigger haptic feedback directly so alert registers even when system notification sound is muted.
        HapticHelper.performSessionCompletionAlert(context)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "focusgram_session_alerts"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Focus Session Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when your focus session timer expires"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 200, 300)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("Focus Session Expired")
            .setContentText("Your scheduled time limit has finished. Take a breath and step away.")
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(1002, notification)
    } catch (e: Exception) {
        Log.e("FocusGramApp", "Failed to post session notification: ${e.message}", e)
    }
}

private fun isAuthUrl(url: String): Boolean = GeckoSessionManager.isAuthUrl(url)

private fun takePersistableReadPermissionBestEffort(context: Context, flags: Int, uri: Uri) {
    if ((flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) == 0) return
    try {
        context.contentResolver.takePersistableUriPermission(
            uri,
            flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    } catch (_: SecurityException) {
        // Some picker providers grant only temporary access; the upload handler stages files immediately.
    } catch (_: IllegalArgumentException) {
        // Ignore providers that do not expose persistable URI grants.
    }
}

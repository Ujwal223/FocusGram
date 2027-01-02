package com.ujwal.focusgram.pages.rewarded_ad

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Message
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ujwal.focusgram.core.ui.theme.PureBlack
import com.ujwal.focusgram.core.ui.theme.PureWhite
import kotlinx.coroutines.delay

private val ADSTERRA_INTERNAL_DOMAINS = listOf(
    "effectivecpmnetwork.com",
    "highperformanceformat.com",
    "effectivegatecpm.com",
    "profitableratecpm.com",
    "profitablecpmratenetwork.com",
    "profitableratecpmnetwork.com",
    "aqml.org",
    "afders.org",
    "bicea.org",
    "arwf.org",
    "cdn.show-sb.com",
    "api3.adsterratools.com",
    "adsterra.com"
)

private fun isAdsterraInternalDomain(url: String): Boolean {
    return ADSTERRA_INTERNAL_DOMAINS.any { url.contains(it, ignoreCase = true) }
}

internal const val REQUIRED_AD_CLICKS = 2
internal const val MIN_AD_STAY_MS = 4_000L
internal const val UNCLICKED_TIMER_HALT_SECONDS = 15

internal data class AdVisitOutcome(
    val newElapsedSeconds: Int,
    val newAdsClicked: Int,
    val returnedTooEarly: Boolean,
    val resetToSeconds: Int
)

/**
 * Resolves timer and click progress when returning to [AdsterraAdScreen] after tapping an ad.
 *
 * Returns earlier than [MIN_AD_STAY_MS] reject the click and reset the timer back to
 * [timerBeforeClick] (halted at [UNCLICKED_TIMER_HALT_SECONDS] when not all ads are clicked).
 * Stays of at least [MIN_AD_STAY_MS] keep the timer advancing during the ad view, halted at
 * [UNCLICKED_TIMER_HALT_SECONDS] until all [REQUIRED_AD_CLICKS] ads have been clicked.
 */
internal fun resolveAdVisitReturn(
    sessionType: String,
    timerBeforeClick: Int,
    currentAdsClicked: Int,
    stayDurationMs: Long,
    requiredSeconds: Int
): AdVisitOutcome {
    val requiresClicks = sessionType != "voluntary"
    val preClickCap = if (!requiresClicks || currentAdsClicked >= REQUIRED_AD_CLICKS) {
        requiredSeconds
    } else {
        UNCLICKED_TIMER_HALT_SECONDS.coerceAtMost(requiredSeconds)
    }
    val safeBeforeClick = timerBeforeClick.coerceIn(0, preClickCap)

    if (stayDurationMs < MIN_AD_STAY_MS) {
        return AdVisitOutcome(
            newElapsedSeconds = safeBeforeClick,
            newAdsClicked = currentAdsClicked,
            returnedTooEarly = true,
            resetToSeconds = safeBeforeClick
        )
    }

    val updatedClicks = if (requiresClicks) {
        (currentAdsClicked + 1).coerceAtMost(REQUIRED_AD_CLICKS)
    } else {
        currentAdsClicked + 1
    }
    val addedSeconds = (stayDurationMs / 1000L).toInt().coerceAtLeast(0)
    val postReturnCap = if (!requiresClicks || updatedClicks >= REQUIRED_AD_CLICKS) {
        requiredSeconds
    } else {
        UNCLICKED_TIMER_HALT_SECONDS.coerceAtMost(requiredSeconds)
    }
    val updatedElapsed = (safeBeforeClick + addedSeconds).coerceIn(0, postReturnCap)

    return AdVisitOutcome(
        newElapsedSeconds = updatedElapsed,
        newAdsClicked = updatedClicks,
        returnedTooEarly = false,
        resetToSeconds = updatedElapsed
    )
}

internal fun canAdvanceAdTimerTick(
    sessionType: String,
    adLoadStatus: String,
    elapsedSeconds: Int,
    requiredSeconds: Int,
    adsClicked: Int,
    hasPendingClick: Boolean,
    isEarlyReturnDialogVisible: Boolean
): Boolean {
    if (adLoadStatus != "loaded") return false
    if (elapsedSeconds >= requiredSeconds) return false
    if (hasPendingClick || isEarlyReturnDialogVisible) return false
    val requiresClicks = sessionType != "voluntary"
    if (requiresClicks && adsClicked < REQUIRED_AD_CLICKS) {
        return elapsedSeconds < UNCLICKED_TIMER_HALT_SECONDS.coerceAtMost(requiredSeconds)
    }
    return true
}

internal fun isAdRewardComplete(
    sessionType: String,
    adLoadStatus: String,
    elapsedSeconds: Int,
    requiredSeconds: Int,
    adsClicked: Int
): Boolean {
    if (adLoadStatus != "loaded") return false
    if (elapsedSeconds < requiredSeconds) return false
    val singleTimerOnly = sessionType == "voluntary"
    return singleTimerOnly || adsClicked >= REQUIRED_AD_CLICKS
}

private const val AD_HTML = """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0,user-scalable=no">
  <style>
    * { margin:0; padding:0; box-sizing:border-box; }
    html,body {
      width:100%;
      min-height:100%;
      background:#111111;
      display:flex;
      flex-direction:column;
      align-items:center;
      justify-content:center;
      gap:16px;
      padding:12px 0;
      overflow-x:hidden;
      overflow-y:auto;
    }
    .ad-card {
      width:320px;
      min-height:270px;
      background:#18181A;
      border:1px solid #2C2C2E;
      border-radius:12px;
      display:flex;
      flex-direction:column;
      align-items:center;
      justify-content:center;
      padding:8px 0;
      box-shadow: 0 4px 12px rgba(0,0,0,0.5);
    }
    .ad-title {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      font-size:11px;
      color:#8E8E93;
      text-transform:uppercase;
      letter-spacing:0.8px;
      margin-bottom:8px;
    }
    .ad-slot {
      width:300px;
      min-height:250px;
      display:flex;
      align-items:center;
      justify-content:center;
      background:#18181A;
      overflow:hidden;
    }
  </style>
</head>
<body>
  <div class="ad-card">
    <div class="ad-title">Sponsored Ad 1</div>
    <div class="ad-slot">
      <div id="container-e8a9b107824c939fb63d96c218c1336a"></div>
      <script async="async" data-cfasync="false" src="https://pl18364273.effectivecpmnetwork.com/e8a9b107824c939fb63d96c218c1336a/invoke.js" onload="window.__fgAdLoaded=(window.__fgAdLoaded||0)+1" onerror="window.__fgAdError=(window.__fgAdError||0)+1"></script>
    </div>
  </div>

  <div class="ad-card">
    <div class="ad-title">Sponsored Ad 2</div>
    <div class="ad-slot">
      <script type="text/javascript">
        atOptions = {
          'key' : '99233324430f9128f2b01c30b6eebc20',
          'format' : 'iframe',
          'height' : 250,
          'width' : 300,
          'params' : {}
        };
      </script>
      <script type="text/javascript" src="https://www.highperformanceformat.com/99233324430f9128f2b01c30b6eebc20/invoke.js" onload="window.__fgAdLoaded=(window.__fgAdLoaded||0)+1" onerror="window.__fgAdError=(window.__fgAdError||0)+1"></script>
    </div>
  </div>
</body>
</html>
"""

/**
 * Isolated WebView container for opt-in rewarded ad viewing.
 *
 * Runs inside standard Android system WebView completely decoupled from GeckoView
 * to preserve Content Engine blocking in Instagram browsing sessions.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdsterraAdScreen(
    sessionType: String = "Instagram",
    requiredSeconds: Int = 20,
    onRewardClaimed: () -> Unit,
    onCancel: () -> Unit
) {
    var timerCycle by rememberSaveable { mutableIntStateOf(0) }
    var initializedSessionType by rememberSaveable { mutableStateOf("") }
    var elapsedSeconds by rememberSaveable { mutableIntStateOf(0) }
    var adsClicked by rememberSaveable { mutableIntStateOf(0) }
    var pendingClickStartedAtMs by rememberSaveable { mutableLongStateOf(0L) }
    var timerBeforePendingClick by rememberSaveable { mutableIntStateOf(0) }
    var didPauseForAd by rememberSaveable { mutableStateOf(false) }
    var lastBrowserLaunchAtMs by rememberSaveable { mutableLongStateOf(0L) }
    var showEarlyReturnPopup by rememberSaveable { mutableStateOf(false) }
    var earlyReturnResetSeconds by rememberSaveable { mutableIntStateOf(0) }
    var adLoadStatus by remember { mutableStateOf("loading") } // "loading", "loaded", "blocked"
    var adRetryCount by rememberSaveable { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val isSettingToggle = sessionType == "setting_toggle"
    val isVoluntarySupport = sessionType == "voluntary"
    val isEffortFriction = sessionType == "effort_friction"
    val requiresAdClicks = !isVoluntarySupport

    val timerDone = elapsedSeconds >= requiredSeconds
    val allAdsClicked = adsClicked >= REQUIRED_AD_CLICKS
    val isHaltedAtLimit = requiresAdClicks &&
        adLoadStatus == "loaded" &&
        !allAdsClicked &&
        elapsedSeconds >= UNCLICKED_TIMER_HALT_SECONDS.coerceAtMost(requiredSeconds)
    val isComplete = isAdRewardComplete(
        sessionType = sessionType,
        adLoadStatus = adLoadStatus,
        elapsedSeconds = elapsedSeconds,
        requiredSeconds = requiredSeconds,
        adsClicked = adsClicked
    )

    BackHandler(enabled = showEarlyReturnPopup) {
        showEarlyReturnPopup = false
    }

    // Tear down the WebView on exit so ad scripts cannot keep polling in the background.
    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    // Ensure clean countdown and state when entering a fresh rewarded session
    LaunchedEffect(sessionType) {
        if (initializedSessionType != sessionType) {
            initializedSessionType = sessionType
            elapsedSeconds = 0
            adsClicked = 0
            pendingClickStartedAtMs = 0L
            timerBeforePendingClick = 0
            didPauseForAd = false
            lastBrowserLaunchAtMs = 0L
            showEarlyReturnPopup = false
            earlyReturnResetSeconds = 0
            adLoadStatus = "loading"
            adRetryCount = 0
            timerCycle++
        }
    }

    // Verify stay duration when returning from an external ad browser tab
    DisposableEffect(lifecycleOwner, sessionType, requiredSeconds) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (pendingClickStartedAtMs > 0L) {
                        didPauseForAd = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (pendingClickStartedAtMs > 0L && didPauseForAd) {
                        val stayMs = (SystemClock.elapsedRealtime() - pendingClickStartedAtMs).coerceAtLeast(0L)
                        val outcome = resolveAdVisitReturn(
                            sessionType = sessionType,
                            timerBeforeClick = timerBeforePendingClick,
                            currentAdsClicked = adsClicked,
                            stayDurationMs = stayMs,
                            requiredSeconds = requiredSeconds
                        )
                        elapsedSeconds = outcome.newElapsedSeconds
                        adsClicked = outcome.newAdsClicked
                        if (outcome.returnedTooEarly) {
                            earlyReturnResetSeconds = outcome.resetToSeconds
                            showEarlyReturnPopup = true
                        }
                        pendingClickStartedAtMs = 0L
                        didPauseForAd = false
                    } else if (pendingClickStartedAtMs > 0L && !didPauseForAd) {
                        pendingClickStartedAtMs = 0L
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Probe the WebView DOM for rendered ad creatives; only advance countdown while ads are actually loaded.
    LaunchedEffect(timerCycle) {
        var loadingWaitSeconds = 0
        while (elapsedSeconds < requiredSeconds) {
            val webView = webViewRef
            if (webView != null && adLoadStatus != "loaded") {
                val js = """
                    (function(){
                        var c = document.getElementById('container-e8a9b107824c939fb63d96c218c1336a');
                        var hasDom1 = !!(c && c.children && c.children.length > 0 && c.offsetHeight > 20);
                        var slots = document.querySelectorAll('.ad-slot iframe, .ad-slot img, .ad-slot a, .ad-slot ins');
                        var hasCreative = false;
                        for (var i = 0; i < slots.length; i++) {
                            var r = slots[i].getBoundingClientRect();
                            if (r.width > 10 && r.height > 10) { hasCreative = true; break; }
                        }
                        if (hasDom1 || hasCreative) return 'loaded';
                        if ((window.__fgAdError || 0) >= 2) return 'blocked';
                        return 'loading';
                    })();
                """.trimIndent()
                webView.evaluateJavascript(js) { raw ->
                    val status = raw?.trim('"') ?: "loading"
                    if (status == "loaded") {
                        adLoadStatus = "loaded"
                    } else if (status == "blocked" || loadingWaitSeconds >= 7) {
                        if (adRetryCount == 0) {
                            adRetryCount = 1
                            loadingWaitSeconds = 0
                            adLoadStatus = "loading"
                            webView.loadDataWithBaseURL("https://effectivecpmnetwork.com", AD_HTML, "text/html", "UTF-8", null)
                        } else {
                            adLoadStatus = "blocked"
                        }
                    }
                }
            }
            delay(1000L)
            if (canAdvanceAdTimerTick(
                    sessionType = sessionType,
                    adLoadStatus = adLoadStatus,
                    elapsedSeconds = elapsedSeconds,
                    requiredSeconds = requiredSeconds,
                    adsClicked = adsClicked,
                    hasPendingClick = pendingClickStartedAtMs > 0L,
                    isEarlyReturnDialogVisible = showEarlyReturnPopup
                )
            ) {
                elapsedSeconds++
            } else if (adLoadStatus == "loading") {
                loadingWaitSeconds++
                if (loadingWaitSeconds >= 8) {
                    if (adRetryCount == 0) {
                        adRetryCount = 1
                        loadingWaitSeconds = 0
                        webViewRef?.loadDataWithBaseURL("https://effectivecpmnetwork.com", AD_HTML, "text/html", "UTF-8", null)
                    } else {
                        adLoadStatus = "blocked"
                    }
                }
            }
        }
    }

    val statusText = when {
        adLoadStatus == "blocked" -> "Ads blocked or failed to load. Disable Ad Blocker / Private DNS and tap Reload."
        adLoadStatus == "loading" -> "Loading sponsored ads..."
        isComplete -> when {
            isVoluntarySupport -> "Thank you for supporting FocusGram! Your contribution keeps this project free."
            isSettingToggle -> "Ads verified! Tap below to apply your setting."
            isEffortFriction -> "Ads verified! Tap below to proceed to Instagram."
            else -> "Reward Unlocked! Tap below to extend session by 5 minutes."
        }
        isVoluntarySupport -> "Viewing ad (${requiredSeconds - elapsedSeconds}s remaining)..."
        isHaltedAtLimit -> "Timer paused at ${UNCLICKED_TIMER_HALT_SECONDS}s — tap both ads & stay 4s on each ($adsClicked/$REQUIRED_AD_CLICKS)"
        allAdsClicked -> "Both ads clicked! Completing timer (${requiredSeconds - elapsedSeconds}s left)..."
        else -> "Tap BOTH ads below & stay 4s on each ($adsClicked/$REQUIRED_AD_CLICKS clicked)"
    }

    val isDark = isSystemInDarkTheme()
    val bgColor = if (isDark) PureBlack else PureWhite
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA)
    val cardBorder = if (isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6)
    val textPrimary = if (isDark) Color.White else PureBlack
    val amberWarning = Color(0xFFF59E0B)
    val statusBoxBg = if (isHaltedAtLimit) {
        amberWarning.copy(alpha = if (isDark) 0.14f else 0.12f)
    } else {
        if (isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    }
    val statusBoxBorder = if (isHaltedAtLimit) {
        amberWarning.copy(alpha = if (isDark) 0.55f else 0.65f)
    } else {
        if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    }
    val statusTextColor = when {
        isComplete -> textPrimary
        isHaltedAtLimit -> if (isDark) Color(0xFFFBBF24) else Color(0xFF92400E)
        else -> Color(0xFF8E8E93)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = bgColor
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(cardBg)
                        .border(0.5.dp, cardBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isVoluntarySupport -> "Support FocusGram"
                            isSettingToggle -> "Unlock Setting"
                            isEffortFriction -> "Focus Bypass"
                            else -> "Extend Session"
                        },
                        color = textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            isVoluntarySupport -> "Voluntary Contribution"
                            isSettingToggle -> "Sponsored Verification"
                            isEffortFriction -> "Sponsored Access"
                            else -> "Sponsored Reward"
                        },
                        color = Color(0xFF8E8E93),
                        fontSize = 12.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .border(0.5.dp, cardBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "${elapsedSeconds.coerceAtMost(requiredSeconds)}s / ${requiredSeconds}s",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isComplete) textPrimary else Color(0xFF8E8E93)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (elapsedSeconds.toFloat() / requiredSeconds).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = if (isDark) Color.White else PureBlack,
                trackColor = cardBorder
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(statusBoxBg)
                .border(0.5.dp, statusBoxBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = statusTextColor,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(0.5.dp, cardBorder, RoundedCornerShape(12.dp))
                    .background(if (isDark) Color(0xFF111111) else Color(0xFFFAFAFA))
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                allowContentAccess = false
                                allowFileAccess = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                // Adsterra network requires mixed content for third-party creative syndication;
                                // isolated by allowContentAccess = false and allowFileAccess = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                mediaPlaybackRequiresUserGesture = false
                                cacheMode = WebSettings.LOAD_DEFAULT
                                javaScriptCanOpenWindowsAutomatically = true
                                setSupportMultipleWindows(true)
                                val defaultUa = userAgentString
                                if (defaultUa.contains("; wv")) {
                                    userAgentString = defaultUa.replace("; wv", "")
                                }
                            }
                            setBackgroundColor(if (isDark) 0xFF111111.toInt() else 0xFFFAFAFA.toInt())

                            fun handleAdClick(url: String): Boolean {
                                val clean = url.trim()
                                if (clean.isNotBlank() && !isAdsterraInternalDomain(clean) && !clean.startsWith("about:") && !clean.startsWith("data:")) {
                                    val parsedUri = try { Uri.parse(clean) } catch (_: Exception) { null }
                                    val scheme = parsedUri?.scheme?.lowercase() ?: ""
                                    if (scheme == "http" || scheme == "https") {
                                        val nowRealtime = SystemClock.elapsedRealtime()
                                        // Ignore redirect/duplicate callbacks from the same tap once browser launch starts
                                        if (pendingClickStartedAtMs > 0L || (nowRealtime - lastBrowserLaunchAtMs) < 1200L) {
                                            return true
                                        }
                                        val shouldTrackStay = requiresAdClicks &&
                                            adLoadStatus == "loaded" &&
                                            adsClicked < REQUIRED_AD_CLICKS
                                        if (shouldTrackStay) {
                                            timerBeforePendingClick = elapsedSeconds.coerceAtMost(
                                                UNCLICKED_TIMER_HALT_SECONDS.coerceAtMost(requiredSeconds)
                                            )
                                            pendingClickStartedAtMs = nowRealtime
                                            didPauseForAd = false
                                            showEarlyReturnPopup = false
                                        }
                                        lastBrowserLaunchAtMs = nowRealtime
                                        try {
                                            val browserIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                addCategory(Intent.CATEGORY_BROWSABLE)
                                            }
                                            ctx.startActivity(browserIntent)
                                        } catch (_: Exception) {
                                            pendingClickStartedAtMs = 0L
                                            didPauseForAd = false
                                        }
                                        return true
                                    }
                                }
                                return false
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url?.toString() ?: ""
                                    return handleAdClick(url)
                                }

                                @Deprecated("Deprecated in Java")
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    url: String?
                                ): Boolean {
                                    return handleAdClick(url ?: "")
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport
                                    val tempWebView = WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.allowContentAccess = false
                                        settings.allowFileAccess = false
                                        settings.setSupportMultipleWindows(true)
                                        webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val url = request?.url?.toString() ?: ""
                                                val handled = handleAdClick(url)
                                                if (handled) {
                                                    view?.stopLoading()
                                                    view?.destroy()
                                                }
                                                return handled
                                            }

                                            @Deprecated("Deprecated in Java")
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                url: String?
                                            ): Boolean {
                                                val handled = handleAdClick(url ?: "")
                                                if (handled) {
                                                    view?.stopLoading()
                                                    view?.destroy()
                                                }
                                                return handled
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                                super.onPageStarted(view, url, favicon)
                                                val u = url ?: ""
                                                if (u.isNotBlank() && !u.startsWith("about:") && !u.startsWith("data:")) {
                                                    if (!isAdsterraInternalDomain(u)) {
                                                        if (handleAdClick(u)) {
                                                            view?.stopLoading()
                                                            view?.destroy()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    transport?.webView = tempWebView
                                    resultMsg?.sendToTarget()
                                    return true
                                }
                            }

                            loadDataWithBaseURL("https://effectivecpmnetwork.com", AD_HTML, "text/html", "UTF-8", null)
                            webViewRef = this
                        }
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        elapsedSeconds = 0
                        adsClicked = 0
                        onRewardClaimed()
                    },
                    enabled = isComplete,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDark) Color.White else PureBlack,
                        contentColor = if (isDark) Color.Black else PureWhite,
                        disabledContainerColor = if (isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA),
                        disabledContentColor = if (isDark) Color(0xFF636366) else Color(0xFF8E8E93)
                    )
                ) {
                    Icon(
                        imageVector = if (isComplete) Icons.Default.CheckCircle else Icons.Default.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val buttonLabel = when {
                        adLoadStatus == "blocked" -> "Ads Blocked — Disable AdBlock & Reload"
                        adLoadStatus == "loading" -> "Loading Sponsored Ads..."
                        !isComplete && isVoluntarySupport -> "Viewing Ad (${(requiredSeconds - elapsedSeconds).coerceAtLeast(0)}s)"
                        !isComplete && isHaltedAtLimit -> "Click Both Ads ($adsClicked/$REQUIRED_AD_CLICKS) to Continue"
                        !isComplete && !allAdsClicked -> "Click Both Ads ($adsClicked/$REQUIRED_AD_CLICKS · ${(requiredSeconds - elapsedSeconds).coerceAtLeast(0)}s)"
                        !isComplete -> "Completing Timer (${(requiredSeconds - elapsedSeconds).coerceAtLeast(0)}s)"
                        isVoluntarySupport -> "Done (Return to Settings)"
                        isSettingToggle -> "Continue & Apply Setting"
                        isEffortFriction -> "Continue to Instagram"
                        else -> "Continue & Extend Session (+5 min)"
                    }
                    Text(
                        text = buttonLabel,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                if (adLoadStatus == "blocked") {
                    Button(
                        onClick = {
                            timerCycle++
                            elapsedSeconds = 0
                            adsClicked = 0
                            pendingClickStartedAtMs = 0L
                            didPauseForAd = false
                            showEarlyReturnPopup = false
                            adLoadStatus = "loading"
                            adRetryCount = 0
                            webViewRef?.loadDataWithBaseURL("https://effectivecpmnetwork.com", AD_HTML, "text/html", "UTF-8", null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cardBg,
                            contentColor = textPrimary
                        ),
                        border = BorderStroke(1.dp, cardBorder)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reload Ads & Retry",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

            AnimatedVisibility(
                visible = showEarlyReturnPopup,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (isDark) 0.62f else 0.42f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(0.5.dp, cardBorder, RoundedCornerShape(22.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(amberWarning.copy(alpha = if (isDark) 0.16f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "You Returned Too Early",
                            color = textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Please stay on the ad page for at least 4 seconds before returning. Your timer was reset to ${earlyReturnResetSeconds}s.",
                            color = Color(0xFF8E8E93),
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = { showEarlyReturnPopup = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(23.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = textPrimary,
                                contentColor = bgColor
                            )
                        ) {
                            Text(
                                text = "Got It",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

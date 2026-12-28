package com.ujwal.focusgram.pages.rewarded_ad

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
    var elapsedSeconds by rememberSaveable { mutableIntStateOf(0) }
    var adsClicked by rememberSaveable { mutableIntStateOf(0) }
    var lastClickedUrl by rememberSaveable { mutableStateOf("") }
    var lastClickTime by rememberSaveable { mutableLongStateOf(0L) }
    var adLoadStatus by remember { mutableStateOf("loading") } // "loading", "loaded", "blocked"
    var adRetryCount by rememberSaveable { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val isSettingToggle = sessionType == "setting_toggle"
    val isVoluntarySupport = sessionType == "voluntary"
    val isEffortFriction = sessionType == "effort_friction"

    val adLoaded = adLoadStatus == "loaded"
    val timerDone = elapsedSeconds >= requiredSeconds
    val bothClicked = adsClicked >= 2
    val isComplete = if (isVoluntarySupport) (adLoaded && timerDone) else (adLoaded && timerDone && bothClicked)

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

    // Ensure clean countdown and state when entering a setting toggle, voluntary support, or friction session
    LaunchedEffect(sessionType) {
        if (isSettingToggle || isVoluntarySupport || isEffortFriction) {
            elapsedSeconds = 0
            adsClicked = 0
            adLoadStatus = "loading"
            adRetryCount = 0
            timerCycle++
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
            if (adLoadStatus == "loaded") {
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
        bothClicked -> "Both ads clicked! Waiting for countdown (${requiredSeconds - elapsedSeconds}s)..."
        timerDone -> "Timer completed. Please tap both ads ($adsClicked/2) to continue."
        else -> "Tap BOTH ads below to unlock ($adsClicked/2 clicked)"
    }

    val isDark = isSystemInDarkTheme()
    val bgColor = if (isDark) PureBlack else PureWhite
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFE5E5EA)
    val cardBorder = if (isDark) Color(0xFF2C2C2E) else Color(0xFFD1D1D6)
    val textPrimary = if (isDark) Color.White else PureBlack
    val statusBoxBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val statusBoxBorder = if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = bgColor
    ) {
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
                    color = if (isComplete) textPrimary else Color(0xFF8E8E93),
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
                                        val now = System.currentTimeMillis()
                                        if (clean != lastClickedUrl || now - lastClickTime > 1500L) {
                                            lastClickedUrl = clean
                                            lastClickTime = now
                                            if (adsClicked < 2) {
                                                adsClicked++
                                            }
                                        }
                                        try {
                                            val browserIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                addCategory(Intent.CATEGORY_BROWSABLE)
                                            }
                                            ctx.startActivity(browserIntent)
                                        } catch (_: Exception) {}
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
                        !isComplete -> if (isVoluntarySupport) {
                            "Viewing Ad (${(requiredSeconds - elapsedSeconds).coerceAtLeast(0)}s)"
                        } else {
                            "Complete Ad Actions to Unlock"
                        }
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

                if (adLoadStatus == "blocked" || (!isComplete && timerDone && !bothClicked)) {
                    Button(
                        onClick = {
                            timerCycle++
                            elapsedSeconds = 0
                            adsClicked = 0
                            lastClickedUrl = ""
                            lastClickTime = 0L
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
                        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorder)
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
    }
}

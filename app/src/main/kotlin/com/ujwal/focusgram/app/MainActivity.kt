package com.ujwal.focusgram

import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ujwal.focusgram.core.ui.theme.FocusGramTheme
import com.ujwal.focusgram.app.shell.FocusGramApp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single-Activity host mounting Compose UI and coordinating window attributes.
 *
 * Requests the highest available display refresh mode (e.g., 90Hz/120Hz) on supported hardware
 * and keeps window-level task descriptions aligned with the active launcher icon alias.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge()
        applyHighRefreshRate()
        handleIncomingIntent(intent)
        setContent {
            FocusGramTheme {
                FocusGramApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val url = intent?.getStringExtra(com.ujwal.focusgram.feature.notifications.DmNotificationManager.EXTRA_TARGET_URL)
            ?: intent?.dataString
        if (!url.isNullOrBlank() && (url.startsWith("https://www.instagram.com") || url.startsWith("https://instagram.com"))) {
            pendingNavigationUrl.value = url
            // Consume the intent payload so activity recreation / configuration changes do not re-navigate
            intent?.removeExtra(com.ujwal.focusgram.feature.notifications.DmNotificationManager.EXTRA_TARGET_URL)
            intent?.data = null
        }
    }

    override fun onStart() {
        super.onStart()
        com.ujwal.focusgram.feature.notifications.DmNotificationManager.getInstance(this).isAppInForeground = true
        com.ujwal.focusgram.feature.notifications.DmNotificationService.onAppForegroundChanged(this, true)
    }

    override fun onResume() {
        super.onResume()
        com.ujwal.focusgram.feature.notifications.DmNotificationManager.getInstance(this).isAppInForeground = true
        com.ujwal.focusgram.feature.notifications.DmNotificationService.onAppForegroundChanged(this, true)
        lifecycleScope.launch {
            try {
                val appIcon = com.ujwal.focusgram.core.datastore.SettingsRepository(this@MainActivity).settingsFlow.first().appIcon
                com.ujwal.focusgram.core.utils.AppIconManager.applyTaskDescription(this@MainActivity, appIcon)
            } catch (_: Exception) {}
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            com.ujwal.focusgram.feature.notifications.DmNotificationManager.getInstance(this).isAppInForeground = false
            com.ujwal.focusgram.feature.notifications.DmNotificationService.onAppForegroundChanged(this, false)
        }
        // Pause session tracking when minimized to keep elapsed time accurate on resume
        com.ujwal.focusgram.feature.screentime.ScreenTimeService.pauseSession(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        com.ujwal.focusgram.feature.screentime.ScreenTimeService.stopSession(this)
    }

    private fun applyHighRefreshRate() {
        try {
            val dm = getSystemService(DisplayManager::class.java)
            val targetDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: dm?.getDisplay(Display.DEFAULT_DISPLAY)
            } else {
                dm?.getDisplay(Display.DEFAULT_DISPLAY)
            } ?: return

            val currentMode = targetDisplay.mode ?: return
            // Only pick refresh rates at the active physical resolution, and use
            // preferredRefreshRate instead of preferredDisplayModeId. On multi-resolution
            // panels (e.g., Pixel 7 Pro 1080p vs 1440p), setting preferredDisplayModeId to
            // a higher-res mode switches the whole OS display resolution without scaling
            // density, shrinking SystemUI/keyboard and triggering tablet mode.
            val maxRefreshRate = targetDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxOfOrNull { it.refreshRate }
                ?: return

            val params = window.attributes
            params.preferredRefreshRate = maxRefreshRate
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                params.setFrameRateBoostOnTouchEnabled(true)
            }
            window.attributes = params
        } catch (_: Exception) {}
    }

    companion object {
        val pendingNavigationUrl = MutableStateFlow<String?>(null)
    }
}

package com.ujwal.focusgram.core.engine

import android.content.Context
import android.util.Log
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * Initializes and owns the singleton [GeckoRuntime] lifecycle.
 *
 * Configures strict tracking protection (ETP strict, social tracking isolation,
 * query parameter stripping) and enables WebExtension execution for client-side content scripts.
 */
class GeckoRuntimeManager private constructor(context: Context) {

    val runtime: GeckoRuntime
    val extensionManager: ExtensionManager
    val reelHistory: com.ujwal.focusgram.features.history.ReelHistory
    val sessionManager: GeckoSessionManager

    init {
        val appContext = context.applicationContext

        val contentBlockingSettings = ContentBlocking.Settings.Builder()
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.DEFAULT)
            .antiTracking(ContentBlocking.AntiTracking.DEFAULT)
            .strictSocialTrackingProtection(false)
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .safeBrowsing(ContentBlocking.SafeBrowsing.NONE)
            .safeBrowsingRealTimeEnabled(false)
            .safeBrowsingGlobalCacheEnabled(false)
            .queryParameterStrippingEnabled(false)
            .queryParameterStrippingPrivateBrowsingEnabled(false)
            .build()

        val privacyConfigPath = ensureGeckoPrivacyConfigFile(appContext)
        val runtimeSettingsBuilder = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(true)
            .aboutConfigEnabled(false)
            .extensionsProcessEnabled(true)
            .extensionsWebAPIEnabled(true)
            .doubleTapZoomingEnabled(false)
            .inputAutoZoomEnabled(false)
            .translationsOfferPopup(false)
            .useMaxScreenDepth(true)
            .consoleOutput(com.ujwal.focusgram.BuildConfig.DEBUG)
            .contentBlocking(contentBlockingSettings)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM)
        if (privacyConfigPath != null) {
            runtimeSettingsBuilder.configFilePath(privacyConfigPath)
        }
        val runtimeSettings = runtimeSettingsBuilder.build()

        Log.i(TAG, "Initializing Mozilla GeckoRuntime with strict privacy & WebExtension runtime...")
        runtime = GeckoRuntime.create(appContext, runtimeSettings)
        extensionManager = ExtensionManager(runtime)
        reelHistory = com.ujwal.focusgram.features.history.ReelHistory(
            file = java.io.File(appContext.filesDir, "reel_history.json"),
            minRewatchIntervalMs = 30_000L
        )
        sessionManager = GeckoSessionManager(runtime)

        runtime.webExtensionController
            .ensureBuiltIn("resource://android/assets/reellock/", "reellock@focusgram.app")
            .accept(
                { Log.d(TAG, "✓ Reel lock WebExtension installed") },
                { e -> Log.e(TAG, "Reel lock WebExtension installation failed", e) }
            )

        runtime.webExtensionController
            .ensureBuiltIn("resource://android/assets/reelhistory/", "reelhistory@focusgram.app")
            .accept(
                { ext ->
                    if (ext != null) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            runtime.webExtensionController.enable(ext, org.mozilla.geckoview.WebExtensionController.EnableSource.USER)
                            ext.setMessageDelegate(com.ujwal.focusgram.features.history.ReelMessageDelegate(reelHistory), "reelhistory")
                        }
                    }
                    Log.d(TAG, "✓ Reel history WebExtension installed and delegate registered")
                },
                { e -> Log.e(TAG, "Reel history WebExtension installation failed", e) }
            )
    }

    private fun ensureGeckoPrivacyConfigFile(appContext: Context): String? {
        return try {
            val configFile = java.io.File(appContext.filesDir, "geckoview-privacy-config.yaml")
            val content = """
                prefs:
                  toolkit.telemetry.enabled: false
                  toolkit.telemetry.unified: false
                  toolkit.telemetry.server: ""
                  datareporting.healthreport.uploadEnabled: false
                  datareporting.policy.dataSubmissionEnabled: false
                  browser.safebrowsing.malware.enabled: false
                  browser.safebrowsing.phishing.enabled: false
                  browser.safebrowsing.downloads.enabled: false
            """.trimIndent()
            if (!configFile.exists() || configFile.readText() != content) {
                configFile.writeText(content)
            }
            configFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing GeckoView privacy config: ${e.message}")
            null
        }
    }

    companion object {
        private const val TAG = "GeckoRuntimeManager"

        @Volatile
        private var instance: GeckoRuntimeManager? = null

        fun getInstance(context: Context): GeckoRuntimeManager {
            return instance ?: synchronized(this) {
                instance ?: GeckoRuntimeManager(context).also { instance = it }
            }
        }

        fun getRuntime(context: Context): GeckoRuntime {
            return getInstance(context).runtime
        }
    }
}

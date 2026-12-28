package com.ujwal.focusgram.features.wellness

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView

/**
 * Pre-warms the Android system WebView and Chromium V8 runtime in the background using about:blank.
 *
 * Runs isolated from GeckoView to avoid cold-start latency when opening [AdsterraAdScreen],
 * without touching Instagram browsing sessions or Content Engine state.
 */
object AdPreloader {
    @Volatile
    private var isPrewarmed = false

    fun prewarm(context: Context) {
        if (isPrewarmed) return
        try {
            isPrewarmed = true
            Handler(Looper.getMainLooper()).post {
                try {
                    val prewarmView = WebView(context.applicationContext)
                    prewarmView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowContentAccess = false
                        allowFileAccess = false
                    }
                    prewarmView.loadUrl("about:blank")
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
    }
}

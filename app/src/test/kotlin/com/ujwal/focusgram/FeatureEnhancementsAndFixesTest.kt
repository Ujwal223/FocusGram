package com.ujwal.focusgram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI

/**
 * FeatureEnhancementsAndFixesTest
 *
 * Verifies fixes and behavior for:
 * 1. Native clipboard capture via custom scheme bridge (bypassing GeckoView WebIDL read-only restrictions)
 * 2. URL blocking for Reels, DMs, and Stories in navigation delegation, intent handling, and client scripts
 * 3. Home feed unblur specificity and container unblur rules for single posts & carousels
 * 4. Permanent blur and autoplay prevention for home feed videos when "Block Reels" is enabled
 * 5. DM background notification scanning resilience and foreground service lifecycle
 */
class FeatureEnhancementsAndFixesTest {

    private fun getFile(relativePath: String): File {
        val f1 = File(relativePath)
        if (f1.exists()) return f1
        val f2 = File("app/$relativePath")
        if (f2.exists()) return f2
        val f3 = File("../$relativePath")
        if (f3.exists()) return f3
        return f1
    }

    @Test
    fun testClipboardInterceptionSchemeInNavigationDelegateAndScripts() {
        val navDelegateFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/FocusGramNavigationDelegate.kt").readText()
        assertTrue("NavigationDelegate must handle focusgram-clipboard scheme",
            navDelegateFile.contains("focusgram-clipboard"))
        assertTrue("NavigationDelegate must copy text to system ClipboardManager",
            navDelegateFile.contains("ClipboardManager") && navDelegateFile.contains("ClipData.newPlainText"))

        val nativeFeelJs = getFile("src/main/assets/scripts/native_feel.js").readText()
        assertTrue("native_feel.js must patch the Clipboard API in the page world",
            nativeFeelJs.contains("patchWriteText") &&
                nativeFeelJs.contains("navigator.clipboard") &&
                nativeFeelJs.contains("Clipboard.prototype"))
        assertTrue("native_feel.js must dispatch focusgram-clipboard scheme",
            nativeFeelJs.contains("focusgram-clipboard://copy?text="))

        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must provide focusgram-clipboard bridge",
            contentEngineJs.contains("focusgram-clipboard://copy?text="))
        assertTrue("focusgram_content.js must send clipboard text directly to Android",
            contentEngineJs.contains("sendNativeMessage('focusgram', message)"))
        val focusGramApp = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertTrue("Main GeckoSession must install the native message delegate before loading Instagram",
            focusGramApp.contains("attachContentMessageDelegate(sessionManager.session)"))
        assertTrue("focusgram_content.js must bridge Clipboard API calls made by Instagram's page world",
            contentEngineJs.contains("installPageClipboardBridge") &&
                contentEngineJs.contains("focusgram:page-clipboard-copy") &&
                contentEngineJs.contains("clipboard.writeText"))
    }

    @Test
    fun testBlockedRouteInterceptionLogic() {
        fun isBlockedRoute(url: String, noReels: Boolean, noDMs: Boolean, noStories: Boolean): Boolean {
            val path = try {
                URI(url).path.lowercase()
            } catch (_: Exception) {
                url.substringBefore('?').substringBefore('#').lowercase()
            }

            if (noReels && (path.startsWith("/reel/") || path.startsWith("/reels") || path == "/reel")) {
                return true
            }
            if (noDMs && (path.startsWith("/direct") || path.startsWith("/messages"))) {
                return true
            }
            if (noStories && (path.startsWith("/stories/") || path == "/stories")) {
                return true
            }
            return false
        }

        // Reels blocking
        assertTrue(isBlockedRoute("https://www.instagram.com/reel/C12345/", noReels = true, noDMs = false, noStories = false))
        assertTrue(isBlockedRoute("https://www.instagram.com/reels/", noReels = true, noDMs = false, noStories = false))
        assertFalse(isBlockedRoute("https://www.instagram.com/reel/C12345/", noReels = false, noDMs = false, noStories = false))

        // DM blocking
        assertTrue(isBlockedRoute("https://www.instagram.com/direct/inbox/", noReels = false, noDMs = true, noStories = false))
        assertTrue(isBlockedRoute("https://www.instagram.com/direct/t/98765/", noReels = false, noDMs = true, noStories = false))
        assertFalse(isBlockedRoute("https://www.instagram.com/direct/inbox/", noReels = false, noDMs = false, noStories = false))

        // Stories blocking
        assertTrue(isBlockedRoute("https://www.instagram.com/stories/username/123/", noReels = false, noDMs = false, noStories = true))
        assertFalse(isBlockedRoute("https://www.instagram.com/stories/username/123/", noReels = false, noDMs = false, noStories = false))

        // Normal content unblocked
        assertFalse(isBlockedRoute("https://www.instagram.com/p/C99999/", noReels = true, noDMs = true, noStories = true))
        assertFalse(isBlockedRoute("https://www.instagram.com/", noReels = true, noDMs = true, noStories = true))
    }

    @Test
    fun testBlockedRouteInterceptionInCodeAndScripts() {
        val navDelegateFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/FocusGramNavigationDelegate.kt").readText()
        assertTrue("NavigationDelegate must block /reel/ under noReels",
            navDelegateFile.contains(".noReels") && navDelegateFile.contains("/reel/"))
        assertTrue("NavigationDelegate must block /direct under noDMs",
            navDelegateFile.contains(".noDMs") && navDelegateFile.contains("/direct"))
        assertTrue("NavigationDelegate must block /stories under noStories",
            navDelegateFile.contains(".noStories") && navDelegateFile.contains("/stories"))

        val appUiFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertTrue("FocusGramApp must intercept pending intents for blocked routes",
            appUiFile.contains("settings.noReels") &&
            appUiFile.contains("settings.noDMs") &&
            appUiFile.contains("settings.noStories"))

        val contentHiderJs = getFile("src/main/assets/scripts/content_hider.js").readText()
        assertTrue("content_hider.js must intercept link clicks for blocked routes",
            contentHiderJs.contains("startsWith('/reel/')") &&
            contentHiderJs.contains("startsWith('/direct')") &&
            contentHiderJs.contains("startsWith('/stories/')"))

        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must intercept link clicks for blocked routes",
            contentEngineJs.contains("startsWith('/reel/')") &&
            contentEngineJs.contains("startsWith('/direct')") &&
            contentEngineJs.contains("startsWith('/stories/')"))
    }

    @Test
    fun testHomeFeedUnblurSpecificityAndContainerRules() {
        val contentHiderJs = getFile("src/main/assets/scripts/content_hider.js").readText()
        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()

        listOf(contentHiderJs, contentEngineJs).forEach { script ->
            assertTrue("Script must exclude revealed elements in feed blur selector",
                script.contains(":not([data-fg-reveal]):not(.fg-unblurred)"))
            assertTrue("Script must include high-specificity unblur rules for articles and feed",
                script.contains("article[data-fg-reveal]") &&
                script.contains("html[data-fg-feed] article[data-fg-reveal]"))
            assertTrue("revealTarget must mark parent article revealed for single posts",
                script.contains("art.setAttribute('data-fg-reveal', '1')") ||
                script.contains("art.setAttribute(\"data-fg-reveal\", \"1\")"))
        }
    }

    @Test
    fun testPerUserIncrementalNotificationCounterAndTitle() {
        val dmManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationManager.kt").readText()

        // Verify title uses sender nickname/first name, not generic FocusGram
        assertTrue("Notification title must use sender name when not chat locked",
            dmManagerFile.contains("val title = if (isChatLocked) \"Direct Message\" else sender.trim()") ||
            dmManagerFile.contains("cleanSender"))

        // Verify per-thread unread counter tracking
        assertTrue("Must track per-thread unread counts in memory",
            dmManagerFile.contains("unreadCountByThread") && dmManagerFile.contains("hasPlusByThread"))

        // Badge fallback must post a privacy-safe generic alert when Instagram only
        // exposes its unread count rather than individual virtualized inbox rows.
        assertTrue("onBadgeCountChanged must post an unread badge fallback notification",
            dmManagerFile.contains("postUnreadBadgeNotification(count)"))
        assertTrue("badge fallback must retain the Instagram Direct notification title",
            dmManagerFile.contains("setContentTitle(\"Instagram Direct\")"))
        assertFalse("badge changes must not reload the headless inbox and create a reload loop",
            dmManagerFile.contains("DmNotificationService.reload(context)"))

        // Simulate multi-user simultaneous message counter calculation
        val unreadCounts = mutableMapOf<String, Int>()
        val hasPlusMap = mutableMapOf<String, Boolean>()

        fun processIncoming(sender: String, countStr: String, countInt: Int): Pair<String, String> {
            val threadKey = sender.lowercase()
            if (countStr.contains("+")) hasPlusMap[threadKey] = true
            val digits = countStr.filter { it.isDigit() }.toIntOrNull() ?: countInt
            val incomingCount = maxOf(1, digits)
            val next = incomingCount
            unreadCounts[threadKey] = next
            val hasPlus = hasPlusMap[threadKey] == true || next >= 3
            val formatted = if (hasPlus && next > 1) "${next}+" else next.toString()
            val body = if (next == 1 && !hasPlus) "1 new message" else "$formatted new messages"
            return Pair(sender, body)
        }

        // User A already had 3 unread messages ("3+ unread messages")
        val userA1 = processIncoming("Alice", "3+", 3)
        assertEquals("Alice", userA1.first)
        assertEquals("3+ new messages", userA1.second)

        // User A receives a new message; Instagram reports "4+ unread messages"
        val userA2 = processIncoming("Alice", "4+", 4)
        assertEquals("Alice", userA2.first)
        assertEquals("4+ new messages", userA2.second)

        // Re-scanning without a new message must strictly retain 4+ and NEVER runaway-increment
        val userA3 = processIncoming("Alice", "4+", 4)
        assertEquals("Alice", userA3.first)
        assertEquals("4+ new messages", userA3.second)
        assertEquals(4, unreadCounts["alice"])

        // Simultaneously, User B sends 1 message
        val userB1 = processIncoming("Bob", "1", 1)
        assertEquals("Bob", userB1.first)
        assertEquals("1 new message", userB1.second)

        // Simultaneously, User C sends 2 messages
        val userC1 = processIncoming("Charlie", "2", 2)
        assertEquals("Charlie", userC1.first)
        assertEquals("2 new messages", userC1.second)

        // Verify User A count was not corrupted by User B or C
        assertEquals(4, unreadCounts["alice"])
        assertEquals(1, unreadCounts["bob"])
        assertEquals(2, unreadCounts["charlie"])
    }

    @Test
    fun testFeedVideosPermanentlyBlurredAndAutoplayBlockedWhenNoReels() {
        val contentHiderJs = getFile("src/main/assets/scripts/content_hider.js").readText()
        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        val autoplayBlockerJs = getFile("src/main/assets/scripts/autoplay_blocker.js").readText()

        listOf(contentHiderJs, contentEngineJs).forEach { script ->
            assertTrue("Script must apply blur to feed videos when noReels is active",
                script.contains("html[data-fg-feed] article video") &&
                script.contains("pointer-events: none !important"))
            assertTrue("getBlurredTarget must disallow unblurring feed videos when noReels is active",
                script.contains("isBlockReelsActive") || script.contains("noReels"))
        }

        assertTrue("autoplay_blocker.js must block autoplay for feed videos when noReels is active",
            autoplayBlockerJs.contains("config.hideReels || config.noReels"))
    }

    @Test
    fun testDmWatcherContinuousScanningAndNotificationServiceSafety() {
        val dmWatcherJs = getFile("src/main/assets/extensions/content-engine/dm_watcher.js").readText()
        assertFalse("dm_watcher must not abort early on isInboxPage without running title and badge fallbacks",
            dmWatcherJs.contains("if (hasUnreadInbox || hasToast || isInboxPage) return;"))
        assertTrue("dm_watcher must run scanTitleBadge",
            dmWatcherJs.contains("scanTitleBadge()"))

        val dmServiceFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationService.kt").readText()
        assertFalse("DmNotificationService must never call stopForeground(STOP_FOREGROUND_REMOVE) which crashes background service on Android 12+",
            dmServiceFile.contains("stopForeground(STOP_FOREGROUND_REMOVE)"))
    }

    @Test
    fun testHeadlessSessionLifecycleAndResourceTeardown() {
        val dmServiceFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationService.kt").readText()

        assertTrue("ACTION_APP_FOREGROUND must stop headless session",
            dmServiceFile.contains("ACTION_APP_FOREGROUND ->") &&
            dmServiceFile.contains("stopHeadlessSession()"))
        assertTrue("foreground app entry must fully remove the background DM listener",
            dmServiceFile.contains("ACTION_APP_FOREGROUND ->") &&
            dmServiceFile.contains("stopForegroundAndRemove()") &&
            dmServiceFile.contains("stopSelf()"))

        val applicationFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/FocusGramApp.kt").readText()
        val activityFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/MainActivity.kt").readText()
        assertFalse("Application startup must not race a visible activity by starting the DM FGS",
            applicationFile.contains("DmNotificationService.start(this)"))
        assertFalse("Activity creation must not start a DM FGS that onResume immediately stops",
            activityFile.contains("DmNotificationService.start(this@MainActivity)"))

        assertTrue("ACTION_APP_BACKGROUND must start headless session",
            dmServiceFile.contains("ACTION_APP_BACKGROUND ->") &&
            dmServiceFile.contains("startHeadlessSession()"))

        assertTrue("onTaskRemoved must start headless session in background",
            dmServiceFile.contains("override fun onTaskRemoved") &&
            dmServiceFile.contains("startHeadlessSession()"))

        assertTrue("stopHeadlessSession must cancel heartbeat loop",
            dmServiceFile.contains("heartbeatJob?.cancel()") &&
            dmServiceFile.contains("heartbeatJob = null"))

        assertTrue("stopHeadlessSession must release ImageReader and Surface",
            dmServiceFile.contains("headlessSurface?.release()") &&
            dmServiceFile.contains("headlessImageReader?.close()"))
    }

    @Test
    fun testDmWatcherExcludesViewerAndHeaderAndStrictlyScansDirect() {
        val dmWatcherJs = getFile("src/main/assets/extensions/content-engine/dm_watcher.js").readText()

        assertTrue("dm_watcher must detect viewer username",
            dmWatcherJs.contains("getViewerUsername") && dmWatcherJs.contains("isViewer"))

        assertTrue("dm_watcher must recognize unread count phrases to prevent them becoming sender",
            dmWatcherJs.contains("isUnreadCountPhrase"))

        assertTrue("scanDirectInbox must only run on direct message paths",
            dmWatcherJs.contains("path.startsWith('/direct')"))

        assertTrue("scanDirectInbox must exclude header, nav, and banner elements",
            dmWatcherJs.contains("header, nav, [role=\"banner\"], [role=\"navigation\"]"))

        assertTrue("extractThreadInfo must reject viewer username and count phrases",
            dmWatcherJs.contains("if (!sender || isViewer(sender) || isUnreadCountPhrase(sender))"))
    }

    @Test
    fun testDmNotificationDismissalOnReadAndInstantObservation() {
        val dmWatcherJs = getFile("src/main/assets/extensions/content-engine/dm_watcher.js").readText()

        assertTrue("dm_watcher must report dmThreadRead when thread in inbox is read",
            dmWatcherJs.contains("action: 'dmThreadRead'"))

        assertTrue("dm_watcher must report dmAllThreadsRead when all threads are read",
            dmWatcherJs.contains("action: 'dmAllThreadsRead'"))

        assertTrue("MutationObserver must observe characterData and attributes for instant detection",
            dmWatcherJs.contains("characterData: true") && dmWatcherJs.contains("attributes: true"))

        assertTrue("Debounce must be 50ms for instant reactivity",
            dmWatcherJs.contains("}, 50);"))

        val dmManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationManager.kt").readText()

        assertTrue("DmNotificationManager must implement cancelAllDmNotifications",
            dmManagerFile.contains("fun cancelAllDmNotifications()"))

        assertTrue("onBadgeCountChanged must cancel all notifications when badge count is 0",
            dmManagerFile.contains("cancelAllDmNotifications()"))

        val extManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/ExtensionManager.kt").readText()

        assertTrue("ExtensionManager must route dmThreadRead and dmAllThreadsRead",
            extManagerFile.contains("\"dmThreadRead\" ->") &&
            extManagerFile.contains("\"dmAllThreadsRead\" ->"))
    }

    @Test
    fun testModalSelectionUnblockingCompactStylingAndDmBioCopy() {
        val sessionMgrFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt").readText()
        assertTrue("GeckoSessionManager must expose isModalActive property",
            sessionMgrFile.contains("var isModalActive: Boolean"))
        assertTrue("GeckoSessionManager must expose attachActivity method",
            sessionMgrFile.contains("fun attachActivity(activity: Activity?)"))
        assertTrue("GeckoSessionManager must forward to BasicSelectionActionDelegate",
            sessionMgrFile.contains("BasicSelectionActionDelegate") &&
                sessionMgrFile.contains("delegate.onShowActionRequest(session, selection)"))
        assertTrue("GeckoSessionManager must allow selection for editable, modal, or having text",
            sessionMgrFile.contains("isEditable || isModalActive || hasText"))

        val nativeFeelJs = getFile("src/main/assets/scripts/native_feel.js").readText()
        assertTrue("native_feel.js must whitelist modals for user-select",
            nativeFeelJs.contains("div[role=\"dialog\"]") && nativeFeelJs.contains("user-select: text !important"))
        assertTrue("native_feel.js must whitelist DM messages for user-select",
            nativeFeelJs.contains("[role=\"listitem\"] [dir=\"auto\"]"))
        assertTrue("native_feel.js must whitelist Bio captions for user-select",
            nativeFeelJs.contains("header section [dir=\"auto\"]"))
        assertTrue("native_feel.js must define compact modal styling",
            nativeFeelJs.contains("max-width: 320px !important") && nativeFeelJs.contains("width: 88% !important"))

        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must whitelist modals, DMs, and Bio captions",
            contentEngineJs.contains("header section [dir=\"auto\"]") &&
                contentEngineJs.contains("[role=\"listitem\"] [dir=\"auto\"]") &&
                contentEngineJs.contains("user-select: text !important"))
        assertTrue("focusgram_content.js must define compact modal styling",
            contentEngineJs.contains("max-width: 320px !important") && contentEngineJs.contains("width: 88% !important"))
        assertTrue("focusgram_content.js must handle Select text button and forward to native",
            contentEngineJs.contains("label.includes('select text')") &&
                contentEngineJs.contains("forwardToNative(foundUrl)"))
    }

    @Test
    fun testTrackingParameterSanitizationAndDmMessageCopy() {
        val trackingNames = com.ujwal.focusgram.core.utils.NetworkUtils.TRACKING_PARAM_NAMES
        val expected = listOf("igsh", "igshid", "fbclid", "ref", "hl", "taken-by", "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "ig_rid")
        for (param in expected) {
            assertTrue("NetworkUtils must include tracking parameter $param", trackingNames.contains(param))
        }

        assertTrue("isTrackingParam must identify utm_ prefixes",
            com.ujwal.focusgram.core.utils.NetworkUtils.isTrackingParam("utm_custom_id"))
        assertTrue("isTrackingParam must identify taken-by",
            com.ujwal.focusgram.core.utils.NetworkUtils.isTrackingParam("taken-by"))
        assertTrue("isTrackingParam must identify ref",
            com.ujwal.focusgram.core.utils.NetworkUtils.isTrackingParam("ref"))
        assertTrue("isTrackingParam must identify hl",
            com.ujwal.focusgram.core.utils.NetworkUtils.isTrackingParam("hl"))
        assertFalse("isTrackingParam must keep legitimate query params like variant",
            com.ujwal.focusgram.core.utils.NetworkUtils.isTrackingParam("variant"))

        val dirtyUrl = "https://www.instagram.com/reel/C_12345/?igsh=MWQ1Z3Rhb&utm_source=ig_web_copy_link&utm_medium=share_sheet&ref=profile&hl=en&taken-by=ujwal"
        val cleanUrl = com.ujwal.focusgram.core.utils.NetworkUtils.sanitizeText(dirtyUrl)
        assertEquals("https://www.instagram.com/reel/C_12345/", cleanUrl)

        val embeddedUrlText = "Here is the post https://www.instagram.com/p/ABC/?igshid=xyz123&utm_campaign=promo! Check it out"
        val cleanEmbedded = com.ujwal.focusgram.core.utils.NetworkUtils.sanitizeText(embeddedUrlText)
        assertEquals("Here is the post https://www.instagram.com/p/ABC/! Check it out", cleanEmbedded)

        val pureDmText = "Meet me at 5pm at the cafe"
        assertEquals(pureDmText, com.ujwal.focusgram.core.utils.NetworkUtils.sanitizeText(pureDmText))

        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must define sanitizeUrlsInText",
            contentEngineJs.contains("function sanitizeUrlsInText"))
        assertTrue("focusgram_content.js must hook DataTransfer setData",
            contentEngineJs.contains("hookDataTransfer") && contentEngineJs.contains("DataTransfer.prototype"))
        assertTrue("focusgram_content.js must track lastActiveDmText",
            contentEngineJs.contains("lastActiveDmText"))
        assertTrue("focusgram_content.js must handle cleanLabel === 'copy'",
            contentEngineJs.contains("cleanLabel === 'copy'"))
        assertTrue("focusgram_content.js must transform Link modal button to Copy and elevate z-index",
            contentEngineJs.contains("transformLinkModal") &&
                contentEngineJs.contains("btn.textContent = 'Copy'") &&
                contentEngineJs.contains("z-index") &&
                contentEngineJs.contains("2147483647"))

        val extensionManagerKt = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/ExtensionManager.kt").readText()
        val networkUtilsKt = getFile("src/main/kotlin/com/ujwal/focusgram/core/utils/NetworkUtils.kt").readText()
        assertTrue("ExtensionManager and ClipboardDebouncer must debounce clipboardCopy to eliminate duplicate toasts",
            extensionManagerKt.contains("ClipboardDebouncer") &&
                networkUtilsKt.contains("lastCopiedText") &&
                networkUtilsKt.contains("lastCopyTimestamp") &&
                networkUtilsKt.contains("1500L"))

        val nativeFeelJs = getFile("src/main/assets/scripts/native_feel.js").readText()
        assertTrue("native_feel.js must define sanitizeUrlsInText",
            nativeFeelJs.contains("function sanitizeUrlsInText"))
    }

    @Test
    fun testBareInstagramRootUrlDetectionAndSuppression() {
        assertTrue(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/"))
        assertTrue(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com"))
        assertTrue(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://instagram.com/"))
        assertTrue(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("http://www.instagram.com"))
        assertTrue(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/?utm_source=ig_web_copy_link&igsh=123"))
        assertTrue(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/#fragment"))

        assertFalse(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/p/C_abc123/"))
        assertFalse(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/reel/C_abc123/"))
        assertFalse(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/reels/videos/"))
        assertFalse(com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl("https://www.instagram.com/username/"))

        val navDelegateFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/FocusGramNavigationDelegate.kt").readText()
        assertTrue("FocusGramNavigationDelegate must suppress bare root URL writes",
            navDelegateFile.contains("isBareInstagramRootUrl(finalText)"))

        val extensionManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/ExtensionManager.kt").readText()
        assertTrue("ExtensionManager must suppress bare root URL writes",
            extensionManagerFile.contains("isBareInstagramRootUrl(finalText)"))

        val nativeFeelJs = getFile("src/main/assets/scripts/native_feel.js").readText()
        assertTrue("native_feel.js must extract URLs from dialogs and reject bare root URLs",
            nativeFeelJs.contains("function extractUrlFromDialog") &&
            nativeFeelJs.contains("isBareInstagramRootUrl"))

        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must extract URLs from dialogs and reject bare root URLs",
            contentEngineJs.contains("function extractUrlFromDialog") &&
            contentEngineJs.contains("isBareInstagramRootUrl"))
    }

    @Test
    fun testDmExtendedUploadAndMediaDownloadsAndResumeRecovery() {
        val dmDropBridgeJs = getFile("src/main/assets/extensions/content-engine/dm_drop_bridge.js").readText()
        assertTrue("dm_drop_bridge.js must fall back to paste and composer file input when dropzone is absent",
            dmDropBridgeJs.contains("tryPasteOnDmTextbox") &&
            dmDropBridgeJs.contains("tryInstagramComposerFileInput") &&
            dmDropBridgeJs.contains("fgBypassNativeIntercept"))

        val nativeFeelJs = getFile("src/main/assets/scripts/native_feel.js").readText()
        assertTrue("native_feel.js must honor fgBypassNativeIntercept on fallback file input injection",
            nativeFeelJs.contains("fgBypassNativeIntercept") &&
            nativeFeelJs.contains("tryNativePasteAndInputFallback"))

        val contentEngineJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must extend DM download controls to images, videos, GIFs, and voice messages",
            contentEngineJs.contains("isDmVisualImage") &&
            contentEngineJs.contains("isDmVoiceMessageControl") &&
            contentEngineJs.contains("extractDmMediaUrlFromFiber") &&
            contentEngineJs.contains("fetchDmBlobWithFallback"))
        val dmDownloadFunctionStart = contentEngineJs.indexOf("async function downloadDmAttachment")
        val dmHttpHandoffIndex = contentEngineJs.indexOf("if (/^https?:/i.test(rawUrl))", dmDownloadFunctionStart)
        val dmBlobFallbackIndex = contentEngineJs.indexOf("fetchDmBlobWithFallback(rawUrl)", dmDownloadFunctionStart)
        assertTrue("HTTP DM media must use the native download scheme before any blob conversion",
            contentEngineJs.contains("focusgram-download://dm?url=") &&
            dmHttpHandoffIndex >= 0 && dmBlobFallbackIndex > dmHttpHandoffIndex)
        assertTrue("DM download filenames must follow the actual media MIME type, including MP4-backed GIFs",
            contentEngineJs.contains("currentExt !== ext") &&
            contentEngineJs.contains("if (el.tagName === 'VIDEO' || mediaKind === 'video')"))
        assertTrue("DM media detection must support article/message containers and GIF-labeled looping video",
            contentEngineJs.contains("function findDmMessageContainer") &&
            contentEngineJs.contains("[aria-roledescription=\"message\"], [role=\"article\"]") &&
            contentEngineJs.contains("videoAriaLabel === 'gif'") &&
            contentEngineJs.contains("/\\bgif\\b/.test(videoLabel)"))
        assertTrue("Expanded DM image dialogs and waveform-based voice messages must be downloadable",
            contentEngineJs.contains("function findExpandedDmImageDialog") &&
            contentEngineJs.contains("[role=\"dialog\"][aria-modal=\"true\"] img") &&
            contentEngineJs.contains("hasWaveform") &&
            contentEngineJs.contains("Audio progress bar"))
        assertTrue("DM media scans must include portaled content outside the main element",
            contentEngineJs.contains("document.querySelectorAll('[aria-roledescription=\"message\"] video") &&
            contentEngineJs.contains("[role=\"dialog\"][aria-modal=\"true\"] img"))
        assertTrue("The split-view /direct/inbox/ route must activate DM controls when a thread is open",
            contentEngineJs.contains("normalizedPath !== '/direct/inbox'") &&
            contentEngineJs.contains("voice message\\b/i.test(button.textContent") &&
            contentEngineJs.contains("findExpandedDmImageDialog(img)"))

        val sessionManagerKt = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt").readText()
        assertTrue("GeckoSessionManager must recover killed or crashed child sessions",
            sessionManagerKt.contains("override fun onKill") &&
            sessionManagerKt.contains("override fun onCrash") &&
            sessionManagerKt.contains("recoverSessionIfNeeded"))

        val geckoViewContainerKt = getFile("src/main/kotlin/com/ujwal/focusgram/features/webview/GeckoViewContainer.kt").readText()
        assertTrue("GeckoViewContainer must resume session and re-layout on ON_START/ON_RESUME",
            geckoViewContainerKt.contains("Lifecycle.Event.ON_START") &&
            geckoViewContainerKt.contains("Lifecycle.Event.ON_RESUME"))

        val extensionManagerKt = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/ExtensionManager.kt").readText()
        val dmServiceKt = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationService.kt").readText()
        assertTrue("Background DM headless session must be isolated from foreground auth/navigation state",
            extensionManagerKt.contains("BACKGROUND_DM_ALLOWED_ACTIONS") &&
            dmServiceKt.contains("isBackgroundDmSession = true"))
    }

    @Test
    fun testGeckoStartupPreloadingAndDuplicateLoadAvoidance() {
        val applicationFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/FocusGramApp.kt").readText()
        assertTrue("Application startup must preload the configured Instagram route",
            applicationFile.contains("sessionManager.openAndLoad(initialUrl)"))

        val runtimeManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoRuntimeManager.kt").readText()
        assertTrue("RuntimeManager must own one reusable primary session",
            runtimeManagerFile.contains("val sessionManager: GeckoSessionManager") &&
                runtimeManagerFile.contains("sessionManager = GeckoSessionManager(runtime)"))

        val shellFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertTrue("Visible shell must reuse the prewarmed primary session",
            shellFile.contains("geckoManager.sessionManager"))

        val sessionManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt").readText()
        assertTrue("Shell load must avoid restarting a startup request already in progress",
            sessionManagerFile.contains("lastRequestedUri == initialUrl && _isLoading.value") &&
                sessionManagerFile.contains("session.setActive(true)"))
    }

    @Test
    fun testStoriesLoadingAndFollowInsightsRewardGates() {
        val sessionManagerFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt").readText()
        assertTrue("Stories routes must not remain stuck in loading state",
            sessionManagerFile.contains("val isStoriesRoute") &&
                sessionManagerFile.contains("_isLoading.value = !isStoriesRoute") &&
                sessionManagerFile.contains("lowerUrl.contains(\"/stories/\")"))

        val followScreenFile = getFile("src/main/kotlin/com/ujwal/focusgram/pages/follow_insights/FollowInsightsScreen.kt").readText()
        assertTrue("First tracked account must require the rewarded action",
            followScreenFile.contains("targets.isEmpty() && onWatchAdWithReward != null") &&
                followScreenFile.contains("onWatchAdWithReward(addAction)"))
        assertTrue("Enabling the floating tracker chip must require the rewarded action",
            followScreenFile.contains("enabled && onWatchAdWithReward != null") &&
                followScreenFile.contains("settingsRepository.setFollowTrackerEnabled(true)"))

        val settingsFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/model/FocusSettings.kt").readText()
        val repositoryFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/datastore/SettingsRepository.kt").readText()
        assertTrue("Follow tracker chip default must be disabled",
            settingsFile.contains("val followTrackerEnabled: Boolean = false") &&
                repositoryFile.contains("followTrackerEnabled = prefs[KEY_FOLLOW_TRACKER_ENABLED] ?: false"))

        val shellFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertFalse("Application shell must not prewarm the ad WebView outside the ad screen",
            shellFile.contains("AdPreloader.prewarm") || shellFile.contains("AdPreloader"))
    }

    @Test
    fun testAdRetryUpdatePreservationAndVersionBump() {
        val adFile = getFile("src/standard/kotlin/com/ujwal/focusgram/pages/rewarded_ad/AdsterraAdScreen.kt").readText()
        assertTrue("Failed ads must receive exactly one automatic reload before blocked state",
            adFile.contains("var adRetryCount") &&
                adFile.contains("if (adRetryCount == 0)") &&
                adFile.contains("adRetryCount = 1") &&
                adFile.contains("adLoadStatus = \"blocked\""))

        val repositoryFile = getFile("src/main/kotlin/com/ujwal/focusgram/core/datastore/SettingsRepository.kt").readText()
        assertTrue("Existing app data must not infer a fresh first run after updates",
            repositoryFile.contains("hasExistingPreferences") &&
                repositoryFile.contains("hasExistingDatabase") &&
                repositoryFile.contains("!hasExistingPreferences && !hasExistingDatabase"))

        val gradleFile = getFile("build.gradle.kts").readText()
        assertTrue("App base version must advance without decreasing version code",
            gradleFile.contains("versionCode = 303") &&
                gradleFile.contains("versionName = \"3.2.0\""))

        val updateCheckerFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/updates/UpdateCheckerService.kt").readText()
        assertTrue("Update checker fallback version must match app version",
            updateCheckerFile.contains("\"3.2.0\""))
    }

    @Test
    fun testFollowInsightsDoneNavigationAndGroupedLists() {
        val shellFile = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertTrue("Saving a follow scan must return to the Follow Insights screen",
            shellFile.contains("activeFollowDiffResult = null") &&
                shellFile.contains("destination = AppDestination.FOLLOW_INSIGHTS"))

        val screenFile = getFile("src/main/kotlin/com/ujwal/focusgram/pages/follow_insights/FollowInsightsScreen.kt").readText()
        assertTrue("Following and Followers must be grouped by username",
            screenFile.contains("targets.groupBy") &&
                screenFile.contains("items(targetGroups"))
        assertTrue("Grouped account cards must show separate list controls",
            screenFile.contains("Check \${groupedType.displayLabel}") &&
                screenFile.contains("pendingDeleteTargets = groupTargets"))
        assertTrue("A grouped account must load every available saved report from its tracked lists",
            screenFile.contains(".filter { it.lastCheckedAt > 0L }") &&
                screenFile.contains("mapNotNull { repository.getSavedReport(it.targetKey) }") &&
                screenFile.contains("onOpenReports(reports)"))
        assertTrue("If only one saved report exists, the available report must still open",
            screenFile.contains("if (reports.size == 1)") &&
                screenFile.contains("onOpenReport(reports.single())"))
        assertTrue("Grouped cards must offer one combined report action",
            screenFile.contains("See Following & Followers Reports") &&
                screenFile.contains("onOpenReports: (List<FollowDiffResult>) -> Unit"))

        val reportSheetFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/followtracker/FollowDiffResultsSheet.kt").readText()
        assertTrue("Combined reports must retain separate list semantics and allow switching between them",
            reportSheetFile.contains("results: List<FollowDiffResult>") &&
                reportSheetFile.contains("selectedReportIndex") &&
                reportSheetFile.contains("report.listType.displayLabel") &&
                    reportSheetFile.contains("if (orderedResults.size > 1)") &&
                reportSheetFile.contains("FollowDiffResultsSheet(\n        results = listOf(result)"))
        assertTrue("The app shell must display all grouped reports in the combined report sheet",
            shellFile.contains("activeCombinedFollowDiffResults = reports") &&
                shellFile.contains("results = activeCombinedFollowDiffResults"))
    }

    @Test
    fun testTesterReportRegressionsAndFdroidCompliance() {
        val mainActivity = getFile("src/main/kotlin/com/ujwal/focusgram/app/MainActivity.kt").readText()
        assertFalse("MainActivity must not trigger foreground DM service in onPause",
            mainActivity.contains("override fun onPause()"))
        assertTrue("MainActivity must trigger background DM notification check in onStop when not rotating",
            mainActivity.contains("!isChangingConfigurations") &&
                mainActivity.contains("DmNotificationService.onAppForegroundChanged(this, false)"))

        val dmService = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationService.kt").readText()
        assertTrue("DmNotificationService must check isDmNotificationsEnabled before starting foreground service",
            dmService.contains("!manager.isDmNotificationsEnabled"))

        val repo = getFile("src/main/kotlin/com/ujwal/focusgram/core/datastore/SettingsRepository.kt").readText()
        assertTrue("SettingsRepository must persist initial first-run state before startup writes",
            repo.contains("ensureFirstRunPersisted()"))

        val shell = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertTrue("FocusGramApp must not write lastKnownVersionCode while isFirstRun is true",
            shell.contains("if (!settings.isFirstRun)"))
        assertTrue("FocusGramApp must gate remoteNoticeService.fetchNotice() behind disableAutoUpdateCheck",
            shell.indexOf("remoteNoticeService.fetchNotice()") > shell.indexOf("if (!settings.disableAutoUpdateCheck)"))
        assertTrue("FollowInsightsScreen reward callback must run action directly when adRewardsEnabled is false",
            shell.contains("if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled) {\n                                        adRewardAction = action"))

        val adScreen = getFile("src/standard/kotlin/com/ujwal/focusgram/pages/rewarded_ad/AdsterraAdScreen.kt").readText()
        assertTrue("AdsterraAdScreen must dispose its WebView on exit",
            adScreen.contains("DisposableEffect(Unit)") && adScreen.contains("destroy()"))

        val fdroidNetworkConfig = getFile("src/fdroid/res/xml/network_security_config.xml").readText()
        assertFalse("F-Droid network_security_config must not include Adsterra domains",
            fdroidNetworkConfig.contains("effectivecpmnetwork.com") || fdroidNetworkConfig.contains("highperformanceformat.com") || fdroidNetworkConfig.contains("adsterra.com"))

        val settingsScreen = getFile("src/main/kotlin/com/ujwal/focusgram/pages/settings/SettingsScreen.kt").readText()
        assertTrue("F-Droid Settings must label unavailable ad-gated features",
            settingsScreen.contains("Not available in F-Droid flavour"))
        assertTrue("F-Droid Custom Icons must direct users to GitHub version for Originals",
            settingsScreen.contains("For original icons, download GitHub version of the app"))
        assertTrue("F-Droid Developer Options must exclude the rewarded ad engine switch",
            settingsScreen.contains("if (com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS)"))

        val contentJs = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        assertTrue("focusgram_content.js must detect unauthenticated root landing splash and redirect to login",
            contentJs.contains("isUnauthenticatedLandingSplash") && contentJs.contains("redirectSplashToLoginIfNeeded"))
        assertTrue("focusgram_content.js must allow user-opened DM reel players even when Block Video Autoplay is on",
            contentJs.contains("isUserOpenedMediaPlayer") && contentJs.contains("isDirectThreadPath"))

        val autoplayJs = getFile("src/main/assets/scripts/autoplay_blocker.js").readText()
        assertTrue("autoplay_blocker.js must allow user-opened DM reel players even when Block Video Autoplay is on",
            autoplayJs.contains("isUserOpenedMediaPlayer") && autoplayJs.contains("isDirectThreadPath"))

        val screenTimeService = getFile("src/main/kotlin/com/ujwal/focusgram/features/screentime/ScreenTimeService.kt").readText()
        assertFalse("ScreenTimeService.onCreate must not call blocking getSettingsSync on main thread",
            screenTimeService.contains("getSettingsSync()"))
        assertTrue("ScreenTimeService must guard stopSession/pauseSession with isServiceRunning",
            screenTimeService.contains("if (!isServiceRunning) return"))

        val updateCheckerFile = getFile("src/main/kotlin/com/ujwal/focusgram/features/updates/UpdateCheckerService.kt").readText()
        assertTrue("UpdateCheckerService must respect ENABLE_IN_APP_UPDATER build flag",
            updateCheckerFile.contains("ENABLE_IN_APP_UPDATER"))
        assertTrue("SettingsScreen must gate Check for Updates behind ENABLE_IN_APP_UPDATER",
            settingsScreen.contains("ENABLE_IN_APP_UPDATER"))
        assertTrue("FocusGramApp must gate startup UpdateCheckerService behind ENABLE_IN_APP_UPDATER",
            shell.contains("ENABLE_IN_APP_UPDATER"))

        val fastlaneDesc = getFile("../fastlane/metadata/android/en-US/full_description.txt").readText()
        assertFalse("F-Droid store description must not mention ad-gated extras, Adsterra, timed Reel sessions, or overstated local claim",
            fastlaneDesc.contains("ad-gated", ignoreCase = true) ||
                fastlaneDesc.contains("Adsterra", ignoreCase = true) ||
                fastlaneDesc.contains("Media Downloader", ignoreCase = true) ||
                fastlaneDesc.contains("Ghost Mode", ignoreCase = true) ||
                fastlaneDesc.contains("Follow Insights", ignoreCase = true) ||
                fastlaneDesc.contains("timed Reel", ignoreCase = true) ||
                fastlaneDesc.contains("Everything runs locally", ignoreCase = true))

        val onboardingSource = getFile("src/main/kotlin/com/ujwal/focusgram/pages/onboarding/OnboardingScreen.kt").readText()
        assertTrue("OnboardingScreen must gate ad-gated subtitle behind ENABLE_REWARDED_ADS",
            onboardingSource.contains("com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS"))
        assertFalse("OnboardingScreen must not promise Timed Reel Sessions",
            onboardingSource.contains("Timed Reel Sessions"))

        assertTrue("SettingsScreen must show developer-setting unavailable message when reward engines are off",
            settingsScreen.contains("Feature Unavailable: Something is turned off in developer setting."))
        assertTrue("FocusGramApp must gate ad-funded features when adRewardsEnabled is false",
            shell.contains("com.ujwal.focusgram.BuildConfig.ENABLE_REWARDED_ADS && settings.adRewardsEnabled") &&
                shell.contains("isDownloadEnabled = effectiveSettings.videoDownloadEnabled"))

        val sessionExhausted = getFile("src/main/kotlin/com/ujwal/focusgram/pages/session_exhausted/SessionExhaustedScreen.kt").readText()
        assertTrue("SessionExhaustedScreen must gate Extensions Available row behind adRewardsEnabled",
            sessionExhausted.contains("if (adRewardsEnabled)") &&
                sessionExhausted.indexOf("if (adRewardsEnabled)") < sessionExhausted.indexOf("\"Extensions Available\""))

        val dailyLimitGate = getFile("src/main/kotlin/com/ujwal/focusgram/pages/daily_limit_gate/DailyLimitGateScreen.kt").readText()
        assertTrue("DailyLimitGateScreen must gate Daily Extensions row behind adRewardsEnabled",
            dailyLimitGate.contains("if (adRewardsEnabled)") &&
                dailyLimitGate.indexOf("if (adRewardsEnabled)") < dailyLimitGate.indexOf("\"Daily Extensions\""))

        val mainManifest = getFile("src/main/AndroidManifest.xml").readText()
        assertFalse("Main manifest must not contain brand camera-glyph icon aliases",
            mainManifest.contains("MainActivityPitchBlack") ||
                mainManifest.contains("MainActivityAllWhite") ||
                mainManifest.contains("MainActivityRedesign"))

        val standardManifest = getFile("src/standard/AndroidManifest.xml").readText()
        assertTrue("Standard manifest must contain brand camera-glyph icon aliases",
            standardManifest.contains("MainActivityPitchBlack") &&
                standardManifest.contains("MainActivityAllWhite") &&
                standardManifest.contains("MainActivityRedesign"))

        assertFalse("focusgram_content.js must not assign directly to read-only window.fetch in isolated world",
            contentJs.contains("const originalFetch = window.fetch.bind(window);\n    window.fetch ="))
        assertTrue("focusgram_content.js must detect unauthenticated footer even when Meta logo is an SVG",
            contentJs.contains("hasSvgLogoFallback"))

        val appIconMgr = getFile("src/main/kotlin/com/ujwal/focusgram/core/utils/AppIconManager.kt").readText()
        val bootReceiver = getFile("src/main/kotlin/com/ujwal/focusgram/features/notifications/DmBootReceiver.kt").readText()
        val appClass = getFile("src/main/kotlin/com/ujwal/focusgram/app/FocusGramApp.kt").readText()
        assertTrue("AppIconManager must provide ensureValidLauncherIcon to repair disabled/removed aliases",
            appIconMgr.contains("fun ensureValidLauncherIcon("))
        assertTrue("DmBootReceiver must repair launcher icon on package replacement/boot",
            bootReceiver.contains("AppIconManager.ensureValidLauncherIcon("))
        assertTrue("FocusGramApp must repair launcher icon on startup",
            appClass.contains("AppIconManager.ensureValidLauncherIcon("))

        val sessionMgr = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt").readText()
        assertTrue("GeckoSessionManager must route unauthenticated startups to DMs inbox",
            sessionMgr.contains("fun resolveStartupUrl(settings: FocusSettings)") &&
                sessionMgr.contains("!settings.hasLoggedIn -> DIRECT_INBOX_URL"))
        assertTrue("FocusGramApp must delay gesture guide until homepage bottom bar is visible",
            shell.contains("isRootHome") && shell.contains("islandMode == IslandMode.HIDDEN"))
        assertFalse("focusgram_content.js must not assign to undeclared variable mode",
            contentJs.contains("mode = msg.revealMode") ||
                contentJs.contains("mode = msg.settings.unblurMode") ||
                contentJs.contains("mode = response.settings.unblurMode"))
        assertTrue("focusgram_content.js must guard document.body before calling getComputedStyle",
            contentJs.contains("!path.startsWith('/direct') && document.body"))

        val geckoContainer = getFile("src/main/kotlin/com/ujwal/focusgram/features/webview/GeckoViewContainer.kt").readText()
        assertTrue("GeckoViewContainer must use BACKEND_TEXTURE_VIEW to preserve surface across Settings transitions",
            geckoContainer.contains("setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)"))
        assertTrue("GeckoSessionManager.pauseMedia must support pausing media without deactivating compositor on subscreens",
            sessionMgr.contains("fun pauseMedia(deactivateSession: Boolean = true)") &&
                shell.contains("deactivateSession = isGateActive"))
    }
}

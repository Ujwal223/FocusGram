package com.ujwal.focusgram

import com.ujwal.focusgram.core.model.FocusSettings
import com.ujwal.focusgram.features.session.ReelsSessionLimits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression tests for:
 * 1. Hide Stories Tray safe DOM targeting (must not blank the homepage feed)
 * 2. Reels scroll stability and active-card/fiber counter tracking
 * 3. Independent Reels Session Timer (time & count modes, 40s/reel capacity, ad extensions)
 */
class ReelsSessionAndFixesTest {

    private fun getFile(relativePath: String): File {
        val f1 = File(relativePath)
        if (f1.exists()) return f1
        val f2 = File("app/$relativePath")
        if (f2.exists()) return f2
        return f1
    }

    @Test
    fun testHideStoriesTrayDoesNotUseFeedBlankingCssSelectors() {
        val fgContent = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        val contentHider = getFile("src/main/assets/scripts/content_hider.js").readText()

        listOf(fgContent, contentHider).forEach { script ->
            assertFalse(
                "Must not hide main > div > div:first-child:has(canvas) which blanks the entire home feed",
                script.contains("main > div > div:first-child:has(canvas)")
            )
            assertFalse(
                "Must not match broad [aria-label*=\"Stories\"] or [role=\"list\"]:has([aria-label*=\"tory\"])",
                script.contains("[aria-label*=\"Stories\"]") || script.contains("[role=\"list\"]:has([aria-label*=\"tory\"])")
            )
            assertTrue(
                "Must guard stories tray removal with height and container safety checks",
                script.contains("data-fg-stories-tray") &&
                    (script.contains("isSafeStoriesTrayContainer") || script.contains("isSafeStoriesTrayCandidate"))
            )
        }
    }

    @Test
    fun testReelsScrollSnapRestoredAndPublicReleaseCounterPreserved() {
        val fgContent = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        val reelsHistoryJs = getFile("src/main/assets/reelhistory/reels.js").readText()
        val contentManifest = getFile("src/main/assets/extensions/content-engine/manifest.json").readText()
        val reelsManifest = getFile("src/main/assets/reelhistory/manifest.json").readText()

        assertTrue(
            "focusgram_content.js must keep mandatory vertical snap scrolling on [data-fg-reel-scroller]",
            fgContent.contains("scroll-snap-type: y mandatory !important;") &&
                fgContent.contains("scroll-snap-align: start !important;")
        )
        assertTrue(
            "focusgram_content.js must keep full-bleed viewport lock on html[data-fg-island=\"FLOATING\"]",
            fgContent.contains("html[data-fg-island=\"FLOATING\"] main {\n                height: 100% !important;") &&
                fgContent.contains("overflow: hidden !important;")
        )
        assertFalse(
            "focusgram_content.js must not apply max-height: 140px to arbitrary div[dir=\"auto\"] on Reels",
            fgContent.contains("html[data-fg-island=\"FLOATING\"] div[dir=\"auto\"]")
        )
        assertFalse(
            "focusgram_content.js must keep public-release scroll listeners without extra document capture listener",
            fgContent.contains("document.addEventListener('scroll', checkAndTrackActiveReel, { passive: true, capture: true })")
        )
        assertTrue(
            "focusgram_content.js must resolve reel shortcode from URL pathname and keep HEAD fallback without Fiber",
            fgContent.contains("const urlMatch = path.match") &&
                !fgContent.contains("extractFromFiber(activeVideo)")
        )
        assertTrue(
            "focusgram_content.js must not treat body overflow:hidden on /reels or Share URL substrings as a modal",
            fgContent.contains("if (!path.startsWith('/reel'))") &&
                !fgContent.contains("(hasShare && bodyText.includes('Search'))") &&
                !fgContent.contains("url.includes('share') || url.includes('direct_share')") &&
                !fgContent.contains("div._ac76, div._ac78, div._ac7o")
        )

        val activeReelFn = reelsHistoryJs.substringAfter("function getActiveReelCode()")
        assertTrue(
            "reelhistory/reels.js must resolve URL pathname shortcode before DOM card fallback",
            reelsHistoryJs.contains("const REEL_RE =") &&
                activeReelFn.indexOf("REEL_RE.exec(location.pathname)") < activeReelFn.indexOf("card.querySelector")
        )
        assertTrue(
            "Extension manifests must bump beyond v3.1.1 cached versions and grant geckoViewAddons",
            contentManifest.contains("\"3.6.4\"") &&
                reelsManifest.contains("\"1.7\"") &&
                reelsManifest.contains("\"geckoViewAddons\"")
        )
        assertTrue(
            "focusgram_content.js must guard bodyThemeObserver at document_start and initialize lastInfiniteCheck before fixReels",
            fgContent.contains("attachBodyThemeObserver") &&
                fgContent.indexOf("let lastInfiniteCheck = 0;") < fgContent.indexOf("function fixReels()")
        )
        assertTrue(
            "reelhistory/reels.js must inspect wrappedJSObject media cache safely across worlds",
            reelsHistoryJs.contains("window.wrappedJSObject")
        )

        val extManager = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/ExtensionManager.kt").readText()
        val reelDelegate = getFile("src/main/kotlin/com/ujwal/focusgram/features/history/ReelMessageDelegate.kt").readText()
        assertTrue(
            "Native onMessage callbacks must return GeckoBundle/null instead of JSONObject to avoid Invalid event data for callback",
            extManager.contains("GeckoBundle.fromJSONObject") &&
                !extManager.contains("GeckoResult.fromValue(JSONObject()") &&
                reelDelegate.contains("GeckoBundle") &&
                !reelDelegate.contains("GeckoResult.fromValue(JSONObject()")
        )

        val pickerSource = getFile("src/main/kotlin/com/ujwal/focusgram/features/session/ReelsSessionPicker.kt").readText()
        assertFalse(
            "ReelsSessionPicker must not display the internal 40s/reel estimate to users",
            pickerSource.contains("40s/reel")
        )
    }

    @Test
    fun testReelsSessionCapacityMathAndAppCap() {
        assertEquals(40, ReelsSessionLimits.SECONDS_PER_REEL)
        assertEquals(5, ReelsSessionLimits.TIME_EXTENSION_MINUTES)
        assertEquals(8, ReelsSessionLimits.COUNT_EXTENSION_REELS)
        assertEquals(1, ReelsSessionLimits.MAX_EXTENSIONS)

        // 15 minutes (900s) app session -> max 15 min, max 22 reels (22 * 40 = 880s <= 900s)
        assertEquals(15, ReelsSessionLimits.maxTimeMinutes(900))
        assertEquals(22, ReelsSessionLimits.maxReelsCount(900))

        // 10 minutes (600s) app session -> max 10 min, max 15 reels (15 * 40 = 600s)
        assertEquals(10, ReelsSessionLimits.maxTimeMinutes(600))
        assertEquals(15, ReelsSessionLimits.maxReelsCount(600))

        // 50 seconds remaining -> 0 full minutes, 1 reel allowed (40s <= 50s)
        assertEquals(0, ReelsSessionLimits.maxTimeMinutes(50))
        assertEquals(1, ReelsSessionLimits.maxReelsCount(50))

        // Extensions are capped by remaining app session time
        assertEquals(300, ReelsSessionLimits.timeExtensionSeconds(600))
        assertEquals(120, ReelsSessionLimits.timeExtensionSeconds(120))
        assertEquals(8, ReelsSessionLimits.countExtensionReels(600))
        assertEquals(3, ReelsSessionLimits.countExtensionReels(120))
        assertEquals(0, ReelsSessionLimits.countExtensionReels(30))
    }

    @Test
    fun testReelsSessionSettingsAndShellWiring() {
        val settings = FocusSettings()
        assertTrue("reelsSessionTimerEnabled must default to true", settings.reelsSessionTimerEnabled)
        assertEquals("not_started", settings.reelsSessionStatus)
        assertEquals("time", settings.reelsSessionMode)

        val shell = getFile("src/main/kotlin/com/ujwal/focusgram/app/shell/FocusGramApp.kt").readText()
        assertTrue("FocusGramApp must show ReelsSessionPicker", shell.contains("ReelsSessionPicker("))
        assertTrue("FocusGramApp must show ReelsSessionExhaustedDialog", shell.contains("ReelsSessionExhaustedDialog("))
        assertTrue("FocusGramApp must redirect to homepage when Reels session ends",
            shell.contains("sessionManager.navigateTo(\"https://www.instagram.com/\")"))
        assertTrue("FocusGramApp must enforce Reels session on bottom nav tab click",
            shell.contains("onInterceptTabClick ="))

        val navBar = getFile("src/main/kotlin/com/ujwal/focusgram/app/navigation/NativeBottomNavBar.kt").readText()
        assertTrue("NativeBottomNavBar must support onInterceptTabClick",
            navBar.contains("onInterceptTabClick: ((NavTab) -> Boolean)? = null"))
    }

    @Test
    fun testLoggedOutLandingSplashIsNotBlankedOrMarkedAuthenticated() {
        val fgContent = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        val contentHider = getFile("src/main/assets/scripts/content_hider.js").readText()
        val userScriptMgr = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/UserScriptManager.kt").readText()
        val sessionMgr = getFile("src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt").readText()
        val appClass = getFile("src/main/kotlin/com/ujwal/focusgram/app/FocusGramApp.kt").readText()

        assertTrue(
            "focusgram_content.js must detect logged-out landing buttons even inside <article>",
            fgContent.contains("function hasUnauthenticatedLandingControls()") &&
                fgContent.contains("hasExplicitLoginControls && !hasStrongAuthDom")
        )
        assertFalse(
            "hasAuthenticatedDom must not treat bare <article> on logged-out landing as authenticated",
            fgContent.substringAfter("function hasAuthenticatedDom()").substringBefore("function reportAuthState")
                .contains(", article")
        )
        val authIntervalBlock = fgContent.substringAfter("if (isAuthPage()) {")
            .substringBefore("} else if (isUnauthenticatedLandingSplash())")
        assertTrue(
            "authCheckInterval must check isUnauthenticatedLandingSplash and hasAuthenticatedDom before marking authenticated",
            authIntervalBlock.contains("isUnauthenticatedLandingSplash()") &&
                authIntervalBlock.contains("hasAuthenticatedDom()")
        )
        assertFalse(
            "content_hider.js must not classify 'sign up' buttons as ad CTAs (collapses logged-out landing <article>)",
            contentHider.contains("'sign up'")
        )
        assertFalse(
            "content_hider.js and UserScriptManager auth checks must not treat bare <article> on '/' as authenticated",
            contentHider.substringBefore("if (isAuthPage()) {").contains(", article") ||
                userScriptMgr.substringAfter("var p = (window.location.pathname").substringBefore("Skipping UserScripts")
                    .contains(", article")
        )
        assertTrue(
            "GeckoSessionManager must default isAuthenticated to false and guard script injection on isAuthenticated",
            sessionMgr.contains("var isAuthenticated: Boolean = false") &&
                sessionMgr.contains("if (isAuthenticated && !isAuth)") &&
                sessionMgr.contains("if (isAuthenticated && !isAuthUrl(url))")
        )
        assertTrue(
            "FocusGramApp.onCreate must only preload startup URL when already logged in",
            appClass.contains("!updateNoticePending && !settings.isFirstRun && settings.hasLoggedIn")
        )
    }

    @Test
    fun testReelsCardPositioningAndDuplicateScrollGuards() {
        val fgContent = getFile("src/main/assets/extensions/content-engine/focusgram_content.js").readText()
        val reelsJs = getFile("src/main/assets/reelhistory/reels.js").readText()
        val contentHider = getFile("src/main/assets/scripts/content_hider.js").readText()
        val contentJs = getFile("src/main/assets/extensions/content-engine/content.js").readText()

        val cardCssBlock = fgContent.substringAfter("[data-fg-reel-card],")
            .substringBefore("/* Video scaling:")
        assertFalse(
            "[data-fg-reel-card] CSS must not force position: relative !important (breaks virtualized cards)",
            cardCssBlock.contains("position: relative !important")
        )
        assertFalse(
            "[data-fg-reel-card] CSS must not clamp virtualized wrappers with max-height: 100% !important",
            cardCssBlock.contains("max-height: 100% !important")
        )
        assertTrue(
            "Floating lock must not lock active [data-fg-reel-scroller=\"1\"] vertical scrolling",
            fgContent.contains("html[data-fg-island=\"FLOATING\"] [data-fg-reel-scroller=\"1\"]") &&
                fgContent.contains("overflow-y: auto !important;")
        )
        assertTrue(
            "focusgram_content.js must guard against multi-reel card tagging, transform-deck scroller hijacking, batch-end snap lock, and stuck duplicate counts",
            fgContent.contains("function isTransformReelDeck(") &&
                fgContent.contains("data-fg-reel-deck") &&
                fgContent.contains("function pickBestVisibleReelVideo(") &&
                fgContent.contains("function isReelCardLinkElement(") &&
                fgContent.contains("function isSingleReelCardCandidate(") &&
                fgContent.contains("function hasVisibleCardForCode(") &&
                fgContent.contains("syncReelBatchEndState") &&
                fgContent.contains("data-fg-batch-end") &&
                fgContent.contains("lastTrackedVideoSrc &&\n            currentVideoSrc === lastTrackedVideoSrc") &&
                fgContent.contains("!scrolledEnough")
        )
        assertTrue(
            "reels.js must pick video by visible area and ignore header/applink links",
            reelsJs.contains("visibleHeight + playingBonus") &&
                reelsJs.contains("applink.instagram.com") &&
                reelsJs.contains("a[href$=\"/reels/\"][role=\"link\"]") &&
                reelsJs.contains("div.x1xmf6yo [dir=\"auto\"]") &&
                reelsJs.contains("extractVisibleCaptionText")
        )
        assertTrue(
            "focusgram_content.js must extract author from /username/reels/ and reject UI chrome captions",
            fgContent.contains("function extractReelAuthorFromCard(") &&
                fgContent.contains("function isNonCaptionChromeText(") &&
                fgContent.contains("function getMetaTagReelInfo(") &&
                fgContent.contains("div.x1xmf6yo [dir=\"auto\"]") &&
                fgContent.contains("function extractVisibleCaptionText(")
        )

        val tempDir = java.nio.file.Files.createTempDirectory("reel_history_sanitize").toFile()
        try {
            val history = com.ujwal.focusgram.features.history.ReelHistory(java.io.File(tempDir, "reel_history.json"))
            history.onWatched("DhqjUSaT_Ak", "#gaming", "Likes")
            history.onWatched("DhkHLYyMaF9", "valid_creator", "See details")
            history.onWatched("DhTestMore1", "whatif.physics", "Nobody has ever been inside Uranus.… more")
            val items = history.items.value
            assertEquals("", items.first { it.code == "DhqjUSaT_Ak" }.author)
            assertEquals("", items.first { it.code == "DhqjUSaT_Ak" }.caption)
            assertEquals("valid_creator", items.first { it.code == "DhkHLYyMaF9" }.author)
            assertEquals("", items.first { it.code == "DhkHLYyMaF9" }.caption)
            assertEquals("whatif.physics", items.first { it.code == "DhTestMore1" }.author)
            assertEquals("Nobody has ever been inside Uranus.", items.first { it.code == "DhTestMore1" }.caption)
        } finally {
            tempDir.deleteRecursively()
        }
        assertTrue(
            "reels.js must reject oversized multi-reel cards and ignore stuck URL changes for the same visible video",
            reelsJs.contains("c.scrollHeight > vh * 1.65") &&
                reelsJs.contains("activeVideo === lastVideoEl") &&
                reelsJs.contains("hasVisibleCodeCard(code)")
        )
        assertTrue(
            "Ad-skip in content.js and content_hider.js must require scrollable next reel room",
            contentJs.contains("Math.round(vh * 0.45)") &&
                contentHider.contains("Math.round(vh * 0.45)")
        )

        val adScreen = getFile("src/standard/kotlin/com/ujwal/focusgram/pages/rewarded_ad/AdsterraAdScreen.kt").readText()
        assertFalse(
            "AdsterraAdScreen must not retain the unused timerDone local variable flagged by CodeQL",
            adScreen.contains("val timerDone")
        )
        val nativeFeel = getFile("src/main/assets/scripts/native_feel.js").readText()
        assertTrue(
            "native_feel.js must guard synthetic resize nudge against self-triggering loops",
            nativeFeel.contains("isDispatchingResizeNudge")
        )
        assertTrue(
            "focusgram_content.js and content_hider.js must avoid mid-swipe layout thrashing on Reels",
            fgContent.contains("function isReelGestureActive()") &&
                fgContent.contains("function setAttrIfChanged(") &&
                !fgContent.contains("document.addEventListener('timeupdate'") &&
                contentHider.contains("function isReelsTouchActive()")
        )
    }
}

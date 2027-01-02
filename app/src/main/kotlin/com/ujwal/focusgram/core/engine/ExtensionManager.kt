package com.ujwal.focusgram.core.engine

import android.util.Log
import com.ujwal.focusgram.FocusGramApp
import com.ujwal.focusgram.core.model.FocusSettings
import com.ujwal.focusgram.core.model.IslandMode
import com.ujwal.focusgram.features.followtracker.FollowListType
import com.ujwal.focusgram.features.followtracker.FollowUserSnapshot
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.gecko.util.GeckoBundle
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

/**
 * Bridges between native Android settings and the bundled FocusGram Content Engine
 * content script over GeckoView WebExtension messaging ports.
 */
class ExtensionManager(private val runtime: GeckoRuntime) {

    private val _isContentBlockerActive = MutableStateFlow(false)
    val isContentBlockerActive: StateFlow<Boolean> = _isContentBlockerActive.asStateFlow()

    private val contentBlockerInitializationMutex = Mutex()
    private var contentBlockerExtension: WebExtension? = null
    private val activePorts = java.util.concurrent.CopyOnWriteArrayList<WebExtension.Port>()
    private var activePort: WebExtension.Port?
        get() = activePorts.firstOrNull()
        set(value) {
            if (value != null && !activePorts.contains(value)) activePorts.add(value)
        }
    private var cachedSettings: FocusSettings = FocusSettings()

    @Volatile
    private var lastCopiedText: String = ""
    @Volatile
    private var lastCopyTimestamp: Long = 0L

    var onOpenSettings: (() -> Unit)? = null
    var onInputFocused: ((Boolean) -> Unit)? = null
    var onBioInputFocused: ((Boolean) -> Unit)? = null
    var onUrlChanged: ((String) -> Unit)? = null
    var onModalOrChatActive: ((Boolean) -> Unit)? = null
    var onThemeChanged: ((String) -> Unit)? = null
    var onReelViewed: ((url: String, title: String, author: String, thumbnail: String) -> Unit)? = null
    var onReelMeta: ((url: String, title: String, author: String) -> Unit)? = null
    var onDownloadRequested: ((url: String, filename: String) -> Unit)? = null
    var onDownloadError: ((error: String) -> Unit)? = null
    var onDownloadStarted: ((filename: String) -> Unit)? = null
    var onAuthStateChanged: ((isAuthenticated: Boolean, isAuthPage: Boolean) -> Unit)? = null
    var onThreadUsernameMapped: ((threadId: String, usernames: List<String>) -> Unit)? = null
    var onToggleChatLock: ((threadId: String, username: String?) -> Unit)? = null
    var onRequestUnlockChat: ((threadId: String, username: String?, targetUrl: String?) -> Unit)? = null
    var onDmReceived: ((threadId: String, sender: String, snippet: String) -> Unit)? = null
    var onDmBadgeCountChanged: ((count: Int) -> Unit)? = null
    var onFollowListBatch: ((String, FollowListType, String, Boolean, Boolean, List<FollowUserSnapshot>) -> Unit)? = null
    var onFollowAvatarsHydrated: ((String, Long, Map<String, String>) -> Unit)? = null

    /**
     * Background scripts use the extension-level delegate; content scripts use a
     * delegate attached to the specific GeckoSession. Both routes intentionally
     * share one handler so the headless DM watcher can deliver directly to Android
     * if its extension background page is not ready yet.
     */
    private val nativeMessageDelegate = createNativeMessageDelegate(isBackgroundDmSession = false)
    private val backgroundDmMessageDelegate = createNativeMessageDelegate(isBackgroundDmSession = true)

    private fun createNativeMessageDelegate(isBackgroundDmSession: Boolean): WebExtension.MessageDelegate {
        return object : WebExtension.MessageDelegate {
            override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
                val action = (message as? JSONObject)?.optString("action")
                    ?: (message as? String)?.let { try { JSONObject(it).optString("action") } catch (_: Exception) { null } }
                Log.d(TAG, "onMessage from $nativeApp: action=$action")
                handleIncomingMessage(message, isBackgroundDmSession = isBackgroundDmSession)
                if (action == "getSettings") {
                    val response = JSONObject()
                        .put("status", "ok")
                        .put("action", "updateSettings")
                        .put("settings", buildSettingsJson(cachedSettings))
                        .put("revealMode", cachedSettings.unblurMode)
                    val bundle = try { GeckoBundle.fromJSONObject(response) } catch (_: Exception) { null }
                    return bundle?.let { GeckoResult.fromValue(it) }
                }
                return null
            }

            override fun onConnect(port: WebExtension.Port) {
                Log.i(TAG, "WebExtension native port connected: ${port.name}")
                if (!activePorts.contains(port)) {
                    activePorts.add(port)
                }
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, p: WebExtension.Port) {
                        val action = (message as? JSONObject)?.optString("action")
                            ?: (message as? String)?.let { try { JSONObject(it).optString("action") } catch (_: Exception) { null } }
                        Log.d(TAG, "onPortMessage action: $action")
                        handleIncomingMessage(message, sourcePort = p, isBackgroundDmSession = isBackgroundDmSession)
                    }

                    override fun onDisconnect(p: WebExtension.Port) {
                        Log.i(TAG, "WebExtension port disconnected: ${p.name}")
                        activePorts.remove(p)
                    }
                })
                sendSettingsToPort(port, cachedSettings)
                try {
                    port.postMessage(JSONObject().put("revealMode", cachedSettings.unblurMode))
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to send initial revealMode to port: ${e.message}", e)
                }
            }
        }
    }

    /**
     * Installs and activates built-in content blocking and FocusGram controller from APK assets.
     */
    suspend fun initializeContentBlocker(): Result<WebExtension> = contentBlockerInitializationMutex.withLock {
        contentBlockerExtension?.let { return@withLock Result.success(it) }
        try {
            Log.i(TAG, "Mounting built-in Content Blocker WebExtension from assets...")
            val extension = try {
                val ext = runtime.webExtensionController
                    .ensureBuiltIn(CONTENT_BLOCKER_ASSET_URI, CONTENT_BLOCKER_EXTENSION_ID)
                    .await()
                if (ext != null) {
                    try {
                        runtime.webExtensionController.update(ext).await()
                    } catch (_: Exception) {}
                }
                ext
            } catch (e: Exception) {
                Log.w(TAG, "ensureBuiltIn fallback to installBuiltIn: ${e.message}")
                runtime.webExtensionController
                    .installBuiltIn(CONTENT_BLOCKER_ASSET_URI)
                    .await()
            }

            if (extension != null) {
                try {
                    runtime.webExtensionController
                        .enable(extension, org.mozilla.geckoview.WebExtensionController.EnableSource.USER)
                        .await()
                } catch (_: Exception) {}
                contentBlockerExtension = extension
                _isContentBlockerActive.value = true
                setupMessageDelegate(extension)
                Log.i(TAG, "✓ Content Blocker successfully initialized and active! (ID: ${extension.id})")
                Result.success(extension)
            } else {
                val errorMsg = "WebExtensionController returned null extension instance"
                Log.e(TAG, errorMsg)
                _isContentBlockerActive.value = false
                Result.failure(IllegalStateException(errorMsg))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to mount Content Blocker WebExtension: ${e.message}", e)
            _isContentBlockerActive.value = false
            Result.failure(e)
        }
    }


    private fun setupMessageDelegate(extension: WebExtension) {
        extension.setMessageDelegate(nativeMessageDelegate, "focusgram")
    }

    /** Enables native messages originating from content scripts in [session]. */
    fun attachContentMessageDelegate(session: GeckoSession, isBackgroundDmSession: Boolean = false) {
        val extension = contentBlockerExtension ?: return
        try {
            val delegate = if (isBackgroundDmSession) backgroundDmMessageDelegate else nativeMessageDelegate
            session.webExtensionController.setMessageDelegate(extension, delegate, "focusgram")
            Log.i(TAG, "Attached content-script native message delegate to GeckoSession (bgDm=$isBackgroundDmSession)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed attaching content-script message delegate: ${e.message}", e)
        }
    }

    private fun handleIncomingMessage(
        message: Any,
        sourcePort: WebExtension.Port? = null,
        isBackgroundDmSession: Boolean = false
    ) {
        val json = when (message) {
            is JSONObject -> message
            is String -> try { JSONObject(message) } catch (_: Exception) { null }
            else -> null
        } ?: return

        val action = json.optString("action")
        // Background headless DM sessions must never overwrite foreground auth, route, or modal UI state.
        if (isBackgroundDmSession && action !in BACKGROUND_DM_ALLOWED_ACTIONS) {
            return
        }

        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        when (action) {
            "openSettings" -> {
                Log.i(TAG, "Received openSettings request from Instagram web")
                mainHandler.post { onOpenSettings?.invoke() }
            }
            "inputFocused" -> {
                val focused = json.optBoolean("focused", false)
                Log.d(TAG, "Received inputFocused from Instagram web: $focused")
                mainHandler.post { onInputFocused?.invoke(focused) }
            }
            "bioInputFocused" -> {
                val focused = json.optBoolean("focused", false)
                Log.d(TAG, "Received bioInputFocused from Instagram web: $focused")
                mainHandler.post { onBioInputFocused?.invoke(focused) }
            }
            "urlChanged" -> {
                val url = json.optString("url")
                // Never let background DM listener session contaminate foreground Compose UI navigation
                if (url.isNotEmpty() && !url.contains("focusgram_bg_dm=1")) {
                    Log.d(TAG, "Received urlChanged from Instagram web")
                    mainHandler.post { onUrlChanged?.invoke(url) }
                }
            }
            "modalOrChatActive" -> {
                val active = json.optBoolean("active", false)
                Log.d(TAG, "Received modalOrChatActive from Instagram web: $active")
                mainHandler.post { onModalOrChatActive?.invoke(active) }
            }
            "themeChanged" -> {
                val theme = json.optString("theme", "dark")
                Log.d(TAG, "Received themeChanged from Instagram web: $theme")
                mainHandler.post { onThemeChanged?.invoke(theme) }
            }
            "reelViewed", "reelWatched" -> {
                val reelObj = json.optJSONObject("reel")
                var code = json.optString("code", "").trim()
                if (code.isBlank() && reelObj != null) {
                    code = reelObj.optString("code", "").trim()
                }
                var url = reelObj?.optString("url")?.takeIf { it.isNotBlank() } ?: json.optString("url", "")
                val rawCaption = reelObj?.optString("caption")?.takeIf { it.isNotBlank() } ?: json.optString("caption", "")
                val rawTitle = reelObj?.optString("title")?.takeIf { it.isNotBlank() } ?: json.optString("title", "")
                val title = when {
                    rawCaption.isNotBlank() -> rawCaption
                    rawTitle.isNotBlank() && !rawTitle.equals("Instagram Reel", ignoreCase = true) -> rawTitle
                    else -> ""
                }
                val rawAuthor = reelObj?.optString("author")?.takeIf { it.isNotBlank() } ?: json.optString("author", "")
                val author = if (rawAuthor.equals("Instagram Creator", ignoreCase = true)) "" else rawAuthor
                val thumbnail = reelObj?.optString("thumbnailUrl")?.takeIf { it.isNotBlank() } ?: json.optString("thumbnailUrl", "")

                if (url.isBlank() && code.isNotBlank()) {
                    url = if (code.startsWith("reel_")) "https://www.instagram.com/${code.removePrefix("reel_")}/" else "https://www.instagram.com/reel/$code/"
                }

                if (url.isNotBlank()) {
                    val isMeta = json.optString("type") == "meta"
                    Log.d(TAG, "Received reelWatched: isMeta=$isMeta")
                    mainHandler.post {
                        if (isMeta) {
                            onReelMeta?.invoke(url, title, author)
                        } else {
                            onReelViewed?.invoke(url, title, author, thumbnail)
                        }
                    }
                }
            }
            "downloadStarted" -> {
                val filename = json.optString("filename")
                Log.d(TAG, "Received downloadStarted from web: filename=$filename")
                mainHandler.post {
                    onDownloadStarted?.invoke(filename)
                }
            }
            "clipboardCopy" -> {
                val text = json.optString("text")
                if (text.isNotBlank()) {
                    Log.i(TAG, "Received clipboardCopy from web (${text.length} chars)")
                    mainHandler.post {
                        try {
                            val context = FocusGramApp.instance
                            val settings = context.settingsRepository.getSettingsSync()
                            val finalText = if (settings.sanitizeLinks) {
                                com.ujwal.focusgram.core.utils.NetworkUtils.sanitizeText(text)
                            } else {
                                text
                            }
                            if (com.ujwal.focusgram.core.utils.NetworkUtils.isBareInstagramRootUrl(finalText)) {
                                Log.w(TAG, "Suppressed bare Instagram root URL clipboard write")
                                return@post
                            }
                            // Suppress duplicate toasts when rapid sequential events fire for the same copy action
                            if (!com.ujwal.focusgram.core.utils.ClipboardDebouncer.shouldCopy(finalText)) {
                                return@post
                            }

                            val isSingleUrl = (finalText.startsWith("http://") || finalText.startsWith("https://")) && !finalText.contains("\n") && !finalText.contains(" ")
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText(if (isSingleUrl) "Instagram" else "Text", finalText)
                            clipboard.setPrimaryClip(clip)
                            val toastMsg = if (isSingleUrl) "Link copied to clipboard" else "Copied to clipboard"
                            android.widget.Toast.makeText(context, toastMsg, android.widget.Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed writing copied text to clipboard: ${e.message}")
                        }
                    }
                }
            }
            "downloadMedia" -> {
                val mediaUrl = json.optString("url")
                val filename = json.optString("filename")
                val error = json.optString("error")
                Log.d(TAG, "Received downloadMedia from web: filename=$filename, error=$error")
                mainHandler.post {
                    if (mediaUrl.isNotBlank()) {
                        onDownloadRequested?.invoke(mediaUrl, filename)
                    } else if (error.isNotBlank()) {
                        onDownloadError?.invoke(error)
                    }
                }
            }
            "authStateChanged" -> {
                val url = json.optString("url", "")
                if (url.contains("focusgram_bg_dm=1")) return
                val isAuthenticated = json.optBoolean("isAuthenticated", true)
                val isAuthPage = json.optBoolean("isAuthPage", false)
                Log.d(TAG, "Received authStateChanged from web: isAuthenticated=$isAuthenticated, isAuthPage=$isAuthPage")
                mainHandler.post {
                    onAuthStateChanged?.invoke(isAuthenticated, isAuthPage)
                }
            }
            "threadUsernameMapped" -> {
                val threadId = json.optString("threadId")
                val usernamesArr = json.optJSONArray("usernames")
                val singleUser = json.optString("username").takeIf { it.isNotBlank() }
                val displayName = json.optString("displayName").takeIf { it.isNotBlank() }
                val list = mutableListOf<String>()
                if (usernamesArr != null) {
                    for (i in 0 until usernamesArr.length()) {
                        val u = usernamesArr.optString(i)
                        if (u.isNotBlank()) list.add(u)
                    }
                }
                if (singleUser != null && !list.contains(singleUser)) {
                    list.add(0, singleUser)
                }
                if (displayName != null && !list.contains(displayName)) {
                    list.add(displayName)
                }
                if (threadId.isNotBlank()) {
                    Log.d(TAG, "Received threadUsernameMapped from web")
                    mainHandler.post {
                        onThreadUsernameMapped?.invoke(threadId, list)
                    }
                }
            }
            "requestUnlockChat" -> {
                val threadId = json.optString("threadId")
                val username = json.optString("username").takeIf { it.isNotBlank() }
                val targetUrl = json.optString("targetUrl").takeIf { it.isNotBlank() }
                if (threadId.isNotBlank()) {
                    Log.d(TAG, "Received requestUnlockChat from web")
                    mainHandler.post {
                        onRequestUnlockChat?.invoke(threadId, username, targetUrl)
                    }
                }
            }
            "toggleChatLock" -> {
                val threadId = json.optString("threadId")
                val username = json.optString("username").takeIf { it.isNotBlank() }
                if (threadId.isNotBlank()) {
                    Log.d(TAG, "Received toggleChatLock from web")
                    mainHandler.post {
                        onToggleChatLock?.invoke(threadId, username)
                    }
                }
            }
            "dmReceived" -> {
                val threadId = json.optString("threadId")
                val sender = json.optString("sender")
                val snippet = json.optString("snippet")
                val messageCount = json.optInt("messageCount", 1)
                val messageCountStr = json.optString("messageCountStr", "")
                val messageTime = json.optString("messageTime", "")
                // Never log private sender names or snippet contents to logcat
                Log.d(TAG, "Received incoming direct message notification event")
                mainHandler.post {
                    onDmReceived?.invoke(threadId, sender, snippet)
                    try {
                        com.ujwal.focusgram.feature.notifications.DmNotificationManager
                            .getInstance(com.ujwal.focusgram.FocusGramApp.instance)
                            .onDmReceived(
                                threadId = threadId,
                                sender = sender,
                                snippet = snippet,
                                messageCount = messageCount,
                                messageCountStr = messageCountStr,
                                messageTime = messageTime
                            )
                    } catch (e: Exception) {
                        Log.e(TAG, "Error routing incoming DM to DmNotificationManager: ${e.message}", e)
                    }
                }
            }
            "dmWatcherReady" -> {
                // Privacy-safe diagnostics: do not log any Instagram content.
                Log.i(TAG, "DM watcher content script is ready: path=${json.optString("path")}")
            }
            "dmWatcherStatus" -> {
                // Privacy-safe diagnostics to identify DOM-selector vs bridge issues.
                Log.i(
                    TAG,
                    "DM watcher scan: path=${json.optString("path")}, candidates=" +
                        "${json.optInt("candidateCount", 0)}, unread=${json.optInt("unreadDetected", 0)}"
                )
            }
            "dmBadgeCountChanged" -> {
                val count = json.optInt("unreadCount", 0)
                Log.d(TAG, "Received dmBadgeCountChanged from web: count=$count")
                mainHandler.post {
                    onDmBadgeCountChanged?.invoke(count)
                    try {
                        com.ujwal.focusgram.feature.notifications.DmNotificationManager
                            .getInstance(com.ujwal.focusgram.FocusGramApp.instance)
                            .onBadgeCountChanged(count)
                    } catch (e: Exception) {
                        Log.e(TAG, "Error routing badge count to DmNotificationManager: ${e.message}", e)
                    }
                }
            }
            "dmThreadRead" -> {
                val threadId = json.optString("threadId")
                val sender = json.optString("sender")
                mainHandler.post {
                    try {
                        val manager = com.ujwal.focusgram.feature.notifications.DmNotificationManager
                            .getInstance(com.ujwal.focusgram.FocusGramApp.instance)
                        if (threadId.isNotBlank()) {
                            manager.cancelNotificationForThread(threadId)
                        }
                        if (sender.isNotBlank()) {
                            manager.cancelNotificationForThread(sender)
                        }
                    } catch (_: Exception) {}
                }
            }
            "dmAllThreadsRead" -> {
                mainHandler.post {
                    try {
                        com.ujwal.focusgram.feature.notifications.DmNotificationManager
                            .getInstance(com.ujwal.focusgram.FocusGramApp.instance)
                            .cancelAllDmNotifications()
                    } catch (_: Exception) {}
                }
            }
            "followListBatch" -> {
                val pageUsername = json.optString("pageUsername", "").trim()
                val listType = FollowListType.fromRaw(json.optString("listType", ""))
                val targetIgId = json.optString("targetIgId", "").trim()
                val usersArray = json.optJSONArray("users")
                if (pageUsername.isNotBlank() && listType != null) {
                    val users = ArrayList<FollowUserSnapshot>(usersArray?.length() ?: 0)
                    if (usersArray != null) {
                        for (i in 0 until usersArray.length()) {
                            val user = usersArray.optJSONObject(i) ?: continue
                            val userId = user.optString("userId", "").trim()
                            if (userId.isNotBlank()) {
                                users.add(FollowUserSnapshot(
                                    userId = userId,
                                    username = user.optString("username", ""),
                                    fullName = user.optString("fullName", ""),
                                    profilePicUrl = user.optString("profilePicUrl", ""),
                                    isVerified = user.optBoolean("isVerified", false)
                                ))
                            }
                        }
                    }
                    if (com.ujwal.focusgram.BuildConfig.DEBUG) {
                        Log.d(TAG, "Follow Insights native bridge received type=${listType.pathSegment}, users=${users.size}, first=${json.optBoolean("isFirstPage", false)}, hasMore=${json.optBoolean("hasMore", false)}")
                    }
                    mainHandler.post {
                        onFollowListBatch?.invoke(
                            pageUsername, listType, targetIgId,
                            json.optBoolean("hasMore", false),
                            json.optBoolean("isFirstPage", false), users
                        )
                    }
                } else if (com.ujwal.focusgram.BuildConfig.DEBUG) {
                    Log.d(TAG, "Follow Insights batch rejected: invalid route metadata")
                }
            }
            "followAvatarsHydrated" -> {
                val targetKey = json.optString("targetKey", "")
                val checkedAt = json.optLong("checkedAt", 0L)
                val avatars = json.optJSONObject("avatars")
                if (targetKey.isNotBlank() && avatars != null) {
                    val mapped = LinkedHashMap<String, String>()
                    val keys = avatars.keys()
                    while (keys.hasNext()) {
                        val userId = keys.next()
                        val data = avatars.optString(userId, "")
                        if (userId.isNotBlank() && data.startsWith("data:image/")) mapped[userId] = data
                    }
                    if (mapped.isNotEmpty()) mainHandler.post { onFollowAvatarsHydrated?.invoke(targetKey, checkedAt, mapped) }
                }
            }
            "getSettings" -> {
                sourcePort?.let { sendSettingsToPort(it, cachedSettings) } ?: broadcastSettings(cachedSettings)
            }
        }
    }

    /**
     * Broadcasts updated FocusSettings to the WebExtension background & content scripts.
     */
    fun broadcastSettings(settings: FocusSettings) {
        cachedSettings = settings
        for (port in activePorts) {
            sendSettingsToPort(port, settings)
        }
    }

    fun buildSettingsJson(settings: FocusSettings): JSONObject {
        return JSONObject().apply {
            put("noAds", settings.noAds)
            put("noStories", settings.noStories)
            put("noReels", settings.noReels)
            put("hideFeedPosts", settings.hideFeedPosts)
            put("blurExplore", settings.blurExplore)
            put("blurReels", settings.blurReels)
            put("blurFeed", settings.blurFeed)
            put("tapToUnblur", settings.tapToUnblur)
            put("requireLongPress", settings.requireLongPress)
            put("unblurMode", settings.unblurMode)
            put("hideLikeCounts", settings.hideLikeCounts)
            put("hideFollowerCounts", settings.hideFollowerCounts)
            put("hideSuggestedPosts", settings.hideSuggestedPosts)
            put("hideShopTab", settings.hideShopTab)
            put("hideNotesTray", settings.hideNotesTray)
            put("noAutoplay", settings.noAutoplay)
            put("grayscale", settings.isGrayscaleActive())
            put("minimalMode", settings.minimalModeEnabled)
            put("videoDownloadEnabled", settings.videoDownloadEnabled)
            put("portraitOnly", settings.portraitOnly)
            put("storySearchEnabled", settings.storySearchEnabled)
            put("customBioFontsEnabled", settings.customBioFontsEnabled)
            put("followTrackerEnabled", settings.followTrackerEnabled)
            put("dmExtendedFileUploadEnabled", settings.dmExtendedFileUploadEnabled)
            put("sanitizeLinks", settings.sanitizeLinks)
            put("debugLogs", com.ujwal.focusgram.BuildConfig.DEBUG)
            put("ghostModeEnabled", settings.ghostModeEnabled)
            put("ghostHideStorySeen", settings.ghostHideStorySeen)
            put("ghostHideDirectSeen", settings.ghostHideDirectSeen)
            put("ghostHideTypingIndicator", settings.ghostHideTypingIndicator)

            put("dmNotificationsEnabled", settings.dmNotificationsEnabled)
            put("dmNotificationPreview", settings.dmNotificationPreview)

            put("chatLockMode", settings.chatLockMode)
            put("chatLockAll", settings.chatLockAll)
            put("lockedChatIds", JSONArray(settings.lockedChatIds.toList()))
            put("lockedChatUsernames", JSONObject(settings.lockedChatUsernames))
        }
    }

    private fun sendSettingsToPort(port: WebExtension.Port, settings: FocusSettings) {
        try {
            val settingsJson = buildSettingsJson(settings)

            val msg = JSONObject().apply {
                put("action", "updateSettings")
                put("settings", settingsJson)
                put("revealMode", settings.unblurMode)
            }
            port.postMessage(msg)
            Log.d(TAG, "Broadcast settings to WebExtension port: noAds=${settings.noAds}, ghost=${settings.ghostModeEnabled}, chatLockAll=${settings.chatLockAll}, lockedChats=${settings.lockedChatIds.size}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send settings to WebExtension port", e)
        }
    }

    private fun postToAllPorts(msg: JSONObject) {
        for (port in activePorts) {
            try {
                port.postMessage(msg)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to post message to port ${port.name}: ${e.message}")
            }
        }
    }

    /**
     * Informs WebExtension content script that a locked chat has successfully been unlocked.
     */
    fun notifyChatUnlocked(threadId: String, isAll: Boolean = false) {
        try {
            val msg = JSONObject().apply {
                put("action", "unlockChat")
                put("threadId", threadId)
                put("all", isAll)
            }
            postToAllPorts(msg)
            Log.d(TAG, "Sent unlockChat to WebExtension ports: threadId=$threadId, all=$isAll")
        } catch (e: Exception) {
            Log.e(TAG, "Failed sending unlockChat to WebExtension", e)
        }
    }

    /**
     * Informs WebExtension content script that a conversation has been locked.
     */
    fun notifyChatLocked(threadId: String) {
        try {
            val msg = JSONObject().apply {
                put("action", "lockChat")
                put("threadId", threadId)
            }
            postToAllPorts(msg)
            Log.d(TAG, "Sent lockChat to WebExtension ports: threadId=$threadId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed sending lockChat to WebExtension", e)
        }
    }

    /**
     * Updates feed post reveal mode ("tap" or "hold") in the running content script.
     */
    fun setRevealMode(mode: String) {
        try {
            val msg = JSONObject().apply {
                put("action", "revealMode")
                put("revealMode", mode)
            }
            postToAllPorts(msg)
            Log.d(TAG, "Sent revealMode('$mode') to WebExtension ports")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send revealMode to ports: ${e.message}", e)
        }
    }

    /**
     * Directs the in-page content script to navigate via client-side History pushState.
     */
    fun navigateSpa(path: String) {
        try {
            val msg = JSONObject().apply {
                put("action", "navigateSpa")
                put("path", path)
            }
            postToAllPorts(msg)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send navigateSpa to ports", e)
        }
    }

    /**
     * Navigates to the current user's profile without reloading the page.
     */
    fun openProfileSpa() {
        go("profile")
    }

    fun resetFollowTrackerBuffer() {
        postToAllPorts(JSONObject().put("action", "followTrackerReset"))
    }

    fun hydrateFollowAvatars(targetKey: String, checkedAt: Long, users: List<FollowUserSnapshot>) {
        val items = JSONArray()
        users.filter { it.avatarData.isBlank() && it.profilePicUrl.startsWith("https://") }
            .distinctBy { it.userId }
            .forEach { user -> items.put(JSONObject().put("userId", user.userId).put("url", user.profilePicUrl)) }
        if (items.length() == 0) return
        postToAllPorts(JSONObject().apply {
            put("action", "hydrateFollowAvatars")
            put("targetKey", targetKey)
            put("checkedAt", checkedAt)
            put("items", items)
        })
    }

    /**
     * Simulates a user click on Instagram's internal navigation anchor.
     *
     * @param target One of "home", "search", "reels", "dm", "profile".
     */
    fun go(target: String) {
        try {
            val msg = JSONObject().apply {
                put("action", "nav")
                put("nav", target)
            }
            postToAllPorts(msg)
            Log.d(TAG, "Sent go('$target') to WebExtension ports")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send go to ports: ${e.message}", e)
        }
    }

    /**
     * Triggers post/story creation or camera dialog in Instagram Web.
     */
    fun triggerCreate() {
        try {
            val msg = JSONObject().apply {
                put("action", "triggerCreate")
            }
            postToAllPorts(msg)
            Log.d(TAG, "Sent triggerCreate to WebExtension ports")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send triggerCreate to ports: ${e.message}", e)
        }
    }

    /**
     * Signals navigation layout changes so the content script adjusts document body padding.
     */
    fun setIslandMode(mode: IslandMode) {
        try {
            val msg = JSONObject().apply {
                put("action", "setIslandMode")
                put("island", mode.name)
            }
            postToAllPorts(msg)
            Log.d(TAG, "Sent setIslandMode(${mode.name}) to WebExtension ports")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send setIslandMode to ports: ${e.message}", e)
        }
    }

    suspend fun setContentBlockerEnabled(enabled: Boolean) {
        _isContentBlockerActive.value = enabled
        cachedSettings = cachedSettings.copy(noAds = enabled)
        broadcastSettings(cachedSettings)
        Log.i(TAG, "Content ad-blocker dynamic state updated: noAds=$enabled")
    }

    /**
     * Requests the content script to extract and report the active Reel video source URL.
     */
     fun triggerReelDownload() {
         try {
             val msg = JSONObject().apply {
                 put("action", "requestReelDownload")
             }
             postToAllPorts(msg)
             Log.d(TAG, "Sent requestReelDownload to WebExtension ports")
         } catch (e: Exception) {
             Log.e(TAG, "Failed to send requestReelDownload to ports: ${e.message}", e)
         }
     }

    /**
     * Sends the selected Unicode character style to the content script for in-place text styling.
     */
     fun setBioStyle(style: String) {
         try {
             val msg = JSONObject().apply {
                 put("action", "setBioStyle")
                 put("style", style)
             }
             postToAllPorts(msg)
             Log.d(TAG, "Sent setBioStyle ($style) to WebExtension ports")
         } catch (e: Exception) {
             Log.e(TAG, "Failed to send setBioStyle to ports: ${e.message}", e)
         }
     }

    companion object {
        private const val TAG = "ExtensionManager"
        const val CONTENT_BLOCKER_EXTENSION_ID = "focusgram@ujwal.name.np"
        const val CONTENT_BLOCKER_ASSET_URI = "resource://android/assets/extensions/content-engine/"
        private val BACKGROUND_DM_ALLOWED_ACTIONS = setOf(
            "dmReceived",
            "dmWatcherReady",
            "dmWatcherStatus",
            "dmBadgeCountChanged",
            "dmThreadRead",
            "dmAllThreadsRead",
            "getSettings"
        )
    }
}

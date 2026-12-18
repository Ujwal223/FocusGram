package com.ujwal.focusgram.core.utils

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

data class DownloadProgressState(
    val isDownloading: Boolean = false,
    val progress: Float = 0f, // 0f to 1f
    val filename: String = "",
    val isCompleted: Boolean = false,
    val isFailed: Boolean = false
)

/**
 * Handles media downloads using Android's system [DownloadManager] and [MediaStore].
 *
 * Saves directly into the public Downloads directory without intermediate server relays.
 */
object MediaDownloadHelper {
    private const val TAG = "MediaDownloadHelper"

    private val _downloadProgressFlow = MutableStateFlow(DownloadProgressState())
    val downloadProgressFlow: StateFlow<DownloadProgressState> = _downloadProgressFlow.asStateFlow()

    private val helperScope = CoroutineScope(Dispatchers.IO)
    private var progressJob: Job? = null

    private var lastDownloadUrl: String = ""
    private var lastDownloadTimestamp: Long = 0L

    /**
     * Identifies video URLs.
     *
     * Note: Avoid matching "/v/" alone, as Meta's image CDNs also use "/v/t51" in photo paths.
     */
    fun detectIsVideo(url: String, filename: String = ""): Boolean {
        val lowerUrl = url.lowercase()
        val lowerFile = filename.lowercase()
        if (lowerUrl.contains(".jpg") || lowerUrl.contains(".jpeg") || lowerUrl.contains(".png") ||
            lowerUrl.contains(".webp") || lowerUrl.contains("dst-jpg") || lowerUrl.contains("dst-png") ||
            lowerUrl.contains("dst-webp") || lowerUrl.startsWith("data:image") ||
            lowerFile.endsWith(".jpg") || lowerFile.endsWith(".jpeg") ||
            lowerFile.endsWith(".png") || lowerFile.endsWith(".webp")
        ) {
            return false
        }
        if (lowerUrl.contains(".mp4") || lowerUrl.contains(".webm") || lowerUrl.contains("video_dashinit") ||
            lowerUrl.contains("/v/t50.") || lowerUrl.contains("/v/t16.") ||
            lowerUrl.startsWith("data:video") || lowerFile.endsWith(".mp4")
        ) {
            return true
        }
        return false
    }

    /**
     * Normalizes output filename format: `@<author> - Focusgram[slide].<ext>`.
     */
    fun formatTargetFilename(rawFilename: String, isVideo: Boolean): String {
        val extension = if (isVideo) "mp4" else "jpg"
        var clean = rawFilename.trim()

        // DM attachment names already encode the actual response format. Preserve
        // them instead of rewriting PNG/WebP/GIF files as generic JPG downloads.
        if (clean.startsWith("focusgram_dm_", ignoreCase = true) || clean.startsWith("dm_", ignoreCase = true)) {
            val safeDmName = clean
                .replace(Regex("[/\\\\:*?\"<>|\\r\\n]"), "_")
                .trim()
                .trim('.')
                .take(120)
                .ifBlank { "focusgram_dm_file" }
            return if (safeDmName.substringAfterLast('.', "").matches(Regex("[a-zA-Z0-9]{1,8}"))) {
                safeDmName
            } else {
                "$safeDmName.$extension"
            }
        }

        if (clean.endsWith(".mp4", ignoreCase = true) || clean.endsWith(".jpg", ignoreCase = true) ||
            clean.endsWith(".jpeg", ignoreCase = true) || clean.endsWith(".png", ignoreCase = true)
        ) {
            clean = clean.substringBeforeLast('.')
        }

        var slideSuffix = ""
        val slideMatch = Regex("_(\\d+)$").find(clean)
        if (slideMatch != null) {
            slideSuffix = "_" + slideMatch.groupValues[1]
            clean = clean.removeSuffix(slideSuffix)
        }

        val authorName = when {
            clean.startsWith("@") -> clean.removePrefix("@").substringBefore(" - ").substringBefore('_').trim()
            clean.contains(" - Focusgram", ignoreCase = true) -> {
                val idx = clean.indexOf(" - Focusgram", ignoreCase = true)
                if (idx != -1) clean.substring(0, idx).trim().removePrefix("@") else ""
            }
            clean.startsWith("instagram_", ignoreCase = true) -> ""
            clean.startsWith("Focusgram", ignoreCase = true) -> ""
            clean.isNotBlank() -> clean.substringBefore('_').trim().removePrefix("@")
            else -> ""
        }

        val sanitizedAuthor = authorName
            .replace(Regex("[^a-zA-Z0-9._-]"), "")
            .take(13)
            .ifBlank { "Focusgram" }

        val prefix = if (sanitizedAuthor.equals("Focusgram", ignoreCase = true)) "@Focusgram" else "@$sanitizedAuthor"
        return "$prefix - Focusgram$slideSuffix.$extension"
    }

    private val CUSTOM_FILE_EXTENSIONS = setOf(
        "docx", "json", "csv", "md", "html", "htm", "pdf", "pptx", "xlsx",
        "avi", "mov", "ogg", "ogv", "wmv", "mp3", "wav", "oga",
        "m4a", "aac", "opus", "weba", "flac",
        "odt", "ods", "odp", "gif", "bin", "cff", "otf", "ttf", "sfd",
        "woff", "woff2", "epub", "pdb", "snb", "lrf", "mobi", "fb2",
        "azw3", "cpp", "c", "test", "sql", "txt", "zip"
    )

    private val CUSTOM_MIME_FALLBACKS = mapOf(
        "md" to "text/markdown",
        "json" to "application/json",
        "csv" to "text/csv",
        "sql" to "application/sql",
        "cpp" to "text/x-c++src",
        "c" to "text/x-csrc",
        "test" to "text/plain",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "opus" to "audio/opus",
        "weba" to "audio/webm",
        "flac" to "audio/flac",
        "epub" to "application/epub+zip",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "sfd" to "application/octet-stream",
        "cff" to "application/octet-stream",
        "pdb" to "application/octet-stream",
        "snb" to "application/octet-stream",
        "lrf" to "application/octet-stream",
        "mobi" to "application/x-mobipocket-ebook",
        "fb2" to "application/x-fictionbook+xml",
        "azw3" to "application/vnd.amazon.ebook",
        "bin" to "application/octet-stream"
    )

    /**
     * Extracts a filename from Content-Disposition headers or falls back to the URL path.
     */
    fun extractFilenameFromHeaders(contentDisposition: String?, url: String): String {
        if (!contentDisposition.isNullOrBlank()) {
            val utf8Match = Regex("filename\\*=\\s*(?:UTF-8|utf-8)''([^;\\r\\n]+)").find(contentDisposition)
            if (utf8Match != null) {
                val decoded = try { Uri.decode(utf8Match.groupValues[1].trim().trim('"')) } catch (_: Exception) { "" }
                if (decoded.isNotBlank()) return decoded
            }
            val plainMatch = Regex("filename=\"?([^\";\\r\\n]+)\"?").find(contentDisposition)
            if (plainMatch != null) {
                val name = plainMatch.groupValues[1].trim()
                if (name.isNotBlank()) return name
            }
        }
        val uri = try { Uri.parse(url) } catch (_: Exception) { null }
        val seg = uri?.lastPathSegment?.trim().orEmpty()
        return if (seg.isNotBlank() && seg.contains('.')) seg else "focusgram_attachment"
    }

    /**
     * Detects non-post/reel attachments (documents, audio, fonts, e-books, code, archives)
     * whose original filename and MIME type should be preserved instead of normalized to `.jpg`/`.mp4`.
     */
    fun isCustomDocumentDownload(url: String, filename: String = "", mimeType: String? = null): Boolean {
        val lowerMime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (lowerMime.isNotBlank() && !lowerMime.startsWith("image/") && !lowerMime.startsWith("video/")) {
            return true
        }
        val lowerFile = filename.lowercase().substringBefore('?').substringBefore('#')
        val extFromFile = lowerFile.substringAfterLast('.', "")
        if (extFromFile in CUSTOM_FILE_EXTENSIONS) return true

        val lowerUrl = url.lowercase()
        if (lowerUrl.startsWith("data:") && !lowerUrl.startsWith("data:image/") && !lowerUrl.startsWith("data:video/")) {
            return true
        }
        if (lowerUrl.startsWith("data:image/gif")) {
            return true
        }
        if (lowerUrl.contains("fbsbx.com") || lowerUrl.contains("lookaside.")) return true
        val pathExt = lowerUrl.substringBefore('?').substringBefore('#').substringAfterLast('.', "")
        return pathExt in CUSTOM_FILE_EXTENSIONS
    }

    /**
     * Sanitizes a custom attachment filename while keeping its original extension intact.
     */
    fun sanitizeCustomFilename(rawFilename: String, url: String, mimeType: String? = null): String {
        val candidate = rawFilename.ifBlank { extractFilenameFromHeaders(null, url) }
            .replace(Regex("[/\\\\:*?\"<>|\\r\\n]"), "_")
            .trim()
            .trim('.')
        val dotIdx = candidate.lastIndexOf('.')
        if (dotIdx > 0 && dotIdx < candidate.length - 1) {
            val rawBase = candidate.substring(0, dotIdx).trim().ifBlank { "focusgram_file" }
            val rawExt = candidate.substring(dotIdx + 1).replace(Regex("[^a-zA-Z0-9]"), "").take(12)
            if (rawExt.isNotBlank()) {
                return "${rawBase.take(96)}.$rawExt"
            }
        }
        val cleanMime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        val extFromMime = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(cleanMime)
        val ext = extFromMime ?: CUSTOM_MIME_FALLBACKS.entries.firstOrNull { it.value == cleanMime }?.key
        val base = candidate.ifBlank { "focusgram_file_${System.currentTimeMillis() % 100000}" }.take(96)
        return if (!ext.isNullOrBlank()) "$base.$ext" else base
    }

    private fun resolveCustomMimeType(filename: String, explicitMimeType: String?): String {
        val cleanExplicit = explicitMimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (cleanExplicit.isNotBlank() && cleanExplicit != "application/octet-stream") {
            return cleanExplicit
        }
        val ext = filename.substringAfterLast('.', "").lowercase()
        if (ext.isNotBlank()) {
            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
            CUSTOM_MIME_FALLBACKS[ext]?.let { return it }
        }
        return cleanExplicit.ifBlank { "application/octet-stream" }
    }

    /**
     * Starts visual perimeter progress in the bottom nav bar while URL is resolving.
     * Starts at 0.05f without fake timer loops so visual pace reflects actual network download.
     */
    fun startIndeterminateProgress(filename: String = "") {
        progressJob?.cancel()
        _downloadProgressFlow.value = DownloadProgressState(
            isDownloading = true,
            progress = 0.05f,
            filename = filename,
            isCompleted = false,
            isFailed = false
        )
    }

    /**
     * Reverses progress bar from current position back to start in red/dark-red and cancels animation.
     */
    fun triggerDownloadFailure(context: Context, message: String = "Download failed") {
        progressJob?.cancel()
        val startProgress = _downloadProgressFlow.value.progress.coerceAtLeast(0.12f)
        progressJob = helperScope.launch {
            _downloadProgressFlow.value = DownloadProgressState(
                isDownloading = true,
                progress = startProgress,
                filename = "",
                isCompleted = false,
                isFailed = true
            )
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
            val steps = 20
            for (i in steps downTo 0) {
                delay(20L) // 20 * 20ms = ~400ms smooth reverse animation
                _downloadProgressFlow.value = _downloadProgressFlow.value.copy(
                    progress = startProgress * (i.toFloat() / steps)
                )
            }
            delay(60L)
            _downloadProgressFlow.value = DownloadProgressState(
                isDownloading = false,
                progress = 0f,
                filename = "",
                isCompleted = false,
                isFailed = false
            )
        }
    }

    fun download(context: Context, url: String, filename: String = "") {
        if (url.isBlank()) {
            triggerDownloadFailure(context, "No media URL found to download")
            return
        }

        val uri = try { Uri.parse(url) } catch (_: Exception) { null }
        val scheme = uri?.scheme?.lowercase() ?: ""
        if (scheme != "http" && scheme != "https" && !url.startsWith("data:")) {
            Log.w(TAG, "Rejected download request with unsafe scheme: $scheme")
            triggerDownloadFailure(context, "Invalid or unsupported download URL scheme")
            return
        }

        val now = System.currentTimeMillis()
        if (url == lastDownloadUrl && (now - lastDownloadTimestamp) < 1500L) {
            Log.d(TAG, "Ignoring duplicate download trigger within debounce window")
            return
        }
        lastDownloadUrl = url
        lastDownloadTimestamp = now

        try {
            val isCustomDoc = isCustomDocumentDownload(url, filename)
            val isVideo = if (isCustomDoc) false else detectIsVideo(url, filename)
            val targetFilename = if (isCustomDoc) {
                sanitizeCustomFilename(filename, url)
            } else {
                formatTargetFilename(filename, isVideo)
            }
            val customMime = if (isCustomDoc) resolveCustomMimeType(targetFilename, null) else null

            progressJob?.cancel()

            if (url.startsWith("data:")) {
                val commaIndex = url.indexOf(',')
                if (commaIndex != -1) {
                    val headerMeta = url.substring(5, commaIndex).substringBefore(';').trim().takeIf { it.contains('/') }
                    val dataMime = customMime ?: headerMeta
                    val finalDataName = if (isCustomDoc && !targetFilename.contains('.') && !dataMime.isNullOrBlank()) {
                        sanitizeCustomFilename(targetFilename, url, dataMime)
                    } else {
                        targetFilename
                    }
                    val base64Data = url.substring(commaIndex + 1)
                    val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                    saveBytesToDownloads(context, bytes, finalDataName, isVideo, dataMime)
                    Log.i(TAG, "Saved data URI to Downloads: $finalDataName")

                    progressJob = helperScope.launch {
                        _downloadProgressFlow.value = DownloadProgressState(isDownloading = true, progress = 0.5f, filename = finalDataName)
                        delay(150L)
                        _downloadProgressFlow.value = DownloadProgressState(isDownloading = false, progress = 1.0f, filename = finalDataName, isCompleted = true)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            Toast.makeText(context, "Saved $finalDataName", Toast.LENGTH_SHORT).show()
                        }
                        delay(1200L)
                        _downloadProgressFlow.value = DownloadProgressState(isDownloading = false, progress = 0f, filename = "", isCompleted = false)
                    }
                    return
                }
            }

            // For videos and custom DM files, direct HTTP streaming reliably follows authenticated CDN redirects
            if (isVideo || isCustomDoc) {
                downloadDirectHttp(context, url, targetFilename, isVideo = isVideo, customMimeType = customMime)
                return
            }

            val request = DownloadManager.Request(uri!!).apply {
                setTitle(targetFilename)
                setDescription("FocusGram Media Download")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, targetFilename)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36")
                addRequestHeader("Referer", "https://www.instagram.com/")
                addRequestHeader("Accept", "*/*")
            }

            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            if (manager != null) {
                val downloadId = try {
                    manager.enqueue(request)
                } catch (e: Exception) {
                    Log.w(TAG, "DownloadManager.enqueue failed, falling back to direct HTTP: ${e.message}")
                    downloadDirectHttp(context, url, targetFilename, isVideo)
                    return
                }

                Log.i(TAG, "Download enqueued (id=$downloadId)")

                _downloadProgressFlow.value = DownloadProgressState(
                    isDownloading = true,
                    progress = 0.08f,
                    filename = targetFilename,
                    isCompleted = false,
                    isFailed = false
                )

                progressJob = helperScope.launch {
                    var lastProgress = 0.08f
                    var isDone = false
                    val startTime = System.currentTimeMillis()

                    while (!isDone && (System.currentTimeMillis() - startTime < 60000L)) {
                        delay(120L)
                        try {
                            val query = DownloadManager.Query().setFilterById(downloadId)
                            val cursor = manager.query(query)
                            if (cursor != null && cursor.moveToFirst()) {
                                val bytesCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                                val totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                                val reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                                val bytesDownloaded = if (bytesCol != -1) cursor.getLong(bytesCol) else 0L
                                val totalBytes = if (totalCol != -1) cursor.getLong(totalCol) else -1L
                                val status = if (statusCol != -1) cursor.getInt(statusCol) else -1
                                val reason = if (reasonCol != -1) cursor.getInt(reasonCol) else -1
                                cursor.close()

                                when (status) {
                                    DownloadManager.STATUS_SUCCESSFUL -> {
                                        isDone = true
                                        _downloadProgressFlow.value = DownloadProgressState(
                                            isDownloading = false,
                                            progress = 1.0f,
                                            filename = targetFilename,
                                            isCompleted = true,
                                            isFailed = false
                                        )
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            Toast.makeText(context, "Download complete", Toast.LENGTH_SHORT).show()
                                        }
                                        delay(1200L)
                                        _downloadProgressFlow.value = DownloadProgressState(
                                            isDownloading = false,
                                            progress = 0f,
                                            filename = "",
                                            isCompleted = false
                                        )
                                    }
                                    DownloadManager.STATUS_FAILED -> {
                                        isDone = true
                                        Log.w(TAG, "DownloadManager failed with reason $reason, retrying via direct HTTP")
                                        downloadDirectHttp(context, url, targetFilename, isVideo)
                                    }
                                    else -> {
                                        val computed = if (totalBytes > 0) {
                                            (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0.08f, 0.98f)
                                        } else {
                                            (lastProgress + 0.02f).coerceAtMost(0.85f)
                                        }
                                        lastProgress = computed
                                        _downloadProgressFlow.value = DownloadProgressState(
                                            isDownloading = true,
                                            progress = computed,
                                            filename = targetFilename,
                                            isCompleted = false,
                                            isFailed = false
                                        )
                                    }
                                }
                            } else {
                                cursor?.close()
                                isDone = true
                                Log.w(TAG, "DownloadManager query cursor unavailable, falling back to direct HTTP")
                                downloadDirectHttp(context, url, targetFilename, isVideo)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Error checking download progress: ${e.message}")
                        }
                    }
                    if (!isDone) {
                        Log.w(TAG, "DownloadManager timed out after 60s, falling back to direct HTTP")
                        downloadDirectHttp(context, url, targetFilename, isVideo)
                    }
                }
            } else {
                Log.w(TAG, "DownloadManager unavailable, falling back to direct HTTP")
                downloadDirectHttp(context, url, targetFilename, isVideo)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download media: ${e.message}", e)
            triggerDownloadFailure(context, "Download failed: ${e.message ?: "Unknown error"}")
        }
    }

    /**
     * Streams a downloadable attachment directly from a GeckoView [org.mozilla.geckoview.WebResponse]
     * body (preserving browser cookies and exact filenames/extensions into Downloads).
     */
    fun downloadExternalResponse(
        context: Context,
        url: String,
        filename: String,
        mimeType: String? = null,
        contentLength: Long = -1L,
        bodyStream: java.io.InputStream? = null
    ) {
        if (bodyStream == null) {
            download(context, url, filename)
            return
        }
        val targetFilename = sanitizeCustomFilename(filename, url, mimeType)
        val resolvedMime = resolveCustomMimeType(targetFilename, mimeType)
        progressJob?.cancel()
        progressJob = helperScope.launch {
            try {
                _downloadProgressFlow.value = DownloadProgressState(
                    isDownloading = true,
                    progress = 0.08f,
                    filename = targetFilename
                )
                bodyStream.use { rawInput ->
                    saveStreamToDownloads(
                        context = context,
                        input = rawInput,
                        filename = targetFilename,
                        isVideo = false,
                        contentLength = contentLength,
                        explicitMimeType = resolvedMime
                    ) { prog ->
                        _downloadProgressFlow.value = DownloadProgressState(
                            isDownloading = true,
                            progress = prog,
                            filename = targetFilename
                        )
                    }
                }
                _downloadProgressFlow.value = DownloadProgressState(
                    isDownloading = false,
                    progress = 1.0f,
                    filename = targetFilename,
                    isCompleted = true
                )
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(context, "Saved $targetFilename", Toast.LENGTH_SHORT).show()
                }
                delay(1200L)
                _downloadProgressFlow.value = DownloadProgressState(isDownloading = false, progress = 0f)
            } catch (e: Exception) {
                Log.e(TAG, "External response download error: ${e.message}", e)
                triggerDownloadFailure(context, "Download failed: ${e.message ?: "Stream error"}")
            }
        }
    }

    private fun downloadDirectHttp(
        context: Context,
        url: String,
        targetFilename: String,
        isVideo: Boolean,
        customMimeType: String? = null
    ) {
        helperScope.launch {
            try {
                Log.i(TAG, "Starting direct HTTP download")
                _downloadProgressFlow.value = DownloadProgressState(
                    isDownloading = true,
                    progress = 0.08f,
                    filename = targetFilename,
                    isCompleted = false,
                    isFailed = false
                )
                var currentUrl = url
                var redirects = 0
                var connection: java.net.HttpURLConnection
                var code: Int
                while (true) {
                    connection = (java.net.URL(currentUrl).openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36")
                        setRequestProperty("Referer", "https://www.instagram.com/")
                        setRequestProperty("Accept", "*/*")
                        instanceFollowRedirects = true
                    }
                    connection.connect()
                    code = connection.responseCode
                    if (code in 300..399 && redirects < 5) {
                        val location = connection.getHeaderField("Location")
                        if (!location.isNullOrBlank()) {
                            currentUrl = location
                            redirects++
                            connection.disconnect()
                            continue
                        }
                    }
                    break
                }
                if (code in 200..299) {
                    val contentLength = connection.contentLengthLong
                    val serverMime = customMimeType ?: connection.contentType?.substringBefore(';')?.trim()
                    connection.inputStream.use { rawInput ->
                        saveStreamToDownloads(
                            context = context,
                            input = rawInput,
                            filename = targetFilename,
                            isVideo = isVideo,
                            contentLength = contentLength,
                            explicitMimeType = if (customMimeType != null) serverMime else null
                        ) { prog ->
                            _downloadProgressFlow.value = DownloadProgressState(
                                isDownloading = true,
                                progress = prog,
                                filename = targetFilename,
                                isCompleted = false,
                                isFailed = false
                            )
                        }
                    }
                    _downloadProgressFlow.value = DownloadProgressState(
                        isDownloading = false,
                        progress = 1.0f,
                        filename = targetFilename,
                        isCompleted = true,
                        isFailed = false
                    )
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        Toast.makeText(context, "Download complete", Toast.LENGTH_SHORT).show()
                    }
                    delay(1200L)
                    _downloadProgressFlow.value = DownloadProgressState(isDownloading = false, progress = 0f)
                } else {
                    Log.e(TAG, "Direct HTTP download returned status $code")
                    triggerDownloadFailure(context, "Download failed (HTTP $code)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Direct HTTP download error: ${e.message}", e)
                val dmUri = try { Uri.parse(url) } catch (_: Exception) { null }
                if (dmUri != null) {
                    try {
                        val request = DownloadManager.Request(dmUri).apply {
                            setTitle(targetFilename)
                            setDescription("FocusGram Media Download")
                            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, targetFilename)
                            setAllowedOverMetered(true)
                            setAllowedOverRoaming(true)
                            addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36")
                            addRequestHeader("Referer", "https://www.instagram.com/")
                            addRequestHeader("Accept", "*/*")
                        }
                        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                        manager?.enqueue(request)
                        Log.i(TAG, "Fell back to DownloadManager")
                        return@launch
                    } catch (dmEx: Exception) {
                        Log.w(TAG, "DownloadManager fallback failed: ${dmEx.message}")
                    }
                }
                triggerDownloadFailure(context, "Download failed: ${e.message ?: "Network error"}")
            }
        }
    }

    private fun saveStreamToDownloads(
        context: Context,
        input: java.io.InputStream,
        filename: String,
        isVideo: Boolean,
        contentLength: Long,
        explicitMimeType: String? = null,
        onProgress: ((Float) -> Unit)? = null
    ) {
        val bufferedInput = java.io.BufferedInputStream(input)
        val isCustomDoc = explicitMimeType != null
        val resolvedIsVideo: Boolean
        val resolvedFilename: String
        val mimeType: String
        if (isCustomDoc) {
            resolvedIsVideo = false
            resolvedFilename = filename
            mimeType = explicitMimeType ?: "application/octet-stream"
        } else {
            bufferedInput.mark(8)
            val header = ByteArray(4)
            val headerRead = bufferedInput.read(header, 0, 4)
            bufferedInput.reset()

            val isActuallyImage = headerRead >= 3 && (
                (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) ||
                (headerRead >= 4 && header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte())
            )
            resolvedIsVideo = if (isActuallyImage) false else isVideo
            resolvedFilename = if (isActuallyImage && filename.endsWith(".mp4", ignoreCase = true)) {
                filename.substringBeforeLast('.') + ".jpg"
            } else {
                filename
            }
            mimeType = if (resolvedIsVideo) "video/mp4" else "image/jpeg"
        }

        var finalItemUri: Uri? = null
        val outputStream: java.io.OutputStream? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, resolvedFilename)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val itemUri = try {
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            } catch (e: Exception) {
                Log.w(TAG, "Failed inserting into MediaStore.Downloads: ${e.message}")
                null
            }
            finalItemUri = itemUri
            if (itemUri != null) {
                context.contentResolver.openOutputStream(itemUri)
            } else {
                // Secondary fallback on Q+
                val fallbackValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, resolvedFilename)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, if (resolvedIsVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val fallbackCollection = if (resolvedIsVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val fallbackUri = try {
                    context.contentResolver.insert(fallbackCollection, fallbackValues)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed inserting into fallback collection: ${e.message}")
                    null
                }
                finalItemUri = fallbackUri
                if (fallbackUri != null) context.contentResolver.openOutputStream(fallbackUri) else null
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val file = File(downloadsDir, resolvedFilename)
            FileOutputStream(file)
        }

        outputStream?.use { out ->
            val buffer = ByteArray(8192)
            var read: Int
            var downloaded = 0L
            while (bufferedInput.read(buffer).also { read = it } != -1) {
                out.write(buffer, 0, read)
                downloaded += read
                if (contentLength > 0 && onProgress != null) {
                    val prog = (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0.08f, 0.98f)
                    onProgress(prog)
                }
            }
            out.flush()
        } ?: throw java.io.IOException("Unable to open output stream in Downloads directory")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && finalItemUri != null) {
            try {
                val completedValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                context.contentResolver.update(finalItemUri, completedValues, null, null)
            } catch (e: Exception) {
                Log.w(TAG, "Failed updating IS_PENDING: ${e.message}")
            }
        }
    }

    private fun saveBytesToDownloads(
        context: Context,
        bytes: ByteArray,
        filename: String,
        isVideo: Boolean,
        explicitMimeType: String? = null
    ) {
        saveStreamToDownloads(
            context = context,
            input = java.io.ByteArrayInputStream(bytes),
            filename = filename,
            isVideo = isVideo,
            contentLength = bytes.size.toLong(),
            explicitMimeType = explicitMimeType
        )
    }
}

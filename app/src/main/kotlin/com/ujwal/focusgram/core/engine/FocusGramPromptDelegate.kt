package com.ujwal.focusgram.core.engine

import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.ArrayAdapter
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession

/**
 * Bridges GeckoView prompts (file uploads, dialogs, form submissions) to native Android handlers.
 */
class FocusGramPromptDelegate(
    private val context: Context,
    private val filePickerHandler: FilePickerHandler? = null
) : GeckoSession.PromptDelegate {

    fun interface FilePickerHandler {
        fun onPickFiles(
            mimeTypes: Array<String>,
            allowMultiple: Boolean,
            capture: Int,
            onResult: (List<Uri>) -> Unit
        )
    }

    override fun onFilePrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.FilePrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val handler = filePickerHandler
        if (handler == null) {
            Log.w(TAG, "No FilePickerHandler attached. Dismissing file prompt.")
            return GeckoResult.fromValue(prompt.dismiss())
        }

        val mimeTypes = prompt.mimeTypes ?: arrayOf("*/*")
        val isMultiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
        val capture = prompt.capture

        Log.i(TAG, "onFilePrompt triggered: type=${prompt.type}, isMultiple=$isMultiple, capture=$capture, mimeTypes=${mimeTypes.joinToString()}")

        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()

        // GeckoView invokes onFilePrompt on a worker thread; launcher contracts require main looper
        Handler(Looper.getMainLooper()).post {
            try {
                handler.onPickFiles(mimeTypes, isMultiple, capture) { uris ->
                    if (uris.isEmpty()) {
                        Log.i(TAG, "File picker dismissed or canceled by user.")
                        result.complete(prompt.dismiss())
                        return@onPickFiles
                    }
                    // Copy content:// URIs into app cacheDir/gecko_uploads on a background thread
                    // because GeckoView 162's IntentUtils.resolveDocumentUri returns null for
                    // Downloads/Media DocumentUris or raw paths blocked by Android Scoped Storage.
                    val mainHandler = Handler(Looper.getMainLooper())
                    Thread {
                        try {
                            val stagedUris = stagePickedUrisToCache(context, uris)
                            Log.i("FocusGramApp", "PromptDelegate staged ${stagedUris.size}/${uris.size} picked URI(s)")
                            mainHandler.post {
                                try {
                                    if (stagedUris.isEmpty()) {
                                        Log.w(TAG, "No picked URIs could be staged; dismissing file prompt.")
                                        result.complete(prompt.dismiss())
                                    } else if (isMultiple) {
                                        Log.i(TAG, "Confirming ${stagedUris.size} staged file(s) to GeckoView")
                                        result.complete(prompt.confirm(context, stagedUris.toTypedArray()))
                                    } else {
                                        Log.i(TAG, "Confirming one staged file to GeckoView")
                                        result.complete(prompt.confirm(context, stagedUris.first()))
                                    }
                                } catch (e: Exception) {
                                    Log.e("FocusGramApp", "Error confirming staged file prompt on main looper: ${e.message}", e)
                                    result.complete(prompt.dismiss())
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("FocusGramApp", "Error staging file prompt: ${e.message}", e)
                            mainHandler.post { result.complete(prompt.dismiss()) }
                        }
                    }.start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error initiating file picker on UI thread: ${e.message}", e)
                result.complete(prompt.dismiss())
            }
        }

        return result
    }

    override fun onAlertPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.AlertPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        Log.i(TAG, "Alert prompt encountered: ${prompt.message}. Auto-dismissing.")
        return GeckoResult.fromValue(prompt.dismiss())
    }

    override fun onLoginSave(
        session: GeckoSession,
        request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        Log.i(TAG, "Login save prompt encountered. Auto-confirming to preserve login credentials.")
        val option = request.options.firstOrNull()
        return if (option != null) {
            GeckoResult.fromValue(request.confirm(option))
        } else {
            GeckoResult.fromValue(request.dismiss())
        }
    }

    override fun onRepostConfirmPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.RepostConfirmPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        Log.i(TAG, "Repost confirm prompt encountered during form submission. Auto-allowing.")
        return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
    }

    override fun onBeforeUnloadPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.BeforeUnloadPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        Log.i(TAG, "Before unload prompt encountered. Auto-allowing navigation.")
        return GeckoResult.fromValue(prompt.confirm(AllowOrDeny.ALLOW))
    }

    override fun onChoicePrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.ChoicePrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        val choices = flattenChoices(prompt.choices)
        if (choices.isEmpty()) {
            Log.d(TAG, "Choice prompt had no selectable items. Dismissing.")
            return GeckoResult.fromValue(prompt.dismiss())
        }

        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        Handler(Looper.getMainLooper()).post {
            val activity = context.findActivity()
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                Log.w(TAG, "No active Activity to display choice prompt. Dismissing.")
                result.complete(prompt.dismiss())
                return@post
            }

            var completed = false
            fun completeOnce(response: GeckoSession.PromptDelegate.PromptResponse) {
                if (completed) return
                completed = true
                result.complete(response)
            }

            try {
                val labels = choices.map { it.label ?: it.id }.toTypedArray()
                val title = prompt.title?.takeIf { it.isNotBlank() }
                    ?: prompt.message?.takeIf { it.isNotBlank() }

                val builder = AlertDialog.Builder(activity)
                if (title != null) {
                    builder.setTitle(title)
                }

                when (prompt.type) {
                    GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE -> {
                        val checked = BooleanArray(choices.size) { choices[it].selected }
                        builder.setMultiChoiceItems(labels, checked) { dialog, which, isChecked ->
                            if (choices[which].disabled) {
                                checked[which] = choices[which].selected
                                (dialog as? AlertDialog)?.listView?.setItemChecked(which, choices[which].selected)
                            } else {
                                checked[which] = isChecked
                            }
                        }
                        builder.setPositiveButton(android.R.string.ok) { _, _ ->
                            val selected = choices.filterIndexed { index, choice ->
                                checked[index] && !choice.disabled
                            }.toTypedArray()
                            completeOnce(prompt.confirm(selected))
                        }
                    }

                    GeckoSession.PromptDelegate.ChoicePrompt.Type.SINGLE,
                    GeckoSession.PromptDelegate.ChoicePrompt.Type.MENU -> {
                        val itemLayout = if (prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.SINGLE) {
                            android.R.layout.select_dialog_singlechoice
                        } else {
                            android.R.layout.select_dialog_item
                        }
                        val adapter = object : ArrayAdapter<String>(activity, itemLayout, labels) {
                            override fun areAllItemsEnabled(): Boolean = false
                            override fun isEnabled(position: Int): Boolean = !choices[position].disabled
                            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                                val view = super.getView(position, convertView, parent)
                                val enabled = !choices[position].disabled
                                view.isEnabled = enabled
                                view.alpha = if (enabled) 1.0f else 0.45f
                                return view
                            }
                        }
                        if (prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.SINGLE) {
                            val checkedIndex = choices.indexOfFirst { it.selected }
                            builder.setSingleChoiceItems(adapter, checkedIndex) { dialog, which ->
                                val selected = choices[which]
                                if (!selected.disabled) {
                                    completeOnce(prompt.confirm(selected))
                                    dialog.dismiss()
                                }
                            }
                        } else {
                            builder.setAdapter(adapter) { dialog, which ->
                                val selected = choices[which]
                                if (!selected.disabled) {
                                    completeOnce(prompt.confirm(selected))
                                    dialog.dismiss()
                                }
                            }
                        }
                    }

                    else -> {
                        completeOnce(prompt.dismiss())
                        return@post
                    }
                }

                builder.setNegativeButton(android.R.string.cancel) { dialog, _ ->
                    completeOnce(prompt.dismiss())
                    dialog.dismiss()
                }
                builder.setOnCancelListener {
                    completeOnce(prompt.dismiss())
                }
                builder.setOnDismissListener {
                    completeOnce(prompt.dismiss())
                }
                builder.show()
            } catch (e: Exception) {
                Log.e(TAG, "Error displaying choice prompt: ${e.message}", e)
                completeOnce(prompt.dismiss())
            }
        }
        return result
    }

    internal fun flattenChoices(
        choices: Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>?
    ): List<GeckoSession.PromptDelegate.ChoicePrompt.Choice> {
        if (choices.isNullOrEmpty()) return emptyList()
        val flat = mutableListOf<GeckoSession.PromptDelegate.ChoicePrompt.Choice>()
        for (choice in choices) {
            if (choice.separator) continue
            val children = choice.items
            if (!children.isNullOrEmpty()) {
                flat.addAll(flattenChoices(children))
            } else {
                flat.add(choice)
            }
        }
        return flat
    }

    override fun onPopupPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.PopupPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        Log.d(TAG, "Popup prompt encountered. Auto-dismissing.")
        return GeckoResult.fromValue(prompt.dismiss())
    }

    override fun onButtonPrompt(
        session: GeckoSession,
        prompt: GeckoSession.PromptDelegate.ButtonPrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        Log.d(TAG, "Button prompt encountered. Auto-dismissing.")
        return GeckoResult.fromValue(prompt.dismiss())
    }

    companion object {
        private const val TAG = "PromptDelegate"
        private const val UPLOAD_CACHE_DIR = "gecko_uploads"
        private const val UPLOAD_STALE_MS = 2 * 60 * 60 * 1000L

        internal fun stagePickedUrisToCache(context: Context, uris: List<Uri>): List<Uri> {
            val uploadRoot = File(context.cacheDir, UPLOAD_CACHE_DIR).apply { mkdirs() }
            val now = System.currentTimeMillis()
            uploadRoot.listFiles()?.forEach { child ->
                if (now - child.lastModified() > UPLOAD_STALE_MS) {
                    child.deleteRecursively()
                }
            }

            val resolver = context.contentResolver
            val staged = ArrayList<Uri>(uris.size)
            for (uri in uris) {
                if (uri.scheme == "file") {
                    staged.add(uri)
                    continue
                }
                try {
                    val mime = resolver.getType(uri)
                    val displayName = queryDisplayName(context, uri, mime)
                    val batchDir = File(uploadRoot, UUID.randomUUID().toString()).apply { mkdirs() }
                    val destFile = File(batchDir, displayName)
                    resolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output, bufferSize = 16 * 1024)
                        }
                    } ?: continue
                    if (destFile.exists()) {
                        staged.add(Uri.fromFile(destFile))
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed staging a picked URI: ${e.message}")
                    // Fall back to raw URI only if copying failed unexpectedly
                    staged.add(uri)
                }
            }
            return staged
        }

        private fun queryDisplayName(context: Context, uri: Uri, mimeType: String?): String {
            var rawName = ""
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) rawName = cursor.getString(idx).orEmpty()
                    }
                }
            } catch (_: Exception) {}

            val fallbackSeg = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
            val candidate = rawName.ifBlank { fallbackSeg }.ifBlank { "upload_${System.currentTimeMillis() % 100000}" }
                .replace(Regex("[/\\\\:*?\"<>|\\r\\n]"), "_")
                .trim()
                .trim('.')
            if (candidate.contains('.')) {
                val dotIdx = candidate.lastIndexOf('.')
                val base = candidate.substring(0, dotIdx).ifBlank { "upload" }.take(96)
                val ext = candidate.substring(dotIdx + 1).replace(Regex("[^a-zA-Z0-9]"), "").take(12)
                if (ext.isNotBlank()) return "$base.$ext"
            }
            val extFromMime = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            return if (!extFromMime.isNullOrBlank()) "${candidate.take(96)}.$extFromMime" else candidate.take(96)
        }
    }
}

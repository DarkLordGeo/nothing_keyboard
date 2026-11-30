package dev.dotboard.clipboard

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context

/** What the clipboard strip and paste button need to know. Never logged, never persisted. */
data class ClipState(
    val text: String?,
    val isSensitive: Boolean,
    /** Copied within the last [FRESH_MS]; shown as a small accent dot. */
    val isFresh: Boolean,
) {
    val hasText: Boolean get() = !text.isNullOrEmpty()

    companion object {
        val EMPTY = ClipState(null, isSensitive = false, isFresh = false)
        const val FRESH_MS = 60_000L
    }
}

/**
 * Reads the primary clip only while the keyboard is on screen. The change listener is
 * registered in [start] (onStartInputView) and removed in [stop] (onFinishInputView), so there is
 * no background clipboard monitoring. Android only lets the *current* IME read the clipboard,
 * which is exactly when this runs.
 */
class ClipboardController(context: Context, private val onChanged: (ClipState) -> Unit) {
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private var listening = false

    var state: ClipState = ClipState.EMPTY
        private set

    private val listener = ClipboardManager.OnPrimaryClipChangedListener { refresh() }

    fun start() {
        if (manager == null) return
        if (!listening) {
            manager.addPrimaryClipChangedListener(listener)
            listening = true
        }
        refresh()
    }

    fun stop() {
        if (listening) {
            manager?.removePrimaryClipChangedListener(listener)
            listening = false
        }
        // Drop the cached text as soon as the keyboard goes away.
        state = ClipState.EMPTY
    }

    fun refresh() {
        state = read()
        onChanged(state)
    }

    /** Text to paste right now, read fresh so a stale cache can never be pasted. */
    fun currentText(): String? = read().text

    private fun read(): ClipState {
        val m = manager ?: return ClipState.EMPTY
        return try {
            if (!m.hasPrimaryClip()) return ClipState.EMPTY
            val description = m.primaryClipDescription ?: return ClipState.EMPTY
            if (!description.hasMimeType("text/*")) return ClipState.EMPTY
            val clip = m.primaryClip ?: return ClipState.EMPTY
            if (clip.itemCount == 0) return ClipState.EMPTY
            val item = clip.getItemAt(0)
            val text = item.text?.toString() ?: return ClipState.EMPTY
            if (text.isEmpty()) return ClipState.EMPTY
            val fresh = description.timestamp > 0 &&
                System.currentTimeMillis() - description.timestamp in 0..ClipState.FRESH_MS
            ClipState(text, isSensitive(description), fresh)
        } catch (_: SecurityException) {
            // Not the current IME (e.g. during a switch); behave as if empty.
            ClipState.EMPTY
        }
    }

    private fun isSensitive(description: ClipDescription): Boolean {
        val extras = description.extras ?: return false
        // ClipDescription.EXTRA_IS_SENSITIVE (API 33) has the same key the platform documents
        // for apps on older versions ("android.content.extra.IS_SENSITIVE").
        return extras.getBoolean(EXTRA_IS_SENSITIVE, false)
    }

    companion object {
        private const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"

        /**
         * One-line preview: collapses whitespace runs (including newlines) and caps the length.
         * Final pixel-accurate ellipsizing happens at draw time.
         */
        fun previewOf(text: String, maxChars: Int = 120): String {
            val sb = StringBuilder(minOf(text.length, maxChars + 1))
            var lastWasSpace = false
            for (c in text) {
                if (sb.length > maxChars) break
                if (c.isWhitespace()) {
                    if (!lastWasSpace && sb.isNotEmpty()) sb.append(' ')
                    lastWasSpace = true
                } else {
                    sb.append(c)
                    lastWasSpace = false
                }
            }
            val trimmed = sb.trimEnd()
            return if (trimmed.length > maxChars) trimmed.substring(0, maxChars).trimEnd() + "…" else trimmed.toString()
        }
    }
}

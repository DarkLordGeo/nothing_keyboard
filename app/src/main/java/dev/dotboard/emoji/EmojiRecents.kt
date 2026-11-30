package dev.dotboard.emoji

import android.content.Context

/**
 * Most recently used emoji (newest first, max [MAX]). Only emoji glyphs are stored — never any
 * typed text — in app-private preferences that are excluded from backup.
 */
class EmojiRecents(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("emoji_recents", Context.MODE_PRIVATE)

    fun items(): List<String> =
        prefs.getString(KEY, null)?.split(SEP)?.filter { it.isNotEmpty() } ?: emptyList()

    fun add(emoji: String) {
        val list = ArrayList(items())
        list.remove(emoji)
        list.add(0, emoji)
        while (list.size > MAX) list.removeAt(list.size - 1)
        prefs.edit().putString(KEY, list.joinToString(SEP)).apply()
    }

    private companion object {
        const val KEY = "recent"
        const val SEP = "\n"
        const val MAX = 32
    }
}

package dev.dotboard.ime

import java.text.BreakIterator

/** Pure text helpers used by the input logic (JVM-testable). */
object TextOps {
    /**
     * Number of UTF-16 chars to delete so Backspace removes one whole user-perceived character
     * (surrogate pairs, combining marks, emoji sequences) — never half an emoji.
     */
    fun graphemeLengthBefore(textBeforeCursor: CharSequence): Int {
        val s = textBeforeCursor.toString()
        if (s.isEmpty()) return 0
        val it = BreakIterator.getCharacterInstance()
        it.setText(s)
        val end = s.length
        val start = it.preceding(end)
        val len = if (start == BreakIterator.DONE) 1 else end - start
        // Fallback guard: never split a surrogate pair even if the iterator is not grapheme-aware.
        return if (len == 1 && end >= 2 && Character.isLowSurrogate(s[end - 1]) &&
            Character.isHighSurrogate(s[end - 2])
        ) 2 else len.coerceAtLeast(1)
    }

    /**
     * Double-space-to-period: true when the text before the cursor is "<letter or digit><space>",
     * i.e. the user just typed a word and a space and is now pressing space again.
     */
    fun shouldInsertPeriod(textBeforeCursor: CharSequence?): Boolean {
        if (textBeforeCursor == null || textBeforeCursor.length < 2) return false
        val last = textBeforeCursor[textBeforeCursor.length - 1]
        val prev = textBeforeCursor[textBeforeCursor.length - 2]
        return last == ' ' && (Character.isLetterOrDigit(prev) || prev == ')' || prev == '"' || prev == '\'')
    }

    /** Characters after which an automatic capital may be due, so caps state is re-queried. */
    fun mayChangeCaps(text: String): Boolean =
        text.isEmpty() || text.any { !Character.isLetterOrDigit(it) }
}

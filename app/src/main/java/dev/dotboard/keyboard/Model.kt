package dev.dotboard.keyboard

enum class Language(val tag: String, val spaceLabel: String, val hasCase: Boolean) {
    ENGLISH("en", "ENGLISH", hasCase = true),

    /** Mkhedruli has no letter case; Shift reveals the seven extra letters instead. */
    GEORGIAN("ka", "ქართული", hasCase = false);

    companion object {
        fun fromTag(tag: String?): Language = entries.firstOrNull { it.tag == tag } ?: ENGLISH
    }
}

enum class KeyKind { CHAR, SHIFT, DELETE, ENTER, SPACE, TO_SYMBOLS, TO_SYMBOLS_2, TO_ALPHA, LANGUAGE }

enum class Page { ALPHA, SYMBOLS, SYMBOLS_2, NUMBER, PHONE }

class Key(
    val kind: KeyKind,
    val label: String = "",
    val shiftedLabel: String = label,
    val width: Float = 1f,
    val moreKeys: List<String> = emptyList(),
    val shiftedMoreKeys: List<String> = moreKeys,
    /** Small corner label that advertises the first long-press alternative. */
    val hint: String? = null,
    /** Long-press opens the emoji keyboard (comma). */
    val opensEmoji: Boolean = false,
) {
    val isModifierStyled: Boolean
        get() = kind != KeyKind.CHAR && kind != KeyKind.SPACE && kind != KeyKind.ENTER

    fun labelFor(shifted: Boolean) = if (shifted) shiftedLabel else label
    fun moreKeysFor(shifted: Boolean) = if (shifted) shiftedMoreKeys else moreKeys
}

class Row(val keys: List<Key>, /** Empty space on each side, in key-width units. */ val sideInset: Float = 0f) {
    val totalWidth: Float get() = keys.sumOf { it.width.toDouble() }.toFloat() + sideInset * 2
}

class KeyboardLayout(val page: Page, val language: Language, val rows: List<Row>) {
    val hasCase: Boolean get() = page == Page.ALPHA && language.hasCase
}

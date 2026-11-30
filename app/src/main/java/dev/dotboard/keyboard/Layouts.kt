package dev.dotboard.keyboard

import dev.dotboard.ime.EditorMode
import dev.dotboard.ime.FieldKind
import java.util.Locale

/**
 * Static layout definitions. Every row is 10 key-widths wide so key sizes stay identical across
 * languages and pages.
 */
object Layouts {
    const val ROW_UNITS = 10f

    /** Long-press comma: two rows of popular emoji above the punctuation row. */
    val COMMA_EMOJI = listOf(
        "😂", "❤️", "😍", "👍", "🙏", "😭", "🔥", "😊",
        "🥰", "😘", "😅", "🤣", "👏", "💀", "✨", "🎉",
    )

    private val digits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

    // ---------------------------------------------------------------- English

    private val englishMoreKeys = mapOf(
        "e" to listOf("é", "è", "ê", "ë", "ē"),
        "y" to listOf("ý", "ÿ"),
        "u" to listOf("ú", "ü", "û", "ù", "ū"),
        "i" to listOf("í", "ï", "î", "ì"),
        "o" to listOf("ó", "ö", "ô", "ò", "õ", "ø", "œ"),
        "a" to listOf("á", "à", "â", "ä", "ã", "å", "æ"),
        "s" to listOf("ß", "ś", "š"),
        "c" to listOf("ç", "ć", "č"),
        "n" to listOf("ñ", "ń"),
    )

    private fun englishLetter(c: String, digit: String? = null): Key {
        val extras = englishMoreKeys[c].orEmpty()
        val more = listOfNotNull(digit) + extras
        return Key(
            kind = KeyKind.CHAR,
            label = c,
            shiftedLabel = c.uppercase(Locale.ROOT),
            moreKeys = more,
            shiftedMoreKeys = more.map { upperSameLength(it) },
            hint = digit,
        )
    }

    /** Upper-cases a single letter unless doing so changes its length (e.g. ß → SS). */
    private fun upperSameLength(s: String): String {
        val u = s.uppercase(Locale.ROOT)
        return if (u.length == s.length) u else s
    }

    // ---------------------------------------------------------------- Georgian

    /**
     * Standard Georgian QWERTY mapping (as used by Windows/macOS/Gboard): the Latin key position
     * gives the phonetically matching Mkhedruli letter; Shift on W R T S J Z C gives the
     * remaining seven letters. Together they cover all 33 letters of the modern alphabet.
     */
    val georgianBase = mapOf(
        'q' to "ქ", 'w' to "წ", 'e' to "ე", 'r' to "რ", 't' to "ტ", 'y' to "ყ", 'u' to "უ",
        'i' to "ი", 'o' to "ო", 'p' to "პ", 'a' to "ა", 's' to "ს", 'd' to "დ", 'f' to "ფ",
        'g' to "გ", 'h' to "ჰ", 'j' to "ჯ", 'k' to "კ", 'l' to "ლ", 'z' to "ზ", 'x' to "ხ",
        'c' to "ც", 'v' to "ვ", 'b' to "ბ", 'n' to "ნ", 'm' to "მ",
    )
    val georgianShifted = mapOf(
        'w' to "ჭ", 'r' to "ღ", 't' to "თ", 's' to "შ", 'j' to "ჟ", 'z' to "ძ", 'c' to "ჩ",
    )

    private fun georgianLetter(latin: Char, digit: String? = null): Key {
        val base = georgianBase.getValue(latin)
        val alt = georgianShifted[latin]
        val more = listOfNotNull(digit, alt)
        return Key(
            kind = KeyKind.CHAR,
            label = base,
            shiftedLabel = alt ?: base,
            // When shifted, long-press offers the base letter back.
            moreKeys = more,
            shiftedMoreKeys = listOfNotNull(digit, if (alt != null) base else null),
            hint = digit ?: alt,
        )
    }

    // ---------------------------------------------------------------- building blocks

    private fun ch(label: String, vararg more: String, width: Float = 1f) =
        Key(KeyKind.CHAR, label, width = width, moreKeys = more.toList())

    private fun fn(kind: KeyKind, label: String = "", width: Float) = Key(kind, label, width = width)

    private fun bottomRow(page: Page, language: Language, mode: EditorMode, showLanguageKey: Boolean): Row {
        val left = when (page) {
            Page.ALPHA -> fn(KeyKind.TO_SYMBOLS, "?123", 1.5f)
            else -> fn(KeyKind.TO_ALPHA, "ABC", 1.5f)
        }
        val leftPunct = when {
            page == Page.SYMBOLS_2 -> ch("<", "‹", "≤", "«")
            mode.kind == FieldKind.EMAIL -> ch("@")
            mode.kind == FieldKind.URI -> ch("/")
            language == Language.GEORGIAN -> ch(",", *(COMMA_EMOJI + listOf(",", "„", "“", ";", ":", "-")).toTypedArray())
            else -> ch(",", *(COMMA_EMOJI + listOf(",", ";", ":", "'", "\"", "-")).toTypedArray())
        }
        val rightPunct = when (page) {
            Page.SYMBOLS_2 -> ch(">", "›", "≥", "»")
            else -> ch(".", "?", "!", "…", ",", "@", "#")
        }
        val keys = buildList {
            add(left)
            add(leftPunct)
            if (showLanguageKey) add(fn(KeyKind.LANGUAGE, width = 1f))
            add(Key(KeyKind.SPACE, language.spaceLabel, width = if (showLanguageKey) 4f else 5f))
            add(rightPunct)
            add(Key(KeyKind.ENTER, width = 1.5f))
        }
        return Row(keys)
    }

    // ---------------------------------------------------------------- pages

    fun build(page: Page, language: Language, mode: EditorMode, showLanguageKey: Boolean): KeyboardLayout {
        val rows = when (page) {
            Page.ALPHA -> alphaRows(language) + bottomRow(page, language, mode, showLanguageKey)
            Page.SYMBOLS -> symbolRows(language) + bottomRow(page, language, mode, showLanguageKey)
            Page.SYMBOLS_2 -> symbol2Rows() + bottomRow(page, language, mode, showLanguageKey)
            Page.NUMBER -> numberRows(mode)
            Page.PHONE -> phoneRows()
        }
        return KeyboardLayout(page, language, rows)
    }

    private fun alphaRows(language: Language): List<Row> {
        val top = "qwertyuiop".mapIndexed { i, c -> c to digits[i] }
        val middle = "asdfghjkl".toList()
        val bottom = "zxcvbnm".toList()
        val letter: (Char, String?) -> Key = when (language) {
            Language.ENGLISH -> { c, d -> englishLetter(c.toString(), d) }
            Language.GEORGIAN -> { c, d -> georgianLetter(c, d) }
        }
        return listOf(
            Row(top.map { (c, d) -> letter(c, d) }),
            Row(middle.map { letter(it, null) }, sideInset = 0.5f),
            Row(
                listOf(fn(KeyKind.SHIFT, width = 1.5f)) +
                    bottom.map { letter(it, null) } +
                    fn(KeyKind.DELETE, width = 1.5f),
            ),
        )
    }

    private fun symbolRows(language: Language): List<Row> {
        val currency = if (language == Language.GEORGIAN) {
            ch("₾", "$", "€", "£", "¥", "¢")
        } else {
            ch("$", "₾", "€", "£", "¥", "¢")
        }
        return listOf(
            Row(
                listOf(
                    ch("1", "¹", "½", "⅓", "¼", "⅛"), ch("2", "²", "⅔"), ch("3", "³", "¾", "⅜"),
                    ch("4", "⁴"), ch("5", "⅝"), ch("6"), ch("7", "⅞"), ch("8"), ch("9"),
                    ch("0", "°", "ⁿ", "∅"),
                ),
            ),
            Row(
                listOf(
                    ch("@"), ch("#", "№"), currency, ch("_"), ch("&"), ch("-", "–", "—", "·"),
                    ch("+", "±"), ch("(", "[", "{", "<"), ch(")", "]", "}", ">"), ch("/", "\\"),
                ),
            ),
            Row(
                listOf(
                    fn(KeyKind.TO_SYMBOLS_2, "=\\<", 1.5f),
                    ch("*", "★", "†", "‡"), ch("\"", "“", "”", "„", "«", "»"), ch("'", "‘", "’", "‚", "‹", "›"),
                    ch(":"), ch(";"), ch("!", "¡"), ch("?", "¿"),
                    fn(KeyKind.DELETE, width = 1.5f),
                ),
            ),
        )
    }

    private fun symbol2Rows(): List<Row> = listOf(
        Row("~ ` | • √ π ÷ × ¶ ∆".split(' ').map { ch(it) }),
        Row("£ ¢ € ¥ ^ ° = { } \\".split(' ').map { ch(it) }),
        Row(
            listOf(fn(KeyKind.TO_SYMBOLS, "?123", 1.5f)) +
                "% © ® ™ ✓ [ ]".split(' ').map { ch(it) } +
                fn(KeyKind.DELETE, width = 1.5f),
        ),
    )

    private fun numberRows(mode: EditorMode): List<Row> {
        val w = ROW_UNITS / 4
        val bottomLeft = if (mode.kind == FieldKind.DATETIME) ch("/", ":", width = w) else ch(",", width = w)
        val bottomRight = if (mode.kind == FieldKind.DATETIME) ch(":", "/", width = w) else ch(".", width = w)
        return listOf(
            Row(listOf(ch("1", width = w), ch("2", width = w), ch("3", width = w), ch("-", "+", width = w))),
            Row(listOf(ch("4", width = w), ch("5", width = w), ch("6", width = w), Key(KeyKind.SPACE, "", width = w))),
            Row(listOf(ch("7", width = w), ch("8", width = w), ch("9", width = w), fn(KeyKind.DELETE, width = w))),
            Row(listOf(bottomLeft, ch("0", width = w), bottomRight, Key(KeyKind.ENTER, width = w))),
        )
    }

    private fun phoneRows(): List<Row> {
        val w = ROW_UNITS / 4
        return listOf(
            Row(listOf(ch("1", width = w), ch("2", width = w), ch("3", width = w), ch("+", "(", ")", width = w))),
            Row(listOf(ch("4", width = w), ch("5", width = w), ch("6", width = w), Key(KeyKind.SPACE, "", width = w))),
            Row(listOf(ch("7", width = w), ch("8", width = w), ch("9", width = w), fn(KeyKind.DELETE, width = w))),
            Row(
                listOf(
                    ch("*", ",", ";", "/", "N", width = w), ch("0", "+", width = w),
                    ch("#", "(", ")", "-", ".", width = w), Key(KeyKind.ENTER, width = w),
                ),
            ),
        )
    }
}

package dev.dotboard

import dev.dotboard.ime.EditorMode
import dev.dotboard.ime.FieldKind
import dev.dotboard.keyboard.KeyKind
import dev.dotboard.keyboard.Language
import dev.dotboard.keyboard.Layouts
import dev.dotboard.keyboard.Page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutsTest {
    private val text = EditorMode.DEFAULT
    private val email = EditorMode.DEFAULT.copy(kind = FieldKind.EMAIL)

    /** The 33 letters of the modern Georgian (Mkhedruli) alphabet. */
    private val georgianAlphabet = "აბგდევზთიკლმნოპჟრსტუფქღყშჩცძწჭხჯჰ"

    @Test fun everyRowIsTenUnitsWide() {
        for (page in listOf(Page.ALPHA, Page.SYMBOLS, Page.SYMBOLS_2, Page.NUMBER, Page.PHONE)) {
            for (lang in Language.entries) for (showLang in listOf(true, false)) for (m in listOf(text, email)) {
                Layouts.build(page, lang, m, showLang).rows.forEachIndexed { i, row ->
                    assertEquals("$page $lang row $i", Layouts.ROW_UNITS, row.totalWidth, 0.001f)
                }
            }
        }
    }

    @Test fun georgianCoversAll33LettersExactlyOnce() {
        val layout = Layouts.build(Page.ALPHA, Language.GEORGIAN, text, true)
        val chars = layout.rows.flatMap { it.keys }.filter { it.kind == KeyKind.CHAR && it.label.first().code in 0x10D0..0x10FF }
        val base = chars.map { it.label }
        val shifted = chars.map { it.shiftedLabel }.filter { it !in base }
        val all = (base + shifted)
        assertEquals(33, all.size)
        assertEquals(georgianAlphabet.map { it.toString() }.toSet(), all.toSet())
    }

    @Test fun georgianShiftMapping() {
        val keys = Layouts.build(Page.ALPHA, Language.GEORGIAN, text, true).rows.flatMap { it.keys }
        val map = keys.associate { it.label to it.shiftedLabel }
        assertEquals("ჭ", map["წ"])
        assertEquals("ღ", map["რ"])
        assertEquals("თ", map["ტ"])
        assertEquals("შ", map["ს"])
        assertEquals("ჟ", map["ჯ"])
        assertEquals("ძ", map["ზ"])
        assertEquals("ჩ", map["ც"])
        assertEquals("ა", map["ა"]) // no case: unshifted letters stay identical
    }

    @Test fun georgianNeverProducesMtavruli() {
        val keys = Layouts.build(Page.ALPHA, Language.GEORGIAN, text, true).rows.flatMap { it.keys }
        val strings = keys.flatMap { listOf(it.label, it.shiftedLabel) + it.moreKeys + it.shiftedMoreKeys }
        assertTrue(strings.none { s -> s.any { it.code in 0x1C90..0x1CBF } })
        assertFalse(Layouts.build(Page.ALPHA, Language.GEORGIAN, text, true).hasCase)
    }

    @Test fun englishQwerty() {
        val layout = Layouts.build(Page.ALPHA, Language.ENGLISH, text, true)
        val rows = layout.rows.map { r -> r.keys.filter { it.kind == KeyKind.CHAR }.joinToString("") { it.label } }
        assertEquals("qwertyuiop", rows[0])
        assertEquals("asdfghjkl", rows[1])
        assertEquals("zxcvbnm", rows[2])
        assertTrue(layout.hasCase)
        val q = layout.rows[0].keys[0]
        assertEquals("Q", q.shiftedLabel)
        assertEquals("1", q.hint)
        assertEquals(listOf("1"), q.moreKeys)
    }

    @Test fun keySizesMatchAcrossLanguages() {
        val en = Layouts.build(Page.ALPHA, Language.ENGLISH, text, true).rows.map { r -> r.keys.map { it.width } }
        val ka = Layouts.build(Page.ALPHA, Language.GEORGIAN, text, true).rows.map { r -> r.keys.map { it.width } }
        assertEquals(en, ka)
    }

    @Test fun emailFieldOffersAtSign() {
        val bottom = Layouts.build(Page.ALPHA, Language.ENGLISH, email, true).rows.last().keys
        assertTrue(bottom.any { it.label == "@" })
    }

    @Test fun languageKeyIsOptional() {
        val with = Layouts.build(Page.ALPHA, Language.ENGLISH, text, true).rows.last().keys
        val without = Layouts.build(Page.ALPHA, Language.ENGLISH, text, false).rows.last().keys
        assertTrue(with.any { it.kind == KeyKind.LANGUAGE })
        assertFalse(without.any { it.kind == KeyKind.LANGUAGE })
    }

    @Test fun georgianSymbolsUseLari() {
        val ka = Layouts.build(Page.SYMBOLS, Language.GEORGIAN, text, true).rows[1].keys.map { it.label }
        val en = Layouts.build(Page.SYMBOLS, Language.ENGLISH, text, true).rows[1].keys.map { it.label }
        assertTrue("₾" in ka)
        assertTrue("$" in en)
    }

    @Test fun everyPageHasDeleteAndEnter() {
        for (page in Page.entries) {
            val kinds = Layouts.build(page, Language.ENGLISH, text, true).rows.flatMap { it.keys }.map { it.kind }
            assertTrue("$page delete", KeyKind.DELETE in kinds)
            assertTrue("$page enter", KeyKind.ENTER in kinds)
        }
    }
}

package dev.dotboard

import dev.dotboard.clipboard.ClipboardController
import dev.dotboard.clipboard.ToolbarConfig
import dev.dotboard.feedback.SoundEngine
import dev.dotboard.ime.TextOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAndClipboardTest {
    @Test fun backspaceDeletesWholeSurrogatePair() {
        assertEquals(2, TextOps.graphemeLengthBefore("hi 😀"))
        assertEquals(1, TextOps.graphemeLengthBefore("abc"))
        assertEquals(1, TextOps.graphemeLengthBefore("გამარჯობა"))
        assertEquals(0, TextOps.graphemeLengthBefore(""))
    }

    @Test fun doubleSpacePeriodRule() {
        assertTrue(TextOps.shouldInsertPeriod("hello "))
        assertTrue(TextOps.shouldInsertPeriod("გამარჯობა "))
        assertFalse(TextOps.shouldInsertPeriod("hello.  "))
        assertFalse(TextOps.shouldInsertPeriod(" "))
        assertFalse(TextOps.shouldInsertPeriod(null))
    }

    @Test fun previewCollapsesWhitespaceAndTruncates() {
        assertEquals("a b c", ClipboardController.previewOf("  a\n\n b\t\tc  "))
        val long = "x".repeat(500)
        val p = ClipboardController.previewOf(long, maxChars = 50)
        assertEquals(51, p.length)
        assertTrue(p.endsWith("…"))
    }

    @Test fun clipboardTogglesAreIndependent() {
        // All four combinations from the spec.
        assertEquals(true, ToolbarConfig(showStrip = true, showPaste = true).isVisible)
        assertEquals(true, ToolbarConfig(showStrip = true, showPaste = false).isVisible)
        assertEquals(true, ToolbarConfig(showStrip = false, showPaste = true).isVisible)
        assertEquals(false, ToolbarConfig(showStrip = false, showPaste = false).isVisible)
        val c = ToolbarConfig(showStrip = false, showPaste = true)
        assertFalse(c.showStrip)
        assertTrue(c.showPaste)
    }

    @Test fun volumeCurveIsMonotonicAndBounded() {
        assertEquals(0f, SoundEngine.perceptualVolume(0f), 0f)
        assertEquals(1f, SoundEngine.perceptualVolume(1f), 0f)
        assertEquals(1f, SoundEngine.perceptualVolume(3f), 0f)
        assertTrue(SoundEngine.perceptualVolume(0.3f) < SoundEngine.perceptualVolume(0.6f))
    }
}

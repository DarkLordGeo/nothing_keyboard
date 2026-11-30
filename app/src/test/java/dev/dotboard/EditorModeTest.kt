package dev.dotboard

import android.text.InputType
import android.view.inputmethod.EditorInfo
import dev.dotboard.ime.EditorMode
import dev.dotboard.ime.EnterAction
import dev.dotboard.ime.FieldKind
import dev.dotboard.keyboard.Page
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorModeTest {
    private fun mode(type: Int, options: Int = 0, label: String? = null, id: Int = 0) =
        EditorMode.from(type, options, label, id)

    private val text = InputType.TYPE_CLASS_TEXT

    @Test fun plainTextWithDone() {
        val m = mode(text, EditorInfo.IME_ACTION_DONE)
        assertEquals(FieldKind.TEXT, m.kind)
        assertEquals(EnterAction.DONE, m.enterAction)
        assertEquals(EditorInfo.IME_ACTION_DONE, m.actionId)
        assertFalse(m.isPassword)
        assertEquals(Page.ALPHA, m.initialPage)
    }

    @Test fun searchField() {
        assertEquals(EnterAction.SEARCH, mode(text, EditorInfo.IME_ACTION_SEARCH).enterAction)
    }

    @Test fun multilineWithNoEnterActionInsertsNewline() {
        val m = mode(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION)
        assertTrue(m.isMultiLine)
        assertEquals(EnterAction.NEWLINE, m.enterAction)
    }

    @Test fun multilineWithSendActionSends() {
        val m = mode(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_SEND)
        assertEquals(EnterAction.SEND, m.enterAction)
    }

    @Test fun singleLineUnspecifiedSendsKeyEvent() {
        assertEquals(EnterAction.KEY_EVENT, mode(text, EditorInfo.IME_ACTION_UNSPECIFIED).enterAction)
    }

    @Test fun customActionLabelWins() {
        val m = mode(text, EditorInfo.IME_ACTION_DONE, label = "Log in", id = 42)
        assertEquals(EnterAction.CUSTOM, m.enterAction)
        assertEquals(42, m.actionId)
        assertEquals("Log in", m.actionLabel)
    }

    @Test fun passwordVariantsAreSensitive() {
        listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        ).forEach { v ->
            val m = mode(text or v)
            assertTrue("variation $v", m.isPassword && m.isSensitive)
            assertFalse(m.allowsAutoCaps)
            assertFalse(m.allowsDoubleSpacePeriod)
        }
        val pin = mode(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        assertTrue(pin.isSensitive)
        assertEquals(Page.NUMBER, pin.initialPage)
    }

    @Test fun emailAndUri() {
        assertEquals(FieldKind.EMAIL, mode(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS).kind)
        assertEquals(FieldKind.EMAIL, mode(text or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS).kind)
        assertEquals(FieldKind.URI, mode(text or InputType.TYPE_TEXT_VARIATION_URI).kind)
        assertFalse(mode(text or InputType.TYPE_TEXT_VARIATION_URI).allowsDoubleSpacePeriod)
    }

    @Test fun numericClassesPickNumberPads() {
        assertEquals(Page.NUMBER, mode(InputType.TYPE_CLASS_NUMBER).initialPage)
        assertEquals(Page.PHONE, mode(InputType.TYPE_CLASS_PHONE).initialPage)
        assertEquals(Page.NUMBER, mode(InputType.TYPE_CLASS_DATETIME).initialPage)
    }

    @Test fun nullTypeUsesKeyEvents() {
        val m = mode(InputType.TYPE_NULL)
        assertEquals(FieldKind.RAW, m.kind)
        assertEquals(EnterAction.KEY_EVENT, m.enterAction)
    }
}

package dev.dotboard.ime

import android.text.InputType
import android.view.inputmethod.EditorInfo
import dev.dotboard.keyboard.Page

enum class FieldKind { TEXT, EMAIL, URI, NUMBER, PHONE, DATETIME, RAW }

enum class EnterAction {
    /** Insert a line break (multi-line fields, or IME_FLAG_NO_ENTER_ACTION). */
    NEWLINE,

    /** Send a hardware-style ENTER key event (TYPE_NULL fields, single-line without action). */
    KEY_EVENT,
    GO, SEARCH, SEND, NEXT, DONE, PREVIOUS,

    /** EditorInfo.actionLabel supplied by the app. */
    CUSTOM,
}

/**
 * Everything the keyboard needs to know about the focused field, decoded from raw EditorInfo
 * ints so it can be unit-tested on the JVM. Mirrors the rules used by AOSP LatinIME
 * (InputAttributes / InputTypeUtils.getImeOptionsActionIdFromEditorInfo).
 */
data class EditorMode(
    val kind: FieldKind,
    val isPassword: Boolean,
    val isMultiLine: Boolean,
    val enterAction: EnterAction,
    /** The action id to pass to performEditorAction when [enterAction] is an action. */
    val actionId: Int,
    val actionLabel: String?,
    /** Whether the field allows auto-capitalisation (it also has to ask for it via caps flags). */
    val allowsAutoCaps: Boolean,
) {
    val initialPage: Page
        get() = when (kind) {
            FieldKind.NUMBER, FieldKind.DATETIME -> Page.NUMBER
            FieldKind.PHONE -> Page.PHONE
            else -> Page.ALPHA
        }

    /** Never preview clipboard text, keys or other content where it could leak a secret. */
    val isSensitive: Boolean get() = isPassword

    /** Double-space-to-period only makes sense in prose fields. */
    val allowsDoubleSpacePeriod: Boolean get() = kind == FieldKind.TEXT && !isPassword

    companion object {
        val DEFAULT = from(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_UNSPECIFIED, null, 0)

        fun from(inputType: Int, imeOptions: Int, actionLabel: CharSequence?, customActionId: Int): EditorMode {
            val cls = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            val kind = when (cls) {
                InputType.TYPE_CLASS_NUMBER -> FieldKind.NUMBER
                InputType.TYPE_CLASS_PHONE -> FieldKind.PHONE
                InputType.TYPE_CLASS_DATETIME -> FieldKind.DATETIME
                InputType.TYPE_CLASS_TEXT -> when (variation) {
                    InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                    InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldKind.EMAIL
                    InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URI
                    else -> FieldKind.TEXT
                }
                else -> FieldKind.RAW // TYPE_NULL: terminals and other key-event driven views
            }
            val isPassword = when (cls) {
                InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                else -> false
            }
            val isMultiLine = cls == InputType.TYPE_CLASS_TEXT &&
                (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

            val rawAction = imeOptions and EditorInfo.IME_MASK_ACTION
            val noEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
            val label = actionLabel?.toString()?.takeIf { it.isNotBlank() }
            val enterAction = when {
                kind == FieldKind.RAW -> EnterAction.KEY_EVENT
                noEnterAction -> if (isMultiLine) EnterAction.NEWLINE else EnterAction.KEY_EVENT
                label != null -> EnterAction.CUSTOM
                else -> when (rawAction) {
                    EditorInfo.IME_ACTION_GO -> EnterAction.GO
                    EditorInfo.IME_ACTION_SEARCH -> EnterAction.SEARCH
                    EditorInfo.IME_ACTION_SEND -> EnterAction.SEND
                    EditorInfo.IME_ACTION_NEXT -> EnterAction.NEXT
                    EditorInfo.IME_ACTION_DONE -> EnterAction.DONE
                    EditorInfo.IME_ACTION_PREVIOUS -> EnterAction.PREVIOUS
                    else -> if (isMultiLine) EnterAction.NEWLINE else EnterAction.KEY_EVENT
                }
            }
            val actionId = if (enterAction == EnterAction.CUSTOM) customActionId else rawAction
            val allowsAutoCaps = kind == FieldKind.TEXT && !isPassword
            return EditorMode(kind, isPassword, isMultiLine, enterAction, actionId, label, allowsAutoCaps)
        }
    }
}

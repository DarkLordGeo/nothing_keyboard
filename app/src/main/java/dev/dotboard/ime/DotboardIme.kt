package dev.dotboard.ime

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import dev.dotboard.clipboard.ClipState
import dev.dotboard.clipboard.ClipboardController
import dev.dotboard.clipboard.ToolbarConfig
import dev.dotboard.clipboard.ToolbarView
import dev.dotboard.emoji.EmojiPanelView
import dev.dotboard.feedback.HapticEngine
import dev.dotboard.feedback.SoundEngine
import dev.dotboard.keyboard.Key
import dev.dotboard.keyboard.KeyKind
import dev.dotboard.keyboard.KeyboardLayout
import dev.dotboard.keyboard.KeyboardView
import dev.dotboard.keyboard.Language
import dev.dotboard.keyboard.Layouts
import dev.dotboard.keyboard.Page
import dev.dotboard.keyboard.ShiftState
import dev.dotboard.settings.KeyboardSettings
import dev.dotboard.settings.SettingsActivity
import dev.dotboard.settings.SettingsRepository
import dev.dotboard.theme.KeyboardBackground
import dev.dotboard.theme.KeyboardTheme
import dev.dotboard.theme.ThemeComposer
import dev.dotboard.theme.Themes
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import dev.dotboard.keyboard.KeyboardTokens
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * The input method service. Owns the keyboard lifecycle and all text editing via
 * InputConnection; rendering lives in [KeyboardView] / [ToolbarView].
 *
 * Privacy: nothing typed or pasted is logged, stored or sent anywhere. The app requests no
 * permissions at all (not even INTERNET).
 */
class DotboardIme : InputMethodService(), KeyboardView.Listener, ToolbarView.Listener, EmojiPanelView.Listener {

    private val scope = MainScope()
    private lateinit var repository: SettingsRepository
    private lateinit var sound: SoundEngine
    private lateinit var clipboard: ClipboardController
    private var settings = KeyboardSettings()

    private var root: LinearLayout? = null
    private var background: KeyboardBackground? = null
    private var shownTheme: KeyboardTheme? = null
    private var themeAnimator: ValueAnimator? = null
    private var keyboardView: KeyboardView? = null
    private var toolbar: ToolbarView? = null
    private var emojiPanel: EmojiPanelView? = null

    private val shift = ShiftState()
    private var mode = EditorMode.DEFAULT
    private var page = Page.ALPHA
    private var language = Language.ENGLISH
    private var inputViewActive = false
    private var lastSpaceTime = 0L
    private var selStart = -1
    private var selEnd = -1
    private val layoutCache = HashMap<String, KeyboardLayout>()
    private val capsRunnable = Runnable { updateAutoCaps() }

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository(this)
        sound = SoundEngine(this)
        clipboard = ClipboardController(this) { state -> toolbar?.clip = state }
        // One small synchronous read so the very first keyboard already has the right theme and
        // options (the same trade-off LatinIME makes with SharedPreferences).
        settings = runBlocking { repository.settings.first() }
        language = sessionLanguageFor(settings.language)
        applySettings(settings)
        scope.launch { repository.settings.collect { applySettings(it) } }
    }

    override fun onDestroy() {
        scope.cancel()
        clipboard.stop()
        sound.release()
        keyboardView?.cancelAllPointers()
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        keyboardView?.cancelAllPointers()
        val kv = KeyboardView(this, this)
        val tb = ToolbarView(this, this)
        val ep = EmojiPanelView(this, this).apply { visibility = View.GONE }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(tb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(kv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(ep, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            // Keys must never sit under the nav buttons / gesture bar. See applySystemBarPadding().
            ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
                applySystemBarPadding()
                insets
            }
        }
        window?.window?.decorView?.setOnApplyWindowInsetsListener { v, insets ->
            applySystemBarPadding()
            v.onApplyWindowInsets(insets)
        }
        val bg = KeyboardBackground(resources.displayMetrics.density)
        container.background = bg
        background = bg
        shownTheme = null
        root = container
        keyboardView = kv
        toolbar = tb
        emojiPanel = ep
        applySettingsToViews()
        updateLayout()
        return container
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    /**
     * Pads the keyboard above the navigation bar and away from side cutouts.
     *
     * Since Android 15 the IME window is edge-to-edge and extends behind the nav bar. The inset
     * delivered to our own view can arrive already consumed by the framework's IME container
     * (it showed up as 0 on Android 16), so read it from the window's root insets instead and
     * ignore visibility, which is what decides where the system really draws the nav buttons.
     */
    private fun applySystemBarPadding() {
        val container = root ?: return
        val decor = window?.window?.decorView ?: return
        val raw = decor.rootWindowInsets ?: return
        val insets = WindowInsetsCompat.toWindowInsetsCompat(raw, decor)
        val nav = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars())
        val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
        val left = maxOf(nav.left, cutout.left)
        val right = maxOf(nav.right, cutout.right)
        val bottom = nav.bottom
        if (container.paddingLeft != left || container.paddingRight != right || container.paddingBottom != bottom) {
            container.setPadding(left, 0, right, bottom)
        }
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val newMode = EditorMode.from(info.inputType, info.imeOptions, info.actionLabel, info.actionId)
        val keepPage = restarting && newMode.initialPage == mode.initialPage
        mode = newMode
        if (!keepPage) page = mode.initialPage
        if (!restarting) shift.reset()
        language = sessionLanguageFor(settings.language)
        selStart = info.initialSelStart
        selEnd = info.initialSelEnd
        lastSpaceTime = 0L
        inputViewActive = true

        keyboardView?.apply {
            enterAction = mode.enterAction
            enterLabel = mode.actionLabel
            keyPreviewEnabled = settings.keyPopupEnabled && !mode.isSensitive
        }
        toolbar?.apply {
            sensitiveField = mode.isSensitive
            resetSession()
            hasSelection = info.initialSelStart >= 0 && info.initialSelStart != info.initialSelEnd
        }
        updateLayout()
        applySystemBarPadding()
        root?.post { applySystemBarPadding() }
        if (toolbarConfig().isVisible) clipboard.start()
        if (settings.autoCapitalize && mode.allowsAutoCaps && language.hasCase && page == Page.ALPHA) {
            shift.applyAutoCaps(info.initialCapsMode != 0)
            syncShiftView()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        showEmojiPanel(false)
        inputViewActive = false
        clipboard.stop()
        toolbar?.clip = ClipState.EMPTY
        keyboardView?.cancelAllPointers()
        keyboardView?.removeCallbacks(capsRunnable)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        keyboardView?.cancelAllPointers()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selStart = newSelStart
        selEnd = newSelEnd
        toolbar?.hasSelection = newSelStart >= 0 && newSelStart != newSelEnd
        scheduleCapsUpdate()
    }

    // ------------------------------------------------------------------ settings

    private fun toolbarConfig() = ToolbarConfig(settings.clipboardStripEnabled, settings.pasteButtonEnabled)

    private fun sessionLanguageFor(preferred: Language): Language = when {
        !settings.georgianEnabled -> Language.ENGLISH
        // Addresses are Latin-only; start these fields in English (the globe key still works).
        mode.kind == FieldKind.EMAIL || mode.kind == FieldKind.URI -> Language.ENGLISH
        else -> preferred
    }

    private fun applySettings(new: KeyboardSettings) {
        val old = settings
        settings = new
        sound.volume = new.soundVolume
        sound.profile = new.soundProfile
        if (new.soundEnabled) sound.ensureLoaded()
        if (old.georgianEnabled != new.georgianEnabled || old.language != new.language) {
            language = sessionLanguageFor(new.language)
            updateLayout()
        }
        val wasVisible = ToolbarConfig(old.clipboardStripEnabled, old.pasteButtonEnabled).isVisible
        if (inputViewActive && wasVisible != toolbarConfig().isVisible) {
            if (toolbarConfig().isVisible) clipboard.start() else {
                clipboard.stop()
                toolbar?.clip = ClipState.EMPTY
            }
        }
        applySettingsToViews()
    }

    private fun applySettingsToViews() {
        val theme = ThemeComposer.compose(Themes.byId(settings.themeId), settings.style)
        applyTheme(theme)
        keyboardView?.keyPreviewEnabled = settings.keyPopupEnabled && !mode.isSensitive
        toolbar?.config = toolbarConfig()
        emojiPanel?.emojiStyle = settings.emojiStyle
        window?.window?.let { w ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                @Suppress("DEPRECATION")
                w.navigationBarColor = theme.background
            }
            WindowCompat.getInsetsController(w, w.decorView).isAppearanceLightNavigationBars = !theme.isDark
        }
        updateLayout()
    }

    /** Switches theme; when the keyboard is on screen, crossfades every colour token briefly. */
    private fun applyTheme(target: KeyboardTheme) {
        val current = shownTheme
        if (current == target) return
        themeAnimator?.cancel()
        themeAnimator = null
        if (current == null || !inputViewActive || root?.isShown != true) {
            setThemeNow(target)
            return
        }
        // shownTheme is updated to the target id up front, so a repeated apply is a no-op.
        shownTheme = target
        themeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = KeyboardTokens.THEME_CROSSFADE_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { paint(Themes.blend(current, target, it.animatedValue as Float)) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (themeAnimator === animation) themeAnimator = null
                    paint(target)
                }
            })
            start()
        }
    }

    private fun setThemeNow(theme: KeyboardTheme) {
        shownTheme = theme
        paint(theme)
    }

    private fun paint(theme: KeyboardTheme) {
        background?.theme = theme
        keyboardView?.theme = theme
        emojiPanel?.theme = theme
        toolbar?.theme = theme
    }

    private fun showLanguageKey(): Boolean =
        settings.georgianEnabled || shouldOfferImeSwitch()

    @Suppress("DEPRECATION")
    private fun shouldOfferImeSwitch(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        shouldOfferSwitchingToNextInputMethod()
    } else {
        val token = window?.window?.attributes?.token ?: return false
        getSystemService(InputMethodManager::class.java)?.shouldOfferSwitchingToNextInputMethod(token) == true
    }

    private fun updateLayout() {
        val kv = keyboardView ?: return
        val showLang = showLanguageKey()
        val kindKey = when (mode.kind) {
            FieldKind.EMAIL, FieldKind.URI, FieldKind.DATETIME -> mode.kind.name
            else -> "T"
        }
        val cacheKey = "$page|$language|$kindKey|$showLang"
        kv.layout = layoutCache.getOrPut(cacheKey) { Layouts.build(page, language, mode, showLang) }
        syncShiftView()
    }

    private fun syncShiftView() {
        keyboardView?.shiftMode = if (page == Page.ALPHA) shift.mode else ShiftState.Mode.OFF
    }

    // ------------------------------------------------------------------ keyboard callbacks

    override fun onKeyPress(key: Key) {
        playFeedback(key)
        when (key.kind) {
            KeyKind.SHIFT -> {
                shift.onShiftTap(SystemClock.uptimeMillis())
                syncShiftView()
            }
            KeyKind.DELETE -> handleDelete()
            else -> Unit
        }
    }

    override fun onKeyCommit(key: Key, text: String?) {
        when (key.kind) {
            KeyKind.CHAR -> if (text != null) commitCharacter(text)
            KeyKind.SPACE -> handleSpace()
            KeyKind.ENTER -> handleEnter()
            KeyKind.TO_SYMBOLS -> setPage(Page.SYMBOLS)
            KeyKind.TO_SYMBOLS_2 -> setPage(Page.SYMBOLS_2)
            KeyKind.TO_ALPHA -> setPage(Page.ALPHA)
            KeyKind.LANGUAGE -> switchLanguage()
            KeyKind.SHIFT, KeyKind.DELETE -> Unit
        }
    }

    override fun onDeleteRepeat() = handleDelete()

    override fun onKeyLongPress(key: Key): Boolean = when (key.kind) {
        KeyKind.SPACE, KeyKind.LANGUAGE -> {
            haptic(long = true)
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            true
        }
        KeyKind.SHIFT -> {
            haptic(long = true)
            shift.lock()
            syncShiftView()
            true
        }
        KeyKind.TO_SYMBOLS -> {
            haptic(long = true)
            onOpenSettings()
            true
        }
        KeyKind.CHAR -> if (key.opensEmoji) {
            haptic(long = true)
            showEmojiPanel(true)
            true
        } else {
            false
        }
        else -> false
    }

    override fun onMoreKeysShown() = haptic(long = false)

    /** TrackPoint: arrow-key steps; with Shift on, extends the selection like a desktop. */
    override fun onCursorNudge(dx: Int, dy: Int) {
        val v = keyboardView ?: return
        if (settings.hapticsEnabled) {
            v.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) android.view.HapticFeedbackConstants.TEXT_HANDLE_MOVE
                else android.view.HapticFeedbackConstants.CLOCK_TICK,
            )
        }
        val code = when {
            dx < 0 -> KeyEvent.KEYCODE_DPAD_LEFT
            dx > 0 -> KeyEvent.KEYCODE_DPAD_RIGHT
            dy < 0 -> KeyEvent.KEYCODE_DPAD_UP
            dy > 0 -> KeyEvent.KEYCODE_DPAD_DOWN
            else -> return
        }
        val ic = currentInputConnection ?: return
        val meta = if (shift.isShifted && page == Page.ALPHA) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
    }

    /**
     * Selection actions are performed by the keyboard itself instead of being delegated to the
     * app (performContextMenuAction), because apps implement those inconsistently — some treat
     * "cut" as copy, Compose fields may ignore them. Plain InputConnection calls behave the same
     * everywhere.
     */
    override fun onSelectionAction(action: ToolbarView.SelectionAction) {
        val ic = currentInputConnection ?: return
        when (action) {
            ToolbarView.SelectionAction.SELECT_ALL -> {
                val extracted = ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
                val length = extracted?.text?.length
                if (length != null && extracted.partialStartOffset < 0) {
                    ic.setSelection(0, length)
                } else {
                    ic.performContextMenuAction(android.R.id.selectAll)
                }
            }
            ToolbarView.SelectionAction.COPY -> {
                val selected = ic.getSelectedText(0)?.toString()
                if (!selected.isNullOrEmpty()) {
                    copyToClipboard(selected)
                    toolbar?.confirm(action)
                }
            }
            // By user request, Cut only removes the selection; the clipboard is left untouched.
            ToolbarView.SelectionAction.CUT -> {
                if (!ic.getSelectedText(0).isNullOrEmpty()) ic.commitText("", 1)
            }
            ToolbarView.SelectionAction.PASTE -> {
                val text = clipboard.currentText()
                if (!text.isNullOrEmpty()) ic.commitText(text, 1) // replaces the selection
            }
        }
    }

    override fun onClearClipboard() {
        val cm = getSystemService(android.content.ClipboardManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cm.clearPrimaryClip()
        } else {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
        }
        haptic(long = false)
        clipboard.refresh()
    }

    // ------------------------------------------------------------------ emoji keyboard

    private fun showEmojiPanel(show: Boolean) {
        val kv = keyboardView ?: return
        val ep = emojiPanel ?: return
        if (show == (ep.visibility == View.VISIBLE)) return
        if (show) {
            kv.cancelAllPointers()
            ep.panelHeight = kv.height
            ep.onShown()
            kv.visibility = View.GONE
            ep.visibility = View.VISIBLE
        } else {
            ep.visibility = View.GONE
            kv.visibility = View.VISIBLE
        }
    }

    override fun onEmojiFeedback() {
        if (settings.soundEnabled) sound.play(SoundEngine.Kind.STANDARD)
        haptic(long = false)
    }

    override fun onEmoji(emoji: String) {
        currentInputConnection?.commitText(emoji, 1)
        lastSpaceTime = 0L
    }

    override fun onEmojiDelete() = handleDelete()

    override fun onEmojiExit() = showEmojiPanel(false)

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(android.content.ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Dotboard", text))
    }

    override fun onShiftReleased(chorded: Boolean) {
        if (chorded && !shift.isLocked) {
            shift.reset()
            syncShiftView()
        }
    }

    // ------------------------------------------------------------------ toolbar callbacks

    override fun onToolbarPress() {
        if (settings.soundEnabled) sound.play(SoundEngine.Kind.STANDARD)
        haptic(long = false)
    }

    override fun onPasteClipboard(fromStrip: Boolean) {
        val text = clipboard.currentText()
        val ic = currentInputConnection
        if (text.isNullOrEmpty() || ic == null) return
        ic.commitText(text, 1)
        toolbar?.flashPasted()
        lastSpaceTime = 0L
        scheduleCapsUpdate()
    }

    private fun onOpenSettings() {
        val intent = Intent(this, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        requestHideSelf(0)
        startActivity(intent)
    }

    // ------------------------------------------------------------------ input logic

    private fun commitCharacter(text: String) {
        val ic = currentInputConnection ?: return
        if (mode.kind == FieldKind.RAW && text.length == 1) {
            sendKeyChar(text[0])
        } else {
            ic.commitText(text, 1)
        }
        lastSpaceTime = 0L
        if (keyboardView?.isShiftKeyHeld != true) {
            shift.onCharacterTyped()
            syncShiftView()
        }
        if (TextOps.mayChangeCaps(text) || capsCharactersField()) updateAutoCaps()
    }

    private fun handleSpace() {
        val ic = currentInputConnection ?: return
        if (mode.kind == FieldKind.RAW) {
            sendKeyChar(' ')
            return
        }
        val now = SystemClock.uptimeMillis()
        if (settings.doubleSpacePeriod && mode.allowsDoubleSpacePeriod && page == Page.ALPHA &&
            now - lastSpaceTime < DOUBLE_SPACE_MS &&
            TextOps.shouldInsertPeriod(ic.getTextBeforeCursor(2, 0))
        ) {
            ic.beginBatchEdit()
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            ic.endBatchEdit()
            lastSpaceTime = 0L
        } else {
            ic.commitText(" ", 1)
            lastSpaceTime = now
        }
        updateAutoCaps()
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        lastSpaceTime = 0L
        when (mode.enterAction) {
            EnterAction.NEWLINE -> ic.commitText("\n", 1)
            EnterAction.KEY_EVENT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            else -> ic.performEditorAction(mode.actionId)
        }
        updateAutoCaps()
    }

    private fun handleDelete() {
        val ic = currentInputConnection ?: return
        lastSpaceTime = 0L
        if (mode.kind == FieldKind.RAW) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val hasSelection = if (selStart >= 0 && selEnd >= 0) {
            selStart != selEnd
        } else {
            !ic.getSelectedText(0).isNullOrEmpty()
        }
        if (hasSelection) {
            ic.commitText("", 1)
        } else {
            val before = ic.getTextBeforeCursor(MAX_GRAPHEME_LOOKBACK, 0)
            if (before.isNullOrEmpty()) {
                // Nothing (visible) before the cursor: let the app see a real DEL key, which is
                // how chip/tag fields and some web editors expect to be told.
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            } else {
                ic.deleteSurroundingText(TextOps.graphemeLengthBefore(before), 0)
            }
        }
        updateAutoCaps()
    }

    private fun setPage(newPage: Page) {
        page = newPage
        updateLayout()
        if (newPage == Page.ALPHA) updateAutoCaps()
    }

    private fun switchLanguage() {
        if (settings.georgianEnabled) {
            language = if (language == Language.ENGLISH) Language.GEORGIAN else Language.ENGLISH
            val chosen = language
            // Remembered for next time; the Flow echo is a no-op because language already matches.
            settings = settings.copy(language = chosen)
            scope.launch { repository.setLanguage(chosen) }
            updateLayout()
            updateAutoCaps()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToNextInputMethod(false)
        } else {
            @Suppress("DEPRECATION")
            window?.window?.attributes?.token?.let {
                getSystemService(InputMethodManager::class.java)?.switchToNextInputMethod(it, false)
            }
        }
    }

    private fun capsCharactersField(): Boolean =
        ((currentInputEditorInfo?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0

    private fun scheduleCapsUpdate() {
        val kv = keyboardView ?: return
        kv.removeCallbacks(capsRunnable)
        kv.post(capsRunnable)
    }

    /** Follows the editor's own capitalisation request (TYPE_TEXT_FLAG_CAP_*). */
    private fun updateAutoCaps() {
        if (!inputViewActive) return
        // A manual shift or caps lock is the user's choice; no need to ask the editor.
        if (shift.mode == ShiftState.Mode.MANUAL || shift.isLocked) return
        val shouldCap = if (settings.autoCapitalize && mode.allowsAutoCaps && language.hasCase && page == Page.ALPHA) {
            val info = currentInputEditorInfo
            val ic = currentInputConnection
            info != null && ic != null && ic.getCursorCapsMode(info.inputType) != 0
        } else {
            false
        }
        shift.applyAutoCaps(shouldCap)
        syncShiftView()
    }

    // ------------------------------------------------------------------ feedback

    private fun playFeedback(key: Key) {
        if (settings.soundEnabled) {
            sound.play(
                when (key.kind) {
                    KeyKind.CHAR -> SoundEngine.Kind.STANDARD
                    KeyKind.DELETE -> SoundEngine.Kind.DELETE
                    else -> SoundEngine.Kind.SPACE
                },
            )
        }
        haptic(long = false)
    }

    private fun haptic(long: Boolean) {
        if (!settings.hapticsEnabled) return
        val v = keyboardView ?: return
        if (long) HapticEngine.longPress(v) else HapticEngine.keyTap(v)
    }

    private companion object {
        const val DOUBLE_SPACE_MS = 450L
        const val MAX_GRAPHEME_LOOKBACK = 16
    }
}

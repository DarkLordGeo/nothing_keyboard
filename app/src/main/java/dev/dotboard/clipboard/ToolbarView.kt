package dev.dotboard.clipboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import dev.dotboard.R
import dev.dotboard.keyboard.Icons
import dev.dotboard.keyboard.KeyboardTokens
import dev.dotboard.theme.KeyboardTheme
import dev.dotboard.theme.Themes
import kotlin.math.roundToInt

/** Which utility elements are shown. Each flag is independent of the other. */
data class ToolbarConfig(val showStrip: Boolean, val showPaste: Boolean) {
    /** The row disappears entirely (reclaiming its height) when both features are off. */
    val isVisible: Boolean get() = showStrip || showPaste
}

/**
 * The utility row above the keys: clipboard strip (latest clip preview, tap to paste, × to clear)
 * and the dedicated Paste button. Settings are reached from the launcher or by long-pressing ?123.
 */
@SuppressLint("ViewConstructor")
class ToolbarView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        fun onPasteClipboard(fromStrip: Boolean)
        fun onToolbarPress()
        fun onSelectionAction(action: SelectionAction)

        /** × on the strip: empty the system clipboard. */
        fun onClearClipboard()
    }

    private val d = resources.displayMetrics.density

    var theme: KeyboardTheme = Themes.default
        set(value) {
            field = value
            invalidate()
        }

    var config = ToolbarConfig(showStrip = true, showPaste = true)
        set(value) {
            if (field == value) return
            field = value
            visibility = if (value.isVisible) VISIBLE else GONE
            requestLayout()
            invalidate()
            accessibility.invalidateRoot()
        }

    var clip: ClipState = ClipState.EMPTY
        set(value) {
            if (field.text != value.text) dismissedText = null
            field = value
            invalidate()
            accessibility.invalidateRoot()
        }

    enum class SelectionAction(val label: Int) {
        SELECT_ALL(R.string.sel_select_all), CUT(R.string.sel_cut), PASTE(R.string.paste), COPY(R.string.sel_copy)
    }

    /**
     * Text is selected: the row turns into Select all · Cut · Paste · Copy (Copy rightmost, where
     * Paste normally sits), replacing the need for the app's floating text menu.
     */
    var hasSelection = false
        set(value) {
            if (field == value) return
            field = value
            pressed = NONE
            invalidate()
            accessibility.invalidateRoot()
        }

    private val selectionActions: List<SelectionAction>
        get() = buildList {
            add(SelectionAction.SELECT_ALL)
            if (!sensitiveField) add(SelectionAction.CUT)
            if (clip.hasText) add(SelectionAction.PASTE)
            if (!sensitiveField) add(SelectionAction.COPY)
        }
    private val actionRects = Array(4) { RectF() }
    private var confirmed: SelectionAction? = null
    private var confirmedUntil = 0L

    /** Brief "Copied ✓" on the pressed action so the user knows it worked. */
    fun confirm(action: SelectionAction) {
        confirmed = action
        confirmedUntil = SystemClock.uptimeMillis() + KeyboardTokens.CONFIRM_FLASH_MS
        invalidate()
        postDelayed({ invalidate() }, KeyboardTokens.CONFIRM_FLASH_MS + 16)
    }

    private fun layoutActions(actions: List<SelectionAction>) {
        val edge = (KeyboardTokens.PAD_H_DP + KeyboardTokens.GAP_H_DP / 2f) * d
        val gap = KeyboardTokens.GAP_H_DP * d
        val top = KeyboardTokens.CHIP_INSET_V_DP * d
        val bottom = height - KeyboardTokens.CHIP_INSET_V_DP * d * 0.5f
        val w = (width - edge * 2 - gap * (actions.size - 1)) / actions.size
        for (i in actions.indices) {
            val left = edge + i * (w + gap)
            actionRects[i].set(left, top, left + w, bottom)
        }
    }

    private fun drawSelectionActions(canvas: Canvas, t: KeyboardTheme) {
        val actions = selectionActions
        layoutActions(actions)
        for ((i, a) in actions.withIndex()) {
            val r = actionRects[i]
            val primary = a == SelectionAction.COPY
            val isPressed = pressed == ACTION_BASE + i
            fill.color = when {
                primary -> if (isPressed) t.actionKeyPressed else t.actionKey
                else -> if (isPressed) t.functionKeyPressed else t.functionKey
            }
            canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fill)
            pillText.color = if (primary) t.actionKeyText else t.functionKeyText
            pillText.alpha = 255
            val confirming = confirmed == a && SystemClock.uptimeMillis() < confirmedUntil
            val label = if (confirming) context.getString(R.string.sel_copied) else context.getString(a.label)
            val shown = TextUtils.ellipsize(label, pillText, r.width() - 12f * d, TextUtils.TruncateAt.END)
            val baseline = r.centerY() - (pillText.fontMetrics.ascent + pillText.fontMetrics.descent) / 2f
            canvas.drawText(shown, 0, shown.length, r.centerX() - pillText.measureText(shown, 0, shown.length) / 2f, baseline, pillText)
        }
    }

    /** Password fields: never render clipboard contents. */
    var sensitiveField = false
        set(value) {
            field = value
            invalidate()
        }

    /** The user hid this exact clip with ×; cleared when the clip changes or input ends. */
    private var dismissedText: String? = null
    private var pastedFlashUntil = 0L

    private val showsPreview: Boolean
        get() = clip.hasText && clip.text != dismissedText

    fun resetSession() {
        dismissedText = null
        pastedFlashUntil = 0L
        pressed = NONE
    }

    fun flashPasted() {
        pastedFlashUntil = SystemClock.uptimeMillis() + KeyboardTokens.CONFIRM_FLASH_MS
        invalidate()
        postDelayed({ invalidate() }, KeyboardTokens.CONFIRM_FLASH_MS + 16)
    }

    // ------------------------------------------------------------------ geometry

    private val height0 = (KeyboardTokens.TOOLBAR_HEIGHT_DP * d).roundToInt()
    private val pasteRect = RectF()
    private val selectAllRect = RectF()
    private val chipRect = RectF()
    private val closeRect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), if (config.isVisible) height0 else 0)
    }

    /** Aligned to the key grid: same outer margin as the keys (pad + half gap). */
    private fun layoutParts() {
        val h = height.toFloat()
        val edge = (KeyboardTokens.PAD_H_DP + KeyboardTokens.GAP_H_DP / 2f) * d
        val top = KeyboardTokens.CHIP_INSET_V_DP * d
        val bottom = h - KeyboardTokens.CHIP_INSET_V_DP * d * 0.5f
        val gap = KeyboardTokens.GAP_H_DP * d
        var right = width - edge
        if (config.showPaste) {
            pasteRect.set(right - KeyboardTokens.PASTE_PILL_WIDTH_DP * d, top, right, bottom)
            right = pasteRect.left - gap
        } else {
            pasteRect.setEmpty()
        }
        // "Select all" always sits immediately left of Paste (or at the right edge without it).
        selectAllRect.set(right - KeyboardTokens.SELECT_ALL_PILL_WIDTH_DP * d, top, right, bottom)
        right = selectAllRect.left - gap
        if (config.showStrip) {
            chipRect.set(edge, top, right, bottom)
            closeRect.set(chipRect.right - chipRect.height() * 1.1f, chipRect.top, chipRect.right, chipRect.bottom)
        } else {
            chipRect.setEmpty()
            closeRect.setEmpty()
        }
    }

    // ------------------------------------------------------------------ drawing

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = KeyboardTokens.TOOLBAR_TEXT_DP * d
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val pillText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = KeyboardTokens.TOOLBAR_TEXT_DP * d
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val isFlashing: Boolean get() = SystemClock.uptimeMillis() < pastedFlashUntil

    override fun onDraw(canvas: Canvas) {
        layoutParts()
        val t = theme
        if (hasSelection) {
            drawSelectionActions(canvas, t)
            return
        }
        if (config.showStrip) drawStrip(canvas, t)
        drawSelectAllPill(canvas, t)
        if (config.showPaste) drawPastePill(canvas, t)
    }

    private fun alphaFor(enabled: Boolean) = if (enabled) 255 else (255 * KeyboardTokens.DISABLED_ALPHA).toInt()

    private fun drawSelectAllPill(canvas: Canvas, t: KeyboardTheme) {
        val r = selectAllRect
        fill.color = if (pressed == SELECT_ALL) t.functionKeyPressed else t.functionKey
        canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fill)
        pillText.color = t.functionKeyText
        pillText.alpha = 255
        val label = context.getString(R.string.sel_select_all)
        val shown = TextUtils.ellipsize(label, pillText, r.width() - 12f * d, TextUtils.TruncateAt.END)
        val baseline = r.centerY() - (pillText.fontMetrics.ascent + pillText.fontMetrics.descent) / 2f
        canvas.drawText(shown, 0, shown.length, r.centerX() - pillText.measureText(shown, 0, shown.length) / 2f, baseline, pillText)
    }

    private fun drawPastePill(canvas: Canvas, t: KeyboardTheme) {
        val r = pasteRect
        val radius = r.height() / 2f
        val enabled = clip.hasText || isFlashing
        fill.color = if (pressed == PASTE && enabled) t.functionKeyPressed else t.functionKey
        canvas.drawRoundRect(r, radius, radius, fill)

        val flashing = isFlashing
        val iconSize = KeyboardTokens.TOOLBAR_ICON_DP * d
        val label = context.getString(if (flashing) R.string.paste_done else R.string.paste)
        val labelW = pillText.measureText(label)
        val gap = 6f * d
        val startX = r.centerX() - (iconSize + gap + labelW) / 2f
        stroke.color = if (flashing) t.accent else t.functionKeyText
        stroke.alpha = alphaFor(enabled)
        Icons.draw(canvas, if (flashing) Icons.done else Icons.clipboard, startX + iconSize / 2f, r.centerY(), iconSize, stroke)
        stroke.alpha = 255
        pillText.color = t.functionKeyText
        pillText.alpha = alphaFor(enabled)
        val baseline = r.centerY() - (pillText.fontMetrics.ascent + pillText.fontMetrics.descent) / 2f
        canvas.drawText(label, startX + iconSize + gap, baseline, pillText)
        if (clip.isFresh && !flashing && !config.showStrip) {
            fill.color = t.accent
            canvas.drawCircle(r.right - radius * 0.55f, r.top + radius * 0.55f, 2.5f * d, fill)
        }
    }

    private fun drawStrip(canvas: Canvas, t: KeyboardTheme) {
        val radius = chipRect.height() / 2f
        val hasPreview = showsPreview
        fill.color = if (pressed == CHIP && hasPreview) t.stripChipPressed else t.stripChip
        canvas.drawRoundRect(chipRect, radius, radius, fill)

        // Leading glyph: clipboard, the accent check right after a paste, or the fresh-clip dot.
        val glyphCx = chipRect.left + radius + 2f * d
        val showConfirm = isFlashing && !config.showPaste
        stroke.color = if (showConfirm) t.accent else t.stripSubtleText
        Icons.draw(canvas, if (showConfirm) Icons.done else Icons.clipboard, glyphCx, chipRect.centerY(), KeyboardTokens.TOOLBAR_ICON_DP * d * 0.9f, stroke)
        if (hasPreview && clip.isFresh && !showConfirm) {
            fill.color = t.accent
            canvas.drawCircle(glyphCx + 6.5f * d, chipRect.centerY() - 6.5f * d, 2.4f * d, fill)
        }

        val left = glyphCx + radius - 2f * d
        val right = if (hasPreview) closeRect.left else chipRect.right - radius
        val baseline = chipRect.centerY() - (text.fontMetrics.ascent + text.fontMetrics.descent) / 2f

        val label: CharSequence
        when {
            showConfirm -> {
                text.color = t.stripText
                label = context.getString(R.string.paste_done)
            }
            !hasPreview -> {
                text.color = t.stripSubtleText
                label = context.getString(if (clip.hasText) R.string.clip_hidden else R.string.clip_empty)
            }
            sensitiveField -> {
                text.color = t.stripText
                label = context.getString(R.string.clip_tap_to_paste)
            }
            clip.isSensitive -> {
                text.color = t.stripText
                label = context.getString(R.string.clip_sensitive)
            }
            else -> {
                text.color = t.stripText
                label = ClipboardController.previewOf(clip.text.orEmpty())
            }
        }
        val avail = (right - left).coerceAtLeast(0f)
        val shown = TextUtils.ellipsize(label, text, avail, TextUtils.TruncateAt.END)
        canvas.drawText(shown, 0, shown.length, left, baseline, text)

        if (hasPreview && !showConfirm) {
            stroke.color = t.stripSubtleText
            Icons.draw(canvas, Icons.close, closeRect.centerX(), closeRect.centerY(), 14f * d, stroke)
        }
    }

    // ------------------------------------------------------------------ touch

    private var pressed = NONE

    private fun hit(x: Float, y: Float): Int {
        if (hasSelection) {
            val n = selectionActions.size
            layoutActions(selectionActions)
            for (i in 0 until n) if (actionRects[i].contains(x, y)) return ACTION_BASE + i
            return NONE
        }
        return hitNormal(x, y)
    }

    private fun hitNormal(x: Float, y: Float): Int = when {
        selectAllRect.contains(x, y) -> SELECT_ALL
        config.showPaste && pasteRect.contains(x, y) -> PASTE
        config.showStrip && showsPreview && closeRect.contains(x, y) -> CLOSE
        config.showStrip && chipRect.contains(x, y) -> CHIP
        else -> NONE
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                layoutParts()
                pressed = hit(event.x, event.y)
                if (pressed != NONE) listener.onToolbarPress()
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val target = pressed
                pressed = NONE
                if (target != NONE && hit(event.x, event.y) == target) activate(target)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = NONE
                invalidate()
            }
        }
        return true
    }

    private fun activate(target: Int) {
        if (target >= ACTION_BASE) {
            selectionActions.getOrNull(target - ACTION_BASE)?.let { listener.onSelectionAction(it) }
            return
        }
        when (target) {
            SELECT_ALL -> listener.onSelectionAction(SelectionAction.SELECT_ALL)
            PASTE -> listener.onPasteClipboard(fromStrip = false)
            CHIP -> if (showsPreview) listener.onPasteClipboard(fromStrip = true)
            CLOSE -> listener.onClearClipboard()
        }
    }

    // ------------------------------------------------------------------ accessibility

    private val accessibility = object : ExploreByTouchHelper(this) {
        private val tmp = Rect()

        override fun getVirtualViewAt(x: Float, y: Float): Int {
            layoutParts()
            val h = hit(x, y)
            return if (h == NONE) INVALID_ID else h
        }

        override fun getVisibleVirtualViews(ids: MutableList<Int>) {
            if (hasSelection) {
                for (i in selectionActions.indices) ids.add(ACTION_BASE + i)
                return
            }
            if (config.showStrip) ids.add(CHIP)
            if (config.showStrip && showsPreview) ids.add(CLOSE)
            ids.add(SELECT_ALL)
            if (config.showPaste) ids.add(PASTE)
        }

        override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
            layoutParts()
            if (id >= ACTION_BASE) {
                val a = selectionActions.getOrNull(id - ACTION_BASE)
                layoutActions(selectionActions)
                val r = actionRects[(id - ACTION_BASE).coerceIn(0, 3)]
                r.roundOut(tmp)
                if (tmp.isEmpty) tmp.set(0, 0, 1, 1)
                node.setBoundsInParent(tmp)
                node.contentDescription = a?.let { context.getString(it.label) } ?: ""
                node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
                node.isClickable = true
                return
            }
            val (rect, desc) = when (id) {
                PASTE -> pasteRect to context.getString(R.string.a11y_paste)
                SELECT_ALL -> selectAllRect to context.getString(R.string.sel_select_all)
                CLOSE -> closeRect to context.getString(R.string.a11y_clear_clip)
                CHIP -> chipRect to when {
                    !showsPreview -> context.getString(R.string.clip_empty)
                    sensitiveField || clip.isSensitive -> context.getString(R.string.clip_sensitive)
                    else -> context.getString(R.string.a11y_paste_clip, ClipboardController.previewOf(clip.text.orEmpty(), 60))
                }
                else -> RectF(0f, 0f, 1f, 1f) to ""
            }
            rect.roundOut(tmp)
            if (tmp.isEmpty) tmp.set(0, 0, 1, 1)
            node.setBoundsInParent(tmp)
            node.contentDescription = desc
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            node.isClickable = true
        }

        override fun onPerformActionForVirtualView(id: Int, action: Int, args: Bundle?): Boolean {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK) return false
            activate(id)
            return true
        }
    }.also { ViewCompat.setAccessibilityDelegate(this, it) }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private companion object {
        const val NONE = -1
        const val CHIP = 1
        const val CLOSE = 2
        const val PASTE = 3
        const val SELECT_ALL = 4
        const val ACTION_BASE = 10
    }
}

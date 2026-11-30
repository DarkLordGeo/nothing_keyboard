package dev.dotboard.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import dev.dotboard.theme.KeyboardTheme

/**
 * Key preview bubble and long-press alternatives panel. Both are non-touchable sub-windows of
 * the IME window (the finger keeps being tracked by [KeyboardView]); they can draw above the
 * keyboard's top edge because clipping is disabled. Created once and reused.
 */
internal class KeyPopups(private val anchor: View) {
    private val density = anchor.resources.displayMetrics.density
    private val location = IntArray(2)

    private val previewView = PreviewView(anchor.context)
    private val preview = newPopup(previewView)
    private val moreView = MoreKeysView(anchor.context)
    private val more = newPopup(moreView)

    var theme: KeyboardTheme? = null
        set(value) {
            field = value
            previewView.theme = value
            moreView.theme = value
        }

    private fun newPopup(content: View) = PopupWindow(content).apply {
        isClippingEnabled = false
        isTouchable = false
        isFocusable = false
        inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
        setBackgroundDrawable(null)
        animationStyle = 0
    }

    private fun anchorInWindow(): IntArray {
        anchor.getLocationInWindow(location)
        return location
    }

    private fun place(popup: PopupWindow, x: Int, y: Int, w: Int, h: Int) {
        if (anchor.windowToken == null) return
        if (popup.isShowing) {
            popup.update(x, y, w, h)
        } else {
            popup.width = w
            popup.height = h
            popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
        }
    }

    // ------------------------------------------------------------------ preview

    fun showPreview(keyRect: RectF, label: String) {
        val w = maxOf(keyRect.width() + 12f * density, 46f * density).toInt()
        val h = (keyRect.height() + 18f * density).toInt()
        val loc = anchorInWindow()
        val x = loc[0] + (keyRect.centerX() - w / 2f).toInt()
        val y = loc[1] + (keyRect.top - h - 6f * density).toInt()
        previewView.label = label
        previewView.invalidate()
        place(preview, x, y, w, h)
    }

    fun hidePreview() {
        if (preview.isShowing) preview.dismiss()
    }

    // ------------------------------------------------------------------ more keys

    private var moreLeftInAnchor = 0f
    private var moreCellWidth = 0f
    val isMoreKeysShowing: Boolean get() = more.isShowing

    fun showMoreKeys(keyRect: RectF, options: List<String>, anchorWidth: Int) {
        hidePreview()
        val cellW = maxOf(keyRect.width(), 34f * density)
        val cellH = maxOf(keyRect.height() * 1.05f, 46f * density)
        val pad = 4f * density
        val totalW = cellW * options.size + pad * 2
        // First option sits directly above the pressed key, then clamp inside the keyboard.
        var left = keyRect.centerX() - cellW / 2f - pad
        left = left.coerceIn(0f, maxOf(0f, anchorWidth - totalW))
        moreLeftInAnchor = left + pad
        moreCellWidth = cellW
        moreView.options = options
        moreView.cellWidth = cellW
        moreView.pad = pad
        moreView.selected = selectionFor(keyRect.centerX())
        moreView.invalidate()
        val loc = anchorInWindow()
        val h = (cellH + pad * 2).toInt()
        place(more, loc[0] + left.toInt(), loc[1] + (keyRect.top - h - 4f * density).toInt(), totalW.toInt(), h)
    }

    /** Updates the highlighted option for a pointer at [x] (anchor coordinates). */
    fun updateMoreKeys(x: Float) {
        val sel = selectionFor(x)
        if (sel != moreView.selected) {
            moreView.selected = sel
            moreView.invalidate()
        }
    }

    fun selectedMoreKey(): String? = moreView.options.getOrNull(moreView.selected)

    private fun selectionFor(x: Float): Int {
        if (moreView.options.isEmpty() || moreCellWidth <= 0f) return 0
        return ((x - moreLeftInAnchor) / moreCellWidth).toInt().coerceIn(0, moreView.options.size - 1)
    }

    fun hideMoreKeys() {
        if (more.isShowing) more.dismiss()
        moreView.options = emptyList()
    }

    fun dismissAll() {
        hidePreview()
        hideMoreKeys()
    }

    // ------------------------------------------------------------------ views

    private class PreviewView(context: Context) : View(context) {
        var theme: KeyboardTheme? = null
        var label: String = ""
        private val d = resources.displayMetrics.density
        private val rect = RectF()
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }

        override fun onDraw(canvas: Canvas) {
            val t = theme ?: return
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            bg.color = t.popup
            canvas.drawRoundRect(rect, 12f * d, 12f * d, bg)
            text.color = t.popupText
            text.textSize = 28f * d
            val fm = text.fontMetrics
            canvas.drawText(label, width / 2f, height / 2f - (fm.ascent + fm.descent) / 2f, text)
        }
    }

    private class MoreKeysView(context: Context) : View(context) {
        var theme: KeyboardTheme? = null
        var options: List<String> = emptyList()
        var selected = 0
        var cellWidth = 0f
        var pad = 0f
        private val d = resources.displayMetrics.density
        private val rect = RectF()
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 22f * d
        }

        override fun onDraw(canvas: Canvas) {
            val t = theme ?: return
            rect.set(0f, 0f, width.toFloat(), height.toFloat())
            bg.color = t.popup
            canvas.drawRoundRect(rect, 12f * d, 12f * d, bg)
            val fm = text.fontMetrics
            val cy = height / 2f - (fm.ascent + fm.descent) / 2f
            for (i in options.indices) {
                val left = pad + i * cellWidth
                if (i == selected) {
                    rect.set(left, pad, left + cellWidth, height - pad)
                    bg.color = t.popupSelected
                    canvas.drawRoundRect(rect, 9f * d, 9f * d, bg)
                    text.color = t.popupSelectedText
                } else {
                    text.color = t.popupText
                }
                canvas.drawText(options[i], left + cellWidth / 2f, cy, text)
            }
        }
    }
}

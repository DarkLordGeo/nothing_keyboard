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
    private var moreTopInAnchor = 0f
    private var moreCellWidth = 0f
    private var moreCellHeight = 0f
    val isMoreKeysShowing: Boolean get() = more.isShowing

    /**
     * Shows [options] in a grid of up to [MAX_COLUMNS] per row. Rows fill top-down, so the last
     * options form the bottom row — the one nearest the finger (used for comma: emoji rows above,
     * punctuation at the bottom).
     */
    fun showMoreKeys(keyRect: RectF, options: List<String>, anchorWidth: Int) {
        hidePreview()
        val pad = 4f * density
        val cellW = maxOf(keyRect.width(), 34f * density)
        val cellH = maxOf(keyRect.height() * 1.05f, 46f * density)
        val fit = ((anchorWidth - pad * 2) / cellW).toInt().coerceAtLeast(1)
        val cols = minOf(options.size, MAX_COLUMNS, fit)
        val rows = (options.size + cols - 1) / cols
        val totalW = cellW * cols + pad * 2
        val totalH = cellH * rows + pad * 2
        // First option of the bottom row sits directly above the pressed key, clamped inside.
        var left = keyRect.centerX() - cellW / 2f - pad
        left = left.coerceIn(0f, maxOf(0f, anchorWidth - totalW))
        val top = keyRect.top - totalH - 4f * density
        moreLeftInAnchor = left + pad
        moreTopInAnchor = top + pad
        moreCellWidth = cellW
        moreCellHeight = cellH
        moreView.options = options
        moreView.columns = cols
        moreView.cellWidth = cellW
        moreView.cellHeight = cellH
        moreView.pad = pad
        moreView.selected = selectionFor(keyRect.centerX(), keyRect.centerY())
        moreView.invalidate()
        val loc = anchorInWindow()
        place(more, loc[0] + left.toInt(), loc[1] + top.toInt(), totalW.toInt(), totalH.toInt())
    }

    /** Updates the highlighted option for a pointer at ([x], [y]) in anchor coordinates. */
    fun updateMoreKeys(x: Float, y: Float) {
        val sel = selectionFor(x, y)
        if (sel != moreView.selected) {
            moreView.selected = sel
            moreView.invalidate()
        }
    }

    fun selectedMoreKey(): String? = moreView.options.getOrNull(moreView.selected)

    private fun selectionFor(x: Float, y: Float): Int {
        val n = moreView.options.size
        val cols = moreView.columns
        if (n == 0 || cols <= 0 || moreCellWidth <= 0f) return 0
        val rows = (n + cols - 1) / cols
        val row = ((y - moreTopInAnchor) / moreCellHeight).toInt().coerceIn(0, rows - 1)
        val rowLen = if (row == rows - 1) n - row * cols else cols
        val col = ((x - moreLeftInAnchor) / moreCellWidth).toInt().coerceIn(0, rowLen - 1)
        return row * cols + col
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
        var columns = 1
        var cellWidth = 0f
        var cellHeight = 0f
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
            for (i in options.indices) {
                val left = pad + (i % columns) * cellWidth
                val top = pad + (i / columns) * cellHeight
                if (i == selected) {
                    rect.set(left, top, left + cellWidth, top + cellHeight)
                    bg.color = t.popupSelected
                    canvas.drawRoundRect(rect, 9f * d, 9f * d, bg)
                    text.color = t.popupSelectedText
                } else {
                    text.color = t.popupText
                }
                val cy = top + cellHeight / 2f - (fm.ascent + fm.descent) / 2f
                canvas.drawText(options[i], left + cellWidth / 2f, cy, text)
            }
        }
    }

    private companion object {
        const val MAX_COLUMNS = 8
    }
}

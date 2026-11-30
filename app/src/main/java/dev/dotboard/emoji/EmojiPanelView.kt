package dev.dotboard.emoji

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.OverScroller
import dev.dotboard.keyboard.DotFont
import dev.dotboard.keyboard.Icons
import dev.dotboard.keyboard.KeyboardTokens
import dev.dotboard.theme.KeyboardTheme
import dev.dotboard.theme.Themes
import kotlin.math.roundToInt

/**
 * Full emoji keyboard (Gboard-style): one continuous scrolling grid grouped by category, a
 * "Recent" section, and a bottom bar with ABC · category tabs · backspace. Drawn in a single
 * View; only the visible rows are painted.
 */
@SuppressLint("ViewConstructor")
class EmojiPanelView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        fun onEmojiFeedback()
        fun onEmoji(emoji: String)
        fun onEmojiDelete()
        fun onEmojiExit()
    }

    private val d = resources.displayMetrics.density
    private val recents = EmojiRecents(context)

    var theme: KeyboardTheme = Themes.default
        set(value) {
            field = value
            invalidate()
        }

    /** "fluent" draws Microsoft Fluent 3D images (bundled, MIT); anything else uses the system font. */
    var emojiStyle: String = "system"
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private val images = FluentImages(context)
    private val imgRect = RectF()

    /** Draws one emoji centred at (cx, cy), as a Fluent image when available, else as text. */
    private fun drawEmoji(canvas: Canvas, emoji: String, cx: Float, cy: Float, paint: Paint) {
        val bmp = if (emojiStyle == "fluent") images.get(emoji) else null
        if (bmp != null) {
            val half = paint.textSize * 0.6f
            imgRect.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawBitmap(bmp, null, imgRect, bitmapPaint)
        } else {
            val fm = paint.fontMetrics
            canvas.drawText(emoji, cx, cy - (fm.ascent + fm.descent) / 2f, paint)
        }
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Height to occupy — the IME passes the letter keyboard's height so nothing jumps. */
    var panelHeight = 0
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    // ------------------------------------------------------------------ data & geometry

    private class Section(val icon: String, val title: String, val emojis: List<String>) {
        var top = 0f
        var rowsTop = 0f
    }

    private var sections: List<Section> = emptyList()
    private var columns = 9
    private var cellW = 0f
    private var cellH = 0f
    private val headerH = 30f * d
    private val barH = 46f * d
    private var contentH = 0f
    private var scrollPos = 0f
    private val scroller = OverScroller(context)

    private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = DotFont.get(context)
        textSize = 11.5f * d
        letterSpacing = 0.12f
    }
    private val fnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = KeyboardTokens.FUNCTION_LABEL_DP * d
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 13f * d
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tmp = RectF()

    private fun rebuild() {
        val list = ArrayList<Section>()
        // Recent is always the first tab; empty until the first emoji is used.
        list.add(Section("🕘", "RECENT", recents.items()))
        for (c in EmojiCatalog.renderable(emojiPaint)) list.add(Section(c.icon, c.title.uppercase(), c.emojis))
        sections = list
        layoutSections()
    }

    private fun layoutSections() {
        if (width == 0) return
        columns = (width / (44f * d)).toInt().coerceIn(8, 11)
        cellW = width / columns.toFloat()
        cellH = cellW * 0.92f
        emojiPaint.textSize = minOf(cellW, cellH) * 0.62f
        var y = 0f
        for (s in sections) {
            s.top = y
            s.rowsTop = y + headerH
            y = s.rowsTop + maxOf(1, (s.emojis.size + columns - 1) / columns) * cellH
        }
        contentH = y + 8f * d
        scrollPos = scrollPos.coerceIn(0f, maxScroll())
    }

    private fun gridH() = (height - barH).coerceAtLeast(0f)
    private fun maxScroll() = (contentH - gridH()).coerceAtLeast(0f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = if (panelHeight > 0) panelHeight else (280 * d).roundToInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (sections.isEmpty()) rebuild() else layoutSections()
    }

    /** Called when the panel opens: refresh recents and start at the top. */
    fun onShown() {
        scroller.forceFinished(true)
        rebuild()
        // Open on Recent when there is history, otherwise on the first real category.
        scrollPos = if (sections.first().emojis.isNotEmpty()) 0f else sections.getOrNull(1)?.top?.coerceIn(0f, maxScroll()) ?: 0f
        invalidate()
    }

    // ------------------------------------------------------------------ drawing

    private var pressedEmoji = -1 // flat index section*10000+i
    private var pressedBar = NONE

    override fun onDraw(canvas: Canvas) {
        val t = theme
        val gh = gridH()
        // Grid
        val save = canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), gh)
        canvas.translate(0f, -scrollPos)
        val viewTop = scrollPos
        val viewBottom = scrollPos + gh
        val fm = emojiPaint.fontMetrics
        for ((si, s) in sections.withIndex()) {
            val sectionBottom = s.rowsTop + maxOf(1, (s.emojis.size + columns - 1) / columns) * cellH
            if (sectionBottom < viewTop || s.top > viewBottom) continue
            headerPaint.color = t.hintText
            canvas.drawText(s.title, 12f * d, s.top + headerH * 0.68f, headerPaint)
            if (s.emojis.isEmpty()) {
                emptyPaint.color = t.hintText
                canvas.drawText(context.getString(dev.dotboard.R.string.emoji_recent_empty), width / 2f,
                    s.rowsTop + cellH / 2f - (emptyPaint.ascent() + emptyPaint.descent()) / 2f, emptyPaint)
            }
            val firstRow = ((viewTop - s.rowsTop) / cellH).toInt().coerceAtLeast(0)
            val lastRow = ((viewBottom - s.rowsTop) / cellH).toInt()
            for (row in firstRow..lastRow) {
                for (col in 0 until columns) {
                    val i = row * columns + col
                    if (i >= s.emojis.size) break
                    val cx = col * cellW + cellW / 2f
                    val top = s.rowsTop + row * cellH
                    if (pressedEmoji == si * 10000 + i) {
                        fill.color = t.keyPressed
                        tmp.set(cx - cellW / 2f + 2f * d, top + 2f * d, cx + cellW / 2f - 2f * d, top + cellH - 2f * d)
                        canvas.drawRoundRect(tmp, 10f * d, 10f * d, fill)
                    }
                    drawEmoji(canvas, s.emojis[i], cx, top + cellH / 2f, emojiPaint)
                }
            }
        }
        canvas.restoreToCount(save)
        drawBar(canvas, t, gh)
        if (scroller.computeScrollOffset()) {
            scrollPos = scroller.currY.toFloat().coerceIn(0f, maxScroll())
            postInvalidateOnAnimation()
        }
    }

    private val abcRect = RectF()
    private val delRect = RectF()
    private val tabRects = ArrayList<RectF>()

    private fun layoutBar(gh: Float) {
        val pad = (KeyboardTokens.PAD_H_DP + KeyboardTokens.GAP_H_DP / 2f) * d
        val top = gh + 5f * d
        val bottom = height - 5f * d
        abcRect.set(pad, top, pad + 58f * d, bottom)
        delRect.set(width - pad - 58f * d, top, width - pad, bottom)
        val left = abcRect.right + 6f * d
        val right = delRect.left - 6f * d
        val n = sections.size.coerceAtLeast(1)
        val w = (right - left) / n
        while (tabRects.size < n) tabRects.add(RectF())
        for (i in 0 until n) tabRects[i].set(left + i * w, top, left + (i + 1) * w, bottom)
    }

    private fun currentSection(): Int {
        var cur = 0
        for ((i, s) in sections.withIndex()) if (s.top <= scrollPos + 1f) cur = i
        return cur
    }

    private fun drawBar(canvas: Canvas, t: KeyboardTheme, gh: Float) {
        layoutBar(gh)
        val r = KeyboardTokens.KEY_RADIUS_DP * d
        fill.color = if (pressedBar == ABC) t.functionKeyPressed else t.functionKey
        canvas.drawRoundRect(abcRect, r, r, fill)
        fnPaint.color = t.functionKeyText
        canvas.drawText("ABC", abcRect.centerX(), abcRect.centerY() - (fnPaint.ascent() + fnPaint.descent()) / 2f, fnPaint)

        fill.color = if (pressedBar == DEL) t.functionKeyPressed else t.functionKey
        canvas.drawRoundRect(delRect, r, r, fill)
        stroke.color = t.functionKeyText
        Icons.draw(canvas, Icons.backspace, delRect.centerX(), delRect.centerY(), 21f * d, stroke)

        val cur = currentSection()
        val tabPaint = emojiPaint
        val oldSize = tabPaint.textSize
        tabPaint.textSize = 17f * d
        val fm = tabPaint.fontMetrics
        for (i in sections.indices) {
            val tr = tabRects[i]
            if (i == cur) {
                fill.color = t.functionKey
                val rad = minOf(tr.width(), tr.height()) * 0.46f
                canvas.drawCircle(tr.centerX(), tr.centerY(), rad, fill)
            }
            tabPaint.alpha = if (i == cur) 255 else 150
            bitmapPaint.alpha = tabPaint.alpha
            drawEmoji(canvas, sections[i].icon, tr.centerX(), tr.centerY(), tabPaint)
            bitmapPaint.alpha = 255
        }
        tabPaint.alpha = 255
        tabPaint.textSize = oldSize
    }

    // ------------------------------------------------------------------ touch

    private var downInGrid = false
    private val deleteRepeat = object : Runnable {
        override fun run() {
            listener.onEmojiDelete()
            postDelayed(this, KeyboardViewRepeat.INTERVAL)
        }
    }

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (!downInGrid) return false
            pressedEmoji = -1
            scrollPos = (scrollPos + dy).coerceIn(0f, maxScroll())
            invalidate()
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (!downInGrid) return false
            scroller.fling(0, scrollPos.toInt(), 0, -vy.toInt(), 0, 0, 0, maxScroll().toInt())
            postInvalidateOnAnimation()
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (!downInGrid) return false
            emojiAt(e.x, e.y)?.let { emoji ->
                listener.onEmoji(emoji)
                recents.add(emoji)
            }
            return true
        }
    })

    private fun emojiIndexAt(x: Float, y: Float): Int {
        if (y >= gridH() || cellW <= 0f) return -1
        val cy = y + scrollPos
        for ((si, s) in sections.withIndex()) {
            val rows = (s.emojis.size + columns - 1) / columns
            if (cy < s.rowsTop || cy >= s.rowsTop + rows * cellH) continue
            val row = ((cy - s.rowsTop) / cellH).toInt()
            val col = (x / cellW).toInt().coerceIn(0, columns - 1)
            val i = row * columns + col
            return if (i < s.emojis.size) si * 10000 + i else -1
        }
        return -1
    }

    private fun emojiAt(x: Float, y: Float): String? {
        val flat = emojiIndexAt(x, y)
        if (flat < 0) return null
        return sections.getOrNull(flat / 10000)?.emojis?.getOrNull(flat % 10000)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.forceFinished(true)
                downInGrid = e.y < gridH()
                if (downInGrid) {
                    pressedEmoji = emojiIndexAt(e.x, e.y)
                    if (pressedEmoji >= 0) listener.onEmojiFeedback()
                } else {
                    layoutBar(gridH())
                    pressedBar = when {
                        abcRect.contains(e.x, e.y) -> ABC
                        delRect.contains(e.x, e.y) -> DEL
                        else -> tabRects.indexOfFirst { it.contains(e.x, e.y) }.takeIf { it >= 0 }?.plus(TAB_BASE) ?: NONE
                    }
                    if (pressedBar != NONE) listener.onEmojiFeedback()
                    if (pressedBar == DEL) {
                        listener.onEmojiDelete()
                        postDelayed(deleteRepeat, KeyboardViewRepeat.START)
                    }
                }
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(deleteRepeat)
                if (!downInGrid) {
                    when {
                        pressedBar == ABC && abcRect.contains(e.x, e.y) -> listener.onEmojiExit()
                        pressedBar >= TAB_BASE -> {
                            val s = sections.getOrNull(pressedBar - TAB_BASE)
                            if (s != null) {
                                scroller.forceFinished(true)
                                scrollPos = s.top.coerceIn(0f, maxScroll())
                            }
                        }
                    }
                }
                pressedBar = NONE
                gestures.onTouchEvent(e)
                pressedEmoji = -1
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(deleteRepeat)
                pressedBar = NONE
                pressedEmoji = -1
                invalidate()
            }
        }
        gestures.onTouchEvent(e)
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(deleteRepeat)
        super.onDetachedFromWindow()
    }

    private object KeyboardViewRepeat {
        const val START = 400L
        const val INTERVAL = 50L
    }

    private companion object {
        const val NONE = -1
        const val ABC = 1
        const val DEL = 2
        const val TAB_BASE = 100
    }
}

/** Filters the catalog once to emoji the installed font can actually draw. */
internal object EmojiCatalog {
    @Volatile private var cached: List<EmojiCategory>? = null

    fun renderable(paint: Paint): List<EmojiCategory> = cached ?: synchronized(this) {
        cached ?: EmojiData.categories.map { c ->
            EmojiCategory(c.id, c.icon, c.title, c.emojis.filter { paint.hasGlyph(it) })
        }.filter { it.emojis.isNotEmpty() }.also { cached = it }
    }
}

/** Loads bundled Fluent 3D emoji (assets/emoji/fluent/<codepoints>.webp) with a small LRU cache. */
internal class FluentImages(context: android.content.Context) {
    private val assets = context.applicationContext.assets
    private val available: Set<String> by lazy {
        (runCatching { assets.list("emoji/fluent") }.getOrNull() ?: emptyArray()).map { it.removeSuffix(".webp") }.toSet()
    }
    private val cache = android.util.LruCache<String, android.graphics.Bitmap>(320)

    fun get(emoji: String): android.graphics.Bitmap? {
        val key = buildString {
            var i = 0
            while (i < emoji.length) {
                val cp = emoji.codePointAt(i)
                if (cp != 0xFE0F && cp != 0xFE0E) {
                    if (isNotEmpty()) append('_')
                    append(Integer.toHexString(cp))
                }
                i += Character.charCount(cp)
            }
        }
        cache.get(key)?.let { return it }
        if (key !in available) return null
        val bmp = runCatching {
            assets.open("emoji/fluent/$key.webp").use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        cache.put(key, bmp)
        return bmp
    }
}

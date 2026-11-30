package dev.dotboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import dev.dotboard.R
import dev.dotboard.ime.EnterAction
import dev.dotboard.theme.KeyStyle
import dev.dotboard.theme.Lighting
import dev.dotboard.theme.KeyboardTheme
import kotlin.math.roundToInt

/**
 * Draws the key grid and turns touches into key events. A single View with precomputed geometry
 * and reused Paint objects: no per-frame allocation and no view hierarchy per key, so it stays
 * fast while typing.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context, private val listener: Listener) : View(context) {

    interface Listener {
        /** Finger down on a key: play feedback; Shift and Delete act immediately. */
        fun onKeyPress(key: Key)

        /** Finger up (or superseded by the next finger): commit. [text] is set for CHAR keys. */
        fun onKeyCommit(key: Key, text: String?)
        fun onDeleteRepeat()

        /** Long-press on a key without alternatives. Return true if handled. */
        fun onKeyLongPress(key: Key): Boolean
        fun onMoreKeysShown()
        fun onShiftReleased(chorded: Boolean)

        /** TrackPoint nudge: dx/dy are -1, 0 or 1 (one character / line per call). */
        fun onCursorNudge(dx: Int, dy: Int)
    }

    private val d = resources.displayMetrics.density

    // ------------------------------------------------------------------ state set by the IME

    var theme: KeyboardTheme = dev.dotboard.theme.Themes.default
        set(value) {
            field = value
            popups.theme = value
            invalidate()
        }

    var layout: KeyboardLayout? = null
        set(value) {
            if (field === value) return
            cancelAllPointers()
            field = value
            rebuildGeometry()
            requestLayout()
            invalidate()
            accessibility.invalidateRoot()
        }

    var shiftMode: ShiftState.Mode = ShiftState.Mode.OFF
        set(value) {
            if (field == value) return
            field = value
            invalidate()
            accessibility.invalidateRoot()
        }

    var enterAction: EnterAction = EnterAction.NEWLINE
        set(value) {
            field = value
            invalidate()
        }
    var enterLabel: String? = null
        set(value) {
            field = value
            invalidate()
        }

    var keyPreviewEnabled = true

    /** True while a finger rests on Shift, so letters typed meanwhile stay shifted. */
    val isShiftKeyHeld: Boolean
        get() = pointers.any { it.id != -1 && it.keyIndex in keys.indices && keys[it.keyIndex].kind == KeyKind.SHIFT }

    private val isShifted: Boolean
        get() = shiftMode != ShiftState.Mode.OFF && layout?.page == Page.ALPHA

    // ------------------------------------------------------------------ geometry

    private var keys: Array<Key> = emptyArray()
    private var keyRects: Array<RectF> = emptyArray()
    private var keyRow: IntArray = IntArray(0)
    private var rowCount = 0
    private var rowHeight = 0f
    private val padH = KeyboardTokens.PAD_H_DP * d
    private val padTop = KeyboardTokens.PAD_TOP_DP * d
    private val padBottom = KeyboardTokens.PAD_BOTTOM_DP * d
    private val gapH = KeyboardTokens.GAP_H_DP * d
    private val gapV = KeyboardTokens.GAP_V_DP * d
    private val corner = KeyboardTokens.KEY_RADIUS_DP * d

    private fun computeRowHeight(): Float {
        val cfg = resources.configuration
        val screenH = cfg.screenHeightDp.toFloat()
        val dp = if (cfg.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            (screenH * KeyboardTokens.ROW_FRACTION_LANDSCAPE).coerceIn(KeyboardTokens.ROW_MIN_LANDSCAPE_DP, KeyboardTokens.ROW_MAX_LANDSCAPE_DP)
        } else {
            (screenH * KeyboardTokens.ROW_FRACTION_PORTRAIT).coerceIn(KeyboardTokens.ROW_MIN_PORTRAIT_DP, KeyboardTokens.ROW_MAX_PORTRAIT_DP)
        }
        return dp * d
    }

    private fun rebuildGeometry() {
        val l = layout ?: return
        rowCount = l.rows.size
        rowHeight = computeRowHeight()
        val flat = ArrayList<Key>()
        val rows = ArrayList<Int>()
        for ((r, row) in l.rows.withIndex()) for (k in row.keys) {
            flat.add(k)
            rows.add(r)
        }
        keys = flat.toTypedArray()
        keyRow = rows.toIntArray()
        keyRects = Array(keys.size) { RectF() }
        pressedAt = BooleanArray(keys.size)
        releasedAt = LongArray(keys.size)
        layoutKeys()
    }

    private fun layoutKeys() {
        val l = layout ?: return
        if (width == 0) return
        val unit = (width - padH * 2) / Layouts.ROW_UNITS
        var i = 0
        for ((r, row) in l.rows.withIndex()) {
            // Rows narrower than 10 units are centred.
            var x = padH + (Layouts.ROW_UNITS - row.totalWidth) / 2f * unit + row.sideInset * unit
            val top = padTop + r * rowHeight
            for (k in row.keys) {
                val w = k.width * unit
                keyRects[i].set(x + gapH / 2, top + gapV / 2, x + w - gapH / 2, top + rowHeight - gapV / 2)
                x += w
                i++
            }
        }
        computeNub()
    }

    // ------------------------------------------------------------------ TrackPoint

    private var nubValid = false
    private var nubX = 0f
    private var nubY = 0f
    private val nubRadius = 9.5f * d
    /** Radius of the scoop cut out of the G, H and B corners (the well the nub sits in). */
    private val notchRadius = 14f * d
    private val notchPath = Path()
    private val nubHitRadius = 17f * d
    private var stickPointerId = -1
    private var stickDx = 0f
    private var stickDy = 0f
    private val nubPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The nub sits where G, H and B meet, as on a ThinkPad (alphabet page only). */
    private fun computeNub() {
        val l = layout
        nubValid = false
        if (l == null || l.page != Page.ALPHA || l.rows.size < 3) return
        val row1Start = l.rows[0].keys.size
        val row2Start = row1Start + l.rows[1].keys.size
        val g = row1Start + 4
        val h = row1Start + 5
        val b = row2Start + 5 // shift z x c v [b]
        if (h >= keys.size || b >= keys.size) return
        // Exact meeting point of the three keys: G/H boundary horizontally, row gap vertically.
        nubX = (keyRects[g].right + keyRects[h].left) / 2f
        nubY = (keyRects[g].bottom + keyRects[b].top) / 2f
        notchPath.reset()
        notchPath.addCircle(nubX, nubY, notchRadius, Path.Direction.CW)
        nubValid = true
    }

    private fun drawTrackPoint(canvas: Canvas, t: KeyboardTheme) {
        val active = stickPointerId != -1
        // Recessed well: a slightly darker socket with a soft inner rim, like the keyboard deck.
        nubPaint.color = blend(t.background, Color.BLACK, 0.45f)
        canvas.drawCircle(nubX, nubY, notchRadius - 1.5f * d, nubPaint)
        nubPaint.color = 0x22FFFFFF
        nubPaint.style = Paint.Style.STROKE
        nubPaint.strokeWidth = 0.8f * d
        canvas.drawCircle(nubX, nubY, notchRadius - 1.5f * d, nubPaint)
        nubPaint.style = Paint.Style.FILL
        // Tilt the cap slightly toward the push direction for a physical feel.
        val mag = kotlin.math.hypot(stickDx, stickDy)
        val tilt = if (active && mag > 0f) minOf(2f * d, mag * 0.08f) / mag else 0f
        val cx = nubX + stickDx * tilt
        val cy = nubY + stickDy * tilt
        // Cast shadow, then the cap, then its dark border ring.
        nubPaint.color = 0x99000000.toInt()
        canvas.drawCircle(cx, cy + 1.4f * d, nubRadius + 0.6f * d, nubPaint)
        nubPaint.color = if (active) 0xFFF0332A.toInt() else 0xFFD9271F.toInt()
        canvas.drawCircle(cx, cy, nubRadius, nubPaint)
        nubPaint.color = 0xFF7A1410.toInt()
        nubPaint.style = Paint.Style.STROKE
        nubPaint.strokeWidth = 1.1f * d
        canvas.drawCircle(cx, cy, nubRadius - 0.55f * d, nubPaint)
        nubPaint.style = Paint.Style.FILL
        // Rubber texture: a small grid of darker dots clipped to the cap.
        nubPaint.color = 0x40000000
        val step = 2.6f * d
        var yy = -nubRadius + step / 2
        while (yy < nubRadius) {
            var xx = -nubRadius + step / 2
            while (xx < nubRadius) {
                if (xx * xx + yy * yy < (nubRadius - 1.2f * d) * (nubRadius - 1.2f * d)) {
                    canvas.drawCircle(cx + xx, cy + yy, 0.55f * d, nubPaint)
                }
                xx += step
            }
            yy += step
        }
        nubPaint.color = 0x38FFFFFF
        canvas.drawCircle(cx - nubRadius * 0.35f, cy - nubRadius * 0.4f, nubRadius * 0.35f, nubPaint)
    }

    private fun isOnNub(x: Float, y: Float): Boolean =
        theme.trackPoint && nubValid && kotlin.math.hypot(x - nubX, y - nubY) <= nubHitRadius

    private val stickRunnable = object : Runnable {
        override fun run() {
            if (stickPointerId == -1) return
            val dead = 5f * d
            val ax = kotlin.math.abs(stickDx)
            val ay = kotlin.math.abs(stickDy)
            val mag = maxOf(ax, ay)
            if (mag > dead) {
                // Dominant axis wins so the cursor doesn't zig-zag; vertical needs a firmer push.
                if (ax >= ay * 0.8f) listener.onCursorNudge(if (stickDx > 0) 1 else -1, 0)
                else if (ay > dead * 1.4f) listener.onCursorNudge(0, if (stickDy > 0) 1 else -1)
            }
            // Pressure → speed, like a real pointing stick: 230 ms per step at a nudge, 30 ms at full push.
            val f = ((mag - dead) / (36f * d)).coerceIn(0f, 1f)
            postDelayed(this, (230 - 200 * f).toLong())
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        if (rowHeight == 0f) rowHeight = computeRowHeight()
        val h = (padTop + padBottom + rowCount * rowHeight).roundToInt()
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    /** Nearest key for a touch: rows own their full height, edge keys own the side margins. */
    private fun keyIndexAt(x: Float, y: Float): Int {
        if (keys.isEmpty()) return -1
        val row = ((y - padTop) / rowHeight).toInt().coerceIn(0, rowCount - 1)
        var best = -1
        var bestDist = Float.MAX_VALUE
        for (i in keys.indices) {
            if (keyRow[i] != row) continue
            val r = keyRects[i]
            val dist = when {
                x < r.left - gapH / 2 -> r.left - x
                x > r.right + gapH / 2 -> x - r.right
                else -> return i
            }
            if (dist < bestDist) {
                bestDist = dist
                best = i
            }
        }
        return best
    }

    // ------------------------------------------------------------------ drawing

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(1f, d * KeyboardTokens.BORDER_DP)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val fnLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = KeyboardTokens.FUNCTION_LABEL_DP * d
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = KeyboardTokens.HINT_DP * d
    }
    private val spacePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = DotFont.get(context)
        textSize = KeyboardTokens.SPACE_LABEL_DP * d
        letterSpacing = KeyboardTokens.SPACE_LABEL_TRACKING
    }
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var pressedAt = BooleanArray(0)
    private var releasedAt = LongArray(0)

    override fun onDraw(canvas: Canvas) {
        val t = theme
        val now = SystemClock.uptimeMillis()
        var animating = false
        val waveOn = (t.lighting == Lighting.WAVE || t.lighting == Lighting.BREATHING) && animationsEnabled
        val fadeMs = if (t.reactive) KeyboardTokens.REACTIVE_FADE_MS else RELEASE_FADE_MS
        val scooped = t.trackPoint && nubValid
        val keysSave = canvas.save()
        if (scooped) canvas.clipOutPath(notchPath)
        for (i in keys.indices) {
            val k = keys[i]
            val r = keyRects[i]
            val pressFraction = when {
                pressedAt[i] -> 1f
                releasedAt[i] != 0L -> {
                    val f = 1f - (now - releasedAt[i]) / fadeMs.toFloat()
                    if (f > 0f) animating = true else releasedAt[i] = 0L
                    f.coerceAtLeast(0f)
                }
                else -> 0f
            }
            val shiftLocked = k.kind == KeyKind.SHIFT && shiftMode == ShiftState.Mode.LOCKED
            val shiftOn = k.kind == KeyKind.SHIFT && shiftMode != ShiftState.Mode.OFF
            val base = when {
                k.kind == KeyKind.ENTER || shiftLocked -> t.actionKey
                shiftOn -> t.key
                k.isModifierStyled -> t.functionKey
                else -> t.key
            }
            val pressed = when {
                k.kind == KeyKind.ENTER || shiftLocked -> t.actionKeyPressed
                shiftOn -> t.keyPressed
                k.isModifierStyled -> t.functionKeyPressed
                else -> t.keyPressed
            }
            val face = if (pressFraction > 0f) blend(base, pressed, pressFraction) else base
            if (t.lighting != Lighting.NONE) {
                drawLitKey(canvas, k, r, t, face, pressFraction, lightColor(t, r, keyRow[i], now, waveOn), now)
                continue
            }
            if (t.keyStyle == KeyStyle.RAISED) {
                drawRaisedKey(canvas, k, r, t, face, pressFraction)
                continue
            }
            keyPaint.color = face
            canvas.drawRoundRect(r, corner, corner, keyPaint)
            if (t.keyBorder != 0) {
                borderPaint.color = t.keyBorder
                canvas.drawRoundRect(r, corner, corner, borderPaint)
            }
            drawKeyContent(canvas, k, r, t)
        }
        canvas.restoreToCount(keysSave)
        if (scooped) drawTrackPoint(canvas, t)
        when {
            animating || (t.reactive && anyRippleAlive(now)) -> postInvalidateOnAnimation()
            // Ambient wave: ~30 fps is plenty for a slow hue drift and halves the cost.
            waveOn -> postInvalidateDelayed(KeyboardTokens.WAVE_FRAME_MS)
        }
    }

    /**
     * Lit key: dark face that floods with the key's light colour when pressed (and when a ripple
     * passes), a thin coloured edge, and glowing legends.
     */
    private fun drawLitKey(canvas: Canvas, k: Key, r: RectF, t: KeyboardTheme, face: Int, press: Float, light: Int, now: Long) {
        val glow = if (t.reactive) maxOf(press, rippleAt(r.centerX(), r.centerY(), now)) else press
        keyPaint.color = if (glow > 0f) blend(face, light, glow * 0.6f) else face
        canvas.drawRoundRect(r, corner, corner, keyPaint)
        edgePaint.color = (light and 0x00FFFFFF) or ((0x55 + (0xAA * glow).toInt()).coerceAtMost(0xFF) shl 24)
        canvas.drawRoundRect(r, corner, corner, edgePaint)
        lightOverride = if (glow > 0.5f) blend(light, Color.WHITE, (glow - 0.5f) * 1.6f) else light
        val glowColor = (light and 0x00FFFFFF) or 0xB0000000.toInt()
        labelPaint.setShadowLayer(glowRadius, 0f, 0f, glowColor)
        fnLabelPaint.setShadowLayer(glowRadius, 0f, 0f, glowColor)
        spacePaint.setShadowLayer(glowRadius, 0f, 0f, glowColor)
        drawKeyContent(canvas, k, r, t)
        labelPaint.clearShadowLayer()
        fnLabelPaint.clearShadowLayer()
        spacePaint.clearShadowLayer()
        lightOverride = 0
    }

    private fun drawKeyContent(canvas: Canvas, k: Key, r: RectF, t: KeyboardTheme) {
        val cx = r.centerX()
        val cy = r.centerY()
        val iconSize = minOf(r.height() * 0.56f, KeyboardTokens.ICON_DP * d)
        when (k.kind) {
            KeyKind.CHAR -> {
                val label = k.labelFor(isShifted)
                labelPaint.color = fg(t.keyText)
                labelPaint.textSize = labelSize(label, r)
                drawCentered(canvas, label, cx, cy, labelPaint)
                if (k.opensEmoji) {
                    // Small line smiley in the lower-right corner advertises the emoji keyboard.
                    iconStroke.color = fgHint(t.hintText)
                    val sz = 11.5f * d
                    Icons.draw(canvas, Icons.smiley, r.right - sz / 2f - 4f * d, r.bottom - sz / 2f - 4f * d, sz, iconStroke)
                }
                val hint = k.hint
                if (hint != null && layout?.page == Page.ALPHA) {
                    hintPaint.color = fgHint(t.hintText)
                    canvas.drawText(hint, r.right - 4.5f * d, r.top + hintPaint.textSize + 2.5f * d, hintPaint)
                }
            }
            KeyKind.SPACE -> {
                if (k.label.isEmpty()) {
                    iconStroke.color = fgHint(t.hintText)
                    Icons.draw(canvas, Icons.spaceBar, cx, cy, iconSize, iconStroke)
                } else {
                    spacePaint.color = fgHint(t.hintText)
                    drawCentered(canvas, k.label, cx, cy, spacePaint)
                }
            }
            KeyKind.SHIFT -> {
                when (shiftMode) {
                    ShiftState.Mode.OFF -> {
                        iconStroke.color = fg(t.functionKeyText)
                        Icons.draw(canvas, Icons.shift, cx, cy, iconSize, iconStroke)
                    }
                    ShiftState.Mode.LOCKED -> {
                        iconStroke.color = fg(t.actionKeyText)
                        iconFill.color = fg(t.actionKeyText)
                        Icons.draw(canvas, Icons.shift, cx, cy, iconSize, iconFill)
                        Icons.draw(canvas, Icons.shift, cx, cy, iconSize, iconStroke)
                        Icons.draw(canvas, Icons.capsBar, cx, cy, iconSize, iconStroke)
                        iconFill.color = t.accent
                        canvas.drawCircle(r.right - 7f * d, r.top + 7f * d, KeyboardTokens.CAPS_DOT_DP * d, iconFill)
                    }
                    else -> {
                        iconStroke.color = fg(t.keyText)
                        iconFill.color = fg(t.keyText)
                        Icons.draw(canvas, Icons.shift, cx, cy, iconSize, iconFill)
                        Icons.draw(canvas, Icons.shift, cx, cy, iconSize, iconStroke)
                    }
                }
            }
            KeyKind.DELETE -> {
                iconStroke.color = fg(t.functionKeyText)
                Icons.draw(canvas, Icons.backspace, cx, cy, iconSize, iconStroke)
            }
            KeyKind.LANGUAGE -> {
                iconStroke.color = fg(t.functionKeyText)
                Icons.draw(canvas, Icons.globe, cx, cy, iconSize * 0.92f, iconStroke)
            }
            KeyKind.ENTER -> {
                iconStroke.color = fg(t.actionKeyText)
                val icon = when (enterAction) {
                    EnterAction.GO, EnterAction.NEXT -> Icons.arrowRight
                    EnterAction.PREVIOUS -> Icons.arrowLeft
                    EnterAction.SEARCH -> Icons.search
                    EnterAction.SEND -> Icons.send
                    EnterAction.DONE -> Icons.done
                    EnterAction.NEWLINE, EnterAction.KEY_EVENT -> Icons.enter
                    EnterAction.CUSTOM -> null
                }
                if (icon != null) {
                    Icons.draw(canvas, icon, cx, cy, iconSize, iconStroke)
                } else {
                    fnLabelPaint.color = fg(t.actionKeyText)
                    val label = enterLabel.orEmpty()
                    val save = fnLabelPaint.textSize
                    while (fnLabelPaint.measureText(label) > r.width() - 8f * d && fnLabelPaint.textSize > 9f * d) {
                        fnLabelPaint.textSize -= d
                    }
                    drawCentered(canvas, label, cx, cy, fnLabelPaint)
                    fnLabelPaint.textSize = save
                }
            }
            KeyKind.TO_SYMBOLS, KeyKind.TO_SYMBOLS_2, KeyKind.TO_ALPHA -> {
                fnLabelPaint.color = fg(t.functionKeyText)
                drawCentered(canvas, k.label, cx, cy, fnLabelPaint)
            }
        }
    }

    // ------------------------------------------------------------------ RGB lighting

    /** Legend/icon colour override for lit themes (0 = use the theme colour). */
    private var lightOverride = 0
    private fun fg(c: Int) = if (lightOverride != 0) lightOverride else c
    private fun fgHint(c: Int) = if (lightOverride != 0) (lightOverride and 0x00FFFFFF) or 0xA0000000.toInt() else c

    private val hsv = floatArrayOf(0f, 0.85f, 1f)
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = KeyboardTokens.EDGE_DP * d
    }
    private val glowRadius = KeyboardTokens.GLOW_RADIUS_DP * d
    /** Honours Settings → Accessibility → Remove animations; re-read on attach, not per frame. */
    private var animationsEnabled = true

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animationsEnabled = android.provider.Settings.Global.getFloat(
            context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ) != 0f
    }

    // Ripple ring buffer: centre x/y and start time.
    private val rippleX = FloatArray(8)
    private val rippleY = FloatArray(8)
    private val rippleT = LongArray(8)
    private var rippleNext = 0

    private fun lightColor(t: KeyboardTheme, r: RectF, row: Int, now: Long, animate: Boolean): Int = when (t.lighting) {
        Lighting.NONE -> 0
        Lighting.SOLID -> scaleLight(t.glowColor, t.lightBrightness)
        Lighting.BREATHING -> {
            val period = 4200f - 3000f * t.lightSpeed
            val phase = if (animate) (now % period.toLong()) / period else 0.25f
            val pulse = 0.25f + 0.75f * (0.5f - 0.5f * kotlin.math.cos(phase * 2f * Math.PI.toFloat()))
            scaleLight(t.glowColor, t.lightBrightness * pulse)
        }
        Lighting.SPECTRUM, Lighting.WAVE -> {
            val w = if (width > 0) width.toFloat() else 1f
            var hue = r.centerX() / w * 300f + row * 14f
            if (animate && t.lighting == Lighting.WAVE) {
                val degPerSec = 15f + 105f * t.lightSpeed
                hue -= (now % 3_600_000L) / 1000f * degPerSec
            }
            hsv[0] = ((hue % 360f) + 360f) % 360f
            hsv[2] = t.lightBrightness
            Color.HSVToColor(hsv)
        }
    }

    private fun scaleLight(c: Int, f: Float): Int {
        val k = f.coerceIn(0f, 1f)
        return Color.rgb((Color.red(c) * k).toInt(), (Color.green(c) * k).toInt(), (Color.blue(c) * k).toInt())
    }

    /** 0..1 brightness from expanding press ripples at a key centre. */
    private fun rippleAt(x: Float, y: Float, now: Long): Float {
        var best = 0f
        val speed = KeyboardTokens.RIPPLE_SPEED_DP_PER_MS * d
        val band = KeyboardTokens.RIPPLE_BAND_DP * d
        for (i in rippleT.indices) {
            val age = now - rippleT[i]
            if (rippleT[i] == 0L || age > KeyboardTokens.RIPPLE_LIFE_MS) continue
            val dist = kotlin.math.hypot(x - rippleX[i], y - rippleY[i])
            val ring = 1f - kotlin.math.abs(dist - age * speed) / band
            if (ring <= 0f) continue
            val v = ring * (1f - age / KeyboardTokens.RIPPLE_LIFE_MS.toFloat()) * 0.7f
            if (v > best) best = v
        }
        return best
    }

    private fun anyRippleAlive(now: Long): Boolean =
        rippleT.any { it != 0L && now - it <= KeyboardTokens.RIPPLE_LIFE_MS }

    // ------------------------------------------------------------------ realistic keycaps

    private val lipH = KeyboardTokens.LIP_DP * d
    private val travel = KeyboardTokens.PRESS_TRAVEL_DP * d
    private val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val faceRect = RectF()
    private var gradientColor = 0
    private var gradientHeight = 0f
    private var gradient: android.graphics.Shader? = null

    /**
     * Keycap = soft cast shadow + darker lip under the cap + face with a faint top-lit gradient.
     * Pressing moves the face down by [travel] and compresses the lip, so keys feel like they
     * physically travel. Drawn with plain rect/gradient ops (the cast shadow uses a hardware
     * shadow layer on API 28+), so the cost per key stays tiny.
     */
    private fun drawRaisedKey(canvas: Canvas, k: Key, r: RectF, t: KeyboardTheme, face: Int, press: Float) {
        val drop = travel * press
        // Lip + cast shadow (the lip sits below the face; at full press the face covers most of it).
        faceRect.set(r.left, r.top + drop, r.right, r.bottom + lipH)
        lipPaint.color = t.keyShadow
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            lipPaint.setShadowLayer(
                KeyboardTokens.CAST_SHADOW_BLUR_DP * d * (1f - press * 0.6f),
                0f, KeyboardTokens.CAST_SHADOW_Y_DP * d * (1f - press * 0.6f),
                (t.keyShadow and 0x00FFFFFF) or 0x66000000,
            )
        }
        canvas.drawRoundRect(faceRect, corner, corner, lipPaint)
        // Face
        val save = canvas.save()
        canvas.translate(r.left, r.top + drop)
        faceRect.set(0f, 0f, r.width(), r.height())
        if (press > 0f) {
            facePaint.shader = null
            facePaint.color = face
        } else {
            facePaint.shader = faceGradient(face, r.height())
        }
        canvas.drawRoundRect(faceRect, corner, corner, facePaint)
        canvas.restoreToCount(save)
        // Content follows the face down.
        faceRect.set(r.left, r.top + drop, r.right, r.bottom + drop)
        drawKeyContent(canvas, k, faceRect, t)
    }

    /** One shared vertical gradient per face colour (all keys share the same height). */
    private fun faceGradient(color: Int, height: Float): android.graphics.Shader {
        val cached = gradient
        if (cached != null && gradientColor == color && gradientHeight == height) return cached
        // Several key colours alternate per frame, so keep a tiny per-colour cache.
        shaderCache[color]?.let { if (gradientHeight == height) return it }
        val top = blend(color, Color.WHITE, KeyboardTokens.FACE_HIGHLIGHT * 2f)
        val bottom = blend(color, Color.BLACK, KeyboardTokens.FACE_HIGHLIGHT)
        val g = android.graphics.LinearGradient(0f, 0f, 0f, height, top, bottom, android.graphics.Shader.TileMode.CLAMP)
        if (gradientHeight != height || shaderCache.size > 8) shaderCache.clear()
        shaderCache[color] = g
        gradient = g
        gradientColor = color
        gradientHeight = height
        return g
    }
    private val shaderCache = HashMap<Int, android.graphics.Shader>()

    private fun labelSize(label: String, r: RectF): Float {
        val page = layout?.page
        return when {
            label.length > 1 -> KeyboardTokens.MULTI_CHAR_DP * d
            page == Page.NUMBER || page == Page.PHONE -> KeyboardTokens.NUMPAD_DP * d
            layout?.language == Language.GEORGIAN && page == Page.ALPHA -> minOf(KeyboardTokens.GEORGIAN_DP * d, r.height() * 0.5f)
            else -> minOf(KeyboardTokens.LETTER_DP * d, r.height() * 0.52f)
        }
    }

    private fun drawCentered(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint)
    }

    // ------------------------------------------------------------------ touch

    private class Pointer {
        var id = -1
        var keyIndex = -1
        var moreKeysActive = false
        var longPressHandled = false
        var repeating = false
        var chordUsed = false
        fun reset() {
            id = -1; keyIndex = -1; moreKeysActive = false; longPressHandled = false
            repeating = false; chordUsed = false
        }
    }

    private val pointers = Array(MAX_POINTERS) { Pointer() }
    private val popups = KeyPopups(this)
    private var longPressTarget: Pointer? = null
    private var repeatTarget: Pointer? = null

    private val longPressRunnable = Runnable { onLongPressTimeout() }
    private val repeatRunnable = object : Runnable {
        override fun run() {
            val p = repeatTarget ?: return
            if (p.id == -1) return
            p.repeating = true
            listener.onDeleteRepeat()
            postDelayed(this, REPEAT_INTERVAL_MS)
        }
    }
    private val hidePreviewRunnable = Runnable { popups.hidePreview() }

    private fun pointerFor(id: Int): Pointer? = pointers.firstOrNull { it.id == id }
    private var stickDownX = 0f
    private var stickDownY = 0f

    private fun endStick() {
        if (stickPointerId == -1) return
        stickPointerId = -1
        stickDx = 0f
        stickDy = 0f
        removeCallbacks(stickRunnable)
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                onPointerDown(event.getPointerId(idx), event.getX(idx), event.getY(idx))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    if (event.getPointerId(i) == stickPointerId) {
                        stickDx = event.getX(i) - stickDownX
                        stickDy = event.getY(i) - stickDownY
                        invalidate()
                        continue
                    }
                    val p = pointerFor(event.getPointerId(i)) ?: continue
                    onPointerMove(p, event.getX(i), event.getY(i))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == stickPointerId) {
                    endStick()
                    return true
                }
                val p = pointerFor(event.getPointerId(event.actionIndex))
                if (p != null) onPointerUp(p)
            }
            MotionEvent.ACTION_CANCEL -> cancelAllPointers()
        }
        return true
    }

    private fun onPointerDown(id: Int, x: Float, y: Float) {
        if (stickPointerId == -1 && isOnNub(x, y)) {
            stickPointerId = id
            stickDx = 0f
            stickDy = 0f
            stickDownX = x
            stickDownY = y
            listener.onCursorNudge(0, 0) // feedback only
            removeCallbacks(stickRunnable)
            postDelayed(stickRunnable, 60)
            invalidate()
            return
        }
        // An open alternatives panel owns the gesture until its finger lifts.
        if (pointers.any { it.id != -1 && it.moreKeysActive }) return
        // Rapid two-thumb typing: a new finger commits any key still held by an earlier one, so
        // characters come out in the order they were pressed.
        for (p in pointers) {
            if (p.id == -1 || p.keyIndex < 0) continue
            val k = keys[p.keyIndex]
            if (k.kind == KeyKind.SHIFT || k.kind == KeyKind.DELETE) continue
            if (!p.longPressHandled) commit(p, k)
            releaseVisual(p.keyIndex)
            if (longPressTarget === p) cancelLongPressTimer()
            p.reset()
        }
        val slot = pointers.firstOrNull { it.id == -1 } ?: return
        val index = keyIndexAt(x, y)
        if (index < 0) return
        slot.id = id
        slot.keyIndex = index
        pressVisual(index)
        val key = keys[index]
        listener.onKeyPress(key)
        if (key.kind == KeyKind.CHAR) {
            // Typing a letter while Shift is physically held = chorded shift.
            for (other in pointers) {
                if (other.id != -1 && other !== slot && other.keyIndex >= 0 &&
                    keys[other.keyIndex].kind == KeyKind.SHIFT
                ) {
                    other.chordUsed = true
                }
            }
        }
        showPreviewFor(index)
        if (key.kind == KeyKind.DELETE) {
            repeatTarget = slot
            removeCallbacks(repeatRunnable)
            postDelayed(repeatRunnable, REPEAT_START_MS)
        }
        scheduleLongPress(slot)
    }

    private fun onPointerMove(p: Pointer, x: Float, y: Float) {
        if (p.keyIndex < 0) return
        if (p.moreKeysActive) {
            popups.updateMoreKeys(x, y)
            return
        }
        val key = keys[p.keyIndex]
        if (p.repeating || p.longPressHandled || key.kind == KeyKind.SHIFT || key.kind == KeyKind.DELETE) return
        val index = keyIndexAt(x, y)
        if (index < 0 || index == p.keyIndex) return
        // Finger slid onto a neighbour before lifting: retarget, like every phone keyboard.
        releaseVisual(p.keyIndex)
        p.keyIndex = index
        pressVisual(index)
        showPreviewFor(index)
        scheduleLongPress(p)
    }

    private fun onPointerUp(p: Pointer) {
        val index = p.keyIndex
        if (index >= 0) {
            val key = keys[index]
            when {
                p.moreKeysActive -> {
                    popups.selectedMoreKey()?.let { listener.onKeyCommit(key, it) }
                    popups.hideMoreKeys()
                }
                key.kind == KeyKind.DELETE -> Unit // acted on press / repeat
                key.kind == KeyKind.SHIFT -> listener.onShiftReleased(p.chordUsed)
                p.longPressHandled -> Unit
                else -> commit(p, key)
            }
            releaseVisual(index)
        }
        if (repeatTarget === p) {
            removeCallbacks(repeatRunnable)
            repeatTarget = null
        }
        if (longPressTarget === p) cancelLongPressTimer()
        removeCallbacks(hidePreviewRunnable)
        postDelayed(hidePreviewRunnable, PREVIEW_LINGER_MS)
        p.reset()
    }

    private fun commit(p: Pointer, key: Key) {
        if (key.kind == KeyKind.SHIFT || key.kind == KeyKind.DELETE) return
        val text = if (key.kind == KeyKind.CHAR) key.labelFor(isShifted) else null
        listener.onKeyCommit(key, text)
    }

    fun cancelAllPointers() {
        endStick()
        cancelLongPressTimer()
        removeCallbacks(repeatRunnable)
        removeCallbacks(hidePreviewRunnable)
        repeatTarget = null
        for (p in pointers) {
            if (p.keyIndex in pressedAt.indices) releaseVisual(p.keyIndex)
            p.reset()
        }
        popups.dismissAll()
    }

    private fun scheduleLongPress(p: Pointer) {
        cancelLongPressTimer()
        val key = keys[p.keyIndex]
        val wantsLongPress = key.moreKeysFor(isShifted).isNotEmpty() ||
            key.kind == KeyKind.SPACE || key.kind == KeyKind.LANGUAGE ||
            key.kind == KeyKind.SHIFT || key.kind == KeyKind.TO_SYMBOLS || key.opensEmoji
        if (!wantsLongPress) return
        longPressTarget = p
        postDelayed(longPressRunnable, LONG_PRESS_MS)
    }

    private fun cancelLongPressTimer() {
        removeCallbacks(longPressRunnable)
        longPressTarget = null
    }

    private fun onLongPressTimeout() {
        val p = longPressTarget ?: return
        longPressTarget = null
        if (p.id == -1 || p.keyIndex < 0) return
        val key = keys[p.keyIndex]
        val options = key.moreKeysFor(isShifted)
        if (options.isNotEmpty()) {
            p.moreKeysActive = true
            popups.showMoreKeys(keyRects[p.keyIndex], options, width)
            listener.onMoreKeysShown()
        } else if (listener.onKeyLongPress(key)) {
            p.longPressHandled = true
            popups.hidePreview()
        }
    }

    private fun showPreviewFor(index: Int) {
        val k = keys[index]
        if (!keyPreviewEnabled || k.kind != KeyKind.CHAR) {
            popups.hidePreview()
            return
        }
        removeCallbacks(hidePreviewRunnable)
        popups.showPreview(keyRects[index], k.labelFor(isShifted))
    }

    private fun pressVisual(i: Int) {
        pressedAt[i] = true
        releasedAt[i] = 0L
        if (theme.reactive && i in keyRects.indices) {
            rippleX[rippleNext] = keyRects[i].centerX()
            rippleY[rippleNext] = keyRects[i].centerY()
            rippleT[rippleNext] = SystemClock.uptimeMillis()
            rippleNext = (rippleNext + 1) % rippleT.size
        }
        invalidate()
    }

    private fun releaseVisual(i: Int) {
        if (i !in pressedAt.indices || !pressedAt[i]) return
        pressedAt[i] = false
        releasedAt[i] = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAllPointers()
        super.onDetachedFromWindow()
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        rowHeight = computeRowHeight()
        requestLayout()
    }

    // ------------------------------------------------------------------ accessibility

    private val accessibility = object : ExploreByTouchHelper(this) {
        private val tmp = Rect()

        override fun getVirtualViewAt(x: Float, y: Float): Int {
            val i = keyIndexAt(x, y)
            return if (i >= 0) i else INVALID_ID
        }

        override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
            for (i in keys.indices) virtualViewIds.add(i)
        }

        override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
            if (virtualViewId !in keys.indices) {
                node.contentDescription = ""
                node.setBoundsInParent(Rect(0, 0, 1, 1))
                return
            }
            keyRects[virtualViewId].roundOut(tmp)
            node.setBoundsInParent(tmp)
            node.contentDescription = describe(keys[virtualViewId])
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            node.isClickable = true
        }

        override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || virtualViewId !in keys.indices) return false
            val key = keys[virtualViewId]
            listener.onKeyPress(key)
            if (key.kind != KeyKind.SHIFT && key.kind != KeyKind.DELETE) {
                listener.onKeyCommit(key, if (key.kind == KeyKind.CHAR) key.labelFor(isShifted) else null)
            }
            return true
        }
    }.also { ViewCompat.setAccessibilityDelegate(this, it) }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    private fun describe(k: Key): String = when (k.kind) {
        KeyKind.CHAR -> k.labelFor(isShifted)
        KeyKind.SPACE -> context.getString(R.string.a11y_space)
        KeyKind.DELETE -> context.getString(R.string.a11y_delete)
        KeyKind.SHIFT -> context.getString(
            when (shiftMode) {
                ShiftState.Mode.LOCKED -> R.string.a11y_caps_lock_on
                ShiftState.Mode.OFF -> R.string.a11y_shift
                else -> R.string.a11y_shift_on
            },
        )
        KeyKind.ENTER -> enterLabel ?: context.getString(R.string.a11y_enter)
        KeyKind.TO_SYMBOLS, KeyKind.TO_SYMBOLS_2 -> context.getString(R.string.a11y_symbols)
        KeyKind.TO_ALPHA -> context.getString(R.string.a11y_letters)
        KeyKind.LANGUAGE -> context.getString(R.string.a11y_language)
    }

    companion object {
        private const val MAX_POINTERS = 4
        const val LONG_PRESS_MS = 380L
        const val REPEAT_START_MS = 400L
        const val REPEAT_INTERVAL_MS = 50L
        private const val RELEASE_FADE_MS = KeyboardTokens.RELEASE_FADE_MS
        private const val PREVIEW_LINGER_MS = 60L

        fun blend(from: Int, to: Int, f: Float): Int {
            val inv = 1f - f
            return Color.argb(
                (Color.alpha(from) * inv + Color.alpha(to) * f).toInt(),
                (Color.red(from) * inv + Color.red(to) * f).toInt(),
                (Color.green(from) * inv + Color.green(to) * f).toInt(),
                (Color.blue(from) * inv + Color.blue(to) * f).toInt(),
            )
        }
    }
}

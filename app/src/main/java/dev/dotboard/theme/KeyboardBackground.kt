package dev.dotboard.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.random.Random

/**
 * Background of the whole keyboard (toolbar + keys). Plain theme colour, plus — for themes with
 * [Decoration.SNOW] — a fixed scatter of faint snowflakes that shows through the gaps between
 * keys. Flake positions are computed once per size; drawing is a handful of circles.
 */
class KeyboardBackground(private val density: Float) : Drawable() {
    var theme: KeyboardTheme = Themes.default
        set(value) {
            field = value
            invalidateSelf()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var flakes = FloatArray(0) // x, y, radius triples

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val rnd = Random(2412)
        val count = (bounds.width() * bounds.height() / (density * density * 900f)).toInt().coerceIn(20, 140)
        flakes = FloatArray(count * 3)
        for (i in 0 until count) {
            flakes[i * 3] = bounds.left + rnd.nextFloat() * bounds.width()
            flakes[i * 3 + 1] = bounds.top + rnd.nextFloat() * bounds.height()
            flakes[i * 3 + 2] = (0.9f + rnd.nextFloat() * 1.3f) * density
        }
    }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(theme.background)
        if (theme.decoration == Decoration.SNOW) {
            paint.color = 0x38FFFFFF
            var i = 0
            while (i < flakes.size) {
                canvas.drawCircle(flakes[i], flakes[i + 1], flakes[i + 2], paint)
                i += 3
            }
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

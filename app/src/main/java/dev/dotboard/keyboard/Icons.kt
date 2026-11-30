package dev.dotboard.keyboard

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Line icons drawn on a 24×24 grid with round caps — one consistent, thin Nothing-style stroke
 * for every utility glyph. Paths are built once and reused for every frame.
 */
object Icons {
    const val GRID = 24f
    const val STROKE = 1.7f

    val shift: Path = Path().apply {
        moveTo(12f, 4f); lineTo(3.8f, 12.2f); lineTo(8.4f, 12.2f); lineTo(8.4f, 19.2f)
        lineTo(15.6f, 19.2f); lineTo(15.6f, 12.2f); lineTo(20.2f, 12.2f); close()
    }
    val capsBar: Path = Path().apply { moveTo(8.4f, 21.8f); lineTo(15.6f, 21.8f) }

    val backspace: Path = Path().apply {
        moveTo(8.2f, 5.5f); lineTo(19.5f, 5.5f)
        quadTo(21f, 5.5f, 21f, 7f); lineTo(21f, 17f)
        quadTo(21f, 18.5f, 19.5f, 18.5f); lineTo(8.2f, 18.5f)
        lineTo(2.6f, 12f); close()
        moveTo(11.6f, 9.2f); lineTo(17.2f, 14.8f)
        moveTo(17.2f, 9.2f); lineTo(11.6f, 14.8f)
    }

    val enter: Path = Path().apply {
        moveTo(19f, 5.5f); lineTo(19f, 12.2f)
        quadTo(19f, 14.6f, 16.6f, 14.6f); lineTo(5.2f, 14.6f)
        moveTo(9f, 10.8f); lineTo(5.2f, 14.6f); lineTo(9f, 18.4f)
    }

    val arrowRight: Path = Path().apply {
        moveTo(4.5f, 12f); lineTo(19f, 12f)
        moveTo(13.2f, 6.2f); lineTo(19f, 12f); lineTo(13.2f, 17.8f)
    }

    val arrowLeft: Path = Path().apply {
        moveTo(19.5f, 12f); lineTo(5f, 12f)
        moveTo(10.8f, 6.2f); lineTo(5f, 12f); lineTo(10.8f, 17.8f)
    }

    val search: Path = Path().apply {
        addCircle(10.4f, 10.4f, 6.1f, Path.Direction.CW)
        moveTo(14.9f, 14.9f); lineTo(20f, 20f)
    }

    val send: Path = Path().apply {
        moveTo(3.5f, 11.2f); lineTo(20.5f, 4f); lineTo(13.4f, 20.5f); lineTo(11f, 13.4f); close()
        moveTo(11f, 13.4f); lineTo(20.5f, 4f)
    }

    val done: Path = Path().apply {
        moveTo(4.8f, 12.6f); lineTo(9.8f, 17.4f); lineTo(19.4f, 7f)
    }

    val globe: Path = Path().apply {
        addCircle(12f, 12f, 8.5f, Path.Direction.CW)
        addOval(RectF(8.2f, 3.5f, 15.8f, 20.5f), Path.Direction.CW)
        moveTo(3.5f, 12f); lineTo(20.5f, 12f)
    }

    val clipboard: Path = Path().apply {
        addRoundRect(RectF(5.2f, 5f, 18.8f, 21f), 2.2f, 2.2f, Path.Direction.CW)
        addRoundRect(RectF(9f, 3f, 15f, 7f), 1.3f, 1.3f, Path.Direction.CW)
        moveTo(8.8f, 12f); lineTo(15.2f, 12f)
        moveTo(8.8f, 15.8f); lineTo(13.2f, 15.8f)
    }

    /** Smiley for the emoji shortcut on the comma key. */
    val smiley: Path = Path().apply {
        addCircle(12f, 12f, 8.6f, Path.Direction.CW)
        moveTo(9.1f, 9.6f); lineTo(9.1f, 10.4f)
        moveTo(14.9f, 9.6f); lineTo(14.9f, 10.4f)
        moveTo(8.4f, 13.6f); quadTo(12f, 17.6f, 15.6f, 13.6f)
    }

    val close: Path = Path().apply {
        moveTo(7.5f, 7.5f); lineTo(16.5f, 16.5f)
        moveTo(16.5f, 7.5f); lineTo(7.5f, 16.5f)
    }

    val spaceBar: Path = Path().apply {
        moveTo(5f, 11f); lineTo(5f, 15f); lineTo(19f, 15f); lineTo(19f, 11f)
    }

    /**
     * Draws [path] centred in the box (cx, cy, size). [paint] must be STROKE or FILL_AND_STROKE;
     * its stroke width is set in grid units here.
     */
    fun draw(canvas: Canvas, path: Path, cx: Float, cy: Float, size: Float, paint: Paint) {
        val scale = size / GRID
        val save = canvas.save()
        canvas.translate(cx - size / 2f, cy - size / 2f)
        canvas.scale(scale, scale)
        paint.strokeWidth = STROKE
        canvas.drawPath(path, paint)
        canvas.restoreToCount(save)
    }
}

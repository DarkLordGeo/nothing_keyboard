package dev.dotboard.keyboard

import android.content.Context
import android.graphics.Typeface

/**
 * Doto — an open-source (SIL OFL 1.1) dot-matrix typeface, used for small accent labels to echo
 * Nothing OS's dotted type. Glyphs it lacks (e.g. Georgian) fall back to the system font.
 */
object DotFont {
    @Volatile private var cached: Typeface? = null

    fun get(context: Context): Typeface = cached ?: synchronized(this) {
        cached ?: runCatching {
            Typeface.Builder(context.assets, "fonts/doto.ttf")
                .setFontVariationSettings("'wght' 800, 'ROND' 100")
                .build()
        }.getOrNull().let { it ?: Typeface.MONOSPACE }.also { cached = it }
    }
}

package dev.dotboard.theme

import android.graphics.Color

/** User lighting choice, layered on top of any theme (AULA-style RGB control). */
enum class RgbMode(val id: String, val label: String) {
    THEME("theme", "Theme"),
    OFF("off", "Off"),
    STATIC("static", "Static"),
    SPECTRUM("spectrum", "Spectrum"),
    WAVE("wave", "Wave"),
    BREATHING("breathing", "Breathing");

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: THEME
    }
}

data class StyleOptions(
    val realisticKeys: Boolean = false,
    val rgbMode: RgbMode = RgbMode.THEME,
    val rgbColor: Int = 0xFF00E5FF.toInt(),
    val rgbReactive: Boolean = true,
    val rgbSpeed: Float = 0.4f,
    val rgbBrightness: Float = 1f,
)

/** Builds the theme the keyboard actually draws from a base theme plus the user's style options. */
object ThemeComposer {
    fun compose(base: KeyboardTheme, o: StyleOptions): KeyboardTheme {
        var t = base
        if (o.realisticKeys && t.keyStyle == KeyStyle.FLAT) {
            t = t.copy(keyStyle = KeyStyle.RAISED, keyShadow = derivedLip(t), keyBorder = 0)
        }
        t = when (o.rgbMode) {
            RgbMode.THEME -> t
            RgbMode.OFF -> t.copy(lighting = Lighting.NONE, reactive = false)
            RgbMode.STATIC -> t.copy(lighting = Lighting.SOLID, glowColor = o.rgbColor, reactive = o.rgbReactive)
            RgbMode.SPECTRUM -> t.copy(lighting = Lighting.SPECTRUM, reactive = o.rgbReactive)
            RgbMode.WAVE -> t.copy(lighting = Lighting.WAVE, reactive = o.rgbReactive)
            RgbMode.BREATHING -> t.copy(lighting = Lighting.BREATHING, glowColor = o.rgbColor, reactive = o.rgbReactive)
        }
        if (o.rgbMode != RgbMode.THEME) {
            t = t.copy(lightSpeed = o.rgbSpeed.coerceIn(0f, 1f), lightBrightness = o.rgbBrightness.coerceIn(0.1f, 1f))
        }
        return t
    }

    /** Lip colour for a flat theme made realistic: a darker version of its key colour. */
    fun derivedLip(t: KeyboardTheme): Int {
        val k = t.key
        val f = if (t.isDark) 0.55f else 0.32f
        return Color.rgb(
            (Color.red(k) * (1 - f)).toInt(),
            (Color.green(k) * (1 - f)).toInt(),
            (Color.blue(k) * (1 - f)).toInt(),
        )
    }
}

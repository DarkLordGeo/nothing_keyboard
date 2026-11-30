package dev.dotboard.theme

import android.graphics.Color

/** Optional, purely decorative background treatment. */
enum class Decoration { NONE, SNOW }

/**
 * Key lighting ("RGB"). Legends and key edges take the light colour:
 * SOLID = [KeyboardTheme.glowColor]; SPECTRUM = static rainbow across the keyboard;
 * WAVE = rainbow that slowly scrolls (only while visible, ~30 fps, frozen if animations are off).
 */
enum class Lighting { NONE, SOLID, SPECTRUM, WAVE, BREATHING }

/** FLAT: crisp single-colour keys. RAISED: realistic keycaps (shadow, lip, face gradient, press travel). */
enum class KeyStyle { FLAT, RAISED }

/**
 * Colour tokens. Every colour the keyboard draws comes from one of these fields, so a new theme
 * is just a new entry in [Themes.all]. Colours are ARGB ints so the IME can use them without any
 * allocation. Sizes, radii and timings live in [dev.dotboard.keyboard.KeyboardTokens].
 */
data class KeyboardTheme(
    val id: String,
    val name: String,
    val isDark: Boolean,
    val background: Int,
    val key: Int,
    val keyPressed: Int,
    val keyText: Int,
    val functionKey: Int,
    val functionKeyPressed: Int,
    val functionKeyText: Int,
    val hintText: Int,
    val actionKey: Int,
    val actionKeyPressed: Int,
    val actionKeyText: Int,
    /** 0 disables the hairline border around keys. */
    val keyBorder: Int,
    val accent: Int,
    val stripChip: Int,
    val stripChipPressed: Int,
    val stripText: Int,
    val stripSubtleText: Int,
    val popup: Int,
    val popupText: Int,
    val popupSelected: Int,
    val popupSelectedText: Int,
    val decoration: Decoration = Decoration.NONE,
    val keyStyle: KeyStyle = KeyStyle.FLAT,
    /** RAISED only: colour of the keycap's lower lip and cast shadow. */
    val keyShadow: Int = 0,
    val lighting: Lighting = Lighting.NONE,
    val glowColor: Int = 0,
    /** Pressing a key lights it up and sends a ripple across neighbouring keys. */
    val reactive: Boolean = false,
    /** Animation speed for WAVE / BREATHING, 0..1. */
    val lightSpeed: Float = 0.4f,
    /** Light intensity, 0..1. */
    val lightBrightness: Float = 1f,
    /** ThinkPad-style red pointing stick between G, H and B that moves the text cursor. */
    val trackPoint: Boolean = false,
)

object Themes {
    /** Nothing's signature red, used sparingly: caps lock, fresh-clip dot, paste confirmation. */
    private const val NOTHING_RED = 0xFFD71921.toInt()

    val NothingDark = KeyboardTheme(
        id = "nothing_dark",
        name = "Nothing Dark",
        isDark = true,
        background = 0xFF161618.toInt(),
        key = 0xFF3A3A3D.toInt(),
        keyPressed = 0xFF56565A.toInt(),
        keyText = 0xFFFFFFFF.toInt(),
        functionKey = 0xFF27272A.toInt(),
        functionKeyPressed = 0xFF3F3F43.toInt(),
        functionKeyText = 0xFFE6E6E6.toInt(),
        hintText = 0x99FFFFFF.toInt(),
        actionKey = 0xFFEDEDED.toInt(),
        actionKeyPressed = 0xFFBDBDBD.toInt(),
        actionKeyText = 0xFF111111.toInt(),
        keyBorder = 0x14FFFFFF,
        accent = NOTHING_RED,
        stripChip = 0xFF232326.toInt(),
        stripChipPressed = 0xFF323236.toInt(),
        stripText = 0xFFEDEDED.toInt(),
        stripSubtleText = 0x80FFFFFF.toInt(),
        popup = 0xFF4A4A4E.toInt(),
        popupText = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFFEDEDED.toInt(),
        popupSelectedText = 0xFF111111.toInt(),
    )

    val NothingLight = KeyboardTheme(
        id = "nothing_light",
        name = "Nothing Light",
        isDark = false,
        background = 0xFFF4F4F5.toInt(),
        key = 0xFFE1E1E4.toInt(),
        keyPressed = 0xFFC9C9CD.toInt(),
        keyText = 0xFF111111.toInt(),
        functionKey = 0xFFD0D0D4.toInt(),
        functionKeyPressed = 0xFFB9B9BE.toInt(),
        functionKeyText = 0xFF1A1A1A.toInt(),
        hintText = 0x8C000000.toInt(),
        actionKey = 0xFF151515.toInt(),
        actionKeyPressed = 0xFF3A3A3A.toInt(),
        actionKeyText = 0xFFFFFFFF.toInt(),
        keyBorder = 0x0F000000,
        accent = NOTHING_RED,
        stripChip = 0xFFE7E7EA.toInt(),
        stripChipPressed = 0xFFD4D4D8.toInt(),
        stripText = 0xFF1A1A1A.toInt(),
        stripSubtleText = 0x80000000.toInt(),
        popup = 0xFFFFFFFF.toInt(),
        popupText = 0xFF111111.toInt(),
        popupSelected = 0xFF151515.toInt(),
        popupSelectedText = 0xFFFFFFFF.toInt(),
    )

    val OledBlack = KeyboardTheme(
        id = "oled_black",
        name = "OLED Black",
        isDark = true,
        background = 0xFF000000.toInt(),
        key = 0xFF161616.toInt(),
        keyPressed = 0xFF333333.toInt(),
        keyText = 0xFFFFFFFF.toInt(),
        functionKey = 0xFF0B0B0B.toInt(),
        functionKeyPressed = 0xFF262626.toInt(),
        functionKeyText = 0xFFFFFFFF.toInt(),
        hintText = 0xA6FFFFFF.toInt(),
        actionKey = 0xFFFFFFFF.toInt(),
        actionKeyPressed = 0xFFC4C4C4.toInt(),
        actionKeyText = 0xFF000000.toInt(),
        keyBorder = 0x2EFFFFFF,
        accent = NOTHING_RED,
        stripChip = 0xFF0F0F0F.toInt(),
        stripChipPressed = 0xFF262626.toInt(),
        stripText = 0xFFFFFFFF.toInt(),
        stripSubtleText = 0x8CFFFFFF.toInt(),
        popup = 0xFF222222.toInt(),
        popupText = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFFFFFFFF.toInt(),
        popupSelectedText = 0xFF000000.toInt(),
    )

    val SoftGray = KeyboardTheme(
        id = "soft_gray",
        name = "Soft Gray",
        isDark = false,
        background = 0xFFC7C7CA.toInt(),
        key = 0xFFD4D4D7.toInt(),
        keyPressed = 0xFFB8B8BC.toInt(),
        keyText = 0xFF26262A.toInt(),
        functionKey = 0xFFBCBCC0.toInt(),
        functionKeyPressed = 0xFFA9A9AE.toInt(),
        functionKeyText = 0xFF2E2E33.toInt(),
        hintText = 0x80000000.toInt(),
        actionKey = 0xFF3A3A3E.toInt(),
        actionKeyPressed = 0xFF55555A.toInt(),
        actionKeyText = 0xFFF2F2F2.toInt(),
        keyBorder = 0,
        accent = 0xFFB3262C.toInt(),
        stripChip = 0xFFBDBDC1.toInt(),
        stripChipPressed = 0xFFAEAEB3.toInt(),
        stripText = 0xFF26262A.toInt(),
        stripSubtleText = 0x80000000.toInt(),
        popup = 0xFFE2E2E5.toInt(),
        popupText = 0xFF1E1E22.toInt(),
        popupSelected = 0xFF3A3A3E.toInt(),
        popupSelectedText = 0xFFF2F2F2.toInt(),
    )

    /** Seasonal: deep pine keys, warm snow-white type, a red return key, gold accents, light snowfall. */
    val Christmas = KeyboardTheme(
        id = "christmas",
        name = "Christmas",
        isDark = true,
        background = 0xFF0D261C.toInt(),
        key = 0xFF1C4232.toInt(),
        keyPressed = 0xFF2B5B46.toInt(),
        keyText = 0xFFF7F2E6.toInt(),
        functionKey = 0xFF143223.toInt(),
        functionKeyPressed = 0xFF214D39.toInt(),
        functionKeyText = 0xFFEDE6D3.toInt(),
        hintText = 0x99F7F2E6.toInt(),
        actionKey = 0xFFC1272D.toInt(),
        actionKeyPressed = 0xFF961D22.toInt(),
        actionKeyText = 0xFFFFFFFF.toInt(),
        keyBorder = 0x14FFFFFF,
        accent = 0xFFE5B547.toInt(),
        stripChip = 0xFF16382A.toInt(),
        stripChipPressed = 0xFF234F3C.toInt(),
        stripText = 0xFFF7F2E6.toInt(),
        stripSubtleText = 0x80F7F2E6.toInt(),
        popup = 0xFF2A5945.toInt(),
        popupText = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFFC1272D.toInt(),
        popupSelectedText = 0xFFFFFFFF.toInt(),
        decoration = Decoration.SNOW,
    )

    /** Realistic keycaps: soft cast shadow, darker lip, gently curved face; keys sink when pressed. */
    val Tactile = KeyboardTheme(
        id = "tactile",
        name = "Tactile",
        isDark = false,
        background = 0xFFCDCED3.toInt(),
        key = 0xFFF6F6F7.toInt(),
        keyPressed = 0xFFE2E2E6.toInt(),
        keyText = 0xFF17171A.toInt(),
        functionKey = 0xFFB4B6BE.toInt(),
        functionKeyPressed = 0xFFA2A4AD.toInt(),
        functionKeyText = 0xFF1C1C20.toInt(),
        hintText = 0x8C000000.toInt(),
        actionKey = 0xFF2A2A2E.toInt(),
        actionKeyPressed = 0xFF3D3D42.toInt(),
        actionKeyText = 0xFFFFFFFF.toInt(),
        keyBorder = 0,
        accent = NOTHING_RED,
        stripChip = 0xFFBFC1C7.toInt(),
        stripChipPressed = 0xFFB0B2B9.toInt(),
        stripText = 0xFF1C1C20.toInt(),
        stripSubtleText = 0x80000000.toInt(),
        popup = 0xFFFFFFFF.toInt(),
        popupText = 0xFF111111.toInt(),
        popupSelected = 0xFF2A2A2E.toInt(),
        popupSelectedText = 0xFFFFFFFF.toInt(),
        keyStyle = KeyStyle.RAISED,
        keyShadow = 0xFF8E9099.toInt(),
    )

    private val rgbBase = KeyboardTheme(
        id = "", name = "", isDark = true,
        background = 0xFF050507.toInt(),
        key = 0xFF111115.toInt(), keyPressed = 0xFF1C1C22.toInt(), keyText = 0xFFFFFFFF.toInt(),
        functionKey = 0xFF0C0C0F.toInt(), functionKeyPressed = 0xFF18181D.toInt(), functionKeyText = 0xFFFFFFFF.toInt(),
        hintText = 0x99FFFFFF.toInt(),
        actionKey = 0xFF111115.toInt(), actionKeyPressed = 0xFF1C1C22.toInt(), actionKeyText = 0xFFFFFFFF.toInt(),
        keyBorder = 0x22FFFFFF, accent = NOTHING_RED,
        stripChip = 0xFF101014.toInt(), stripChipPressed = 0xFF1C1C22.toInt(),
        stripText = 0xFFEDEDED.toInt(), stripSubtleText = 0x80FFFFFF.toInt(),
        popup = 0xFF1E1E24.toInt(), popupText = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFFFFFFFF.toInt(), popupSelectedText = 0xFF000000.toInt(),
    )

    /** Gaming-keyboard RGB: a rainbow that slowly scrolls across the keys, with press ripples. */
    val RgbWave = rgbBase.copy(id = "rgb_wave", name = "RGB Wave", lighting = Lighting.WAVE, reactive = true)

    /** Static rainbow across the columns — RGB look with zero animation cost. Keys flash on press. */
    val Spectrum = rgbBase.copy(id = "spectrum", name = "Spectrum", lighting = Lighting.SPECTRUM, reactive = true)

    /** Single-colour glow: cyan legends on deep navy, reactive ripple. */
    val Neon = rgbBase.copy(
        id = "neon", name = "Neon",
        background = 0xFF04060F.toInt(), key = 0xFF0B1124.toInt(), keyPressed = 0xFF14204A.toInt(),
        functionKey = 0xFF080C1A.toInt(), functionKeyPressed = 0xFF121B3D.toInt(),
        actionKey = 0xFF0B1124.toInt(), actionKeyPressed = 0xFF14204A.toInt(),
        stripChip = 0xFF0A0F20.toInt(), stripChipPressed = 0xFF14204A.toInt(),
        popup = 0xFF121B3D.toInt(), popupSelected = 0xFF00E5FF.toInt(), popupSelectedText = 0xFF02040A.toInt(),
        lighting = Lighting.SOLID, glowColor = 0xFF00E5FF.toInt(), reactive = true, accent = 0xFFFF2BD6.toInt(),
    )

    /** ThinkPad: matte black sculpted keycaps, crisp white legends and the red TrackPoint. */
    val ThinkPad = KeyboardTheme(
        id = "thinkpad",
        name = "ThinkPad",
        isDark = true,
        background = 0xFF161617.toInt(),
        key = 0xFF2A2A2C.toInt(),
        keyPressed = 0xFF202022.toInt(),
        keyText = 0xFFF2F2F2.toInt(),
        functionKey = 0xFF252527.toInt(),
        functionKeyPressed = 0xFF1C1C1E.toInt(),
        functionKeyText = 0xFFE4E4E4.toInt(),
        hintText = 0x8CFFFFFF.toInt(),
        actionKey = 0xFF2A2A2C.toInt(),
        actionKeyPressed = 0xFF202022.toInt(),
        actionKeyText = 0xFFF2F2F2.toInt(),
        keyBorder = 0,
        accent = 0xFFE2231A.toInt(),
        stripChip = 0xFF222224.toInt(),
        stripChipPressed = 0xFF2E2E31.toInt(),
        stripText = 0xFFEDEDED.toInt(),
        stripSubtleText = 0x80FFFFFF.toInt(),
        popup = 0xFF38383B.toInt(),
        popupText = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFFE2231A.toInt(),
        popupSelectedText = 0xFFFFFFFF.toInt(),
        keyStyle = KeyStyle.RAISED,
        keyShadow = 0xFF050505.toInt(),
        trackPoint = true,
    )

    /** Realistic keycaps in graphite: dark faces, deep lips, soft shadows. */
    val TactileDark = Tactile.copy(
        id = "tactile_dark", name = "Tactile Dark", isDark = true,
        background = 0xFF111113.toInt(),
        key = 0xFF3B3B3F.toInt(), keyPressed = 0xFF333337.toInt(), keyText = 0xFFF4F4F4.toInt(),
        functionKey = 0xFF2A2A2E.toInt(), functionKeyPressed = 0xFF242427.toInt(), functionKeyText = 0xFFE8E8E8.toInt(),
        hintText = 0x99FFFFFF.toInt(),
        actionKey = 0xFFEDEDED.toInt(), actionKeyPressed = 0xFFD2D2D2.toInt(), actionKeyText = 0xFF111111.toInt(),
        stripChip = 0xFF1E1E21.toInt(), stripChipPressed = 0xFF2A2A2E.toInt(),
        stripText = 0xFFEDEDED.toInt(), stripSubtleText = 0x80FFFFFF.toInt(),
        popup = 0xFF4A4A4F.toInt(), popupText = 0xFFFFFFFF.toInt(),
        popupSelected = 0xFFEDEDED.toInt(), popupSelectedText = 0xFF111111.toInt(),
        keyShadow = 0xFF050506.toInt(),
    )

    val all: List<KeyboardTheme> = listOf(
        NothingDark, NothingLight, OledBlack, SoftGray, Tactile, TactileDark, ThinkPad, RgbWave, Spectrum, Neon, Christmas,
    )

    val default: KeyboardTheme = NothingDark

    fun byId(id: String?): KeyboardTheme = all.firstOrNull { it.id == id } ?: default

    /** Linear blend of every colour token, used for the short crossfade when switching themes. */
    fun blend(a: KeyboardTheme, b: KeyboardTheme, f: Float): KeyboardTheme {
        if (f <= 0f) return a
        if (f >= 1f) return b
        fun c(x: Int, y: Int): Int {
            val inv = 1f - f
            return Color.argb(
                (Color.alpha(x) * inv + Color.alpha(y) * f).toInt(),
                (Color.red(x) * inv + Color.red(y) * f).toInt(),
                (Color.green(x) * inv + Color.green(y) * f).toInt(),
                (Color.blue(x) * inv + Color.blue(y) * f).toInt(),
            )
        }
        return b.copy(
            isDark = if (f < 0.5f) a.isDark else b.isDark,
            background = c(a.background, b.background), key = c(a.key, b.key),
            keyPressed = c(a.keyPressed, b.keyPressed), keyText = c(a.keyText, b.keyText),
            functionKey = c(a.functionKey, b.functionKey),
            functionKeyPressed = c(a.functionKeyPressed, b.functionKeyPressed),
            functionKeyText = c(a.functionKeyText, b.functionKeyText), hintText = c(a.hintText, b.hintText),
            actionKey = c(a.actionKey, b.actionKey), actionKeyPressed = c(a.actionKeyPressed, b.actionKeyPressed),
            actionKeyText = c(a.actionKeyText, b.actionKeyText), keyBorder = c(a.keyBorder, b.keyBorder),
            accent = c(a.accent, b.accent), stripChip = c(a.stripChip, b.stripChip),
            stripChipPressed = c(a.stripChipPressed, b.stripChipPressed), stripText = c(a.stripText, b.stripText),
            stripSubtleText = c(a.stripSubtleText, b.stripSubtleText), popup = c(a.popup, b.popup),
            popupText = c(a.popupText, b.popupText), popupSelected = c(a.popupSelected, b.popupSelected),
            popupSelectedText = c(a.popupSelectedText, b.popupSelectedText),
            decoration = if (f < 0.5f) a.decoration else b.decoration,
            keyStyle = if (f < 0.5f) a.keyStyle else b.keyStyle,
            keyShadow = c(a.keyShadow, b.keyShadow),
            lighting = if (f < 0.5f) a.lighting else b.lighting,
            glowColor = c(a.glowColor, b.glowColor),
            reactive = if (f < 0.5f) a.reactive else b.reactive,
            trackPoint = if (f < 0.5f) a.trackPoint else b.trackPoint,
        )
    }
}

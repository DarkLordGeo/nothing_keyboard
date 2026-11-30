package dev.dotboard.keyboard

/**
 * Size, type and motion tokens for the keyboard surface (colours are in KeyboardTheme).
 * Units: *_DP are density-independent pixels, *_MS milliseconds. Key labels are sized in dp, not
 * sp, on purpose: like Gboard and iOS, the keyboard keeps fixed proportions so very large system
 * font scales cannot overflow keys. The settings app does follow the system font scale.
 */
object KeyboardTokens {
    // Grid
    const val PAD_H_DP = 3f
    const val PAD_TOP_DP = 2f
    const val PAD_BOTTOM_DP = 5f
    const val GAP_H_DP = 6f
    const val GAP_V_DP = 10f

    // Row height = screen height × fraction, clamped. Portrait lands at ~54 dp on a 6.7" phone.
    const val ROW_FRACTION_PORTRAIT = 0.0625f
    const val ROW_MIN_PORTRAIT_DP = 46f
    const val ROW_MAX_PORTRAIT_DP = 56f
    const val ROW_FRACTION_LANDSCAPE = 0.1f
    const val ROW_MIN_LANDSCAPE_DP = 34f
    const val ROW_MAX_LANDSCAPE_DP = 44f

    // Shape
    const val KEY_RADIUS_DP = 9f
    const val BORDER_DP = 0.6f
    const val POPUP_RADIUS_DP = 12f

    // RAISED key style (realistic keycaps)
    const val LIP_DP = 2.2f
    const val PRESS_TRAVEL_DP = 1.6f
    const val CAST_SHADOW_BLUR_DP = 3f
    const val CAST_SHADOW_Y_DP = 1.5f
    const val FACE_HIGHLIGHT = 0.05f // top of the face is lightened by this fraction

    // Lighting (RGB themes)
    const val GLOW_RADIUS_DP = 6f
    const val EDGE_DP = 1.3f
    const val WAVE_DEG_PER_SEC = 40f
    const val WAVE_FRAME_MS = 33L
    const val REACTIVE_FADE_MS = 520L
    const val RIPPLE_SPEED_DP_PER_MS = 0.75f
    const val RIPPLE_BAND_DP = 34f
    const val RIPPLE_LIFE_MS = 560L

    // Type
    const val LETTER_DP = 22.5f
    const val GEORGIAN_DP = 21f
    const val NUMPAD_DP = 24f
    const val MULTI_CHAR_DP = 17f
    const val FUNCTION_LABEL_DP = 14.5f
    const val HINT_DP = 10f
    const val SPACE_LABEL_DP = 11.5f
    const val SPACE_LABEL_TRACKING = 0.16f
    const val ICON_DP = 23f
    const val CAPS_DOT_DP = 2.6f

    // Toolbar (clipboard strip + paste)
    const val TOOLBAR_HEIGHT_DP = 46f
    const val CHIP_INSET_V_DP = 6f
    const val PASTE_PILL_WIDTH_DP = 92f
    const val SELECT_ALL_PILL_WIDTH_DP = 96f
    const val TOOLBAR_TEXT_DP = 14f
    const val TOOLBAR_ICON_DP = 18f
    const val DISABLED_ALPHA = 0.38f

    // Motion — all feedback starts on touch-down; nothing waits for an animation.
    const val RELEASE_FADE_MS = 140L
    const val THEME_CROSSFADE_MS = 200L
    const val CONFIRM_FLASH_MS = 800L
}

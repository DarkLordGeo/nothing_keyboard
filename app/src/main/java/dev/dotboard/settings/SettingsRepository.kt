package dev.dotboard.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.dotboard.feedback.SoundProfile
import dev.dotboard.keyboard.Language
import dev.dotboard.theme.RgbMode
import dev.dotboard.theme.StyleOptions
import dev.dotboard.theme.Themes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class KeyboardSettings(
    val themeId: String = Themes.default.id,
    val soundEnabled: Boolean = true,
    /** Linear slider position 0..1; the sound engine applies a perceptual curve. */
    val soundVolume: Float = 0.6f,
    val soundProfile: SoundProfile = SoundProfile.DEFAULT,
    val hapticsEnabled: Boolean = true,
    val clipboardStripEnabled: Boolean = true,
    val pasteButtonEnabled: Boolean = true,
    val keyPopupEnabled: Boolean = true,
    val autoCapitalize: Boolean = false,
    val doubleSpacePeriod: Boolean = true,
    val georgianEnabled: Boolean = true,
    val language: Language = Language.ENGLISH,
    val style: StyleOptions = StyleOptions(),
    /** "system" or "fluent" — how emoji look inside Dotboard's emoji keyboard. */
    val emojiStyle: String = "system",
)

// Single DataStore instance per process. The IME service and the settings activity share the
// app process, so writes from settings reach the keyboard immediately through the Flow.
private val Context.keyboardDataStore: DataStore<Preferences> by preferencesDataStore("keyboard_settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.keyboardDataStore

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val SOUND = booleanPreferencesKey("sound_enabled")
        val VOLUME = floatPreferencesKey("sound_volume")
        val SOUND_PROFILE = stringPreferencesKey("sound_profile")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val STRIP = booleanPreferencesKey("clipboard_strip_enabled")
        val PASTE = booleanPreferencesKey("paste_button_enabled")
        val POPUP = booleanPreferencesKey("key_popup_enabled")
        val AUTO_CAP = booleanPreferencesKey("auto_capitalize")
        val DOUBLE_SPACE = booleanPreferencesKey("double_space_period")
        val GEORGIAN = booleanPreferencesKey("georgian_enabled")
        val LANGUAGE = stringPreferencesKey("language")
        val REALISTIC = booleanPreferencesKey("realistic_keys")
        val EMOJI_STYLE = stringPreferencesKey("emoji_style")
        val RGB_MODE = stringPreferencesKey("rgb_mode")
        val RGB_COLOR = androidx.datastore.preferences.core.intPreferencesKey("rgb_color")
        val RGB_REACTIVE = booleanPreferencesKey("rgb_reactive")
        val RGB_SPEED = floatPreferencesKey("rgb_speed")
        val RGB_BRIGHTNESS = floatPreferencesKey("rgb_brightness")
    }

    val settings: Flow<KeyboardSettings> = store.data.map { p ->
        val d = KeyboardSettings()
        KeyboardSettings(
            themeId = Themes.byId(p[Keys.THEME]).id,
            soundEnabled = p[Keys.SOUND] ?: d.soundEnabled,
            soundVolume = (p[Keys.VOLUME] ?: d.soundVolume).coerceIn(0f, 1f),
            soundProfile = SoundProfile.fromId(p[Keys.SOUND_PROFILE]),
            hapticsEnabled = p[Keys.HAPTICS] ?: d.hapticsEnabled,
            clipboardStripEnabled = p[Keys.STRIP] ?: d.clipboardStripEnabled,
            pasteButtonEnabled = p[Keys.PASTE] ?: d.pasteButtonEnabled,
            keyPopupEnabled = p[Keys.POPUP] ?: d.keyPopupEnabled,
            autoCapitalize = p[Keys.AUTO_CAP] ?: d.autoCapitalize,
            doubleSpacePeriod = p[Keys.DOUBLE_SPACE] ?: d.doubleSpacePeriod,
            georgianEnabled = p[Keys.GEORGIAN] ?: d.georgianEnabled,
            language = Language.fromTag(p[Keys.LANGUAGE]),
            emojiStyle = p[Keys.EMOJI_STYLE] ?: d.emojiStyle,
            style = StyleOptions().let { ds ->
                StyleOptions(
                    realisticKeys = p[Keys.REALISTIC] ?: ds.realisticKeys,
                    rgbMode = RgbMode.fromId(p[Keys.RGB_MODE]),
                    rgbColor = p[Keys.RGB_COLOR] ?: ds.rgbColor,
                    rgbReactive = p[Keys.RGB_REACTIVE] ?: ds.rgbReactive,
                    rgbSpeed = (p[Keys.RGB_SPEED] ?: ds.rgbSpeed).coerceIn(0f, 1f),
                    rgbBrightness = (p[Keys.RGB_BRIGHTNESS] ?: ds.rgbBrightness).coerceIn(0.1f, 1f),
                )
            },
        )
    }.distinctUntilChanged()

    suspend fun setTheme(id: String) = store.edit { it[Keys.THEME] = id }
    suspend fun setSoundEnabled(v: Boolean) = store.edit { it[Keys.SOUND] = v }
    suspend fun setSoundVolume(v: Float) = store.edit { it[Keys.VOLUME] = v.coerceIn(0f, 1f) }
    suspend fun setSoundProfile(v: SoundProfile) = store.edit { it[Keys.SOUND_PROFILE] = v.id }
    suspend fun setHapticsEnabled(v: Boolean) = store.edit { it[Keys.HAPTICS] = v }
    suspend fun setClipboardStripEnabled(v: Boolean) = store.edit { it[Keys.STRIP] = v }
    suspend fun setPasteButtonEnabled(v: Boolean) = store.edit { it[Keys.PASTE] = v }
    suspend fun setKeyPopupEnabled(v: Boolean) = store.edit { it[Keys.POPUP] = v }
    suspend fun setAutoCapitalize(v: Boolean) = store.edit { it[Keys.AUTO_CAP] = v }
    suspend fun setDoubleSpacePeriod(v: Boolean) = store.edit { it[Keys.DOUBLE_SPACE] = v }
    suspend fun setGeorgianEnabled(v: Boolean) = store.edit {
        it[Keys.GEORGIAN] = v
        if (!v) it[Keys.LANGUAGE] = Language.ENGLISH.tag
    }
    suspend fun setEmojiStyle(v: String) = store.edit { it[Keys.EMOJI_STYLE] = v }
    suspend fun setRealisticKeys(v: Boolean) = store.edit { it[Keys.REALISTIC] = v }
    suspend fun setRgbMode(v: RgbMode) = store.edit { it[Keys.RGB_MODE] = v.id }
    suspend fun setRgbColor(v: Int) = store.edit { it[Keys.RGB_COLOR] = v }
    suspend fun setRgbReactive(v: Boolean) = store.edit { it[Keys.RGB_REACTIVE] = v }
    suspend fun setRgbSpeed(v: Float) = store.edit { it[Keys.RGB_SPEED] = v.coerceIn(0f, 1f) }
    suspend fun setRgbBrightness(v: Float) = store.edit { it[Keys.RGB_BRIGHTNESS] = v.coerceIn(0.1f, 1f) }
    suspend fun setLanguage(language: Language) = store.edit { it[Keys.LANGUAGE] = language.tag }
}

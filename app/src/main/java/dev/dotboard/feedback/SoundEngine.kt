package dev.dotboard.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import dev.dotboard.R

/**
 * Selectable click sets. All samples are original, synthesised by tools/generate_sounds.py.
 * [gain] evens out loudness between profiles (measured RMS relative to "Soft") so switching
 * profiles never causes a sudden jump in volume.
 */
enum class SoundProfile(
    val id: String,
    val label: String,
    val description: String,
    val standard: Int,
    val delete: Int,
    val space: Int,
    val gain: Float,
) {
    SOFT("soft", "Soft", "Light, slightly woody click", R.raw.click_soft_standard, R.raw.click_soft_delete, R.raw.click_soft_space, 1.0f),
    CRISP("crisp", "Crisp", "Short, bright glassy tick", R.raw.click_crisp_standard, R.raw.click_crisp_delete, R.raw.click_crisp_space, 0.9f),
    THOCK("thock", "Thock", "Deep mechanical-keyboard bottom-out", R.raw.click_thock_standard, R.raw.click_thock_delete, R.raw.click_thock_space, 0.56f),
    TYPEWRITER("typewriter", "Typewriter", "Metallic clack with a short ring", R.raw.click_typewriter_standard, R.raw.click_typewriter_delete, R.raw.click_typewriter_space, 0.85f),
    BUBBLE("bubble", "Bubble", "Soft, round pop", R.raw.click_bubble_standard, R.raw.click_bubble_delete, R.raw.click_bubble_space, 0.4f),
    WOOD("wood", "Wood", "Dry knock on a wooden block", R.raw.click_wood_standard, R.raw.click_wood_delete, R.raw.click_wood_space, 0.6f);

    companion object {
        val DEFAULT = SOFT
        fun fromId(id: String?): SoundProfile = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * Low-latency key clicks.
 *
 * SoundPool keeps the decoded PCM in memory and mixes it on the audio server's fast path, so a
 * click costs one binder call and no decoding. Only the active profile's three samples are
 * loaded (lazily, the first time sound is enabled). Like AOSP LatinIME, clicks are silent unless
 * the ringer is in normal mode, which honours the phone's silent / vibrate switch.
 */
class SoundEngine(context: Context) {
    enum class Kind { STANDARD, DELETE, SPACE }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private var pool: SoundPool? = null
    private val sampleIds = IntArray(3)
    private val loaded = BooleanArray(3)
    private var loadedProfile: SoundProfile? = null

    /** Slider position 0..1. */
    var volume: Float = 0.6f

    var profile: SoundProfile = SoundProfile.DEFAULT
        set(value) {
            if (field == value) return
            field = value
            if (pool != null) loadProfile(value)
        }

    fun ensureLoaded() {
        if (pool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        // Two voices: a click may overlap the tail of the previous one during fast typing,
        // but never pile up beyond that.
        val p = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build()
        p.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                val slot = sampleIds.indexOf(sampleId)
                if (slot >= 0) loaded[slot] = true
            }
        }
        pool = p
        loadProfile(profile)
    }

    private fun loadProfile(target: SoundProfile) {
        val p = pool ?: return
        if (loadedProfile == target) return
        for (i in sampleIds.indices) {
            if (sampleIds[i] != 0) p.unload(sampleIds[i])
            sampleIds[i] = 0
            loaded[i] = false
        }
        sampleIds[0] = p.load(appContext, target.standard, 1)
        sampleIds[1] = p.load(appContext, target.delete, 1)
        sampleIds[2] = p.load(appContext, target.space, 1)
        loadedProfile = target
    }

    fun play(kind: Kind) {
        val p = pool ?: return
        if (audioManager?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val slot = kind.ordinal
        if (!loaded[slot]) return
        val v = perceptualVolume(volume) * profile.gain
        if (v <= 0f) return
        // Clicks are under ~90 ms, so at most two overlap even when typing very fast; the pool's
        // two-voice limit retires the oldest one rather than letting tails stack up.
        p.play(sampleIds[slot], v, v, 1, 0, 1f)
    }

    fun release() {
        pool?.release()
        pool = null
        loadedProfile = null
        sampleIds.fill(0)
        loaded.fill(false)
    }

    companion object {
        /** Maps a linear slider to amplitude with a squared curve so the slider feels even. */
        fun perceptualVolume(slider: Float): Float {
            val s = slider.coerceIn(0f, 1f)
            return s * s
        }
    }
}

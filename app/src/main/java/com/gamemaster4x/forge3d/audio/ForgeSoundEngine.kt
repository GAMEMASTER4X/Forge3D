package com.gamemaster4x.forge3d.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gamemaster4x.forge3d.R

enum class UiSfx(val rawResId: Int, val volume: Float) {
    TAP(R.raw.sfx_ui_tap, 0.52f),
    TAB(R.raw.sfx_ui_tab, 0.58f),
    PRIMARY(R.raw.sfx_ui_primary, 0.68f),
    MODAL(R.raw.sfx_ui_modal, 0.55f),
    CLOSE(R.raw.sfx_ui_close, 0.48f),
    SHUTTER(R.raw.sfx_ui_shutter, 0.80f),
    DELETE(R.raw.sfx_ui_delete, 0.60f)
}

/**
 * Zero-lag, 100% offline polyphonic UI Sound Engine powered by Android SoundPool.
 * Preloads studio-tuned tactile WAV clips into RAM once for instant (<5ms) response.
 */
object ForgeSoundEngine {
    private const val PREFS_NAME = "forge3d_audio_prefs"
    private const val KEY_SFX_ENABLED = "ui_sfx_enabled"
    private const val MIN_REPEAT_MS = 28L

    private var soundPool: SoundPool? = null
    private val soundIds = HashMap<UiSfx, Int>()
    private val loadedIds = HashSet<Int>()
    private val lastPlayedAt = HashMap<UiSfx, Long>()
    private var appContext: Context? = null

    var isEnabled by mutableStateOf(true)
        private set

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        isEnabled = prefs.getBoolean(KEY_SFX_ENABLED, true)

        if (soundPool != null) return

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()

        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds.add(sampleId)
            }
        }

        soundIds.clear()
        loadedIds.clear()
        UiSfx.entries.forEach { cue ->
            try {
                val id = pool.load(ctx, cue.rawResId, 1)
                soundIds[cue] = id
            } catch (_: Throwable) {
            }
        }
        soundPool = pool
    }

    fun toggleEnabled(): Boolean {
        val next = !isEnabled
        isEnabled = next
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putBoolean(KEY_SFX_ENABLED, next)
            ?.apply()
        if (next) {
            play(UiSfx.TAB)
        }
        return next
    }

    fun play(cue: UiSfx) {
        if (!isEnabled) return
        val pool = soundPool ?: return
        val id = soundIds[cue] ?: return
        if (!loadedIds.contains(id)) return

        val now = SystemClock.elapsedRealtime()
        val prev = lastPlayedAt[cue] ?: 0L
        if (now - prev < MIN_REPEAT_MS) return
        lastPlayedAt[cue] = now

        try {
            pool.play(id, cue.volume, cue.volume, 1, 0, 1.0f)
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            soundPool?.release()
        } catch (_: Throwable) {
        }
        soundPool = null
        soundIds.clear()
        loadedIds.clear()
        lastPlayedAt.clear()
    }
}

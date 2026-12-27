package com.chessheroz.offline

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool

/** Short effects through SoundPool, looping music through one MediaPlayer. Failures only mean silence. */
internal class Sounds(private val context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val effects = mapOf(
        "move" to R.raw.move, "capture" to R.raw.capture, "recapture" to R.raw.recapture, "check" to R.raw.check,
        "castle" to R.raw.castle, "promotion" to R.raw.promotion, "banner" to R.raw.banner, "click" to R.raw.click,
        "victory" to R.raw.victory, "defeat" to R.raw.defeat, "draw" to R.raw.draw, "unlock" to R.raw.unlock
    ).mapValues { (_, id) -> try { pool.load(context, id, 1) } catch (_: Exception) { 0 } }
    private var player: MediaPlayer? = null
    private var track = 0
    private var visible = true
    var effectsOn = true
    var musicOn = true

    fun play(name: String, volume: Float = 1f) {
        val id = effects[name] ?: 0
        if (effectsOn && visible && id != 0) pool.play(id, volume, volume, 1, 0, 1f)
    }

    /** Switches the loop; 0 is silence. Safe to call on every frame. */
    fun music(id: Int, gain: Float = .45f) {
        val wanted = if (musicOn && visible) id else 0
        val level = gain.coerceIn(0f, .8f)
        if (wanted == track) {
            // Raise or lower the same continuous bed as match tension changes.
            try { player?.setVolume(level, level) } catch (_: Exception) { }
            return
        }
        track = wanted
        stopPlayer()
        if (wanted == 0) return
        // Do not talk over the user's own music.
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (manager?.isMusicActive == true) return
        player = try {
            MediaPlayer.create(context, wanted)?.apply { isLooping = true; setVolume(level, level); start() }
        } catch (_: Exception) { null }
    }

    private fun stopPlayer() {
        try { player?.release() } catch (_: Exception) { }
        player = null
    }

    fun pause() { visible = false; music(0) }
    fun resume() { visible = true }
    fun release() { track = 0; stopPlayer(); pool.release() }
}

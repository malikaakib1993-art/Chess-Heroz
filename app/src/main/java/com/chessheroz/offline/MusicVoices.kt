package com.chessheroz.offline

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import java.io.IOException

/** The file of each theme. All seven are different recordings; see tools/music/compose.py. */
internal fun themeFile(theme: Theme): Int = when (theme) {
    Theme.MENU -> R.raw.music_home
    Theme.OPENING -> R.raw.music_opening
    Theme.GAME -> R.raw.music_match
    Theme.TENSION -> R.raw.music_tension
    Theme.BOSS -> R.raw.music_boss
    Theme.VICTORY -> R.raw.music_victory
    Theme.DEFEAT -> R.raw.music_defeat
}

/** Streams one looping file through a MediaPlayer. It loads in the background, so the board never stutters. */
internal class PlayerVoice(context: Context, private val theme: Theme, private val startAt: Int) : MusicVoice {
    private var player: MediaPlayer? = MediaPlayer()
    override var ready = false
        private set
    override var failed = false
        private set

    init {
        try {
            val file = context.resources.openRawResourceFd(themeFile(theme)) ?: throw IOException("Compressed resource")
            file.use {
                player?.apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    setDataSource(it.fileDescriptor, it.startOffset, it.length)
                    isLooping = true
                    setOnPreparedListener { loaded -> if (player === loaded) { if (startAt in 1 until loaded.duration) loaded.seekTo(startAt); ready = true } }
                    setOnErrorListener { _, what, extra -> Log.w("GameMusic", "$theme cannot play: $what $extra"); failed = true; true }
                    prepareAsync()
                }
            }
        } catch (_: Exception) { failed = true }
    }

    private inline fun <T> safely(fallback: T, work: (MediaPlayer) -> T): T =
        try { player?.let(work) ?: fallback } catch (_: IllegalStateException) { failed = true; fallback }

    /** Off by default; "adb shell setprop log.tag.GameMusic DEBUG" shows what plays. */
    private fun note(text: String) { if (Log.isLoggable("GameMusic", Log.DEBUG)) Log.d("GameMusic", "$theme $text") }

    override fun start() = safely(Unit) { it.start(); note("started at $startAt ms, playing=${it.isPlaying}") }
    override fun setVolume(level: Float) = safely(Unit) { it.setVolume(level, level) }
    override fun positionMs(): Int = if (ready && !failed) safely(0) { it.currentPosition } else 0

    override fun release() {
        if (ready) note("released at ${positionMs()} ms")
        ready = false
        try { player?.release() } catch (_: RuntimeException) { }
        player = null
    }
}

package de.andreasnoebel.stickerlink.sound

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import java.io.File
import java.io.IOException

/** Plays one sound at a time. Only for the main thread. */
class SoundPlayer {
    private var player: MediaPlayer? = null

    /** In milliseconds, 0 if nothing is played. */
    val position: Int get() = player?.currentPosition ?: 0

    /** @param onFinished called at the end or after an error, but not after [stop] */
    fun play(file: File, onFinished: () -> Unit = {}) {
        stop()
        val player = MediaPlayer()
        this.player = player
        fun finish() {
            if (this.player !== player) return
            stop()
            onFinished()
        }
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        player.setOnCompletionListener { finish() }
        player.setOnErrorListener { _, what, extra ->
            Log.w(TAG, "Sound could not be played: $what, $extra")
            finish()
            true
        }
        try {
            player.setDataSource(file.path)
            // The files are small and on the device
            player.prepare()
            player.start()
        } catch (e: IOException) {
            Log.w(TAG, "Sound could not be opened", e)
            finish()
        }
    }

    fun stop() {
        player?.release()
        player = null
    }

    private companion object {
        const val TAG = "SoundPlayer"
    }
}

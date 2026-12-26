package com.github.jvsena42.loopky.ui.study

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import com.github.jvsena42.loopky.R

/** The same short correct-answer chime for speech and typing, at the user's media volume. */
internal class SpeakChimePlayer(private val context: Context) {
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val pool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(attributes)
        .build()
    private var ready = false
    private var loadFailed = false
    private var pending = false
    private var released = false
    private var fallback: MediaPlayer? = null
    private var soundId = 0

    init {
        pool.setOnLoadCompleteListener { _, id, status ->
            if (!released && id == soundId) {
                ready = status == 0
                loadFailed = !ready
                if (pending) {
                    pending = false
                    play()
                }
            }
        }
        soundId = pool.load(context, R.raw.speak_correct, 1)
        loadFailed = soundId == 0
    }

    fun play() {
        if (released) return
        if (!ready && !loadFailed) {
            pending = true
            return
        }
        if (ready && pool.play(soundId, 1f, 1f, 1, 0, 1f) != 0) return
        // A failed SoundPool load/stream must not silently drop the success feedback.
        runCatching {
            val player = fallback ?: MediaPlayer.create(
                context, R.raw.speak_correct, attributes, 0
            ).also { fallback = it }
            player?.let { it.seekTo(0); it.start() }
        }
    }

    fun release() {
        released = true
        pending = false
        pool.setOnLoadCompleteListener(null)
        pool.release()
        fallback?.release()
        fallback = null
    }
}

package uz.mindprotocol

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

class GameAudioManager(private val context: Context) {

    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) pauseMusic() else resumeMusic()
        }

    var sfxEnabled: Boolean = true

    private var musicVolume: Float = 1f
    private var sfxVolume: Float = 1f

    private var mediaPlayer: MediaPlayer? = null
    private var soundPool: SoundPool? = null
    private val soundIds = mutableMapOf<Int, Int>()
    private var initialized = false

    fun init() {
        if (initialized) return

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attributes)
            .build()

        initialized = true
    }

    fun startMusic() {
        if (!initialized) init()
        if (!musicEnabled) return

        if (mediaPlayer == null) {
            mediaPlayer = MediaPlayer.create(context, R.raw.mind_ambient)?.apply {
                isLooping = true
                setVolume(musicVolume, musicVolume)
            }
        }

        mediaPlayer?.let {
            if (!it.isPlaying) it.start()
        }
    }

    fun pauseMusic() {
        mediaPlayer?.let {
            if (it.isPlaying) it.pause()
        }
    }

    fun resumeMusic() {
        if (!musicEnabled) return
        startMusic()
    }

    fun setMusicVolume(value: Float) {
        musicVolume = value.coerceIn(0f, 1f)
        mediaPlayer?.setVolume(musicVolume, musicVolume)
    }

    fun setSfxVolume(value: Float) {
        sfxVolume = value.coerceIn(0f, 1f)
    }

    /*
     * The property musicEnabled already generates a JVM setter named
     * setMusicEnabled(Boolean). Give this convenience method another JVM name
     * to avoid a Platform declaration clash while keeping MainActivity API.
     */
    @JvmName("setMusicEnabledExplicit")
    fun setMusicEnabled(value: Boolean) {
        musicEnabled = value
    }

    @JvmName("setSfxEnabledExplicit")
    fun setSfxEnabled(value: Boolean) {
        sfxEnabled = value
    }

    fun play(resourceId: Int) {
        if (!initialized || !sfxEnabled) return

        val pool = soundPool ?: return
        val soundId = soundIds[resourceId] ?: run {
            val id = pool.load(context, resourceId, 1)
            soundIds[resourceId] = id
            id
        }

        pool.play(soundId, sfxVolume, sfxVolume, 1, 0, 1f)
    }

    fun release() {
        mediaPlayer?.let {
            try {
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        mediaPlayer = null

        soundPool?.release()
        soundPool = null
        soundIds.clear()
        initialized = false
    }
}

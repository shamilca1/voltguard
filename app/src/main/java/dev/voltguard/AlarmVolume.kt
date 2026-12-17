package dev.voltguard

import android.media.AudioManager
import android.media.AudioManager.STREAM_ALARM

interface AlarmLevel {
    val maximum: Int
    var level: Int
    val muted: Boolean
}

class SystemAlarmLevel(private val audio: AudioManager) : AlarmLevel {
    override val maximum get() = audio.getStreamMaxVolume(STREAM_ALARM)
    override var level: Int
        get() = audio.getStreamVolume(STREAM_ALARM)
        set(value) = audio.setStreamVolume(STREAM_ALARM, value, 0)
    override val muted get() = audio.isStreamMute(STREAM_ALARM)
}

// One snapshot per protection session, including reconnects and playback retries.
class AlarmVolume(private val audio: AlarmLevel) {
    private var original: Int? = null

    fun begin(): Boolean = runCatching {
        if (original == null) original = audio.level
        enforce()
    }.getOrDefault(false)

    fun enforce(): Boolean = runCatching {
        if (original == null) return false
        val max = audio.maximum
        if (max <= 0) return false
        if (audio.level != max || audio.muted) audio.level = max
        audio.level == max && !audio.muted
    }.getOrDefault(false)

    fun restore(): Boolean {
        val saved = original ?: return true
        original = null
        return runCatching {
            if (audio.level != saved) audio.level = saved
            audio.level == saved
        }.getOrDefault(false)
    }
}

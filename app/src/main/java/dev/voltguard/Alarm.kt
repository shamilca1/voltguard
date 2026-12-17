package dev.voltguard

import android.content.Context
import android.hardware.camera2.*
import android.media.*
import android.os.*
import kotlin.math.*

class AlarmController(private val context: Context, private val options: Options) {
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private var track: AudioTrack? = null
    private var lock: PowerManager.WakeLock? = null
    private var torch: String? = null
    private var lit = false
    private var vibrating = false
    private val blink = object : Runnable {
        override fun run() {
            val id = torch ?: return
            runCatching {
                context.system<CameraManager>().setTorchMode(id, !lit)
                lit = !lit
                handler.postDelayed(this, 700)
            }
        }
    }

    fun prepare() {
        val rate = 24000
        var angle = 0.0
        val samples = ShortArray(rate) { i ->
            val t = i.toDouble() / rate
            val hz = if (options.pulse) (if (i / 3000 % 2 == 0) 880 else 1320)
                else (720 + 900 * (1 - abs(2*t - 1))).toInt()
            angle += 2 * PI * hz / rate
            (24500 * sin(angle) + 6500 * sin(3 * angle)).toInt().toShort()
        }
        val output = AudioTrack.Builder().setAudioAttributes(attributes)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.size * 2).build()
        track = output
        check(output.write(samples, 0, samples.size) == samples.size)
        check(output.setLoopPoints(0, samples.size, -1) == AudioTrack.SUCCESS)
        check(output.setVolume(options.volume) == AudioTrack.SUCCESS)
        context.system<AudioManager>().getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?.let { output.setPreferredDevice(it) }
        if (options.flash) {
            val cameras = context.system<CameraManager>()
            torch = cameras.cameraIdList.firstOrNull {
                cameras.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true
            }
            check(torch != null)
        }
    }

    fun play(): Boolean {
        val started = runCatching {
            val output = checkNotNull(track)
            output.play()
            check(output.playState == AudioTrack.PLAYSTATE_PLAYING)
        }.isSuccess
        runCatching {
            lock = context.system<PowerManager>().newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoltGuard:Alarm")
            lock?.acquire()
        }
        if (options.vibrate) runCatching {
            val pattern = VibrationEffect.createWaveform(longArrayOf(0,450,180,450,500),0)
            val vibrator = context.system<Vibrator>()
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(pattern, VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_ALARM).build())
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, attributes)
            }
            vibrating = true
        }
        if (torch != null) handler.post(blink)
        return started
    }

    fun close() {
        handler.removeCallbacksAndMessages(null)
        track?.release()
        track = null
        if (vibrating) runCatching { context.system<Vibrator>().cancel() }
        if (lit) torch?.let { runCatching { context.system<CameraManager>().setTorchMode(it,false) } }
        if (lock?.isHeld == true) lock?.release()
    }
}

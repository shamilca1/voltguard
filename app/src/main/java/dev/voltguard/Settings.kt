package dev.voltguard

import android.Manifest
import android.app.*
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.*
import android.media.AudioManager
import android.os.Build

inline fun <reified T> Context.system() = checkNotNull(getSystemService(T::class.java))
fun Context.granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

data class Options(
    val delay: Int = 3, val pulse: Boolean = false, val volume: Float = 1f,
    val vibrate: Boolean = true, val flash: Boolean = false, val credentialsOnly: Boolean = false
) {
    val methods get() = DEVICE_CREDENTIAL or (if (credentialsOnly) 0 else BIOMETRIC_STRONG)
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    fun read() = Options(prefs.getInt("delay", 3), prefs.getBoolean("pulse", false),
        prefs.getFloat("volume", 1f), prefs.getBoolean("vibrate", true),
        prefs.getBoolean("flash", false), prefs.getBoolean("credential", false))
    fun save(o: Options) = prefs.edit().putInt("delay", o.delay).putBoolean("pulse", o.pulse)
        .putFloat("volume", o.volume).putBoolean("vibrate", o.vibrate)
        .putBoolean("flash", o.flash).putBoolean("credential", o.credentialsOnly).apply()
}

const val CHANNEL = "guard"
fun Context.problem(o: Options): String? {
    val notifications = system<NotificationManager>()
    val audio = system<AudioManager>()
    return when {
        !system<KeyguardManager>().isDeviceSecure ||
            system<BiometricManager>().canAuthenticate(o.methods) != BiometricManager.BIOMETRIC_SUCCESS ->
            "Set a device PIN, pattern or password in Security settings."
        Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS) ||
            !notifications.areNotificationsEnabled() ||
            notifications.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE ->
            "Enable VoltGuard and monitoring notifications in Android settings."
        audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0 || audio.isStreamMute(AudioManager.STREAM_ALARM) ->
            "Raise the system alarm volume in Sound settings."
        notifications.currentInterruptionFilter !in listOf(NotificationManager.INTERRUPTION_FILTER_ALL,
            NotificationManager.INTERRUPTION_FILTER_ALARMS) -> "Turn off Do Not Disturb or select Alarms only."
        audio.mode != AudioManager.MODE_NORMAL -> "End the call or other audio session and retry."
        o.flash && !granted(Manifest.permission.CAMERA) -> "Allow camera access or switch off flashlight."
        else -> null
    }
}

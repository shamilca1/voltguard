package dev.voltguard

import android.app.*
import android.content.*
import android.os.*
import kotlinx.coroutines.flow.MutableStateFlow

object Session {
    val state = MutableStateFlow(Guard())
    var service: GuardService? = null
    var pending = false
    fun fail(reason: String) {
        pending = false
        state.value = state.value.copy(phase = Phase.Unavailable, message = reason)
    }
}

class GuardService : Service() {
    private val state = Session.state
    private val timer = Handler(Looper.getMainLooper())
    private val monitor: ConnectionMonitor by lazy { PowerMonitor(this) {
        if (state.value.phase != Phase.Alarm) fail("Power readings unavailable. Reopen the app.")
    } }
    private var alarm: AlarmController? = null
    private lateinit var options: Options
    private var ended = false
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Session.service === this && !ended) return START_NOT_STICKY
        if (!Session.pending) {
            stopSelf()
            return START_NOT_STICKY
        }
        ended = false
        Session.service = this
        Session.pending = false
        try {
            startForeground(1, notice("Checking protection"))
            options = Settings(this).read()
            problem(options)?.let { return fail(it) }
            alarm = AlarmController(this, options)
            alarm!!.prepare()
            state.value = Guard(connection = monitor.read()).idle().arm(options.delay)
            monitor.start(::receive)
            if (!ended) tick()
        } catch (_: Exception) {
            fail("Could not start monitoring or prepare the alarm. Check permissions, disable flash and retry.")
        }
        return START_NOT_STICKY
    }

    private fun tick() {
        val current = state.value
        if (current.phase != Phase.Arming) return
        if (current.seconds > 0) {
            timer.postDelayed({
                state.value = state.value.copy(seconds = current.seconds - 1)
                tick()
            }, 1000)
            return
        }
        try {
            receive(monitor.read())
            if (ended) return
            problem(options)?.let { fail(it); return }
            update("Protection active")
            state.value = state.value.activate(SystemClock.elapsedRealtime())
        } catch (_: Exception) {
            fail("Monitoring failed. Check system settings and retry.")
        }
    }

    private fun receive(c: Connection) {
        if (ended) return
        val before = state.value
        val next = before.signal(c)
        state.value = next
        if (!next.running) finishSession()
        else if (next.phase == Phase.Alarm && before.phase != Phase.Alarm) {
            if (alarm?.play() != true) {
                state.value = next.copy(message = "Audio failed. Check the phone immediately.")
                retrySound()
            }
            runCatching { update("Charger disconnected · Tap to authenticate") }
        }
    }

    private fun retrySound() {
        timer.postDelayed({
            val replacement = AlarmController(this, options.copy(flash = false))
            alarm?.close()
            alarm = replacement
            if (runCatching { replacement.prepare(); replacement.play() }.getOrDefault(false))
                state.value = state.value.copy(message = "")
            else retrySound()
        }, 1500)
    }

    fun stop(authenticated: Boolean, expected: Phase) {
        if (Session.service !== this || state.value.phase != expected) return
        state.value = state.value.stop(authenticated)
        if (!state.value.running) finishSession()
    }

    private fun notice(title: String) = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.mark).setContentTitle(title).setContentText("VoltGuard • Charger monitoring")
        .setOngoing(true).setForegroundServiceBehaviorCompat()
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)).build()

    private fun Notification.Builder.setForegroundServiceBehaviorCompat() = apply {
        if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
    }
    private fun update(title: String) = system<NotificationManager>().notify(1, notice(title))
    private fun fail(reason: String): Int {
        Session.fail(reason)
        finishSession()
        return START_NOT_STICKY
    }
    private fun finishSession() {
        ended = true
        timer.removeCallbacksAndMessages(null)
        runCatching { monitor.close() }
        alarm?.close()
        alarm = null
        Session.service = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() {
        if (Session.service === this) fail("Monitoring stopped. Check battery restrictions and retry.")
        super.onDestroy()
    }
}

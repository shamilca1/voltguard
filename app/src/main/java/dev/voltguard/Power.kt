package dev.voltguard

import android.content.*
import android.os.BatteryManager

interface ConnectionMonitor {
    fun read(): Connection
    fun start(onChange: (Connection) -> Unit)
    fun close()
}

fun Intent.connection(): Connection {
    val plugged = getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
    check(plugged >= 0) { "Power status missing. Reopen VoltGuard." }
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return Connection(plugged != 0, if (level >= 0 && scale > 0) level * 100 / scale else -1)
}

class PowerMonitor(private val context: Context, private val failure: () -> Unit) : ConnectionMonitor {
    private val battery = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    override fun read() = checkNotNull(context.registerReceiver(null, battery)).connection()
    private var receiver: BroadcastReceiver? = null
    override fun start(onChange: (Connection) -> Unit) {
        val listener = object : BroadcastReceiver() {
            override fun onReceive(c: Context, event: Intent) {
                // Preserve the unplug edge even when the sticky snapshot already shows reconnection.
                val snapshot = runCatching {
                    if (event.action == Intent.ACTION_BATTERY_CHANGED) event.connection() else read()
                }.getOrNull()
                if (event.action == Intent.ACTION_POWER_DISCONNECTED)
                    onChange(Connection(false, snapshot?.percent ?: -1))
                if (snapshot == null) failure() else onChange(snapshot)
            }
        }
        context.registerReceiver(listener, IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        })
        receiver = listener
        onChange(read())
    }
    override fun close() {
        receiver?.let { context.unregisterReceiver(it) }
        receiver = null
    }
}

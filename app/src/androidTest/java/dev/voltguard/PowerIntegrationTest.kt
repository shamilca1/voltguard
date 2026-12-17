package dev.voltguard

import android.content.Intent
import android.os.BatteryManager.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PowerIntegrationTest {
    @Test fun batteryBroadcastToAlarm() {
        for (type in listOf(BATTERY_PLUGGED_AC, BATTERY_PLUGGED_USB, BATTERY_PLUGGED_WIRELESS)) {
            val event = Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(EXTRA_LEVEL, 200)
                .putExtra(EXTRA_SCALE, 200).putExtra(EXTRA_STATUS, BATTERY_STATUS_FULL)
                .putExtra(EXTRA_PLUGGED, type)
            val live = Guard().signal(event.connection()).arm(0).activate(1)
            assertEquals(100, live.connection.percent)
            event.putExtra(EXTRA_STATUS, BATTERY_STATUS_NOT_CHARGING)
            assertEquals(live, live.signal(event.connection()))
            val alarm = live.signal(event.putExtra(EXTRA_PLUGGED, 0).connection())
            assertEquals(Phase.Alarm, alarm.signal(event.putExtra(EXTRA_PLUGGED, type).connection()).phase)
        }
    }

    @Test fun registerRealMonitorAndPrepareAudioWithoutPlayback() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val monitor = PowerMonitor(ctx) { fail("Power monitor error") }
        val controller = AlarmController(ctx, Options())
        try {
            var result: Connection? = null
            monitor.start { result = it }
            assertTrue(result!!.percent in 0..100)
            controller.prepare()
        } finally {
            monitor.close()
            controller.close()
        }
    }
}

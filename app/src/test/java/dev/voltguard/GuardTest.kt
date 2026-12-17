package dev.voltguard

import org.junit.Assert.*
import org.junit.Test

class GuardTest {
    private val connected = Connection(true, 100)
    private val lost = Connection(false, 100)
    private val ready = Guard().signal(connected)
    private val live = ready.arm(0).activate(42)

    @Test fun unpluggedCannotArm() {
        assertEquals(Phase.Disconnected, Guard().signal(lost).arm(0).activate(12).phase)
    }
    @Test fun delayIsCancellableAndLossCancels() {
        for (delay in listOf(3,5,10)) {
            val arming = ready.arm(delay)
            assertEquals(Phase.Arming, arming.activate(33).phase)
            assertEquals(ready, arming.stop(false))
            assertEquals(Phase.Disconnected, arming.signal(lost).phase)
            assertEquals(Phase.Ready, arming.signal(lost).signal(connected).phase)
        }
    }
    @Test fun chargeLimitsDoNotTrip() {
        assertEquals(Phase.Protected, live.phase)
        for (percent in 0..100)
            assertEquals(Phase.Protected, live.signal(Connection(true, percent)).phase)
    }
    @Test fun immediateUnplugAndBounceLatch() {
        var guard = live.signal(lost)
        assertEquals(Phase.Alarm, guard.phase)
        repeat(50) {
            guard = guard.signal(connected).signal(lost).signal(connected)
            assertEquals(Phase.Alarm, guard.phase)
        }
        assertEquals(ready, guard.stop(true))
    }
    @Test fun authenticationRequired() {
        assertEquals(live, live.stop(false))
        assertEquals(ready, live.stop(true))
        val alarm = live.signal(lost)
        assertEquals(alarm, alarm.stop(false))
        assertEquals(Phase.Disconnected, alarm.stop(true).phase)
    }
    @Test fun failureCannotSelfArm() {
        val failure = live.copy(phase = Phase.Unavailable)
        assertEquals(Phase.Unavailable, failure.signal(connected).arm(0).activate(49).phase)
    }
}

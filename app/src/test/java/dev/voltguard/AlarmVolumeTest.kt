package dev.voltguard

import org.junit.Assert.*
import org.junit.Test

class AlarmVolumeTest {
    private class FakeAlarm(initial: Int) : AlarmLevel {
        override val maximum = 7
        var writes = 0
        var blocked = false
        var ignored = false
        override var level = initial
            set(value) {
                writes++
                if (blocked) throw SecurityException()
                if (!ignored) field = value
            }
        override val muted get() = level == 0
    }

    @Test fun reapplyThroughUnplugAndRestoreOnce() {
        val audio = FakeAlarm(3)
        val session = AlarmVolume(audio)
        assertTrue(session.begin())
        assertEquals(7, audio.level)
        for (level in listOf(2, 0, 6)) {
            audio.level = level
            assertTrue(session.enforce())
            assertEquals(7, audio.level)
        }
        assertTrue(session.restore())
        assertEquals(3, audio.level)
        audio.level = 1
        assertFalse(session.enforce())
        assertTrue(session.restore())
        assertEquals(1, audio.level)
    }

    @Test fun countdownCancellationLeavesVolumeAlone() {
        val audio = FakeAlarm(2)
        val session = AlarmVolume(audio)
        assertTrue(session.restore())
        assertEquals(0, audio.writes)
    }

    @Test fun originalMuteRestored() {
        val audio = FakeAlarm(0)
        val session = AlarmVolume(audio)
        assertTrue(session.begin())
        assertFalse(audio.muted)
        assertTrue(session.restore())
        assertTrue(audio.muted)
    }

    @Test fun noRedundantWrites() {
        val audio = FakeAlarm(7)
        val session = AlarmVolume(audio)
        assertTrue(session.begin())
        repeat(5) { assertTrue(session.enforce()) }
        assertTrue(session.restore())
        assertEquals(0, audio.writes)
    }

    @Test fun ignoredOrDeniedChangesAreReported() {
        val audio = FakeAlarm(2)
        val session = AlarmVolume(audio)
        audio.ignored = true
        assertFalse(session.begin())
        audio.ignored = false
        audio.blocked = true
        assertFalse(session.enforce())
        audio.blocked = false
        assertTrue(session.enforce())
        audio.blocked = true
        assertFalse(session.restore())
    }
}

package tenbis.app.work

import tenbis.core.IsraelZone
import tenbis.core.Settings
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SchedulerTest {
    private fun at(day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 11, day, hour, minute, 0, 0, IsraelZone)

    @Test
    fun `delay runs to the next occurrence of the time`() {
        assertEquals(Duration.ofHours(2), Scheduler.delayUntil(12 * 60, at(11, 10)))
        assertEquals(Duration.ofHours(23), Scheduler.delayUntil(12 * 60, at(11, 13)))
        assertEquals(Duration.ofHours(24), Scheduler.delayUntil(12 * 60, at(11, 12)))
        assertEquals(Duration.ofMinutes(195), Scheduler.delayUntil(3 * 60 + 15, at(11, 0)))
    }

    @Test
    fun `a reminder that did not run is noticed an hour after its time, on budget days only`() {
        val settings = Settings()
        // 11.11.2026 is a Wednesday, 13.11 a Friday.
        assertTrue(Scheduler.reminderMissedToday(null, settings, at(11, 14)))
        assertTrue(Scheduler.reminderMissedToday("2026-11-10", settings, at(11, 14)))
        assertFalse(Scheduler.reminderMissedToday("2026-11-11", settings, at(11, 14)))
        assertFalse(Scheduler.reminderMissedToday(null, settings, at(11, 12, 30)))
        assertFalse(Scheduler.reminderMissedToday(null, settings, at(13, 14)))
        assertFalse(Scheduler.reminderMissedToday(null, settings.copy(reminderEnabled = false), at(11, 14)))
    }
}

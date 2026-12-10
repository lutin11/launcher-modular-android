package io.github.lutin11.launchermodular.ui

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What: the start proposed by the calendar add button, `defaultCalendarSlot`.
 *
 * How: call the helper with an injected clock, for the today and for another
 * displayed day, including a minute past the last slot of the day.
 *
 * Expected: the today rounds down to the current half-hour, another day
 * starts at 9:00, and a late minute clamps to 23:30 so the proposed slot
 * always leaves room for the default duration inside the day.
 *
 * Why: the helper is new UI logic without a test; a wrong rounding would
 * silently open the create dialog on the wrong start time.
 */
class DefaultCalendarSlotTest {

    private val today = LocalDate.now()

    @Test
    fun `the today rounds down to the current half-hour`() {
        val slot = defaultCalendarSlot(today, LocalTime.of(10, 47))
        assertEquals(today, slot.day)
        assertEquals(10 * 60 + 30, slot.startMinutes)
    }

    @Test
    fun `another displayed day starts at nine`() {
        val slot = defaultCalendarSlot(today.plusDays(3), LocalTime.of(21, 5))
        assertEquals(today.plusDays(3), slot.day)
        assertEquals(9 * 60, slot.startMinutes)
    }

    @Test
    fun `a minute past the last slot clamps to the last half-hour`() {
        val slot = defaultCalendarSlot(today, LocalTime.of(23, 55))
        assertEquals(23 * 60 + 30, slot.startMinutes)
    }
}

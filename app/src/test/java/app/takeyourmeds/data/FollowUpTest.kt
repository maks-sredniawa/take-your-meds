package app.takeyourmeds.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * The Follow-up inside `nextReminderTime` and `dosesToPost` (`docs/phase-2.md` §2). Fails toward one
 * for a Dose already answered, which invites a second dose, or for a Time the user removed.
 */
class FollowUpTest {
    private val none = emptyList<Pair<String, LocalDateTime>>()
    private val tomorrow = DAY.plusDays(1)

    private fun next(
        now: Instant,
        vararg schedules: ScheduleEntity,
        records: List<DoseRecordEntity> = emptyList(),
        snoozes: List<SnoozeEntity> = emptyList(),
    ) = nextReminderTime(now, WARSAW, schedules.toList(), records, snoozes)

    private fun posted(
        armedFor: Instant,
        now: Instant,
        vararg schedules: ScheduleEntity,
        records: List<DoseRecordEntity> = emptyList(),
        snoozes: List<SnoozeEntity> = emptyList(),
    ) = dosesToPost(armedFor, now, WARSAW, schedules.toList(), records, snoozes).map { it.medicineId to it.scheduledAt }

    @Test
    fun `it comes thirty minutes after the Reminder time`() {
        assertEquals(Duration.ofMinutes(30), FOLLOW_UP_AFTER)
    }

    @Test
    fun `armed once the Reminder has fired, posted at its time, then gone`() {
        val nine = schedule("a", "09:00")

        assertEquals(instant(9, 30), next(instant(9), nine))
        assertEquals(listOf("a" to at(9)), posted(instant(9, 30), instant(9, 30), nine))
        assertEquals(instant(9, day = tomorrow), next(instant(9, 30), nine))
    }

    @Test
    fun `none for an answered Dose, Taken or Skipped`() {
        for (answer in DoseAnswer.entries) {
            val records = listOf(taken("a", at(9)).copy(answer = answer))

            assertEquals(instant(9, day = tomorrow), next(instant(9, 5), schedule("a", "09:00"), records = records))
            assertEquals(none, posted(instant(9, 30), instant(9, 30), schedule("a", "09:00"), records = records))
        }
    }

    @Test
    fun `neither armed nor posted at or after the same Medicine's next Dose`() {
        for (nextTime in listOf("09:20", "09:30")) {
            val twice = schedule("a", "09:00", nextTime)
            val nextDose = DAY.atTime(java.time.LocalTime.parse(nextTime))

            assertEquals(nextDose.atZone(WARSAW).toInstant(), next(instant(9), twice))
            assertEquals(
                nextDose.plusMinutes(30).atZone(WARSAW).toInstant(),
                next(nextDose.atZone(WARSAW).toInstant(), twice),
            )
            assertEquals(false, "a" to at(9) in posted(instant(9, 30), instant(9, 30), twice))
        }
        assertEquals(instant(9, 30), next(instant(9), schedule("a", "09:00", "09:31")))
    }

    @Test
    fun `another Medicine's Dose in between ends nothing`() {
        assertEquals(instant(9, 30), next(instant(9, 20), schedule("a", "09:00"), schedule("b", "09:20")))
    }

    @Test
    fun `none once its Time is removed or moved`() {
        val old = schedule("a", "09:00", "21:00", until = at(9, 10))
        val removed = arrayOf(old, schedule("a", "21:00", from = at(9, 10)))
        val moved = arrayOf(old, schedule("a", "10:00", "21:00", from = at(9, 10)))

        assertEquals(instant(21), next(instant(9, 10), *removed))
        assertEquals(none, posted(instant(9, 30), instant(9, 30), *removed))
        assertEquals(instant(10), next(instant(9, 10), *moved))
        assertEquals(none, posted(instant(9, 30), instant(9, 30), *moved))
        assertEquals(null, next(instant(9, 10), schedule("a", "09:00", until = at(9, 10))))
    }

    @Test
    fun `still one when another Time is added`() {
        val added =
            arrayOf(schedule("a", "09:00", until = at(9, 10)), schedule("a", "09:00", "21:00", from = at(9, 10)))

        assertEquals(instant(9, 30), next(instant(9, 10), *added))
        assertEquals(listOf("a" to at(9)), posted(instant(9, 30), instant(9, 30), *added))
    }

    @Test
    fun `a pending Snooze outlives the removal of its Time, without a Follow-up`() {
        val removed = schedule("a", "09:00", until = at(9, 10))
        val snoozes = listOf(SnoozeEntity("a", at(9), instant(9, 15)))

        assertEquals(instant(9, 15), next(instant(9, 10), removed, snoozes = snoozes))
        assertEquals(listOf("a" to at(9)), posted(instant(9, 15), instant(9, 15), removed, snoozes = snoozes))
        assertEquals(null, next(instant(9, 15), removed, snoozes = snoozes))
    }

    @Test
    fun `a Snooze moves it, and one tapped on the Follow-up earns another`() {
        val nine = schedule("a", "09:00")
        val snoozed = listOf(SnoozeEntity("a", at(9), instant(9, 20)))

        assertEquals(none, posted(instant(9, 30), instant(9, 30), nine, snoozes = snoozed))
        assertEquals(instant(9, 50), next(instant(9, 20), nine, snoozes = snoozed))
        assertEquals(listOf("a" to at(9)), posted(instant(9, 50), instant(9, 50), nine, snoozes = snoozed))

        val again = listOf(SnoozeEntity("a", at(9), instant(10, 5)))
        assertEquals(instant(10, 35), next(instant(10, 5), nine, snoozes = again))
    }

    @Test
    fun `a Snooze that ends at or after the next Dose arms and posts nothing`() {
        val twice = schedule("a", "09:00", "10:00")

        for (end in listOf(instant(10), instant(10, 5))) {
            val snoozes = listOf(SnoozeEntity("a", at(9), end))
            assertEquals(instant(10), next(instant(9, 55), twice, snoozes = snoozes))
            assertEquals(instant(10, 30), next(instant(10), twice, snoozes = snoozes))
            assertEquals(false, "a" to at(9) in posted(end, end, twice, snoozes = snoozes))
        }
        val justBefore = listOf(SnoozeEntity("a", at(9), instant(9, 59)))
        assertEquals(instant(9, 59), next(instant(9, 55), twice, snoozes = justBefore))
    }

    @Test
    fun `a window covering both times posts the Dose once`() {
        assertEquals(listOf("a" to at(9)), posted(instant(9), instant(9, 40), schedule("a", "09:00")))
    }

    @Test
    fun `it crosses midnight, and the next day's first Dose ends it there too`() {
        val late = at(23, 45, day = DAY.minusDays(1))

        assertEquals(instant(0, 15), next(instant(0, 1), schedule("a", "23:45")))
        assertEquals(listOf("a" to late), posted(instant(0, 15), instant(0, 15), schedule("a", "23:45")))
        assertEquals(instant(0, 10), next(instant(0, 1), schedule("a", "00:10", "23:45")))
        assertEquals(instant(0, 40), next(instant(0, 10), schedule("a", "00:10", "23:45")))
    }

    @Test
    fun `thirty minutes stay thirty across both clock changes`() {
        val from = at(0, day = LocalDate.of(2026, 1, 1))
        val beforeSpring = schedule("a", "01:45", from = from)
        val springNow = instant(1, 45, LocalDate.of(2026, 3, 29))
        assertEquals(instant(3, 15, LocalDate.of(2026, 3, 29)), next(springNow, beforeSpring))

        val beforeAutumn = schedule("a", "02:45", from = from)
        val autumnNow = Instant.parse("2026-10-25T00:45:00Z")
        assertEquals(Instant.parse("2026-10-25T01:15:00Z"), next(autumnNow, beforeAutumn))
    }
}

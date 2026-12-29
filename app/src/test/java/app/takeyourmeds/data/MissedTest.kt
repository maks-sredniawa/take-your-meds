package app.takeyourmeds.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * `stateAt`'s Missed and `dosesOnToday` (`docs/phase-2.md` §3). Fails toward a Dose called Missed
 * while its Reminder is still coming, or Due beside the next one, which invites a second dose.
 */
class MissedTest {
    private val yesterday = DAY.minusDays(1)

    private fun derived(
        vararg schedules: ScheduleEntity,
        records: List<DoseRecordEntity> = emptyList(),
        snoozes: List<SnoozeEntity> = emptyList(),
        day: LocalDate = DAY,
        zone: ZoneId = WARSAW,
    ) = dosesFrom(day.minusDays(1), day, zone, schedules.toList(), records, snoozes)

    private fun List<Dose>.stateOf(
        scheduledAt: LocalDateTime,
        now: Instant,
        medicineId: String = "a",
    ) = stateAt(single { it.key == DoseKey(medicineId, scheduledAt) }, now, this)

    @Test
    fun `Due just inside the bound and Missed at it`() {
        val doses = derived(schedule("a", "09:00"))

        assertEquals(DoseState.Due, doses.stateOf(at(9), instant(10, 59, second = 59)))
        assertEquals(DoseState.Missed, doses.stateOf(at(9), instant(11)))
        assertEquals(DoseState.Missed, doses.stateOf(at(9), instant(23, 59)))
    }

    @Test
    fun `Missed once the same Medicine's next Dose is reached, answered or not`() {
        val twice = schedule("a", "09:00", "10:00")

        for (records in listOf(emptyList(), listOf(taken("a", at(10))))) {
            val doses = derived(twice, records = records)
            assertEquals(DoseState.Due, doses.stateOf(at(9), instant(9, 59, second = 59)))
            assertEquals(DoseState.Missed, doses.stateOf(at(9), instant(10)))
        }
    }

    @Test
    fun `another Medicine's next Dose does not make it Missed`() {
        val doses = derived(schedule("a", "09:00"), schedule("b", "09:30"))

        assertEquals(DoseState.Due, doses.stateOf(at(9), instant(9, 45)))
    }

    @Test
    fun `a Dose just before midnight is Missed at the next day's first`() {
        val doses = derived(schedule("a", "00:10", "23:30"))
        val lateLastNight = at(23, 30, day = yesterday)

        assertEquals(DoseState.Due, doses.stateOf(lateLastNight, instant(0, 9)))
        assertEquals(DoseState.Missed, doses.stateOf(lateLastNight, instant(0, 10)))
    }

    @Test
    fun `measured from a Snooze's end, and Due again when a Missed Dose is snoozed`() {
        val doses = derived(schedule("a", "09:00"), snoozes = listOf(SnoozeEntity("a", at(9), instant(12, 10))))

        assertEquals(DoseState.Due, doses.stateOf(at(9), instant(12)))
        assertEquals(DoseState.Due, doses.stateOf(at(9), instant(14, 9)))
        assertEquals(DoseState.Missed, doses.stateOf(at(9), instant(14, 10)))
    }

    @Test
    fun `a pending Snooze does not keep it Due past the next Dose`() {
        val doses =
            derived(schedule("a", "09:00", "10:00"), snoozes = listOf(SnoozeEntity("a", at(9), instant(10, 5))))

        assertEquals(DoseState.Due, doses.stateOf(at(9), instant(9, 59)))
        assertEquals(DoseState.Missed, doses.stateOf(at(9), instant(10)))
    }

    @Test
    fun `an answer outranks both ends`() {
        val answers =
            listOf(
                taken("a", at(9)) to DoseState.Taken,
                taken("a", at(9)).copy(answer = DoseAnswer.Skipped) to DoseState.Skipped,
            )

        for ((record, state) in answers) {
            val doses = derived(schedule("a", "09:00", "10:00"), records = listOf(record))
            assertEquals(state, doses.stateOf(at(9), instant(12)))
        }
    }

    @Test
    fun `two hours stay two hours across both clock changes`() {
        val springForward = LocalDate.of(2026, 3, 29)
        val fallBack = LocalDate.of(2026, 10, 25)
        val from = at(0, day = LocalDate.of(2026, 1, 1))

        val spring = derived(schedule("a", "01:30", from = from), day = springForward)
        assertEquals(DoseState.Due, spring.stateOf(at(1, 30, springForward), instant(4, 29, springForward)))
        assertEquals(DoseState.Missed, spring.stateOf(at(1, 30, springForward), instant(4, 30, springForward)))

        val autumn = derived(schedule("a", "01:30", from = from), day = fallBack)
        assertEquals(
            DoseState.Due,
            autumn.stateOf(at(1, 30, fallBack), Instant.parse("2026-10-25T01:29:59Z")),
        )
        assertEquals(DoseState.Missed, autumn.stateOf(at(1, 30, fallBack), Instant.parse("2026-10-25T01:30:00Z")))
    }

    @Test
    fun `a Time the clock skips past the next Dose goes straight to Missed`() {
        val springForward = LocalDate.of(2026, 3, 29)
        val doses =
            derived(schedule("a", "02:30", "03:00", from = at(0, day = LocalDate.of(2026, 1, 1))), day = springForward)
        val skipped = at(2, 30, springForward)

        assertEquals(DoseState.Upcoming, doses.stateOf(skipped, instant(3, 29, springForward)))
        assertEquals(DoseState.Missed, doses.stateOf(skipped, instant(3, 30, springForward)))
    }

    @Test
    fun `flown west with a Snooze already over, a Dose is Due at its Time there, not Missed`() {
        val newYork = ZoneId.of("America/New_York")
        val snooze = SnoozeEntity("a", at(9), instant(9, 10))
        val doses = derived(schedule("a", "09:00"), snoozes = listOf(snooze), zone = newYork)
        val nineThere = instant(9, zone = newYork)

        assertEquals(DoseState.Upcoming, doses.stateOf(at(9), nineThere.minusSeconds(1)))
        assertEquals(DoseState.Due, doses.stateOf(at(9), nineThere))
        assertEquals(
            nineThere,
            nextReminderTime(
                instant(9, 11),
                newYork,
                listOf(schedule("a", "09:00")),
                emptyList(),
                listOf(snooze),
            ),
        )
    }

    private fun shown(
        now: Instant,
        doses: List<Dose>,
    ) = dosesOnToday(now, WARSAW, doses).map { it.scheduledAt }

    @Test
    fun `yesterday's unanswered Dose is on Today only while it is not Missed`() {
        val doses = derived(schedule("a", "23:30"))
        val both = listOf(at(23, 30, day = yesterday), at(23, 30))

        assertEquals(both, shown(instant(0, 20), doses))
        assertEquals(both, shown(instant(1, 29, second = 59), doses))
        assertEquals(listOf(at(23, 30)), shown(instant(1, 30), doses))
    }

    @Test
    fun `yesterday's answered Dose stays two hours after the later of its Time and its answer`() {
        val late = at(23, 30, day = yesterday)

        val answeredLate = derived(schedule("a", "23:30"), records = listOf(taken("a", late, instant(1, 20))))
        assertEquals(true, late in shown(instant(3, 19), answeredLate))
        assertEquals(false, late in shown(instant(3, 20), answeredLate))

        // Answered before its Time, as a zone change can leave it.
        val answeredEarly = derived(schedule("a", "23:30"), records = listOf(taken("a", late)))
        assertEquals(true, late in shown(instant(1, 29), answeredEarly))
        assertEquals(false, late in shown(instant(1, 30), answeredEarly))
    }

    @Test
    fun `today's Missed Doses all stay`() {
        assertEquals(listOf(at(0, 5), at(9)), shown(instant(23, 59), derived(schedule("a", "00:05", "09:00"))))
    }
}

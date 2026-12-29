package app.takeyourmeds.work

import app.takeyourmeds.data.DAY
import app.takeyourmeds.data.DoseKey
import app.takeyourmeds.data.DoseSources
import app.takeyourmeds.data.SnoozeEntity
import app.takeyourmeds.data.WARSAW
import app.takeyourmeds.data.at
import app.takeyourmeds.data.instant
import app.takeyourmeds.data.schedule
import app.takeyourmeds.data.taken
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

/** `docs/phase-1.md` §5's re-plan table: which trigger posts what, and where the one alarm goes next. */
class ReminderPlanTest {
    private val sources =
        DoseSources(
            schedules = listOf(schedule("a", "09:00", "21:00"), schedule("b", "09:05")),
            records = emptyList(),
            snoozes = emptyList(),
        )

    private fun plan(
        trigger: Replan,
        now: Instant,
        from: DoseSources = sources,
        lastArmed: Instant? = null,
        postedThrough: Instant? = null,
    ): Pair<List<Pair<String, LocalDateTime>>, Instant?> {
        val plan = planReminders(trigger, now, WARSAW, from, lastArmed, postedThrough)
        return plan.post.map { it.medicineId to it.scheduledAt } to plan.armFor
    }

    @Test
    fun `a firing posts what lies between its armed time and now, then arms the next`() {
        assertEquals(
            listOf("a" to at(9), "b" to at(9, 5)) to instant(9, 30),
            plan(Replan.Fired(instant(9)), instant(9, 6)),
        )
    }

    @Test
    fun `a boot after a Time re-posts what is still Due, then arms the next`() {
        assertEquals(
            listOf("a" to at(9), "b" to at(9, 5)) to instant(9, 35),
            plan(Replan.Repost, instant(9, 30)),
        )
    }

    @Test
    fun `a re-plan that only arms posts nothing, however much is Due`() {
        assertEquals(emptyList<Pair<String, LocalDateTime>>() to instant(9, 35), plan(Replan.Arm, instant(9, 30)))
    }

    @Test
    fun `a re-plan that only arms posts nothing while its armed alarm is still ahead`() {
        assertEquals(
            emptyList<Pair<String, LocalDateTime>>() to instant(9),
            plan(Replan.Arm, instant(8, 30), lastArmed = instant(9)),
        )
    }

    @Test
    fun `a re-plan that only arms, after its armed time and before the alarm lands, posts what the alarm would have`() {
        assertEquals(
            listOf("a" to at(9), "b" to at(9, 5)) to instant(9, 35),
            plan(Replan.Arm, instant(9, 30), lastArmed = instant(9)),
        )
    }

    @Test
    fun `an overdue armed alarm is still bound by the re-post limit`() {
        assertEquals(
            listOf("b" to at(9, 5)) to instant(21),
            plan(Replan.Arm, instant(11, 4), lastArmed = instant(9)),
        )
    }

    @Test
    fun `a firing later than an alarm a re-plan replaced posts from the earlier one`() {
        assertEquals(
            listOf("a" to at(9), "b" to at(9, 5)) to instant(9, 30),
            plan(Replan.Fired(instant(9, 5)), instant(9, 6), lastArmed = instant(9)),
        )
    }

    @Test
    fun `a firing queued before a re-plan replaced its alarm does not post again what that re-plan posted`() {
        val armed = planReminders(Replan.Arm, instant(9, 10), WARSAW, sources, instant(9), null)
        assertEquals(instant(9, 10), armed.postedThrough)

        assertEquals(
            emptyList<Pair<String, LocalDateTime>>() to instant(9, 30),
            plan(
                Replan.Fired(instant(9)),
                instant(9, 11),
                lastArmed = armed.armFor,
                postedThrough = armed.postedThrough,
            ),
        )
    }

    @Test
    fun `a firing still posts what fell Due after the last re-plan that posted`() {
        assertEquals(
            listOf("b" to at(9, 5)) to instant(9, 30),
            plan(Replan.Fired(instant(9)), instant(9, 6), postedThrough = instant(9, 2)),
        )
    }

    @Test
    fun `a re-plan that posts nothing keeps the mark of the last one that did`() {
        assertEquals(
            instant(8),
            planReminders(Replan.Arm, instant(8, 30), WARSAW, sources, instant(9), instant(8)).postedThrough,
        )
    }

    private val snoozed = sources.copy(snoozes = listOf(SnoozeEntity("a", at(9), instant(12, 10))))

    @Test
    fun `an Undo posts the Snooze end that passed while the Dose was answered`() {
        val answered = sources.copy(records = listOf(taken("a", at(9))))
        val afterAnswer =
            planReminders(Replan.Arm, instant(12, 9, second = 55), WARSAW, answered, instant(12, 10), instant(9, 5))

        val undone =
            planReminders(
                Replan.Undone(DoseKey("a", at(9)), answeredAt = instant(12, 9, second = 55)),
                instant(12, 10, second = 5),
                WARSAW,
                snoozed,
                afterAnswer.armFor,
                afterAnswer.postedThrough,
            )

        assertEquals(listOf(DoseKey("a", at(9))), undone.post.map { it.key })
        assertEquals(instant(12, 10, second = 5), undone.postedThrough)
    }

    @Test
    fun `an Undo posts that Snooze end even when another Reminder was posted after it`() {
        assertEquals(
            listOf("a" to at(9)) to instant(12, 40),
            plan(
                Replan.Undone(DoseKey("a", at(9)), answeredAt = instant(12, 9, second = 55)),
                instant(12, 10, second = 6),
                snoozed,
                lastArmed = instant(21),
                postedThrough = instant(12, 10, second = 4),
            ),
        )
    }

    @Test
    fun `an Undo does not post again a Snooze end posted before the answer`() {
        val posted = planReminders(Replan.Fired(instant(12, 10)), instant(12, 10), WARSAW, snoozed, instant(12, 10))
        assertEquals(listOf(DoseKey("a", at(9))), posted.post.map { it.key })

        assertEquals(
            emptyList<Pair<String, LocalDateTime>>() to instant(12, 40),
            plan(
                Replan.Undone(DoseKey("a", at(9)), answeredAt = instant(12, 10, second = 15)),
                instant(12, 10, second = 20),
                snoozed,
                posted.armFor,
                posted.postedThrough,
            ),
        )
    }

    @Test
    fun `an Undo before the Snooze's end posts nothing and arms for that end`() {
        assertEquals(
            emptyList<Pair<String, LocalDateTime>>() to instant(12, 10),
            plan(
                Replan.Undone(DoseKey("a", at(9)), answeredAt = instant(12, 9, second = 50)),
                instant(12, 9, second = 55),
                snoozed,
                lastArmed = instant(21),
            ),
        )
    }

    @Test
    fun `a boot re-posts every Due Dose whatever was posted before it, and marks its own time`() {
        val boot = planReminders(Replan.Repost, instant(9, 30), WARSAW, sources, null, instant(9, 10))
        assertEquals(listOf("a" to at(9), "b" to at(9, 5)), boot.post.map { it.medicineId to it.scheduledAt })
        assertEquals(instant(9, 30), boot.postedThrough)
    }

    private val nineA = DoseKey("a", at(9))

    @Test
    fun `a Follow-up is marked as one, beside another Medicine's first Reminder that is not`() {
        val withHalfPast = sources.copy(schedules = listOf(schedule("a", "09:00"), schedule("b", "09:30")))

        val first = planReminders(Replan.Fired(instant(9)), instant(9), WARSAW, withHalfPast, instant(9))
        val second =
            planReminders(
                Replan.Fired(instant(9, 30)),
                instant(9, 30),
                WARSAW,
                withHalfPast,
                first.armFor,
                first.postedThrough,
            )

        assertEquals(listOf(nineA) to emptySet<DoseKey>(), first.post.map { it.key } to first.followUps)
        assertEquals(listOf(nineA, DoseKey("b", at(9, 30))), second.post.map { it.key })
        assertEquals(setOf(nineA), second.followUps)
    }

    @Test
    fun `a firing late enough to cover both times posts once, as the first Reminder`() {
        val late = planReminders(Replan.Fired(instant(9)), instant(9, 31), WARSAW, sources, instant(9))

        assertEquals(listOf(nineA, DoseKey("b", at(9, 5))), late.post.map { it.key })
        assertEquals(emptySet<DoseKey>(), late.followUps)
        assertEquals(instant(9, 35), late.armFor)
    }

    @Test
    fun `a re-post after the Follow-up's time is not a Follow-up`() {
        val boot = planReminders(Replan.Repost, instant(9, 40), WARSAW, sources, instant(9, 30), instant(9))

        assertEquals(
            listOf(nineA, DoseKey("b", at(9, 5))) to emptySet<DoseKey>(),
            boot.post.map { it.key } to boot.followUps,
        )
    }

    @Test
    fun `a boot between the Reminder and the Follow-up keeps the Follow-up`() {
        val boot = planReminders(Replan.Repost, instant(9, 10), WARSAW, sources, instant(9, 30), instant(9, 5))
        assertEquals(instant(9, 30), boot.armFor)

        val fired =
            planReminders(
                Replan.Fired(instant(9, 30)),
                instant(9, 30),
                WARSAW,
                sources,
                boot.armFor,
                boot.postedThrough,
            )
        assertEquals(listOf(nineA) to setOf(nineA), fired.post.map { it.key } to fired.followUps)
    }

    @Test
    fun `a queued firing does not post a Follow-up twice`() {
        val early = planReminders(Replan.Arm, instant(9, 30), WARSAW, sources, instant(9, 30), instant(9, 5))
        assertEquals(setOf(nineA), early.followUps)

        assertEquals(
            emptyList<Pair<String, LocalDateTime>>() to instant(9, 35),
            plan(
                Replan.Fired(instant(9, 30)),
                instant(9, 30, second = 2),
                lastArmed = early.armFor,
                postedThrough = early.postedThrough,
            ),
        )
    }

    @Test
    fun `an Undo posts the Follow-up whose time passed while the Dose was answered, marked as one`() {
        val undone =
            planReminders(
                Replan.Undone(nineA, answeredAt = instant(9, 29, second = 55)),
                instant(9, 30, second = 5),
                WARSAW,
                sources,
                instant(9, 35),
                instant(9, 5),
            )

        assertEquals(listOf(nineA) to setOf(nineA), undone.post.map { it.key } to undone.followUps)
        assertEquals(instant(9, 35), undone.armFor)
    }

    @Test
    fun `an Undo does not post again a Follow-up posted before the answer`() {
        assertEquals(
            emptyList<Pair<String, LocalDateTime>>() to instant(9, 35),
            plan(
                Replan.Undone(nineA, answeredAt = instant(9, 30, second = 10)),
                instant(9, 30, second = 15),
                lastArmed = instant(9, 35),
                postedThrough = instant(9, 30),
            ),
        )
    }

    @Test
    fun `a posted Dose takes the same Medicine's earlier Reminders out of the tray, and no other's`() {
        val posted = planReminders(Replan.Fired(instant(21)), instant(21), WARSAW, sources, null).post
        val showing = listOf(DoseKey("a", at(9)), DoseKey("b", at(9, 5)), DoseKey("a", at(21)))
        assertEquals(listOf(DoseKey("a", at(9))), remindersReplacedBy(posted, showing))
    }

    @Test
    fun `no Dose ahead leaves no alarm`() {
        val ended = DoseSources(listOf(schedule("a", "09:00", until = at(10))), emptyList(), emptyList())
        assertEquals(null, plan(Replan.Arm, instant(10, 1), ended).second)
    }

    @Test
    fun `the rows the planner reads give the plan every row would`() {
        val everything =
            DoseSources(
                schedules =
                    listOf(
                        schedule("a", "00:00", "09:00", "23:30", until = at(12, day = DAY.minusDays(1))),
                        schedule("a", "00:00", "23:30", from = at(12, day = DAY.minusDays(1))),
                        schedule("b", "23:59"),
                    ),
                records =
                    (-5L..5L).flatMap { offset ->
                        val day = DAY.plusDays(offset)
                        listOf(taken("a", at(0, day = day)), taken("b", at(23, 59, day = day.minusDays(1))))
                    } - taken("a", at(0)),
                snoozes = listOf(SnoozeEntity("a", at(23, 30, day = DAY.minusDays(1)), instant(0, 20))),
            )
        val nows = listOf(instant(0, 10), instant(0, 20), instant(1, 25), instant(9), instant(23, 50), instant(23, 59))
        for (now in nows) {
            val (start, end) = sourceWindow(now, WARSAW)
            val read =
                DoseSources(
                    schedules =
                        everything.schedules.filter {
                            it.validFrom < end &&
                                (it.validUntil?.let { until -> until >= start } ?: true)
                        },
                    records = everything.records.filter { it.scheduledAt >= start && it.scheduledAt < end },
                    snoozes = everything.snoozes,
                )
            for (trigger in listOf(Replan.Fired(now.minusSeconds(3 * 3600)), Replan.Repost, Replan.Arm)) {
                assertEquals(
                    "$trigger at $now",
                    planReminders(trigger, now, WARSAW, everything, now.minusSeconds(3600)),
                    planReminders(trigger, now, WARSAW, read, now.minusSeconds(3600)),
                )
            }
        }
    }
}

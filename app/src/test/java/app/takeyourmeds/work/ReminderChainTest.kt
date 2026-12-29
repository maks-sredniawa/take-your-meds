package app.takeyourmeds.work

import app.takeyourmeds.data.Dose
import app.takeyourmeds.data.DoseAnswer
import app.takeyourmeds.data.DoseKey
import app.takeyourmeds.data.DoseRecordEntity
import app.takeyourmeds.data.DoseSources
import app.takeyourmeds.data.DoseState
import app.takeyourmeds.data.SNOOZE_LENGTH
import app.takeyourmeds.data.ScheduleEntity
import app.takeyourmeds.data.SnoozeEntity
import app.takeyourmeds.data.WARSAW
import app.takeyourmeds.data.dosesFrom
import app.takeyourmeds.data.stateAt
import app.takeyourmeds.data.taken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/**
 * Walks the armed alarms from one to the next over random Schedules, answers, Undos, Snoozes, edits and
 * reboots, against an expectation written without the code under test. Fails toward a Reminder that
 * never comes, or one after an answer.
 */
class ReminderChainTest {
    @Test
    fun `every Dose is reminded once, followed up at most once, and never after its answer`() {
        val totals = Totals()
        for (seed in 0 until 3_000) Walk(seed, totals).run()

        assertTrue(
            "$totals",
            listOf(totals.reminders, totals.followUps, totals.undone, totals.reposts).all { it > 500 },
        )
    }

    private data class Totals(
        var reminders: Int = 0,
        var followUps: Int = 0,
        var undone: Int = 0,
        var reposts: Int = 0,
    )

    private class Walk(
        private val seed: Int,
        private val totals: Totals,
    ) {
        private val random = Random(seed)
        private val firstDay = DAYS.random(random)
        private val start = firstDay.atTime(random.nextInt(24), random.nextInt(60)).atZone(WARSAW).toInstant()
        private val end = start + Duration.ofDays(2)

        private var schedules =
            listOf("a", "b", "c").map {
                ScheduleEntity(medicineId = it, times = randomTimes(), validFrom = firstDay.minusDays(9).atStartOfDay())
            }
        private var records = emptyList<DoseRecordEntity>()
        private var snoozes = emptyList<SnoozeEntity>()

        private var now = start
        private var lastArmed: Instant? = null
        private var postedThrough: Instant? = null
        private val reminded = mutableListOf<Pair<DoseKey, Instant>>()
        private val followedUp = mutableListOf<Pair<DoseKey, Instant>>()
        private val log = mutableListOf<String>()

        fun run() {
            replan(Replan.Arm)
            while (now < end) {
                val alarm = lastArmed
                val landing = alarm?.plusMillis(random.nextLong(2_000))
                val action = now.plusMillis(random.nextLong(1, Duration.ofHours(3).toMillis()))
                if (landing != null && (landing <= action || random.nextInt(3) == 0)) {
                    val previous = now
                    now = maxOf(landing, now)
                    val plan = replan(Replan.Fired(alarm), since = previous)
                    assertTrue(describe("an armed alarm posts something"), plan.post.isNotEmpty())
                } else {
                    val previous = now
                    now = action
                    act(previous)
                }
            }
            assertEquals(describe("one Reminder per Reminder time"), reminded.distinct(), reminded)
            assertEquals(describe("one Follow-up per Reminder time"), followedUp.distinct(), followedUp)
        }

        private fun act(previous: Instant) {
            val doses = doses()
            val answerable =
                doses.filter { stateAt(it, now, doses) in setOf(DoseState.Due, DoseState.Missed) }
            val target = answerable.randomOrNull(random)
            when (random.nextInt(10)) {
                0, 1, 2 -> if (target != null) answer(target) else return replanArm(previous)
                3, 4, 5 -> if (target != null) snooze(target) else return replanArm(previous)
                6 -> edit()
                7 -> return reboot(previous)
                8 -> if (target != null) return answerThenUndo(target, previous)
            }
            replanArm(previous)
        }

        private fun replanArm(previous: Instant) {
            replan(Replan.Arm, since = previous)
        }

        private fun answer(dose: Dose): SnoozeEntity? {
            val snooze = snoozes.find { it.key == dose.key }
            records =
                records + taken(dose.medicineId, dose.scheduledAt, now).copy(answer = DoseAnswer.entries.random(random))
            snoozes = snoozes.filterNot { it.key == dose.key }
            return snooze
        }

        private fun snooze(dose: Dose) {
            snoozes = snoozes.filterNot { it.key == dose.key } +
                SnoozeEntity(dose.medicineId, dose.scheduledAt, now + SNOOZE_LENGTH)
        }

        private fun edit() {
            val at = now.atZone(WARSAW).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
            // In the repeated hour a Time added now has already passed in the hour's first run, so it has no Reminder.
            val inRepeatedHour = Duration.between(at.atZone(WARSAW).toInstant(), now) > Duration.ofMinutes(1)
            if (inRepeatedHour) return
            val inForce = schedules.filter { it.validUntil == null }.random(random)
            if (at < inForce.validFrom) return
            schedules = schedules - inForce + inForce.copy(validUntil = at) +
                ScheduleEntity(
                    medicineId = inForce.medicineId,
                    times = (randomTimes() + inForce.times.filter { random.nextBoolean() }).distinct().sorted(),
                    validFrom = at,
                )
        }

        private fun reboot(previous: Instant) {
            totals.reposts++
            val plan = planned(Replan.Repost)
            assertEquals(describe("a re-post is never a Follow-up"), emptySet<DoseKey>(), plan.followUps)
            val owed = expected(previous, now).keys
            assertTrue(describe("a reboot keeps ${owed - plan.keys}"), plan.keys.containsAll(owed))
        }

        private fun answerThenUndo(
            dose: Dose,
            previous: Instant,
        ) {
            val snooze = answer(dose)
            val answeredAt = now
            replanArm(previous)
            now += Duration.ofMillis(random.nextLong(1, Duration.ofMinutes(45).toMillis()))
            val alarm = lastArmed
            if (alarm != null && alarm <= now) {
                val undoAt = now
                now = alarm
                replan(Replan.Fired(alarm), since = answeredAt)
                now = undoAt
                replanArm(alarm)
            }
            val since = now
            records = records.filterNot { it.key == dose.key }
            snoozes = snoozes + listOfNotNull(snooze)
            totals.undone++
            val owed = expected(answeredAt, now).filterKeys { it == dose.key }
            val plan = planned(Replan.Undone(dose.key, answeredAt))
            check(plan, owed + expected(since, now))
        }

        private fun replan(
            trigger: Replan,
            since: Instant = now,
        ): ReminderPlan = planned(trigger).also { check(it, expected(since, now)) }

        private fun planned(trigger: Replan): ReminderPlan {
            val plan =
                planReminders(trigger, now, WARSAW, DoseSources(schedules, records, snoozes), lastArmed, postedThrough)
            log += "$now $trigger post=${plan.post.map { it.key.tag }} followUps=${plan.followUps} next=${plan.armFor}"
            lastArmed = plan.armFor
            postedThrough = plan.postedThrough
            val doses = doses()
            for (dose in plan.post) {
                assertEquals(describe("only a Due Dose is posted"), DoseState.Due, stateAt(dose, now, doses))
            }
            return plan
        }

        private fun check(
            plan: ReminderPlan,
            expected: Map<DoseKey, Boolean>,
        ) {
            assertEquals(describe("posted"), expected, plan.post.associate { it.key to (it.key in plan.followUps) })
            for (dose in plan.post) {
                val into = if (dose.key in plan.followUps) followedUp else reminded
                into += dose.key to dose.reminderAt
            }
            totals.reminders += plan.post.size - plan.followUps.size
            totals.followUps += plan.followUps.size
        }

        /** Each Dose owed a Reminder in the window, and whether it is its Follow-up; still current at [to]. */
        private fun expected(
            after: Instant,
            to: Instant,
        ): Map<DoseKey, Boolean> {
            val doses = doses()
            return doses
                .filter { it.record == null }
                .mapNotNull { dose ->
                    val from = snoozes.find { it.key == dose.key }?.until ?: dose.timeAt
                    val nextDose =
                        doses
                            .filter { it.medicineId == dose.medicineId && it.scheduledAt > dose.scheduledAt }
                            .minOfOrNull { it.timeAt } ?: Instant.MAX
                    val listed =
                        schedules.any {
                            it.medicineId == dose.medicineId &&
                                it.validUntil == null &&
                                dose.scheduledAt.toLocalTime() in it.times
                        }
                    val reminder = from > after && from <= to
                    val followUp = from.plusSeconds(1_800).let { it > after && it <= to && listed && it < nextDose }
                    val ended = to >= nextDose || to >= from.plusSeconds(7_200)
                    if (ended || !(reminder || followUp)) null else dose.key to !reminder
                }.toMap()
        }

        private fun doses(): List<Dose> =
            dosesFrom(firstDay.minusDays(1), firstDay.plusDays(4), WARSAW, schedules, records, snoozes)

        private fun randomTimes(): List<LocalTime> =
            List(random.nextInt(1, 6)) {
                if (random.nextBoolean()) {
                    LocalTime.of(random.nextInt(24), random.nextInt(12) * 5)
                } else {
                    CLOSE_TIMES.random(random)
                }
            }.distinct().sorted()

        private fun describe(what: String) = "$what (seed $seed)\n${log.takeLast(8).joinToString("\n")}\n"

        private val ReminderPlan.keys get() = post.map { it.key }.toSet()
        private val DoseRecordEntity.key get() = DoseKey(medicineId, scheduledAt)
        private val SnoozeEntity.key get() = DoseKey(medicineId, scheduledAt)
    }

    private companion object {
        val DAYS = listOf("2026-11-12", "2026-03-28", "2026-10-24").map(LocalDate::parse)

        val CLOSE_TIMES =
            listOf(
                "00:00",
                "00:10",
                "01:30",
                "02:00",
                "02:30",
                "02:45",
                "03:00",
                "09:00",
                "09:20",
                "09:30",
                "23:30",
                "23:45",
            ).map(LocalTime::parse)
    }
}

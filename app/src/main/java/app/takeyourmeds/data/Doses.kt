package app.takeyourmeds.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** How long after its Reminder time an unanswered Dose is re-posted, and Due before it is Missed. */
val DUE_REPOST_LIMIT: Duration = Duration.ofHours(2)

val SNOOZE_LENGTH: Duration = Duration.ofMinutes(10)

val FOLLOW_UP_AFTER: Duration = Duration.ofMinutes(30)

enum class DoseState {
    Upcoming,
    Due,
    Missed,
    Taken,
    Skipped,
}

/**
 * A Dose (ADR-0009), derived for one zone: [timeAt] is its Time on that zone's clock, and
 * [reminderAt] is when its Reminder is due, the Snooze's end while one is pending. A time-zone change
 * can move the Time past a Snooze's end, and the Dose is then reminded at its Time.
 */
data class Dose(
    val medicineId: String,
    val scheduledAt: LocalDateTime,
    val timeAt: Instant,
    val record: DoseRecordEntity?,
    val snoozedUntil: Instant?,
) {
    val key: DoseKey get() = DoseKey(medicineId, scheduledAt)

    val reminderAt: Instant get() = maxOf(snoozedUntil ?: timeAt, timeAt)

    val followUpAt: Instant get() = reminderAt + FOLLOW_UP_AFTER
}

fun dosesOn(
    day: LocalDate,
    zone: ZoneId,
    schedules: List<ScheduleEntity>,
    records: List<DoseRecordEntity>,
    snoozes: List<SnoozeEntity>,
): List<Dose> {
    val scheduled =
        schedules.flatMap { schedule ->
            schedule.times
                .map(day::atTime)
                .filter(schedule::covers)
                .map { DoseKey(schedule.medicineId, it) }
        }
    val recordByKey =
        records
            .filter { it.scheduledAt.toLocalDate() == day }
            .associateBy { DoseKey(it.medicineId, it.scheduledAt) }
    val snoozeByKey = snoozes.associateBy { DoseKey(it.medicineId, it.scheduledAt) }

    return (scheduled + recordByKey.keys)
        .distinct()
        .map { key ->
            val record = recordByKey[key]
            Dose(
                medicineId = key.medicineId,
                scheduledAt = key.scheduledAt,
                timeAt = ZonedDateTime.of(key.scheduledAt, zone).toInstant(),
                record = record,
                snoozedUntil = if (record == null) snoozeByKey[key]?.until else null,
            )
        }.sortedWith(compareBy({ it.scheduledAt }, { it.medicineId }))
}

/** [doses] holds [dose]'s neighbours through today: the same Medicine's next Dose ends it (`docs/phase-2.md` §3). */
fun stateAt(
    dose: Dose,
    now: Instant,
    doses: List<Dose>,
): DoseState =
    when (dose.record?.answer) {
        DoseAnswer.Taken -> DoseState.Taken
        DoseAnswer.Skipped -> DoseState.Skipped
        null ->
            when {
                now < dose.timeAt -> DoseState.Upcoming
                dose.isCurrent(now, doses) -> DoseState.Due
                else -> DoseState.Missed
            }
    }

/** The Doses Today shows, out of the days around it: all of today's, and yesterday's late ones. */
fun dosesOnToday(
    now: Instant,
    zone: ZoneId,
    doses: List<Dose>,
): List<Dose> {
    val today = now.atZone(zone).toLocalDate()
    return doses.filter { dose ->
        val answeredAt = dose.record?.answeredAt
        when {
            dose.scheduledAt.toLocalDate() == today -> true
            dose.scheduledAt.toLocalDate() > today -> false
            answeredAt == null -> dose.isCurrent(now, doses)
            else -> Duration.between(maxOf(dose.timeAt, answeredAt), now) < DUE_REPOST_LIMIT
        }
    }
}

/** The end of [dose]'s Snooze while a Reminder will come then: not once the same Medicine's next Dose, in [doses], is reached first. */
fun snoozeAheadOf(
    dose: Dose,
    now: Instant,
    doses: List<Dose>,
): Instant? = dose.snoozedUntil?.takeIf { it > now && dose.isCurrent(it, doses) }

fun nextReminderTime(
    now: Instant,
    zone: ZoneId,
    schedules: List<ScheduleEntity>,
    records: List<DoseRecordEntity>,
    snoozes: List<SnoozeEntity>,
): Instant? {
    val today = now.atZone(zone).toLocalDate()
    // From yesterday, because a Snooze or a Follow-up can carry yesterday's last Dose past midnight.
    val doses = dosesFrom(today.minusDays(1), today.plusDays(1), zone, schedules, records, snoozes)
    return doses.flatMap { it.reminderTimes(doses, schedules) }.filter { it > now }.minOrNull()
}

/**
 * A Dose's Reminder time and its Follow-up's, the one rule for arming and posting alike, so no alarm
 * wakes the phone to post nothing (`docs/phase-2.md` §2).
 */
private fun Dose.reminderTimes(
    doses: List<Dose>,
    schedules: List<ScheduleEntity>,
): List<Instant> {
    if (record != null) return emptyList()
    val stillScheduled =
        schedules.any {
            it.medicineId == medicineId && it.validUntil == null && scheduledAt.toLocalTime() in it.times
        }
    return listOfNotNull(reminderAt, followUpAt.takeIf { stillScheduled }).filter { isCurrent(it, doses) }
}

fun dosesFrom(
    first: LocalDate,
    last: LocalDate,
    zone: ZoneId,
    schedules: List<ScheduleEntity>,
    records: List<DoseRecordEntity>,
    snoozes: List<SnoozeEntity>,
): List<Dose> =
    generateSequence(first) { it.plusDays(1) }
        .takeWhile { it <= last }
        .flatMap { dosesOn(it, zone, schedules, records, snoozes) }
        .toList()

/** A Dose whose Reminder time or Follow-up time is in the window, once even when both are. */
fun dosesToPost(
    armedFor: Instant,
    now: Instant,
    zone: ZoneId,
    schedules: List<ScheduleEntity>,
    records: List<DoseRecordEntity>,
    snoozes: List<SnoozeEntity>,
): List<Dose> {
    val doses = dosesAround(now, zone, schedules, records, snoozes)
    return doses.filter { dose ->
        dose.isCurrent(now, doses) && dose.reminderTimes(doses, schedules).any { it in armedFor..now }
    }
}

fun dosesToRepost(
    now: Instant,
    zone: ZoneId,
    schedules: List<ScheduleEntity>,
    records: List<DoseRecordEntity>,
    snoozes: List<SnoozeEntity>,
): List<Dose> {
    val doses = dosesAround(now, zone, schedules, records, snoozes)
    return doses.filter { it.record == null && it.timeAt <= now && it.reminderAt <= now && it.isCurrent(now, doses) }
}

/** Every Dose a re-post bound can still reach at [now], from the day before the bound starts. */
private fun dosesAround(
    now: Instant,
    zone: ZoneId,
    schedules: List<ScheduleEntity>,
    records: List<DoseRecordEntity>,
    snoozes: List<SnoozeEntity>,
): List<Dose> {
    val first = (now - DUE_REPOST_LIMIT).atZone(zone).toLocalDate().minusDays(1)
    return dosesFrom(first, now.atZone(zone).toLocalDate(), zone, schedules, records, snoozes)
}

/**
 * Whether no derivation reads this Snooze any more: its end is past the re-post bound, so its Dose is
 * Missed and no re-plan posts it, and its Dose is before today. Besides an answer, the re-plan
 * deletes these (ADR-0009), or an unanswered Dose's row stays forever.
 */
fun SnoozeEntity.outlivedAt(
    now: Instant,
    zone: ZoneId,
): Boolean =
    Duration.between(until, now) >= DUE_REPOST_LIMIT &&
        scheduledAt.toLocalDate() < now.atZone(zone).toLocalDate()

/** Not yet Missed, for a Dose whose Time has come: what a re-plan may still post. */
private fun Dose.isCurrent(
    now: Instant,
    doses: List<Dose>,
): Boolean =
    Duration.between(reminderAt, now) < DUE_REPOST_LIMIT &&
        doses.none { it.medicineId == medicineId && it.scheduledAt > scheduledAt && it.timeAt <= now }

package app.takeyourmeds.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class DoseSources(
    val schedules: List<ScheduleEntity>,
    val records: List<DoseRecordEntity>,
    val snoozes: List<SnoozeEntity>,
)

/** An answer just written, with the Snooze it deleted, which its Undo puts back. */
data class WrittenAnswer(
    val record: DoseRecordEntity,
    val snooze: SnoozeEntity?,
)

/** The Schedules, answers and Snoozes a Dose is derived from (ADR-0009). */
class DoseRepository(
    private val schedules: ScheduleDao,
    private val records: DoseRecordDao,
    private val snoozes: SnoozeDao,
) {
    fun observeDays(
        first: LocalDate,
        last: LocalDate,
        zone: ZoneId,
    ): Flow<List<Dose>> {
        val start = first.atStartOfDay()
        val end = last.plusDays(1).atStartOfDay()
        return combine(
            schedules.observeCovering(start, end),
            records.observeBetween(start, end),
            snoozes.observeAll(),
        ) { covering, answered, snoozed -> dosesFrom(first, last, zone, covering, answered, snoozed) }
    }

    fun observeTakenCount(): Flow<Int> = records.observeCount(DoseAnswer.Taken)

    fun observeTimes(medicineId: String): Flow<List<LocalTime>> =
        schedules.observeInForce(medicineId).map { it?.times.orEmpty() }

    /** Whether any Medicine has a Schedule in force: the asks wait for the first (`PLAN.md` rule 4). */
    fun observeAnyScheduled(): Flow<Boolean> = schedules.observeAnyInForce()

    suspend fun anyScheduled(): Boolean = schedules.anyInForce()

    suspend fun timesOf(medicineId: String): List<LocalTime> = schedules.inForce(medicineId)?.times.orEmpty()

    suspend fun saveTimes(
        medicineId: String,
        times: Collection<LocalTime>,
        at: LocalDateTime,
    ) = schedules.saveTimes(medicineId, times, at)

    suspend fun sourcesBetween(
        start: LocalDateTime,
        end: LocalDateTime,
    ) = DoseSources(schedules.covering(start, end), records.between(start, end), snoozes.all())

    /** The answer written, or null when the Dose was already answered and keeps that answer. */
    suspend fun answer(
        medicine: MedicineEntity,
        scheduledAt: LocalDateTime,
        answer: DoseAnswer,
        at: Instant,
    ): WrittenAnswer? {
        val record =
            DoseRecordEntity(
                medicineId = medicine.id,
                scheduledAt = scheduledAt,
                answer = answer,
                answeredAt = at,
                medicineName = medicine.name,
                medicineAmount = medicine.amount,
            )
        val snooze = snoozes.all().find { it.medicineId == medicine.id && it.scheduledAt == scheduledAt }
        val written = records.insert(record) != -1L
        snoozes.delete(medicine.id, scheduledAt)
        return if (written) WrittenAnswer(record, snooze) else null
    }

    /** A Snooze of a Dose already answered is not written: an answer outranks it (ADR-0009). */
    suspend fun snooze(
        key: DoseKey,
        until: Instant,
    ): Boolean {
        val answered =
            records.between(key.scheduledAt, key.scheduledAt.plusMinutes(1)).any {
                it.medicineId ==
                    key.medicineId
            }
        if (answered) return false
        snoozes.put(SnoozeEntity(key.medicineId, key.scheduledAt, until))
        return true
    }

    suspend fun forgetSnoozes(outlived: List<SnoozeEntity>) =
        outlived.forEach {
            snoozes.delete(it.medicineId, it.scheduledAt)
        }

    /** The Snooze first: cut short in between, the Dose keeps its answer, which outranks a Snooze. */
    suspend fun undo(written: WrittenAnswer) {
        written.snooze?.let { snoozes.put(it) }
        val record = written.record
        records.delete(record.medicineId, record.scheduledAt, record.answeredAt)
    }
}

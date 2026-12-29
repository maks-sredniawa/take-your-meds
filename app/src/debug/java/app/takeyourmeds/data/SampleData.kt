package app.takeyourmeds.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Rows to develop and screenshot against. **Deterministic on purpose**, creation times included: a
 * seeder that varies produces a different screenshot on every run, which makes an image diff useless.
 */
object SampleData {
    private val medicines =
        listOf(
            MedicineEntity(name = "Metformin", amount = "1 tablet", note = "With breakfast"),
            MedicineEntity(name = "Vitamin D", amount = "1 capsule"),
            MedicineEntity(name = "Salbutamol inhaler", amount = "2 puffs"),
            MedicineEntity(
                name = "Amoxicillin oral suspension, the bottle from the weekend pharmacy",
                amount = "5 ml",
                note = "The bottle in the fridge",
            ),
            MedicineEntity(name = "Magnesium", amount = "2 tablets", note = "In the evening"),
        )

    private val newest = Instant.parse("2026-11-01T09:00:00Z")

    suspend fun seed(repository: MedicineRepository) {
        wipe(repository)
        medicines.forEachIndexed { index, medicine ->
            repository.save(medicine.copy(createdAt = newest.minusSeconds(index.toLong())))
        }
    }

    private val times =
        mapOf(
            "Metformin" to listOf("08:00", "20:00"),
            "Vitamin D" to listOf("08:00"),
            "Salbutamol inhaler" to listOf("13:00"),
            "Magnesium" to listOf("21:00"),
        )

    /**
     * On top of [seed]: Times for four Medicines, and today's Metformin at 08:00 Taken at 08:04, so a
     * Today seeded in the afternoon shows a Dose Taken, Due and still ahead. Set the phone's clock, not
     * this file, to move it.
     */
    suspend fun seedToday(
        repository: MedicineRepository,
        doses: DoseRepository,
    ) {
        val byName = repository.all().associateBy { it.name }
        val today = LocalDate.now()
        for ((name, hours) in times) {
            val medicine = byName.getValue(name)
            doses.saveTimes(medicine.id, hours.map(LocalTime::parse), today.minusDays(1).atStartOfDay())
        }
        val breakfast = today.atTime(8, 0)
        doses.answer(
            byName.getValue("Metformin"),
            breakfast,
            DoseAnswer.Taken,
            breakfast.plusMinutes(4).atZone(ZoneId.systemDefault()).toInstant(),
        )
    }

    /**
     * On top of [seed], the same at any hour but the last half hour of the day: Magnesium at 23:30
     * daily, yesterday's still Due through a Snooze that has just ended, and Metformin's 00:00 Dose
     * Missed because its 00:01 one has been reached.
     */
    suspend fun seedLate(
        repository: MedicineRepository,
        doses: DoseRepository,
    ) {
        val byName = repository.all().associateBy { it.name }
        val today = LocalDate.now()
        val since = today.minusDays(2).atStartOfDay()
        val magnesium = byName.getValue("Magnesium")
        doses.saveTimes(magnesium.id, listOf(LocalTime.of(23, 30)), since)
        doses.saveTimes(byName.getValue("Metformin").id, listOf(LocalTime.MIDNIGHT, LocalTime.of(0, 1)), since)
        doses.snooze(DoseKey(magnesium.id, today.minusDays(1).atTime(23, 30)), Instant.now().minusSeconds(60))
    }

    /** On top of [seed]: Vitamin D at one Time [minutes] from now, to read a Reminder posting on its minute. */
    suspend fun seedSoon(
        repository: MedicineRepository,
        doses: DoseRepository,
        minutes: Long,
    ) {
        val vitaminD = repository.all().first { it.name == "Vitamin D" }
        val now = LocalDateTime.now()
        doses.saveTimes(vitaminD.id, listOf(now.plusMinutes(minutes).toLocalTime()), now)
    }

    suspend fun wipe(repository: MedicineRepository) {
        for (medicine in repository.all()) repository.delete(medicine)
    }
}

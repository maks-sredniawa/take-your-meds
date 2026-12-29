package app.takeyourmeds.ui.medicines

import androidx.lifecycle.SavedStateHandle
import app.takeyourmeds.data.DoseRepository
import app.takeyourmeds.data.MedicineEntity
import app.takeyourmeds.data.MedicineRepository
import app.takeyourmeds.data.at
import app.takeyourmeds.data.schedule
import app.takeyourmeds.ui.FakeDoseRecordDao
import app.takeyourmeds.ui.FakeMedicineDao
import app.takeyourmeds.ui.FakeReminders
import app.takeyourmeds.ui.FakeScheduleDao
import app.takeyourmeds.ui.FakeSnoozeDao
import app.takeyourmeds.work.Replan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class MedicineEditorViewModelTest {
    private val metformin = MedicineEntity(id = "metformin", name = "Metformin", amount = "1 tablet")
    private val medicines = FakeMedicineDao(metformin)
    private val schedules = FakeScheduleDao(schedule("metformin", "08:00", "20:00"))
    private val reminders = FakeReminders()

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private fun editor(
        medicineId: String? = "metformin",
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = MedicineEditorViewModel(
        medicineId = medicineId,
        repository = MedicineRepository(medicines),
        doses = DoseRepository(schedules, FakeDoseRecordDao(), FakeSnoozeDao()),
        reminders = reminders,
        savedState = savedState,
        now = { at(12, 30) },
    )

    private fun SavedStateHandle.afterProcessDeath() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private fun times(vararg text: String) = text.map(LocalTime::parse)

    @Test
    fun `an edited Medicine starts with its Times`() =
        runTest {
            assertEquals(times("08:00", "20:00"), editor().state.value.times)
        }

    @Test
    fun `an added Time takes its place in order, and a duplicate is ignored`() =
        runTest {
            val editor = editor()

            editor.addTime(LocalTime.of(13, 0))
            editor.addTime(LocalTime.of(8, 0))

            assertEquals(times("08:00", "13:00", "20:00"), editor.state.value.times)
        }

    @Test
    fun `a changed Time moves into order, and one changed onto another merges with it`() =
        runTest {
            val editor = editor()

            editor.changeTime(LocalTime.of(20, 0), LocalTime.of(7, 0))
            assertEquals(times("07:00", "08:00"), editor.state.value.times)

            editor.changeTime(LocalTime.of(7, 0), LocalTime.of(8, 0))
            assertEquals(times("08:00"), editor.state.value.times)
        }

    @Test
    fun `a removed Time is gone`() =
        runTest {
            val editor = editor()

            editor.removeTime(LocalTime.of(8, 0))

            assertEquals(times("20:00"), editor.state.value.times)
        }

    @Test
    fun `saving ends the old Schedule and starts the new one at the save's minute`() =
        runTest {
            val editor = editor()
            editor.addTime(LocalTime.of(13, 0))

            editor.save()

            val (old, new) = schedules.rows.value
            assertEquals(at(12, 30), old.validUntil)
            assertEquals(times("08:00", "13:00", "20:00") to at(12, 30), new.times to new.validFrom)
            assertEquals(null, new.validUntil)
            assertTrue(editor.state.value.saved)
        }

    @Test
    fun `saving with no Times leaves the Medicine with no Schedule in force`() =
        runTest {
            val editor = editor()
            editor.removeTime(LocalTime.of(8, 0))
            editor.removeTime(LocalTime.of(20, 0))

            editor.save()

            assertEquals(listOf(at(12, 30)), schedules.rows.value.map { it.validUntil })
        }

    @Test
    fun `a new Medicine is saved with its Times`() =
        runTest {
            val editor = editor(medicineId = null)
            editor.setName("Vitamin D")
            editor.setAmount("1 capsule")
            editor.addTime(LocalTime.of(9, 0))

            editor.save()

            val added = medicines.rows.value.single { it.name == "Vitamin D" }
            assertEquals(
                times("09:00"),
                schedules.rows.value
                    .single { it.medicineId == added.id }
                    .times,
            )
        }

    @Test
    fun `the first Schedule saved is the moment to ask`() =
        runTest {
            schedules.rows.value = emptyList()
            val editor = editor(medicineId = null)
            editor.setName("Vitamin D")
            editor.setAmount("1 capsule")
            editor.addTime(LocalTime.of(9, 0))

            editor.save()

            assertTrue(editor.state.value.firstSchedule)
        }

    @Test
    fun `a Medicine saved without Times asks for nothing`() =
        runTest {
            schedules.rows.value = emptyList()
            val editor = editor(medicineId = null)
            editor.setName("Vitamin D")
            editor.setAmount("1 capsule")

            editor.save()

            assertFalse(editor.state.value.firstSchedule)
        }

    @Test
    fun `a Schedule saved beside one already in force asks for nothing`() =
        runTest {
            val editor = editor(medicineId = null)
            editor.setName("Vitamin D")
            editor.setAmount("1 capsule")
            editor.addTime(LocalTime.of(9, 0))

            editor.save()

            assertFalse(editor.state.value.firstSchedule)
        }

    @Test
    fun `a save re-plans the alarm after its Times are written`() =
        runTest {
            val editor = editor()
            editor.addTime(LocalTime.of(9, 0))

            editor.save()

            assertEquals(listOf<Replan>(Replan.Arm), reminders.replans)
        }

    @Test
    fun `a new Medicine's fields and Times survive process death`() =
        runTest {
            val savedState = SavedStateHandle()
            val editor = editor(medicineId = null, savedState)
            editor.setName("Vitamin D")
            editor.setAmount("1 capsule")
            editor.setNote("with food")
            editor.addTime(LocalTime.of(9, 0))

            val restored = editor(medicineId = null, savedState.afterProcessDeath())

            assertEquals(editor.state.value, restored.state.value)
        }

    @Test
    fun `an edited Medicine keeps what was typed over what is stored`() =
        runTest {
            val savedState = SavedStateHandle()
            val editor = editor(savedState = savedState)
            editor.setName("Metformin XR")
            editor.setNote("with food")
            editor.removeTime(LocalTime.of(8, 0))

            val restored = editor(savedState = savedState.afterProcessDeath())

            assertEquals(editor.state.value, restored.state.value)
            assertEquals("Metformin XR", restored.state.value.name)

            restored.save()
            val saved = medicines.rows.value.single()
            assertEquals(metformin.copy(name = "Metformin XR", note = "with food"), saved)
        }

    @Test
    fun `an edited Medicine opened again starts from what is stored`() =
        runTest {
            editor().setName("Metformin XR")

            assertEquals("Metformin", editor().state.value.name)
        }

    @Test
    fun `an editor whose save landed before process death leaves instead of coming back`() =
        runTest {
            val savedState = SavedStateHandle()
            val editor = editor(medicineId = null, savedState)
            editor.setName("Vitamin D ")
            editor.setAmount("1 capsule")
            editor.addTime(LocalTime.of(9, 0))
            editor.save()

            val restored = editor(medicineId = null, savedState.afterProcessDeath())

            assertTrue(restored.state.value.saved)
            assertEquals(listOf("Metformin", "Vitamin D"), medicines.rows.value.map { it.name })
        }

    @Test
    fun `a save cut short by process death is offered again and adds the Medicine once`() =
        runTest {
            val savedState = SavedStateHandle()
            val editor = editor(medicineId = null, savedState)
            editor.setName("Vitamin D")
            editor.setAmount("1 capsule")
            editor.addTime(LocalTime.of(9, 0))
            editor.save()
            val vitaminD = medicines.rows.value.single { it.name == "Vitamin D" }
            schedules.rows.value = schedules.rows.value.filterNot { it.medicineId == vitaminD.id }

            val restored = editor(medicineId = null, savedState.afterProcessDeath())
            assertFalse(restored.state.value.saved)
            assertTrue(restored.state.value.canSave)
            restored.save()

            assertEquals(listOf(vitaminD), medicines.rows.value.filter { it.name == "Vitamin D" })
            assertEquals(
                times("09:00"),
                schedules.rows.value
                    .single { it.medicineId == vitaminD.id }
                    .times,
            )
        }
}

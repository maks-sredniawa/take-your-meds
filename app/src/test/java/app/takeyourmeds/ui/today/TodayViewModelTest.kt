package app.takeyourmeds.ui.today

import app.takeyourmeds.data.DAY
import app.takeyourmeds.data.DoseAnswer
import app.takeyourmeds.data.DoseKey
import app.takeyourmeds.data.DoseRepository
import app.takeyourmeds.data.DoseState
import app.takeyourmeds.data.MedicineEntity
import app.takeyourmeds.data.MedicineRepository
import app.takeyourmeds.data.SnoozeEntity
import app.takeyourmeds.data.WARSAW
import app.takeyourmeds.data.at
import app.takeyourmeds.data.instant
import app.takeyourmeds.data.schedule
import app.takeyourmeds.ui.FakeDoseRecordDao
import app.takeyourmeds.ui.FakeMedicineDao
import app.takeyourmeds.ui.FakeReminders
import app.takeyourmeds.ui.FakeScheduleDao
import app.takeyourmeds.ui.FakeSetupAsk
import app.takeyourmeds.ui.FakeSnoozeDao
import app.takeyourmeds.ui.FakeTipAsk
import app.takeyourmeds.work.Grants
import app.takeyourmeds.work.ReminderChannel
import app.takeyourmeds.work.Replan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val metformin = MedicineEntity(id = "metformin", name = "Metformin", amount = "1 tablet")
    private val vitaminD = MedicineEntity(id = "vitamin-d", name = "Vitamin D", amount = "1 capsule")

    private val medicines = FakeMedicineDao(metformin, vitaminD)
    private val schedules = FakeScheduleDao(schedule("vitamin-d", "08:00"), schedule("metformin", "08:00", "20:00"))
    private val records = FakeDoseRecordDao()
    private val snoozes = FakeSnoozeDao()
    private val reminders = FakeReminders()

    private var now: Instant = instant(9)
    private val ticks = MutableStateFlow(now)

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private fun tick(to: Instant) {
        now = to
        ticks.value = to
    }

    private fun grants(
        notifications: Boolean = true,
        muted: ReminderChannel? = null,
        exact: Boolean = true,
        restricted: Boolean = false,
    ) = Grants(
        sdk = 34,
        notificationsAllowed = notifications,
        mutedChannel = muted,
        exactAlarmsAllowed = exact,
        backgroundRestricted = restricted,
    )

    private fun TestScope.today(
        grants: Grants = grants(),
        tipDue: Boolean = false,
        setupDue: Boolean = false,
    ): TodayViewModel {
        val viewModel =
            TodayViewModel(
                medicines = MedicineRepository(medicines),
                doses = DoseRepository(schedules, records, snoozes),
                tipAsk = FakeTipAsk(tipDue),
                setupAsk = FakeSetupAsk(setupDue),
                reminders = reminders,
                ticks = ticks,
                now = { now },
                zone = { WARSAW },
                grants = grants,
            )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private fun TestScope.offersOf(viewModel: TodayViewModel): List<UndoOffer> {
        val offered = mutableListOf<UndoOffer>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.undoOffers.collect(offered::add) }
        return offered
    }

    private fun TodayViewModel.row(
        medicineId: String,
        hour: Int,
    ): DoseRow =
        state.value.groups
            .flatMap { it.doses }
            .single { it.key == DoseKey(medicineId, at(hour)) }

    @Test
    fun `Doses are grouped under one header per Time, in Time order`() =
        runTest {
            val groups = today().state.value.groups

            assertEquals(
                listOf(
                    LocalTime.of(8, 0) to listOf("Metformin", "Vitamin D"),
                    LocalTime.of(20, 0) to listOf("Metformin"),
                ),
                groups.map { group -> group.at.toLocalTime() to group.doses.map { it.name } },
            )
        }

    @Test
    fun `a Dose ahead turns Due as the clock passes its Time`() =
        runTest {
            tick(instant(19, 59, second = 59))
            val today = today()
            assertEquals(DoseState.Upcoming, today.row("metformin", 20).state)

            tick(instant(20))

            assertEquals(DoseState.Due, today.row("metformin", 20).state)
        }

    @Test
    fun `marking a Due Dose taken writes its answer and keeps the row in place`() =
        runTest {
            val today = today()
            val offered = offersOf(today)
            val before =
                today.state.value.groups
                    .map { group -> group.doses.map { it.key } }

            tick(instant(12, 5))
            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Taken)

            val record = records.rows.value.single()
            assertEquals(DoseKey("metformin", at(8)), DoseKey(record.medicineId, record.scheduledAt))
            assertEquals(instant(12, 5), record.answeredAt)
            assertEquals(DoseState.Taken, today.row("metformin", 8).state)
            assertEquals(LocalTime.of(12, 5), today.row("metformin", 8).takenAt)
            assertEquals(
                before,
                today.state.value.groups
                    .map { group -> group.doses.map { it.key } },
            )
            assertEquals(listOf(UndoOffer(DoseKey("metformin", at(8)), DoseAnswer.Taken)), offered)
        }

    @Test
    fun `marking a Dose taken here writes it through the Reminders, which withdraw it under their lock`() =
        runTest {
            val today = today()

            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Taken)

            assertEquals(listOf(DoseKey("metformin", at(8))), reminders.answered)
            assertEquals(1, records.rows.value.size)
        }

    @Test
    fun `a Dose ahead cannot be marked taken`() =
        runTest {
            val today = today()
            val offered = offersOf(today)

            today.answer(DoseKey("metformin", at(20)), DoseAnswer.Taken)

            assertEquals(emptyList<Any>(), records.rows.value)
            assertEquals(emptyList<UndoOffer>(), offered)
        }

    @Test
    fun `Undo deletes the answer just written and the Dose is Due again`() =
        runTest {
            val today = today()
            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Taken)

            today.undo(DoseKey("metformin", at(8)))

            assertEquals(emptyList<Any>(), records.rows.value)
            assertEquals(DoseState.Due, today.row("metformin", 8).state)
        }

    @Test
    fun `skipping a Due Dose writes a Skipped answer, shows no time and offers its own Undo`() =
        runTest {
            val today = today()
            val offered = offersOf(today)

            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Skipped)

            assertEquals(
                DoseAnswer.Skipped,
                records.rows.value
                    .single()
                    .answer,
            )
            assertEquals(DoseState.Skipped, today.row("metformin", 8).state)
            assertEquals(null, today.row("metformin", 8).takenAt)
            assertEquals(listOf(UndoOffer(DoseKey("metformin", at(8)), DoseAnswer.Skipped)), offered)
        }

    @Test
    fun `Undo of a Skip makes the Dose Due again`() =
        runTest {
            val today = today()
            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Skipped)

            today.undo(DoseKey("metformin", at(8)))

            assertEquals(emptyList<Any>(), records.rows.value)
            assertEquals(DoseState.Due, today.row("metformin", 8).state)
        }

    @Test
    fun `Undo of either answer to a snoozed Dose puts its Snooze back`() =
        runTest {
            val key = DoseKey("metformin", at(8))
            val snooze = SnoozeEntity("metformin", at(8), until = instant(12, 10))
            snoozes.rows.value = listOf(snooze)
            val today = today()

            for (answer in DoseAnswer.entries) {
                today.answer(key, answer)
                assertEquals(emptyList<SnoozeEntity>(), snoozes.rows.value)

                today.undo(key)

                assertEquals(listOf(snooze), snoozes.rows.value)
                assertEquals(LocalTime.of(12, 10), today.row("metformin", 8).snoozedUntil)
            }
        }

    @Test
    fun `Undo re-plans with the time of the answer it took back`() =
        runTest {
            val key = DoseKey("metformin", at(8))
            val today = today()
            tick(instant(12, 9))
            today.answer(key, DoseAnswer.Taken)
            tick(instant(12, 10))

            today.undo(key)

            assertEquals(listOf<Replan>(Replan.Undone(key, instant(12, 9))), reminders.replans)
        }

    @Test
    fun `an unanswered Dose is Missed two hours after its Reminder time and can still be answered either way`() =
        runTest {
            val key = DoseKey("metformin", at(8))
            val today = today()
            val offered = offersOf(today)
            tick(instant(9, 59))
            assertEquals(DoseState.Due, today.row("metformin", 8).state)
            tick(instant(10))
            assertEquals(DoseState.Missed, today.row("metformin", 8).state)

            for ((answer, state) in listOf(
                DoseAnswer.Skipped to DoseState.Skipped,
                DoseAnswer.Taken to DoseState.Taken,
            )) {
                tick(instant(12, 5))
                today.answer(key, answer)
                assertEquals(state, today.row("metformin", 8).state)
                assertEquals(
                    instant(12, 5),
                    records.rows.value
                        .single()
                        .answeredAt,
                )

                today.undo(key)
                assertEquals(DoseState.Missed, today.row("metformin", 8).state)
            }
            assertEquals(listOf(DoseAnswer.Skipped, DoseAnswer.Taken), offered.map { it.answer })
        }

    @Test
    fun `Undo of an answer to a Dose snoozed past its bound makes it Due, not Missed`() =
        runTest {
            val key = DoseKey("metformin", at(8))
            snoozes.rows.value = listOf(SnoozeEntity("metformin", at(8), until = instant(11)))
            tick(instant(11, 10))
            val today = today()

            today.answer(key, DoseAnswer.Taken)
            today.undo(key)

            assertEquals(DoseState.Due, today.row("metformin", 8).state)
        }

    private val lateYesterday = at(23, 30, day = DAY.minusDays(1))

    private fun TodayViewModel.headers() = state.value.groups.map { it.at to it.isYesterday }

    @Test
    fun `a daily late Dose shows yesterday's first and today's apart, until yesterday's is Missed`() =
        runTest {
            schedules.rows.value = listOf(schedule("metformin", "23:30"))
            tick(instant(0, 20))
            val today = today()

            assertEquals(listOf(lateYesterday to true, at(23, 30) to false), today.headers())
            assertEquals(
                listOf(DoseState.Due, DoseState.Upcoming),
                today.state.value.groups
                    .map { it.doses.single().state },
            )

            tick(instant(1, 30))

            assertEquals(listOf(at(23, 30) to false), today.headers())
        }

    @Test
    fun `yesterday's Dose snoozed past midnight and answered late stays two hours after its answer`() =
        runTest {
            schedules.rows.value = listOf(schedule("metformin", "23:30"))
            snoozes.rows.value = listOf(SnoozeEntity("metformin", lateYesterday, until = instant(0, 15)))
            tick(instant(1, 40))
            val today = today()

            today.answer(DoseKey("metformin", lateYesterday), DoseAnswer.Taken)

            tick(instant(1, 41))
            assertEquals(
                DoseState.Taken,
                today.state.value.groups
                    .first()
                    .doses
                    .single()
                    .state,
            )
            tick(instant(3, 39))
            assertEquals(listOf(lateYesterday to true, at(23, 30) to false), today.headers())
            tick(instant(3, 40))
            assertEquals(listOf(at(23, 30) to false), today.headers())
        }

    @Test
    fun `yesterday's early Doses never come back`() =
        runTest {
            tick(instant(0, 1))

            assertEquals(listOf(at(8) to false, at(20) to false), today().headers())
        }

    @Test
    fun `once the snackbar is gone the answer stays`() =
        runTest {
            val today = today()
            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Taken)

            today.undoExpired(DoseKey("metformin", at(8)))
            today.undo(DoseKey("metformin", at(8)))

            assertEquals(1, records.rows.value.size)
        }

    @Test
    fun `the Undo offer is made once per answer, not again to a recreated screen`() =
        runTest {
            val today = today()
            val shown = mutableListOf<UndoOffer>()
            val screen =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { today.undoOffers.collect(shown::add) }

            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Taken)
            screen.cancel()
            val recreated = offersOf(today)

            assertEquals(listOf(UndoOffer(DoseKey("metformin", at(8)), DoseAnswer.Taken)), shown)
            assertEquals(emptyList<UndoOffer>(), recreated)

            today.undo(DoseKey("metformin", at(8)))
            assertEquals(emptyList<Any>(), records.rows.value)
        }

    @Test
    fun `an answer to a deleted Medicine stays on its day under the name it was answered with`() =
        runTest {
            val today = today()
            today.answer(DoseKey("metformin", at(8)), DoseAnswer.Taken)
            medicines.rows.value = listOf(vitaminD)
            schedules.rows.value = schedules.rows.value.filterNot { it.medicineId == "metformin" }

            val row = today.row("metformin", 8)

            assertEquals("Metformin" to DoseState.Taken, row.name to row.state)
        }

    @Test
    fun `a snoozed Due Dose says when it is snoozed until`() =
        runTest {
            snoozes.rows.value = listOf(SnoozeEntity("vitamin-d", at(8), until = instant(12, 10)))

            assertEquals(LocalTime.of(12, 10), today().row("vitamin-d", 8).snoozedUntil)
        }

    @Test
    fun `once its end has passed, a Snooze no longer says it is snoozed until then`() =
        runTest {
            snoozes.rows.value = listOf(SnoozeEntity("vitamin-d", at(8), until = instant(12, 10)))
            val today = today()

            tick(instant(12, 10))

            assertEquals(null, today.row("vitamin-d", 8).snoozedUntil)
            assertEquals(DoseState.Due, today.row("vitamin-d", 8).state)
        }

    @Test
    fun `a Snooze the same Medicine's next Dose ends first does not say it is snoozed until then`() =
        runTest {
            schedules.rows.value = listOf(schedule("metformin", "08:00", "10:00"))
            val today = today()

            snoozes.rows.value = listOf(SnoozeEntity("metformin", at(8), until = instant(9, 59)))
            assertEquals(LocalTime.of(9, 59), today.row("metformin", 8).snoozedUntil)

            snoozes.rows.value = listOf(SnoozeEntity("metformin", at(8), until = instant(10)))
            assertEquals(null, today.row("metformin", 8).snoozedUntil)
            assertEquals(DoseState.Due, today.row("metformin", 8).state)
        }

    @Test
    fun `a Snooze past midnight is ended by tomorrow's first Dose, which Today does not show`() =
        runTest {
            schedules.rows.value = listOf(schedule("metformin", "00:00", "23:50"))
            val late = at(23).withMinute(50)
            snoozes.rows.value = listOf(SnoozeEntity("metformin", late, until = instant(23, 55).plusSeconds(600)))
            tick(instant(23, 55))

            val rows =
                today()
                    .state.value.groups
                    .flatMap { it.doses }

            assertEquals(null, rows.single { it.key.scheduledAt == late }.snoozedUntil)
            assertEquals(listOf(at(0), late), rows.map { it.key.scheduledAt })
        }

    @Test
    fun `blocked notifications and a refused exact grant show both banners, and granting clears them on resume`() =
        runTest {
            val today = today(grants(notifications = false, exact = false))
            assertEquals(true to true, today.state.value.let { it.blocked to it.late })

            today.reread(grants())

            assertEquals(false to false, today.state.value.let { it.blocked to it.late })
        }

    @Test
    fun `a muted reminders channel blocks too, and its banner leads to that channel`() =
        runTest {
            val today = today(grants(muted = ReminderChannel.Reminders))

            assertEquals(true, today.state.value.blocked)
            assertEquals(ReminderChannel.Reminders, today.state.value.blockedChannel)
        }

    @Test
    fun `no banner shows before any Medicine has a Schedule`() =
        runTest {
            schedules.rows.value = emptyList()
            val today = today(grants(notifications = false, exact = false))

            assertEquals(false to false, today.state.value.let { it.blocked to it.late })
        }

    @Test
    fun `Restricted shows its banner, and lifting it clears the banner on resume`() =
        runTest {
            val today = today(grants(restricted = true))
            assertEquals(true, today.state.value.restricted)

            today.reread(grants())

            assertEquals(false, today.state.value.restricted)
        }

    @Test
    fun `Restricted says nothing before any Medicine has a Schedule`() =
        runTest {
            schedules.rows.value = emptyList()

            assertEquals(false, today(grants(restricted = true)).state.value.restricted)
        }

    @Test
    fun `the setup card outranks the tip card, which comes once the setup card is answered`() =
        runTest {
            val today = today(tipDue = true, setupDue = true)
            assertEquals(true to false, today.state.value.let { it.showSetupCard to it.showTipAsk })

            today.answerSetupAsk()

            assertEquals(false to true, today.state.value.let { it.showSetupCard to it.showTipAsk })
        }

    @Test
    fun `the setup card waits while reminders are blocked, and the tip card does not take its place`() =
        runTest {
            val today = today(grants(notifications = false), tipDue = true, setupDue = true)
            assertEquals(false to false, today.state.value.let { it.showSetupCard to it.showTipAsk })

            today.reread(grants())

            assertEquals(true, today.state.value.showSetupCard)
        }

    @Test
    fun `the setup card shows beside the Restricted and late banners`() =
        runTest {
            val state = today(grants(exact = false, restricted = true), setupDue = true).state.value

            assertEquals(listOf(true, true, true), listOf(state.late, state.restricted, state.showSetupCard))
        }

    @Test
    fun `a card or a banner takes the place of the full-screen empty line`() =
        runTest {
            schedules.rows.value = emptyList()
            assertEquals(true, today().state.value.nothingToShow)
            assertEquals(false, today(setupDue = true).state.value.nothingToShow)

            schedules.rows.value = listOf(schedule("metformin", "08:00", from = at(11)))
            assertEquals(true, today().state.value.nothingToShow)
            assertEquals(false, today(grants(restricted = true)).state.value.nothingToShow)
        }

    @Test
    fun `with no Medicine given Times, Today says to give one its Times`() =
        runTest {
            schedules.rows.value = emptyList()

            assertEquals(TodayEmpty.NoTimes, today().state.value.empty)
        }

    @Test
    fun `with Times that start tomorrow, Today says the next Dose is tomorrow`() =
        runTest {
            schedules.rows.value = listOf(schedule("metformin", "08:00", from = at(11)))

            val today = today()

            assertEquals(emptyList<TimeGroup>(), today.state.value.groups)
            assertEquals(TodayEmpty.NoneLeftToday, today.state.value.empty)
        }
}

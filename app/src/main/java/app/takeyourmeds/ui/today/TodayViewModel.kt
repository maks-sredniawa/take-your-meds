package app.takeyourmeds.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.MainApplication
import app.takeyourmeds.data.Dose
import app.takeyourmeds.data.DoseAnswer
import app.takeyourmeds.data.DoseKey
import app.takeyourmeds.data.DoseRepository
import app.takeyourmeds.data.DoseState
import app.takeyourmeds.data.MedicineEntity
import app.takeyourmeds.data.MedicineRepository
import app.takeyourmeds.data.WrittenAnswer
import app.takeyourmeds.data.dosesOnToday
import app.takeyourmeds.data.snoozeAheadOf
import app.takeyourmeds.data.stateAt
import app.takeyourmeds.tip.HomeTipAsk
import app.takeyourmeds.work.Grants
import app.takeyourmeds.work.ReminderChannel
import app.takeyourmeds.work.Reminders
import app.takeyourmeds.work.Replan
import app.takeyourmeds.work.SetupAsk
import app.takeyourmeds.work.readGrants
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class DoseRow(
    val key: DoseKey,
    val name: String,
    val amount: String,
    val state: DoseState,
    val takenAt: LocalTime? = null,
    val snoozedUntil: LocalTime? = null,
)

data class UndoOffer(
    val key: DoseKey,
    val answer: DoseAnswer,
)

data class TimeGroup(
    val at: LocalDateTime,
    val isYesterday: Boolean,
    val doses: List<DoseRow>,
)

/** Why Today has no Dose: no Medicine has Times yet, or every Schedule's next Dose is tomorrow. */
enum class TodayEmpty {
    NoTimes,
    NoneLeftToday,
}

/**
 * `loading` starts true so the empty state does not flash before the first read lands.
 *
 * The banners are `docs/phase-1.md` §6's, shown only while a Schedule exists. [blockedChannel] is
 * the muted channel the blocked banner leads to, or null for the app's own notification page.
 */
data class TodayUiState(
    val groups: List<TimeGroup> = emptyList(),
    val loading: Boolean = true,
    val showTipAsk: Boolean = false,
    val blocked: Boolean = false,
    val blockedChannel: ReminderChannel? = null,
    val late: Boolean = false,
    val restricted: Boolean = false,
    val showSetupCard: Boolean = false,
    val empty: TodayEmpty = TodayEmpty.NoTimes,
) {
    val nothingToShow: Boolean
        get() = groups.isEmpty() && !blocked && !restricted && !late && !showSetupCard && !showTipAsk
}

private data class Moment(
    val now: Instant,
    val zone: ZoneId,
) {
    val day: LocalDate get() = now.atZone(zone).toLocalDate()
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val medicines: MedicineRepository,
    private val doses: DoseRepository,
    private val tipAsk: HomeTipAsk,
    private val setupAsk: SetupAsk,
    private val reminders: Reminders,
    ticks: Flow<Instant>,
    private val now: () -> Instant,
    private val zone: () -> ZoneId,
    grants: Grants,
) : ViewModel() {
    private val grants = MutableStateFlow(grants)

    private val justAnswered = MutableStateFlow<WrittenAnswer?>(null)

    private val offers = Channel<UndoOffer>(Channel.CONFLATED)

    /** Each answer given here, once, for the snackbar that offers its Undo. */
    val undoOffers: Flow<UndoOffer> = offers.receiveAsFlow()

    // One collection of the clock, so a Dose list is never paired with another day's minute. Tomorrow is
    // read because its first Dose can end a Snooze that runs past midnight.
    private val dosesAroundToday: Flow<Pair<Moment, List<Dose>>> =
        ticks.flatMapLatest { now ->
            val moment = Moment(now, zone())
            doses.observeDays(moment.day.minusDays(1), moment.day.plusDays(1), moment.zone).map { moment to it }
        }

    val state: StateFlow<TodayUiState> =
        combine(
            dosesAroundToday,
            medicines.observeAll(),
            tipAsk.due,
            doses.observeAnyScheduled(),
            this.grants,
        ) { (moment, derived), all, tip, scheduled, grants ->
            val blocked = scheduled && (!grants.notificationsAllowed || grants.mutedChannel != null)
            TodayUiState(
                groups = groupsOf(derived, all.associateBy { it.id }, moment),
                loading = false,
                showTipAsk = tip,
                blocked = blocked,
                blockedChannel = grants.mutedChannel.takeIf { blocked && grants.notificationsAllowed },
                late = scheduled && !grants.exactAlarmsAllowed,
                restricted = scheduled && grants.backgroundRestricted,
                empty = if (scheduled) TodayEmpty.NoneLeftToday else TodayEmpty.NoTimes,
            )
        }.combine(setupAsk.due) { today, setupDue ->
            // Held back while blocked, the setup card still keeps the tip card away: it is the next one due.
            today.copy(showSetupCard = setupDue && !today.blocked, showTipAsk = today.showTipAsk && !setupDue)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    init {
        viewModelScope.launch { tipAsk.refreshIfDue() }
    }

    /** Due or Missed, not a Dose ahead: an early answer would silence its Reminder (`docs/phase-1.md` §3). */
    fun answer(
        key: DoseKey,
        answer: DoseAnswer,
    ) {
        val row =
            state.value.groups
                .flatMap { it.doses }
                .find { it.key == key } ?: return
        if (row.state != DoseState.Due && row.state != DoseState.Missed) return
        viewModelScope.launch {
            val medicine = medicines.observeById(key.medicineId).first() ?: return@launch
            val written = reminders.answer(key) { doses.answer(medicine, key.scheduledAt, answer, now()) }
            if (written == null) return@launch
            justAnswered.value = written
            offers.send(UndoOffer(key, answer))
        }
    }

    fun undo(key: DoseKey) {
        val written = justAnswered.value?.takeIf { it.key == key } ?: return
        justAnswered.value = null
        viewModelScope.launch {
            doses.undo(written)
            reminders.replan(Replan.Undone(key, written.record.answeredAt))
        }
    }

    fun undoExpired(key: DoseKey) {
        justAnswered.update { written -> written?.takeUnless { it.key == key } }
    }

    /** On every resume: the fix for each banner is a settings page the user comes back from. */
    fun reread(grants: Grants) {
        this.grants.value = grants
    }

    fun answerTipAsk() {
        viewModelScope.launch { tipAsk.answer() }
    }

    fun answerSetupAsk() {
        viewModelScope.launch { setupAsk.answer() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MainApplication
                    TodayViewModel(
                        app.container.medicines,
                        app.container.doses,
                        app.container.homeTipAsk,
                        app.container.setupAsk,
                        app.container.reminders,
                        minuteTicks(),
                        Instant::now,
                        ZoneId::systemDefault,
                        app.readGrants(),
                    )
                }
            }
    }
}

private val WrittenAnswer.key: DoseKey get() = DoseKey(record.medicineId, record.scheduledAt)

private fun groupsOf(
    doses: List<Dose>,
    medicines: Map<String, MedicineEntity>,
    moment: Moment,
): List<TimeGroup> =
    dosesOnToday(moment.now, moment.zone, doses)
        .mapNotNull { dose -> rowOf(dose, doses, medicines[dose.medicineId], moment) }
        .groupBy { it.key.scheduledAt }
        .toSortedMap()
        .map { (at, rows) ->
            TimeGroup(
                at,
                at.toLocalDate() < moment.day,
                rows.sortedWith(compareBy({ it.name.lowercase() }, { it.key.medicineId })),
            )
        }

/** A Dose of a deleted Medicine is shown only while it carries its answer, under the name it was answered with. */
private fun rowOf(
    dose: Dose,
    doses: List<Dose>,
    medicine: MedicineEntity?,
    moment: Moment,
): DoseRow? {
    val record = dose.record
    val state = stateAt(dose, moment.now, doses)
    return DoseRow(
        key = dose.key,
        name = medicine?.name ?: record?.medicineName ?: return null,
        amount = medicine?.amount ?: record?.medicineAmount ?: return null,
        state = state,
        takenAt =
            record
                ?.takeIf { state == DoseState.Taken }
                ?.answeredAt
                ?.atZone(moment.zone)
                ?.toLocalTime(),
        snoozedUntil =
            snoozeAheadOf(dose, moment.now, doses)
                ?.takeIf { state == DoseState.Due }
                ?.atZone(moment.zone)
                ?.toLocalTime(),
    )
}

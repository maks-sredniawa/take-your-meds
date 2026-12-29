package app.takeyourmeds.ui.medicines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.MainApplication
import app.takeyourmeds.data.DoseRepository
import app.takeyourmeds.data.MedicineEntity
import app.takeyourmeds.data.MedicineRepository
import app.takeyourmeds.data.normalisedTimes
import app.takeyourmeds.work.Reminders
import app.takeyourmeds.work.Replan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

data class MedicineEditorUiState(
    val name: String = "",
    val amount: String = "",
    val note: String = "",
    /** Sorted and distinct, as a Schedule stores them. Empty means the Medicine is not reminded. */
    val times: List<LocalTime> = emptyList(),
    val saving: Boolean = false,
    /** Set once, when the save has landed. The screen watches it and leaves. */
    val saved: Boolean = false,
    /** The save put the first Schedule in force, so the screen hands over to the asks (`docs/phase-1.md` §4). */
    val firstSchedule: Boolean = false,
) {
    val canSave: Boolean get() = name.isNotBlank() && amount.isNotBlank() && !saving
}

class MedicineEditorViewModel(
    private val medicineId: String?,
    private val repository: MedicineRepository,
    private val doses: DoseRepository,
    private val reminders: Reminders,
    private val savedState: SavedStateHandle,
    private val now: () -> LocalDateTime = LocalDateTime::now,
) : ViewModel() {
    private val _state = MutableStateFlow(MedicineEditorUiState())
    val state: StateFlow<MedicineEditorUiState> = _state.asStateFlow()

    // Kept across process death, so a save cut short and tapped again rewrites its row instead of adding a second.
    private val id: String =
        medicineId ?: savedState[KEY_ID] ?: UUID.randomUUID().toString().also { savedState[KEY_ID] = it }

    init {
        val draft = savedState.draft()
        when {
            draft == null -> if (medicineId != null) viewModelScope.launch { load(medicineId) }
            savedState.get<Boolean>(KEY_SAVING) == true -> viewModelScope.launch { resumeSave(draft) }
            else -> _state.value = draft
        }
    }

    // Read once rather than collected: a change arriving while the user types would overwrite
    // what they have half-written.
    private suspend fun load(medicineId: String) {
        val medicine = repository.observeById(medicineId).first() ?: return
        val times = doses.timesOf(medicineId)
        edit {
            it.copy(
                name = medicine.name,
                amount = medicine.amount,
                note = medicine.note.orEmpty(),
                times = times,
            )
        }
    }

    /** The process died after Save was tapped: leave if the write landed, otherwise hand the draft back. */
    private suspend fun resumeSave(draft: MedicineEditorUiState) {
        _state.value = draft.copy(saving = true)
        val stored = repository.observeById(id).first()
        val landed = stored != null && draft.appliedTo(stored) == stored && doses.timesOf(id) == draft.times
        savedState[KEY_SAVING] = landed
        _state.value = draft.copy(saved = landed)
    }

    private fun edit(change: (MedicineEditorUiState) -> MedicineEditorUiState) =
        savedState.keep(_state.updateAndGet(change))

    fun setName(value: String) = edit { it.copy(name = value) }

    fun setAmount(value: String) = edit { it.copy(amount = value) }

    fun setNote(value: String) = edit { it.copy(note = value) }

    fun addTime(time: LocalTime) = edit { it.copy(times = normalisedTimes(it.times + time)) }

    fun changeTime(
        from: LocalTime,
        to: LocalTime,
    ) = edit { it.copy(times = normalisedTimes(it.times - from + to)) }

    fun removeTime(time: LocalTime) = edit { it.copy(times = it.times - time) }

    fun save() {
        val snapshot = _state.value
        if (!snapshot.canSave) return
        _state.update { it.copy(saving = true) }
        savedState[KEY_SAVING] = true
        viewModelScope.launch {
            val stored = repository.observeById(id).first()
            val medicine = snapshot.appliedTo(stored ?: MedicineEntity(id = id, name = "", amount = ""))
            val scheduledBefore = doses.anyScheduled()
            repository.save(medicine)
            doses.saveTimes(medicine.id, snapshot.times, now())
            reminders.replan(Replan.Arm)
            val firstSchedule = !scheduledBefore && snapshot.times.isNotEmpty()
            _state.update { it.copy(saving = false, saved = true, firstSchedule = firstSchedule) }
        }
    }

    companion object {
        fun factoryFor(medicineId: String?): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MainApplication
                    MedicineEditorViewModel(
                        medicineId,
                        app.container.medicines,
                        app.container.doses,
                        app.container.reminders,
                        createSavedStateHandle(),
                    )
                }
            }
    }
}

private const val KEY_ID = "id"
private const val KEY_NAME = "name"
private const val KEY_AMOUNT = "amount"
private const val KEY_NOTE = "note"
private const val KEY_TIMES = "times"
private const val KEY_SAVING = "saving"

private fun MedicineEditorUiState.appliedTo(medicine: MedicineEntity) =
    medicine.copy(
        name = name.trim(),
        amount = amount.trim(),
        note = note.trim().takeIf(String::isNotBlank),
    )

private fun SavedStateHandle.keep(state: MedicineEditorUiState) {
    this[KEY_NAME] = state.name
    this[KEY_AMOUNT] = state.amount
    this[KEY_NOTE] = state.note
    this[KEY_TIMES] = state.times.map(LocalTime::toSecondOfDay).toIntArray()
}

/** Null until something was loaded or typed. */
private fun SavedStateHandle.draft(): MedicineEditorUiState? {
    val times = get<IntArray>(KEY_TIMES) ?: return null
    return MedicineEditorUiState(
        name = get<String>(KEY_NAME).orEmpty(),
        amount = get<String>(KEY_AMOUNT).orEmpty(),
        note = get<String>(KEY_NOTE).orEmpty(),
        times = times.map { LocalTime.ofSecondOfDay(it.toLong()) },
    )
}

package app.takeyourmeds.ui.wipe

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.MainApplication
import app.takeyourmeds.data.savePreservedCopy
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** Long enough for the line to be seen, and announced, again after a second try. */
private const val UNCHANGED_LINE_AWAY_MS = 400L

enum class CopySave { NotYet, Saving, Saved, Failed, NoPicker }

enum class Retry { NotYet, Running, Unchanged }

data class SchemaMismatchUiState(
    val save: CopySave = CopySave.NotYet,
    val noMailApp: Boolean = false,
    val retry: Retry = Retry.NotYet,
)

/** Reads nothing from `AppContainer`: while this screen shows, the database must stay closed (ADR-0001). */
class SchemaMismatchViewModel(
    private val saveCopy: suspend (File, String) -> Boolean,
    private val judgeAgain: suspend () -> Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(SchemaMismatchUiState())
    val state: StateFlow<SchemaMismatchUiState> = _state.asStateFlow()

    fun save(
        preservedCopy: File,
        destination: String,
    ) {
        _state.update { it.copy(save = CopySave.Saving) }
        viewModelScope.launch {
            val saved = saveCopy(preservedCopy, destination)
            _state.update { it.copy(save = if (saved) CopySave.Saved else CopySave.Failed) }
        }
    }

    fun tryAgain() {
        if (_state.value.retry == Retry.Running || _state.value.save == CopySave.Saving) return
        _state.update { it.copy(retry = Retry.Running) }
        viewModelScope.launch {
            if (judgeAgain()) {
                _state.value = SchemaMismatchUiState()
            } else {
                delay(UNCHANGED_LINE_AWAY_MS)
                _state.update { it.copy(retry = Retry.Unchanged) }
            }
        }
    }

    fun pickerMissing() = _state.update { it.copy(save = CopySave.NoPicker) }

    fun mailHandedOff(opened: Boolean) = _state.update { it.copy(noMailApp = !opened) }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val application = this[APPLICATION_KEY] as MainApplication
                    SchemaMismatchViewModel(
                        saveCopy = { copy, destination -> application.savePreservedCopy(copy, destination.toUri()) },
                        judgeAgain = { application.tryAgain().await() },
                    )
                }
            }
    }
}

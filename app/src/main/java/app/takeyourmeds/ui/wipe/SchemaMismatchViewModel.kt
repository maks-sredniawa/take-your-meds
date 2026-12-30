package app.takeyourmeds.ui.wipe

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.data.savePreservedCopy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class CopySave { NotYet, Saving, Saved, Failed, NoPicker }

data class SchemaMismatchUiState(
    val save: CopySave = CopySave.NotYet,
    val noMailApp: Boolean = false,
)

/** Reads nothing from `AppContainer`: while this screen shows, the database must stay closed (ADR-0001). */
class SchemaMismatchViewModel(
    private val saveCopy: suspend (String) -> Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow(SchemaMismatchUiState())
    val state: StateFlow<SchemaMismatchUiState> = _state.asStateFlow()

    fun save(destination: String) {
        _state.update { it.copy(save = CopySave.Saving) }
        viewModelScope.launch {
            val saved = saveCopy(destination)
            _state.update { it.copy(save = if (saved) CopySave.Saved else CopySave.Failed) }
        }
    }

    fun pickerMissing() = _state.update { it.copy(save = CopySave.NoPicker) }

    fun mailHandedOff(opened: Boolean) = _state.update { it.copy(noMailApp = !opened) }

    companion object {
        fun factoryFor(preservedCopy: File): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val application = this[APPLICATION_KEY]!!
                    SchemaMismatchViewModel { application.savePreservedCopy(preservedCopy, it.toUri()) }
                }
            }
    }
}

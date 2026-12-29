package app.takeyourmeds.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.work.PhoneLimits
import app.takeyourmeds.work.readPhoneLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class SetupRow {
    Autostart,
    Battery,
}

/** [failed] is the row whose last tap opened nothing. */
data class SetupUiState(
    val limits: PhoneLimits,
    val failed: SetupRow? = null,
)

class SetupViewModel(
    initial: PhoneLimits,
) : ViewModel() {
    private val _state = MutableStateFlow(SetupUiState(initial))
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    fun reread(limits: PhoneLimits) = _state.update { it.copy(limits = limits) }

    fun handedOff(
        row: SetupRow,
        opened: Boolean,
    ) = _state.update { it.copy(failed = row.takeUnless { opened }) }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SetupViewModel(this[APPLICATION_KEY]!!.readPhoneLimits()) }
            }
    }
}

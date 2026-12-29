package app.takeyourmeds.ui.firstrun

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.MainApplication
import app.takeyourmeds.data.AppPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Start {
    Unread,
    FirstRun,
    App,
}

data class FirstRunUiState(
    val start: Start = Start.Unread,
)

class FirstRunViewModel(
    private val preferences: AppPreferences,
) : ViewModel() {
    val state: StateFlow<FirstRunUiState> =
        preferences.onboardingDone
            .map { done -> FirstRunUiState(if (done) Start.App else Start.FirstRun) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FirstRunUiState())

    fun finish() {
        viewModelScope.launch { preferences.setOnboardingDone(true) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer { FirstRunViewModel((this[APPLICATION_KEY] as MainApplication).preferences) }
            }
    }
}

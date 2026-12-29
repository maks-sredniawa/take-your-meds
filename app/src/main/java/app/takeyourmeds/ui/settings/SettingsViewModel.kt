package app.takeyourmeds.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.takeyourmeds.MainApplication
import app.takeyourmeds.data.AppPreferences
import app.takeyourmeds.data.ThemeMode
import app.takeyourmeds.theme.applyThemeMode
import app.takeyourmeds.work.PhoneLimits
import app.takeyourmeds.work.readPhoneLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val materialYou: Boolean = false,
    val showSetup: Boolean = false,
)

class SettingsViewModel(
    private val preferences: AppPreferences,
    limits: PhoneLimits,
) : ViewModel() {
    private val limits = MutableStateFlow(limits)

    val state: StateFlow<SettingsUiState> =
        combine(preferences.themeMode, preferences.materialYou, this.limits) { theme, materialYou, limits ->
            SettingsUiState(theme, materialYou, showSetup = limits.needsSetup)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SettingsUiState(showSetup = limits.needsSetup),
        )

    fun reread(limits: PhoneLimits) {
        this.limits.value = limits
    }

    /**
     * **Both halves, and in this order.**
     *
     * [applyThemeMode] moves the *window* — the background painted before Compose composes — which
     * Compose cannot reach. Writing the preference alone repaints the app
     * and leaves the window following the phone. Applying it alone repaints the window and forgets
     * the choice on the next cold start. See `theme/NightMode.kt`.
     */
    fun setThemeMode(mode: ThemeMode) {
        applyThemeMode(mode)
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setMaterialYou(enabled: Boolean) {
        viewModelScope.launch { preferences.setMaterialYou(enabled) }
    }

    /**
     * Every setting back to how the app came, then the two halves the store does not hold: the
     * theme's window half, as in [setThemeMode], and the language, which the platform keeps
     * ([setAppLanguage]). Language last, because it recreates the Activity.
     */
    fun restoreDefaults() {
        viewModelScope.launch {
            preferences.restoreDefaults()
            applyThemeMode(preferences.themeModeNow())
            setAppLanguage(null)
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MainApplication
                    // Preferences, not the container: Settings is reachable while the schema gate
                    // is open, and forcing the container here would be forcing Room.
                    SettingsViewModel(app.preferences, app.readPhoneLimits())
                }
            }
    }
}

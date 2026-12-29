package app.takeyourmeds.work

import app.takeyourmeds.data.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Today's one mention of the setup screen (`docs/phase-2.md` §5). */
interface SetupAsk {
    val due: Flow<Boolean>

    /** Opening the screen or *Not now*: either ends the ask on this install. */
    suspend fun answer()
}

class FirstReminderSetupAsk(
    private val preferences: AppPreferences,
    private val hasAutostartScreen: () -> Boolean,
) : SetupAsk {
    override val due: Flow<Boolean> =
        combine(preferences.reminderSeen, preferences.setupAnswered) { seen, answered ->
            seen && !answered && hasAutostartScreen()
        }

    override suspend fun answer() = preferences.markSetupAnswered()
}

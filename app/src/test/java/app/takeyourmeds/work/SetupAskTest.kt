package app.takeyourmeds.work

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.takeyourmeds.data.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SetupAskTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences by lazy {
        AppPreferences(PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("app.preferences_pb") })
    }

    @After fun tearDown() = scope.cancel()

    private fun ask(autostartScreen: Boolean = true) = FirstReminderSetupAsk(preferences) { autostartScreen }

    @Test
    fun `it waits for the first Reminder`() =
        runBlocking {
            assertFalse(ask().due.first())

            preferences.markReminderSeen()

            assertTrue(ask().due.first())
        }

    @Test
    fun `it is never due on a phone without the autostart screen`() =
        runBlocking {
            preferences.markReminderSeen()

            assertFalse(ask(autostartScreen = false).due.first())
        }

    @Test
    fun `once answered, no later Reminder brings it back`() =
        runBlocking {
            preferences.markReminderSeen()
            ask().answer()

            preferences.markReminderSeen()

            assertFalse(ask().due.first())
        }
}

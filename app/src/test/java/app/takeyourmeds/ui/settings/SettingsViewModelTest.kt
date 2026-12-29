package app.takeyourmeds.ui.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import app.takeyourmeds.data.AppPreferences
import app.takeyourmeds.work.PhoneLimits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences by lazy {
        AppPreferences(PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("app.preferences_pb") })
    }
    private val stock = PhoneLimits(autostartScreen = false, backgroundRestricted = false, batteryExempt = false)

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val opened = mutableListOf<SettingsViewModel>()

    private fun settings(limits: PhoneLimits) = SettingsViewModel(preferences, limits).also(opened::add)

    /** The state outlives its last collector by five seconds, which would reach Main after it is reset. */
    @After
    fun tearDown() {
        runBlocking {
            opened.forEach {
                it.viewModelScope.coroutineContext.job
                    .cancelAndJoin()
            }
        }
        scope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `the Reminders section is there from the first frame, and only on a phone that needs it`() {
        assertFalse(settings(stock).state.value.showSetup)
        assertTrue(settings(stock.copy(autostartScreen = true)).state.value.showSetup)
    }

    @Test
    fun `lifting Restricted removes the section on resume`() =
        runBlocking<Unit> {
            val settings = settings(stock.copy(backgroundRestricted = true))
            assertTrue(settings.state.value.showSetup)

            settings.reread(stock)

            withTimeout(5_000) { settings.state.first { !it.showSetup } }
        }
}

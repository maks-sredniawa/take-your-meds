package app.takeyourmeds.ui.firstrun

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import app.takeyourmeds.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunViewModelTest {
    private val stored = MutableStateFlow<Preferences?>(null)
    private val store =
        object : DataStore<Preferences> {
            override val data = stored.filterNotNull()

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                transform(stored.value ?: emptyPreferences()).also { stored.value = it }
        }

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private fun TestScope.openedViewModel(): FirstRunViewModel {
        val viewModel = FirstRunViewModel(AppPreferences(store))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    @Test
    fun `neither the first run nor the app opens before the flag has been read`() =
        runTest {
            assertEquals(Start.Unread, openedViewModel().state.value.start)
        }

    @Test
    fun `an install without the flag opens on the first run, and on the app once it is finished`() =
        runTest {
            stored.value = emptyPreferences()
            val viewModel = openedViewModel()
            assertEquals(Start.FirstRun, viewModel.state.value.start)

            viewModel.finish()

            assertEquals(Start.App, viewModel.state.value.start)
            assertEquals(Start.App, openedViewModel().state.value.start)
        }

    @Test
    fun `an install carrying the flag opens on the app`() =
        runTest {
            stored.value = preferencesOf(booleanPreferencesKey("onboarding_done") to true)

            assertEquals(Start.App, openedViewModel().state.value.start)
        }
}

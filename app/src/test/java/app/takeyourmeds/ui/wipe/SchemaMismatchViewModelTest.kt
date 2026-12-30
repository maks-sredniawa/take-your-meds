package app.takeyourmeds.ui.wipe

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SchemaMismatchViewModelTest {
    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `a copy counts as saved only once the write has finished`() {
        val write = CompletableDeferred<Boolean>()
        val screen = SchemaMismatchViewModel { write.await() }

        screen.save("content://somewhere")
        assertEquals(CopySave.Saving, screen.state.value.save)

        write.complete(true)
        assertEquals(CopySave.Saved, screen.state.value.save)
    }

    @Test
    fun `a phone with no file picker is not told to try another place`() {
        val screen = SchemaMismatchViewModel { true }

        screen.pickerMissing()

        assertEquals(CopySave.NoPicker, screen.state.value.save)
    }

    @Test
    fun `a failed save takes back an earlier one, whose file it may have replaced`() {
        var works = true
        val screen = SchemaMismatchViewModel { works }

        screen.save("content://somewhere")
        works = false
        screen.save("content://somewhere")

        assertEquals(CopySave.Failed, screen.state.value.save)
    }
}

package app.takeyourmeds.ui.wipe

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SchemaMismatchViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val copy = File("db-20261113T080000Z.db")

    @Before fun setMain() = Dispatchers.setMain(dispatcher)

    @After fun resetMain() = Dispatchers.resetMain()

    @Test
    fun `a copy counts as saved only once the write has finished`() {
        val write = CompletableDeferred<Boolean>()
        val screen = screen(saveCopy = { write.await() })

        screen.save(copy, "content://somewhere")
        assertEquals(CopySave.Saving, screen.state.value.save)

        write.complete(true)
        assertEquals(CopySave.Saved, screen.state.value.save)
    }

    @Test
    fun `a phone with no file picker is not told to try another place`() {
        val screen = screen()

        screen.pickerMissing()

        assertEquals(CopySave.NoPicker, screen.state.value.save)
    }

    @Test
    fun `a failed save takes back an earlier one, whose file it may have replaced`() {
        var works = true
        val screen = screen(saveCopy = { works })

        screen.save(copy, "content://somewhere")
        works = false
        screen.save(copy, "content://somewhere")

        assertEquals(CopySave.Failed, screen.state.value.save)
    }

    @Test
    fun `a second try that changes nothing takes the line away before saying it again`() {
        val screen = screen(judgeAgain = { false })

        repeat(2) {
            screen.tryAgain()
            assertEquals(Retry.Running, screen.state.value.retry)
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(Retry.Unchanged, screen.state.value.retry)
        }
    }

    @Test
    fun `a tap during a run starts no other`() {
        val answer = CompletableDeferred<Boolean>()
        var runs = 0
        val screen =
            screen(
                judgeAgain = {
                    runs++
                    answer.await()
                },
            )

        repeat(2) { screen.tryAgain() }

        assertEquals(1, runs)
    }

    @Test
    fun `a try that changed the state takes back a save of the copy before it`() {
        val screen = screen(judgeAgain = { true })
        screen.save(copy, "content://somewhere")

        screen.tryAgain()

        assertEquals(SchemaMismatchUiState(), screen.state.value)
    }

    @Test
    fun `no try runs while a copy is being saved`() {
        var runs = 0
        val screen =
            screen(
                saveCopy = { CompletableDeferred<Boolean>().await() },
                judgeAgain = {
                    runs++
                    true
                },
            )
        screen.save(copy, "content://somewhere")

        screen.tryAgain()

        assertEquals(0, runs)
        assertEquals(CopySave.Saving, screen.state.value.save)
    }

    private fun screen(
        saveCopy: suspend () -> Boolean = { true },
        judgeAgain: suspend () -> Boolean = { false },
    ) = SchemaMismatchViewModel(saveCopy = { _, _ -> saveCopy() }, judgeAgain = judgeAgain)
}

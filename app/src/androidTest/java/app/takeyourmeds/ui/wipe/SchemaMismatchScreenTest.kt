package app.takeyourmeds.ui.wipe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.takeyourmeds.R
import app.takeyourmeds.SchemaMismatch
import app.takeyourmeds.data.APP_SCHEMA_VERSION
import app.takeyourmeds.data.DAMAGED_USER_VERSION
import app.takeyourmeds.data.UNOPENABLE_USER_VERSION
import app.takeyourmeds.data.savePreservedCopy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile

@RunWith(AndroidJUnit4::class)
class SchemaMismatchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var startedFresh = 0

    @Test
    fun bothVariantsSayFirstThatRemindersStopped() {
        show(fromVersion = APP_SCHEMA_VERSION + 1)

        compose.onNodeWithText(string(R.string.schema_mismatch_title)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.schema_mismatch_loss)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.schema_mismatch_body)).assertExists()
        compose.onNodeWithText(string(R.string.schema_mismatch_unreadable)).assertDoesNotExist()
    }

    @Test
    fun aFileFromAnotherVersionOffersNoEmptyAppEvenAfterASave() {
        show(fromVersion = APP_SCHEMA_VERSION + 1, save = CopySave.Saved)

        compose.onNodeWithText(string(R.string.schema_mismatch_start_over)).assertExists()
        compose.onNodeWithText(string(R.string.schema_mismatch_start_fresh_action)).assertDoesNotExist()
    }

    @Test
    fun aFileThatOnlyFailedToOpenAsksForAnotherTryAndOffersNoEmptyApp() {
        show(fromVersion = UNOPENABLE_USER_VERSION, save = CopySave.Saved, wipeOnConsent = true)

        compose.onNodeWithText(string(R.string.schema_mismatch_unopenable)).assertExists()
        compose.onNodeWithText(string(R.string.schema_mismatch_save_action)).assertExists()
        compose.onNodeWithText(string(R.string.schema_mismatch_start_over_title)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.schema_mismatch_start_fresh_action)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.schema_mismatch_continue)).assertDoesNotExist()
    }

    @Test
    fun anEmptyAppIsOutOfReachUntilTheCopyIsSaved() {
        for (save in CopySave.entries - CopySave.Saved) assertFalse(offersAnEmptyApp(save))
        assertTrue(offersAnEmptyApp(CopySave.Saved))
    }

    @Test
    fun startingEmptyAsksFirst() {
        show(fromVersion = DAMAGED_USER_VERSION, save = CopySave.Saved)
        val action = compose.onNodeWithText(string(R.string.schema_mismatch_start_fresh_action))

        action.performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.action_cancel)).performClick()
        assertEquals(0, startedFresh)

        action.performScrollTo().performClick()
        compose.onNodeWithText(string(R.string.schema_mismatch_start_fresh_confirm)).performClick()
        assertEquals(1, startedFresh)
    }

    @Test
    fun aSaveWritesAnArchiveThatOpens() {
        val copy = temp.newFile("db-20261230T195747Z.db").apply { writeText("rows") }
        val target = temp.newFile("saved.zip").apply { writeText("an older and longer file".repeat(100)) }

        assertTrue(runBlocking { context.savePreservedCopy(copy, target.toUri()) })

        ZipFile(target).use { assertEquals(listOf(copy.name), it.entries().toList().map { entry -> entry.name }) }
    }

    @Test
    fun aSaveThatCannotWriteSaysSo() {
        val copy = temp.newFile("db-20261230T195747Z.db")
        val nowhere = File(temp.root, "missing/saved.zip")

        assertFalse(runBlocking { context.savePreservedCopy(copy, nowhere.toUri()) })
    }

    private fun offersAnEmptyApp(save: CopySave): Boolean {
        state = SchemaMismatchUiState(save)
        if (!shown) show(DAMAGED_USER_VERSION, save)
        compose.waitForIdle()
        val action = compose.onNodeWithText(string(R.string.schema_mismatch_start_fresh_action))
        return runCatching { action.assertIsEnabled() }.isSuccess.also { if (!it) action.assertIsNotEnabled() }
    }

    private var shown = false
    private var state by mutableStateOf(SchemaMismatchUiState())

    private fun show(
        fromVersion: Int,
        save: CopySave = CopySave.NotYet,
        wipeOnConsent: Boolean = false,
    ) {
        shown = true
        state = SchemaMismatchUiState(save)
        val mismatch =
            SchemaMismatch(
                preservedCopy = File("db-20261113T080000Z.db"),
                fromVersion = fromVersion,
                toVersion = APP_SCHEMA_VERSION,
                wipeOnConsent = wipeOnConsent,
            )
        compose.setContent {
            SchemaMismatchContent(mismatch, state, onSave = {}, onWrite = {}, onContinue = { startedFresh++ })
        }
    }

    private fun string(id: Int): String = context.getString(id)
}

package app.takeyourmeds

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.takeyourmeds.data.APP_SCHEMA_VERSION
import app.takeyourmeds.data.DAMAGED_USER_VERSION
import app.takeyourmeds.data.PRESERVED_DIRECTORY
import app.takeyourmeds.data.UNOPENABLE_USER_VERSION
import app.takeyourmeds.data.checkpointedDatabase
import app.takeyourmeds.data.damagePage
import app.takeyourmeds.data.launchOver
import app.takeyourmeds.data.medicineNames
import app.takeyourmeds.data.rootPageOf
import app.takeyourmeds.data.schemaBlocksBackgroundWork
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TryAgainTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun aLaunchThatCannotMakeACopyRefusesInsteadOfCrashing() {
        val anotherVersion = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION + 1)
        for (database in listOf(damagedDatabase(), anotherVersion)) {
            val apps =
                listOf(
                    temp.launchOver<ReleaseShaped>(database, filesWithoutRoom()),
                    temp.launchOver<DebugShaped>(database, filesWithoutRoom()),
                )
            for (app in apps) {
                assertNotNull(app.schemaMismatch.value)
                assertNull(app.schemaMismatch.value?.preservedCopy)
                assertTrue(app.schemaBlocksBackgroundWork())
                assertThrows(IllegalStateException::class.java) { app.consentToWipe() }
                assertTrue(database.exists())
                assertEquals(0, app.opened)
            }
        }
    }

    @Test
    fun aDatabaseThatOpensByNowIsOpened() {
        val database = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION)
        assertTrue(database.setReadable(false))
        val app = temp.launchOver<ReleaseShaped>(database)
        assertEquals("fixture", UNOPENABLE_USER_VERSION, app.schemaMismatch.value?.fromVersion)
        assertTrue(database.setReadable(true))

        assertTrue(app.tryAgainAndWait())

        assertNull(app.schemaMismatch.value)
        assertEquals(1, app.opened)
        assertEquals(listOf("Metformin"), medicineNames(database))
    }

    @Test
    fun aDatabaseStillRefusedIsKeptAndTheAnswerIsThatNothingChanged() {
        val database = damagedDatabase()
        val files = filesWithoutRoom()
        val app = temp.launchOver<ReleaseShaped>(database, files)
        val before = app.schemaMismatch.value

        assertFalse(app.tryAgainAndWait())

        assertNotNull(before)
        assertEquals(before, app.schemaMismatch.value)
        assertTrue(database.exists())
        assertEquals(0, app.opened)
    }

    @Test
    fun aCopyIsMadeOnceThereIsRoom() {
        val database = damagedDatabase()
        val files = filesWithoutRoom()
        val app = temp.launchOver<ReleaseShaped>(database, files)
        assertTrue(File(files, PRESERVED_DIRECTORY).delete())

        assertTrue(app.tryAgainAndWait())

        val mismatch = app.schemaMismatch.value!!
        assertEquals(DAMAGED_USER_VERSION, mismatch.fromVersion)
        assertArrayEquals(database.readBytes(), mismatch.preservedCopy!!.readBytes())
        assertTrue(mismatch.canStartEmpty)
        assertEquals(0, app.opened)
    }

    @Test
    fun aTapDuringARunJoinsIt() {
        val database = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION)
        assertTrue(database.setReadable(false))
        val app = temp.launchOver<ReleaseShaped>(database)
        assertTrue(database.setReadable(true))

        val runs = mutableListOf<Deferred<Boolean>>()
        onMain { repeat(2) { runs += app.tryAgain() } }
        runBlocking { withTimeout(10_000) { runs.forEach { it.await() } } }

        assertSame(runs[0], runs[1])
        assertEquals(1, app.opened)
    }

    private fun damagedDatabase(): File =
        temp.checkpointedDatabase(version = APP_SCHEMA_VERSION).also { damagePage(it, rootPageOf(it, "medicines")) }

    /** A file where the folder of copies goes, so every write there fails, as on a full disk. */
    private fun filesWithoutRoom(): File =
        temp.newFolder().also { assertTrue(File(it, PRESERVED_DIRECTORY).createNewFile()) }

    private fun MainApplication.tryAgainAndWait(): Boolean {
        lateinit var run: Deferred<Boolean>
        onMain { run = tryAgain() }
        return runBlocking { withTimeout(10_000) { run.await() } }
    }

    private fun onMain(action: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(action)
}

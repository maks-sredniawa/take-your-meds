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
import app.takeyourmeds.data.withHotJournal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ConsentToWipeTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun aDatabaseStillDamagedIsDeletedAndItsCopyStays() {
        val database = damagedDatabase()
        val damaged = database.readBytes()
        val app = launchRelease(database)

        app.consentAndSettle()

        assertFalse(database.exists())
        assertArrayEquals(damaged, app.preservedCopy().readBytes())
        assertEquals(1, app.opened)
    }

    @Test
    fun aDatabaseOfAnotherVersionIsNeverDeletedWithoutTheFallback() {
        val database = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION + 1)
        val app = launchRelease(database)

        assertThrows(IllegalStateException::class.java) { app.consentToWipe() }

        assertEquals(listOf("Metformin"), medicineNames(database))
        assertEquals(APP_SCHEMA_VERSION + 1, app.schemaMismatch.value?.fromVersion)
        assertEquals(0, app.opened)
    }

    @Test
    fun aDatabaseHealthyByTheSecondReadIsOpenedAndKept() {
        val database = damagedDatabase()
        val app = launchRelease(database)
        temp.checkpointedDatabase(version = APP_SCHEMA_VERSION).copyTo(database, overwrite = true)

        app.consentAndSettle()

        assertEquals(listOf("Metformin"), medicineNames(database))
        assertEquals(null, app.schemaMismatch.value)
        assertEquals(1, app.opened)
    }

    @Test
    fun aDatabaseUnopenableByTheSecondReadIsKeptAndStillRefused() {
        val database = damagedDatabase()
        val app = launchRelease(database)
        makeUnopenable(database)

        app.consentAndSettle()

        assertTrue(database.exists())
        assertEquals(UNOPENABLE_USER_VERSION, app.schemaMismatch.value?.fromVersion)
        assertEquals(0, app.opened)
    }

    @Test
    fun aDatabaseOfAnotherVersionByTheSecondReadIsKeptAndStillRefused() {
        val database = damagedDatabase()
        val app = launchRelease(database)
        temp.checkpointedDatabase(version = APP_SCHEMA_VERSION + 1).copyTo(database, overwrite = true)

        app.consentAndSettle()

        assertEquals(listOf("Metformin"), medicineNames(database))
        assertEquals(APP_SCHEMA_VERSION + 1, app.schemaMismatch.value?.fromVersion)
        assertEquals(0, app.opened)
    }

    @Test
    fun aDatabaseThatOnlyFailedToOpenIsCopiedAndRefusedWithNoEmptyApp() {
        val database = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION)
        makeUnopenable(database)

        for (app in listOf(launchRelease(database), temp.launchOver<DebugShaped>(database))) {
            assertEquals(UNOPENABLE_USER_VERSION, app.schemaMismatch.value?.fromVersion)
            assertTrue(app.preservedCopy().isFile)
            assertThrows(IllegalStateException::class.java) { app.consentToWipe() }
            assertTrue(database.exists())
            assertEquals(0, app.opened)
        }
    }

    @Test
    fun aDoubleTapOpensTheAppOnce() {
        val database = damagedDatabase()
        val app = launchRelease(database)

        onMain { repeat(2) { app.consentToWipe() } }
        app.settle(DAMAGED_USER_VERSION)
        onMain { app.consentToWipe() }

        assertEquals(1, app.opened)
    }

    @Test
    fun anotherVersionIsLeftToRoomWhereTheFallbackIsOn() {
        val database = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION + 1)
        val app = temp.launchOver<DebugShaped>(database)

        app.consentAndSettle()

        assertTrue(database.exists())
        assertEquals(1, app.opened)
    }

    @Test
    fun aDamagedFileThatCouldNotBeDeletedIsStillRefused() {
        val database = File(temp.newFolder(), "cut-off.db").apply { writeBytes(ByteArray(50)) }
        val app = launchRelease(database)
        assertTrue(database.parentFile!!.setWritable(false))

        onMain { app.consentToWipe() }
        runBlocking { withTimeout(10_000) { app.consent!!.join() } }
        assertTrue(database.parentFile!!.setWritable(true))

        assertTrue("fixture: the delete must fail", database.exists())
        assertEquals(DAMAGED_USER_VERSION, app.schemaMismatch.value?.fromVersion)
        assertEquals(0, app.opened)
    }

    private fun damagedDatabase(): File =
        temp.checkpointedDatabase(version = APP_SCHEMA_VERSION).also { damagePage(it, rootPageOf(it, "medicines")) }

    /** An unfinished transaction beside a file that may not be written: healthy, and SQLite cannot open it. */
    private fun makeUnopenable(database: File) {
        val hot = temp.withHotJournal(temp.checkpointedDatabase(version = APP_SCHEMA_VERSION))
        for (suffix in listOf("", "-journal")) {
            File(hot.path + suffix).copyTo(File(database.path + suffix), overwrite = true)
        }
        assertTrue(database.setReadOnly())
    }

    private fun launchRelease(database: File): ReleaseShaped = temp.launchOver<ReleaseShaped>(database)

    private fun RecordingApplication.consentAndSettle() {
        val before = checkNotNull(schemaMismatch.value) { "fixture: the gate must refuse" }.fromVersion
        onMain { consentToWipe() }
        settle(before)
    }

    private fun RecordingApplication.settle(before: Int) =
        runBlocking { withTimeout(10_000) { schemaMismatch.first { it?.fromVersion != before } } }.also { onMain {} }

    private fun onMain(action: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(action)

    private fun RecordingApplication.preservedCopy(): File =
        File(filesDir, PRESERVED_DIRECTORY).listFiles()!!.single { it.name.endsWith(".db") }
}

/** Counts the openings instead of making them: a real one would arm alarms for a database the test deletes. */
abstract class RecordingApplication : MainApplication() {
    var opened = 0
        private set

    override fun onDatabaseUsable() {
        opened++
    }
}

class ReleaseShaped : RecordingApplication() {
    override val destructiveFallback get() = false
}

class DebugShaped : RecordingApplication() {
    override val destructiveFallback get() = true
}

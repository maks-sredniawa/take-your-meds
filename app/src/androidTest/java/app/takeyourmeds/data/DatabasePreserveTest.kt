package app.takeyourmeds.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class DatabasePreserveTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun aVersionStillInTheWalIsRead() {
        val database = temp.uncheckpointedDatabase(version = 7)
        assertEquals("fixture: the header must not hold the version yet", 0, headerUserVersion(database))

        assertEquals(7, readUserVersion(database))
    }

    @Test
    fun readingAnUncheckpointedDatabaseChangesNeitherTheFileNorItsLog() {
        val database = temp.uncheckpointedDatabase(version = 7)
        val before = contents(database)
        val filesBefore = siblings(database)

        readUserVersion(database)

        assertEquals(filesBefore, siblings(database))
        assertEquals(before, contents(database))
    }

    @Test
    fun readingACheckpointedDatabaseLeavesTheFileAloneAndAnEmptyLog() {
        val database = temp.checkpointedDatabase(version = 7)
        assertEquals("fixture: closing checkpoints", setOf(APP_DATABASE_FILE), siblings(database))

        val before = database.readBytes()

        assertEquals(7, readUserVersion(database))
        assertArrayEquals(before, database.readBytes())
        assertEquals(0, File(database.path + "-wal").length())
    }

    @Test
    fun aLogWithoutItsIndexIsStillRead() {
        val database = temp.uncheckpointedDatabase(version = 7)
        File(database.path + "-shm").delete()

        assertEquals(7, readUserVersion(database))
    }

    @Test
    fun aMissingFileIsNothingThereAndStaysMissing() {
        val database = File(temp.newFolder(), APP_DATABASE_FILE)

        assertEquals(0, readUserVersion(database))
        assertEquals(emptySet<String>(), siblings(database))
    }

    @Test
    fun anEmptyFileIsNothingThere() {
        assertEquals(0, readUserVersion(temp.newFile(APP_DATABASE_FILE)))
    }

    @Test
    fun aFileSqliteCannotOpenIsKeptAndPreserved() {
        val database = temp.newFile(APP_DATABASE_FILE)
        val garbage = ByteArray(8192) { it.toByte() }
        database.writeBytes(garbage)

        assertEquals(DAMAGED_USER_VERSION, readUserVersion(database))
        assertArrayEquals(garbage, database.readBytes())

        val preserved = preserveBeforeWipe(database, temp.newFolder("preserved"), appSchemaVersion = 2)
        assertNotNull(preserved)
        assertArrayEquals(garbage, preserved!!.readBytes())
    }

    @Test
    fun aFileSqliteCannotOpenIsKeptWhenALogSitsBesideIt() {
        val database = temp.newFile(APP_DATABASE_FILE)
        database.writeBytes(ByteArray(8192) { it.toByte() })
        File(database.path + "-wal").writeBytes(ByteArray(4096) { 7 })
        val before = contents(database)

        assertEquals(DAMAGED_USER_VERSION, readUserVersion(database))
        assertEquals(before, contents(database))
    }

    @Test
    fun damageBehindAHealthyHeaderIsUnreadableAndPreserved() {
        for (table in listOf(null, "medicines")) {
            val database = temp.checkpointedDatabase(version = 2)
            damagePage(database, if (table == null) 1 else rootPageOf(database, table))
            val damaged = database.readBytes()
            assertEquals("fixture: the header must still look healthy", 2, headerUserVersion(database))

            assertEquals("damaged: ${table ?: "schema"}", DAMAGED_USER_VERSION, readUserVersion(database))
            val preserved = preserveBeforeWipe(database, temp.newFolder(), appSchemaVersion = 2)
            assertArrayEquals(damaged, preserved!!.readBytes())
            assertArrayEquals(damaged, database.readBytes())
        }
    }

    @Test
    fun anUncheckpointedOlderDatabaseIsPreservedWithItsRows() {
        val database = temp.uncheckpointedDatabase(version = 1)

        val preserved = preserveBeforeWipe(database, temp.newFolder("preserved"), appSchemaVersion = 2)

        assertNotNull(preserved)
        assertEquals(listOf("Metformin"), medicineNames(preserved!!))
    }

    @Test
    fun aRepeatedCopyLeavesNoLogFromTheLastOneBesideIt() {
        val preservedDir = temp.newFolder("preserved")
        val sameName = Instant.parse("2026-11-13T10:00:00Z")
        preserveBeforeWipe(temp.uncheckpointedDatabase(version = 1), preservedDir, 2, sameName)

        val preserved =
            preserveBeforeWipe(
                temp.checkpointedDatabase(version = 1, medicine = "Vitamin D"),
                preservedDir,
                2,
                sameName,
            )

        assertFalse(File(preserved!!.path + "-wal").exists())
        assertEquals(listOf("Vitamin D"), medicineNames(preserved))
    }

    @Test
    fun aHealthyDatabaseWithAHotJournalIsRolledBackAndRead() {
        val database = temp.withHotJournal(temp.checkpointedDatabase(version = 7))

        assertEquals(7, readUserVersion(database))
        assertEquals(listOf("Metformin"), medicineNames(database))
    }

    @Test
    fun aDamagedDatabaseWithAHotJournalIsKeptAndPreserved() {
        val original = temp.checkpointedDatabase(version = 2)
        SQLiteDatabase
            .openDatabase(original.path, null, SQLiteDatabase.OPEN_READWRITE)
            .use { it.execSQL("CREATE TABLE schedules (id INTEGER)") }
        damagePage(original, rootPageOf(original, "schedules"))
        val database = temp.withHotJournal(original)

        assertEquals(DAMAGED_USER_VERSION, readUserVersion(database))
        val preserved = preserveBeforeWipe(database, temp.newFolder("preserved"), appSchemaVersion = 2)

        assertEquals(listOf("Metformin"), medicineNames(database))
        assertArrayEquals(database.readBytes(), preserved!!.readBytes())
        assertEquals(listOf("Metformin"), medicineNames(preserved))
    }

    @Test
    fun aJournalThatCannotBeAppliedTravelsWithTheCopy() {
        val database = temp.withHotJournal(temp.checkpointedDatabase(version = 2))
        assertTrue("fixture: a read-only file cannot be rolled back", database.setReadOnly())

        assertEquals(UNOPENABLE_USER_VERSION, readUserVersion(database))
        val preserved = preserveBeforeWipe(database, temp.newFolder("preserved"), appSchemaVersion = 2)

        assertEquals(2, readUserVersion(preserved!!))
        assertEquals(listOf("Metformin"), medicineNames(preserved))
    }

    @Test
    fun aFailedCopyLeavesTheEarlierOneWholeAndNothingHalfWritten() {
        val preservedDir = temp.newFolder("preserved")
        val sameName = Instant.parse("2026-11-13T10:00:00Z")
        val earlier =
            preserveBeforeWipe(temp.checkpointedDatabase(version = 1), preservedDir, 2, sameName)!!
        val newer = temp.uncheckpointedDatabase(version = 1, medicine = "Vitamin D")
        assertTrue(File(newer.path + "-wal").setReadable(false))

        assertThrows(IOException::class.java) { preserveBeforeWipe(newer, preservedDir, 2, sameName) }

        assertEquals(setOf(earlier.name), preservedDir.list()!!.toSet())
        assertEquals(listOf("Metformin"), medicineNames(earlier))
    }

    @Test
    fun anEarlierCopyOfTheSameDataIsUsedWhereNothingCanBeWritten() {
        val preservedDir = temp.newFolder("preserved")
        val database = temp.uncheckpointedDatabase(version = 1)
        val earlier = preserveBeforeWipe(database, preservedDir, 2)!!
        assertTrue(preservedDir.setWritable(false))
        for (file in preservedDir.listFiles()!!) assertTrue(file.setWritable(false))

        assertEquals(earlier, preserveBeforeWipe(database, preservedDir, 2))
        assertTrue(preservedDir.setWritable(true))
        assertEquals(listOf("Metformin"), medicineNames(earlier))
    }

    @Test
    fun anEarlierCopyIsUsedWhenTheDatabaseCannotBeReadAnyMore() {
        val preservedDir = temp.newFolder("preserved")
        val database = temp.checkpointedDatabase(version = 1)
        val earlier = preserveBeforeWipe(database, preservedDir, 2)!!
        assertTrue(database.setReadable(false))

        assertEquals(earlier, preserveBeforeWipe(database, preservedDir, 2))
        assertEquals(listOf("Metformin"), medicineNames(earlier))
    }

    @Test
    fun anEarlierCopyIsNotTheSameDataWhenTheLogCannotBeReadAnyMore() {
        val preservedDir = temp.newFolder("preserved")
        val database = temp.uncheckpointedDatabase(version = 1)
        val earlier = preserveBeforeWipe(database, preservedDir, 2)!!
        assertTrue(File(database.path + "-wal").setReadable(false))

        assertThrows(IOException::class.java) { preserveBeforeWipe(database, preservedDir, 2) }

        assertEquals(listOf("Metformin"), medicineNames(earlier))
    }

    @Test
    fun aCutOffCopyUnderTheSameNameIsReplaced() {
        val preservedDir = temp.newFolder("preserved")
        val database = temp.checkpointedDatabase(version = 1)
        val earlier = preserveBeforeWipe(database, preservedDir, 2)!!
        earlier.writeBytes(earlier.readBytes().copyOf(200))

        assertArrayEquals(database.readBytes(), preserveBeforeWipe(database, preservedDir, 2)!!.readBytes())
    }

    private fun siblings(database: File): Set<String> = database.parentFile!!.list()!!.toSet()

    private fun contents(database: File): Map<String, List<Byte>> =
        listOf("", "-wal").associateWith { File(database.path + it).readBytes().toList() }
}

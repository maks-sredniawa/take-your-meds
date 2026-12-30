package app.takeyourmeds.data

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DamagedDatabaseTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun aDatabaseWithADamagedSchemaIsNotDeletedByOpeningIt() = assertKeptByReading { 1 }

    @Test
    fun aDatabaseWithDamagedRowsIsNotDeletedByReadingThem() = assertKeptByReading { rootPageOf(it, "medicines") }

    @Test
    fun roomOpensAndWritesADatabaseTheGateRolledBack() {
        val original = File(temp.newFolder(), APP_DATABASE_FILE)
        open(original).use { it.medicineDao().upsert(MedicineEntity(name = "Metformin", amount = "1 tablet")) }
        val file = temp.withHotJournal(original)

        assertEquals(APP_SCHEMA_VERSION, readUserVersion(file))

        open(file).use { it.medicineDao().upsert(MedicineEntity(name = "Vitamin D", amount = "1 tablet")) }
        open(file).use { database ->
            assertEquals(
                setOf("Metformin", "Vitamin D"),
                database
                    .medicineDao()
                    .all()
                    .map { it.name }
                    .toSet(),
            )
        }
    }

    private fun assertKeptByReading(pageToDamage: (File) -> Int) {
        val file = File(temp.newFolder(), APP_DATABASE_FILE)
        open(file).use { it.medicineDao().upsert(MedicineEntity(name = "Metformin", amount = "1 tablet")) }
        damagePage(file, pageToDamage(file))
        val before = file.readBytes()
        assertEquals("fixture: the header must still look healthy", APP_SCHEMA_VERSION, headerUserVersion(file))

        assertThrows(SQLiteException::class.java) {
            open(file).use { it.medicineDao().all() }
        }

        assertTrue("the damaged file must still be there", file.exists())
        assertTrue("and be the same bytes", before.contentEquals(file.readBytes()))
    }

    private fun open(file: File): AppDatabase = buildAppDatabase(DatabaseAt(file))

    private class DatabaseAt(
        private val file: File,
    ) : ContextWrapper(ApplicationProvider.getApplicationContext()) {
        override fun getApplicationContext(): Context = this

        override fun getDatabasePath(name: String): File = file
    }
}

private fun <T> AppDatabase.use(block: suspend (AppDatabase) -> T): T =
    try {
        runBlocking { block(this@use) }
    } finally {
        close()
    }

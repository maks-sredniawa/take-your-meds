package app.takeyourmeds.data

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import org.junit.Assert.assertThrows
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile

/**
 * A copy of a database's files taken while its writer is still open, the way a killed process leaves
 * them: the rows and the version sit in `-wal`, and the main file's header still says 0.
 */
fun TemporaryFolder.uncheckpointedDatabase(
    version: Int,
    medicine: String = "Metformin",
): File {
    val live = File(newFolder(), APP_DATABASE_FILE)
    val copy = File(newFolder(), APP_DATABASE_FILE)
    openWal(live).use { database ->
        database.addMedicine(medicine, version)
        for (suffix in listOf("", "-wal", "-shm")) File(live.path + suffix).copyTo(File(copy.path + suffix))
    }
    return copy
}

/** Closed cleanly, so everything is checkpointed into the main file and no sidecar is left. */
fun TemporaryFolder.checkpointedDatabase(
    version: Int,
    medicine: String = "Metformin",
): File {
    val database = File(newFolder(), APP_DATABASE_FILE)
    openWal(database).use { it.addMedicine(medicine, version) }
    return database
}

/** A copy taken inside a transaction that has already spilled into the main file, the way a killed process leaves it. */
fun TemporaryFolder.withHotJournal(database: File): File {
    val copy = File(newFolder(), APP_DATABASE_FILE)
    SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE).use { writer ->
        writer.execSQL("PRAGMA cache_size = 1")
        writer.beginTransaction()
        try {
            writer.execSQL("UPDATE medicines SET name = 'Unfinished'")
            writer.execSQL("CREATE TABLE filler (bytes BLOB)")
            repeat(50) { writer.execSQL("INSERT INTO filler VALUES (randomblob(4000))") }
            for (suffix in listOf("", "-journal")) File(database.path + suffix).copyTo(File(copy.path + suffix))
        } finally {
            writer.endTransaction()
        }
    }
    assertThrows("fixture: the journal must be hot", SQLiteException::class.java) { medicineNames(copy) }
    return copy
}

fun medicineNames(database: File): List<String> =
    SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY).use { opened ->
        opened.rawQuery("SELECT name FROM medicines", null).use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
        }
    }

fun headerUserVersion(database: File): Int =
    RandomAccessFile(database, "r").use { file ->
        file.seek(60)
        file.readInt()
    }

fun rootPageOf(
    database: File,
    table: String,
): Int =
    SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READONLY).use { opened ->
        opened.rawQuery("SELECT rootpage FROM sqlite_master WHERE name = ?", arrayOf(table)).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
    }

/** Page 1 keeps its 100-byte header, so the file still says it is a healthy database. */
fun damagePage(
    database: File,
    page: Int,
) = RandomAccessFile(database, "rw").use { file ->
    file.seek(16)
    val pageSize = file.readUnsignedShort()
    val pageStart = (page - 1) * pageSize
    val damageStart = if (page == 1) 100 else pageStart
    file.seek(damageStart.toLong())
    file.write(ByteArray(pageStart + pageSize - damageStart) { 0x5A })
}

private fun openWal(file: File): SQLiteDatabase =
    SQLiteDatabase.openDatabase(
        file.path,
        null,
        SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
    )

private fun SQLiteDatabase.addMedicine(
    name: String,
    version: Int,
) {
    execSQL("CREATE TABLE medicines (name TEXT NOT NULL)")
    execSQL("INSERT INTO medicines VALUES (?)", arrayOf(name))
    this.version = version
}

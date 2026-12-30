package app.takeyourmeds.data

import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Where preserved copies land, relative to `filesDir`. */
const val PRESERVED_DIRECTORY = "preserved"

/** How a preserved copy is named. Settings matches on these to find them again. */
internal const val PRESERVED_PREFIX = "db-"
internal const val PRESERVED_SUFFIX = ".db"

private const val TEMPORARY_SUFFIX = ".tmp"

/**
 * The most recent writes may live only in `-wal`, and an unapplied `-journal` is what undoes a
 * half-written transaction, so a copy of the `.db` alone can be missing the very data worth
 * preserving. They travel with it, and have to travel again when the owner shares the copy off the
 * phone.
 */
internal val PRESERVED_SIDECAR_SUFFIXES = listOf("-wal", "-shm", "-journal")

/** What [readUserVersion] answers for a file SQLite calls corrupt. Non-zero, so the gate copies it aside. */
const val DAMAGED_USER_VERSION = -1

/** What [readUserVersion] answers when it could not find out: the file may be healthy, and the next read may open it. */
const val UNOPENABLE_USER_VERSION = -2

/** The platform's default handler deletes a database it finds corrupt. */
internal val keepCorruptDatabase = DatabaseErrorHandler {}

private const val SQLITE_HEADER_BYTES = 100

/**
 * Filesystem-safe and sorts chronologically. Colons in a filename are a portability trap.
 *
 * `internal` rather than private because Settings reads the date back *out* of the filename when it
 * lists the copies — the name dates the data, where the copy's own `lastModified` only dates the
 * moment it was written.
 */
internal val PRESERVED_TIMESTAMP_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

/**
 * Reads the schema version of [databaseFile] as SQLite sees it, `-wal` included (ADR-0001).
 *
 * Returns 0 for a missing or empty file, which is how a fresh install looks, [DAMAGED_USER_VERSION]
 * for a file SQLite calls corrupt or not a database, and [UNOPENABLE_USER_VERSION] for any other
 * failure, such as a lock, a full disk or a read error. Writes only to
 * roll back a `-journal` a killed process left, which a read-only connection cannot do; otherwise
 * Room opens exactly what was read. SQLite may leave an empty `-wal` and a rebuilt `-shm` beside it,
 * which hold no data and which Room reuses.
 */
fun readUserVersion(databaseFile: File): Int {
    if (!databaseFile.isFile || databaseFile.length() == 0L) return 0
    if (databaseFile.length() < SQLITE_HEADER_BYTES) return DAMAGED_USER_VERSION
    val access =
        if (databaseFile.sidecarHoldsData(
                "-journal",
            )
        ) {
            SQLiteDatabase.OPEN_READWRITE
        } else {
            SQLiteDatabase.OPEN_READONLY
        }
    return try {
        SQLiteDatabase
            .openDatabase(
                databaseFile.path,
                null,
                access or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                keepCorruptDatabase,
            ).use { database ->
                val report = database.quickCheck()
                when {
                    report == UNDAMAGED -> database.version
                    reportsDamage(report) -> DAMAGED_USER_VERSION
                    else -> UNOPENABLE_USER_VERSION
                }
            }
    } catch (e: SQLiteDatabaseCorruptException) {
        DAMAGED_USER_VERSION
    } catch (e: SQLiteException) {
        UNOPENABLE_USER_VERSION
    }
}

private fun File.sidecarHoldsData(suffix: String): Boolean = File(path + suffix).length() > 0

/** Reads every page, where opening a database reads only its header and schema. */
internal fun SQLiteDatabase.isUndamaged(): Boolean = quickCheck() == UNDAMAGED

private const val UNDAMAGED = "ok"

private fun SQLiteDatabase.quickCheck(): String =
    rawQuery("PRAGMA quick_check(1)", null).use { if (it.moveToFirst()) it.getString(0) else "" }

private val PAGE_NOT_READ =
    Regex("""failed to get page|Failed to read ptrmap|unable to get the page\. error code=(\d+)""")
private const val SQLITE_CORRUPT = 11
private const val SQLITE_NOTADB = 26

/** `quick_check` also reports a page it failed to read as a finding, and that alone is not damage. */
internal fun reportsDamage(report: String): Boolean {
    if (report.isEmpty()) return false
    val notRead = PAGE_NOT_READ.find(report) ?: return true
    val primaryCode = notRead.groupValues[1].toIntOrNull()?.and(0xFF)
    return primaryCode == SQLITE_CORRUPT || primaryCode == SQLITE_NOTADB
}

/**
 * Whether the file on disk is at a version this build cannot simply open — the one rule behind both
 * things that have to know it, stated once.
 *
 * `0` is "there is nothing here": no file, or an empty one, which is exactly how a fresh install
 * looks. A **newer** on-disk version counts as pending too, because Room destroys a downgrade just as
 * thoroughly as it destroys an upgrade, and so are
 * [DAMAGED_USER_VERSION] and [UNOPENABLE_USER_VERSION].
 *
 * [preserveBeforeWipe] asks it to decide whether there is anything worth copying aside, and
 * [schemaGateDecision] to tell an ordinary launch from one it has to judge.
 */
fun schemaMismatchPending(
    onDiskVersion: Int,
    appSchemaVersion: Int = APP_SCHEMA_VERSION,
): Boolean = onDiskVersion != 0 && onDiskVersion != appSchemaVersion

/**
 * Copies the database aside if opening it with this build would destroy it, and returns the copy.
 * Returns null when there is nothing to preserve — no file yet, or a file already at this version.
 *
 * ADR-0001: a destructive wipe never loses the file. Its **consent** half — the blocking screen in
 * front of this — is wired up by `MainApplication`, which is where this runs: before Room exists,
 * let alone opens anything.
 *
 * The copy is named from the database file's own [File.lastModified] rather than the moment of
 * panic, so a hesitating user who relaunches repeatedly **keeps one copy instead of minting a
 * new one each time** — nothing has written to the file in between, so its modification time has not
 * moved. The name therefore dates the *data*, not the launch. [timestamp] stays a parameter only so
 * tests can pin it.
 *
 * The preserved file is a **recovery artifact, not a restore**: reading old data into a new schema
 * *is* a migration, so it cannot be re-imported automatically.
 *
 * @throws IOException when no copy could be made. A failed write leaves an earlier copy as it was.
 */
fun preserveBeforeWipe(
    databaseFile: File,
    preservedDir: File,
    appSchemaVersion: Int = APP_SCHEMA_VERSION,
    timestamp: Instant = Instant.ofEpochMilli(databaseFile.lastModified()),
): File? {
    if (!schemaMismatchPending(readUserVersion(databaseFile), appSchemaVersion)) return null

    preservedDir.mkdirs()
    preservedDir.listFiles { file -> file.name.endsWith(TEMPORARY_SUFFIX) }?.forEach { it.delete() }
    val preserved =
        File(preservedDir, "$PRESERVED_PREFIX${PRESERVED_TIMESTAMP_FORMAT.format(timestamp)}$PRESERVED_SUFFIX")
    val sources = databaseFile.filesWorthKeeping()
    if (!preserved.isCopyOf(sources)) preserved.replaceWithCopyOf(sources)
    return preserved
}

/** The database and the sidecars that hold data, by suffix. */
private fun File.filesWorthKeeping(): Map<String, File> =
    buildMap {
        put("", this@filesWorthKeeping)
        for (suffix in PRESERVED_SIDECAR_SUFFIXES) {
            val sidecar = File(path + suffix)
            val worthKeeping =
                if (suffix == "-journal") sidecarHoldsData(suffix) else sidecarHoldsData("-wal") && sidecar.isFile
            if (worthKeeping) put(suffix, sidecar)
        }
    }

/** `-shm` is left out: SQLite rebuilds it, and reading the database can change it. */
private fun File.isCopyOf(sources: Map<String, File>): Boolean =
    listOf("", "-wal", "-journal").all { suffix ->
        val copy = File(path + suffix)
        val source = sources[suffix]
        if (source ==
            null
        ) {
            !copy.exists()
        } else {
            copy.isFile && copy.holdsSameBytesAs(source, ifUnreadable = suffix.isEmpty())
        }
    }

/**
 * [ifUnreadable] is the answer for a source of the same length that cannot be read any more. Only the
 * database can be taken as the same: the copy's name dates it, but says nothing about a log SQLite
 * rewrites in place.
 */
private fun File.holdsSameBytesAs(
    source: File,
    ifUnreadable: Boolean,
): Boolean {
    if (length() != source.length()) return false
    val copied = readBytesOrNull() ?: return false
    val original = source.readBytesOrNull() ?: return ifUnreadable
    return copied.contentEquals(original)
}

private fun File.readBytesOrNull(): ByteArray? =
    try {
        readBytes()
    } catch (e: IOException) {
        null
    }

private fun File.replaceWithCopyOf(sources: Map<String, File>) {
    val temporaries = sources.mapValues { (suffix, _) -> File(path + suffix + TEMPORARY_SUFFIX) }
    try {
        for ((suffix, source) in sources) source.copySyncedTo(temporaries.getValue(suffix))
        val targets = (PRESERVED_SIDECAR_SUFFIXES + "").associateWith { File(path + it) }
        targets.values.firstOrNull { it.isDirectory }?.let { throw IOException("$it is a directory") }
        for ((suffix, target) in targets) {
            val temporary = temporaries[suffix]
            if (temporary == null) target.delete() else Files.move(temporary.toPath(), target.toPath(), ATOMIC_MOVE)
        }
    } finally {
        temporaries.values.forEach { it.delete() }
    }
}

/** Synced, because a disk that is full may report it only then. */
private fun File.copySyncedTo(target: File) =
    FileOutputStream(target).use { output ->
        inputStream().use { it.copyTo(output) }
        output.fd.sync()
    }

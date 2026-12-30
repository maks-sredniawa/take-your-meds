package app.takeyourmeds.data

import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Where preserved copies land, relative to `filesDir`. */
const val PRESERVED_DIRECTORY = "preserved"

/** How a preserved copy is named. Settings matches on these to find them again. */
internal const val PRESERVED_PREFIX = "db-"
internal const val PRESERVED_SUFFIX = ".db"

/**
 * In WAL mode the most recent writes may live only in a sidecar, so a copy of the `.db` alone can be
 * missing the very data worth preserving. Both travel with it, and both have to travel again when
 * the owner shares the copy off the phone.
 */
internal val PRESERVED_SIDECAR_SUFFIXES = listOf("-wal", "-shm")

/** What [readUserVersion] answers for a file that is not a readable database. Non-zero, so the gate copies it aside. */
const val UNREADABLE_USER_VERSION = -1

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
 * Returns 0 for a missing or empty file, which is how a fresh install looks, and
 * [UNREADABLE_USER_VERSION] for anything that is not a readable, undamaged database. Never
 * checkpoints or writes the database or its log, so Room opens what was read. SQLite may leave an
 * empty `-wal` and a rebuilt `-shm` beside it, which hold no data and which Room reuses.
 */
fun readUserVersion(databaseFile: File): Int {
    if (!databaseFile.isFile || databaseFile.length() == 0L) return 0
    if (databaseFile.length() < SQLITE_HEADER_BYTES) return UNREADABLE_USER_VERSION
    return try {
        SQLiteDatabase
            .openDatabase(
                databaseFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                keepCorruptDatabase,
            ).use { if (it.isUndamaged()) it.version else UNREADABLE_USER_VERSION }
    } catch (e: SQLiteException) {
        UNREADABLE_USER_VERSION
    }
}

/** Reads every page, where opening a database reads only its header and schema. */
internal fun SQLiteDatabase.isUndamaged(): Boolean =
    rawQuery("PRAGMA quick_check(1)", null).use { it.moveToFirst() && it.getString(0) == "ok" }

/**
 * Whether the file on disk is at a version this build cannot simply open — the one rule behind both
 * things that have to know it, stated once.
 *
 * `0` is "there is nothing here": no file, or an empty one, which is exactly how a fresh install
 * looks. A **newer** on-disk version counts as pending too, because Room destroys a downgrade just as
 * thoroughly as it destroys an upgrade, and so is [UNREADABLE_USER_VERSION].
 *
 * Two callers, arrived at from opposite directions. [preserveBeforeWipe] asks it to decide whether
 * there is anything worth copying aside. The daily sweep asks it because it runs with no UI and no user
 * present, and **any worker that touches a repository forces the container**. A sweep that ran
 * anyway would destroy a database in the background, on a phone nobody is looking at.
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
 * panic, so a hesitating user who relaunches repeatedly **overwrites one copy instead of minting a
 * new one each time** — nothing has written to the file in between, so its modification time has not
 * moved. The name therefore dates the *data*, not the launch. [timestamp] stays a parameter only so
 * tests can pin it.
 *
 * The preserved file is a **recovery artifact, not a restore**: reading old data into a new schema
 * *is* a migration, so it cannot be re-imported automatically.
 */
fun preserveBeforeWipe(
    databaseFile: File,
    preservedDir: File,
    appSchemaVersion: Int = APP_SCHEMA_VERSION,
    timestamp: Instant = Instant.ofEpochMilli(databaseFile.lastModified()),
): File? {
    if (!schemaMismatchPending(readUserVersion(databaseFile), appSchemaVersion)) return null

    preservedDir.mkdirs()
    val preserved =
        File(preservedDir, "$PRESERVED_PREFIX${PRESERVED_TIMESTAMP_FORMAT.format(timestamp)}$PRESERVED_SUFFIX")
    databaseFile.copyTo(preserved, overwrite = true)

    val logHoldsWrites = File(databaseFile.path + "-wal").length() > 0
    for (suffix in PRESERVED_SIDECAR_SUFFIXES) {
        val sidecar = File(databaseFile.path + suffix)
        val preservedSidecar = File(preserved.path + suffix)
        val worthKeeping = logHoldsWrites && sidecar.isFile
        if (worthKeeping) sidecar.copyTo(preservedSidecar, overwrite = true) else preservedSidecar.delete()
    }
    return preserved
}

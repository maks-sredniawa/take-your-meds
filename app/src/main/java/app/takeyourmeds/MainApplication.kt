package app.takeyourmeds

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import app.takeyourmeds.data.APP_DATABASE_FILE
import app.takeyourmeds.data.APP_SCHEMA_VERSION
import app.takeyourmeds.data.AppPreferences
import app.takeyourmeds.data.DAMAGED_USER_VERSION
import app.takeyourmeds.data.PRESERVED_DIRECTORY
import app.takeyourmeds.data.SchemaGate
import app.takeyourmeds.data.ThemeMode
import app.takeyourmeds.data.UNOPENABLE_USER_VERSION
import app.takeyourmeds.data.destructiveMigrationAllowed
import app.takeyourmeds.data.preserveBeforeWipe
import app.takeyourmeds.data.readUserVersion
import app.takeyourmeds.data.schemaGateDecision
import app.takeyourmeds.theme.applyThemeMode
import app.takeyourmeds.work.Replan
import app.takeyourmeds.work.ensureSweepEnqueued
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A database this build cannot open as it stands. The copy is already taken and the original is
 * still on disk untouched; what happens next depends on the file and on the build (ADR-0001).
 *
 * @param preservedCopy where the copy landed, under `filesDir`.
 * @param fromVersion the schema version the file on disk was written at.
 * @param toVersion the version this build expects.
 * @param wipeOnConsent whether Room's destructive fallback is on, as in a debug build, so that
 *   continuing past a file of another version empties it. False in a release build, where the open
 *   would throw instead.
 */
data class SchemaMismatch(
    val preservedCopy: File,
    val fromVersion: Int,
    val toVersion: Int,
    val wipeOnConsent: Boolean,
) {
    /** Damaged rather than from another version, so no later release can open it either. */
    val isDamaged: Boolean get() = fromVersion == DAMAGED_USER_VERSION

    /** Not known to be damaged: the next launch may open it. */
    val isUnopenable: Boolean get() = fromVersion == UNOPENABLE_USER_VERSION

    val canStartEmpty: Boolean get() = isDamaged || (wipeOnConsent && !isUnopenable)
}

/**
 * Holds the one [AppContainer] for the process, and **the wipe guard that stands in front of it**.
 *
 * ADR-0001's guard is *structural*, and this class is the structure. The pre-Room version check and
 * the copy-aside run in [onCreate] — no Room and no container involved — and [container] sits behind
 * a `lazy` that is forced only once any pending wipe has been consented to. No Room object exists,
 * so no collection of one can exist, and the property stays true however the container grows later.
 *
 * The tempting alternative — leave the container constructed and merely stop it from *collecting* —
 * works today and is one eager `stateIn` away from silently breaking, in an app that will go on to
 * add background work at process start. A guard by absence-of-subscription is unwritten and
 * unenforceable, and it would be load-bearing for the only copy of data the user cannot retype.
 *
 * Kotlin note: `by lazy` computes on first read and caches — like a memoised getter, but here the
 * *first read* is the event that matters, which is why nothing may touch [container] before consent.
 */
open class MainApplication :
    Application(),
    Configuration.Provider {
    /**
     * The scope for work that outlives any screen. `SupervisorJob` so one failed child does not
     * cancel its siblings — the closest JS analogue is `Promise.allSettled` semantics rather than
     * `Promise.all`.
     */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var consent: Job? = null

    private val _schemaMismatch = MutableStateFlow<SchemaMismatch?>(null)

    /** Non-null exactly while the database is blocked: the schema screen shows and background work declines. */
    val schemaMismatch: StateFlow<SchemaMismatch?> = _schemaMismatch.asStateFlow()

    /**
     * The preference store, and the one thing outside the gate that may be read before it.
     *
     * It has to be: the theme is chosen before the first window exists, and DataStore is not the
     * database the guard is protecting.
     */
    lateinit var preferences: AppPreferences
        private set

    /**
     * The theme mode as it was on disk at process start, so the very first composition paints in the
     * right palette rather than flashing light and repainting.
     */
    var startupThemeMode: ThemeMode = ThemeMode.SYSTEM
        private set

    /**
     * **Nothing may read this until [schemaMismatch] is null.** Forcing the lazy constructs Room.
     */
    val container: AppContainer by lazy { AppContainer(this, preferences, applicationScope) }

    internal open val destructiveFallback: Boolean get() = destructiveMigrationAllowed()

    /**
     * WorkManager builds itself the first time `getInstance` is called, rather than from an
     * androidx.startup initializer inside a ContentProvider — which would run *before* this method,
     * and so before the guard below. See the manifest for the other half.
     */
    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.DEBUG else Log.INFO)
                .build()

    override fun onCreate() {
        super.onCreate()

        preferences = AppPreferences(preferencesStore)

        // A blocking read, deliberately and exactly once. Everything else about DataStore is a Flow,
        // but this value has to be known before the first window is created — a Flow collected in a
        // composition arrives a frame later, which is a visible light flash for a user who chose
        // dark. One small file read at process start is the cheaper of the two costs.
        startupThemeMode = runBlocking { preferences.themeModeNow() }
        applyThemeMode(startupThemeMode)

        val databaseFile = getDatabasePath(APP_DATABASE_FILE)
        val onDisk = readUserVersion(databaseFile)

        when (schemaGateDecision(onDisk, destructiveAllowed = destructiveFallback)) {
            SchemaGate.Open -> onDatabaseUsable()

            SchemaGate.Consent, SchemaGate.Refuse -> {
                // The copy is taken *before* anything decides what to do about it, so the file
                // exists whichever branch the user then takes — including "force-stop the app".
                val preserved =
                    preserveBeforeWipe(databaseFile, File(filesDir, PRESERVED_DIRECTORY))
                if (preserved == null) {
                    // Nothing was there to preserve after all, so there is nothing to refuse over.
                    onDatabaseUsable()
                } else {
                    _schemaMismatch.value =
                        SchemaMismatch(
                            preservedCopy = preserved,
                            fromVersion = onDisk,
                            toVersion = APP_SCHEMA_VERSION,
                            wipeOnConsent = destructiveFallback,
                        )
                }
            }
        }
    }

    /**
     * The user has read the screen and chosen an empty app: for a damaged file in any build, for a
     * file of another version only where the destructive fallback is on (ADR-0001). Main thread only.
     *
     * Runs in [applicationScope], so leaving the screen cannot stop it halfway.
     */
    fun consentToWipe() {
        val mismatch = _schemaMismatch.value ?: return
        check(mismatch.canStartEmpty) { "This file may still open later" }
        if (consent?.isActive == true) return
        consent = applicationScope.launch(Dispatchers.Main) { startEmpty(mismatch) }
    }

    /** The file is judged again first, because only one that is damaged now may be deleted. */
    private suspend fun startEmpty(mismatch: SchemaMismatch) {
        val databaseFile = getDatabasePath(APP_DATABASE_FILE)
        val onDisk =
            withContext(Dispatchers.IO) {
                readUserVersion(databaseFile).also {
                    if (it == DAMAGED_USER_VERSION) SQLiteDatabase.deleteDatabase(databaseFile)
                }
            }
        val judged = mismatch.copy(fromVersion = onDisk)
        val opens = schemaGateDecision(onDisk, destructiveAllowed = destructiveFallback) == SchemaGate.Open
        if (opens || judged.canStartEmpty) {
            _schemaMismatch.value = null
            onDatabaseUsable()
        } else {
            _schemaMismatch.value = judged
        }
    }

    /**
     * Everything that is allowed to touch the database, gathered in one place so it is obvious that
     * the gate above is the only thing standing in front of all of it.
     */
    internal open fun onDatabaseUsable() {
        applicationScope.launch {
            ensureSweepEnqueued(this@MainApplication)
        }
        onEveryForeground()
    }

    /**
     * Each time the app comes to the foreground: the tip jar settles and the one alarm re-arms. On
     * *start*, not at process creation: a broadcast or the sweep starts the process too, and binding
     * Play for those wakes it for nobody. Behind the gate, because the container holds both.
     *
     * - Play refunds a purchase nobody acknowledged within three days, so a tip that cleared while the
     *   app was closed, or was paid just before a process death, is consumed here (ADR-0007).
     * - A force-stop cancels the alarm with no broadcast, so opening the app is what re-arms it, and
     *   an alarm that a fallback left overdue posts its Reminders here (`docs/phase-1.md` §5).
     */
    private fun onEveryForeground() {
        // Kotlin note: an `object :` expression is an anonymous class instance — the listener object
        // JS would pass inline. Added on the main thread, which `ProcessLifecycleOwner` requires.
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    applicationScope.launch { container.tipJar.settlePending() }
                    container.reminders.replan(Replan.Arm)
                }
            },
        )
    }
}

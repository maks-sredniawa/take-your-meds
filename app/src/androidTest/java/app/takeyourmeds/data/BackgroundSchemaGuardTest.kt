package app.takeyourmeds.data

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.takeyourmeds.MainApplication
import app.takeyourmeds.work.reminderPlanner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackgroundSchemaGuardTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun backgroundWorkRunsWhereTheGateOpened() {
        assertFalse(ApplicationProvider.getApplicationContext<Context>().schemaBlocksBackgroundWork())
    }

    @Test
    fun aRefusedDatabaseBlocksBackgroundWorkWithoutBeingReadAgain() {
        val database = temp.checkpointedDatabase(version = APP_SCHEMA_VERSION)
        damagePage(database, rootPageOf(database, "medicines"))

        val app = launchOver(database)
        assertNotNull("fixture: the gate must refuse", app.schemaMismatch.value)
        database.delete()

        assertTrue(app.schemaBlocksBackgroundWork())
        assertNull(app.reminderPlanner())
    }

    private fun launchOver(database: File): MainApplication {
        val base = PhoneWith(database, temp.newFolder())
        val app = Instrumentation.newApplication(MainApplication::class.java, base) as MainApplication
        base.app = app
        InstrumentationRegistry.getInstrumentation().runOnMainSync { app.onCreate() }
        return app
    }

    private class PhoneWith(
        private val database: File,
        private val files: File,
    ) : ContextWrapper(ApplicationProvider.getApplicationContext()) {
        lateinit var app: MainApplication

        override fun getApplicationContext(): Context = app

        override fun getDatabasePath(name: String): File = database

        override fun getFilesDir(): File = files
    }
}

package app.takeyourmeds.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

        val app = temp.launchOver<MainApplication>(database)
        assertNotNull("fixture: the gate must refuse", app.schemaMismatch.value)
        database.delete()

        assertTrue(app.schemaBlocksBackgroundWork())
        assertNull(app.reminderPlanner())
    }
}

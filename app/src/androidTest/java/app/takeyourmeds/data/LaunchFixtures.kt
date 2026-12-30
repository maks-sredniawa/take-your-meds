package app.takeyourmeds.data

import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.takeyourmeds.MainApplication
import org.junit.rules.TemporaryFolder
import java.io.File

/** A second application whose launch gate has judged [database]. */
inline fun <reified T : MainApplication> TemporaryFolder.launchOver(database: File): T =
    launchOver(T::class.java, database) as T

fun TemporaryFolder.launchOver(
    type: Class<out MainApplication>,
    database: File,
): MainApplication {
    val base = PhoneWith(database, newFolder())
    val app = Instrumentation.newApplication(type, base) as MainApplication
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

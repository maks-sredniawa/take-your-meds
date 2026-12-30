package app.takeyourmeds.data

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.FileNotFoundException

@RunWith(AndroidJUnit4::class)
class SavePreservedCopyTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var copy: File
    private lateinit var document: File

    @Before
    fun setUp() {
        copy = temp.newFile("db-20261230T195747Z.db").apply { writeText("rows") }
        File(copy.path + "-wal").writeText("newest rows")
        document = temp.newFile("saved.zip")
    }

    @Test
    fun aCopyThatReadsBackWholeIsSavedAndStays() {
        val provider = Documents()

        assertTrue(save(provider))
        assertEquals(0, provider.deletions)
    }

    @Test
    fun bytesTheProviderDropsAreAFailedSave() {
        val provider = Documents(write = { ParcelFileDescriptor.open(temp.newFile(), it) })

        assertFalse(save(provider))
        assertEquals(1, provider.deletions)
    }

    @Test
    fun aCopyThatCannotBeReadBackIsAFailedSave() {
        for (refusal in listOf(FileNotFoundException(), SecurityException(), UnsupportedOperationException())) {
            val provider = Documents(read = { throw refusal })

            assertFalse("$refusal", save(provider))
            assertEquals("$refusal", 1, provider.deletions)
        }
    }

    @Test
    fun aProviderThatRefusesToWriteIsAFailedSaveThatLeavesNoEmptyFile() {
        for (refusal in listOf(IllegalArgumentException(), UnsupportedOperationException(), IllegalStateException())) {
            val provider = Documents(write = { throw refusal })

            assertFalse("$refusal", save(provider))
            assertEquals("$refusal", 1, provider.deletions)
        }
    }

    @Test
    fun aFileThatWasNeverWrittenToIsNotDeleted() {
        document.writeText("something of the user's")
        val provider = Documents(write = { throw UnsupportedOperationException() })

        assertFalse(save(provider))
        assertEquals(0, provider.deletions)
    }

    private fun save(provider: Documents): Boolean {
        val phone =
            object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
                override fun getContentResolver(): ContentResolver = ContentResolver.wrap(provider)
            }
        return runBlocking { phone.savePreservedCopy(copy, "content://documents/document/1".toUri()) }
    }

    private inner class Documents(
        private val write: (Int) -> ParcelFileDescriptor = { ParcelFileDescriptor.open(document, it) },
        private val read: () -> ParcelFileDescriptor = {
            ParcelFileDescriptor.open(document, ParcelFileDescriptor.MODE_READ_ONLY)
        },
    ) : ContentProvider() {
        var deletions = 0
            private set

        override fun openFile(
            uri: Uri,
            mode: String,
        ): ParcelFileDescriptor = if (mode == "r") read() else write(ParcelFileDescriptor.parseMode(mode))

        override fun call(
            authority: String,
            method: String,
            arg: String?,
            extras: Bundle?,
        ): Bundle = Bundle().also { deletions++ }

        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<String>?,
            selection: String?,
            selectionArgs: Array<String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri? = null

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<String>?,
        ) = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<String>?,
        ) = 0
    }
}

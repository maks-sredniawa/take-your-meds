package app.takeyourmeds.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

class PreservedCopyExportTest {
    @get:Rule val folder = TemporaryFolder()

    private fun copy() = File(folder.root, "db-20261230T195747Z.db").apply { writeText("rows") }

    private fun entries(archive: ByteArray): Map<String, String> =
        ZipInputStream(archive.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
        }

    @Test
    fun `the archive holds the copy and every sidecar it has under their own names`() {
        val copy = copy()
        File(copy.path + "-wal").writeText("newest rows")
        File(copy.path + "-journal").writeText("undo")
        val output = ByteArrayOutputStream()

        writePreservedCopy(copy, output)

        assertEquals(
            mapOf(copy.name to "rows", "${copy.name}-wal" to "newest rows", "${copy.name}-journal" to "undo"),
            entries(output.toByteArray()),
        )
    }

    @Test
    fun `a missing copy fails instead of writing an empty archive`() {
        assertThrows(IOException::class.java) {
            writePreservedCopy(File(folder.root, "db-gone.db"), ByteArrayOutputStream())
        }
    }

    @Test
    fun `the archive is named after the app and the date of the data`() {
        assertEquals("take-your-meds-20261230T195747Z.zip", preservedCopyArchiveName(copy()))
    }
}

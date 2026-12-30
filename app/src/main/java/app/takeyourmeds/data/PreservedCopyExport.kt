package app.takeyourmeds.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val TAG = "PreservedCopyExport"

fun preservedCopyArchiveName(preservedCopy: File): String =
    "take-your-meds-${preservedCopy.name.removePrefix(PRESERVED_PREFIX).removeSuffix(PRESERVED_SUFFIX)}.zip"

/** One archive, because the copy without its sidecars can be missing the newest writes. */
fun writePreservedCopy(
    preservedCopy: File,
    output: OutputStream,
) = ZipOutputStream(output).use { archive ->
    for (suffix in listOf("") + PRESERVED_SIDECAR_SUFFIXES) {
        val file = File(preservedCopy.path + suffix)
        if (suffix.isNotEmpty() && !file.isFile) continue
        archive.putNextEntry(ZipEntry(file.name).apply { time = file.lastModified() })
        file.inputStream().use { it.copyTo(archive) }
        archive.closeEntry()
    }
}

/** Writes the archive again, against [archive] instead of a file, so every byte is compared with the source. */
fun isArchiveOf(
    preservedCopy: File,
    archive: InputStream,
): Boolean {
    val expected = archive.buffered()
    var matches = true
    val comparison =
        object : OutputStream() {
            override fun write(byte: Int) {
                if (expected.read() != byte and 0xFF) matches = false
            }
        }
    writePreservedCopy(preservedCopy, comparison)
    return matches && expected.read() == -1
}

/**
 * Whether [destination] now holds the whole archive, read back and compared: a provider can take
 * every byte and still lose them. A partial archive is deleted, since it would pass for a copy.
 */
suspend fun Context.savePreservedCopy(
    preservedCopy: File,
    destination: Uri,
): Boolean =
    withContext(Dispatchers.IO) {
        var opened = false
        try {
            val output = contentResolver.openOutputStream(destination, "wt") ?: throw IOException("No stream")
            opened = true
            writePreservedCopy(preservedCopy, output)
            val archive = contentResolver.openInputStream(destination) ?: throw IOException("No stream to read back")
            if (!archive.use { isArchiveOf(preservedCopy, it) }) throw IOException("The archive reads back different")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            abandon(destination, opened, e)
        } catch (e: RuntimeException) {
            abandon(destination, opened, e)
        }
    }

private fun Context.abandon(
    destination: Uri,
    opened: Boolean,
    cause: Exception,
): Boolean {
    Log.w(TAG, "The preserved copy was not saved", cause)
    if (!opened && !isEmpty(destination)) return false
    runCatching { DocumentsContract.deleteDocument(contentResolver, destination) }
        .onFailure { Log.w(TAG, "The partial archive could not be deleted", it) }
    return false
}

/** True for the file the picker has just created; one that cannot be read may be the user's own. */
private fun Context.isEmpty(document: Uri): Boolean =
    runCatching { contentResolver.openInputStream(document)?.use { it.read() == -1 } }.getOrNull() ?: false

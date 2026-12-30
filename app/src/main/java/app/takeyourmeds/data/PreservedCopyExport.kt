package app.takeyourmeds.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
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
        archive.putNextEntry(ZipEntry(file.name))
        file.inputStream().use { it.copyTo(archive) }
        archive.closeEntry()
    }
}

/** Whether the whole archive reached [destination]. A partial one is deleted: it would pass for a copy. */
suspend fun Context.savePreservedCopy(
    preservedCopy: File,
    destination: Uri,
): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val output = contentResolver.openOutputStream(destination, "wt") ?: throw IOException("No stream")
            writePreservedCopy(preservedCopy, output)
            true
        } catch (e: IOException) {
            abandon(destination, e)
        } catch (e: SecurityException) {
            abandon(destination, e)
        }
    }

private fun Context.abandon(
    destination: Uri,
    cause: Exception,
): Boolean {
    Log.w(TAG, "The preserved copy was not saved", cause)
    runCatching { DocumentsContract.deleteDocument(contentResolver, destination) }
        .onFailure { Log.w(TAG, "The partial archive could not be deleted", it) }
    return false
}

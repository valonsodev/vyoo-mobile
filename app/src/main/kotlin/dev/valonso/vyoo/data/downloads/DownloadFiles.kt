package dev.valonso.vyoo.data.downloads

import android.content.Context
import android.os.StatFs
import dev.zacsweers.metro.Inject
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where downloads live on disk: one directory each. */
@Inject
class DownloadFiles(private val context: Context) {
    private val root: File get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "vyoo_downloads")

    fun directory(downloadId: Long): File = File(root, downloadId.toString())

    suspend fun delete(downloadId: Long) = withContext(Dispatchers.IO) { directory(downloadId).deleteRecursively() }

    suspend fun deleteAll() = withContext(Dispatchers.IO) { root.deleteRecursively() }

    /** How big the storage that holds the downloads is, and how much of it is free. */
    suspend fun space(): StorageSpace? = withContext(Dispatchers.IO) {
        // The directory may not be there yet, unlike the one it goes in.
        runCatching { StatFs((root.parentFile ?: root).path) }.getOrNull()?.let { StorageSpace(it.totalBytes, it.availableBytes) }
    }

    suspend fun totalBytes(): Long = withContext(Dispatchers.IO) { root.totalSize() }
}

data class StorageSpace(val totalBytes: Long, val freeBytes: Long)

/** The size of every file under this directory; 0 when it doesn't exist. */
fun File.totalSize(): Long = walkTopDown().filter { it.isFile }.sumOf { it.length() }

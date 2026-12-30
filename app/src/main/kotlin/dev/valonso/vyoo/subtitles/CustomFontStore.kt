package dev.valonso.vyoo.subtitles

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.UserException
import dev.valonso.vyoo.util.checkForUser
import dev.valonso.vyoo.util.textOf
import dev.zacsweers.metro.Inject
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CustomFont(val name: String, val path: String)

/** Font files the user imported for subtitles. */
@Inject
class CustomFontStore(private val context: Context) {
    private val directory: File get() = File(context.filesDir, "custom_fonts")

    suspend fun list(): List<CustomFont> = withContext(Dispatchers.IO) {
        directory.listFiles { file -> file.isFile && file.extension.lowercase() in EXTENSIONS }.orEmpty()
            .sortedBy { it.name.lowercase() }
            .map { CustomFont(it.nameWithoutExtension, it.path) }
    }

    /** Copies the font at [uri] here. Fails if Android can't read it as a font. */
    suspend fun import(uri: Uri): CustomFont = withContext(Dispatchers.IO) {
        val fileName = displayName(uri) ?: "CustomFont.ttf"
        val extension = fileName.substringAfterLast('.', "").lowercase()
        checkForUser(extension in EXTENSIONS) { textOf(R.string.select_a_ttf_or_otf_font_file) }
        val name = fileName.substringBeforeLast('.').replace(UNSAFE_NAME_CHARS, "").trim().ifBlank { "CustomFont" }

        // Checked in a temporary file first, so a bad one can't replace a font of the same name.
        val temporary = File.createTempFile("font", null, context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw UserException(textOf(R.string.could_not_read_selected_font_file))
            input.use { source -> temporary.outputStream().use(source::copyTo) }
            val typeface = runCatching { Typeface.createFromFile(temporary) }.getOrNull()
            checkForUser(typeface != null && typeface != Typeface.DEFAULT) { textOf(R.string.invalid_or_unsupported_font_file) }
            val target = File(directory.apply { mkdirs() }, "$name.$extension")
            temporary.copyTo(target, overwrite = true)
            SubtitleTypefaces.invalidate(target.path)
            CustomFont(name, target.path)
        } finally {
            temporary.delete()
        }
    }

    suspend fun delete(font: CustomFont) = withContext(Dispatchers.IO) {
        File(font.path).delete()
        SubtitleTypefaces.invalidate(font.path)
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/')

    private companion object {
        val EXTENSIONS = setOf("ttf", "otf")
        val UNSAFE_NAME_CHARS = Regex("[^A-Za-z0-9._ -]")
    }
}

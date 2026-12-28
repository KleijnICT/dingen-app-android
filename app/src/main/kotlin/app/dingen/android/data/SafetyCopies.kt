package app.dingen.android.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * The safety copy of a link (standalone.md §5.3, step 3): an export of the
 * local replica in the device's Downloads, in a folder Dingen, where it
 * stays until the user removes it, also when the app is removed.
 */
object SafetyCopies {
    const val FOLDER = "Dingen"

    /** Saves [bytes] as [name]; returns where it went, as the user finds it. */
    fun save(context: Context, name: String, bytes: ByteArray): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("no room in Downloads")
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("cannot write $name")
            // Android adds " (1)" when the name is taken: show the name it got.
            val stored = resolver.query(uri, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: name
            return Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + "/" + stored
        }
        // Android 8 and 9: the app's own folder, without a storage permission.
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, FOLDER).apply { mkdirs() }
        val file = File(dir, name)
        file.writeBytes(bytes)
        return file.absolutePath
    }
}

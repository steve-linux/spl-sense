package io.github.stevelinux.splsense

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Puts photos and videos in the SPL Sense album of the gallery. */
object MediaSaver {
    private const val ALBUM = "SPL Sense"

    private fun name() = "spl-sense-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())

    fun videoValues() = values("video/mp4", Environment.DIRECTORY_MOVIES)

    private fun values(mime: String, directory: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name())
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        // Older versions pick the default folder of the collection.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/$ALBUM")
        }
    }

    @Throws(IOException::class)
    fun savePhoto(context: Context, photo: Bitmap): Uri {
        val resolver = context.contentResolver
        val uri = resolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values("image/jpeg", Environment.DIRECTORY_PICTURES),
        ) ?: throw IOException("No media entry")
        try {
            val written = resolver.openOutputStream(uri)?.use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            if (written != true) throw IOException("Photo not written")
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
        return uri
    }

    fun shareIntent(uri: Uri, mime: String): Intent = Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        null,
    )
}

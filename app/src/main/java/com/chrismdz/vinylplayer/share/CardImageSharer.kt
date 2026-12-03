package com.chrismdz.vinylplayer.share

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Sends or saves a rendered card. Knows nothing about what the card shows. */
internal object CardImageSharer {
    /**
     * Opens Android's share sheet. The image goes to one fixed cache file per [directory], overwritten
     * each time, so temporary copies never pile up. [directory] must be declared in the FileProvider.
     */
    suspend fun share(context: Context, image: Bitmap, directory: String, fileName: String, text: String, chooserTitle: String) {
        val file = withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, directory).apply { mkdirs() }
            File(folder, fileName).also { target ->
                FileOutputStream(target).use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.lyricsshare", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(text, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    /** Whether saving needs the legacy storage permission (Android 9 and older). */
    val needsLegacyWritePermission: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    /** Saves the image to Pictures/VinylPlayer in the gallery. Returns true on success. */
    suspend fun saveToGallery(context: Context, image: Bitmap, name: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(60).ifBlank { "tarjeta" }
        val displayName = "VinylPlayer - $safeName - ${System.currentTimeMillis()}.png"
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/VinylPlayer")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                try {
                    resolver.openOutputStream(uri)?.use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        ?: error("No output stream")
                    resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                    true
                } catch (error: Exception) {
                    resolver.delete(uri, null, null)
                    throw error
                }
            } else {
                @Suppress("DEPRECATION")
                val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "VinylPlayer")
                    .apply { mkdirs() }
                val file = File(directory, displayName)
                FileOutputStream(file).use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
                true
            }
        }.getOrDefault(false)
    }
}

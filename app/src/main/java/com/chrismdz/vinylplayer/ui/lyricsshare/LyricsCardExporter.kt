package com.chrismdz.vinylplayer.ui.lyricsshare

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import com.chrismdz.vinylplayer.share.CardImageSharer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns a card into a real image (not a screenshot) and shares or saves it. */
internal object LyricsCardExporter {
    private const val SHARE_DIRECTORY = "lyrics_cards"
    private const val SHARE_FILE = "VinylPlayer-letra.png"

    /** Renders the card at full 1080×1920 resolution, off the main thread. */
    suspend fun render(content: LyricsCardContent, style: LyricsCardStyle, colors: LyricsCardColors): Bitmap =
        withContext(Dispatchers.Default) {
            // A software canvas can't draw hardware bitmaps; use a software copy of the cover if needed.
            val cover = content.cover?.let { bitmap ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                    bitmap.copy(Bitmap.Config.ARGB_8888, false)
                } else bitmap
            }
            val image = Bitmap.createBitmap(LyricsCardRenderer.WIDTH, LyricsCardRenderer.HEIGHT, Bitmap.Config.ARGB_8888)
            LyricsCardRenderer.draw(Canvas(image), content.copy(cover = cover), style, colors)
            image
        }

    /** Opens Android's share sheet (Instagram Stories, WhatsApp, Snapchat…). */
    suspend fun share(context: Context, image: Bitmap, songTitle: String) =
        CardImageSharer.share(context, image, SHARE_DIRECTORY, SHARE_FILE, songTitle, "Compartir letra")

    /** Whether saving needs the legacy storage permission (Android 9 and older). */
    val needsLegacyWritePermission: Boolean get() = CardImageSharer.needsLegacyWritePermission

    /** Saves the image to Pictures/VinylPlayer in the gallery. Returns true on success. */
    suspend fun saveToGallery(context: Context, image: Bitmap, songTitle: String): Boolean =
        CardImageSharer.saveToGallery(context, image, songTitle.ifBlank { "letra" })
}

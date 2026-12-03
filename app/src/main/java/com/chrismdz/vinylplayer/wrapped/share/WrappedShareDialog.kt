package com.chrismdz.vinylplayer.wrapped.share

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.chrismdz.vinylplayer.share.CardImageSharer
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.VinylShapes
import com.chrismdz.vinylplayer.ui.VinylSpacing
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.ui.WrappedFormat
import com.chrismdz.vinylplayer.wrapped.ui.WrappedArt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHARE_DIRECTORY = "wrapped_cards"
private const val SHARE_FILE = "VinylPlayer-wrapped.png"

private sealed interface CardImage {
    data object Rendering : CardImage
    data object Unavailable : CardImage
    class Ready(val bitmap: Bitmap) : CardImage
}

/** Preview of one card, rendered once at full resolution; what is shown is what gets shared. */
@Composable
internal fun WrappedShareDialog(kind: WrappedCardKind, summary: WrappedSummary, art: WrappedArt, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val image by produceState<CardImage>(CardImage.Rendering, kind, summary, accent) {
        value = try {
            val card = buildWrappedCard(kind, summary, art)
            if (card == null) CardImage.Unavailable else withContext(Dispatchers.Default) {
                val bitmap = Bitmap.createBitmap(WrappedCardRenderer.WIDTH, WrappedCardRenderer.HEIGHT, Bitmap.Config.ARGB_8888)
                WrappedCardRenderer.draw(Canvas(bitmap), card, accent)
                CardImage.Ready(bitmap)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CardImage.Unavailable
        } catch (_: OutOfMemoryError) {
            CardImage.Unavailable
        }
    }
    val ready = (image as? CardImage.Ready)?.bitmap
    val title = kind.title(summary.isWeekly)
    val shareText = "$title · ${WrappedFormat.title(summary.period)}"
    var busy by remember { mutableStateOf(false) }

    fun save() {
        val bitmap = ready ?: return
        if (busy) return
        busy = true
        scope.launch {
            val saved = CardImageSharer.saveToGallery(context, bitmap, "Wrapped ${summary.period.id} $title")
            busy = false
            Toast.makeText(
                context,
                if (saved) "Imagen guardada en Imágenes/VinylPlayer" else "No se pudo guardar la imagen",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val legacyWritePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save() else Toast.makeText(context, "Se necesita permiso para guardar en la galería", Toast.LENGTH_SHORT).show()
    }
    fun requestSave() {
        val needsPermission = CardImageSharer.needsLegacyWritePermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) legacyWritePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else save()
    }
    fun share() {
        val bitmap = ready ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                CardImageSharer.share(context, bitmap, SHARE_DIRECTORY, SHARE_FILE, shareText, "Compartir Vinyl Wrapped")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, "No se pudo compartir la imagen", Toast.LENGTH_SHORT).show()
            }
            busy = false
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
                .padding(horizontal = VinylSpacing.screenHorizontal, vertical = VinylSpacing.screenTop)
        ) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Cerrar", tint = MaterialTheme.colorScheme.onBackground) }
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = VinylSpacing.sm), contentAlignment = Alignment.Center) {
                when (val current = image) {
                    CardImage.Rendering -> CircularProgressIndicator()
                    CardImage.Unavailable -> Text("No hay datos para esta tarjeta", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    is CardImage.Ready -> Image(
                        current.bitmap.asImageBitmap(),
                        "Vista previa: $title",
                        Modifier.aspectRatio(WrappedCardRenderer.WIDTH.toFloat() / WrappedCardRenderer.HEIGHT)
                            .clip(VinylShapes.group),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(VinylSpacing.sm, Alignment.CenterHorizontally)) {
                val enabled = ready != null && !busy
                LibraryPill("Compartir", selected = true, icon = Icons.Default.Share, enabled = enabled) { share() }
                LibraryPill("Guardar", icon = Icons.Default.Download, enabled = enabled) { requestSave() }
            }
        }
    }
}

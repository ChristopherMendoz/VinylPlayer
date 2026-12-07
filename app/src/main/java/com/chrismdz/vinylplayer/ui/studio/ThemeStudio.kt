package com.chrismdz.vinylplayer.ui.studio

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chrismdz.vinylplayer.settings.ThemeMode
import com.chrismdz.vinylplayer.theme.BackgroundKind
import com.chrismdz.vinylplayer.theme.BackgroundSpec
import com.chrismdz.vinylplayer.theme.ColorMath
import com.chrismdz.vinylplayer.theme.ColorRole
import com.chrismdz.vinylplayer.theme.ContrastIssue
import com.chrismdz.vinylplayer.theme.CustomTheme
import com.chrismdz.vinylplayer.theme.GradientStop
import com.chrismdz.vinylplayer.theme.ThemeContrast
import com.chrismdz.vinylplayer.theme.ThemeJson
import com.chrismdz.vinylplayer.theme.ThemeLayer
import com.chrismdz.vinylplayer.theme.ThemeLimits
import com.chrismdz.vinylplayer.theme.ThemeParse
import com.chrismdz.vinylplayer.theme.ThemePresets
import com.chrismdz.vinylplayer.theme.ThemeRepository
import com.chrismdz.vinylplayer.theme.drawThemeBackground
import com.chrismdz.vinylplayer.theme.customThemeBackground
import com.chrismdz.vinylplayer.ui.LibraryPill
import com.chrismdz.vinylplayer.ui.VinylPlayerTheme
import com.chrismdz.vinylplayer.ui.VinylSpacing
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

private enum class StudioTab(val title: String) { COLORS("Colores"), BACKGROUNDS("Fondos"), THEMES("Mis temas") }

/**
 * Theme Studio: a full-screen editor for the custom theme. What is edited is a draft; the app keeps its
 * applied theme until the user chooses Aplicar, and Descartar returns to the last saved version. The preview
 * at the top is drawn with the draft through the same theme code as the app, so what it shows is what will be applied.
 */
@Composable
internal fun ThemeStudioDialog(
    activeThemeId: String?,
    customModeActive: Boolean,
    onApply: (themeId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val saved by ThemeRepository.themes.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf(ThemeRepository.resolve(activeThemeId)) }
    var baseline by remember { mutableStateOf(draft) }
    var tabName by rememberSaveable { mutableStateOf(StudioTab.COLORS.name) }
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var fixPreview by remember { mutableStateOf<CustomTheme?>(null) }
    var toDelete by remember { mutableStateOf<CustomTheme?>(null) }
    var toExport by remember { mutableStateOf<CustomTheme?>(null) }

    val isStored = saved.any { it.id == draft.id }
    val dirty = draft != baseline
    val canSave = dirty || (!isStored && !draft.builtIn)
    val issues = remember(draft) { ThemeContrast.check(draft) }

    fun save(): CustomTheme {
        val stored = ThemeRepository.save(draft)
        draft = stored
        baseline = stored
        return stored
    }

    /** Runs [action], asking first if there are unsaved changes. */
    fun guarded(action: () -> Unit) {
        if (dirty) pending = action else action()
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val theme = toExport
        toExport = null
        if (uri != null && theme != null) {
            message = try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(ThemeJson.export(theme).toByteArray()) }
                "Tema «${theme.name}» exportado."
            } catch (error: IOException) {
                "No se pudo guardar el archivo."
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val text = readLimited(context, uri)
            message = when {
                text == null -> "No se pudo leer el archivo."
                else -> when (val result = ThemeRepository.importText(text)) {
                    is ThemeParse.Ok -> "Tema «${result.theme.name}» importado."
                    is ThemeParse.Invalid -> "No se importó: ${result.message}"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { guarded(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                // ---- Top bar ------------------------------------------------------------------
                Row(Modifier.fillMaxWidth().padding(horizontal = VinylSpacing.xs, vertical = VinylSpacing.xxs), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { guarded(onDismiss) }) {
                        Icon(Icons.Default.Close, "Cerrar Theme Studio", tint = MaterialTheme.colorScheme.onBackground)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Theme Studio", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            draft.name + if (dirty) " · sin guardar" else if (draft.builtIn) " · predefinido" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                        )
                    }
                    if (dirty) LibraryPill("Descartar") { draft = baseline; message = "Se descartaron los cambios." }
                    Spacer(Modifier.width(6.dp))
                    if (canSave) LibraryPill("Guardar") { save(); message = "Tema guardado." }
                    Spacer(Modifier.width(6.dp))
                    LibraryPill("Aplicar", selected = true) {
                        val id = if (dirty || (!isStored && !draft.builtIn)) save().id else draft.id
                        if (activeThemeId != null && activeThemeId != id) ThemeRepository.rememberPrevious(activeThemeId)
                        onApply(id)
                        message = "Tema aplicado."
                    }
                    Spacer(Modifier.width(6.dp))
                }
                ThemePreview(draft, Modifier.fillMaxWidth().padding(horizontal = VinylSpacing.md))
                message?.let {
                    Text(
                        it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().clickable { message = null }.padding(horizontal = VinylSpacing.md, vertical = VinylSpacing.xxs)
                    )
                }
                if (!customModeActive) {
                    Text(
                        "El modo Personalizado no está activo. Aplicar lo activa.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = VinylSpacing.md)
                    )
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = VinylSpacing.md, vertical = VinylSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioTab.entries.forEach { tab ->
                        LibraryPill(tab.title, selected = tabName == tab.name) { tabName = tab.name }
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = VinylSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(VinylSpacing.sm)
                ) {
                    when (StudioTab.valueOf(tabName)) {
                        StudioTab.COLORS -> ColorsTab(draft, issues, { draft = it }, onFix = { fixPreview = ThemeContrast.withFixes(draft) })
                        StudioTab.BACKGROUNDS -> BackgroundsTab(draft) { draft = it }
                        StudioTab.THEMES -> ThemesTab(
                            library = ThemePresets.all + saved,
                            draftId = draft.id,
                            activeId = if (customModeActive) activeThemeId else null,
                            onNew = {
                                guarded {
                                    val fresh = newTheme()
                                    draft = fresh
                                    baseline = fresh
                                    tabName = StudioTab.COLORS.name
                                }
                            },
                            onImport = { importLauncher.launch(arrayOf("*/*")) },
                            previous = ThemeRepository.previous()?.takeIf { it.id != activeThemeId },
                            onRestorePrevious = { previousTheme ->
                                ThemeRepository.rememberPrevious(activeThemeId)
                                onApply(previousTheme.id)
                                message = "Se volvió a «${previousTheme.name}»."
                            },
                            onEdit = { theme ->
                                guarded { draft = theme; baseline = theme; tabName = StudioTab.COLORS.name }
                            },
                            onDuplicate = { theme ->
                                ThemeRepository.duplicate(theme.id)?.let { message = "Se creó «${it.name}»." }
                            },
                            onExport = { theme ->
                                toExport = theme
                                exportLauncher.launch("${theme.name}.vinyltheme.json")
                            },
                            onDelete = { toDelete = it }
                        )
                    }
                    Spacer(Modifier.height(VinylSpacing.xl))
                }
            }
        }
    }

    // ---- Dialogs ----------------------------------------------------------------------------
    pending?.let { action ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Cambios sin guardar") },
            text = { Text("Has modificado «${draft.name}». ¿Qué hacemos con los cambios?") },
            confirmButton = { TextButton(onClick = { save(); pending = null; action() }) { Text("Guardar y continuar") } },
            dismissButton = { TextButton(onClick = { draft = baseline; pending = null; action() }) { Text("Descartar") } }
        )
    }
    fixPreview?.let { fixed ->
        val changes = ColorRole.entries.filter { fixed.color(it) != draft.color(it) }
        AlertDialog(
            onDismissRequest = { fixPreview = null },
            title = { Text("Mejorar el contraste") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Se ajustará el brillo de estos colores, sin cambiar su tono. Puedes deshacerlo con Descartar.")
                    changes.forEach { role ->
                        Text(
                            "${role.title}: ${ColorMath.toHex(draft.color(role))} → ${ColorMath.toHex(fixed.color(role))}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (changes.isEmpty()) Text("No hay un ajuste que lo resuelva sin cambiar el diseño.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { draft = fixed; fixPreview = null }, enabled = changes.isNotEmpty()) { Text("Aplicar ajustes") } },
            dismissButton = { TextButton(onClick = { fixPreview = null }) { Text("Dejarlo como está") } }
        )
    }
    toDelete?.let { theme ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Eliminar tema") },
            text = { Text("«${theme.name}» se eliminará. Si estaba activo, la app usará el tema predefinido Medianoche.") },
            confirmButton = {
                TextButton(onClick = {
                    ThemeRepository.delete(theme.id)
                    if (draft.id == theme.id) { draft = ThemePresets.default; baseline = draft }
                    toDelete = null
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
}

private fun newTheme(): CustomTheme = CustomTheme(
    id = ThemeJson.newId(), name = "Mi tema", dark = true, colors = CustomTheme.DEFAULT_COLORS, layers = emptyList(),
    createdAt = 0L, modifiedAt = 0L
)

/** Reads a file but never more than a theme can be, so a huge file cannot exhaust memory. */
private fun readLimited(context: Context, uri: Uri): String? = try {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val reader = stream.bufferedReader()
        val buffer = CharArray(ThemeLimits.MAX_FILE_CHARS + 1)
        var count = 0
        while (count < buffer.size) {
            val read = reader.read(buffer, count, buffer.size - count)
            if (read < 0) break
            count += read
        }
        String(buffer, 0, count)
    }
} catch (error: IOException) {
    null
}

// ---- Preview ---------------------------------------------------------------------------------------

/** A miniature of the app painted with [theme] by the real theme code: background, card, text, accent, navigation. */
@Composable
private fun ThemePreview(theme: CustomTheme, modifier: Modifier = Modifier) {
    VinylPlayerTheme(themeMode = ThemeMode.CUSTOM, customTheme = theme) {
        val shape = RoundedCornerShape(20.dp)
        Box(modifier.clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape).customThemeBackground(theme).padding(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tu música", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                    Text("Biblioteca", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PlayArrow, null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text("Canción de ejemplo", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        Text("Artista · Álbum", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    Box(Modifier.fillMaxWidth(0.4f).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    listOf(Icons.Default.Home, Icons.Default.Search, Icons.Default.LibraryMusic, Icons.Default.Settings).forEachIndexed { i, icon ->
                        Icon(icon, null, tint = if (i == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---- Colours tab ------------------------------------------------------------------------------------

@Composable
private fun ColorsTab(draft: CustomTheme, issues: List<ContrastIssue>, onChange: (CustomTheme) -> Unit, onFix: () -> Unit) {
    var openRole by rememberSaveable { mutableStateOf<String?>(null) }
    OutlinedTextField(
        value = draft.name,
        onValueChange = { onChange(draft.copy(name = it.take(ThemeLimits.MAX_NAME))) },
        modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre del tema") },
        shape = RoundedCornerShape(12.dp)
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Base oscura", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Indica si es un tema oscuro o claro (barras del sistema y reglas de contraste). Los colores son siempre los tuyos.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = draft.dark, onCheckedChange = { onChange(draft.copy(dark = it)) })
    }
    // The base colour lives with the backgrounds; the rest are grouped by what they paint.
    val roles = ColorRole.entries.filter { it != ColorRole.BACKGROUND }
    roles.groupBy { it.group }.forEach { (group, inGroup) ->
        Text(group.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        inGroup.forEach { role ->
            val open = openRole == role.key
            RoleRow(role, draft.color(role), open) { openRole = if (open) null else role.key }
            if (open) {
                ColorPickerPanel(
                    draft.color(role), { onChange(draft.withColor(role, it)) },
                    alphaEditable = role.alphaEditable, minAlpha = role.minAlpha
                )
            }
        }
    }
    ContrastReport(issues, onFix)
}

@Composable
private fun RoleRow(role: ColorRole, argb: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClickLabel = if (open) "Cerrar" else "Editar", onClick = onToggle).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                .background(Color.Gray.copy(alpha = 0.35f)).background(Color(argb))
        )
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(role.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(role.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(ColorMath.toHex(argb, role.alphaEditable), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ContrastReport(issues: List<ContrastIssue>, onFix: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Legibilidad", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        if (issues.isEmpty()) {
            Text("Los textos y el acento se leen bien sobre el fondo, las tarjetas y los diálogos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                "Estas combinaciones pueden costar de leer. Puedes conservarlas si es lo que quieres: no se cambia nada sin preguntarte.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            issues.forEach { issue ->
                Text(
                    "${issue.role.title} sobre ${issue.against}: contraste ${"%.1f".format(issue.ratio)}:1 (mínimo ${"%.1f".format(issue.required)}:1)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
                )
            }
            LibraryPill("Mejorar el contraste…", onClick = onFix)
        }
    }
}

// ---- Backgrounds tab --------------------------------------------------------------------------------

@Composable
private fun BackgroundsTab(draft: CustomTheme, onChange: (CustomTheme) -> Unit) {
    var baseOpen by rememberSaveable { mutableStateOf(false) }
    var openLayer by rememberSaveable { mutableStateOf<String?>(null) }

    RoleRow(ColorRole.BACKGROUND, draft.color(ColorRole.BACKGROUND), baseOpen) { baseOpen = !baseOpen }
    if (baseOpen) ColorPickerPanel(draft.color(ColorRole.BACKGROUND), { onChange(draft.withColor(ColorRole.BACKGROUND, it)) }, alphaEditable = false)

    Text(
        "CAPAS (${draft.layers.size}/${ThemeLimits.MAX_LAYERS})",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp)
    )
    Text(
        "Cada capa se dibuja sobre el color base, de abajo arriba. Las pantallas con color de portada conservan el suyo.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    fun updateLayers(layers: List<ThemeLayer>) = onChange(draft.copy(layers = layers))
    fun updateLayer(id: String, change: (ThemeLayer) -> ThemeLayer) = updateLayers(draft.layers.map { if (it.id == id) change(it) else it })

    draft.layers.forEachIndexed { index, layer ->
        val open = openLayer == layer.id
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = layer.enabled, onCheckedChange = { updateLayer(layer.id) { l -> l.copy(enabled = it) } })
                Text(
                    "Capa ${index + 1} · ${layer.spec.kind.title}", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 10.dp).weight(1f)
                )
                IconButton(onClick = { if (index < draft.layers.lastIndex) updateLayers(draft.layers.toMutableList().also { it.add(index + 1, it.removeAt(index)) }) }, enabled = index < draft.layers.lastIndex) {
                    Icon(Icons.Default.KeyboardArrowUp, "Subir la capa", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { if (index > 0) updateLayers(draft.layers.toMutableList().also { it.add(index - 1, it.removeAt(index)) }) }, enabled = index > 0) {
                    Icon(Icons.Default.KeyboardArrowDown, "Bajar la capa", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { updateLayers(draft.layers.filterNot { it.id == layer.id }) }) {
                    Icon(Icons.Default.Delete, "Eliminar la capa", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Canvas(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp))) {
                drawThemeBackground(draft.copy(layers = listOf(layer.copy(enabled = true))))
            }
            LabeledSlider("Opacidad de la capa", "${Math.round(layer.opacity * 100)}%", layer.opacity, 0f..1f, { value -> updateLayer(layer.id) { it.copy(opacity = value) } })
            TextButton(onClick = { openLayer = if (open) null else layer.id }) { Text(if (open) "Cerrar el editor" else "Editar la capa") }
            if (open) BackgroundEditor(layer.spec, { spec -> updateLayer(layer.id) { it.copy(spec = spec) } })
        }
    }
    LibraryPill("Añadir capa", enabled = draft.layers.size < ThemeLimits.MAX_LAYERS) {
        val accent = draft.color(ColorRole.ACCENT)
        val layer = ThemeLayer(
            id = "layer-" + UUID.randomUUID().toString().take(8),
            spec = BackgroundSpec(
                BackgroundKind.RADIAL,
                listOf(GradientStop(0f, ColorMath.withAlpha(accent, 200)), GradientStop(1f, ColorMath.withAlpha(accent, 0))),
                centerX = 0.5f, centerY = 0f, radius = 1f
            ),
            opacity = 0.8f
        )
        updateLayers(draft.layers + layer)
        openLayer = layer.id
    }
}

// ---- Library tab ------------------------------------------------------------------------------------

@Composable
private fun ThemesTab(
    library: List<CustomTheme>,
    draftId: String,
    activeId: String?,
    onNew: () -> Unit,
    onImport: () -> Unit,
    previous: CustomTheme?,
    onRestorePrevious: (CustomTheme) -> Unit,
    onEdit: (CustomTheme) -> Unit,
    onDuplicate: (CustomTheme) -> Unit,
    onExport: (CustomTheme) -> Unit,
    onDelete: (CustomTheme) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LibraryPill("Nuevo tema", selected = true, onClick = onNew)
        LibraryPill("Importar", onClick = onImport)
        if (previous != null) LibraryPill("Volver a «${previous.name.take(14)}»") { onRestorePrevious(previous) }
    }
    library.forEach { theme ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(width = 56.dp, height = 44.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))) {
                drawThemeBackground(theme)
                drawCircle(Color(theme.applied(ColorRole.ACCENT)), 6.dp.toPx(), center)
            }
            Column(Modifier.padding(horizontal = 10.dp).weight(1f)) {
                Text(theme.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        if (theme.builtIn) "Predefinido" else "Mío",
                        if (theme.id == activeId) "Activo" else null,
                        if (theme.id == draftId) "En edición" else null
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onEdit(theme) }) { Text("Editar") }
                IconButton(onClick = { onDuplicate(theme) }) { Icon(Icons.Default.ContentCopy, "Duplicar", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (!theme.builtIn) {
                    TextButton(onClick = { onExport(theme) }) { Text("Exportar") }
                    IconButton(onClick = { onDelete(theme) }) { Icon(Icons.Default.Delete, "Eliminar", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

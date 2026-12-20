package com.chrismdz.vinylplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chrismdz.vinylplayer.data.AlbumCollaboration
import com.chrismdz.vinylplayer.data.AlbumCreditDraft
import com.chrismdz.vinylplayer.data.AlbumDraft
import com.chrismdz.vinylplayer.data.AlbumRole
import com.chrismdz.vinylplayer.data.AlbumType
import com.chrismdz.vinylplayer.data.ArtistCatalogItem
import com.chrismdz.vinylplayer.data.Collaboration
import com.chrismdz.vinylplayer.data.ProfileRef
import com.chrismdz.vinylplayer.data.ProjectDraft
import com.chrismdz.vinylplayer.data.albumDraftError
import com.chrismdz.vinylplayer.data.artistIdentity
import com.chrismdz.vinylplayer.data.projectDraftError

/** A row of names that each open their profile. */
@Composable
internal fun ProfileLinks(
    title: String?,
    profiles: List<ProfileRef>,
    titleColor: Color,
    nameColor: Color,
    onOpen: (artistId: String) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: Int = 14
) {
    if (profiles.isEmpty()) return
    Row(modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        title?.let { Text("$it · ", color = titleColor, fontSize = fontSize.sp) }
        profiles.forEachIndexed { index, profile ->
            if (index > 0) Text(", ", color = titleColor, fontSize = fontSize.sp)
            Text(
                profile.name,
                color = nameColor,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp))
                    .clickable(onClickLabel = "Ver perfil de ${profile.name}") { onOpen(profile.artistId) }
                    .padding(vertical = 4.dp)
            )
        }
    }
}

/** How a profile is tied to others: members, projects and other names. */
@Composable
internal fun ProfileRelations(
    artist: ArtistCatalogItem,
    collaboration: Collaboration,
    catalog: List<ArtistCatalogItem>,
    onOpen: (artistId: String) -> Unit
) {
    val names = remember(catalog) { catalog.associate { it.artistId to it.name } }
    fun refs(ids: List<String>) = ids.mapNotNull { id -> names[id]?.let { ProfileRef(id, it) } }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val strong = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        artist.formedDate?.let { Text("Desde $it", color = muted, fontSize = 13.sp) }
        artist.description?.let {
            Text(it, color = muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        if (artist.isProject) {
            ProfileLinks("Integrantes", collaboration.members[artist.artistId].orEmpty(), muted, strong, onOpen)
        } else {
            ProfileLinks("Proyectos", refs(collaboration.projectsOf(artist.artistId)), muted, strong, onOpen)
            ProfileLinks("También conocido como", refs(collaboration.aliases.others(artist.artistId)), muted, strong, onOpen)
        }
    }
}

/** Credits of an album the user described, in place of the ones guessed from its files. */
@Composable
internal fun AlbumCreditsHeader(
    album: AlbumCollaboration,
    /** Guests named by the files who aren't part of the description. */
    featured: List<String>,
    titleColor: Color,
    nameColor: Color,
    onOpen: (artistId: String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (album.type == AlbumType.COMPILATION) {
            Text(album.label, color = nameColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        } else {
            val project = album.project
            if (project != null) {
                ProfileLinks(null, listOf(project), titleColor, nameColor, onOpen, fontSize = 17)
                ProfileLinks("Integrantes", album.members, titleColor, nameColor, onOpen)
            }
            val credited = album.artists.filter { it.artistId != project?.artistId }
            val main = credited.filter { it.role != AlbumRole.GUEST }
                .sortedBy { it.role != AlbumRole.PRIMARY }
                .map { ProfileRef(it.artistId, it.name) }
            ProfileLinks(
                if (project != null) "Artistas del álbum" else null, main, titleColor, nameColor, onOpen,
                fontSize = if (project != null) 14 else 17
            )
            ProfileLinks(
                "Colaboradores",
                credited.filter { it.role == AlbumRole.GUEST }.map { ProfileRef(it.artistId, it.name) },
                titleColor, nameColor, onOpen
            )
        }
        if (featured.isNotEmpty()) {
            val text = "Featuring · ${featured.joinToString(", ")}"
            var expanded by remember(text) { mutableStateOf(false) }
            Text(
                text,
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 2.dp),
                color = titleColor,
                fontSize = 14.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EditorScreen(
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = VinylSpacing.md)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Clear, "Cancelar", tint = MaterialTheme.colorScheme.onSurface) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onSave, enabled = saveEnabled) { Text("Guardar", fontWeight = FontWeight.Bold) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = VinylSpacing.xl), content = content)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
}

/** Search among the existing profiles, or add the typed name as a new one. */
@Composable
private fun ProfileAdder(
    placeholder: String,
    candidates: List<ArtistCatalogItem>,
    excludedIds: Set<String>,
    allowNew: Boolean,
    onAdd: (name: String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val id = artistIdentity(query)
    VinylSearchField(query, { query = it }, placeholder, Modifier.fillMaxWidth().padding(top = VinylSpacing.xs))
    if (id.isEmpty()) return
    val matches = remember(candidates, excludedIds, id) {
        candidates.filter { it.artistId !in excludedIds && artistIdentity(it.name).contains(id) }
            .sortedBy { it.artistId != id }
            .take(5)
    }
    matches.forEach { artist ->
        Text(
            artist.name,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().clickable { onAdd(artist.name); query = "" }.padding(vertical = 10.dp, horizontal = 8.dp)
        )
    }
    if (allowNew && id !in excludedIds && candidates.none { it.artistId == id }) {
        LibraryPill("Agregar «${query.trim()}»", icon = Icons.Default.Add) { onAdd(query.trim()); query = "" }
    }
}

@Composable
private fun NameRow(name: String, onRemove: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            name, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing()
        IconButton(onClick = onRemove) { Icon(Icons.Default.Clear, "Quitar $name", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun ProjectFields(
    members: MutableList<String>,
    catalog: List<ArtistCatalogItem>,
    projectId: String,
    description: String,
    onDescriptionChange: (String) -> Unit,
    formedDate: String,
    onFormedDateChange: (String) -> Unit
) {
    SectionLabel("Integrantes", Modifier.padding(top = VinylSpacing.md))
    Hint("Ser integrante no agrega créditos a las canciones.")
    members.forEach { member -> NameRow(member, onRemove = { members.remove(member) }) }
    ProfileAdder(
        placeholder = "Buscar o agregar integrante",
        candidates = catalog.filter { !it.isProject },
        // Projects are excluded here too, so typing one's name can't add it as a member.
        excludedIds = members.mapTo(hashSetOf(projectId), ::artistIdentity) + catalog.filter { it.isProject }.map { it.artistId },
        allowNew = true,
        onAdd = { members.add(it) }
    )
    OutlinedTextField(
        value = description,
        onValueChange = onDescriptionChange,
        label = { Text("Descripción (opcional)") },
        modifier = Modifier.fillMaxWidth().padding(top = VinylSpacing.sm)
    )
    OutlinedTextField(
        value = formedDate,
        onValueChange = onFormedDateChange,
        label = { Text("Año o fecha de creación (opcional)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(top = VinylSpacing.xs)
    )
}

/** How an album is organised. Saved inside the app only: the music files are never written. */
@Composable
internal fun AlbumCreditsEditor(
    albumName: String,
    collaboration: Collaboration,
    catalog: List<ArtistCatalogItem>,
    /** Album artists found in the files, offered as a starting point. */
    loadSuggestion: suspend () -> List<String>,
    onSave: (AlbumDraft) -> Unit,
    onDismiss: () -> Unit
) {
    val config = collaboration.albums[albumName]
    var type by remember { mutableStateOf(config?.type ?: AlbumType.SOLO) }
    val credits = remember {
        mutableStateListOf<AlbumCreditDraft>().apply {
            config?.artists?.forEach { add(AlbumCreditDraft(it.name, it.role)) }
        }
    }
    var hasProject by remember { mutableStateOf(config?.project != null) }
    var projectName by remember { mutableStateOf("") }
    var loadedProjectId by remember { mutableStateOf<String?>(null) }
    val members = remember { mutableStateListOf<String>() }
    var description by remember { mutableStateOf("") }
    var formedDate by remember { mutableStateOf("") }
    val projects = remember(catalog) { catalog.filter { it.isProject } }

    // Picking an existing project brings its data along, so saving never empties it by accident.
    fun nameProject(name: String) {
        projectName = name
        val id = artistIdentity(name)
        val existing = projects.firstOrNull { it.artistId == id }
        if (existing != null && loadedProjectId != id) {
            members.clear()
            members.addAll(collaboration.members[id].orEmpty().map { it.name })
            description = existing.description.orEmpty()
            formedDate = existing.formedDate.orEmpty()
            loadedProjectId = id
        } else if (existing == null && loadedProjectId != null) {
            members.clear()
            description = ""
            formedDate = ""
            loadedProjectId = null
        }
    }
    // Waits for the catalog, which holds the project's description and date.
    LaunchedEffect(projects.isEmpty()) {
        if (projectName.isEmpty()) config?.project?.let { nameProject(it.name) }
    }
    var suggestion by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(albumName) { suggestion = loadSuggestion() }

    val draft = AlbumDraft(
        title = albumName,
        type = type,
        credits = credits.toList(),
        project = if (hasProject) ProjectDraft(projectName, members.toList(), description, formedDate) else null
    )
    val error = albumDraftError(draft, collaboration)

    EditorScreen(
        title = "Créditos del álbum",
        subtitle = albumName,
        onDismiss = onDismiss,
        saveEnabled = error == null,
        onSave = { onSave(draft); onDismiss() }
    ) {
        SectionLabel("Tipo de álbum", Modifier.padding(top = VinylSpacing.sm))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlbumType.entries.forEach { option -> LibraryPill(option.label, selected = option == type) { type = option } }
        }
        when (type) {
            AlbumType.SOLO -> Hint("Se usan los artistas escritos en las canciones, como hasta ahora.")
            AlbumType.COMPILATION -> Hint(
                "Cada canción conserva sus créditos y nadie recibe las demás. " +
                    "Como las recopilaciones etiquetadas, no entra en el ranking de álbumes de Wrapped."
            )
            AlbumType.COLLABORATIVE -> {
                SectionLabel("Artistas acreditados en el álbum", Modifier.padding(top = VinylSpacing.md))
                credits.forEachIndexed { index, credit ->
                    NameRow(credit.name, onRemove = { credits.removeAt(index) }) {
                        TextButton(onClick = {
                            val next = AlbumRole.entries[(credit.role.ordinal + 1) % AlbumRole.entries.size]
                            // Only one can be the main artist.
                            if (next == AlbumRole.PRIMARY) {
                                credits.indices.filter { credits[it].role == AlbumRole.PRIMARY }
                                    .forEach { credits[it] = credits[it].copy(role = AlbumRole.ARTIST) }
                            }
                            credits[index] = credit.copy(role = next)
                        }) { Text(credit.role.label, fontSize = 12.sp) }
                        IconButton(onClick = { credits.add(index - 1, credits.removeAt(index)) }, enabled = index > 0) {
                            Icon(Icons.Default.KeyboardArrowUp, "Subir ${credit.name}")
                        }
                        IconButton(
                            onClick = { credits.add(index + 1, credits.removeAt(index)) },
                            enabled = index < credits.lastIndex
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, "Bajar ${credit.name}")
                        }
                    }
                }
                val addedIds = credits.mapTo(hashSetOf()) { artistIdentity(it.name) }
                ProfileAdder("Buscar o agregar artista", catalog, addedIds, allowNew = true) {
                    credits.add(AlbumCreditDraft(it))
                }
                val missing = suggestion.filter { artistIdentity(it) !in addedIds }
                if (missing.isNotEmpty()) {
                    TextButton(onClick = { missing.forEach { credits.add(AlbumCreditDraft(it)) } }) {
                        Text("Agregar los de los archivos: ${missing.joinToString(", ")}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (credits.map { collaboration.aliases.mainId(artistIdentity(it.name)) }.distinct().size < addedIds.size) {
                    Hint("Hay nombres de una misma identidad: se muestran por separado y en Wrapped cuentan una vez.")
                }

                Row(Modifier.fillMaxWidth().padding(top = VinylSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Text("¿Tiene un proyecto artístico propio?", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = hasProject, onCheckedChange = { hasProject = it }, colors = vinylSwitchColors())
                }
                if (hasProject) {
                    if (projects.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            projects.forEach { project ->
                                LibraryPill(project.name, selected = project.artistId == loadedProjectId) { nameProject(project.name) }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = ::nameProject,
                        label = { Text("Nombre del proyecto") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = VinylSpacing.xs)
                    )
                    catalog.firstOrNull { it.artistId == artistIdentity(projectName) && !it.isProject }?.let {
                        Hint("«${it.name}» ya es un perfil de artista y pasará a ser un proyecto.")
                    }
                    ProjectFields(
                        members, catalog, artistIdentity(projectName),
                        description, { description = it }, formedDate, { formedDate = it }
                    )
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(VinylSpacing.sm))
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
    }
}

/** A project's data, or the other names of an artist. */
@Composable
internal fun ProfileEditor(
    artist: ArtistCatalogItem,
    collaboration: Collaboration,
    catalog: List<ArtistCatalogItem>,
    /** Nothing refers to the profile, so it can be removed. */
    removable: Boolean,
    onSaveProject: (ProjectDraft) -> Unit,
    onDeleteProject: () -> Unit,
    onChooseImage: (android.net.Uri) -> Unit,
    onLinkAlias: (intoId: String) -> Unit,
    onUnlinkAlias: (artistId: String) -> Unit,
    onMakeMainAlias: (artistId: String) -> Unit,
    onForget: () -> Unit,
    onDismiss: () -> Unit
) {
    val members = remember(artist.artistId) {
        mutableStateListOf<String>().apply { addAll(collaboration.members[artist.artistId].orEmpty().map { it.name }) }
    }
    var description by remember(artist.artistId) { mutableStateOf(artist.description.orEmpty()) }
    var formedDate by remember(artist.artistId) { mutableStateOf(artist.formedDate.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(onChooseImage)
    }
    val draft = ProjectDraft(artist.name, members.toList(), description, formedDate)
    val error = if (artist.isProject) projectDraftError(draft, collaboration) else null

    EditorScreen(
        title = if (artist.isProject) "Editar proyecto" else "Identidad del artista",
        subtitle = artist.name,
        onDismiss = onDismiss,
        saveEnabled = error == null,
        onSave = { if (artist.isProject) onSaveProject(draft); onDismiss() }
    ) {
        if (artist.isProject) {
            LibraryPill("Elegir imagen") { imagePicker.launch("image/*") }
            ProjectFields(
                members, catalog, artist.artistId,
                description, { description = it }, formedDate, { formedDate = it }
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.padding(top = VinylSpacing.md)) {
                Text("Eliminar proyecto", color = MaterialTheme.colorScheme.error)
            }
        } else {
            SectionLabel("Otros nombres de la misma persona", Modifier.padding(top = VinylSpacing.sm))
            Hint(
                "Los perfiles, imágenes y créditos quedan como están. Wrapped los cuenta como un solo artista. " +
                    "Estos cambios se aplican al momento."
            )
            val aliases = collaboration.aliases
            val others = aliases.others(artist.artistId)
            val names = remember(catalog) { catalog.associate { it.artistId to it.name } }
            val mainId = aliases.mainId(artist.artistId)
            if (others.isNotEmpty()) {
                Hint("Nombre en las estadísticas: ${names[mainId] ?: artist.name}")
                if (mainId != artist.artistId) {
                    LibraryPill("Usar «${artist.name}» en las estadísticas") { onMakeMainAlias(artist.artistId) }
                }
                others.forEach { id -> NameRow(names[id] ?: id, onRemove = { onUnlinkAlias(id) }) }
            }
            ProfileAdder(
                placeholder = "Es la misma persona que…",
                candidates = catalog.filter { !it.isProject },
                excludedIds = (others + artist.artistId).toSet(),
                allowNew = false,
                onAdd = { name -> onLinkAlias(artistIdentity(name)) }
            )
            if (removable) {
                TextButton(onClick = { onForget(); onDismiss() }, modifier = Modifier.padding(top = VinylSpacing.md)) {
                    Text("Eliminar perfil", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar proyecto") },
            text = { Text("Se quitan sus integrantes y su relación con los álbumes. No se borran canciones, álbumes ni perfiles de integrantes.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDeleteProject(); onDismiss() }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
        )
    }
}

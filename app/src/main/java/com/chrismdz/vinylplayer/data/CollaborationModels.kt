package com.chrismdz.vinylplayer.data

/** A profile is a person or group credited by name, or a joint project with its own members. */
enum class ArtistKind { ARTIST, PROJECT }

enum class AlbumType(val label: String) {
    SOLO("Individual"),
    COLLABORATIVE("Colaborativo"),
    COMPILATION("Varios artistas")
}

/** Part an artist takes in an album. At most one is [PRIMARY], and none has to be. */
enum class AlbumRole(val label: String) { PRIMARY("Principal"), ARTIST("Artista"), GUEST("Colaborador") }

data class ProfileRef(val artistId: String, val name: String)

data class AlbumCreditRef(val artistId: String, val name: String, val role: AlbumRole)

/** What the user stated about an album. Albums without one keep being read from their files. */
data class AlbumCollaboration(
    val albumId: Long,
    val title: String,
    val type: AlbumType,
    /** Credited artists in the user's order; empty for a compilation. */
    val artists: List<AlbumCreditRef> = emptyList(),
    val project: ProfileRef? = null,
    /** Members of [project]; being one is not a credit on the album or on any song. */
    val members: List<ProfileRef> = emptyList()
) {
    /** The line shown under the album's title. */
    val label: String
        get() = when {
            type == AlbumType.COMPILATION -> VARIOUS_ARTISTS_LABEL
            project != null -> project.name
            else -> artists.filter { it.role != AlbumRole.GUEST }.ifEmpty { artists }
                .sortedBy { it.role != AlbumRole.PRIMARY }
                .joinToString(", ") { it.name }
        }

    /** Everyone who has this album in their discography through this configuration. */
    val creditedIds: Set<String>
        get() = artists.mapTo(linkedSetOf()) { it.artistId }.apply { project?.let { add(it.artistId) } }

    companion object {
        const val VARIOUS_ARTISTS_LABEL = "Varios artistas"
    }
}

/**
 * Names the user declared to be one identity. Every profile and credit keeps its own name; only
 * statistics add them up, under the group's main name.
 */
class AliasMap(
    /** Alias id to the main profile of its group. Never chained. */
    private val mainByAlias: Map<String, ProfileRef> = emptyMap()
) {
    fun main(artistId: String): ProfileRef? = mainByAlias[artistId]
        ?: mainByAlias.values.firstOrNull { it.artistId == artistId }

    fun mainId(artistId: String): String = mainByAlias[artistId]?.artistId ?: artistId

    /** The other ids of [artistId]'s identity. */
    fun others(artistId: String): List<String> {
        val main = mainId(artistId)
        val group = mainByAlias.filterValues { it.artistId == main }.keys + main
        return group.filter { it != artistId }
    }

    fun isLinked(artistId: String): Boolean = others(artistId).isNotEmpty()

    override fun equals(other: Any?): Boolean = other is AliasMap && other.mainByAlias == mainByAlias
    override fun hashCode(): Int = mainByAlias.hashCode()

    companion object {
        val EMPTY = AliasMap()
    }
}

/** Everything the user stated about albums, projects and identities, loaded in one piece. */
data class Collaboration(
    /** By album title, which is how the library groups songs. */
    val albums: Map<String, AlbumCollaboration> = emptyMap(),
    /** Project id to its members. */
    val members: Map<String, List<ProfileRef>> = emptyMap(),
    val aliases: AliasMap = AliasMap.EMPTY
) {
    /** Titles of the albums that list [artistId] as credited artist or project. */
    fun albumsCrediting(artistId: String): Set<String> =
        albums.values.filter { artistId in it.creditedIds }.mapTo(linkedSetOf()) { it.title }

    /** Titles of the albums released by the project [artistId]. */
    fun projectAlbums(artistId: String): Set<String> =
        albums.values.filter { it.project?.artistId == artistId }.mapTo(linkedSetOf()) { it.title }

    /** Ids of the projects [artistId] is a member of. */
    fun projectsOf(artistId: String): List<String> =
        members.filterValues { list -> list.any { it.artistId == artistId } }.keys.toList()

    companion object {
        val EMPTY = Collaboration()
    }
}

data class AlbumCreditDraft(val name: String, val role: AlbumRole = AlbumRole.ARTIST)

data class ProjectDraft(
    val name: String,
    val memberNames: List<String> = emptyList(),
    val description: String = "",
    val formedDate: String = ""
)

data class AlbumDraft(
    val title: String,
    val type: AlbumType,
    val credits: List<AlbumCreditDraft> = emptyList(),
    /** Only of a collaborative album with a project of its own. */
    val project: ProjectDraft? = null
)

/** Why [draft] can't be saved, or null. */
fun albumDraftError(draft: AlbumDraft, collaboration: Collaboration): String? {
    if (draft.type != AlbumType.COLLABORATIVE) return null
    val project = draft.project
    val credited = draft.credits.map { artistIdentity(it.name) }.filter(String::isNotEmpty).distinct()
    if (project == null) {
        return if (credited.size < 2) "Un álbum colaborativo necesita al menos dos artistas o un proyecto" else null
    }
    return projectDraftError(project, collaboration)
}

fun projectDraftError(project: ProjectDraft, collaboration: Collaboration): String? {
    val id = artistIdentity(project.name)
    if (id.isEmpty()) return "Escribe el nombre del proyecto"
    if (collaboration.aliases.isLinked(id)) return "«${project.name}» es un alias de otro nombre; desvincúlalo antes"
    if (collaboration.projectsOf(id).isNotEmpty()) return "«${project.name}» es integrante de un proyecto; no puede serlo también"
    project.memberNames.forEach { name ->
        val member = artistIdentity(name)
        if (member == id) return "Un proyecto no puede ser integrante de sí mismo"
        if (member in collaboration.members) return "«$name» es un proyecto; agrega a sus integrantes"
    }
    return null
}

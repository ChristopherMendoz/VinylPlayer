package com.chrismdz.vinylplayer.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

@Entity(
    tableName = "albums",
    indices = [Index(value = ["title"], unique = true), Index(value = ["projectId"])],
    foreignKeys = [
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["artistId"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.SET_NULL
        )
    ]
)
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val albumId: Long = 0,
    val title: String,
    val type: String,
    val projectId: String? = null
)

@Entity(
    tableName = "album_artists",
    primaryKeys = ["albumId", "artistId"],
    indices = [Index(value = ["artistId"])],
    foreignKeys = [
        ForeignKey(entity = AlbumEntity::class, parentColumns = ["albumId"], childColumns = ["albumId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["artistId"], childColumns = ["artistId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class AlbumArtistEntity(
    val albumId: Long,
    val artistId: String,
    val position: Int,
    val role: String
)

@Entity(
    tableName = "project_members",
    primaryKeys = ["projectId", "memberId"],
    indices = [Index(value = ["memberId"])],
    foreignKeys = [
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["artistId"], childColumns = ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["artistId"], childColumns = ["memberId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class ProjectMemberEntity(
    val projectId: String,
    val memberId: String,
    val position: Int
)

/** [aliasId] is another name of [mainId]. */
@Entity(
    tableName = "artist_aliases",
    indices = [Index(value = ["mainId"])],
    foreignKeys = [
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["artistId"], childColumns = ["aliasId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["artistId"], childColumns = ["mainId"], onDelete = ForeignKey.CASCADE)
    ]
)
data class ArtistAliasEntity(
    @PrimaryKey val aliasId: String,
    val mainId: String
)

data class AlbumRow(val albumId: Long, val title: String, val type: String, val projectId: String?, val projectName: String?)

data class AlbumArtistRow(val albumId: Long, val artistId: String, val name: String, val role: String)

data class ProjectMemberRow(val projectId: String, val memberId: String, val name: String)

data class AliasRow(val aliasId: String, val mainId: String, val mainName: String)

/** Profiles that no song, album, project or alias needs, and the user didn't create or edit. */
internal const val UNUSED_PROFILES_QUERY = """DELETE FROM artists WHERE kind = 'ARTIST' AND curated = 0
    AND artistId NOT IN (SELECT artistId FROM artist_track_credits)
    AND artistId NOT IN (SELECT artistId FROM album_artists)
    AND artistId NOT IN (SELECT memberId FROM project_members)
    AND artistId NOT IN (SELECT aliasId FROM artist_aliases)
    AND artistId NOT IN (SELECT mainId FROM artist_aliases)"""

private const val ALBUMS_QUERY = """SELECT albums.albumId AS albumId, albums.title AS title, albums.type AS type,
    albums.projectId AS projectId, artists.name AS projectName
    FROM albums LEFT JOIN artists ON artists.artistId = albums.projectId"""
private const val ALBUM_ARTISTS_QUERY = """SELECT album_artists.albumId AS albumId, album_artists.artistId AS artistId,
    artists.name AS name, album_artists.role AS role
    FROM album_artists INNER JOIN artists ON artists.artistId = album_artists.artistId
    ORDER BY album_artists.albumId, album_artists.position"""
private const val MEMBERS_QUERY = """SELECT project_members.projectId AS projectId, project_members.memberId AS memberId,
    artists.name AS name
    FROM project_members INNER JOIN artists ON artists.artistId = project_members.memberId
    ORDER BY project_members.projectId, project_members.position"""
private const val ALIASES_QUERY = """SELECT artist_aliases.aliasId AS aliasId, artist_aliases.mainId AS mainId,
    artists.name AS mainName
    FROM artist_aliases INNER JOIN artists ON artists.artistId = artist_aliases.mainId"""

/** Relations between the profiles of [ArtistDao] and albums. Never touches songs or files. */
@Dao
interface CollaborationDao {
    @Query(ALBUMS_QUERY) fun observeAlbums(): Flow<List<AlbumRow>>
    @Query(ALBUM_ARTISTS_QUERY) fun observeAlbumArtists(): Flow<List<AlbumArtistRow>>
    @Query(MEMBERS_QUERY) fun observeMembers(): Flow<List<ProjectMemberRow>>
    @Query(ALIASES_QUERY) fun observeAliases(): Flow<List<AliasRow>>

    @Query(ALBUMS_QUERY) suspend fun albums(): List<AlbumRow>
    @Query(ALBUM_ARTISTS_QUERY) suspend fun albumArtists(): List<AlbumArtistRow>
    @Query(MEMBERS_QUERY) suspend fun members(): List<ProjectMemberRow>
    @Query(ALIASES_QUERY) suspend fun aliases(): List<AliasRow>

    @Query("SELECT * FROM albums WHERE title = :title LIMIT 1")
    suspend fun findAlbum(title: String): AlbumEntity?

    @Insert suspend fun insertAlbum(album: AlbumEntity): Long

    @Query("UPDATE albums SET type = :type, projectId = :projectId WHERE albumId = :albumId")
    suspend fun updateAlbum(albumId: Long, type: String, projectId: String?)

    @Query("UPDATE albums SET title = :newTitle WHERE title = :oldTitle")
    suspend fun renameAlbum(oldTitle: String, newTitle: String)

    @Query("DELETE FROM albums WHERE title = :title")
    suspend fun deleteAlbum(title: String)

    @Query("DELETE FROM album_artists WHERE albumId = :albumId")
    suspend fun deleteAlbumArtists(albumId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbumArtists(artists: List<AlbumArtistEntity>)

    @Query("UPDATE albums SET projectId = NULL WHERE projectId = :projectId")
    suspend fun detachProject(projectId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfiles(artists: List<ArtistEntity>)

    @Query("UPDATE artists SET kind = :kind, description = :description, formedDate = :formedDate, curated = 1 WHERE artistId = :artistId")
    suspend fun updateProfile(artistId: String, kind: String, description: String?, formedDate: String?)

    @Query("DELETE FROM project_members WHERE projectId = :projectId")
    suspend fun deleteMembers(projectId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMembers(members: List<ProjectMemberEntity>)

    @Query("SELECT mainId FROM artist_aliases WHERE aliasId = :artistId")
    suspend fun mainOf(artistId: String): String?

    @Query("SELECT aliasId FROM artist_aliases WHERE mainId = :artistId ORDER BY aliasId")
    suspend fun aliasesOf(artistId: String): List<String>

    @Query("UPDATE artist_aliases SET mainId = :newMainId WHERE mainId = :oldMainId")
    suspend fun moveAliases(oldMainId: String, newMainId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAlias(alias: ArtistAliasEntity)

    @Query("DELETE FROM artist_aliases WHERE aliasId = :artistId")
    suspend fun deleteAlias(artistId: String)

    @Query(UNUSED_PROFILES_QUERY)
    suspend fun deleteUnusedProfiles()

    /** Replaces what is stated about one album. Choosing [AlbumType.SOLO] goes back to the files. */
    @Transaction
    suspend fun saveAlbum(draft: AlbumDraft) {
        if (draft.type == AlbumType.SOLO) {
            deleteAlbum(draft.title)
            deleteUnusedProfiles()
            return
        }
        val collaborative = draft.type == AlbumType.COLLABORATIVE
        val projectId = draft.project?.takeIf { collaborative }?.let { saveProject(it) }
        val albumId = findAlbum(draft.title)?.albumId
            ?.also { updateAlbum(it, draft.type.name, projectId) }
            ?: insertAlbum(AlbumEntity(title = draft.title, type = draft.type.name, projectId = projectId))
        deleteAlbumArtists(albumId)
        if (collaborative) {
            val credits = draft.credits
                .map { artistIdentity(it.name) to it }
                .filter { it.first.isNotEmpty() }
                .distinctBy { it.first }
            insertProfiles(credits.map { (id, credit) -> ArtistEntity(id, credit.name.trim()) })
            insertAlbumArtists(credits.mapIndexed { position, (id, credit) ->
                AlbumArtistEntity(albumId, id, position, credit.role.name)
            })
        }
        deleteUnusedProfiles()
    }

    /** Creates or updates a project and its members; returns its id. */
    @Transaction
    suspend fun saveProject(project: ProjectDraft): String {
        val projectId = artistIdentity(project.name)
        val members = project.memberNames
            .map { artistIdentity(it) to it.trim() }
            .filter { it.first.isNotEmpty() && it.first != projectId }
            .distinctBy { it.first }
        insertProfiles(listOf(ArtistEntity(projectId, project.name.trim())) + members.map { ArtistEntity(it.first, it.second, curated = true) })
        updateProfile(
            projectId, ArtistKind.PROJECT.name,
            project.description.trim().ifEmpty { null }, project.formedDate.trim().ifEmpty { null }
        )
        deleteMembers(projectId)
        insertMembers(members.mapIndexed { position, member -> ProjectMemberEntity(projectId, member.first, position) })
        return projectId
    }

    /** Back to an ordinary name: members keep their profiles and albums stay, without project. */
    @Transaction
    suspend fun deleteProject(projectId: String) {
        deleteMembers(projectId)
        detachProject(projectId)
        updateProfile(projectId, ArtistKind.ARTIST.name, null, null)
        forgetProfile(projectId)
    }

    @Query("UPDATE artists SET curated = 0 WHERE artistId = :artistId")
    suspend fun releaseProfile(artistId: String)

    /** Removes a profile the user made, if nothing refers to it any more. */
    @Transaction
    suspend fun forgetProfile(artistId: String) {
        releaseProfile(artistId)
        deleteUnusedProfiles()
    }

    /** Joins both identities under the main name of [intoId]'s. */
    @Transaction
    suspend fun linkAlias(artistId: String, intoId: String) {
        val target = mainOf(intoId) ?: intoId
        val source = mainOf(artistId) ?: artistId
        if (source == target) return
        moveAliases(source, target)
        saveAlias(ArtistAliasEntity(source, target))
    }

    /** Takes [artistId] out of its identity; the other names stay together. */
    @Transaction
    suspend fun unlinkAlias(artistId: String) {
        if (mainOf(artistId) != null) {
            deleteAlias(artistId)
            return
        }
        val heir = aliasesOf(artistId).firstOrNull() ?: return
        deleteAlias(heir)
        moveAliases(artistId, heir)
    }

    @Transaction
    suspend fun makeMainAlias(artistId: String) {
        val main = mainOf(artistId) ?: return
        deleteAlias(artistId)
        moveAliases(main, artistId)
        saveAlias(ArtistAliasEntity(main, artistId))
    }
}

fun buildCollaboration(
    albums: List<AlbumRow>,
    albumArtists: List<AlbumArtistRow>,
    members: List<ProjectMemberRow>,
    aliases: List<AliasRow>
): Collaboration {
    val artistsByAlbum = albumArtists.groupBy { it.albumId }
    val membersByProject = members.groupBy({ it.projectId }) { ProfileRef(it.memberId, it.name) }
    return Collaboration(
        albums = albums.associate { row ->
            row.title to AlbumCollaboration(
                albumId = row.albumId,
                title = row.title,
                type = AlbumType.entries.firstOrNull { it.name == row.type } ?: AlbumType.COLLABORATIVE,
                artists = artistsByAlbum[row.albumId].orEmpty().map { artist ->
                    AlbumCreditRef(
                        artist.artistId, artist.name,
                        AlbumRole.entries.firstOrNull { it.name == artist.role } ?: AlbumRole.ARTIST
                    )
                },
                project = row.projectId?.let { id -> ProfileRef(id, row.projectName ?: id) },
                members = row.projectId?.let { membersByProject[it] }.orEmpty()
            )
        },
        members = membersByProject,
        aliases = AliasMap(aliases.associate { it.aliasId to ProfileRef(it.mainId, it.mainName) })
    )
}

fun CollaborationDao.observeCollaboration(): Flow<Collaboration> =
    combine(observeAlbums(), observeAlbumArtists(), observeMembers(), observeAliases()) { albums, artists, members, aliases ->
        buildCollaboration(albums, artists, members, aliases)
    }

suspend fun CollaborationDao.collaboration(): Collaboration =
    buildCollaboration(albums(), albumArtists(), members(), aliases())

/** Adds albums, projects and aliases. Existing rows keep their values; songs are not touched. */
internal fun createCollaborationTables(database: SupportSQLiteDatabase) {
    // Must match what Room generates for the entities above, or opening the database fails.
    database.execSQL("ALTER TABLE artists ADD COLUMN kind TEXT NOT NULL DEFAULT 'ARTIST'")
    database.execSQL("ALTER TABLE artists ADD COLUMN description TEXT")
    database.execSQL("ALTER TABLE artists ADD COLUMN formedDate TEXT")
    database.execSQL("ALTER TABLE artists ADD COLUMN curated INTEGER NOT NULL DEFAULT 0")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `albums` (`albumId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`title` TEXT NOT NULL, `type` TEXT NOT NULL, `projectId` TEXT, " +
            "FOREIGN KEY(`projectId`) REFERENCES `artists`(`artistId`) ON UPDATE NO ACTION ON DELETE SET NULL )"
    )
    database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_albums_title` ON `albums` (`title`)")
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_projectId` ON `albums` (`projectId`)")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `album_artists` (`albumId` INTEGER NOT NULL, `artistId` TEXT NOT NULL, " +
            "`position` INTEGER NOT NULL, `role` TEXT NOT NULL, PRIMARY KEY(`albumId`, `artistId`), " +
            "FOREIGN KEY(`albumId`) REFERENCES `albums`(`albumId`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
            "FOREIGN KEY(`artistId`) REFERENCES `artists`(`artistId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_album_artists_artistId` ON `album_artists` (`artistId`)")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `project_members` (`projectId` TEXT NOT NULL, `memberId` TEXT NOT NULL, " +
            "`position` INTEGER NOT NULL, PRIMARY KEY(`projectId`, `memberId`), " +
            "FOREIGN KEY(`projectId`) REFERENCES `artists`(`artistId`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
            "FOREIGN KEY(`memberId`) REFERENCES `artists`(`artistId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_project_members_memberId` ON `project_members` (`memberId`)")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `artist_aliases` (`aliasId` TEXT NOT NULL, `mainId` TEXT NOT NULL, " +
            "PRIMARY KEY(`aliasId`), " +
            "FOREIGN KEY(`aliasId`) REFERENCES `artists`(`artistId`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
            "FOREIGN KEY(`mainId`) REFERENCES `artists`(`artistId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_artist_aliases_mainId` ON `artist_aliases` (`mainId`)")
}

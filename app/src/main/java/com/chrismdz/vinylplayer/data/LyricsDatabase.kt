package com.chrismdz.vinylplayer.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.chrismdz.vinylplayer.listening.data.ListeningDailyEntity
import com.chrismdz.vinylplayer.listening.data.ListeningDao
import com.chrismdz.vinylplayer.listening.data.ListeningReleaseEntity
import com.chrismdz.vinylplayer.listening.data.ListeningSessionEntity
import com.chrismdz.vinylplayer.listening.data.ListeningTrackArtistEntity
import com.chrismdz.vinylplayer.listening.data.ListeningTrackEntity
import com.chrismdz.vinylplayer.listening.data.createListeningTables
import com.chrismdz.vinylplayer.listening.data.createReleaseInfoTable
import com.chrismdz.vinylplayer.wrapped.data.WrappedSnapshotDao
import com.chrismdz.vinylplayer.wrapped.data.WrappedSnapshotEntity
import com.chrismdz.vinylplayer.wrapped.data.createWrappedSnapshotTable
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "lyrics",
    indices = [Index(value = ["songId"], unique = true)]
)
data class LyricsEntity(
    @PrimaryKey val songId: String,
    val lyrics: String?,
    val syncedLyrics: String?,
    val translatedLyrics: String? = null,
    val translatedSyncedLyrics: String? = null,
    val translationLanguage: String? = null,
    val source: String?,
    val fetchedAt: Long
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE songId = :songId LIMIT 1")
    suspend fun find(songId: String): LyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(lyrics: LyricsEntity)

    /**
     * Ids of cached songs whose plain or synced lyrics are non-empty (same rule as `Lyrics.found`).
     * Room re-emits whenever the lyrics table changes, so new or removed lyrics show up on their own.
     */
    @Query(
        "SELECT songId FROM lyrics WHERE (lyrics IS NOT NULL AND TRIM(lyrics) != '') " +
            "OR (syncedLyrics IS NOT NULL AND TRIM(syncedLyrics) != '')"
    )
    fun observeSongIdsWithLyrics(): Flow<List<String>>
}

@Database(
    entities = [
        LyricsEntity::class,
        ArtistEntity::class,
        ArtistTrackCreditEntity::class,
        ListeningTrackEntity::class,
        ListeningTrackArtistEntity::class,
        ListeningSessionEntity::class,
        ListeningDailyEntity::class,
        ListeningReleaseEntity::class,
        WrappedSnapshotEntity::class,
        AlbumEntity::class,
        AlbumArtistEntity::class,
        ProjectMemberEntity::class,
        ArtistAliasEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class VinylDatabase : RoomDatabase() {
    abstract fun lyricsDao(): LyricsDao
    abstract fun artistDao(): ArtistDao
    abstract fun collaborationDao(): CollaborationDao
    abstract fun listeningDao(): ListeningDao
    abstract fun wrappedSnapshotDao(): WrappedSnapshotDao

    companion object {
        @Volatile private var instance: VinylDatabase? = null

        fun get(context: Context): VinylDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                VinylDatabase::class.java,
                "vinylplayer.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).build().also { instance = it }
        }

        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE lyrics ADD COLUMN translatedLyrics TEXT")
                database.execSQL("ALTER TABLE lyrics ADD COLUMN translatedSyncedLyrics TEXT")
            }
        }

        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE lyrics ADD COLUMN translationLanguage TEXT")
            }
        }

        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS artists (artistId TEXT NOT NULL, name TEXT NOT NULL, imageUrl TEXT, imageCheckedAt INTEGER, PRIMARY KEY(artistId))"
                )
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS artist_track_credits (artistId TEXT NOT NULL, songId TEXT NOT NULL, position INTEGER NOT NULL, role TEXT NOT NULL, PRIMARY KEY(artistId, songId), FOREIGN KEY(artistId) REFERENCES artists(artistId) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_artist_track_credits_songId ON artist_track_credits(songId)"
                )
            }
        }

        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) = createListeningTables(database)
        }

        private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) = createReleaseInfoTable(database)
        }

        private val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) = createWrappedSnapshotTable(database)
        }

        private val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) = createCollaborationTables(database)
        }

        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE artists ADD COLUMN imageStatus TEXT NOT NULL DEFAULT 'NOT_DOWNLOADED'")
                database.execSQL("ALTER TABLE artists ADD COLUMN imageSource TEXT")
                database.execSQL("ALTER TABLE artists ADD COLUMN imageLicense TEXT")
                database.execSQL("ALTER TABLE artists ADD COLUMN imageAttribution TEXT")
                database.execSQL("ALTER TABLE artists ADD COLUMN imagePageUrl TEXT")
                database.execSQL("ALTER TABLE artists ADD COLUMN imageRetryAfter INTEGER")
                database.execSQL("ALTER TABLE artists ADD COLUMN imageError TEXT")
                database.execSQL("""UPDATE artists SET imageSource = 'TheAudioDB',
                    imageAttribution = 'TheAudioDB', imagePageUrl = 'https://www.theaudiodb.com/'
                    WHERE imageUrl IS NOT NULL""")
            }
        }
    }
}

package com.chrismdz.vinylplayer.listening.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase

/** A song as it was listened to. Kept even if the file is later deleted from the device. */
@Entity(
    tableName = "listening_tracks",
    indices = [Index(value = ["songUri"]), Index(value = ["fingerprint"])]
)
data class ListeningTrackEntity(
    @PrimaryKey(autoGenerate = true) val trackId: Long = 0,
    val songUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String?,
    val albumKey: String?,
    val durationMs: Long,
    val fingerprint: String,
    val firstSeenAt: Long,
    val updatedAt: Long
)

/** The history's own copy of the credits: the library catalog is rebuilt on every scan. */
@Entity(
    tableName = "listening_track_artists",
    primaryKeys = ["trackId", "artistKey"],
    indices = [Index(value = ["artistKey"])],
    foreignKeys = [
        ForeignKey(
            entity = ListeningTrackEntity::class,
            parentColumns = ["trackId"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ListeningTrackArtistEntity(
    val trackId: Long,
    val artistKey: String,
    val name: String,
    val position: Int
)

@Entity(
    tableName = "listening_sessions",
    indices = [Index(value = ["trackId"]), Index(value = ["startDay", "startedAt"])],
    foreignKeys = [
        ForeignKey(
            entity = ListeningTrackEntity::class,
            parentColumns = ["trackId"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ListeningSessionEntity(
    @PrimaryKey val sessionId: String,
    val trackId: Long,
    val startedAt: Long,
    val lastActiveAt: Long,
    /** Local date of [startedAt] as an epoch day. */
    val startDay: Long,
    val listenedMs: Long,
    val contentMs: Long,
    val startPositionMs: Long,
    val endPositionMs: Long,
    val pauseCount: Int,
    val seekCount: Int,
    val countedPlay: Boolean,
    /** [com.chrismdz.vinylplayer.listening.domain.EndReason] name; null while open. */
    val endReason: String?
)

/** Listening per song and local day: what every statistic is computed from. */
@Entity(
    tableName = "listening_daily_stats",
    primaryKeys = ["epochDay", "trackId"],
    indices = [Index(value = ["year", "month"]), Index(value = ["trackId"])],
    foreignKeys = [
        ForeignKey(
            entity = ListeningTrackEntity::class,
            parentColumns = ["trackId"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ListeningDailyEntity(
    val epochDay: Long,
    val trackId: Long,
    val year: Int,
    val month: Int,
    val listenedMs: Long,
    val playCount: Int
)

/**
 * Release tags of a listened song's file, read when Vinyl Wrapped is opened. A cache next to the
 * history: it can be rebuilt from the files and never changes what was recorded.
 */
@Entity(
    tableName = "listening_release_info",
    foreignKeys = [
        ForeignKey(
            entity = ListeningTrackEntity::class,
            parentColumns = ["trackId"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ListeningReleaseEntity(
    @PrimaryKey val trackId: Long,
    val trackNumber: Int?,
    val discNumber: Int?,
    val trackTotal: Int?,
    val discTotal: Int?,
    val releaseId: String?,
    val releaseType: String?,
    val compilation: Boolean,
    /** Modification time of the file that was read; a different one means reading it again. */
    val fileModified: Long
)

data class DayTotal(val epochDay: Long, val totalMs: Long)

data class TrackDay(val trackId: Long, val epochDay: Long)

data class TrackDayStart(val trackId: Long, val epochDay: Long, val startedAt: Long)

data class MonthTrackTotal(val month: Int, val trackId: Long, val listenedMs: Long, val playCount: Int)

@Dao
interface ListeningDao {
    // --- Writing -----------------------------------------------------------------------------------

    @Query("SELECT * FROM listening_tracks WHERE songUri = :uri ORDER BY updatedAt DESC")
    suspend fun findTracksByUri(uri: String): List<ListeningTrackEntity>

    @Query("SELECT * FROM listening_tracks WHERE fingerprint = :fingerprint ORDER BY updatedAt DESC LIMIT 1")
    suspend fun findTrackByFingerprint(fingerprint: String): ListeningTrackEntity?

    @Insert
    suspend fun insertTrack(track: ListeningTrackEntity): Long

    @Update
    suspend fun updateTrack(track: ListeningTrackEntity)

    @Query("DELETE FROM listening_track_artists WHERE trackId = :trackId")
    suspend fun deleteTrackArtists(trackId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrackArtists(artists: List<ListeningTrackArtistEntity>)

    @Query("SELECT * FROM listening_sessions WHERE sessionId = :sessionId")
    suspend fun findSession(sessionId: String): ListeningSessionEntity?

    /** Latest session of a song that was cut off and may be the one now being restored. */
    @Query(
        """SELECT * FROM listening_sessions WHERE trackId = :trackId AND lastActiveAt >= :since
            AND endReason IN ('INTERRUPTED', 'SERVICE_DESTROYED', 'ERROR')
            AND endPositionMs BETWEEN :minPosition AND :maxPosition
            ORDER BY lastActiveAt DESC LIMIT 1"""
    )
    suspend fun findResumableSession(trackId: Long, since: Long, minPosition: Long, maxPosition: Long): ListeningSessionEntity?

    @Insert
    suspend fun insertSession(session: ListeningSessionEntity)

    @Update
    suspend fun updateSession(session: ListeningSessionEntity)

    @Query("UPDATE listening_sessions SET endReason = 'INTERRUPTED' WHERE endReason IS NULL")
    suspend fun closeOpenSessions()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDaily(row: ListeningDailyEntity)

    @Query(
        """UPDATE listening_daily_stats SET listenedMs = listenedMs + :listenedMs, playCount = playCount + :plays
            WHERE epochDay = :epochDay AND trackId = :trackId"""
    )
    suspend fun addToDaily(epochDay: Long, trackId: Long, listenedMs: Long, plays: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveReleaseInfo(info: ListeningReleaseEntity)

    // --- Reading -----------------------------------------------------------------------------------
    // Periods are local days, `[fromDay, untilDay)`.

    @Query(
        """SELECT * FROM listening_release_info WHERE trackId IN
            (SELECT trackId FROM listening_daily_stats WHERE epochDay >= :fromDay AND epochDay < :untilDay)"""
    )
    suspend fun releaseInfoBetween(fromDay: Long, untilDay: Long): List<ListeningReleaseEntity>

    /** Every day with listening. */
    @Query("SELECT DISTINCT epochDay FROM listening_daily_stats WHERE listenedMs > 0")
    suspend fun recordedDays(): List<Long>

    @Query(
        """SELECT month AS month, trackId AS trackId, SUM(listenedMs) AS listenedMs, SUM(playCount) AS playCount
            FROM listening_daily_stats WHERE epochDay >= :fromDay AND epochDay < :untilDay GROUP BY month, trackId"""
    )
    suspend fun monthTotals(fromDay: Long, untilDay: Long): List<MonthTrackTotal>

    /** Which days of the period each song was heard on. */
    @Query("SELECT trackId AS trackId, epochDay AS epochDay FROM listening_daily_stats WHERE epochDay >= :fromDay AND epochDay < :untilDay AND listenedMs > 0")
    suspend fun listeningDays(fromDay: Long, untilDay: Long): List<TrackDay>

    /** The first session of each song on each day of the period. */
    @Query(
        """SELECT trackId AS trackId, startDay AS epochDay, MIN(startedAt) AS startedAt FROM listening_sessions
            WHERE startDay >= :fromDay AND startDay < :untilDay GROUP BY trackId, startDay"""
    )
    suspend fun sessionStarts(fromDay: Long, untilDay: Long): List<TrackDayStart>

    @Query("SELECT epochDay AS epochDay, SUM(listenedMs) AS totalMs FROM listening_daily_stats WHERE epochDay >= :fromDay AND epochDay < :untilDay GROUP BY epochDay")
    suspend fun dayTotals(fromDay: Long, untilDay: Long): List<DayTotal>

    @Query(
        """SELECT * FROM listening_tracks WHERE trackId IN
            (SELECT trackId FROM listening_daily_stats WHERE epochDay >= :fromDay AND epochDay < :untilDay)"""
    )
    suspend fun tracksBetween(fromDay: Long, untilDay: Long): List<ListeningTrackEntity>

    @Query(
        """SELECT * FROM listening_track_artists WHERE trackId IN
            (SELECT trackId FROM listening_daily_stats WHERE epochDay >= :fromDay AND epochDay < :untilDay) ORDER BY trackId, position"""
    )
    suspend fun artistsBetween(fromDay: Long, untilDay: Long): List<ListeningTrackArtistEntity>

    @Query(
        """SELECT * FROM listening_sessions WHERE startDay >= :fromDay AND startDay < :untilDay
            ORDER BY startDay, startedAt LIMIT 1"""
    )
    suspend fun firstSession(fromDay: Long, untilDay: Long): ListeningSessionEntity?

    @Query("SELECT * FROM listening_tracks WHERE trackId = :trackId")
    suspend fun findTrack(trackId: Long): ListeningTrackEntity?

    @Query("SELECT * FROM listening_track_artists WHERE trackId = :trackId ORDER BY position")
    suspend fun artistsOfTrack(trackId: Long): List<ListeningTrackArtistEntity>

    @Query("SELECT MIN(epochDay) FROM listening_daily_stats")
    suspend fun firstRecordedDay(): Long?

    @Query("SELECT COALESCE(SUM(listenedMs), 0) FROM listening_daily_stats WHERE epochDay BETWEEN :fromDay AND :toDay")
    suspend fun listenedBetween(fromDay: Long, toDay: Long): Long
}

/** Adds the listening history. Purely additive: no existing table is read or changed. */
internal fun createListeningTables(database: SupportSQLiteDatabase) {
    // Must match what Room generates for the entities above, or opening the database fails.
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `listening_tracks` (`trackId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`songUri` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT NOT NULL, " +
            "`albumArtist` TEXT, `albumKey` TEXT, `durationMs` INTEGER NOT NULL, `fingerprint` TEXT NOT NULL, " +
            "`firstSeenAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_tracks_songUri` ON `listening_tracks` (`songUri`)")
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_tracks_fingerprint` ON `listening_tracks` (`fingerprint`)")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `listening_track_artists` (`trackId` INTEGER NOT NULL, `artistKey` TEXT NOT NULL, " +
            "`name` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`trackId`, `artistKey`), " +
            "FOREIGN KEY(`trackId`) REFERENCES `listening_tracks`(`trackId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_track_artists_artistKey` ON `listening_track_artists` (`artistKey`)")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `listening_sessions` (`sessionId` TEXT NOT NULL, `trackId` INTEGER NOT NULL, " +
            "`startedAt` INTEGER NOT NULL, `lastActiveAt` INTEGER NOT NULL, `startDay` INTEGER NOT NULL, " +
            "`listenedMs` INTEGER NOT NULL, `contentMs` INTEGER NOT NULL, `startPositionMs` INTEGER NOT NULL, " +
            "`endPositionMs` INTEGER NOT NULL, `pauseCount` INTEGER NOT NULL, `seekCount` INTEGER NOT NULL, " +
            "`countedPlay` INTEGER NOT NULL, `endReason` TEXT, PRIMARY KEY(`sessionId`), " +
            "FOREIGN KEY(`trackId`) REFERENCES `listening_tracks`(`trackId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_trackId` ON `listening_sessions` (`trackId`)")
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_sessions_startDay_startedAt` ON `listening_sessions` (`startDay`, `startedAt`)")
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `listening_daily_stats` (`epochDay` INTEGER NOT NULL, `trackId` INTEGER NOT NULL, " +
            "`year` INTEGER NOT NULL, `month` INTEGER NOT NULL, `listenedMs` INTEGER NOT NULL, " +
            "`playCount` INTEGER NOT NULL, PRIMARY KEY(`epochDay`, `trackId`), " +
            "FOREIGN KEY(`trackId`) REFERENCES `listening_tracks`(`trackId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_daily_stats_year_month` ON `listening_daily_stats` (`year`, `month`)")
    database.execSQL("CREATE INDEX IF NOT EXISTS `index_listening_daily_stats_trackId` ON `listening_daily_stats` (`trackId`)")
}

/** Adds the release tag cache. Purely additive. */
internal fun createReleaseInfoTable(database: SupportSQLiteDatabase) {
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `listening_release_info` (`trackId` INTEGER NOT NULL, `trackNumber` INTEGER, " +
            "`discNumber` INTEGER, `trackTotal` INTEGER, `discTotal` INTEGER, `releaseId` TEXT, `releaseType` TEXT, " +
            "`compilation` INTEGER NOT NULL, `fileModified` INTEGER NOT NULL, PRIMARY KEY(`trackId`), " +
            "FOREIGN KEY(`trackId`) REFERENCES `listening_tracks`(`trackId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
    )
}

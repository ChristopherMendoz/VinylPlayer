package com.chrismdz.vinylplayer.wrapped.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedPeriod
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.domain.WrappedType
import java.time.LocalDate

/**
 * One published summary, weekly or yearly. A row only exists for a finished period, so every row is
 * final. The columns besides [statistics] are what the history list shows without decoding it.
 */
@Entity(tableName = "wrapped_snapshots")
class WrappedSnapshotEntity(
    /** [WrappedPeriod.id]: one summary per type and period. */
    @PrimaryKey val id: String,
    /** [WrappedType] name. */
    val type: String,
    val year: Int,
    val weekNumber: Int?,
    /** Epoch days: the period is `[startDay, endDay)`. */
    val startDay: Long,
    val endDay: Long,
    val publishDay: Long,
    val availableUntilDay: Long,
    val generatedAt: Long,
    val listenedMs: Long,
    val artistKey: String?,
    val artistName: String?,
    val songUri: String?,
    val songTitle: String?,
    val songArtist: String?,
    val songAlbum: String?,
    val songDurationMs: Long,
    val formatVersion: Int,
    /** The whole summary, see [WrappedSnapshotCodec]. */
    val statistics: ByteArray
)

data class WrappedSnapshotHeader(
    val id: String,
    val type: String,
    val year: Int,
    val startDay: Long,
    val endDay: Long,
    val publishDay: Long,
    val listenedMs: Long,
    val artistKey: String?,
    val artistName: String?,
    val songUri: String?,
    val songTitle: String?,
    val songArtist: String?,
    val songAlbum: String?,
    val songDurationMs: Long
)

/** What the history shows of one summary. */
data class WrappedEntry(
    val period: WrappedPeriod,
    val listenedMs: Long,
    val artistKey: String?,
    val artistName: String?,
    /** The top song, with what is needed to find its file and picture. */
    val song: TrackInfo?,
    /** Still counting: not stored yet. */
    val live: Boolean = false
)

internal fun WrappedSummary.toLiveEntry(): WrappedEntry = WrappedEntry(
    period, total.listenedMs, total.artists.firstOrNull()?.artist?.key, total.artists.firstOrNull()?.artist?.name,
    total.songs.firstOrNull()?.track, live = true
)

internal fun WrappedSnapshotHeader.toEntry(): WrappedEntry = WrappedEntry(
    period = if (type == WrappedType.WEEKLY.name) WrappedCalendar.week(LocalDate.ofEpochDay(startDay)) else WrappedCalendar.year(year),
    listenedMs = listenedMs,
    artistKey = artistKey,
    artistName = artistName,
    song = songUri?.let {
        TrackInfo(0, it, songTitle.orEmpty(), songArtist.orEmpty(), songAlbum.orEmpty(), null, null, songDurationMs, emptyList())
    }
)

@Dao
interface WrappedSnapshotDao {
    /** A summary that already exists is never replaced. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(snapshot: WrappedSnapshotEntity)

    @Query(
        """SELECT id, type, year, startDay, endDay, publishDay, listenedMs, artistKey, artistName,
            songUri, songTitle, songArtist, songAlbum, songDurationMs FROM wrapped_snapshots"""
    )
    suspend fun headers(): List<WrappedSnapshotHeader>

    @Query("SELECT * FROM wrapped_snapshots WHERE id = :id")
    suspend fun find(id: String): WrappedSnapshotEntity?

    /** Only for summaries of periods that are still running. */
    @Query("DELETE FROM wrapped_snapshots WHERE id = :id")
    suspend fun delete(id: String)
}

/** Adds the published summaries. Purely additive: no existing table is read or changed. */
internal fun createWrappedSnapshotTable(database: SupportSQLiteDatabase) {
    // Must match what Room generates for the entity above, or opening the database fails.
    database.execSQL(
        "CREATE TABLE IF NOT EXISTS `wrapped_snapshots` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `year` INTEGER NOT NULL, " +
            "`weekNumber` INTEGER, `startDay` INTEGER NOT NULL, `endDay` INTEGER NOT NULL, `publishDay` INTEGER NOT NULL, " +
            "`availableUntilDay` INTEGER NOT NULL, `generatedAt` INTEGER NOT NULL, `listenedMs` INTEGER NOT NULL, " +
            "`artistKey` TEXT, `artistName` TEXT, `songUri` TEXT, `songTitle` TEXT, `songArtist` TEXT, `songAlbum` TEXT, " +
            "`songDurationMs` INTEGER NOT NULL, `formatVersion` INTEGER NOT NULL, `statistics` BLOB NOT NULL, PRIMARY KEY(`id`))"
    )
}

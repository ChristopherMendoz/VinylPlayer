package com.chrismdz.vinylplayer.wrapped.data

import com.chrismdz.vinylplayer.wrapped.domain.ArtistRef
import com.chrismdz.vinylplayer.wrapped.domain.Comparison
import com.chrismdz.vinylplayer.wrapped.domain.DayRecord
import com.chrismdz.vinylplayer.wrapped.domain.FirstListen
import com.chrismdz.vinylplayer.wrapped.domain.MonthStats
import com.chrismdz.vinylplayer.wrapped.domain.PeriodStats
import com.chrismdz.vinylplayer.wrapped.domain.PreviousFigures
import com.chrismdz.vinylplayer.wrapped.domain.RankedAlbum
import com.chrismdz.vinylplayer.wrapped.domain.RankedArtist
import com.chrismdz.vinylplayer.wrapped.domain.RankedSong
import com.chrismdz.vinylplayer.wrapped.domain.ReleaseInfo
import com.chrismdz.vinylplayer.wrapped.domain.TrackInfo
import com.chrismdz.vinylplayer.wrapped.domain.WrappedCalendar
import com.chrismdz.vinylplayer.wrapped.domain.WrappedSummary
import com.chrismdz.vinylplayer.wrapped.domain.WrappedType
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * A summary as compressed JSON. It carries its own copy of every song it mentions, so it reads the
 * same after files are retagged or deleted. Compressed to stay well under the size of a database row.
 */
internal object WrappedSnapshotCodec {
    const val FORMAT_VERSION = 1

    fun encode(summary: WrappedSummary, generatedAt: Long): WrappedSnapshotEntity {
        val period = summary.period
        val artist = summary.total.artists.firstOrNull()
        val song = summary.total.songs.firstOrNull()?.track
        return WrappedSnapshotEntity(
            id = period.id,
            type = period.type.name,
            year = period.year,
            weekNumber = period.week,
            startDay = period.start.toEpochDay(),
            endDay = period.end.toEpochDay(),
            publishDay = period.publishDate.toEpochDay(),
            availableUntilDay = period.availableUntil.toEpochDay(),
            generatedAt = generatedAt,
            listenedMs = summary.total.listenedMs,
            artistKey = artist?.artist?.key,
            artistName = artist?.artist?.name,
            songUri = song?.uri,
            songTitle = song?.title,
            songArtist = song?.artist,
            songAlbum = song?.album,
            songDurationMs = song?.durationMs ?: 0L,
            formatVersion = FORMAT_VERSION,
            statistics = compress(write(summary).toString())
        )
    }

    fun decode(snapshot: WrappedSnapshotEntity): WrappedSummary {
        require(snapshot.formatVersion <= FORMAT_VERSION) { "Resumen de una versión más nueva" }
        val period = if (snapshot.type == WrappedType.WEEKLY.name) {
            WrappedCalendar.week(LocalDate.ofEpochDay(snapshot.startDay))
        } else WrappedCalendar.year(snapshot.year)
        val json = JSONObject(GZIPInputStream(ByteArrayInputStream(snapshot.statistics)).bufferedReader().use { it.readText() })
        val tracks = json.getJSONArray("tracks").objects().map(::readTrack).associateBy { it.trackId }
        val songDays = json.getJSONObject("songDays")
        return WrappedSummary(
            period = period,
            total = readStats(json.getJSONObject("total"), tracks),
            months = json.getJSONArray("months").objects().map { MonthStats(it.getInt("month"), readStats(it.getJSONObject("stats"), tracks)) },
            busiestMonth = json.optionalInt("busiestMonth"),
            firstListen = json.optJSONObject("first")?.let { FirstListen(tracks.getValue(it.getLong("track")), it.getLong("at")) },
            comparison = json.optionalLong("previousMs")?.let(::Comparison),
            recordingSinceDay = json.optionalLong("since"),
            heard = json.getJSONArray("heard").longs().map(tracks::getValue),
            recordDay = json.optJSONObject("record")?.let(::readDay),
            days = json.getJSONArray("days").objects().map(::readDay),
            songDays = songDays.keys().asSequence().associate { it.toLong() to songDays.getJSONArray(it).longs() },
            // Summaries stored before the rules were recorded were ranked by the first ones.
            methodology = json.optionalString("methodology") ?: "v1",
            previous = json.optJSONObject("previous")?.let {
                PreviousFigures(
                    it.getLong("ms"), it.getInt("plays"), it.getInt("distinct"), it.getInt("artists"), it.getInt("days"),
                    it.optionalString("artist"), it.optionalString("song"), it.getBoolean("complete")
                )
            }
        )
    }

    private fun write(summary: WrappedSummary): JSONObject {
        val tracks = LinkedHashMap<Long, TrackInfo>()
        fun ref(track: TrackInfo): Long = track.trackId.also { tracks[it] = track }
        val json = JSONObject()
            .put("total", writeStats(summary.total, ::ref))
            .put("months", array(summary.months) { JSONObject().put("month", it.month).put("stats", writeStats(it.stats, ::ref)) })
            .put("busiestMonth", summary.busiestMonth)
            .put("first", summary.firstListen?.let { JSONObject().put("track", ref(it.track)).put("at", it.startedAtMs) })
            .put("previousMs", summary.comparison?.previousListenedMs)
            .put("since", summary.recordingSinceDay)
            .put("heard", array(summary.heard) { ref(it) })
            .put("record", summary.recordDay?.let(::writeDay))
            .put("days", array(summary.days, ::writeDay))
            .put("songDays", JSONObject().also { map -> summary.songDays.forEach { (id, days) -> map.put(id.toString(), JSONArray(days)) } })
            .put("previous", summary.previous?.let {
                JSONObject().put("ms", it.listenedMs).put("plays", it.plays).put("distinct", it.distinctSongs)
                    .put("artists", it.artistCount).put("days", it.days).put("artist", it.topArtist).put("song", it.topSong)
                    .put("complete", it.complete)
            })
        json.put("methodology", summary.methodology)
        return json.put("tracks", array(tracks.values.toList(), ::writeTrack))
    }

    private fun writeStats(stats: PeriodStats, ref: (TrackInfo) -> Long): JSONObject {
        fun song(it: RankedSong) = JSONObject().put("position", it.position).put("track", ref(it.track)).put("plays", it.plays)
            .put("ms", it.listenedMs).put("share", it.share.toDouble()).put("monthly", JSONArray(it.monthlyMs)).put("firstHeard", it.firstHeardMs)
        return JSONObject()
            .put("ms", stats.listenedMs)
            .put("plays", stats.plays)
            .put("distinct", stats.distinctSongs)
            .put("artistCount", stats.artistCount)
            .put("songs", array(stats.songs, ::song))
            .put("artists", array(stats.artists) {
                JSONObject().put("position", it.position).put("key", it.artist.key).put("name", it.artist.name)
                    .put("credit", it.credit).put("plays", it.plays).put("ms", it.listenedMs).put("share", it.share.toDouble())
                    .put("monthly", JSONArray(it.monthlyMs)).put("top", array(it.topSongs, ::song)).put("tracks", JSONArray(it.trackIds))
            })
            .put("albums", array(stats.albums) {
                JSONObject().put("position", it.position).put("key", it.key).put("name", it.name).put("artist", it.artistLabel)
                    .put("score", it.score).put("distinct", it.distinctTracks).put("total", it.totalTracks).put("plays", it.plays)
                    .put("ms", it.listenedMs).put("share", it.share.toDouble()).put("monthly", JSONArray(it.monthlyMs))
                    .put("tracks", array(it.tracks) { track -> ref(track) })
            })
    }

    private fun readStats(json: JSONObject, tracks: Map<Long, TrackInfo>): PeriodStats {
        fun song(it: JSONObject) = RankedSong(
            it.getInt("position"), tracks.getValue(it.getLong("track")), it.getInt("plays"), it.getLong("ms"),
            it.getDouble("share").toFloat(), it.getJSONArray("monthly").longs(), it.optionalLong("firstHeard")
        )
        return PeriodStats(
            listenedMs = json.getLong("ms"),
            plays = json.getInt("plays"),
            distinctSongs = json.getInt("distinct"),
            songs = json.getJSONArray("songs").objects().map(::song),
            artists = json.getJSONArray("artists").objects().map {
                RankedArtist(
                    it.getInt("position"), ArtistRef(it.getString("key"), it.getString("name")), it.getDouble("credit"),
                    it.getInt("plays"), it.getLong("ms"), it.getDouble("share").toFloat(), it.getJSONArray("monthly").longs(),
                    it.getJSONArray("top").objects().map(::song), it.getJSONArray("tracks").longs()
                )
            },
            albums = json.getJSONArray("albums").objects().map {
                RankedAlbum(
                    it.getInt("position"), it.getString("key"), it.getString("name"), it.getString("artist"),
                    it.getDouble("score"), it.getInt("distinct"), it.optionalInt("total"), it.getInt("plays"), it.getLong("ms"),
                    it.getDouble("share").toFloat(), it.getJSONArray("monthly").longs(),
                    it.getJSONArray("tracks").longs().map(tracks::getValue)
                )
            },
            artistCount = json.getInt("artistCount")
        )
    }

    private fun writeTrack(track: TrackInfo) = JSONObject()
        .put("id", track.trackId).put("uri", track.uri).put("title", track.title).put("artist", track.artist)
        .put("album", track.album).put("albumArtist", track.albumArtist).put("albumKey", track.albumKey).put("ms", track.durationMs)
        .put("artists", array(track.artists) { JSONObject().put("key", it.key).put("name", it.name) })
        .put("release", with(track.release) {
            JSONObject().put("track", trackNumber).put("disc", discNumber).put("trackTotal", trackTotal).put("discTotal", discTotal)
                .put("id", releaseId).put("type", releaseType).put("compilation", compilation)
        })

    private fun readTrack(json: JSONObject): TrackInfo {
        val release = json.getJSONObject("release")
        return TrackInfo(
            json.getLong("id"), json.getString("uri"), json.getString("title"), json.getString("artist"), json.getString("album"),
            json.optionalString("albumArtist"), json.optionalString("albumKey"), json.getLong("ms"),
            json.getJSONArray("artists").objects().map { ArtistRef(it.getString("key"), it.getString("name")) },
            ReleaseInfo(
                release.optionalInt("track"), release.optionalInt("disc"), release.optionalInt("trackTotal"),
                release.optionalInt("discTotal"), release.optionalString("id"), release.optionalString("type"),
                release.getBoolean("compilation")
            )
        )
    }

    private fun writeDay(day: DayRecord) = JSONObject().put("day", day.epochDay).put("ms", day.listenedMs)

    private fun readDay(json: JSONObject) = DayRecord(json.getLong("day"), json.getLong("ms"))

    private fun <T> array(items: List<T>, map: (T) -> Any): JSONArray = JSONArray().also { array -> items.forEach { array.put(map(it)) } }

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

    private fun JSONArray.longs(): List<Long> = List(length()) { getLong(it) }

    // Absent keys are how nulls are stored: JSONObject.put drops them.
    private fun JSONObject.optionalInt(key: String): Int? = if (has(key)) getInt(key) else null

    private fun JSONObject.optionalLong(key: String): Long? = if (has(key)) getLong(key) else null

    private fun JSONObject.optionalString(key: String): String? = if (has(key)) getString(key) else null

    private fun compress(text: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).bufferedWriter().use { it.write(text) }
        return bytes.toByteArray()
    }
}

package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kriteria antrean campuran v0.9.0 (rancangan user+Pablo+roxmax).
 * Ranker murni: semua test jalan di JVM tanpa Android/player.
 */
class QueueRankerTest {

open class QueueTestBase {
    internal val now = 1_700_000_000_000L
    internal var seq = 0

    internal fun item(
        title: String,
        uploader: String,
        id: String = "vid%08d".format(seq++)
    ) = VideoItem(
        url = "https://www.youtube.com/watch?v=$id",
        title = title,
        uploader = uploader,
        durationSec = 300,
        viewCount = 1000,
        thumbnail = null
    )

    internal fun record(id: String, title: String, uploader: String) =
        WatchRecord(
            videoId = id,
            url = "https://www.youtube.com/watch?v=$id",
            title = title,
            uploader = uploader,
            thumbnail = null,
            durationSec = 300,
            lastPositionMs = 0,
            totalWatchedSec = 280,
            playCount = 1,
            completedCount = 1,
            skipCount = 0,
            lastWatchedAt = now,
            updatedAt = now,
            dirty = true
        )

    internal fun coldProfile() =
        buildTasteProfile(emptyList(), emptyList(), now)

    internal fun slankProfile() = buildTasteProfile(
        listOf(
            record("aaaaaaaaaaa", "Slank - Terlalu Manis", "Slank"),
            record("bbbbbbbbbbb", "Slank - Ku Tak Bisa", "Slank")
        ),
        emptyList(), now
    )

    internal fun diverseOthers(count: Int): List<VideoItem> {
        val titles = listOf(
            "Slank - Terlalu Manis Lirik" to "Slank",
            "Iwan Fals - Bento Lirik" to "Iwan Fals",
            "Dewa 19 - Kangen Lirik" to "Dewa 19",
            "Padi - Kasih Tak Sampai" to "Padi",
            "Sheila On 7 - Dan Lirik" to "Sheila On 7",
            "Peterpan - Ada Apa Denganmu" to "Peterpan",
            "Ungu - Demi Waktu Lirik" to "Ungu",
            "ST12 - Puspa Lirik" to "ST12",
            "Wali - Cari Jodoh Lirik" to "Wali",
            "Armada - Mau Dibawa Kemana" to "Armada",
            "Hijau Daun - Suara Ku Berharap" to "Hijau Daun",
            "Vierra - Dengarkan Curhatku" to "Vierra",
            "Kangen Band - Yolanda" to "Kangen Band",
            "Radja - Jujur Lirik" to "Radja",
            "Samsons - Kenangan Terindah" to "Samsons",
            "Geisha - Lumpuhkan Ingatanku" to "Geisha",
            "Lyla - Magic Lirik" to "Lyla",
            "Drive - Bersama Bintang" to "Drive"
        )
        return titles.take(count).map { (title, channel) ->
            item(title, channel)
        }
    }

    // Kriteria roxmax 1: contoh nyata SAMPAI MENUTUP MATA.
}
}

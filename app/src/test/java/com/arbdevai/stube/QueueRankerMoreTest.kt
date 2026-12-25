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

class QueueRankerMoreTest : QueueTestBase() {
    // Sebaliknya: konteks DJ tidak diseret personal non-DJ.
    @Test
    fun konteksDjTidakDisheretPersonalNonDj() {
        val current = item(
            "DJ SAMPAI MENUTUP MATA - ACHA SEPTRIASA FUNKOT VIRAL",
            "Channel DJ Awal"
        )
        val relatedDj = listOf(
            item("DJ FUNKOT LAGU GALAU VIRAL TIKTOK", "Channel DJ Satu"),
            item("DJ BREAKBEAT FULL BASS TERBARU", "Channel DJ Dua"),
            item("FUNKOT JEDAG JEDUG HOREG", "Channel DJ Tiga"),
            item("DJ REMIX LAGU BARAT SLOW BASS", "Channel DJ Empat"),
            item("DJ BOOTLEG VIRAL FYP", "Channel DJ Lima"),
            item("FUNKOT DUGEM NONSTOP", "Channel DJ Enam")
        )
        val personalNonDj = listOf(
            item("Slank - Terlalu Manis Lirik", "Slank"),
            item("Iwan Fals - Bento Lirik", "Iwan Fals"),
            item("Dewa 19 - Kangen Lirik", "Dewa 19")
        )
        val result = rankQueue(
            buildCandidatePool(
                related = relatedDj,
                personal = personalNonDj
            ),
            QueueContext(current, slankProfile())
        )
        val top = result.display.take(5)
        assertTrue(
            "konteks DJ: 5 pertama harus DJ: " + top.map { it.title },
            top.all { video ->
                ContextMarker.DJ in contextMarkers(video.title)
            }
        )
    }

    @Test
    fun penandaKonteksGenre() {
        assertTrue(
            ContextMarker.DJ in
                contextMarkers("DJ FUNKOT VIRAL TIKTOK")
        )
        assertTrue(
            ContextMarker.CERAMAH in
                contextMarkers("Live Ceramah Ustadz Terbaru")
        )
        assertTrue(
            contextMarkers("Neck Deep - December (Lyrics)")
                .isEmpty()
        )
        assertTrue(
            contextMarkers("Slank - Terlalu Manis Lirik").isEmpty()
        )
    }

    @Test
    fun nyambungPodcastTidakPosisiAtasLagu() {
        // Kasus HP user 2026-12-23 18:14: lagu folk, posisi 1
        // Berikutnya mode Nyambung podcast 51 menit.
        val current = item(
            "500 Miles - Peter, Paul and Mary (Lyrics)",
            "Peter Paul and Mary"
        ).copy(durationSec = 180)
        val podcast = item(
            "Akhirnya Maxwell Bertemu Dokter Tirta",
            "Raditya Dika"
        ).copy(durationSec = 51 * 60 + 21)
        val related = listOf(
            item("Peter Paul and Mary - Leaving on a Jet Plane", "PPM"),
            item("Simon Garfunkel - The Sound of Silence", "SG"),
            item("Bob Dylan - Blowin in the Wind", "BD"),
            item("Joan Baez - Diamonds and Rust", "JB")
        )
        // Podcast masuk dari personal/trending/daftar, bukan related.
        val result = rankQueue(
            buildCandidatePool(
                related = related,
                personal = listOf(podcast),
                trending = listOf(podcast),
                list = listOf(podcast) + related
            ),
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED
            )
        )
        assertTrue(
            "podcast tidak boleh 3 teratas Nyambung: " +
                result.display.map { it.title },
            result.display.take(3).none {
                it.title.contains("Maxwell")
            }
        )
        assertTrue(
            ContextMarker.TALK in
                contextMarkers("Podcast Ngobrol Bareng")
        )
    }

    @Test
    fun provisionalNyambungTanpaRelatedMenahanKandidatAsing() {
        // Pool provisional TANPA related sama sekali (jalur bocor
        // v0.9.4): personal+trending+daftar berisi podcast asing
        // tanpa token TALK, playlist akustik panjang, podcast
        // Jepang, Joji 16 menit. Skor personal/trending tidak
        // boleh mengalahkan gerbang keras.
        val current = item(
            "500 Miles - Peter, Paul and Mary (Lyrics)",
            "Peter Paul and Mary"
        ).copy(durationSec = 180)
        val podcast = item(
            "Akhirnya Maxwell Bertemu Dokter Tirta",
            "Raditya Dika"
        ).copy(durationSec = 51 * 60 + 21)
        val acoustic = item(
            "Best Acoustic Love Songs Study Relax Unwind Playlist",
            "Morning Serenity"
        ).copy(durationSec = 75 * 60)
        val japanese = item(
            "1 Hour Japanese Podcast New Year Culture",
            "Real Japanese Now Radio"
        ).copy(durationSec = 68 * 60)
        val joji = item("Joji - Glimpse of Us (Lyrics)", "Lunar Vibes")
            .copy(durationSec = 16 * 60 + 42)
        val close = item(
            "Peter Paul and Mary - Leaving on a Jet Plane", "PPM"
        ).copy(durationSec = 210)
        val pool = buildCandidatePool(
            personal = listOf(podcast, acoustic, joji),
            trending = listOf(podcast, japanese),
            list = listOf(podcast, acoustic, japanese, joji, close)
        )
        val result = rankQueue(
            pool,
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED,
                provisional = true
            )
        )
        // Hanya kandidat berbukti kuat yang tampil/diputar.
        // Lagu beda artis multi-kata sama bukan varian.
        assertFalse(isVariantOf(close.title, current.title))
        assertEquals(listOf(close.url), result.display.map { it.url })
        assertEquals(close.url, result.nextUp()?.url)
        assertTrue(result.reserve.isEmpty())
        // Asing ditahan, TIDAK di urutan putar autoplay/next.
        assertTrue(
            result.playbackOrder.none { it.url == podcast.url }
        )
        assertTrue(result.heldReserve.any { it.url == podcast.url })
        assertTrue(result.heldReserve.any { it.url == acoustic.url })
        // Kandidat lolos gerbang yang terpilih tampil TIDAK
        // ikut heldReserve (held hanya yang gagal gerbang).
        assertTrue(result.heldReserve.none { it.url == close.url })
        assertTrue(
            result.heldReserve.none { held ->
                result.display.any { it.url == held.url }
            }
        )

        // Tanpa kandidat lolos sama sekali: tampil kosong jujur,
        // nextUp null — autoplay tidak memutar tebakan asing.
        val nonePass = rankQueue(
            buildCandidatePool(
                personal = listOf(podcast, acoustic),
                trending = listOf(japanese),
                list = listOf(podcast, joji)
            ),
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED,
                provisional = true
            )
        )
        assertTrue(nonePass.display.isEmpty())
        assertNull(nonePass.nextUp())
        assertTrue(nonePass.playbackOrder.isEmpty())
        assertTrue(nonePass.heldReserve.isNotEmpty())
    }

    @Test
    fun varianFormatTerbalikJudulSebelumHubung() {
        val current = "500 Miles - Peter, Paul and Mary (Lyrics)"
        // Lagu sama format terbalik = varian.
        assertTrue(
            isVariantOf(
                "500 Miles - Peter Paul and Mary Cover", current
            )
        )
        // Format silang artis-judul vs judul-artis = varian.
        assertTrue(
            isVariantOf(
                "Peter, Paul and Mary - 500 Miles", current
            )
        )
        // Lagu BERBEDA artis multi-kata sama, format terbalik:
        // berbagi kata artis saja bukan varian (jalur lolos
        // lama mengasumsikan artis sebelum hubung).
        assertFalse(
            isVariantOf(
                "Leaving on a Jet Plane - Peter, Paul and Mary",
                current
            )
        )
        assertFalse(
            isVariantOf(
                "Peter, Paul and Mary - Leaving on a Jet Plane",
                current
            )
        )
    }

    @Test
    fun fallbackPencarianBukanBuktiRelated() {
        // Vonis roxmax v0.9.9: hasil pencarian benih tidak
        // boleh masuk relatedPool (relatedRank terisi =
        // bukti kuat gerbang = pintu belakang bocor).
        val current = item(
            "500 Miles - Peter, Paul and Mary (Lyrics)",
            "Peter Paul and Mary"
        ).copy(durationSec = 180)
        val podcast = item(
            "Akhirnya Maxwell Bertemu Dokter Tirta",
            "Raditya Dika"
        ).copy(durationSec = 51 * 60 + 21)
        val close = item(
            "Peter Paul and Mary - Leaving on a Jet Plane", "PPM"
        ).copy(durationSec = 210)
        val pool = buildCandidatePool(
            search = listOf(podcast, close)
        )
        val podcastCandidate = pool.first {
            it.video.url == podcast.url
        }
        assertEquals(-1, podcastCandidate.relatedRank)
        assertEquals(0, podcastCandidate.searchRank)
        val result = rankQueue(
            pool,
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED,
                provisional = true
            )
        )
        // Asing dari pencarian tetap ditahan gerbang keras;
        // yang dekat lolos hanya karena kedekatan biasa.
        assertTrue(
            result.playbackOrder.none { it.url == podcast.url }
        )
        assertTrue(result.heldReserve.any { it.url == podcast.url })
        assertEquals(listOf(close.url), result.display.map { it.url })
    }

    @Test
    fun relatedTibaMenggantikanProvisional() {
        val current = item(
            "500 Miles - Peter, Paul and Mary (Lyrics)",
            "Peter Paul and Mary"
        ).copy(durationSec = 180)
        val podcast = item(
            "Akhirnya Maxwell Bertemu Dokter Tirta",
            "Raditya Dika"
        ).copy(durationSec = 51 * 60 + 21)
        val related = listOf(
            item("Simon Garfunkel - The Sound of Silence", "SG")
                .copy(durationSec = 200),
            item("Bob Dylan - Blowin in the Wind", "BD")
                .copy(durationSec = 190),
            item("Joan Baez - Diamonds and Rust", "JB")
                .copy(durationSec = 210),
            item("Peter Paul and Mary - Puff Magic Dragon", "PPM")
                .copy(durationSec = 220)
        )
        val result = rankQueue(
            buildCandidatePool(
                related = related,
                personal = listOf(podcast),
                trending = listOf(podcast),
                list = listOf(podcast) + related
            ),
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED,
                provisional = false
            )
        )
        assertTrue(result.heldReserve.isEmpty())
        assertTrue(
            related.any { it.url == result.display.first().url }
        )
        assertTrue(
            result.display.take(3).none { it.url == podcast.url }
        )
    }

    @Test
    fun provisionalKataGenerikBukanBuktiKedekatan() {
        // Berbagi "acoustic love songs playlist" saja bukan
        // nyambung: kata generik tidak melewati gerbang keras.
        val current = item(
            "Best Acoustic Love Songs Playlist", "Morning Serenity"
        ).copy(durationSec = 240)
        val generic = item(
            "Peaceful Acoustic Love Songs Playlist", "Calm Cozy"
        ).copy(durationSec = 250)
        val result = rankQueue(
            buildCandidatePool(
                personal = listOf(generic),
                list = listOf(generic)
            ),
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED,
                provisional = true
            )
        )
        assertTrue(result.display.isEmpty())
        assertNull(result.nextUp())
        assertTrue(result.heldReserve.any { it.url == generic.url })
    }

    @Test
    fun hukumanDurasiRasioMulusTanpaTebing() {
        // Kasus tebing v0.9.4: semua harus kena sebanding rasio.
        val cliff601 = durationMismatchPenalty(
            601, 19 * 60, QueueMode.CONNECTED
        )
        val song15 = durationMismatchPenalty(
            180, 15 * 60, QueueMode.CONNECTED
        )
        val song19 = durationMismatchPenalty(
            180, 19 * 60, QueueMode.CONNECTED
        )
        val comparable = durationMismatchPenalty(
            180, 210, QueueMode.CONNECTED
        )
        assertTrue("601dtk->19mnt harus kena: $cliff601", cliff601 > 2.0)
        assertTrue("3mnt->15mnt kena besar: $song15", song15 > 6.0)
        assertTrue(song19 > song15)
        assertTrue("sepadan hampir bebas: $comparable", comparable < 1.0)
        assertEquals(
            0.0,
            durationMismatchPenalty(0, 3600, QueueMode.CONNECTED),
            0.001
        )
    }

    @Test
    fun provisionalCampuranTidakIkutDitahan() {
        // Gerbang keras hanya Nyambung; Campuran provisional
        // tetap tampil seperti sebelumnya.
        val current = item(
            "500 Miles - Peter, Paul and Mary (Lyrics)",
            "Peter Paul and Mary"
        ).copy(durationSec = 180)
        val podcast = item(
            "Akhirnya Maxwell Bertemu Dokter Tirta",
            "Raditya Dika"
        ).copy(durationSec = 51 * 60 + 21)
        val result = rankQueue(
            buildCandidatePool(
                personal = listOf(podcast),
                list = listOf(podcast)
            ),
            QueueContext(
                current, coldProfile(), QueueMode.MIXED,
                provisional = true
            )
        )
        assertTrue(result.display.isNotEmpty())
        assertTrue(result.heldReserve.isEmpty())
    }
}
}

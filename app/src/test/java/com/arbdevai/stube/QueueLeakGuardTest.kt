package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guard bocor Nyambung Rilis B: related tiba tanpa syarat,
 * jadi kandidat durasi ekstrem tanpa kata bermakna bersama
 * dan bukan channel sama tidak boleh 5 pertama tampil
 * Nyambung walau relatedRank teratas. Campuran hanya hukuman
 * lunak. Aturan umum, tanpa token topik khusus.
 */
class QueueLeakGuardTest {

    private val now = 1_700_000_000_000L
    private var seq = 0

    private fun item(
        title: String,
        uploader: String,
        durationSec: Long = 240
    ) = VideoItem(
        url = "https://www.youtube.com/watch?v=leak%07d"
            .format(seq++),
        title = title,
        uploader = uploader,
        durationSec = durationSec,
        viewCount = 1000,
        thumbnail = null
    )

    private fun coldProfile() =
        buildTasteProfile(emptyList(), emptyList(), now)

    private fun djCurrent() = item(
        "DJ Salahkah Kita Slowed Bass",
        "Channel DJ",
        durationSec = 240
    )

    private fun secretWars() = item(
        "Secret Wars Bedah Lore",
        "Channel Lore",
        durationSec = 23 * 60 + 12
    )

    private fun normalRelated(count: Int): List<VideoItem> {
        val titles = listOf(
            "DJ Terlalu Manis Funkot" to "Channel A",
            "DJ Ku Tak Bisa Remix" to "Channel B",
            "DJ Kangen Bootleg" to "Channel C",
            "DJ Pupus Breakbeat" to "Channel D",
            "DJ Bento Jedag Jedug" to "Channel E",
            "DJ Dan Nightcore" to "Channel F",
            "DJ Wali Funkot" to "Channel G",
            "DJ Armada Remix" to "Channel H"
        )
        return titles.take(count).map { (title, channel) ->
            item(title, channel)
        }
    }

    @Test
    fun `kasus DJ slowed vs Secret Wars tidak masuk 5 pertama Nyambung`() {
        val current = djCurrent()
        val leak = secretWars()
        // RelatedRank 0 = bukti related terkuat, tetap bocor.
        val pool = buildCandidatePool(
            related = listOf(leak) + normalRelated(8)
        )
        assertEquals(
            0,
            pool.first { it.video.url == leak.url }.relatedRank
        )
        val result = rankQueue(
            pool,
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED
            )
        )
        val firstFive = result.display.take(5).map { it.url }
        assertFalse(
            "bocor masuk 5 pertama: ${result.display.map { it.title }}",
            leak.url in firstFive
        )
        // Turun bawah/reserve, bukan dibuang diam-diam.
        assertTrue(
            leak.url in result.playbackOrder.map { it.url }
        )
        val position = result.playbackOrder
            .indexOfFirst { it.url == leak.url }
        assertTrue("posisi $position", position >= 5)
        // Diagnostik log menyebut guard + komponen skornya.
        val diag = result.diagnostics
            .first { it.title == leak.title }
        assertTrue(diag.leakGuard)
        assertTrue(diag.source.contains("related#0"))
        assertTrue(diag.parts.leakPenalty < 0.0)
        assertTrue(
            queueDiagnosticLogLines(result)
                .any { it.contains("Secret Wars") }
        )
    }

    @Test
    fun `pool tipis bocor turun reserve bukan tampil teratas`() {
        val current = djCurrent()
        val leak = secretWars()
        val pool = buildCandidatePool(
            related = listOf(leak) + normalRelated(2)
        )
        val result = rankQueue(
            pool,
            QueueContext(
                current, coldProfile(), QueueMode.CONNECTED
            )
        )
        assertFalse(leak.url in result.display.map { it.url })
        assertTrue(leak.url in result.reserve.map { it.url })
    }

    @Test
    fun `Campuran hanya hukuman lunak bukan larangan`() {
        val current = djCurrent()
        val leak = secretWars()
        assertTrue(isExtremeDurationLeak(current, leak))
        assertEquals(-3.0, leakPenalty(QueueMode.MIXED, true), 0.0)
        // Sendirian di pool Campuran tetap boleh tampil pertama:
        // hukuman skor, bukan gerbang keras.
        val result = rankQueue(
            buildCandidatePool(related = listOf(leak)),
            QueueContext(current, coldProfile(), QueueMode.MIXED)
        )
        assertEquals(leak.url, result.display.first().url)
    }

    @Test
    fun `channel sama dan kata bersama membatalkan guard`() {
        val current = djCurrent()
        // Channel sama: video panjang channel sendiri wajar.
        assertFalse(
            isExtremeDurationLeak(
                current,
                item(
                    "Secret Wars Bedah Lore", "Channel DJ",
                    durationSec = 1392
                )
            )
        )
        // Kata bermakna bersama ("salahkah"): nyambung beneran.
        assertFalse(
            isExtremeDurationLeak(
                current,
                item(
                    "Salahkah Kita Versi Panjang Cerita",
                    "Channel Lain",
                    durationSec = 1392
                )
            )
        )
        // Kata generik saja bukan bukti nyambung.
        assertTrue(
            isExtremeDurationLeak(
                item(
                    "DJ Love Songs Slowed", "Channel DJ",
                    durationSec = 240
                ),
                item(
                    "Love Songs Playlist Panjang", "Channel Lain",
                    durationSec = 1392
                )
            )
        )
    }

    @Test
    fun `batas durasi guard persis aturan umum`() {
        val leak = secretWars()
        // Sekarang 10 menit persis: bukan <10m, tidak kena.
        assertFalse(
            isExtremeDurationLeak(
                item("DJ Lagu Slowed", "Channel DJ", 600), leak
            )
        )
        // Kandidat 20 menit persis: bukan >20m.
        assertFalse(
            isExtremeDurationLeak(
                djCurrent(),
                item("Secret Wars Bedah Lore", "Channel Lore", 1200)
            )
        )
        // Rasio tepat 3x: bukan >3x (sekarang 7m, kandidat 21m).
        assertFalse(
            isExtremeDurationLeak(
                item("DJ Lagu Slowed", "Channel DJ", 420),
                item("Secret Wars Bedah Lore", "Channel Lore", 1260)
            )
        )
        // Durasi tak diketahui tidak dihukum guard.
        assertFalse(
            isExtremeDurationLeak(
                djCurrent(),
                item("Secret Wars Bedah Lore", "Channel Lore", 0)
            )
        )
    }
}

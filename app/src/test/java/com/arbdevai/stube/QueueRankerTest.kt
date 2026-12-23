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

    private val now = 1_700_000_000_000L
    private var seq = 0

    private fun item(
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

    private fun record(id: String, title: String, uploader: String) =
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

    private fun coldProfile() =
        buildTasteProfile(emptyList(), emptyList(), now)

    private fun slankProfile() = buildTasteProfile(
        listOf(
            record("aaaaaaaaaaa", "Slank - Terlalu Manis", "Slank"),
            record("bbbbbbbbbbb", "Slank - Ku Tak Bisa", "Slank")
        ),
        emptyList(), now
    )

    private fun diverseOthers(count: Int): List<VideoItem> {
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
    @Test
    fun varianSampaiMenutupMataTidakMemenuhiBerikutnya() {
        val current = item(
            "DJ SAMPAI MENUTUP MATA - ACHA SEPTRIASA " +
                "(BOOTLEG REMIX) VIRAL TIKTOK",
            "DJ Channel Awal"
        )
        val variants = listOf(
            item(
                "FUNKOT SAMPAI MENUTUP MATA - ACHA SEPTRIASA VIRAL",
                "Channel Funkot Satu"
            ),
            item(
                "DJ SAMPAI MENUTUP MATA (BOOTLEG REMIX) TIKTOK",
                "Channel Remix Dua"
            ),
            item(
                "SAMPAI MENUTUP MATA ACHA SEPTRIASA SLOW BASS",
                "Channel Slow Tiga"
            ),
            item(
                "DJ FUNKOT SAMPAI MENUTUP MATA FULL BASS HOREG",
                "Channel Horeg Empat"
            ),
            item(
                "BREAKBEAT SAMPAI MENUTUP MATA ACHA SEPTRIASA",
                "Channel Breakbeat Lima"
            ),
            item(
                "DJ SAMPAI MENUTUP MATA JEDAG JEDUG VIRAL FYP",
                "Channel Jedug Enam"
            )
        )
        // Varian justru related teratas (kasus nyata screenshot).
        val pool = buildCandidatePool(
            related = variants + diverseOthers(15)
        )
        val result = rankQueue(
            pool, QueueContext(current, coldProfile())
        )
        val variantUrls = variants.map { it.url }.toSet()
        val inPlayback = result.playbackOrder
            .filter { it.url in variantUrls }
        assertTrue(
            "varian maks 1 seluruh antrean, dapat ${inPlayback.size}",
            inPlayback.size <= 1
        )
        val firstFive = result.playbackOrder.take(5)
        assertTrue(
            "varian tidak boleh di 5 pertama: " +
                firstFive.map { it.title },
            firstFive.none { it.url in variantUrls }
        )
        assertTrue(
            "daftar tampil harus terisi lagu lain",
            result.display.size >= 10
        )
    }

    // Kriteria roxmax 2: satu sumber gagal, sumber lain mengisi.
    @Test
    fun antreanTetapTerisiSaatSatuSumberGagal() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        // Related gagal/kosong: personal + trending mengisi.
        val noRelated = rankQueue(
            buildCandidatePool(
                related = emptyList(),
                personal = diverseOthers(8),
                trending = diverseOthers(6)
            ),
            QueueContext(current, slankProfile())
        )
        assertTrue(noRelated.display.isNotEmpty())
        // Personal/trending gagal: related saja mengisi (cold start).
        val onlyRelated = rankQueue(
            buildCandidatePool(related = diverseOthers(10)),
            QueueContext(current, coldProfile())
        )
        assertTrue(onlyRelated.display.size >= 8)
    }

    // Kriteria roxmax 3 + kritik 2: teratas beku saat rerank ekor.
    @Test
    fun posisiTeratasBekuSaatRerankEkor() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val provisional = rankQueue(
            buildCandidatePool(list = diverseOthers(12)),
            QueueContext(current, coldProfile())
        )
        val frozen = provisional.display.take(QueueLimits.FROZEN_TOP)
        assertEquals(2, frozen.size)
        // Sumber jaringan datang membawa kandidat super nyambung
        // yang tanpa pembekuan akan merebut posisi pertama.
        val superRelated = item("Dewa 19 - Pupus Lirik", "Dewa 19")
        val reranked = rankQueue(
            buildCandidatePool(
                related = listOf(superRelated) + diverseOthers(12),
                list = diverseOthers(12)
            ),
            QueueContext(current, coldProfile(), frozenTop = frozen)
        )
        assertEquals(
            frozen.map { it.url },
            reranked.display.take(2).map { it.url }
        )
        // Ekor boleh berubah: kandidat baru masuk sesudah yang beku.
        assertTrue(
            reranked.playbackOrder.drop(2)
                .any { it.url == superRelated.url }
        )
    }

    // Kriteria roxmax 4: tidak tertarik tidak pernah, termasuk
    // pelonggaran bertingkat, reserve, dan teratas beku.
    @Test
    fun tidakTertarikTidakPernahLolos() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val banned = item("Judul Terlarang Sekali", "Channel X")
        val profile = buildTasteProfile(
            emptyList(), emptyList(), now,
            notInterested = listOf(
                NotInterestedRecord(
                    videoId = videoIdOf(banned.url)!!,
                    title = banned.title,
                    uploader = banned.uploader,
                    createdAt = now
                )
            )
        )
        // Kolam miskin: semua satu channel (memaksa pelonggaran)
        // + video terlarang sebagai related teratas.
        val sameChannel = (1..15).map {
            item("Artis$it - Lagu Unik Nomor$it", "Channel Sama")
        }
        val result = rankQueue(
            buildCandidatePool(related = listOf(banned) + sameChannel),
            QueueContext(
                current, profile, frozenTop = listOf(banned)
            )
        )
        assertTrue(result.playbackOrder.none { it.url == banned.url })
        assertTrue(result.reserve.isNotEmpty())
    }

    // Kriteria roxmax 5: autoplay tidak berhenti saat tampil habis.
    @Test
    fun reserveDipakaiSaatTampilHabis() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val sameChannel = (1..15).map {
            item("Artis$it - Lagu Unik Nomor$it", "Channel Sama")
        }
        val result = rankQueue(
            buildCandidatePool(related = sameChannel),
            QueueContext(current, coldProfile())
        )
        // Tampil bersih: maks 2 channel sama. Sisanya reserve
        // lewat pelonggaran bertingkat, bukan mengotori tampil.
        assertEquals(2, result.display.size)
        assertTrue(result.reserve.isNotEmpty())
        assertTrue(result.reserveRelaxation >= 1)
        assertEquals(
            result.display.size + result.reserve.size,
            result.playbackOrder.size
        )
        // Tampil habis dikonsumsi autoplay -> reserve yang jalan.
        val drained = QueueResult(emptyList(), result.reserve)
        assertEquals(result.reserve.first(), drained.nextUp())
    }

    @Test
    fun pelonggaranVarianTerakhirHanyaDiReserve() {
        val current = item(
            "DJ SAMPAI MENUTUP MATA - ACHA SEPTRIASA VIRAL",
            "Channel Awal"
        )
        val variants = listOf(
            item("FUNKOT SAMPAI MENUTUP MATA VIRAL", "Channel Satu"),
            item("DJ SAMPAI MENUTUP MATA SLOW BASS", "Channel Dua"),
            item("SAMPAI MENUTUP MATA ACHA SEPTRIASA", "Channel Tiga")
        )
        val result = rankQueue(
            buildCandidatePool(
                related = variants + diverseOthers(2)
            ),
            QueueContext(current, coldProfile())
        )
        // Tampil hanya lagu lain; varian tidak diam-diam mengisi.
        assertTrue(
            result.display.none { v ->
                variants.any { it.url == v.url }
            }
        )
        // Terdesak: reserve mengambil varian (tingkat terakhir)
        // agar autoplay tidak berhenti total.
        assertTrue(result.reserve.isNotEmpty())
        assertEquals(3, result.reserveRelaxation)
    }

    @Test
    fun maksDuaPerChannelDanArtisDiTampil() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val slankMany = (1..8).map {
            item("Slank - Lagu Berbeda Kata$it", "Slank")
        }
        val result = rankQueue(
            buildCandidatePool(
                related = slankMany + diverseOthers(10)
            ),
            QueueContext(current, slankProfile())
        )
        assertTrue(
            result.display.count { it.uploader == "Slank" } <= 2
        )
    }

    @Test
    fun idSamaTidakDobelDanVideoSekarangTidakMasukAntrean() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val dup = item("Slank - Virus", "Slank")
        val pool = buildCandidatePool(
            related = listOf(current, dup),
            personal = listOf(dup.copy(title = "Slank - Virus Lirik")),
            trending = listOf(current)
        )
        val result = rankQueue(
            pool, QueueContext(current, coldProfile())
        )
        assertEquals(1, result.playbackOrder.size)
        assertEquals(dup.url, result.playbackOrder.first().url)
    }

    @Test
    fun sudahDitontonDibuang() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val watched = item(
            "Slank - Terlalu Manis", "Slank", id = "aaaaaaaaaaa"
        )
        val result = rankQueue(
            buildCandidatePool(
                related = listOf(watched) + diverseOthers(6)
            ),
            QueueContext(current, slankProfile())
        )
        assertTrue(result.playbackOrder.none { it.url == watched.url })
    }

    // Chip: tersimpan (key bolak-balik) + benar-benar mengubah urutan.
    @Test
    fun chipMengubahBobotDanUrutan() {
        for (mode in QueueMode.entries) {
            assertEquals(mode, QueueMode.fromKey(mode.key))
        }
        assertEquals(QueueMode.MIXED, QueueMode.fromKey(null))
        assertEquals(QueueMode.MIXED, QueueMode.fromKey("ngawur"))

        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val relatedPick = item("Dewa 19 - Pupus", "Dewa 19")
        val personalPick = item("Slank - Virus", "Slank")
        val pool = buildCandidatePool(
            related = listOf(relatedPick),
            personal = listOf(personalPick)
        )
        val connected = rankQueue(
            pool,
            QueueContext(
                current, slankProfile(), mode = QueueMode.CONNECTED
            )
        )
        val forYou = rankQueue(
            pool,
            QueueContext(
                current, slankProfile(), mode = QueueMode.FOR_YOU
            )
        )
        assertEquals(relatedPick.url, connected.display.first().url)
        assertEquals(personalPick.url, forYou.display.first().url)
        // Bobot Campuran: kedekatan+related terbesar, trending kecil.
        val mixed = QueueMode.MIXED.weights
        assertTrue(mixed.related + mixed.closeness > mixed.personal)
        assertTrue(mixed.personal > mixed.trending)
    }

    @Test
    fun antreanManualTidakDiRerank() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val manual = diverseOthers(15).reversed()
        val result = rankQueue(
            buildCandidatePool(related = diverseOthers(5)),
            QueueContext(
                current, slankProfile(), manualOrder = manual
            )
        )
        assertEquals(
            manual.take(QueueLimits.DISPLAY_SIZE).map { it.url },
            result.display.map { it.url }
        )
        assertEquals(
            manual.drop(QueueLimits.DISPLAY_SIZE).map { it.url },
            result.reserve.map { it.url }
        )
    }

    @Test
    fun semuaSumberGagalKosongJujur() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val result = rankQueue(
            buildCandidatePool(),
            QueueContext(current, coldProfile())
        )
        assertTrue(result.display.isEmpty())
        assertTrue(result.reserve.isEmpty())
        assertNull(result.nextUp())
    }

    @Test
    fun partSatuVsPartDuaBukanVarianSama() {
        assertFalse(
            isVariantOf(
                "Cerita Horor Gunung Salak Part 2",
                "Cerita Horor Gunung Salak Part 1"
            )
        )
        assertTrue(
            isVariantOf(
                "DJ SAMPAI MENUTUP MATA FUNKOT",
                "SAMPAI MENUTUP MATA ACHA SEPTRIASA"
            )
        )
        // Lagu berbeda artis sama bukan varian.
        assertFalse(
            isVariantOf("Dewa 19 - Pupus", "Dewa 19 - Kangen")
        )
        assertFalse(
            isVariantOf("Slank - Virus", "Slank - Terlalu Manis")
        )
        // Part 2 boleh langsung jadi Berikutnya pertama.
        val current = item(
            "Cerita Horor Gunung Salak Part 1", "Channel Horor"
        )
        val part2 = item(
            "Cerita Horor Gunung Salak Part 2", "Channel Horor"
        )
        val result = rankQueue(
            buildCandidatePool(
                related = listOf(part2) + diverseOthers(6)
            ),
            QueueContext(current, coldProfile())
        )
        assertEquals(part2.url, result.display.first().url)
    }

    @Test
    fun sinyalSesiSkipDanSelesaiTanpaMencemariProfil() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val skippedChannelPick = item("Lagu Cluster A", "Channel Skip")
        val otherPick = item("Lagu Cluster B", "Channel Lain")
        val pool = buildCandidatePool(
            related = listOf(skippedChannelPick, otherPick)
        )
        val profile = coldProfile()
        val profileSnapshot = profile.copy()
        val signals = SessionSignals().recordSkip(
            item("Video Dibuang Cepat", "Channel Skip"), watchedSec = 5
        )
        val afterSkip = rankQueue(
            pool, QueueContext(current, profile, session = signals)
        )
        assertEquals(otherPick.url, afterSkip.display.first().url)
        // Skip >= 15 detik bukan sinyal negatif kuat.
        val noSignal = SessionSignals().recordSkip(
            item("Video Dibuang Cepat", "Channel Skip"), watchedSec = 20
        )
        assertTrue(noSignal.skippedChannels.isEmpty())
        // Tonton > 80% = positif sesi.
        val boosted = SessionSignals().recordCompletion(
            item("Video Habis Ditonton", "Channel Lain"),
            watchedFraction = 0.95
        )
        val afterBoost = rankQueue(
            pool, QueueContext(current, profile, session = boosted)
        )
        assertEquals(otherPick.url, afterBoost.display.first().url)
        // Profil jangka panjang tidak berubah oleh sinyal sesi.
        assertEquals(profileSnapshot, profile)
    }

    @Test
    fun batasUmurCacheTrendingJelas() {
        assertEquals(
            3L * 60 * 60 * 1000,
            QueueLimits.TRENDING_CACHE_MAX_AGE_MS
        )
        assertEquals(12, QueueLimits.DISPLAY_SIZE)
        assertEquals(20, QueueLimits.RESERVE_SIZE)
        assertEquals(2, QueueLimits.FROZEN_TOP)
    }

    // Benchmark: ranking tidak boleh berat (ANR v0.8.0 jangan
    // terulang). 300 kandidat harus jauh di bawah batas freeze;
    // di aplikasi ranking juga jalan di Dispatchers.Default.
    @Test
    fun benchmarkRankingTidakBerat() {
        val current = item("Dewa 19 - Kangen", "Dewa 19")
        val many = (1..300).map {
            item(
                "Artis$it - Judul Lagu Unik Nomor$it Kata$it",
                "Channel ${it % 40}"
            )
        }
        val pool = buildCandidatePool(
            related = many.take(150),
            personal = many.drop(100).take(150),
            trending = many.drop(200)
        )
        val context = QueueContext(current, slankProfile())
        repeat(3) { rankQueue(pool, context) }
        val started = System.nanoTime()
        val result = rankQueue(pool, context)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(QueueLimits.DISPLAY_SIZE, result.display.size)
        assertTrue(
            "ranking 300 kandidat ${elapsedMs}ms, batas 100ms",
            elapsedMs < 100
        )
    }

    // Koreksi HP user 2026-12-23 17:02: konteks pop punk tidak
    // boleh menghasilkan antrean DJ funkot dari selera personal.
    @Test
    fun konteksPopPunkTidakDisheretAntreanDj() {
        val current = item("Neck Deep - December (Lyrics)", "Neck Deep")
        val djPersonal = listOf(
            item("DJ FUNKOT SAMPAI MENUTUP MATA VIRAL", "Channel DJ Satu"),
            item("DJ SALAHKAH KITA JEDAG JEDUG", "Channel DJ Dua"),
            item("FUNKOT FULL BASS HOREG TERBARU", "Channel DJ Tiga")
        )
        val mariah = item(
            "Mariah Carey - All I Want For Christmas",
            "Mariah Carey"
        )
        val ceramah = item(
            "LIVE Ceramah Ustadz Abdul Somad Terbaru",
            "Channel Dakwah"
        ).copy(isLive = true)
        val relatedPopPunk = listOf(
            item("Neck Deep - Wish You Were Here", "Neck Deep"),
            item("The Story So Far - Empty Space", "The Story So Far"),
            item("Blink-182 - All The Small Things", "Blink-182"),
            item("Paramore - Still Into You", "Paramore"),
            item("State Champs - Secrets", "State Champs"),
            item("Real Friends - Mess", "Real Friends"),
            item("Knuckle Puck - Untitled", "Knuckle Puck"),
            item("Seaway - Something Wonderful", "Seaway")
        )
        // Profil user memang condong DJ (riwayat DJ).
        val djProfile = buildTasteProfile(
            listOf(
                record(
                    "aaaaaaaaaaa",
                    "DJ SAMPAI MENUTUP MATA FUNKOT", "Channel DJ Satu"
                ),
                record(
                    "bbbbbbbbbbb",
                    "DJ SALAHKAH KITA VIRAL", "Channel DJ Dua"
                )
            ),
            emptyList(), now
        )
        val pool = buildCandidatePool(
            related = relatedPopPunk,
            personal = djPersonal + mariah,
            trending = listOf(ceramah)
        )
        for (mode in listOf(QueueMode.CONNECTED, QueueMode.MIXED)) {
            val result = rankQueue(
                pool, QueueContext(current, djProfile, mode = mode)
            )
            val top = result.display.take(5)
            assertTrue(
                "$mode: DJ/ceramah tidak boleh di 5 pertama: " +
                    top.map { it.title },
                top.none { video ->
                    contextMarkers(video.title).isNotEmpty()
                }
            )
            assertTrue(
                "$mode: related pop punk harus dominan",
                top.count { video ->
                    relatedPopPunk.any { it.url == video.url }
                } >= 4
            )
        }
        // Untukmu boleh personal lebih besar, tapi jangan absurd:
        // posisi pertama tetap related, DJ tidak di 3 pertama.
        val forYou = rankQueue(
            pool,
            QueueContext(current, djProfile, mode = QueueMode.FOR_YOU)
        )
        assertTrue(
            relatedPopPunk.any {
                it.url == forYou.display.first().url
            }
        )
        assertTrue(
            forYou.display.take(3).none { video ->
                ContextMarker.DJ in contextMarkers(video.title)
            }
        )
        // Provisional personal-saja (related belum datang) pun
        // tidak boleh menaruh DJ di teratas konteks pop punk.
        val provisional = rankQueue(
            buildCandidatePool(personal = djPersonal + mariah),
            QueueContext(current, djProfile)
        )
        assertEquals(mariah.url, provisional.display.first().url)
    }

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

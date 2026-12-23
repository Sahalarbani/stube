package com.arbdevai.stube

/**
 * DASH tahap 1 (v0.9.8): metadata adaptif hasil resolve +
 * builder MPD murni. BELUM dipakai memutar: perilaku player
 * tidak berubah, tahap ini hanya membuktikan metadata cukup
 * dan manifest yang akan dipakai nanti benar bentuknya.
 *
 * Keputusan manual (roxmax): pilihan manual adalah MAKSIMUM,
 * bukan kunci. Manual 720 = adaptif sampai 720, boleh turun
 * di bawahnya saat jaringan seret, label menampilkan kualitas
 * AKTUAL yang sedang diputar. Builder menerima maxHeight
 * untuk itu; tahap 1 belum menghubungkannya ke player.
 *
 * Manifest TIDAK di-cache: URL stream kedaluwarsa, MPD dibuat
 * segar dari metadata resolve yang sama, tidak disimpan.
 */
data class DashRepresentation(
    val itag: Int,
    val url: String,
    val mimeType: String,
    val codecs: String,
    val bitrate: Int,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val sampleRate: Int = 0,
    val audioChannels: Int = 0,
    val initStart: Long,
    val initEnd: Long,
    val indexStart: Long,
    val indexEnd: Long,
    val contentLength: Long
)

data class AdaptiveMetadata(
    val durationMs: Long,
    val video: List<DashRepresentation>,
    val audio: List<DashRepresentation>,
    val codecFamily: String,
    val container: String,
    val fps: Int
)

sealed interface DashEligibility {
    data class Eligible(val metadata: AdaptiveMetadata) : DashEligibility
    data class Rejected(val reason: String) : DashEligibility
}

/** Satu stream mentah dari extractor, sebelum dinilai. */
data class RawAdaptiveStream(
    val itag: Int,
    val url: String,
    val isUrl: Boolean,
    val manifestUrl: String?,
    val deliveryMethod: String?,
    val formatName: String?,
    val mimeType: String?,
    val codec: String?,
    val bitrate: Int,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val sampleRate: Int = 0,
    val audioChannels: Int = 0,
    val initStart: Long = -1,
    val initEnd: Long = -1,
    val indexStart: Long = -1,
    val indexEnd: Long = -1,
    val contentLength: Long = -1,
    val xtags: String? = null
)

object DashManifest {

    // Helio G35: AVC/VP9 sampai 1080p30 aman; AV01 tidak ada
    // decoder hardware, 60fps di atas 720p berat. Tahap 1
    // konservatif: fps <= 30, tinggi <= 1080.
    private const val MAX_FPS = 30
    private const val MAX_HEIGHT = 1080

    private fun codecFamily(codec: String): String? = when {
        codec.startsWith("avc1") || codec.startsWith("avc3") -> "avc"
        codec.startsWith("vp09") || codec.startsWith("vp9") -> "vp9"
        codec.startsWith("av01") -> "av01"
        else -> null
    }

    private fun rangesValid(s: RawAdaptiveStream): Boolean =
        s.initStart >= 0 && s.initEnd >= s.initStart &&
            s.indexStart > s.initEnd && s.indexEnd >= s.indexStart &&
            s.contentLength > s.indexEnd

    private fun baseValid(s: RawAdaptiveStream): Boolean =
        s.isUrl && s.url.startsWith("https://") &&
            s.manifestUrl.isNullOrBlank() &&
            // Eksplisit progressive/DASH saja; HLS/SS/TORRENT/
            // null/metode masa depan tidak lolos diam-diam.
            s.deliveryMethod in setOf("PROGRESSIVE_HTTP", "DASH") &&
            !(s.xtags?.contains("otf", ignoreCase = true) ?: false) &&
            !s.codec.isNullOrBlank() && s.bitrate > 0 &&
            rangesValid(s)

    /**
     * Nilai kelayakan DASH dari stream mentah. VOD saja:
     * live/post-live/OTF ditolak, jalur kini yang menangani.
     * Satu codec + satu container + satu fps, tidak dicampur.
     */
    fun evaluate(
        streamType: String,
        durationMs: Long,
        videoOnly: List<RawAdaptiveStream>,
        audio: List<RawAdaptiveStream>
    ): DashEligibility {
        if (streamType != "VIDEO_STREAM") {
            return DashEligibility.Rejected(
                "bukan VOD ($streamType), jalur kini"
            )
        }
        if (durationMs <= 0) {
            return DashEligibility.Rejected("durasi tidak diketahui")
        }
        val videos = videoOnly.filter {
            baseValid(it) && it.width > 0 && it.height in 1..MAX_HEIGHT &&
                it.fps in 1..MAX_FPS && codecFamily(it.codec!!) != null &&
                codecFamily(it.codec) != "av01"
        }
        if (videos.size < 2) {
            return DashEligibility.Rejected(
                "video adaptif valid <2 (${videos.size}/${videoOnly.size})"
            )
        }
        // Kelompok (codec, container, fps); AVC/MP4 didahulukan
        // (decoder paling pasti di Helio G35), lalu jumlah rep.
        val groups = videos.groupBy {
            Triple(codecFamily(it.codec!!)!!, it.mimeType ?: "", it.fps)
        }.filterKeys { it.second.isNotBlank() }
        if (groups.isEmpty()) {
            return DashEligibility.Rejected("mimeType video kosong")
        }
        val (key, group) = groups.entries
            .filter { it.value.distinctBy { v -> v.height }.size >= 2 }
            .maxWithOrNull(
                compareBy(
                    { if (it.key.first == "avc") 1 else 0 },
                    { it.value.size }
                )
            ) ?: return DashEligibility.Rejected(
            "tidak ada kelompok codec/container/fps dengan >=2 tinggi"
        )
        val (family, container, fps) = key
        val audioMime = if (container == "video/mp4") {
            "audio/mp4"
        } else {
            "audio/webm"
        }
        val audios = audio.filter {
            baseValid(it) && it.mimeType == audioMime &&
                it.sampleRate > 0 && it.audioChannels > 0
        }
        if (audios.isEmpty()) {
            return DashEligibility.Rejected(
                "audio $audioMime valid tidak ada (${audio.size} mentah)"
            )
        }
        fun RawAdaptiveStream.toRep() = DashRepresentation(
            itag = itag, url = url, mimeType = mimeType!!,
            codecs = codec!!, bitrate = bitrate, width = width,
            height = height, fps = fps, sampleRate = sampleRate,
            audioChannels = audioChannels, initStart = initStart,
            initEnd = initEnd, indexStart = indexStart,
            indexEnd = indexEnd, contentLength = contentLength
        )
        return DashEligibility.Eligible(
            AdaptiveMetadata(
                durationMs = durationMs,
                video = group.distinctBy { it.height }
                    .sortedBy { it.height }.map { it.toRep() },
                audio = audios.distinctBy { it.bitrate }
                    .sortedBy { it.bitrate }.map { it.toRep() },
                codecFamily = family, container = container, fps = fps
            )
        )
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;")

    /**
     * MPD statis SegmentBase. maxHeight = maksimum manual
     * (0 = tanpa batas); rep di atasnya dibuang, rep di
     * bawahnya tetap ada untuk adaptasi turun.
     */
    fun buildMpd(
        meta: AdaptiveMetadata,
        maxHeight: Int = 0
    ): String? {
        val videos = meta.video.filter {
            maxHeight <= 0 || it.height <= maxHeight
        }
        if (videos.isEmpty() || meta.audio.isEmpty()) return null
        val durSec = meta.durationMs / 1000.0
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append(
            "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" " +
                "profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" " +
                "type=\"static\" mediaPresentationDuration=\"PT${durSec}S\" " +
                "minBufferTime=\"PT1.5S\">\n<Period>\n"
        )
        sb.append(
            "<AdaptationSet id=\"0\" contentType=\"video\" " +
                "mimeType=\"${esc(meta.container)}\" " +
                "codecs=\"${esc(videos.first().codecs)}\" " +
                "frameRate=\"${meta.fps}\" segmentAlignment=\"true\">\n"
        )
        videos.forEach { v ->
            sb.append(
                "<Representation id=\"${v.itag}\" " +
                    "bandwidth=\"${v.bitrate}\" width=\"${v.width}\" " +
                    "height=\"${v.height}\" frameRate=\"${v.fps}\" " +
                    "codecs=\"${esc(v.codecs)}\">\n" +
                    "<BaseURL>${esc(v.url)}</BaseURL>\n" +
                    "<SegmentBase indexRange=\"" +
                    "${v.indexStart}-${v.indexEnd}\">" +
                    "<Initialization range=\"" +
                    "${v.initStart}-${v.initEnd}\"/>" +
                    "</SegmentBase>\n</Representation>\n"
            )
        }
        sb.append("</AdaptationSet>\n")
        val a0 = meta.audio.first()
        sb.append(
            "<AdaptationSet id=\"1\" contentType=\"audio\" " +
                "mimeType=\"${esc(a0.mimeType)}\" " +
                "codecs=\"${esc(a0.codecs)}\" segmentAlignment=\"true\">\n"
        )
        meta.audio.forEach { a ->
            sb.append(
                "<Representation id=\"${a.itag}\" " +
                    "bandwidth=\"${a.bitrate}\" " +
                    "audioSamplingRate=\"${a.sampleRate}\" " +
                    "codecs=\"${esc(a.codecs)}\">\n" +
                    "<AudioChannelConfiguration " +
                    "schemeIdUri=\"urn:mpeg:dash:23003:3:" +
                    "audio_channel_configuration:2011\" " +
                    "value=\"${a.audioChannels}\"/>\n" +
                    "<BaseURL>${esc(a.url)}</BaseURL>\n" +
                    "<SegmentBase indexRange=\"" +
                    "${a.indexStart}-${a.indexEnd}\">" +
                    "<Initialization range=\"" +
                    "${a.initStart}-${a.initEnd}\"/>" +
                    "</SegmentBase>\n</Representation>\n"
            )
        }
        sb.append("</AdaptationSet>\n</Period>\n</MPD>\n")
        return sb.toString()
    }
}

package com.arbdevai.stube

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.TimeUnit

data class VideoItem(
    val url: String,
    val title: String,
    val uploader: String,
    val durationSec: Long,
    val viewCount: Long,
    val thumbnail: String?,
    val isLive: Boolean = false,
    val uploaderAvatar: String? = null,
    // Alamat channel kanonis untuk halaman channel; null di
    // kartu lama/cache lama (ditekan = resolve video sekali).
    val uploaderUrl: String? = null,
    // Alasan jujur kenapa video ini muncul di Beranda personal
    // ("Sering kamu tonton: X"); null di daftar biasa/trending.
    val reason: String? = null
)

data class QualityOption(
    val height: Int,
    val videoUrl: String,
    val audioUrl: String?,
    val label: String
)

data class ResolvedVideo(
    val url: String,
    val title: String,
    val uploader: String,
    val durationSec: Long,
    val thumbnail: String?,
    val qualities: List<QualityOption>,
    val extractionMs: Long,
    val viewCount: Long = 0,
    val isLive: Boolean = false,
    val uploaderAvatar: String? = null,
    val uploaderUrl: String? = null,
    // Tangga resolver anti-403: progressive murni (video+audio
    // menyatu, audioUrl null) dan audio terbaik, dipisah dari
    // qualities gabungan agar langkah pemulihan bisa memilih
    // jalur format yang benar-benar berbeda.
    val progressiveQualities: List<QualityOption> = emptyList(),
    val bestAudioUrl: String? = null,
    // DASH tahap 1: metadata adaptif tersimpan, BELUM dipakai
    // memutar. null = ditolak, alasan ter-log STubeDash.
    val adaptive: AdaptiveMetadata? = null,
    // Related dari StreamInfo yang SAMA dengan resolve ini:
    // antrean Berikutnya tidak fetch StreamInfo kedua untuk
    // URL yang sama (akar related lambat, v0.9.9).
    val relatedItems: List<VideoItem> = emptyList(),
    // Rilis C deskripsi: dari StreamInfo yang sama, nol
    // request tambahan. -1/null = tidak tersedia.
    val description: String? = null,
    val likeCount: Long = -1,
    val uploadDateMs: Long = -1
)

/**
 * User-Agent stream + extractor, SATU sumber. Chrome mobile
 * ditanam keras disengaja: URL stream googlevideo diterbitkan
 * untuk klien web dan UA aplikasi asli memicu penolakan di
 * sebagian video (kelas 403). Extractor dan pemutar wajib UA
 * yang sama agar stream yang di-resolve tidak ditolak saat
 * diputar; jangan ganti sepihak.
 */
const val STREAM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

private class OkHttpDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // Batas total satu panggilan: jaringan merayap (byte terus
        // datang pelan) tidak pernah memicu readTimeout, dan tanpa
        // callTimeout satu request bisa nyangkut ber-menit-menit
        // (bug skeleton abadi v0.8.0, 2026-12-23).
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder().url(request.url())
        request.headers().forEach { (name, values) ->
            values.forEach { builder.addHeader(name, it) }
        }
        if (builder.build().header("User-Agent") == null) {
            builder.header("User-Agent", STREAM_USER_AGENT)
        }
        val body = request.dataToSend()
        when (request.httpMethod().uppercase()) {
            "POST" -> builder.post(
                (body ?: ByteArray(0)).toRequestBody("application/json".toMediaType())
            )
            "HEAD" -> builder.head()
            else -> builder.get()
        }
        client.newCall(builder.build()).execute().use { resp ->
            val headers = resp.headers.toMultimap()
            return Response(
                resp.code,
                resp.message,
                headers,
                resp.body?.string() ?: "",
                resp.request.url.toString()
            )
        }
    }
}

object ExtractorRepo {
    @Volatile
    private var initialized = false

    internal fun ensureInit() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(
                        OkHttpDownloader(),
                        Localization("id", "ID"),
                        ContentCountry("ID")
                    )
                    initialized = true
                }
            }
        }
    }

    private fun StreamInfoItem.toItem(): VideoItem = VideoItem(
        url = url,
        title = name,
        uploader = uploaderName ?: "",
        durationSec = duration,
        viewCount = viewCount,
        thumbnail = thumbnails.maxByOrNull { it.width }?.url,
        isLive = streamType == StreamType.LIVE_STREAM,
        uploaderAvatar = uploaderAvatars.maxByOrNull { it.width }?.url,
        uploaderUrl = canonicalChannelUrl(uploaderUrl)
    )

    suspend fun trending(): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureInit()
        val extractor = ServiceList.YouTube.kioskList.defaultKioskExtractor
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .map { it.toItem() }
    }

    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureInit()
        val extractor = ServiceList.YouTube.getSearchExtractor(query)
        extractor.fetchPage()
        extractor.initialPage.items
            .filterIsInstance<StreamInfoItem>()
            .map { it.toItem() }
    }

    /**
     * Saran pencarian dari SuggestionExtractor YouTube
     * (ServiceList.YouTube.suggestionExtractor.suggestionList,
     * API NewPipeExtractor v0.27.2). Gagal = daftar kosong, tidak
     * pernah melempar ke UI: saran hanya bantuan, pencarian tetap jalan.
     */
    suspend fun suggestions(query: String): List<String> =
        withContext(Dispatchers.IO) {
            try {
                ensureInit()
                ServiceList.YouTube.suggestionExtractor
                    ?.suggestionList(query)
                    ?.filter { it.isNotBlank() }
                    ?.distinct()
                    ?.take(8)
                    ?: emptyList()
            } catch (e: Exception) {
                Log.w("STubeSearch", "saran gagal: ${e.message}")
                emptyList()
            }
        }

    /**
     * Video terkait dari satu video (relatedItems StreamInfo).
     * Bahan kandidat Beranda personal: yang mirip tontonan user.
     */
    suspend fun related(url: String): List<VideoItem> {
        RelatedCache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            ensureInit()
            val info = StreamInfo.getInfo(ServiceList.YouTube, url)
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toItem() }
                .also { RelatedCache.put(url, it) }
        }
    }

    suspend fun resolve(url: String): ResolvedVideo = withContext(Dispatchers.IO) {
        ensureInit()
        val start = System.currentTimeMillis()
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val elapsed = System.currentTimeMillis() - start
        Log.i("STubeExtract", "ekstraksi ${elapsed}ms untuk $url")

        val bestAudio = info.audioStreams
            .filter { it.isUrl }
            .maxByOrNull { it.averageBitrate }

        val byHeight = linkedMapOf<Int, QualityOption>()
        // Video-only (hingga 1080p+) digabung audio terbaik saat diputar.
        info.videoOnlyStreams
            .filter { it.isUrl && it.height > 0 }
            .sortedByDescending { it.bitrate }
            .forEach { stream ->
                if (!byHeight.containsKey(stream.height)) {
                    byHeight[stream.height] = QualityOption(
                        height = stream.height,
                        videoUrl = stream.content,
                        audioUrl = bestAudio?.content,
                        label = "${stream.height}p"
                    )
                }
            }
        // Progressive (video+audio menyatu) sebagai cadangan,
        // sekaligus daftar murni untuk tangga resolver.
        val progressiveByHeight = linkedMapOf<Int, QualityOption>()
        info.videoStreams
            .filter { it.isUrl && it.height > 0 }
            .sortedByDescending { it.bitrate }
            .forEach { stream ->
                if (!progressiveByHeight.containsKey(stream.height)) {
                    progressiveByHeight[stream.height] = QualityOption(
                        height = stream.height,
                        videoUrl = stream.content,
                        audioUrl = null,
                        label = "${stream.height}p"
                    )
                }
                if (!byHeight.containsKey(stream.height)) {
                    byHeight[stream.height] =
                        progressiveByHeight.getValue(stream.height)
                }
            }

        // DASH tahap 1: nilai metadata adaptif, log eligible/
        // alasan tolak nyata. Perilaku putar TIDAK berubah.
        val adaptive = evaluateAdaptive(info)
        val qualities = byHeight.values.sortedByDescending { it.height }
        check(qualities.isNotEmpty()) { "Tidak ada stream yang bisa diputar" }

        val description = DescriptionText.clean(
            info.description?.content
        )
        if (description != null &&
            description.length >= DescriptionText.MAX_CHARS
        ) {
            Log.w(
                "STubeExtract",
                "deskripsi dipotong cap " +
                    "${DescriptionText.MAX_CHARS} char"
            )
        }

        ResolvedVideo(
            url = url,
            title = info.name,
            uploader = info.uploaderName ?: "",
            durationSec = info.duration,
            thumbnail = info.thumbnails.maxByOrNull { it.width }?.url,
            qualities = qualities,
            extractionMs = elapsed,
            viewCount = info.viewCount,
            isLive = info.streamType == StreamType.LIVE_STREAM,
            uploaderAvatar = info.uploaderAvatars.maxByOrNull { it.width }?.url,
            uploaderUrl = canonicalChannelUrl(info.uploaderUrl),
            progressiveQualities = progressiveByHeight.values
                .sortedByDescending { it.height },
            bestAudioUrl = bestAudio?.content,
            adaptive = adaptive,
            relatedItems = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toItem() }
                .also { RelatedCache.put(url, it) },
            description = description,
            likeCount = info.likeCount,
            uploadDateMs = info.uploadDate?.instant
                ?.toEpochMilli() ?: -1
        )
    }
}

/**
 * Petakan stream extractor ke metadata adaptif DASH tahap 1.
 * API exact NewPipeExtractor v0.27.2 (artefak JitPack
 * diverifikasi): Stream.content/isUrl/format/deliveryMethod/
 * manifestUrl/itagItem; ItagItem codec/bitrate/width/height/
 * fps/init+index range/contentLength/sampleRate/
 * audioChannels/xtags/approxDurationMs.
 */
private fun evaluateAdaptive(info: StreamInfo): AdaptiveMetadata? {
    fun videoRaw(s: org.schabi.newpipe.extractor.stream.VideoStream) =
        RawAdaptiveStream(
            itag = s.itag, url = s.content, isUrl = s.isUrl,
            manifestUrl = s.manifestUrl,
            deliveryMethod = s.deliveryMethod?.name,
            formatName = s.format?.name,
            mimeType = s.format?.mimeType,
            codec = s.itagItem?.codec ?: s.codec,
            bitrate = s.itagItem?.bitrate ?: s.bitrate,
            width = s.itagItem?.width ?: s.width,
            height = s.itagItem?.height ?: s.height,
            fps = s.itagItem?.fps ?: s.fps,
            initStart = (s.itagItem?.initStart ?: s.initStart).toLong(),
            initEnd = (s.itagItem?.initEnd ?: s.initEnd).toLong(),
            indexStart = (s.itagItem?.indexStart ?: s.indexStart).toLong(),
            indexEnd = (s.itagItem?.indexEnd ?: s.indexEnd).toLong(),
            contentLength = s.itagItem?.contentLength ?: -1,
            xtags = s.itagItem?.xtags
        )
    fun audioRaw(s: org.schabi.newpipe.extractor.stream.AudioStream) =
        RawAdaptiveStream(
            itag = s.itag, url = s.content, isUrl = s.isUrl,
            manifestUrl = s.manifestUrl,
            deliveryMethod = s.deliveryMethod?.name,
            formatName = s.format?.name,
            mimeType = s.format?.mimeType,
            codec = s.itagItem?.codec ?: s.codec,
            bitrate = s.itagItem?.bitrate ?: s.bitrate,
            sampleRate = s.itagItem?.sampleRate ?: 0,
            audioChannels = s.itagItem?.audioChannels ?: 0,
            initStart = (s.itagItem?.initStart ?: s.initStart).toLong(),
            initEnd = (s.itagItem?.initEnd ?: s.initEnd).toLong(),
            indexStart = (s.itagItem?.indexStart ?: s.indexStart).toLong(),
            indexEnd = (s.itagItem?.indexEnd ?: s.indexEnd).toLong(),
            contentLength = s.itagItem?.contentLength ?: -1,
            xtags = s.itagItem?.xtags
        )
    val durationMs = info.videoOnlyStreams
        .mapNotNull { it.itagItem?.approxDurationMs }
        .firstOrNull { it > 0 } ?: (info.duration * 1000)
    return when (val r = DashManifest.evaluate(
        streamType = info.streamType.name,
        durationMs = durationMs,
        videoOnly = info.videoOnlyStreams.map(::videoRaw),
        audio = info.audioStreams.map(::audioRaw)
    )) {
        is DashEligibility.Eligible -> {
            Log.i(
                "STubeDash",
                "eligible codec=${r.metadata.codecFamily} " +
                    "container=${r.metadata.container} " +
                    "fps=${r.metadata.fps} " +
                    "video=${r.metadata.video.map { it.height }} " +
                    "audio=${r.metadata.audio.map { it.bitrate }}"
            )
            r.metadata
        }
        is DashEligibility.Rejected -> {
            Log.i("STubeDash", "ditolak: ${r.reason}")
            null
        }
    }
}

package com.arbdevai.stube

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * Halaman channel B (banner kecil) + playlist, v0.11.0.
 * API exact NewPipeExtractor v0.27.2 diverifikasi dari artefak
 * JitPack resmi sebelum code: ChannelInfo.getInfo(service,url),
 * tab dari ChannelInfo.tabs diidentifikasi contentFilters
 * (ChannelTabs.VIDEOS/PLAYLISTS, bukan index), ChannelTabInfo
 * .getInfo/getMoreItems(service, handler, page), PlaylistInfo
 * .getInfo/getMoreItems(service, url, page). Page/handler opaque:
 * diteruskan apa adanya, tidak direkonstruksi, tidak dipersist.
 */

data class PlaylistItem(
    val url: String,
    val title: String,
    val thumbnail: String?,
    val streamCount: Long,
    val uploader: String,
    val uploaderUrl: String? = null
)

data class ChannelDetail(
    val url: String,
    val name: String,
    val avatar: String?,
    val banner: String?,
    val subscriberCount: Long,
    val description: String?,
    val videos: List<VideoItem>,
    val videoError: String? = null,
    // Opaque pagination/tab extractor; hanya hidup di memori.
    val videosHandler: ListLinkHandler? = null,
    val videosNextPage: Page? = null,
    val playlistsHandler: ListLinkHandler? = null
)

data class PlaylistDetail(
    val url: String,
    val title: String,
    val thumbnail: String?,
    val uploader: String,
    val uploaderUrl: String?,
    val uploaderAvatar: String?,
    val streamCount: Long,
    val description: String?,
    val videos: List<VideoItem>,
    val nextPage: Page? = null
)

data class ChannelPlaylistsPage(
    val playlists: List<PlaylistItem>,
    val nextPage: Page?
)

object ChannelRepo {
    // Cache halaman pertama per channel, TTL pendek: buka ulang
    // seketika di jaringan jittery, continuation tidak basi lama.
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val cache = mutableMapOf<String, Pair<Long, ChannelDetail>>()

    private fun StreamInfoItem.toVideo(): VideoItem = VideoItem(
        url = url,
        title = name,
        uploader = uploaderName ?: "",
        durationSec = duration.coerceAtLeast(0),
        viewCount = viewCount.coerceAtLeast(0),
        thumbnail = thumbnails.maxByOrNull { it.width }?.url,
        isLive = streamType ==
            org.schabi.newpipe.extractor.stream.StreamType.LIVE_STREAM,
        uploaderAvatar = uploaderAvatars.maxByOrNull { it.width }?.url,
        uploaderUrl = canonicalChannelUrl(uploaderUrl)
    )

    private fun PlaylistInfoItem.toPlaylist(): PlaylistItem =
        PlaylistItem(
            url = url,
            title = name,
            thumbnail = thumbnails.maxByOrNull { it.width }?.url,
            streamCount = streamCount,
            uploader = uploaderName ?: "",
            uploaderUrl = canonicalChannelUrl(uploaderUrl)
        )

    suspend fun channel(
        rawUrl: String,
        forceRefresh: Boolean = false
    ): ChannelDetail = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        val url = canonicalChannelUrl(rawUrl) ?: rawUrl
        if (!forceRefresh) {
            synchronized(cache) {
                cache[url]?.let { (at, detail) ->
                    if (System.currentTimeMillis() - at < CACHE_TTL_MS) {
                        return@withContext detail
                    }
                }
            }
        }
        val info = ChannelInfo.getInfo(ServiceList.YouTube, url)
        val videosHandler = info.tabs.firstOrNull {
            it.contentFilters.firstOrNull() == ChannelTabs.VIDEOS
        }
        val playlistsHandler = info.tabs.firstOrNull {
            it.contentFilters.firstOrNull() == ChannelTabs.PLAYLISTS
        }
        var videos = emptyList<VideoItem>()
        var nextPage: Page? = null
        var videoError: String? = null
        if (videosHandler != null) {
            try {
                val tab = ChannelTabInfo.getInfo(
                    ServiceList.YouTube, videosHandler
                )
                videos = tab.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toVideo() }
                    .distinctBy { it.url }
                nextPage = tab.nextPage
                // Kosong + errors = gagal parse, bukan channel kosong.
                if (videos.isEmpty() && tab.errors.isNotEmpty()) {
                    videoError = "Daftar video gagal dimuat."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("STubeChannel", "tab video gagal: ${e.message}")
                videoError = "Daftar video gagal dimuat."
            }
        } else {
            videoError = "Tab video channel tidak tersedia."
        }
        val detail = ChannelDetail(
            url = canonicalChannelUrl(info.url) ?: url,
            name = info.name,
            avatar = info.avatars.maxByOrNull { it.width }?.url,
            banner = info.banners.maxByOrNull { it.width }?.url,
            subscriberCount = info.subscriberCount,
            description = info.description?.takeIf { it.isNotBlank() },
            videos = videos,
            videoError = videoError,
            videosHandler = videosHandler,
            videosNextPage = nextPage,
            playlistsHandler = playlistsHandler
        )
        Log.i(
            "STubeChannel",
            "channel videos=${videos.size} playlistsTab=" +
                "${playlistsHandler != null} banner=${detail.banner != null}"
        )
        synchronized(cache) {
            val now = System.currentTimeMillis()
            cache[url] = now to detail
            // Handle dan UC channel sama = satu entri kanonis.
            cache[detail.url] = now to detail
            if (cache.size > 12) {
                cache.remove(cache.keys.first())
            }
        }
        detail
    }

    /** Halaman video berikutnya; null page/kosong = berhenti jujur. */
    suspend fun moreVideos(
        detail: ChannelDetail
    ): Pair<List<VideoItem>, Page?> = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        val handler = detail.videosHandler
            ?: return@withContext emptyList<VideoItem>() to null
        val page = detail.videosNextPage
            ?.takeIf { !it.url.isNullOrEmpty() }
            ?: return@withContext emptyList<VideoItem>() to null
        val more: ListExtractor.InfoItemsPage<
            org.schabi.newpipe.extractor.InfoItem> =
            ChannelTabInfo.getMoreItems(
                ServiceList.YouTube, handler, page
            )
        val items = more.items
            .filterIsInstance<StreamInfoItem>()
            .map { it.toVideo() }
        if (items.isEmpty() && more.errors.isNotEmpty()) {
            throw IllegalStateException("Halaman berikut gagal dimuat.")
        }
        items to more.nextPage
    }

    suspend fun playlists(
        detail: ChannelDetail
    ): ChannelPlaylistsPage = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        val handler = detail.playlistsHandler
            ?: return@withContext ChannelPlaylistsPage(
                emptyList(), null
            )
        val tab = ChannelTabInfo.getInfo(ServiceList.YouTube, handler)
        val items = tab.relatedItems
            .filterIsInstance<PlaylistInfoItem>()
            .map { it.toPlaylist() }
            .distinctBy { it.url }
        if (items.isEmpty() && tab.errors.isNotEmpty()) {
            throw IllegalStateException("Daftar playlist gagal dimuat.")
        }
        ChannelPlaylistsPage(items, tab.nextPage)
    }

    suspend fun morePlaylists(
        detail: ChannelDetail,
        page: Page?
    ): ChannelPlaylistsPage = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        val handler = detail.playlistsHandler
            ?: return@withContext ChannelPlaylistsPage(emptyList(), null)
        val valid = page?.takeIf { !it.url.isNullOrEmpty() }
            ?: return@withContext ChannelPlaylistsPage(emptyList(), null)
        val more = ChannelTabInfo.getMoreItems(
            ServiceList.YouTube, handler, valid
        )
        val items = more.items.filterIsInstance<PlaylistInfoItem>()
            .map { it.toPlaylist() }
        if (items.isEmpty() && more.errors.isNotEmpty()) {
            throw IllegalStateException("Halaman berikut gagal dimuat.")
        }
        ChannelPlaylistsPage(items, more.nextPage)
    }

    suspend fun playlist(url: String): PlaylistDetail =
        withContext(Dispatchers.IO) {
            ExtractorRepo.ensureInit()
            val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
            val videos = info.relatedItems.map { it.toVideo() }
                .distinctBy { it.url }
            if (videos.isEmpty() && info.errors.isNotEmpty()) {
                throw IllegalStateException(
                    "Playlist gagal dimuat (mungkin privat/dihapus)."
                )
            }
            PlaylistDetail(
                url = info.url,
                title = info.name,
                thumbnail = info.thumbnails
                    .maxByOrNull { it.width }?.url
                    ?: videos.firstOrNull()?.thumbnail,
                uploader = info.uploaderName ?: "",
                uploaderUrl = canonicalChannelUrl(info.uploaderUrl),
                uploaderAvatar = info.uploaderAvatars
                    .maxByOrNull { it.width }?.url,
                streamCount = info.streamCount,
                description = info.description?.content
                    ?.let { stripHtml(it) }
                    ?.takeIf { it.isNotBlank() },
                videos = videos,
                nextPage = info.nextPage
            )
        }

    suspend fun morePlaylistVideos(
        detail: PlaylistDetail
    ): Pair<List<VideoItem>, Page?> = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        val page = detail.nextPage?.takeIf { !it.url.isNullOrEmpty() }
            ?: return@withContext emptyList<VideoItem>() to null
        val more = PlaylistInfo.getMoreItems(
            ServiceList.YouTube, detail.url, page
        )
        val items = more.items.map { it.toVideo() }
        if (items.isEmpty() && more.errors.isNotEmpty()) {
            throw IllegalStateException("Halaman berikut gagal dimuat.")
        }
        items to more.nextPage
    }

    private fun stripHtml(raw: String): String = raw
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .trim()
}

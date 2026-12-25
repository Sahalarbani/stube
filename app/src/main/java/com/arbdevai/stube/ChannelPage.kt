package com.arbdevai.stube

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tujuan halaman channel; url null = kartu lama, resolve sekali. */
data class ChannelTarget(
    val name: String,
    val avatar: String?,
    val url: String?,
    val sourceVideoUrl: String? = null
)

internal enum class ChannelTab(val label: String) {
    VIDEO("Video"), PLAYLIST("Playlist")
}

/**
 * Halaman channel desain B pilihan user: banner kecil, profil
 * rata tengah, grid 2 kolom, tab Video|Playlist. Header tampil
 * seketika dari nama/avatar yang sudah diketahui; detail
 * menyusul. Miniplayer dirender pemanggil DI ATAS halaman ini.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelPage(
    target: ChannelTarget,
    resolvedUrl: String,
    // false = tertutup PlaylistPage: state dipertahankan,
    // tapi pagination tidak fetch dari lapisan tersembunyi.
    active: Boolean,
    onBack: () -> Unit,
    onOpenVideo: (VideoItem, List<VideoItem>) -> Unit,
    onOpenPlaylist: (PlaylistItem) -> Unit
) {
    val scope = rememberCoroutineScope()
    var detail by remember(resolvedUrl) {
        mutableStateOf<ChannelDetail?>(null)
    }
    var loading by remember(resolvedUrl) { mutableStateOf(true) }
    var error by remember(resolvedUrl) { mutableStateOf<String?>(null) }
    var refreshing by remember(resolvedUrl) { mutableStateOf(false) }
    var tab by remember(resolvedUrl) {
        mutableStateOf(ChannelTab.VIDEO)
    }
    var videos by remember(resolvedUrl) {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var playlists by remember(resolvedUrl) {
        mutableStateOf<List<PlaylistItem>?>(null)
    }
    var playlistsNext by remember(resolvedUrl) {
        mutableStateOf<org.schabi.newpipe.extractor.Page?>(null)
    }
    var playlistsError by remember(resolvedUrl) {
        mutableStateOf<String?>(null)
    }
    var loadingMore by remember(resolvedUrl) { mutableStateOf(false) }
    var loadingPlaylists by remember(resolvedUrl) {
        mutableStateOf(false)
    }
    // Pemilik flag = generasi request yang memasangnya. Request
    // lama yang selesai sesudah pull-to-refresh tidak boleh
    // mematikan flag request generasi baru (race flag roxmax),
    // dan flag generasi lama tidak boleh memblokir generasi baru.
    var loadingMoreOwner by remember(resolvedUrl) {
        mutableIntStateOf(-1)
    }
    var loadingPlaylistsOwner by remember(resolvedUrl) {
        mutableIntStateOf(-1)
    }
    var moreError by remember(resolvedUrl) {
        mutableStateOf<String?>(null)
    }
    var followed by remember(resolvedUrl) { mutableStateOf(false) }
    var followPending by remember(resolvedUrl) {
        mutableStateOf(false)
    }
    var descExpanded by remember(resolvedUrl) { mutableStateOf(false) }
    // Generasi muatan: hasil pagination/playlist lama yang tiba
    // sesudah pull-to-refresh dibuang, tidak menimpa data segar.
    var generation by remember(resolvedUrl) { mutableIntStateOf(0) }
    val gridState = remember(resolvedUrl) { LazyGridState() }

    fun load(force: Boolean) {
        val gen = ++generation
        // Generasi baru: flag pagination/playlist generasi lama
        // dilepas di sini; hasil lamanya tetap dibuang token
        // generasi, finally lamanya tidak menyentuh flag baru
        // karena pemiliknya sudah berganti.
        loadingMore = false
        loadingMoreOwner = -1
        loadingPlaylists = false
        loadingPlaylistsOwner = -1
        scope.launch {
            if (force) refreshing = true else loading = true
            try {
                val fresh = ChannelRepo.channel(resolvedUrl, force)
                if (gen != generation) return@launch
                detail = fresh
                videos = fresh.videos
                error = fresh.videoError
                playlists = null
                playlistsNext = null
                playlistsError = null
                followed = withContext(Dispatchers.IO) {
                    LocalDb.isFollowed(fresh.url)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation && detail == null) {
                    error = "Channel gagal dimuat: " +
                        (e.message ?: "sebab tidak diketahui")
                }
            } finally {
                if (gen == generation) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }

    LaunchedEffect(resolvedUrl) { load(false) }

    fun loadPlaylists() {
        val current = detail ?: return
        if (playlists != null) return
        if (loadingPlaylists &&
            loadingPlaylistsOwner == generation
        ) return
        val gen = generation
        loadingPlaylists = true
        loadingPlaylistsOwner = gen
        playlistsError = null
        scope.launch {
            try {
                val page = ChannelRepo.playlists(current)
                if (gen != generation) return@launch
                playlists = page.playlists
                playlistsNext = page.nextPage
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation) {
                    playlistsError = "Playlist gagal dimuat."
                }
            } finally {
                if (loadingPlaylistsOwner == gen) {
                    loadingPlaylists = false
                    loadingPlaylistsOwner = -1
                }
            }
        }
    }

    // Tab Playlist dipilih sebelum detail tiba / sesudah
    // pull-to-refresh: muat ulang begitu detail tersedia.
    LaunchedEffect(tab, detail) {
        if (tab == ChannelTab.PLAYLIST) loadPlaylists()
    }

    fun loadMore() {
        val current = detail ?: return
        if (loadingMore && loadingMoreOwner == generation) return
        val gen = generation
        val forTab = tab
        loadingMore = true
        loadingMoreOwner = gen
        moreError = null
        scope.launch {
            try {
                if (forTab == ChannelTab.VIDEO) {
                    val (items, next) =
                        ChannelRepo.moreVideos(current)
                    if (gen != generation) return@launch
                    val merged = (videos + items)
                        .distinctBy { it.url }
                    // Halaman tanpa item baru = berhenti, jangan
                    // berputar meminta halaman yang sama.
                    val grew = merged.size > videos.size
                    videos = merged
                    detail = current.copy(
                        videosNextPage = if (grew) next else null
                    )
                } else {
                    val page = ChannelRepo.morePlaylists(
                        current, playlistsNext
                    )
                    if (gen != generation) return@launch
                    val before = playlists ?: emptyList()
                    val merged = (before + page.playlists)
                        .distinctBy { it.url }
                    playlists = merged
                    playlistsNext =
                        if (merged.size > before.size) {
                            page.nextPage
                        } else {
                            null
                        }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Daftar yang sudah ada tidak dibuang.
                if (gen == generation) {
                    moreError = "Halaman berikut gagal dimuat."
                }
            } finally {
                if (loadingMoreOwner == gen) {
                    loadingMore = false
                    loadingMoreOwner = -1
                }
            }
        }
    }

    // Pagination: satu request dalam penerbangan, muat saat
    // mendekati akhir, berhenti saat nextPage habis.
    LaunchedEffect(gridState, tab, detail, playlists, active) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .lastOrNull()?.index ?: 0
        }.collect { last ->
            if (!active) return@collect
            val total = gridState.layoutInfo.totalItemsCount
            val hasNext = if (tab == ChannelTab.VIDEO) {
                detail?.videosNextPage != null
            } else {
                playlistsNext != null
            }
            if (hasNext && total > 0 && last >= total - 4) {
                loadMore()
            }
        }
    }

    val name = detail?.name?.ifBlank { target.name } ?: target.name
    val avatar = detail?.avatar ?: target.avatar

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { load(true) },
        modifier = Modifier
            .fillMaxSize()
            .background(Tokens.BackgroundBrush)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = Tokens.ScreenMargin,
                vertical = Tokens.SpaceXs
            ),
            horizontalArrangement =
                Arrangement.spacedBy(Tokens.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
        ) {
            item(span = { GridItemSpan(2) }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(
                                Tokens.ChannelBannerHeight +
                                    Tokens.ChannelAvatarSize / 2
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Tokens.ChannelBannerHeight)
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusCard
                                    )
                                )
                                .background(Tokens.GlassFill)
                        ) {
                            if (detail?.banner != null) {
                                Thumbnail(
                                    detail?.banner,
                                    Modifier.fillMaxSize()
                                )
                            }
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(Tokens.SpaceSm)
                                    .clip(CircleShape)
                                    .background(Tokens.BadgeScrim)
                            ) {
                                Icon(
                                    painterResource(
                                        R.drawable.ic_chevron_down
                                    ),
                                    contentDescription = "Kembali",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(Tokens.IconSizeSmall)
                                        .graphicsLayer {
                                            rotationZ = 90f
                                        }
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.align(
                                Alignment.BottomCenter
                            )
                        ) {
                            ChannelAvatar(
                                name, avatar,
                                Tokens.ChannelAvatarSize
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.padding(
                            top = Tokens.SpaceSm
                        ),
                        horizontalAlignment =
                            Alignment.CenterHorizontally
                    ) {
                        Text(
                            name,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subs = detail?.subscriberCount ?: -1
                        if (subs >= 0) {
                            Text(
                                "${formatCount(subs)} subscriber",
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta
                            )
                        }
                        if (!detail?.description.isNullOrBlank()) {
                            Spacer(Modifier.height(Tokens.SpaceSm))
                            Text(
                                detail?.description ?: "",
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta,
                                maxLines = if (descExpanded) {
                                    Int.MAX_VALUE
                                } else {
                                    2
                                },
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        descExpanded = !descExpanded
                                    }
                                    .padding(
                                        horizontal = Tokens.SpaceLg
                                    )
                            )
                        }
                        Spacer(Modifier.height(Tokens.SpaceMd))
                        // Ikuti LOKAL (bukan subscribe akun).
                        Box(
                            modifier = Modifier
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusPill
                                    )
                                )
                                .background(
                                    if (followed) {
                                        Tokens.GlassFillStrong
                                    } else {
                                        Color.White
                                    }
                                )
                                .border(
                                    Tokens.BorderWidth,
                                    Tokens.GlassBorder,
                                    RoundedCornerShape(
                                        Tokens.RadiusPill
                                    )
                                )
                                .clickable(
                                    enabled = detail != null &&
                                        !followPending
                                ) {
                                    val current = detail
                                        ?: return@clickable
                                    followPending = true
                                    scope.launch {
                                        try {
                                            followed =
                                                withContext(
                                                    Dispatchers.IO
                                                ) {
                                                    LocalDb.toggleFollow(
                                                        current.url,
                                                        current.name,
                                                        current.avatar
                                                    )
                                                }
                                        } finally {
                                            followPending = false
                                        }
                                    }
                                }
                                .padding(
                                    horizontal = Tokens.SpaceXl,
                                    vertical = Tokens.SpaceSm
                                )
                        ) {
                            Text(
                                if (followed) {
                                    "Mengikuti"
                                } else {
                                    "Ikuti"
                                },
                                color = if (followed) {
                                    Tokens.TextPrimary
                                } else {
                                    Color.Black
                                },
                                fontSize = Tokens.TextBody,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "Ikuti lokal di HP ini, bukan subscribe akun",
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextCaption
                        )
                        Spacer(Modifier.height(Tokens.SpaceMd))
                        Row(
                            horizontalArrangement =
                                Arrangement.spacedBy(Tokens.SpaceSm)
                        ) {
                            ChannelTab.entries.forEach { item ->
                                CategoryChip(
                                    label = item.label,
                                    selected = item == tab
                                ) {
                                    tab = item
                                    if (item == ChannelTab.PLAYLIST) {
                                        loadPlaylists()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when {
                loading && detail == null -> item(
                    span = { GridItemSpan(2) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Tokens.SpaceLg),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(Tokens.IconSizeSmall),
                            color = Tokens.Accent,
                            strokeWidth = Tokens.SpaceXs
                        )
                        Spacer(Modifier.width(Tokens.SpaceSm))
                        Text(
                            "Memuat channel…",
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextBody
                        )
                    }
                }
                tab == ChannelTab.VIDEO && error != null &&
                    videos.isEmpty() -> item(
                    span = { GridItemSpan(2) }
                ) {
                    ErrorRetry(error ?: "") { load(true) }
                }
                tab == ChannelTab.VIDEO && videos.isEmpty() ->
                    item(span = { GridItemSpan(2) }) {
                        EmptyText("Channel ini belum punya video.")
                    }
                tab == ChannelTab.PLAYLIST && detail == null &&
                    error != null -> item(
                    span = { GridItemSpan(2) }
                ) {
                    ErrorRetry(error ?: "") { load(true) }
                }
                tab == ChannelTab.PLAYLIST &&
                    playlistsError != null -> item(
                    span = { GridItemSpan(2) }
                ) {
                    ErrorRetry(playlistsError ?: "") {
                        playlists = null
                        loadPlaylists()
                    }
                }
                tab == ChannelTab.PLAYLIST && playlists == null ->
                    item(span = { GridItemSpan(2) }) {
                        EmptyText("Memuat playlist…")
                    }
                tab == ChannelTab.PLAYLIST &&
                    playlists?.isEmpty() == true -> item(
                    span = { GridItemSpan(2) }
                ) {
                    EmptyText("Channel ini tidak punya playlist.")
                }
                tab == ChannelTab.VIDEO -> items(
                    videos, key = { it.url }
                ) { video ->
                    ChannelVideoCard(video) {
                        onOpenVideo(
                            video,
                            videos.filter { it.url != video.url }
                        )
                    }
                }
                else -> items(
                    playlists ?: emptyList(), key = { it.url }
                ) { playlist ->
                    PlaylistCard(playlist) {
                        onOpenPlaylist(playlist)
                    }
                }
            }

            if (loadingMore || loadingPlaylists) {
                item(span = { GridItemSpan(2) }) {
                    EmptyText("Memuat lagi…")
                }
            }
            if (moreError != null) {
                item(span = { GridItemSpan(2) }) {
                    ErrorRetry(moreError ?: "") { loadMore() }
                }
            }
            item(span = { GridItemSpan(2) }) {
                Spacer(Modifier.height(Tokens.BottomClearance))
            }
        }
    }
}


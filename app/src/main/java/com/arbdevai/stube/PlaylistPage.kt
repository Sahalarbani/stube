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


/**
 * Halaman detail playlist: header, Putar semua + Acak, daftar
 * urutan asli bernomor. Antrean playlist manual (tidak
 * di-rerank); pemanggil yang memegang antreannya.
 */
@Composable
fun PlaylistPage(
    item: PlaylistItem,
    // false = tertutup channel di atasnya: pagination berhenti.
    active: Boolean,
    onBack: () -> Unit,
    onPlay: (PlaylistDetail, List<VideoItem>, Int) -> Unit,
    onChannelClick: (ChannelTarget) -> Unit
) {
    val scope = rememberCoroutineScope()
    var detail by remember(item.url) {
        mutableStateOf<PlaylistDetail?>(null)
    }
    var videos by remember(item.url) {
        mutableStateOf<List<VideoItem>>(emptyList())
    }
    var loading by remember(item.url) { mutableStateOf(true) }
    var error by remember(item.url) { mutableStateOf<String?>(null) }
    var loadingMore by remember(item.url) { mutableStateOf(false) }
    var loadingMoreOwner by remember(item.url) {
        mutableIntStateOf(-1)
    }
    var moreError by remember(item.url) {
        mutableStateOf<String?>(null)
    }
    val listState = remember(item.url) { LazyListState() }
    var generation by remember(item.url) { mutableIntStateOf(0) }

    fun load() {
        val gen = ++generation
        loadingMore = false
        loadingMoreOwner = -1
        scope.launch {
            loading = true
            error = null
            try {
                val fresh = ChannelRepo.playlist(item.url)
                if (gen != generation) return@launch
                detail = fresh
                videos = fresh.videos
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation) {
                    error = e.message ?: "Playlist gagal dimuat."
                }
            } finally {
                if (gen == generation) loading = false
            }
        }
    }

    LaunchedEffect(item.url) { load() }

    fun loadMore() {
        val current = detail ?: return
        if (current.nextPage == null) return
        if (loadingMore && loadingMoreOwner == generation) return
        val gen = generation
        loadingMore = true
        loadingMoreOwner = gen
        moreError = null
        scope.launch {
            try {
                val (items, next) =
                    ChannelRepo.morePlaylistVideos(current)
                if (gen != generation) return@launch
                val merged = (videos + items).distinctBy { it.url }
                val grew = merged.size > videos.size
                videos = merged
                detail = current.copy(
                    nextPage = if (grew) next else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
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

    LaunchedEffect(listState, detail, active) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull()?.index ?: 0
        }.collect { last ->
            if (!active) return@collect
            val total = listState.layoutInfo.totalItemsCount
            if (detail?.nextPage != null && total > 0 &&
                last >= total - 4
            ) {
                loadMore()
            }
        }
    }

    val current = detail
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Tokens.BackgroundBrush),
        contentPadding = PaddingValues(
            horizontal = Tokens.ScreenMargin,
            vertical = Tokens.SpaceXs
        ),
        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceSm)
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.ic_chevron_down),
                            contentDescription = "Kembali",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier.size(Tokens.IconSize)
                                .graphicsLayer { rotationZ = 90f }
                        )
                    }
                    Text(
                        "Playlist",
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextTitle,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(Tokens.RadiusCard))
                        .background(Tokens.ThumbPlaceholder)
                ) {
                    Thumbnail(
                        current?.thumbnail ?: item.thumbnail,
                        Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.height(Tokens.SpaceMd))
                Text(
                    current?.title ?: item.title,
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextTitle,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val count = current?.streamCount ?: item.streamCount
                val uploader = current?.uploader
                    ?.ifBlank { item.uploader } ?: item.uploader
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable {
                            onChannelClick(
                                ChannelTarget(
                                    name = uploader,
                                    avatar = current?.uploaderAvatar,
                                    url = current?.uploaderUrl
                                        ?: item.uploaderUrl,
                                    sourceVideoUrl =
                                        videos.firstOrNull()?.url
                                )
                            )
                        }
                        .padding(vertical = Tokens.SpaceSm)
                ) {
                    ChannelAvatar(
                        uploader,
                        current?.uploaderAvatar,
                        Tokens.AvatarSizeSmall
                    )
                    Spacer(Modifier.width(Tokens.SpaceSm))
                    Text(
                        buildString {
                            append(uploader)
                            if (count > 0) {
                                append("  •  $count video")
                            }
                        },
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!current?.description.isNullOrBlank()) {
                    Text(
                        current?.description ?: "",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextMeta,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(Tokens.SpaceSm))
                }
                if (videos.isNotEmpty() && current != null) {
                    Row(
                        horizontalArrangement =
                            Arrangement.spacedBy(Tokens.SpaceSm)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusPill
                                    )
                                )
                                .background(Tokens.Accent)
                                .clickable {
                                    onPlay(current, videos, 0)
                                }
                                .padding(
                                    vertical = Tokens.SpaceMd
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Putar semua",
                                color = Color.White,
                                fontSize = Tokens.TextBody,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusPill
                                    )
                                )
                                .background(Tokens.GlassFill)
                                .border(
                                    Tokens.BorderWidth,
                                    Tokens.GlassBorder,
                                    RoundedCornerShape(
                                        Tokens.RadiusPill
                                    )
                                )
                                .clickable {
                                    // Shuffle sekali: urutan acak
                                    // tanpa ulang sampai habis.
                                    onPlay(
                                        current,
                                        videos.shuffled(),
                                        0
                                    )
                                }
                                .padding(
                                    vertical = Tokens.SpaceMd
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Acak",
                                color = Tokens.TextPrimary,
                                fontSize = Tokens.TextBody,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        when {
            loading -> item { EmptyText("Memuat playlist…") }
            error != null -> item {
                ErrorRetry(error ?: "") { load() }
            }
            videos.isEmpty() -> item {
                EmptyText("Playlist ini kosong.")
            }
            else -> itemsIndexed(
                videos, key = { _, video -> video.url }
            ) { index, video ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            current?.let {
                                onPlay(it, videos, index)
                            }
                        }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}",
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextMeta,
                            modifier = Modifier.width(Tokens.SpaceXl),
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .width(Tokens.PlaylistThumbWidth)
                                .aspectRatio(16f / 9f)
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusThumb
                                    )
                                )
                                .background(Tokens.ThumbPlaceholder)
                        ) {
                            Thumbnail(
                                video.thumbnail,
                                Modifier.fillMaxSize()
                            )
                            if (video.durationSec > 0) {
                                DurationBadge(
                                    formatDuration(video.durationSec),
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(Tokens.SpaceXs)
                                )
                            }
                        }
                        Spacer(Modifier.width(Tokens.SpaceMd))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                video.title,
                                color = Tokens.TextPrimary,
                                fontSize = Tokens.TextMeta,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(Tokens.SpaceXs))
                            Text(
                                video.uploader,
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextCaption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        if (loadingMore) {
            item { EmptyText("Memuat lagi…") }
        }
        if (moreError != null) {
            item { ErrorRetry(moreError ?: "") { loadMore() } }
        }
        item { Spacer(Modifier.height(Tokens.BottomClearance)) }
    }
}

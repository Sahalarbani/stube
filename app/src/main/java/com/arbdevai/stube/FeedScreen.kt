package com.arbdevai.stube

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.util.Rational
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/**
 * Layer Beranda/Riwayat/Profil/Search/Channel/Playlist.
 * Membaca field STubeHolder langsung: perubahan feed
 * menginvalidasi layer ini saja, bukan root/player.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun androidx.compose.foundation.layout.BoxScope.HomeLayer(
    holder: STubeHolder,
    playerMode: PlayerMode,
    homeListState: LazyListState
) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Halaman pencarian punya search bar sendiri; header
            // global disembunyikan saat terbuka agar tidak dobel
            // (koreksi HP user 17:17).
            if (!holder.fullscreen && !holder.searchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = Tokens.ScreenMargin,
                            vertical = Tokens.SpaceMd
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "STube",
                        fontSize = Tokens.TextLogo,
                        fontWeight = FontWeight.Bold,
                        color = Tokens.Accent
                    )
                    Spacer(Modifier.width(Tokens.SpaceMd))
                    // Pill pencarian hanya tombol membuka halaman
                    // pencarian sendiri; header bersih tanpa tombol
                    // Cek holder.update (pindah ke Profil > Pengaturan).
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(Tokens.RadiusPill))
                            .background(Tokens.GlassFill)
                            .border(
                                Tokens.BorderWidth,
                                Tokens.GlassBorder,
                                RoundedCornerShape(Tokens.RadiusPill)
                            )
                            .clickable { holder.searchOpen = true }
                            .padding(
                                horizontal = Tokens.SpaceLg,
                                vertical = Tokens.SpaceMd
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            holder.query.ifBlank { "Cari video" },
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextBody,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "Buka pencarian",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier.size(Tokens.IconSize)
                        )
                    }
                }
                if (holder.tab == AppTab.BERANDA && !holder.searchOpen) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Tokens.ScreenMargin),
                    horizontalArrangement = Arrangement.spacedBy(Tokens.SpaceSm)
                ) {
                    items(Categories, key = { it.label }) { item ->
                        CategoryChip(
                            label = item.label,
                            selected = item == holder.category
                        ) {
                            holder.category = item
                            holder.query = ""
                            holder.loadCategory(item)
                        }
                    }
                }
                Spacer(Modifier.height(Tokens.SpaceMd))
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                // Satu WebView bersama tetap hidup setelah holder.tab web
                // pertama dibuka (sesi + halaman tidak hilang saat
                // mampir ke Beranda), ditutup lapisan Beranda yang
                // opak saat tidak terlihat dan di-pause di dalamnya.
                if (holder.webOpened) {
                    WebFeedScreen(
                        targetUrl = (holder.tab.webUrl ?: holder.lastWebTab.webUrl) ?: WEB_TAB_SARAN,
                        visible = holder.tab.webUrl != null && !holder.searchOpen,
                        reloadSignal = holder.webReloadSignal,
                        paused = playerMode == PlayerMode.EXPANDED,
                        backEnabled = holder.tab.webUrl != null &&
                            !holder.searchOpen &&
                            holder.channelTarget == null &&
                            holder.playlistItem == null &&
                            !holder.channelResolving &&
                            holder.channelError == null &&
                            holder.settingsOpen.not() &&
                            holder.update == null &&
                            holder.updateCheckStatus == null &&
                            playerMode != PlayerMode.EXPANDED,
                        onWatchVideo = { holder.openVideoId(it) },
                        onExit = { holder.tab = AppTab.BERANDA },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                // Gear Pengaturan melayang kecil
                                // di Profil, tidak lagi kartu
                                // besar yang makan ruang atas.
                                top = Tokens.SpaceXs,
                                bottom = Tokens.NavClearance
                            )
                    )
                }
                if (holder.tab == AppTab.BERANDA && !holder.searchOpen &&
                    holder.channelTarget == null && holder.playlistItem == null &&
                    playerMode != PlayerMode.EXPANDED) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Tokens.BackgroundBrush)
                ) {
                // Pull-to-refresh seperti YouTube: tarik ke
                // bawah saat daftar di paling atas (temuan HP
                // 2026-12-23 19:00 feed tidak bisa refresh).
                PullToRefreshBox(
                    isRefreshing = holder.feedRefreshing,
                    onRefresh = { holder.refreshFeed() },
                    modifier = Modifier.fillMaxSize()
                ) {
                when {
                    holder.loading -> SkeletonList()
                    // Error/kosong tetap LazyColumn agar
                    // pull-to-refresh bekerja juga di keadaan ini,
                    // bukan hanya daftar berisi.
                    holder.error != null -> LazyColumn(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillParentMaxSize()
                                    .padding(Tokens.SpaceLg),
                                verticalArrangement =
                                    Arrangement.Center,
                                horizontalAlignment =
                                    Alignment.CenterHorizontally
                            ) {
                                Text(
                                    holder.error ?: "",
                                    color = Tokens.TextPrimary,
                                    fontSize = Tokens.TextBody
                                )
                                TextButton(onClick = {
                                    holder.refreshFeed()
                                }) {
                                    Text(
                                        "Coba lagi",
                                        color = Tokens.Accent
                                    )
                                }
                            }
                        }
                    }
                    holder.videos.isEmpty() -> LazyColumn(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Box(
                                modifier =
                                    Modifier.fillParentMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Tidak ada video ditemukan",
                                    color = Tokens.TextSecondary,
                                    fontSize = Tokens.TextBody
                                )
                            }
                        }
                    }
                    else -> {
                    val nearFeedEnd by remember(
                        homeListState, holder.videos.size, holder.feedReserve.size
                    ) {
                        derivedStateOf {
                            val info = homeListState.layoutInfo
                            val last = info.visibleItemsInfo
                                .lastOrNull()?.index ?: -1
                            holder.feedReserve.isNotEmpty() &&
                                info.totalItemsCount > 0 &&
                                last >= info.totalItemsCount - 6
                        }
                    }
                    LaunchedEffect(nearFeedEnd, holder.feedReserve) {
                        if (nearFeedEnd && holder.feedReserve.isNotEmpty()) {
                            val append = holder.feedReserve.take(
                                FeedVariantLimits.DISPLAY_SIZE
                            )
                            val shownUrls = holder.videos.map { it.url }.toSet()
                            val fresh = append.filter {
                                it.url !in shownUrls
                            }
                            holder.feedReserve = holder.feedReserve.drop(append.size)
                            if (fresh.isNotEmpty()) {
                                holder.videos = holder.videos + fresh
                                holder.recordImpressionsOncePerSession(fresh)
                                Log.i(
                                    "STubeFeed",
                                    "append reserve +" + fresh.size +
                                        " tampil=" + holder.videos.size +
                                        " sisaReserve=" +
                                        holder.feedReserve.size
                                )
                            }
                        }
                    }
                    LazyColumn(
                        state = homeListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = Tokens.ScreenMargin,
                            vertical = Tokens.SpaceXs
                        ),
                        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
                    ) {
                        if (holder.feedNotice != null) {
                            item {
                                Row(
                                    verticalAlignment =
                                        Alignment.CenterVertically
                                ) {
                                    Text(
                                        holder.feedNotice ?: "",
                                        color = Tokens.TextSecondary,
                                        fontSize = Tokens.TextBody,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        holder.loadCategory(holder.category)
                                    }) {
                                        Text(
                                            "Coba lagi",
                                            color = Tokens.Accent
                                        )
                                    }
                                }
                            }
                        }
                        items(holder.videos, key = { it.url }) { video ->
                            VideoCard(
                                video = video,
                                onClick = { holder.openFromList(video) },
                                onChannelClick = {
                                    holder.openChannelOf(video)
                                },
                                onNotInterested = {
                                    holder.videos = holder.videos.filter { item ->
                                        item.url != video.url
                                    }
                                    holder.feedReserve = holder.feedReserve.filter {
                                        item -> item.url != video.url
                                    }
                                    val queuePos = holder.queue
                                        .indexOfFirst { item ->
                                            item.url == video.url
                                        }
                                    if (queuePos > 0) {
                                        holder.queue = holder.queue.filterIndexed {
                                                index, item ->
                                            index == 0 ||
                                                item.url != video.url
                                        }
                                        if (queuePos <=
                                            holder.queueDisplayCount
                                        ) {
                                            holder.queueDisplayCount--
                                        }
                                        holder.currentVideo?.let { current ->
                                            PlayerController.syncQueue(
                                                currentUrl = current.url,
                                                upcoming = holder.queue.drop(1),
                                                holder.autoplay = holder.autoplay
                                            )
                                        }
                                    }
                                    holder.scope.launch(Dispatchers.IO) {
                                        LocalDb.recordNotInterested(video)
                                    }
                                }
                            )
                        }
                        item { Spacer(Modifier.height(Tokens.BottomClearance)) }
                    }
                    }
                }
                }
                }
                }
                if (holder.tab == AppTab.RIWAYAT && !holder.searchOpen &&
                    holder.channelTarget == null && holder.playlistItem == null &&
                    playerMode != PlayerMode.EXPANDED) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Tokens.BackgroundBrush)
                ) {
                    PullToRefreshBox(
                        isRefreshing = holder.historyRefreshing,
                        onRefresh = {
                            holder.historyRefreshing = true
                            holder.refreshHistory {
                                holder.historyRefreshing = false
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                    HistoryPage(
                        records = holder.historyRecords,
                        onOpen = { record ->
                            val picked = record.toVideoItem()
                            val rest = holder.historyRecords
                                .map { rec -> rec.toVideoItem() }
                                .filter { it.url != picked.url }
                            holder.open(picked, PlaySource.HISTORY, rest)
                        },
                        onDelete = { record ->
                            holder.scope.launch(Dispatchers.IO) {
                                LocalDb.deleteHistoryItem(record.videoId)
                                holder.refreshHistory()
                            }
                        },
                        onClearAll = {
                            holder.scope.launch(Dispatchers.IO) {
                                LocalDb.clearHistory()
                                holder.refreshHistory()
                            }
                        },
                        onChannelClick = { record ->
                            holder.openChannel(
                                ChannelTarget(
                                    name = record.uploader,
                                    avatar = record.uploaderAvatar,
                                    url = record.uploaderUrl,
                                    sourceVideoUrl = record.url
                                )
                            )
                        }
                    )
                    }
                }
                }
                if (holder.tab == AppTab.PROFIL && !holder.searchOpen) {
                    // Cukup ikon gear kecil melayang (koreksi HP
                    // 17:17); isi Pengaturan (versi + Cek holder.update)
                    // di dialog, bukan kartu teks memenuhi layar.
                    IconButton(
                        onClick = { holder.settingsOpen = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(
                                horizontal = Tokens.ScreenMargin,
                                vertical = Tokens.SpaceSm
                            )
                            .clip(CircleShape)
                            .background(Tokens.GlassFillStrong)
                            .border(
                                Tokens.BorderWidth,
                                Tokens.GlassBorder,
                                CircleShape
                            )
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_settings),
                            contentDescription = "Pengaturan",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier
                                .size(Tokens.IconSizeSmall)
                        )
                    }
                }
                if (holder.searchOpen) {
                    SearchPage(
                        holder.query = holder.query,
                        holder.suggestions = holder.suggestions,
                        history = holder.searchHistory,
                        onQueryChange = { holder.query = it },
                        onSearch = { holder.submitSearch() },
                        onPick = { holder.submitSearch(it) },
                        onClearQuery = { holder.query = "" },
                        onDeleteHistoryItem = { item ->
                            holder.searchHistory = holder.searchHistory
                                .filter { it != item }
                            SearchHistoryStore.save(
                                holder.context, holder.searchHistory
                            )
                        },
                        onClearHistory = {
                            holder.searchHistory = emptyList()
                            SearchHistoryStore.save(
                                holder.context, emptyList()
                            )
                        },
                        onClose = { holder.searchOpen = false }
                    )
                }
            }
        }

        // Halaman channel/playlist di atas holder.tab; ExpandedPlayer
        // dan MiniPlayer dirender sesudahnya = selalu di atas.
        // ChannelPage tetap ter-compose di bawah PlaylistPage
        // (holder.tab/scroll/pagination tidak dibuang); channel dari
        // playlist jadi lapisan di atasnya. key menjaga state
        // saat urutan lapisan bertukar.
        val channelLayer: @Composable () -> Unit = {
            val activeChannel = holder.channelTarget
            val activeChannelUrl = holder.channelResolvedUrl
            if (activeChannel != null && activeChannelUrl != null) {
                key(activeChannelUrl) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null
                            ) {}
                    ) {
                        ChannelPage(
                            target = activeChannel,
                            resolvedUrl = activeChannelUrl,
                            active = holder.playlistItem == null ||
                                holder.channelAbovePlaylist,
                            onBack = {
                                holder.channelTarget = null
                                holder.channelResolvedUrl = null
                                holder.channelAbovePlaylist = false
                            },
                            onOpenVideo = { video, rest ->
                                holder.open(video, PlaySource.MANUAL, rest)
                            },
                            onOpenPlaylist = {
                                holder.channelAbovePlaylist = false
                                holder.playlistItem = it
                            }
                        )
                    }
                }
            }
        }
        val playlistLayer: @Composable () -> Unit = {
            val activePlaylist = holder.playlistItem
            if (activePlaylist != null) {
                key(activePlaylist.url) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null
                            ) {}
                    ) {
                        PlaylistPage(
                            item = activePlaylist,
                            active = holder.channelTarget == null ||
                                !holder.channelAbovePlaylist,
                            onBack = { holder.playlistItem = null },
                            onPlay = { detail, order, index ->
                                holder.playPlaylist(detail, order, index)
                            },
                            onChannelClick = { target ->
                                holder.openChannel(
                                    target,
                                    abovePlaylist = true
                                )
                            }
                        )
                    }
                }
            }
        }
        if (holder.channelAbovePlaylist) {
            playlistLayer()
            channelLayer()
        } else {
            channelLayer()
            playlistLayer()
        }
        if (holder.channelResolving) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(Tokens.RadiusPill))
                    .background(Tokens.GlassFillStrong)
                    .border(
                        Tokens.BorderWidth,
                        Tokens.GlassBorder,
                        RoundedCornerShape(Tokens.RadiusPill)
                    )
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceMd
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Tokens.IconSizeSmall),
                    color = Tokens.Accent,
                    strokeWidth = Tokens.SpaceXs
                )
                Spacer(Modifier.width(Tokens.SpaceSm))
                Text(
                    "Membuka channel…",
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody
                )
            }
        }
        if (holder.channelError != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.BottomClearance
                    )
                    .clip(RoundedCornerShape(Tokens.RadiusThumb))
                    .background(Tokens.GlassFillStrong)
                    .border(
                        Tokens.BorderWidth,
                        Tokens.Error,
                        RoundedCornerShape(Tokens.RadiusThumb)
                    )
                    .padding(Tokens.SpaceMd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    holder.channelError ?: "",
                    color = Tokens.Error,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { holder.channelError = null }) {
                    Text("Tutup", color = Tokens.Accent)
                }
            }
        }

}

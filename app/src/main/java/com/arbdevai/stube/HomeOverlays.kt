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


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.HomeOverlays(holder: STubeHolder, playerMode: PlayerMode) {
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
        query = holder.query,
        suggestions = holder.suggestions,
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

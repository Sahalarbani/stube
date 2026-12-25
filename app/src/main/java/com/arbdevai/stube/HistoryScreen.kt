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
import okhttp3.OkHttpClient

fun WatchRecord.toVideoItem(): VideoItem = VideoItem(
    url = url,
    title = title,
    uploader = uploader,
    durationSec = durationSec,
    viewCount = 0,
    thumbnail = thumbnail,
    uploaderAvatar = uploaderAvatar,
    uploaderUrl = uploaderUrl
)

/**
 * Halaman tab Riwayat: riwayat lokal STube + lanjutkan menonton
 * (database lokal, bukan history akun YouTube; v0.7.1 permintaan
 * user, dipindah dari atas feed Beranda). Kartu vertikal dengan bar
 * progres posisi terakhir; tap = putar lagi lanjut dari posisi itu,
 * x = hapus satu, Hapus riwayat = semua + sinyal selera lokal.
 */
@Composable
fun HistoryPage(
    records: List<WatchRecord>,
    onOpen: (WatchRecord) -> Unit,
    onDelete: (WatchRecord) -> Unit,
    onClearAll: () -> Unit,
    onChannelClick: (WatchRecord) -> Unit = {}
) {
    if (records.isEmpty()) {
        // LazyColumn agar pull-to-refresh Riwayat bekerja
        // juga saat kosong.
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
        Column(
            modifier = Modifier
                .fillParentMaxSize()
                .padding(Tokens.SpaceLg),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "Belum ada tontonan",
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextTitle,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Tokens.SpaceSm))
            Text(
                "Video yang kamu putar di STube akan muncul di sini " +
                    "dan bisa dilanjutkan dari posisi terakhir.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody
            )
        }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Tokens.ScreenMargin,
            vertical = Tokens.SpaceXs
        ),
        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
    ) {
        item(key = "riwayat-judul") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (records.any { it.resumable }) {
                        "Lanjutkan menonton"
                    } else {
                        "Riwayat lokal"
                    },
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextTitle,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClearAll) {
                    Text(
                        "Hapus riwayat",
                        color = Tokens.Accent,
                        fontSize = Tokens.TextMeta
                    )
                }
            }
        }
        items(records, key = { it.videoId }) { record ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(record) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(Tokens.RadiusThumb))
                        .background(Tokens.ThumbPlaceholder)
                ) {
                    Thumbnail(record.thumbnail, Modifier.fillMaxSize())
                    if (record.durationSec > 0) {
                        DurationBadge(
                            formatDuration(record.durationSec),
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(Tokens.SpaceSm)
                        )
                    }
                    if (record.progressFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(record.progressFraction)
                                .height(Tokens.ProgressHeight)
                                .background(Tokens.Accent)
                        )
                    }
                }
                Row(
                    modifier = Modifier.padding(
                        top = Tokens.SpaceMd,
                        start = Tokens.SpaceXs,
                        end = Tokens.SpaceXs,
                        bottom = Tokens.SpaceXs
                    ),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier.clickable {
                            onChannelClick(record)
                        }
                    ) {
                        ChannelAvatar(
                            record.uploader,
                            record.uploaderAvatar,
                            Tokens.AvatarSize
                        )
                    }
                    Spacer(Modifier.width(Tokens.SpaceMd))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            record.title,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(Tokens.SpaceXs))
                        Text(
                            record.uploader,
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextMeta,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                onChannelClick(record)
                            }
                        )
                    }
                    IconButton(onClick = { onDelete(record) }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Hapus dari riwayat",
                            tint = Tokens.TextSecondary,
                            modifier = Modifier.size(Tokens.IconSizeSmall)
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Tokens.BottomClearance)) }
    }
}


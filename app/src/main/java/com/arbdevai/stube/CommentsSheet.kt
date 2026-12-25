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


/**
 * Sheet semua komentar: overlay sendiri (bukan
 * ModalBottomSheet) agar back mengikuti matriks BackPolicy
 * (CLOSE_PLAYER_SHEET) dan video tetap terlihat di atas
 * seperti YouTube ori. Scrim ketuk / geser header ke bawah
 * / tombol tutup / back = tutup. Pagination scroll dekat
 * bawah, satu request, dedup id, error baris Coba lagi.
 */
@Composable
fun CommentsSheet(
    data: CommentsData?,
    loading: Boolean,
    error: String?,
    loadingMore: Boolean,
    moreError: Boolean,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onRetryMore: () -> Unit,
    onLoadMore: () -> Unit,
    onSeek: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
                ?.index ?: 0
            info.totalItemsCount > 0 &&
                last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(
        nearEnd, data?.items?.size, data?.nextPage,
        loadingMore, moreError
    ) {
        if (nearEnd) onLoadMore()
    }
    var dragDownPx by remember { mutableStateOf(0f) }
    val density = LocalDensity.current
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Tokens.ControlScrim)
                .clickable { onClose() }
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .graphicsLayer {
                    translationY = dragDownPx.coerceAtLeast(0f)
                }
                .clip(
                    RoundedCornerShape(
                        topStart = Tokens.RadiusCard,
                        topEnd = Tokens.RadiusCard
                    )
                )
                .background(Tokens.Surface)
                .border(
                    Tokens.BorderWidth, Tokens.GlassBorder,
                    RoundedCornerShape(
                        topStart = Tokens.RadiusCard,
                        topEnd = Tokens.RadiusCard
                    )
                )
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragDownPx > with(density) {
                                        Tokens.SwipeDownThreshold
                                            .toPx()
                                    }
                                ) {
                                    onClose()
                                }
                                dragDownPx = 0f
                            },
                            onDragCancel = { dragDownPx = 0f }
                        ) { change, dragAmount ->
                            if (dragAmount > 0 ||
                                dragDownPx > 0
                            ) {
                                change.consume()
                                dragDownPx = (dragDownPx +
                                    dragAmount).coerceAtLeast(0f)
                            }
                        }
                    }
                    .padding(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceMd
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(Tokens.SpaceXl)
                        .height(Tokens.SpaceXs)
                        .clip(
                            RoundedCornerShape(Tokens.RadiusPill)
                        )
                        .background(Tokens.TrackInactive)
                )
                Spacer(Modifier.height(Tokens.SpaceSm))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        buildString {
                            append("Komentar")
                            if (data != null && data.count > 0) {
                                append("  ")
                                append(
                                    formatCount(
                                        data.count.toLong()
                                    )
                                )
                            }
                        },
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextBody,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(Tokens.OverlayButtonSize)
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Tutup komentar",
                            tint = Tokens.TextPrimary,
                            modifier = Modifier
                                .size(Tokens.IconSize)
                        )
                    }
                }
            }
            when {
                data?.disabled == true -> Text(
                    "Komentar dinonaktifkan untuk video ini.",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier.padding(Tokens.SpaceLg)
                )
                data == null && error != null -> Column(
                    modifier = Modifier.padding(Tokens.SpaceLg)
                ) {
                    Text(
                        error,
                        color = Tokens.Error,
                        fontSize = Tokens.TextMeta
                    )
                    TextButton(onClick = onRetry) {
                        Text("Coba lagi", color = Tokens.Accent)
                    }
                }
                data == null -> Row(
                    modifier = Modifier.padding(Tokens.SpaceLg),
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
                        "Memuat komentar\u2026",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextMeta
                    )
                }
                data.items.isEmpty() -> Text(
                    "Belum ada komentar.",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier.padding(Tokens.SpaceLg)
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        horizontal = Tokens.SpaceLg,
                        vertical = Tokens.SpaceSm
                    ),
                    verticalArrangement =
                        Arrangement.spacedBy(Tokens.SpaceMd)
                ) {
                    items(data.items, key = { it.id }) { item ->
                        CommentRow(item, onSeek)
                    }
                    if (loadingMore) {
                        item {
                            Text(
                                "Memuat komentar berikut\u2026",
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta
                            )
                        }
                    }
                    if (moreError) {
                        item {
                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    "Komentar berikut gagal " +
                                        "dimuat.",
                                    color = Tokens.Error,
                                    fontSize = Tokens.TextMeta,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRetryMore) {
                                    Text(
                                        "Coba lagi",
                                        color = Tokens.Accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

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


@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.PlayerBelow(
    state: PlayerUiState, commentsData: CommentsData?,
    commentsLoading: Boolean, commentsError: String?,
    openErrorState: OpenErrorState, autoplay: Boolean,
    queueMode: QueueMode, queueNotice: String?,
    queueBuilding: Boolean, manualQueueTitle: String?,
    upNext: List<VideoItem>, onChannelClick: () -> Unit,
    onCommentsOpenChange: (Boolean) -> Unit,
    onToggleAutoplay: () -> Unit, onBackground: () -> Unit,
    onQueueModeChange: (QueueMode) -> Unit,
    onRetryQueue: () -> Unit, onOpenNext: (VideoItem) -> Unit,
    onOpenNextChannel: (VideoItem) -> Unit,
    loadComments: (Boolean) -> Unit, loadMoreComments: () -> Unit
) {
    val context = LocalContext.current
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                horizontal = Tokens.ScreenMargin,
                vertical = Tokens.SpaceXs
            ),
            verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
        ) {
            item {
                Column {
                    Text(
                        state.title,
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextTitle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(Tokens.SpaceSm))
                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            onChannelClick()
                        }
                    ) {
                        ChannelAvatar(
                            state.uploader,
                            state.uploaderAvatar,
                            Tokens.AvatarSizeSmall
                        )
                        Spacer(Modifier.width(Tokens.SpaceSm))
                        Text(
                            buildString {
                                append(state.uploader)
                                if (state.viewCount > 0) {
                                    append("  •  ")
                                    append(formatCount(state.viewCount))
                                    append(" x ditonton")
                                }
                                append("  •  ekstraksi ")
                                append(state.extractionMs)
                                append(" ms")
                            },
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextMeta,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DescriptionBlock(state)
                    CommentsPreviewCard(
                        data = commentsData,
                        loading = commentsLoading,
                        error = commentsError
                    ) {
                            if (commentsData == null &&
                                !commentsLoading
                            ) {
                                loadComments(
                                    commentsError != null
                                )
                            }
                            onCommentsOpenChange(true)
                        }
                    val openError = openErrorState.message
                    if (openError != null) {
                        Spacer(Modifier.height(Tokens.SpaceMd))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(
                                    RoundedCornerShape(
                                        Tokens.RadiusThumb
                                    )
                                )
                                .background(Tokens.GlassFill)
                                .border(
                                    Tokens.BorderWidth,
                                    Tokens.Error,
                                    RoundedCornerShape(
                                        Tokens.RadiusThumb
                                    )
                                )
                                .padding(Tokens.SpaceMd),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                openError,
                                color = Tokens.Error,
                                fontSize = Tokens.TextMeta,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                openErrorState.clear()
                                PlayerController.replay()
                            }) {
                                Text("Putar lagi", color = Tokens.Accent)
                            }
                            TextButton(onClick = {
                                openErrorState.clear()
                            }) {
                                Text("Tutup", color = Tokens.Accent)
                            }
                        }
                    }
                    Spacer(Modifier.height(Tokens.SpaceMd))
                    LazyRow(
                        horizontalArrangement =
                            Arrangement.spacedBy(Tokens.SpaceSm)
                    ) {
                        item {
                            ActionPill(
                                label = "Background",
                                iconRes = R.drawable.ic_headphones
                            ) { onBackground() }
                        }
                        item {
                            ActionPill(
                                label = "Bagikan",
                                iconRes = R.drawable.ic_share
                            ) {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "${state.title}\n${state.url}"
                                    )
                                }
                                context.startActivity(
                                    Intent.createChooser(
                                        send, "Bagikan video"
                                    )
                                )
                            }
                        }
                        item {
                            ActionPill(
                                label = if (autoplay) {
                                    "Autoplay nyala"
                                } else {
                                    "Autoplay mati"
                                }
                            ) { onToggleAutoplay() }
                        }
                        item {
                            ActionPill(
                                label = if (state.liveMode) {
                                    "Mode live nyala"
                                } else {
                                    "Mode live mati"
                                }
                            ) {
                                PlayerController.setLiveMode(
                                    context, !state.liveMode
                                )
                            }
                        }
                    }
                    if (state.notificationPermissionDenied) {
                        Spacer(Modifier.height(Tokens.SpaceSm))
                        Text(
                            "Izin notifikasi mati: panel media " +
                                "di status bar mungkin tidak " +
                                "tampil. Nyalakan di Pengaturan " +
                                "aplikasi STube > Notifikasi.",
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextCaption
                        )
                    }
                }
            }
            // Header Berikutnya + chip mode antrean campuran.
            // Chip selalu tampil agar mode bisa diganti walau
            // antrean sedang dibangun/kosong; pilihan diingat
            // (SharedPreferences) dan langsung me-rerank.
            item {
                Column {
                    Row(
                        verticalAlignment =
                            Alignment.CenterVertically
                    ) {
                        Text(
                            manualQueueTitle ?: "Berikutnya",
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (manualQueueTitle == null) {
                        QueueMode.entries.forEach { mode ->
                            CategoryChip(
                                label = mode.label,
                                selected = mode == queueMode
                            ) { onQueueModeChange(mode) }
                            Spacer(
                                Modifier.width(Tokens.SpaceSm)
                            )
                        }
                        }
                    }
                    if (upNext.isEmpty() && queueBuilding) {
                        Spacer(Modifier.height(Tokens.SpaceSm))
                        Text(
                            "Menyiapkan antrean…",
                            color = Tokens.TextSecondary,
                            fontSize = Tokens.TextMeta
                        )
                    }
                    if (queueNotice != null) {
                        Spacer(Modifier.height(Tokens.SpaceSm))
                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {
                            Text(
                                queueNotice,
                                color = Tokens.TextSecondary,
                                fontSize = Tokens.TextMeta,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRetryQueue) {
                                Text(
                                    "Coba lagi",
                                    color = Tokens.Accent
                                )
                            }
                        }
                    }
                }
            }
            if (upNext.isNotEmpty()) {
                items(upNext, key = { it.url }) { video ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenNext(video) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(Tokens.NextThumbWidth)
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
                                when {
                                    video.isLive -> LiveBadge(
                                        Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(Tokens.SpaceXs)
                                    )
                                    video.durationSec > 0 ->
                                        DurationBadge(
                                            formatDuration(
                                                video.durationSec
                                            ),
                                            Modifier
                                                .align(
                                                    Alignment.BottomEnd
                                                )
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
                                    buildString {
                                        append(video.uploader)
                                        if (video.viewCount > 0) {
                                            append("  •  ")
                                            append(
                                                formatCount(video.viewCount)
                                            )
                                            append(" x ditonton")
                                        }
                                    },
                                    color = Tokens.TextSecondary,
                                    fontSize = Tokens.TextCaption,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable {
                                        onOpenNextChannel(video)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(Tokens.SpaceLg)) }
        }
    }

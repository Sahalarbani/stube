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
fun VideoCard(
    video: VideoItem,
    onClick: () -> Unit,
    onNotInterested: (() -> Unit)? = null,
    onChannelClick: (() -> Unit)? = null
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(Tokens.RadiusThumb))
                .background(Tokens.ThumbPlaceholder)
        ) {
            Thumbnail(video.thumbnail, Modifier.fillMaxSize())
            when {
                video.isLive -> LiveBadge(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(Tokens.SpaceSm)
                )
                video.durationSec > 0 -> DurationBadge(
                    formatDuration(video.durationSec),
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(Tokens.SpaceSm)
                )
            }
        }
        Row(
            modifier = Modifier.padding(
                top = Tokens.SpaceMd,
                start = Tokens.SpaceXs,
                end = Tokens.SpaceXs,
                bottom = Tokens.SpaceXs
            )
        ) {
            Box(
                modifier = if (onChannelClick != null) {
                    Modifier.clickable { onChannelClick() }
                } else {
                    Modifier
                }
            ) {
                ChannelAvatar(
                    video.uploader,
                    video.uploaderAvatar,
                    Tokens.AvatarSize
                )
            }
            Spacer(Modifier.width(Tokens.SpaceMd))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    video.title,
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextBody,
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
                            append(formatCount(video.viewCount))
                            append(" x ditonton")
                        }
                    },
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onChannelClick != null) {
                        Modifier.clickable { onChannelClick() }
                    } else {
                        Modifier
                    }
                )
                if (video.reason != null) {
                    Spacer(Modifier.height(Tokens.SpaceXs))
                    Text(
                        video.reason,
                        color = Tokens.Accent,
                        fontSize = Tokens.TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onNotInterested != null) {
                TextButton(onClick = onNotInterested) {
                    Text(
                        "Tidak tertarik",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextCaption
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelAvatar(
    name: String,
    avatarUrl: String?,
    size: androidx.compose.ui.unit.Dp
) {
    val initial = name.trim().firstOrNull()?.uppercase() ?: "S"
    val color = Tokens.AvatarPalette[
        (name.hashCode() and Int.MAX_VALUE) % Tokens.AvatarPalette.size
    ]
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial,
            color = Color.White,
            fontSize = Tokens.TextBody,
            fontWeight = FontWeight.Bold
        )
        // Avatar asli channel bila extractor memberikannya; inisial
        // berwarna tetap jadi fallback di belakangnya.
        if (avatarUrl != null) {
            Thumbnail(avatarUrl, Modifier.fillMaxSize(), maxPx = 128)
        }
    }
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Text(
        "LIVE",
        color = Color.White,
        fontSize = Tokens.TextBadge,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusBadge))
            .background(Tokens.Accent)
            .padding(horizontal = Tokens.SpaceSm, vertical = Tokens.SpaceXs)
    )
}

@Composable
fun DurationBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        fontSize = Tokens.TextCaption,
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusBadge))
            .background(Tokens.BadgeScrim)
            .padding(horizontal = Tokens.SpaceSm, vertical = Tokens.SpaceXs)
    )
}

@Composable
fun SkeletonList() {
    var elapsedSec by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        val startedAt = System.currentTimeMillis()
        while (true) {
            delay(1_000)
            elapsedSec =
                (System.currentTimeMillis() - startedAt) / 1000
        }
    }
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = Tokens.ScreenMargin,
            vertical = Tokens.SpaceXs
        ),
        verticalArrangement = Arrangement.spacedBy(Tokens.SpaceMd)
    ) {
        item {
            Text(
                if (elapsedSec >= 5) {
                    "Memuat… $elapsedSec detik — jaringan lambat, " +
                        "tetap dicoba."
                } else {
                    "Memuat… $elapsedSec detik"
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody
            )
        }
        items(4) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(Tokens.RadiusThumb))
                        .background(Color.White.copy(alpha = 0.08f * alpha))
                )
                Spacer(Modifier.height(Tokens.SpaceMd))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(Tokens.SpaceLg)
                        .clip(RoundedCornerShape(Tokens.RadiusBadge))
                        .background(Color.White.copy(alpha = 0.10f * alpha))
                )
                Spacer(Modifier.height(Tokens.SpaceSm))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(Tokens.SpaceMd)
                        .clip(RoundedCornerShape(Tokens.RadiusBadge))
                        .background(Color.White.copy(alpha = 0.08f * alpha))
                )
            }
        }
    }
}

@Composable
fun Thumbnail(url: String?, modifier: Modifier = Modifier, maxPx: Int = 640) {
    val context = LocalContext.current
    var bitmap by remember(url) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            ImageCache.load(context, url, maxPx)?.asImageBitmap()
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier = modifier.background(Tokens.ThumbPlaceholder))
    }
}

@Composable
fun PlayerSurface(modifier: Modifier = Modifier) {
    // PlayerView menempel ke MediaController; ExoPlayer asli
    // dimiliki PlaybackService. Controller belum terhubung =
    // permukaan hitam sesaat, bukan player kedua buatan UI.
    val player by PlayerController.playerFlow.collectAsState()
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setBackgroundColor(android.graphics.Color.BLACK)
                this.player = player
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
        modifier = modifier
    )
}

@Composable
fun ActionPill(
    label: String,
    iconRes: Int? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .clickable { onClick() }
            .padding(horizontal = Tokens.SpaceMd, vertical = Tokens.SpaceSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = Tokens.TextPrimary,
                modifier = Modifier.size(Tokens.IconSizeSmall)
            )
            Spacer(Modifier.width(Tokens.SpaceSm))
        }
        Text(
            label,
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextMeta,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Blok deskripsi Rilis C: meta tanggal+like, preview 2 baris,
 * ketuk expand/tutup, timestamp di teks penuh bisa ditekan
 * (seek). Link eksternal teks biasa tahap 1.
 */

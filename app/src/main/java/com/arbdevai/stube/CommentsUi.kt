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
fun DescriptionBlock(state: PlayerUiState) {
    val desc = state.description
    val relatif = DescriptionText.relativeUpload(
        state.uploadDateMs, System.currentTimeMillis()
    )
    if (desc.isNullOrBlank() && relatif == null &&
        state.likeCount < 0
    ) return
    var expanded by remember(state.url) { mutableStateOf(false) }
    var layout by remember(state.url) {
        mutableStateOf<TextLayoutResult?>(null)
    }
    Spacer(Modifier.height(Tokens.SpaceSm))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Tokens.RadiusThumb))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth, Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusThumb)
            )
            .padding(Tokens.SpaceMd)
    ) {
        val meta = listOfNotNull(
            relatif,
            if (state.likeCount >= 0) {
                "\u2665 " + formatCount(state.likeCount)
            } else null
        ).joinToString("  \u2022  ")
        if (meta.isNotEmpty()) {
            Text(
                meta,
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextMeta,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !desc.isNullOrBlank()) {
                        expanded = !expanded
                    }
            )
        }
        if (!desc.isNullOrBlank()) {
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(Tokens.SpaceXs))
            }
            val annotated = remember(desc, expanded, state.durationMs) {
                buildAnnotatedString {
                    append(desc)
                    if (expanded) {
                        DescriptionText.timestamps(desc, state.durationMs).forEach { ts ->
                            addStyle(
                                SpanStyle(color = Tokens.Accent),
                                ts.start, ts.end
                            )
                            addStringAnnotation(
                                "ts", ts.ms.toString(),
                                ts.start, ts.end
                            )
                        }
                    }
                }
            }
            Text(
                annotated,
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout = it },
                modifier = if (expanded) {
                    // Teks penuh HANYA timestamp; toggle lewat
                    // meta + baris Tutup eksplisit (roxmax:
                    // jangan bergantung urutan konsumsi tap).
                    Modifier.pointerInput(desc) {
                        detectTapGestures { pos ->
                            val l = layout ?: return@detectTapGestures
                            val offset = l.getOffsetForPosition(pos)
                            annotated.getStringAnnotations(
                                "ts", offset, offset
                            ).firstOrNull()?.item?.toLongOrNull()
                                ?.let { ts ->
                                    val max = state.durationMs
                                    PlayerController.seekTo(
                                        if (max > 0) {
                                            ts.coerceAtMost(max)
                                        } else ts
                                    )
                                }
                        }
                    }
                } else {
                    Modifier.clickable { expanded = true }
                }
            )
            Text(
                if (expanded) "Tutup" else "\u2026selengkapnya",
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextMeta,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(top = Tokens.SpaceXs)
            )
        }
    }
}

/**
 * Kartu preview komentar Rilis D (pilihan user: seperti
 * YouTube ori): header jumlah (hanya sesudah fetch, API
 * tidak memberi count gratis), komentar teratas 2 baris,
 * ketuk kartu = sheet semua komentar. Keadaan muat/gagal/
 * dinonaktifkan/kosong jujur, kartu tidak pernah mati diam.
 */
@Composable
fun CommentsPreviewCard(
    data: CommentsData?,
    loading: Boolean,
    error: String?,
    onOpen: () -> Unit
) {
    Spacer(Modifier.height(Tokens.SpaceSm))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Tokens.RadiusThumb))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth, Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusThumb)
            )
            .clickable { onOpen() }
            .padding(Tokens.SpaceMd)
    ) {
        Text(
            buildString {
                append("Komentar")
                if (data != null && data.count > 0) {
                    append("  ")
                    append(formatCount(data.count.toLong()))
                }
            },
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextMeta,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(Tokens.SpaceSm))
        val preview = CommentsMerge.preview(data)
        when {
            preview != null -> Row(
                verticalAlignment = Alignment.Top
            ) {
                ChannelAvatar(
                    preview.author, preview.avatar,
                    Tokens.AvatarSizeSmall
                )
                Spacer(Modifier.width(Tokens.SpaceSm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        preview.author,
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextCaption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        preview.text,
                        color = Tokens.TextPrimary,
                        fontSize = Tokens.TextMeta,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            data?.disabled == true -> Text(
                "Komentar dinonaktifkan untuk video ini.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta
            )
            error != null -> Text(
                "Komentar gagal dimuat. Ketuk untuk coba lagi.",
                color = Tokens.Error,
                fontSize = Tokens.TextMeta
            )
            data != null -> Text(
                "Belum ada komentar.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta
            )
            else -> Text(
                if (loading) {
                    "Memuat komentar\u2026"
                } else {
                    "Ketuk untuk melihat komentar."
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextMeta
            )
        }
    }
}

@Composable
fun CommentRow(
    item: CommentItem,
    onSeek: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        ChannelAvatar(
            item.author, item.avatar, Tokens.AvatarSizeSmall
        )
        Spacer(Modifier.width(Tokens.SpaceSm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                buildString {
                    append(item.author)
                    item.textualDate?.let {
                        append("  \u2022  ")
                        append(it)
                    }
                    if (item.edited) append("  (diedit)")
                    if (item.pinned) append("  \u2022  disematkan")
                    if (item.channelOwner) {
                        append("  \u2022  pemilik channel")
                    }
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.text.isNotBlank()) {
                Text(
                    item.text,
                    color = Tokens.TextPrimary,
                    fontSize = Tokens.TextMeta
                )
            }
            val meta = buildString {
                if (item.likeCount > 0) {
                    append("\u2665 ")
                    append(formatCount(item.likeCount.toLong()))
                }
                if (item.heartedByUploader) {
                    if (isNotEmpty()) append("  \u2022  ")
                    append("disukai pembuat")
                }
                if (item.replyCount > 0) {
                    if (isNotEmpty()) append("  \u2022  ")
                    append(formatCount(item.replyCount.toLong()))
                    append(" balasan")
                }
            }
            if (meta.isNotEmpty()) {
                Text(
                    meta,
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextCaption
                )
            }
            if (item.streamPositionSec > 0) {
                Spacer(Modifier.height(Tokens.SpaceXs))
                Text(
                    "\u25b6 " + formatDuration(
                        item.streamPositionSec.toLong()
                    ),
                    color = Tokens.Accent,
                    fontSize = Tokens.TextCaption,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(
                            RoundedCornerShape(Tokens.RadiusPill)
                        )
                        .background(Tokens.GlassFill)
                        .clickable {
                            onSeek(item.streamPositionSec)
                        }
                        .padding(
                            horizontal = Tokens.SpaceSm,
                            vertical = Tokens.SpaceXs
                        )
                )
            }
        }
    }
}

/**
 * Sheet semua komentar: overlay sendiri (bukan
 * ModalBottomSheet) agar back mengikuti matriks BackPolicy
 * (CLOSE_PLAYER_SHEET) dan video tetap terlihat di atas
 * seperti YouTube ori. Scrim ketuk / geser header ke bawah
 * / tombol tutup / back = tutup. Pagination scroll dekat
 * bawah, satu request, dedup id, error baris Coba lagi.
 */

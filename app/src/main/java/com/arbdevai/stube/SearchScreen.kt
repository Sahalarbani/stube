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
fun SearchPage(
    query: String,
    suggestions: List<String>,
    history: List<String>,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPick: (String) -> Unit,
    onClearQuery: () -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClose: () -> Unit
) {
    val showHistory = query.isBlank()
    val rows = if (showHistory) history else suggestions
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Tokens.BackgroundBrush)
            .padding(horizontal = Tokens.ScreenMargin)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = Tokens.SpaceSm)
        ) {
            TextButton(onClick = onClose) {
                Text(
                    "Kembali",
                    color = Tokens.Accent,
                    fontSize = Tokens.TextBody
                )
            }
            SearchPill(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                onClear = onClearQuery,
                modifier = Modifier.weight(1f),
                autoFocus = true
            )
        }
        if (showHistory && history.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    horizontal = Tokens.SpaceSm
                )
            ) {
                Text(
                    "Riwayat pencarian",
                    color = Tokens.TextSecondary,
                    fontSize = Tokens.TextMeta,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                // Teks klik padat, bukan TextButton 48dp yang
                // boros ruang (koreksi HP 17:17).
                Text(
                    "Hapus semua",
                    color = Tokens.Accent,
                    fontSize = Tokens.TextMeta,
                    modifier = Modifier
                        .clickable { onClearHistory() }
                        .padding(
                            horizontal = Tokens.SpaceSm,
                            vertical = Tokens.SpaceXs
                        )
                )
            }
        }
        if (rows.isEmpty()) {
            Text(
                if (showHistory) {
                    "Belum ada riwayat pencarian. " +
                        "Ketik kata kunci untuk mencari."
                } else {
                    "Tidak ada saran. Tekan Cari untuk mencari."
                },
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody,
                modifier = Modifier.padding(Tokens.SpaceLg)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(rows) { item ->
                    // Baris dense (koreksi HP 17:17): padding
                    // kecil, tombol hapus bukan IconButton 48dp.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(item) }
                            .padding(
                                horizontal = Tokens.SpaceSm,
                                vertical = Tokens.SpaceSm
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(
                                if (showHistory) {
                                    R.drawable.ic_nav_history
                                } else {
                                    R.drawable.ic_nav_spark
                                }
                            ),
                            contentDescription = null,
                            tint = Tokens.TextSecondary,
                            modifier = Modifier
                                .size(Tokens.IconSizeSmall)
                        )
                        Spacer(Modifier.width(Tokens.SpaceSm))
                        Text(
                            item,
                            color = Tokens.TextPrimary,
                            fontSize = Tokens.TextBody,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (showHistory) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription =
                                    "Hapus riwayat $item",
                                tint = Tokens.TextSecondary,
                                modifier = Modifier
                                    .clickable {
                                        onDeleteHistoryItem(item)
                                    }
                                    .padding(Tokens.SpaceXs)
                                    .size(Tokens.IconSizeSmall)
                            )
                        }
                    }
                }
                item {
                    Spacer(Modifier.height(Tokens.BottomClearance))
                }
            }
        }
    }
}

@Composable
fun SearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            runCatching { focusRequester.requestFocus() }
        }
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .padding(start = Tokens.SpaceLg, end = Tokens.SpaceXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .padding(vertical = Tokens.SpaceMd),
            singleLine = true,
            textStyle = TextStyle(
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextBody
            ),
            cursorBrush = SolidColor(Tokens.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    Text(
                        "Cari video",
                        color = Tokens.TextSecondary,
                        fontSize = Tokens.TextBody
                    )
                }
                inner()
            }
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = onClear) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Bersihkan pencarian",
                    tint = Tokens.TextSecondary,
                    modifier = Modifier.size(Tokens.IconSizeSmall)
                )
            }
        }
        IconButton(onClick = onSearch) {
            Icon(
                Icons.Filled.Search,
                contentDescription = "Cari",
                tint = Tokens.TextPrimary,
                modifier = Modifier.size(Tokens.IconSize)
            )
        }
    }
}

@Composable
fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.White else Tokens.TextPrimary,
        fontSize = Tokens.TextMeta,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(Tokens.RadiusPill))
            .background(if (selected) Tokens.Accent else Tokens.GlassFill)
            .border(
                Tokens.BorderWidth,
                if (selected) Tokens.Accent else Tokens.GlassBorder,
                RoundedCornerShape(Tokens.RadiusPill)
            )
            .clickable { onClick() }
            .padding(horizontal = Tokens.SpaceMd, vertical = Tokens.SpaceSm)
    )
}


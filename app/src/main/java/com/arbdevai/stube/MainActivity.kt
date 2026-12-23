package com.arbdevai.stube

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1
            )
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFF0033),
                    background = Color(0xFF0F0F0F),
                    surface = Color(0xFF1A1A1A),
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    STubeApp()
                }
            }
        }
    }
}

@Composable
fun STubeApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playerState by PlayerController.state.collectAsState()

    var query by remember { mutableStateOf("") }
    var videos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var opening by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var fullscreen by remember { mutableStateOf(false) }

    fun load(block: suspend () -> List<VideoItem>) {
        loading = true
        error = null
        scope.launch {
            try {
                videos = block()
            } catch (e: Exception) {
                error = "Gagal memuat: ${e.message}"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        load { ExtractorRepo.trending() }
        update = Updater.check()
    }

    // Posisi player diperbarui berkala untuk slider dan miniplayer.
    LaunchedEffect(playerState.mode) {
        while (playerState.mode != PlayerMode.NONE) {
            PlayerController.refreshPosition()
            delay(500)
        }
    }

    // Inti permintaan user: kembali saat video jalan = menyusut jadi
    // miniplayer, bukan keluar aplikasi.
    BackHandler(enabled = playerState.mode == PlayerMode.EXPANDED) {
        if (fullscreen) {
            fullscreen = false
            (context as? Activity)?.requestedOrientation =
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            PlayerController.setMode(PlayerMode.MINI)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!fullscreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "STube",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFF0033)
                    )
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Cari video") },
                        trailingIcon = {
                            IconButton(onClick = {
                                if (query.isNotBlank()) {
                                    load { ExtractorRepo.search(query.trim()) }
                                }
                            }) {
                                Icon(Icons.Filled.Search, contentDescription = "Cari")
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (query.isNotBlank()) {
                                load { ExtractorRepo.search(query.trim()) }
                            }
                        })
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    loading -> CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                    error != null -> Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(error ?: "", color = Color.White)
                        TextButton(onClick = { load { ExtractorRepo.trending() } }) {
                            Text("Coba lagi")
                        }
                    }
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(videos, key = { it.url }) { video ->
                            VideoRow(video) {
                                if (!opening) {
                                    opening = true
                                    scope.launch {
                                        try {
                                            val resolved =
                                                ExtractorRepo.resolve(video.url)
                                            PlayerController.play(context, resolved)
                                        } catch (e: Exception) {
                                            error = "Gagal membuka video: ${e.message}"
                                        } finally {
                                            opening = false
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(84.dp)) }
                    }
                }
                if (opening) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        if (playerState.mode == PlayerMode.EXPANDED) {
            ExpandedPlayer(
                state = playerState,
                fullscreen = fullscreen,
                onToggleFullscreen = {
                    fullscreen = !fullscreen
                    (context as? Activity)?.requestedOrientation =
                        if (fullscreen) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                },
                onMinimize = { PlayerController.setMode(PlayerMode.MINI) }
            )
        }

        if (playerState.mode == PlayerMode.MINI) {
            MiniPlayer(
                state = playerState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                onExpand = { PlayerController.setMode(PlayerMode.EXPANDED) },
                onClose = { PlayerController.stop(context) }
            )
        }
    }

    update?.let { info ->
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("Update STube ${info.version}") },
            text = {
                Text(
                    "Versi baru tersedia (${info.sizeBytes / 1_000_000} MB). " +
                        "Unduh dan pasang sekarang?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    update = null
                    scope.launch {
                        try {
                            Updater.downloadAndInstall(context, info)
                        } catch (e: Exception) {
                            error = "Update gagal: ${e.message}"
                        }
                    }
                }) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { update = null }) { Text("Nanti") }
            }
        )
    }
}

@Composable
fun VideoRow(video: VideoItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF242424))
        ) {
            Thumbnail(video.thumbnail, Modifier.fillMaxSize())
            if (video.durationSec > 0) {
                Text(
                    formatDuration(video.durationSec),
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            video.title,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
        Text(
            buildString {
                append(video.uploader)
                if (video.viewCount > 0) {
                    append("  •  ")
                    append(formatCount(video.viewCount))
                    append(" x ditonton")
                }
            },
            color = Color(0xFFAAAAAA),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp)
        )
    }
}

private val thumbClient = OkHttpClient()

@Composable
fun Thumbnail(url: String?, modifier: Modifier = Modifier) {
    var bitmap by remember(url) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            try {
                thumbClient.newCall(Request.Builder().url(url).build())
                    .execute().use { resp ->
                        val bytes = resp.body?.bytes() ?: return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            ?.asImageBitmap()
                    }
            } catch (e: Exception) {
                null
            }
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
        Box(modifier = modifier.background(Color(0xFF242424)))
    }
}

@Composable
fun PlayerSurface(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val player = remember { PlayerController.ensurePlayer(context) }
    DisposableEffect(player) {
        onDispose { }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                this.player = player
            }
        },
        update = { view -> view.player = player },
        modifier = modifier
    )
}

@Composable
fun ExpandedPlayer(
    state: PlayerUiState,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onMinimize: () -> Unit
) {
    val context = LocalContext.current
    var showControls by remember { mutableStateOf(true) }
    var showQuality by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (fullscreen) Modifier.weight(1f)
                    else Modifier.aspectRatio(16f / 9f)
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2) {
                                PlayerController.seekBy(-10_000)
                            } else {
                                PlayerController.seekBy(10_000)
                            }
                        }
                    )
                }
        ) {
            PlayerSurface(Modifier.fillMaxSize())
            if (state.buffering) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
            if (showControls) {
                IconButton(
                    onClick = { PlayerController.togglePlayPause() },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(36.dp))
                ) {
                    if (state.isPlaying) {
                        Icon(
                            painterResource(R.drawable.ic_pause),
                            contentDescription = "Jeda",
                            tint = Color.White,
                            modifier = Modifier.size(42.dp)
                        )
                    } else {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    TextButton(onClick = { showQuality = true }) {
                        Text(state.quality?.label ?: "Kualitas", color = Color.White)
                    }
                    IconButton(onClick = onToggleFullscreen) {
                        Icon(
                            painterResource(R.drawable.ic_fullscreen),
                            contentDescription = "Layar penuh",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        if (!fullscreen) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    state.title,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${state.uploader}  •  ekstraksi ${state.extractionMs} ms",
                    color = Color(0xFFAAAAAA),
                    fontSize = 13.sp
                )
                state.error?.let {
                    Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp)
                }
                Slider(
                    value = if (state.durationMs > 0) {
                        state.positionMs.toFloat() / state.durationMs.toFloat()
                    } else {
                        0f
                    },
                    onValueChange = { fraction ->
                        PlayerController.seekTo(
                            (fraction * state.durationMs).toLong()
                        )
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        formatDuration(state.positionMs / 1000),
                        color = Color(0xFFAAAAAA),
                        fontSize = 12.sp
                    )
                    Text(
                        formatDuration(state.durationMs / 1000),
                        color = Color(0xFFAAAAAA),
                        fontSize = 12.sp
                    )
                }
                TextButton(onClick = onMinimize) {
                    Text("Kecilkan jadi miniplayer")
                }
            }
        }
    }

    if (showQuality) {
        AlertDialog(
            onDismissRequest = { showQuality = false },
            title = { Text("Kualitas") },
            text = {
                Column {
                    state.qualities.forEach { quality ->
                        TextButton(
                            onClick = {
                                showQuality = false
                                PlayerController.switchQuality(context, quality)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                quality.label +
                                    if (quality.height == state.quality?.height) {
                                        "  •  aktif"
                                    } else {
                                        ""
                                    }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuality = false }) { Text("Tutup") }
            }
        )
    }
}

@Composable
fun MiniPlayer(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit,
    onClose: () -> Unit
) {
    var dragX by remember { mutableStateOf(0f) }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(dragX) > 180f) onClose()
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f }
                ) { change, dragAmount ->
                    change.consume()
                    dragX += dragAmount.x
                }
            }
            .clickable { onExpand() },
        color = Color(0xFF212121),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .height(64.dp)
            ) {
                PlayerSurface(Modifier.fillMaxSize())
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    state.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    state.uploader,
                    color = Color(0xFFAAAAAA),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { PlayerController.togglePlayPause() }) {
                if (state.isPlaying) {
                    Icon(
                        painterResource(R.drawable.ic_pause),
                        contentDescription = "Jeda",
                        tint = Color.White
                    )
                } else {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Putar",
                        tint = Color.White
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = "Tutup miniplayer",
                    tint = Color.White
                )
            }
        }
    }
}

fun formatDuration(totalSec: Long): String {
    if (totalSec <= 0) return "0:00"
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%d:%02d".format(m, s)
    }
}

fun formatCount(count: Long): String = when {
    count >= 1_000_000 -> "%.1f jt".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1f rb".format(count / 1_000.0)
    else -> count.toString()
}

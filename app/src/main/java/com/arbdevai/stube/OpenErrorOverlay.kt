package com.arbdevai.stube

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex

/**
 * State error buka video + fallback web, TERPISAH dari root
 * STubeApp. Bukti HP 2026-12-26 02:18 v0.18.2: tombol
 * Tutup/Putar lewat web ter-log tertekan berulang dan
 * playWhenReady toggle tiap klik, tapi overlay tidak pernah
 * hilang dari layar sampai force-stop 02:18:37. Log juga:
 * STubeApp method exceeds compiler instruction limit
 * (16594) — root monolit tidak ter-JIT, recompose root
 * sangat mahal. Dulu openError dibaca root (immersive,
 * BackPolicy, parameter ExpandedPlayer, overlay), jadi
 * klik tombol menginvalidasi seluruh root dan gambar baru
 * tidak pernah selesai. Sekarang root hanya MENULIS holder
 * ini dan tidak pernah membaca isinya; yang membaca hanya
 * composable kecil di file ini (+ banner ExpandedPlayer),
 * jadi klik menginvalidasi subtree overlay saja.
 */
class OpenErrorState {
    var message by mutableStateOf<String?>(null)
    var failedVideo by mutableStateOf<VideoItem?>(null)
    var failedSource by mutableStateOf(PlaySource.MANUAL)
    var failedExisting by mutableStateOf<List<VideoItem>>(emptyList())
    var failedPermanent by mutableStateOf(false)
    var webFallbackVideo by mutableStateOf<VideoItem?>(null)

    fun clear() {
        message = null
        failedVideo = null
    }

    fun show(
        text: String,
        video: VideoItem,
        source: PlaySource,
        existing: List<VideoItem>,
        permanent: Boolean
    ) {
        failedVideo = video
        failedSource = source
        failedExisting = existing
        failedPermanent = permanent
        message = text
    }
}

/**
 * Overlay error satu jendela di atas segalanya (zIndex di
 * atas miniplayer/navbar: sentuhan tidak tembus ke bawah,
 * scrim menelan ketuk, kartu menelan ketuk). Back ditutup
 * BackHandler sendiri di sini — terdaftar sesudah handler
 * utama sehingga menang, sesuai matriks dialog dulu.
 */
@Composable
fun OpenErrorOverlay(
    state: OpenErrorState,
    playerExpanded: Boolean,
    onRetry: (VideoItem, PlaySource, List<VideoItem>) -> Unit
) {
    val message = state.message
    if (message == null || playerExpanded) return
    BackHandler {
        Log.i("STubeExtract", "overlay error tutup back")
        state.clear()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember {
                    MutableInteractionSource()
                },
                indication = null
            ) {
                Log.i("STubeExtract", "overlay error tutup scrim")
                state.clear()
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = Tokens.SpaceXl)
                .clip(RoundedCornerShape(Tokens.RadiusCard))
                .background(Tokens.GlassFillStrong)
                .border(
                    Tokens.BorderWidth,
                    Tokens.GlassBorder,
                    RoundedCornerShape(Tokens.RadiusCard)
                )
                .clickable(
                    interactionSource = remember {
                        MutableInteractionSource()
                    },
                    indication = null
                ) {}
                .padding(Tokens.SpaceXl)
        ) {
            Text(
                "Video tidak bisa diputar",
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextTitle,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(Tokens.SpaceMd))
            Text(
                message +
                    "\n\nBisa dicoba lewat web YouTube " +
                    "di dalam STube (sesi login sama). " +
                    "Sebagian video anak memang hanya " +
                    "diizinkan di web/aplikasi resmi.",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextBody
            )
            Spacer(Modifier.height(Tokens.SpaceLg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val failed = state.failedVideo
                if (state.failedPermanent || failed == null) {
                    TextButton(onClick = {
                        Log.i(
                            "STubeExtract",
                            "overlay error tutup tombol"
                        )
                        state.clear()
                    }) {
                        Text("Tutup", color = Tokens.Accent)
                    }
                } else {
                    TextButton(onClick = {
                        val source = state.failedSource
                        val existing = state.failedExisting
                        state.clear()
                        onRetry(failed, source, existing)
                    }) {
                        Text("Coba lagi", color = Tokens.Accent)
                    }
                }
                if (failed != null) {
                    TextButton(onClick = {
                        Log.i(
                            "STubeExtract",
                            "overlay error putar lewat web"
                        )
                        // Musik native TIDAK dimatikan di sini:
                        // hanya di-pause sesudah halaman web
                        // benar tampil (onPageReady), bukan
                        // toggle yang membalik tiap klik.
                        state.webFallbackVideo = failed
                        state.clear()
                    }) {
                        Text(
                            "Putar lewat web",
                            color = Tokens.Accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Layar fallback web di atas segalanya. Musik native
 * di-pause eksplisit (bukan toggle) hanya sesudah halaman
 * web selesai dimuat pertama kali; web gagal/lambat =
 * musik tetap jalan.
 */
@Composable
fun WebFallbackOverlay(state: OpenErrorState) {
    val fallback = state.webFallbackVideo ?: return
    val context = LocalContext.current
    BackHandler {
        state.webFallbackVideo = null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(11f)
            .background(Tokens.Background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Tokens.SpaceMd,
                        vertical = Tokens.SpaceSm
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Web YouTube",
                    color = Tokens.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(fallback.url)
                            )
                        )
                    }
                }) {
                    Text("Buka YouTube", color = Tokens.Accent)
                }
                TextButton(onClick = {
                    state.webFallbackVideo = null
                }) {
                    Text("Tutup", color = Tokens.Accent)
                }
            }
            WebFallbackScreen(
                videoUrl = fallback.url,
                onClose = { state.webFallbackVideo = null },
                onPageReady = {
                    Log.i(
                        "STubeExtract",
                        "fallback web tampil, pause native"
                    )
                    PlayerController.pauseIfPlaying()
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

package com.arbdevai.stube

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex

/**
 * State "Membuka video…" TERPISAH dari root STubeApp,
 * pola sama OpenErrorState. Bukti HP 2026-12-26 03:56
 * v0.18.3: resolve kartun gagal UNPLAYABLE ter-log
 * 03:56:29, tapi screenshot user indikator Membuka
 * video + Batal tetap tampil tanpa dialog error dan
 * tanpa miniplayer, lalu force-stop 03:57:23. Dulu
 * `opening` dibaca root (BackPolicy, kunci
 * LaunchedEffect rekonsiliasi, indikator di tengah
 * Column feed), jadi tiap opening berubah menginvalidasi
 * root monolit yang tidak ter-JIT (gfxinfo proses
 * sesudahnya janky 83%, median 36ms, p99 1250ms).
 * Sekarang root hanya MENULIS holder ini; yang membaca
 * hanya composable kecil di file ini.
 */
class OpeningState {
    var active by mutableStateOf(false)
}

@Composable
fun OpeningOverlay(
    state: OpeningState,
    fullscreen: Boolean,
    onCancel: () -> Unit
) {
    if (!state.active) return
    // Back membatalkan opening (matriks CANCEL_OPENING),
    // kecuali fullscreen yang harus lepas dulu.
    BackHandler(enabled = !fullscreen) {
        Log.i("STubeExtract", "membuka video batal back")
        onCancel()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(9f),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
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
                "Membuka video…",
                color = Tokens.TextPrimary,
                fontSize = Tokens.TextBody,
                maxLines = 1
            )
            Spacer(Modifier.width(Tokens.SpaceSm))
            Text(
                "Batal",
                color = Tokens.Accent,
                fontSize = Tokens.TextBody,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(Tokens.RadiusPill))
                    .clickable {
                        Log.i(
                            "STubeExtract",
                            "membuka video batal tombol"
                        )
                        onCancel()
                    }
                    .padding(
                        horizontal = Tokens.SpaceSm,
                        vertical = Tokens.SpaceXs
                    )
            )
        }
    }
}

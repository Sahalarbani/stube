package com.arbdevai.stube

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext



@Composable
internal fun ChannelVideoCard(video: VideoItem, onClick: () -> Unit) {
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
                        .padding(Tokens.SpaceXs)
                )
                video.durationSec > 0 -> DurationBadge(
                    formatDuration(video.durationSec),
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(Tokens.SpaceXs)
                )
            }
        }
        Text(
            video.title,
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextMeta,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Tokens.SpaceSm)
        )
        if (video.viewCount > 0) {
            Text(
                "${formatCount(video.viewCount)} x ditonton",
                color = Tokens.TextSecondary,
                fontSize = Tokens.TextCaption,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun PlaylistCard(
    playlist: PlaylistItem,
    onClick: () -> Unit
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
            Thumbnail(playlist.thumbnail, Modifier.fillMaxSize())
            if (playlist.streamCount > 0) {
                DurationBadge(
                    "${playlist.streamCount} video",
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(Tokens.SpaceXs)
                )
            }
        }
        Text(
            playlist.title,
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextMeta,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Tokens.SpaceSm)
        )
    }
}

@Composable
internal fun ErrorRetry(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Tokens.SpaceLg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            message,
            color = Tokens.TextPrimary,
            fontSize = Tokens.TextBody,
            textAlign = TextAlign.Center
        )
        TextButton(onClick = onRetry) {
            Text("Coba lagi", color = Tokens.Accent)
        }
    }
}

@Composable
internal fun EmptyText(message: String) {
    Text(
        message,
        color = Tokens.TextSecondary,
        fontSize = Tokens.TextBody,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(Tokens.SpaceLg)
    )
}

/**
 * Halaman detail playlist: header, Putar semua + Acak, daftar
 * urutan asli bernomor. Antrean playlist manual (tidak
 * di-rerank); pemanggil yang memegang antreannya.
 */

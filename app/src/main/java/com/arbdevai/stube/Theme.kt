package com.arbdevai.stube

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Token desain STube B "glass modern" (pilihan user 2026-12-23).
 * Fake glass: permukaan translucent + border tipis terang + gradasi latar.
 * Tanpa realtime blur agar tetap ringan di Helio G35 / 4 GB.
 * Semua ukuran UI mengambil dari sini; jangan sebar nilai hardcoded.
 *
 * Glass NETRAL (pilihan user 2026-12-23, v0.6.1): semua permukaan
 * abu netral R=G=B tanpa hue. Gradasi ungu->teal lama membuat glass
 * putih translucent ikut keungu-unguan; sekarang satu-satunya warna
 * adalah aksen merah STube (palet avatar channel tetap berwarna
 * sebagai identitas).
 */
object Tokens {
    // Warna
    val Accent = Color(0xFFFF0033)
    val Background = Color(0xFF0A0A0A)
    val Surface = Color(0xFF161616)
    val TextPrimary = Color.White
    val TextSecondary = Color(0xFFB8B8B8)
    val GlassFill = Color.White.copy(alpha = 0.07f)
    val GlassFillStrong = Color(0xFF262626).copy(alpha = 0.88f)
    val GlassBorder = Color.White.copy(alpha = 0.14f)
    val ThumbPlaceholder = Color.White.copy(alpha = 0.08f)
    val BadgeScrim = Color.Black.copy(alpha = 0.75f)
    val ControlScrim = Color.Black.copy(alpha = 0.45f)
    val Error = Color(0xFFFF6B6B)
    val TrackInactive = Color.White.copy(alpha = 0.25f)

    val BackgroundBrush: Brush = Brush.verticalGradient(
        listOf(Color(0xFF161616), Color(0xFF101010), Color(0xFF0A0A0A))
    )

    // Palet avatar inisial channel (deterministik dari nama channel).
    val AvatarPalette = listOf(
        Color(0xFF8E2F6E), Color(0xFF2456A6), Color(0xFF0F7A6D),
        Color(0xFFE07A2F), Color(0xFF7B4FD0), Color(0xFF476B2A)
    )

    // Spacing (skala 4/8/12/16/24)
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val SpaceXl = 24.dp
    val ScreenMargin = 12.dp

    // Radius
    val RadiusCard = 18.dp
    val RadiusThumb = 13.dp
    val RadiusMini = 16.dp
    val RadiusPill = 999.dp
    val RadiusBadge = 6.dp

    // Ukuran komponen
    val BorderWidth = 1.dp
    val AvatarSize = 36.dp
    val AvatarSizeSmall = 28.dp
    val MiniHeight = 64.dp
    val MiniThumbWidth = 96.dp
    val NextThumbWidth = 112.dp
    val HistoryCardWidth = 168.dp
    val IconSize = 24.dp
    val IconSizeSmall = 18.dp
    val PlayButtonSize = 72.dp
    val PlayIconSize = 42.dp
    val ProgressHeight = 3.dp
    val BottomClearance = 112.dp
    val NavHeight = 64.dp
    val NavClearance = 92.dp
    val NavIconSize = 22.dp
    val DropdownMaxHeight = 320.dp
    val RadiusDropdown = 18.dp
    val OverlayButtonSize = 48.dp
    val OverlayPlaySize = 64.dp
    val OverlayPlayIconSize = 34.dp
    val SeekTouchHeight = 28.dp
    val SeekThumbSize = 12.dp
    val SeekTrackHeight = 3.dp
    val SwipeDownThreshold = 72.dp
    // Indikator gesture player (zoom/volume/kecerahan).
    val GestureIndicatorWidth = 168.dp
    val GestureTrackHeight = 4.dp
    // Halaman channel B: banner kecil + avatar besar tumpang.
    val ChannelBannerHeight = 104.dp
    val ChannelAvatarSize = 84.dp
    val PlaylistThumbWidth = 132.dp

    // Teks: maks 6 level
    val TextLogo = 22.sp
    val TextTitle = 17.sp
    val TextBody = 15.sp
    val TextMeta = 13.sp
    val TextCaption = 12.sp
    val TextBadge = 11.sp
}

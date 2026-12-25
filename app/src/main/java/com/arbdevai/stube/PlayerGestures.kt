package com.arbdevai.stube

import kotlin.math.roundToInt

/**
 * Logika murni gesture player (v0.16.0): pinch zoom, geser
 * vertikal kiri = kecerahan, kanan = volume, tengah = geser
 * turun miniplayer / pan saat zoom. Dipisah dari Compose
 * agar bisa di-unit-test JVM; MainActivity hanya adapter
 * (AudioManager, window brightness, graphicsLayer).
 *
 * Pembagian zona disengaja agar tidak berebut dengan
 * gesture lama: double-tap kiri/kanan tetap seek -/+10 dtk
 * (tap, bukan drag), seek bar anak overlay mengonsumsi
 * drag horizontalnya sendiri, tombol kontrol clickable
 * mengonsumsi tap-nya. Drag vertikal di tepi tidak lagi
 * memicu miniplayer; tengah tetap bisa.
 */
enum class GestureZone { BRIGHTNESS, CENTER, VOLUME }

object PlayerGestures {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    /** Di bawah ini zoom dianggap kembali normal (snap). */
    const val SNAP_ZOOM = 1.05f

    /** Kecerahan tidak pernah 0: layar hitam total = jebakan. */
    const val MIN_BRIGHTNESS = 0.02f

    /** Geser sejauh 60% tinggi video = rentang penuh 0-100%. */
    const val FULL_RANGE_HEIGHT_FRACTION = 0.6f

    fun zoneFor(xFraction: Float): GestureZone = when {
        xFraction < 0.30f -> GestureZone.BRIGHTNESS
        xFraction > 0.70f -> GestureZone.VOLUME
        else -> GestureZone.CENTER
    }

    fun clampZoom(scale: Float): Float =
        scale.coerceIn(MIN_ZOOM, MAX_ZOOM)

    /** Zoom hasil pinch; mendekati 1 = snap persis 1. */
    fun zoomAfterPinch(current: Float, zoomChange: Float): Float {
        val next = clampZoom(current * zoomChange)
        return if (next <= SNAP_ZOOM && zoomChange < 1f) {
            MIN_ZOOM
        } else {
            next
        }
    }

    /**
     * Translasi video sesudah pinch+pan agar titik di bawah
     * centroid jari tetap di tempatnya (focal zoom), lalu
     * dibatasi agar tepi video tidak masuk ke dalam layar.
     * Semua satuan piksel; center = tengah kotak video.
     */
    fun translationAfterTransform(
        translationX: Float,
        translationY: Float,
        centroidX: Float,
        centroidY: Float,
        centerX: Float,
        centerY: Float,
        oldScale: Float,
        newScale: Float,
        panX: Float,
        panY: Float,
        widthPx: Float,
        heightPx: Float
    ): Pair<Float, Float> {
        if (newScale <= MIN_ZOOM) return 0f to 0f
        val ratio = if (oldScale > 0f) newScale / oldScale else 1f
        val nextX = (centroidX - centerX) * (1f - ratio) +
            translationX * ratio + panX
        val nextY = (centroidY - centerY) * (1f - ratio) +
            translationY * ratio + panY
        return clampPan(nextX, nextY, newScale, widthPx, heightPx)
    }

    fun clampPan(
        translationX: Float,
        translationY: Float,
        scale: Float,
        widthPx: Float,
        heightPx: Float
    ): Pair<Float, Float> {
        if (scale <= MIN_ZOOM) return 0f to 0f
        val maxX = (scale - 1f) * widthPx / 2f
        val maxY = (scale - 1f) * heightPx / 2f
        return translationX.coerceIn(-maxX, maxX) to
            translationY.coerceIn(-maxY, maxY)
    }

    /**
     * Level 0..1 sesudah drag vertikal: geser ke atas
     * (dragY negatif) menaikkan, ke bawah menurunkan.
     */
    fun levelAfterDrag(
        current: Float,
        dragY: Float,
        heightPx: Float
    ): Float {
        if (heightPx <= 0f) return current.coerceIn(0f, 1f)
        val delta = -dragY / (heightPx * FULL_RANGE_HEIGHT_FRACTION)
        return (current + delta).coerceIn(0f, 1f)
    }

    fun clampBrightness(level: Float): Float =
        level.coerceIn(MIN_BRIGHTNESS, 1f)

    /** Fraksi volume -> indeks stream AudioManager. */
    fun volumeIndex(fraction: Float, minIndex: Int, maxIndex: Int): Int {
        if (maxIndex <= minIndex) return maxIndex
        val raw = minIndex +
            fraction.coerceIn(0f, 1f) * (maxIndex - minIndex)
        return raw.roundToInt().coerceIn(minIndex, maxIndex)
    }

    fun volumeFraction(index: Int, minIndex: Int, maxIndex: Int): Float {
        if (maxIndex <= minIndex) return 0f
        return ((index - minIndex).toFloat() / (maxIndex - minIndex))
            .coerceIn(0f, 1f)
    }

    fun percent(level: Float): Int =
        (level.coerceIn(0f, 1f) * 100f).roundToInt()
}

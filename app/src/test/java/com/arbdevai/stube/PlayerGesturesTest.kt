package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerGesturesTest {
    @Test
    fun zonaKiriKecerahanKananVolumeTengahBebas() {
        assertEquals(GestureZone.BRIGHTNESS, PlayerGestures.zoneFor(0.05f))
        assertEquals(GestureZone.BRIGHTNESS, PlayerGestures.zoneFor(0.29f))
        assertEquals(GestureZone.CENTER, PlayerGestures.zoneFor(0.30f))
        assertEquals(GestureZone.CENTER, PlayerGestures.zoneFor(0.50f))
        assertEquals(GestureZone.CENTER, PlayerGestures.zoneFor(0.70f))
        assertEquals(GestureZone.VOLUME, PlayerGestures.zoneFor(0.71f))
        assertEquals(GestureZone.VOLUME, PlayerGestures.zoneFor(0.95f))
    }

    @Test
    fun zoomDibatasiDanSnapKembaliNormal() {
        assertEquals(2f, PlayerGestures.zoomAfterPinch(1f, 2f), 0.001f)
        assertEquals(
            PlayerGestures.MAX_ZOOM,
            PlayerGestures.zoomAfterPinch(3f, 2f), 0.001f
        )
        // Pinch masuk sampai mendekati 1 = reset persis.
        assertEquals(1f, PlayerGestures.zoomAfterPinch(1.2f, 0.85f), 0.001f)
        assertEquals(1f, PlayerGestures.zoomAfterPinch(1f, 0.5f), 0.001f)
        // Pinch keluar kecil dari 1 tidak langsung snap balik.
        assertEquals(1.03f, PlayerGestures.zoomAfterPinch(1f, 1.03f), 0.001f)
    }

    @Test
    fun panDibatasiTepiVideo() {
        val (x, y) = PlayerGestures.clampPan(
            translationX = 10_000f, translationY = -10_000f,
            scale = 2f, widthPx = 1000f, heightPx = 500f
        )
        assertEquals(500f, x, 0.001f)
        assertEquals(-250f, y, 0.001f)
        val (x1, y1) = PlayerGestures.clampPan(
            translationX = 300f, translationY = 300f,
            scale = 1f, widthPx = 1000f, heightPx = 500f
        )
        assertEquals(0f, x1, 0.001f)
        assertEquals(0f, y1, 0.001f)
    }

    @Test
    fun focalZoomTitikCentroidTetap() {
        // Zoom 1->2 di centroid kanan-tengah: video bergeser
        // kiri agar titik itu tetap di bawah jari.
        val (x, y) = PlayerGestures.translationAfterTransform(
            translationX = 0f, translationY = 0f,
            centroidX = 750f, centroidY = 250f,
            centerX = 500f, centerY = 250f,
            oldScale = 1f, newScale = 2f,
            panX = 0f, panY = 0f,
            widthPx = 1000f, heightPx = 500f
        )
        assertEquals(-250f, x, 0.001f)
        assertEquals(0f, y, 0.001f)
        // Kembali ke skala 1: translasi reset total.
        val (xReset, yReset) =
            PlayerGestures.translationAfterTransform(
                translationX = -250f, translationY = 40f,
                centroidX = 750f, centroidY = 250f,
                centerX = 500f, centerY = 250f,
                oldScale = 2f, newScale = 1f,
                panX = 10f, panY = 10f,
                widthPx = 1000f, heightPx = 500f
            )
        assertEquals(0f, xReset, 0.001f)
        assertEquals(0f, yReset, 0.001f)
    }

    @Test
    fun dragVertikalAtasNaikBawahTurun() {
        // Tinggi 1000, rentang penuh 600px: naik 300 = +50%.
        assertEquals(
            0.9f,
            PlayerGestures.levelAfterDrag(0.4f, -300f, 1000f), 0.001f
        )
        assertEquals(
            0.1f,
            PlayerGestures.levelAfterDrag(0.4f, 180f, 1000f), 0.001f
        )
        assertEquals(
            1f,
            PlayerGestures.levelAfterDrag(0.9f, -600f, 1000f), 0.001f
        )
        assertEquals(
            0f,
            PlayerGestures.levelAfterDrag(0.1f, 600f, 1000f), 0.001f
        )
    }

    @Test
    fun kecerahanTidakPernahNol() {
        assertEquals(
            PlayerGestures.MIN_BRIGHTNESS,
            PlayerGestures.clampBrightness(0f), 0.001f
        )
        assertEquals(1f, PlayerGestures.clampBrightness(2f), 0.001f)
    }

    @Test
    fun volumeFraksiIndeksBolakBalik() {
        assertEquals(0, PlayerGestures.volumeIndex(0f, 0, 15))
        assertEquals(15, PlayerGestures.volumeIndex(1f, 0, 15))
        assertEquals(8, PlayerGestures.volumeIndex(0.5f, 0, 15))
        assertEquals(
            0.5f, PlayerGestures.volumeFraction(5, 0, 10), 0.001f
        )
        assertEquals(100, PlayerGestures.percent(1f))
        assertEquals(0, PlayerGestures.percent(0f))
    }
}

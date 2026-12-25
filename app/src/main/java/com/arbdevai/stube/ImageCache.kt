package com.arbdevai.stube

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * Cache thumbnail/avatar: memori LRU + disk, decode
 * downsample maks 720px. Sebelumnya tiap item masuk
 * komposisi download + decode ukuran asli tanpa cache
 * (bukti gfxinfo janky 69%, GC 8-18MB berulang,
 * 2026-12-26). Request dibatalkan saat item keluar
 * komposisi (coroutine cancel -> Call.cancel).
 */
object ImageCache {
    private val client = OkHttpClient()
    private val memory = object : LruCache<String, Bitmap>(
        24 * 1024
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    private fun key(url: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun decodeDownsampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) /
            (sample * 2) >= 720
        ) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
        }
        return BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, opts
        )
    }

    private fun pruneDisk(dir: File) {
        val files = dir.listFiles()?.sortedBy { it.lastModified() }
            ?: return
        var total = files.sumOf { it.length() }
        val limit = 32L * 1024 * 1024
        for (file in files) {
            if (total <= limit) break
            total -= file.length()
            file.delete()
        }
    }

    suspend fun load(context: Context, url: String): Bitmap? {
        memory.get(url)?.let { return it }
        val dir = File(context.cacheDir, "thumbs")
        val file = File(dir, key(url))
        if (file.exists()) {
            val bytes = runCatching { file.readBytes() }
                .getOrNull()
            val bmp = bytes?.let { decodeDownsampled(it) }
            if (bmp != null) {
                memory.put(url, bmp)
                return bmp
            }
            file.delete()
        }
        val bytes = fetch(url) ?: return null
        val bmp = decodeDownsampled(bytes) ?: return null
        memory.put(url, bmp)
        runCatching {
            dir.mkdirs()
            file.writeBytes(bytes)
            pruneDisk(dir)
        }
        return bmp
    }

    private suspend fun fetch(url: String): ByteArray? =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(
                Request.Builder().url(url).build()
            )
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(
                    call: Call,
                    e: IOException
                ) {
                    if (cont.isActive) cont.resume(null)
                }

                override fun onResponse(
                    call: Call,
                    response: Response
                ) {
                    val bytes = runCatching {
                        response.use { it.body?.bytes() }
                    }.getOrNull()
                    if (cont.isActive) cont.resume(bytes)
                }
            })
        }
}

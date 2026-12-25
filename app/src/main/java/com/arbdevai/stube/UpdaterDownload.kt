package com.arbdevai.stube

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException


/**
 * Unduh APK paralel 4 potongan Range + resume per potongan.
 * Probe Range 1 byte: 206 = paralel, 200 = server tidak
 * dukung Range, badan probe dipakai unduhan tunggal.
 * Batal/gagal TIDAK menghapus potongan: percobaan berikut
 * melanjutkan dari byte yang sudah masuk (meta versi+ukuran
 * +URL menjaga potongan versi lain tidak tercampur).
 * Selesai: gabung, cek ukuran + SHA-256 bila digest rilis ada.
 */
internal suspend fun Updater.download(
    context: Context,
    info: UpdateInfo,
    onProgress: (
        downloadedBytes: Long,
        totalBytes: Long,
        bytesPerSec: Long
    ) -> Unit
): File = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "updates")
        .apply { mkdirs() }
    val target = File(dir, "STube-${info.version}.apk")
    if (target.exists() && info.sizeBytes > 0 &&
        target.length() == info.sizeBytes
    ) {
        Log.i(TAG, "unduh sudah ada utuh ${target.length()}")
        onProgress(info.sizeBytes, info.sizeBytes, 0L)
        return@withContext target
    }
    val meta = File(dir, "STube-${info.version}.meta")
    val metaText = "${info.version}|${info.sizeBytes}|" +
        info.downloadUrl.hashCode()
    val chunkFiles = (0 until DownloadChunks.COUNT).map {
        File(dir, "STube-${info.version}.apk.part$it")
    }
    val singlePart = File(
        dir, "STube-${info.version}.apk.part"
    )
    if (!meta.exists() ||
        meta.readText() != metaText
    ) {
        // Sisa versi/asset lain dibuang, potongan versi ini
        // yang cocok meta dipertahankan untuk resume.
        dir.listFiles()?.forEach { it.delete() }
        meta.writeText(metaText)
    }
    val total = info.sizeBytes
    val done = AtomicLong(0L)
    var lastEmitMs = 0L
    var lastBytes = 0L
    var speed = 0L
    fun emit(force: Boolean = false) {
        synchronized(done) {
            val now = System.currentTimeMillis()
            if (!force && now - lastEmitMs < 200) return
            val bytes = done.get()
            if (lastEmitMs > 0 && now > lastEmitMs) {
                val instant = (bytes - lastBytes) * 1000 /
                    (now - lastEmitMs)
                speed = if (speed == 0L) instant
                else (speed * 3 + instant) / 4
            }
            lastEmitMs = now
            lastBytes = bytes
            onProgress(bytes, total, speed.coerceAtLeast(0))
        }
    }
    fun streamTo(
        input: java.io.InputStream,
        file: File,
        append: Boolean,
        maxBytes: Long
    ) {
        FileOutputStream(file, append).use { out ->
            val buffer = ByteArray(64 * 1024)
            var written = 0L
            while (written < maxBytes) {
                val read = input.read(
                    buffer, 0,
                    minOf(
                        buffer.size.toLong(),
                        maxBytes - written
                    ).toInt()
                )
                if (read < 0) break
                out.write(buffer, 0, read)
                written += read
                done.addAndGet(read.toLong())
                emit()
            }
        }
    }
    Log.i(
        TAG,
        "unduh mulai versi=${info.version} target=$total " +
            "resumePotongan=" +
            chunkFiles.sumOf {
                if (it.exists()) it.length() else 0L
            }
    )
    try {
        var parallel = false
        if (total > 0) {
            val probe = client.newCall(
                Request.Builder().url(info.downloadUrl)
                    .header("Range", "bytes=0-0").build()
            )
            val probeHandle =
                currentCoroutineContext().job
                    .invokeOnCompletion { cause ->
                        if (cause is CancellationException) {
                            probe.cancel()
                        }
                    }
            try {
                probe.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw UpdateException(
                            "Server menolak unduhan " +
                                "(HTTP ${resp.code}). " +
                                "Coba lagi nanti."
                        )
                    }
                    if (resp.code == 206) {
                        parallel = true
                    } else {
                        // Range diabaikan: badan ini file
                        // utuh, unduh tunggal darinya.
                        Log.i(
                            TAG,
                            "Range tidak didukung " +
                                "(HTTP ${resp.code}), tunggal"
                        )
                        val have = if (singlePart.exists()) {
                            // Tanpa Range resume tidak aman.
                            singlePart.delete(); 0L
                        } else 0L
                        done.set(have)
                        emit(force = true)
                        val body = resp.body ?: throw
                            UpdateException(
                                "Unduhan kosong. Coba lagi."
                            )
                        body.byteStream().use { input ->
                            streamTo(
                                input, singlePart,
                                append = false,
                                maxBytes = Long.MAX_VALUE
                            )
                        }
                    }
                }
            } finally {
                probeHandle.dispose()
            }
        }
        if (parallel) {
            val plan = DownloadChunks.plan(total)
            done.set(
                plan.indices.sumOf { i ->
                    val f = chunkFiles[i]
                    val len = plan[i].last - plan[i].first + 1
                    if (f.exists()) {
                        if (f.length() > len) f.delete()
                        minOf(f.length(), len)
                    } else 0L
                }
            )
            emit(force = true)
            coroutineScope {
                plan.mapIndexed { i, range ->
                    async(Dispatchers.IO) {
                        val file = chunkFiles[i]
                        val len = range.last - range.first + 1
                        var have = if (file.exists()) {
                            file.length()
                        } else 0L
                        if (have >= len) return@async
                        val call = client.newCall(
                            Request.Builder()
                                .url(info.downloadUrl)
                                .header(
                                    "Range",
                                    "bytes=" +
                                        "${range.first + have}-" +
                                        "${range.last}"
                                ).build()
                        )
                        val handle = currentCoroutineContext()
                            .job.invokeOnCompletion { cause ->
                                if (cause is
                                    CancellationException
                                ) call.cancel()
                            }
                        try {
                            call.execute().use { resp ->
                                if (resp.code != 206) {
                                    throw UpdateException(
                                        "Potongan $i ditolak " +
                                            "(HTTP ${resp.code}). " +
                                            "Coba lagi, " +
                                            "unduhan dilanjutkan."
                                    )
                                }
                                val body = resp.body ?: throw
                                    UpdateException(
                                        "Potongan $i kosong. " +
                                            "Coba lagi."
                                    )
                                body.byteStream().use { input ->
                                    streamTo(
                                        input, file,
                                        append = have > 0,
                                        maxBytes = len - have
                                    )
                                }
                            }
                        } finally {
                            handle.dispose()
                        }
                        if (file.length() != len) {
                            throw UpdateException(
                                "Potongan $i tidak utuh " +
                                    "(${file.length()} dari " +
                                    "$len). Coba lagi, " +
                                    "unduhan dilanjutkan."
                            )
                        }
                    }
                }.awaitAll()
            }
            // Gabung potongan berurutan ke target.
            val merged = File(dir, target.name + ".merge")
            FileOutputStream(merged).use { out ->
                for (i in plan.indices) {
                    chunkFiles[i].inputStream().use { input ->
                        input.copyTo(out)
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!merged.renameTo(target)) {
                throw UpdateException(
                    "File hasil unduhan tidak bisa " +
                        "disiapkan. Periksa ruang, coba lagi."
                )
            }
        } else if (total <= 0) {
            // Ukuran tidak diketahui: tunggal tanpa resume.
            done.set(0L)
            emit(force = true)
            val call = client.newCall(
                Request.Builder().url(info.downloadUrl)
                    .build()
            )
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw UpdateException(
                        "Server menolak unduhan " +
                            "(HTTP ${resp.code}). Coba lagi."
                    )
                }
                val body = resp.body ?: throw
                    UpdateException(
                        "Unduhan kosong. Coba lagi."
                    )
                body.byteStream().use { input ->
                    streamTo(
                        input, singlePart, append = false,
                        maxBytes = Long.MAX_VALUE
                    )
                }
            }
            if (target.exists()) target.delete()
            if (!singlePart.renameTo(target)) {
                throw UpdateException(
                    "File hasil unduhan tidak bisa " +
                        "disiapkan. Coba lagi."
                )
            }
        } else {
            if (target.exists()) target.delete()
            if (!singlePart.renameTo(target)) {
                throw UpdateException(
                    "File hasil unduhan tidak bisa " +
                        "disiapkan. Coba lagi."
                )
            }
        }
        emit(force = true)
        if (total > 0 && target.length() != total) {
            throw UpdateException(
                "Unduhan tidak utuh: masuk " +
                    "${target.length()} dari $total byte. " +
                    "Coba lagi, unduhan dilanjutkan."
            )
        }
        info.sha256?.let { expected ->
            val actual = sha256(target)
            if (!actual.equals(expected, ignoreCase = true)) {
                target.delete()
                chunkFiles.forEach { it.delete() }
                meta.delete()
                throw UpdateException(
                    "SHA-256 file tidak cocok, unduhan " +
                        "rusak dan dibuang. Coba unduh lagi."
                )
            }
            Log.i(TAG, "SHA-256 cocok")
        }
        chunkFiles.forEach { it.delete() }
        singlePart.delete()
        meta.delete()
        Log.i(
            TAG,
            "unduh selesai ${target.length()} byte " +
                "paralel=$parallel speedTerakhir=$speed B/s"
        )
        target
    } catch (e: CancellationException) {
        Log.i(TAG, "unduh dibatalkan, potongan disimpan resume")
        throw e
    } catch (e: UpdateException) {
        Log.w(TAG, "unduh gagal: ${e.message}")
        throw e
    } catch (e: UnknownHostException) {
        Log.w(TAG, "unduh gagal host, potongan disimpan")
        throw UpdateException(
            "Tidak bisa menjangkau server unduhan. " +
                "Periksa koneksi, coba lagi (dilanjutkan)."
        )
    } catch (e: SocketTimeoutException) {
        Log.w(TAG, "unduh timeout, potongan disimpan")
        throw UpdateException(
            "Unduhan kehabisan waktu. Coba lagi, " +
                "unduhan dilanjutkan dari potongan tersimpan."
        )
    } catch (e: SSLException) {
        Log.w(TAG, "unduh SSL gagal: ${e.message}")
        throw UpdateException(
            "Koneksi aman ke server gagal. Coba lagi, " +
                "atau ganti jaringan."
        )
    } catch (e: IOException) {
        if (!currentCoroutineContext().isActive) {
            Log.i(TAG, "unduh dibatalkan, potongan disimpan")
            throw CancellationException("Unduhan dibatalkan")
        }
        Log.w(TAG, "unduh IOException: ${e.message}")
        throw UpdateException(
            "Unduhan terputus (${e.message ?: "koneksi"}). " +
                "Coba lagi, unduhan dilanjutkan."
        )
    }
}

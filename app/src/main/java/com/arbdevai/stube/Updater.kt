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

data class UpdateInfo(
    val version: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String? = null
)

/** Rencana potongan unduhan paralel, murni untuk unit test. */
internal object DownloadChunks {
    const val COUNT = 4
    fun plan(total: Long, count: Int = COUNT): List<LongRange> {
        if (total <= 0) return emptyList()
        val n = count.coerceAtLeast(1)
        val size = (total + n - 1) / n
        return (0 until n).mapNotNull { i ->
            val start = i * size
            if (start >= total) null
            else start..minOf(total - 1, start + size - 1)
        }
    }
}

/** Kegagalan update dengan sebab bahasa manusia, siap tampil di panel. */
class UpdateException(message: String) : Exception(message)

/** Hasil cek update: tidak pernah null senyap. */
sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class UpToDate(val latestVersion: String) : UpdateCheckResult
    data class Failed(val message: String, val retryable: Boolean) :
        UpdateCheckResult
}

/**
 * Tahap panel update. Panel TIDAK hilang di tengah jalan: tap Update
 * mengubah tahap jadi Downloading (progres asli), lalu Verifying,
 * lalu NeedPermission atau Installing. Kegagalan tahap mana pun jadi
 * Failed di panel yang sama, bukan dialog hilang tanpa kabar.
 */
sealed interface UpdateUiState {
    val info: UpdateInfo

    data class Available(
        override val info: UpdateInfo,
        val note: String? = null
    ) : UpdateUiState

    data class Downloading(
        override val info: UpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSec: Long = 0L
    ) : UpdateUiState

    data class Verifying(
        override val info: UpdateInfo,
        val file: File
    ) : UpdateUiState

    data class NeedPermission(
        override val info: UpdateInfo,
        val file: File
    ) : UpdateUiState

    data class Installing(
        override val info: UpdateInfo,
        val file: File
    ) : UpdateUiState

    data class Failed(
        override val info: UpdateInfo,
        val message: String,
        val file: File? = null
    ) : UpdateUiState
}

/**
 * Cek update diam-diam tiap aplikasi dibuka; popup hanya bila ada versi
 * lebih baru. Semua tahap unduh/verifikasi/izin/installer dicatat ke
 * logcat tag STubeUpdate (tanpa data sensitif), tidak ada yang senyap.
 */
object Updater {
    private const val API =
        "https://api.github.com/repos/Sahalarbani/stube/releases/latest"
    private const val ASSET_PREFIX = "STube-"
    private const val TAG = "STubeUpdate"
    // Klien cek: callTimeout nyata agar jaringan merayap tidak
    // menggantung cek update ber-menit-menit (bug v0.8.2: panel
    // tidak muncul, tanpa log, tanpa retry).
    private val checkClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Klien unduh: tanpa callTimeout karena APK 38 MB di jaringan
    // lambat sah butuh lama; readTimeout menjaga koneksi mati.
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /**
     * Cek update dengan retry terbatas untuk kegagalan jaringan /
     * server sementara. Selalu mencatat mulai, tiap percobaan, HTTP
     * code, dan kelas exception ke STubeUpdate; hasil tidak pernah
     * null senyap.
     */
    suspend fun checkWithRetry(
        attempts: Int = 3
    ): UpdateCheckResult {
        var last: UpdateCheckResult.Failed? = null
        for (attempt in 1..attempts) {
            Log.i(
                TAG,
                "cek update mulai percobaan $attempt/$attempts " +
                    "lokal=${BuildConfig.VERSION_NAME}"
            )
            when (val result = checkOnce()) {
                is UpdateCheckResult.Failed -> {
                    last = result
                    if (!result.retryable || attempt == attempts) {
                        Log.w(
                            TAG,
                            "cek update gagal akhir: ${result.message}"
                        )
                        return result
                    }
                    val waitMs = attempt * 2_000L
                    Log.w(
                        TAG,
                        "cek update gagal percobaan $attempt: " +
                            "${result.message}; ulangi ${waitMs}ms lagi"
                    )
                    delay(waitMs)
                }
                else -> return result
            }
        }
        return last ?: UpdateCheckResult.Failed(
            "Cek update gagal tanpa sebab tercatat. Coba lagi.",
            retryable = true
        )
    }

    private suspend fun checkOnce(): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(API)
                    .header("Accept", "application/vnd.github+json")
                    .build()
                checkClient.newCall(request).execute().use { resp ->
                    Log.i(TAG, "cek update HTTP ${resp.code}")
                    if (!resp.isSuccessful) {
                        return@withContext UpdateCheckResult.Failed(
                            "Server update menolak cek " +
                                "(HTTP ${resp.code}). Coba lagi nanti.",
                            retryable = resp.code >= 500 ||
                                resp.code == 429
                        )
                    }
                    val body = resp.body?.string()
                    if (body.isNullOrBlank()) {
                        Log.w(TAG, "cek update gagal: body kosong")
                        return@withContext UpdateCheckResult.Failed(
                            "Jawaban server update kosong. Coba lagi.",
                            retryable = true
                        )
                    }
                    parseRelease(body, BuildConfig.VERSION_NAME).also {
                        Log.i(TAG, "cek update hasil: $it")
                    }
                }
            } catch (e: CancellationException) {
                Log.i(TAG, "cek update dibatalkan")
                throw e
            } catch (e: Exception) {
                Log.w(
                    TAG,
                    "cek update gagal ${e.javaClass.simpleName}: " +
                        "${e.message}"
                )
                UpdateCheckResult.Failed(
                    "Tidak bisa menjangkau server update " +
                        "(${e.javaClass.simpleName}). " +
                        "Periksa koneksi, lalu coba lagi.",
                    retryable = true
                )
            }
        }

    /**
     * Parse respons releases/latest. Murni (tanpa Android/network)
     * agar ter-unit-test. Asset wajib prefix "STube-" + ".apk":
     * updater lama di HP user mencari pola yang sama, jangan diganti.
     */
    internal fun parseRelease(
        jsonText: String,
        localVersion: String
    ): UpdateCheckResult {
        val json = try {
            JSONObject(jsonText)
        } catch (e: Exception) {
            return UpdateCheckResult.Failed(
                "Jawaban server update tidak terbaca. Coba lagi.",
                retryable = true
            )
        }
        val tag = json.optString("tag_name").removePrefix("v")
        if (tag.isBlank()) {
            return UpdateCheckResult.Failed(
                "Server update tidak memberi nomor versi. Coba lagi.",
                retryable = true
            )
        }
        val assets = json.optJSONArray("assets")
        var found: UpdateInfo? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name")
                if (name.startsWith(ASSET_PREFIX) &&
                    name.endsWith(".apk")
                ) {
                    found = UpdateInfo(
                        version = tag,
                        downloadUrl =
                            asset.optString("browser_download_url"),
                        sizeBytes = asset.optLong("size"),
                        sha256 = asset.optString("digest")
                            .removePrefix("sha256:")
                            .takeIf { it.length == 64 }
                    )
                    break
                }
            }
        }
        if (found == null || found.downloadUrl.isBlank()) {
            return UpdateCheckResult.Failed(
                "Rilis $tag belum punya file APK STube. " +
                    "Coba lagi nanti.",
                retryable = true
            )
        }
        return if (isNewer(tag, localVersion)) {
            UpdateCheckResult.Available(found)
        } else {
            UpdateCheckResult.UpToDate(tag)
        }
    }

    internal fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    /**
     * Unduh APK paralel 4 potongan Range + resume per potongan.
     * Probe Range 1 byte: 206 = paralel, 200 = server tidak
     * dukung Range, badan probe dipakai unduhan tunggal.
     * Batal/gagal TIDAK menghapus potongan: percobaan berikut
     * melanjutkan dari byte yang sudah masuk (meta versi+ukuran
     * +URL menjaga potongan versi lain tidak tercampur).
     * Selesai: gabung, cek ukuran + SHA-256 bila digest rilis ada.
     */
    suspend fun download(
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

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") {
            "%02x".format(it)
        }
    }

    /**
     * Verifikasi sebelum installer dibuka: ukuran persis sama dengan
     * asset rilis, APK terbaca PackageManager, package name sama, dan
     * versionCode lebih baru dari yang terpasang. Gagal = pesan jelas,
     * file rusak dihapus agar Coba lagi mengunduh ulang yang bersih.
     */
    suspend fun verify(context: Context, info: UpdateInfo, file: File) {
        withContext(Dispatchers.IO) {
            Log.i(TAG, "verifikasi mulai: ${file.length()} byte")
            fun fail(reason: String): Nothing {
                Log.w(TAG, "verifikasi gagal: $reason")
                file.delete()
                throw UpdateException(reason)
            }
            if (!file.exists() || file.length() == 0L) {
                fail("File update tidak ditemukan. Coba unduh lagi.")
            }
            info.sha256?.let { expected ->
                if (!sha256(file).equals(
                        expected, ignoreCase = true
                    )
                ) {
                    fail(
                        "SHA-256 file update tidak cocok, " +
                            "unduhan rusak. Coba unduh lagi."
                    )
                }
            }
            if (info.sizeBytes > 0 && file.length() != info.sizeBytes) {
                fail(
                    "Ukuran file tidak cocok (${file.length()} dari " +
                        "${info.sizeBytes} byte), unduhan rusak. Coba unduh lagi."
                )
            }
            val pkg = try {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES or
                        PackageManager.GET_ACTIVITIES
                )
            } catch (e: Exception) {
                Log.w(TAG, "verifikasi gagal: PackageManager ${e.message}")
                null
            } ?: fail("File update tidak terbaca sebagai APK utuh. Coba unduh lagi.")
            if (pkg.packageName != context.packageName) {
                fail("File update bukan untuk STube (${pkg.packageName}). Coba unduh lagi.")
            }
            val remoteCode = pkg.longVersionCode
            if (remoteCode <= BuildConfig.VERSION_CODE) {
                fail(
                    "File update versinya tidak lebih baru " +
                        "($remoteCode <= ${BuildConfig.VERSION_CODE}). Coba lagi nanti."
                )
            }
            Log.i(TAG, "verifikasi lolos: package=${pkg.packageName} versionCode=$remoteCode")
        }
    }

    /** Izin "install aplikasi tidak dikenal" khusus STube (Android 8+). */
    fun canInstall(context: Context): Boolean {
        val allowed = context.packageManager.canRequestPackageInstalls()
        Log.i(TAG, "izin install STube: $allowed")
        return allowed
    }

    /** Buka pengaturan izin install khusus STube, bukan pengaturan umum. */
    fun openInstallSettings(context: Context) {
        Log.i(TAG, "membuka pengaturan izin install STube")
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "pengaturan izin gagal dibuka: ${e.message}")
            throw UpdateException(
                "Pengaturan izin tidak bisa dibuka otomatis. Buka Pengaturan > " +
                    "Aplikasi > STube > Install aplikasi tidak dikenal, izinkan, " +
                    "lalu kembali ke sini."
            )
        }
    }

    /** Buka panel pemasang Android untuk APK yang sudah terverifikasi. */
    fun launchInstaller(context: Context, file: File) {
        Log.i(TAG, "membuka installer: ${file.length()} byte")
        try {
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Log.i(TAG, "intent installer terkirim")
        } catch (e: Exception) {
            Log.w(TAG, "installer gagal dibuka: ${e.message}")
            throw UpdateException(
                "Panel pemasang Android tidak bisa dibuka " +
                    "(${e.message ?: "sebab tidak diketahui"}). Coba lagi."
            )
        }
    }
}

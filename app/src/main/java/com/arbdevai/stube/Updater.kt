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
    internal const val API =
        "https://api.github.com/repos/Sahalarbani/stube/releases/latest"
    internal const val ASSET_PREFIX = "STube-"
    internal const val TAG = "STubeUpdate"
    // Klien cek: callTimeout nyata agar jaringan merayap tidak
    // menggantung cek update ber-menit-menit (bug v0.8.2: panel
    // tidak muncul, tanpa log, tanpa retry).
    internal val checkClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // Klien unduh: tanpa callTimeout karena APK 38 MB di jaringan
    // lambat sah butuh lama; readTimeout menjaga koneksi mati.
    internal val client = OkHttpClient.Builder()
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

    internal suspend fun checkOnce(): UpdateCheckResult =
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

}

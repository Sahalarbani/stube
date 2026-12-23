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
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class UpdateInfo(val version: String, val downloadUrl: String, val sizeBytes: Long)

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
        val totalBytes: Long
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
                        sizeBytes = asset.optLong("size")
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
     * Unduh APK ke file .part sambil melaporkan byte asli yang masuk.
     * Batal (coroutine dibatalkan) benar-benar menghentikan panggilan
     * jaringan dan menghapus file setengah jadi. File .apk hanya muncul
     * setelah unduhan utuh; verifikasi isi menyusul di [verify].
     */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Bersihkan sisa versi lama/setengah jadi agar tidak menumpuk.
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "STube-${info.version}.apk.part")
        val target = File(dir, "STube-${info.version}.apk")
        Log.i(TAG, "unduh mulai: versi=${info.version} target=${info.sizeBytes} byte")
        val call = client.newCall(Request.Builder().url(info.downloadUrl).build())
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw UpdateException(
                        "Server menolak unduhan (HTTP ${resp.code}). " +
                            "Coba lagi beberapa saat lagi."
                    )
                }
                val body = resp.body
                    ?: throw UpdateException("Unduhan kosong dari server. Coba lagi.")
                val total = if (info.sizeBytes > 0) info.sizeBytes else body.contentLength()
                var downloaded = 0L
                var lastPercent = -1
                var lastEmitMs = 0L
                onProgress(0L, total)
                body.byteStream().use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            val percent =
                                if (total > 0) (downloaded * 100 / total).toInt() else -1
                            if (percent != lastPercent || now - lastEmitMs >= 200) {
                                lastPercent = percent
                                lastEmitMs = now
                                onProgress(downloaded, total)
                            }
                        }
                    }
                }
                onProgress(downloaded, total)
                if (info.sizeBytes > 0 && downloaded != info.sizeBytes) {
                    throw UpdateException(
                        "Unduhan tidak utuh: masuk $downloaded dari " +
                            "${info.sizeBytes} byte. Koneksi mungkin terputus, coba lagi."
                    )
                }
                if (!part.renameTo(target)) {
                    throw UpdateException(
                        "File hasil unduhan tidak bisa disiapkan. " +
                            "Periksa ruang penyimpanan, lalu coba lagi."
                    )
                }
                Log.i(TAG, "unduh selesai: ${target.length()} byte")
                target
            }
        } catch (e: CancellationException) {
            part.delete()
            Log.i(TAG, "unduh dibatalkan user, file .part dihapus")
            throw e
        } catch (e: UpdateException) {
            part.delete()
            Log.w(TAG, "unduh gagal: ${e.message}")
            throw e
        } catch (e: UnknownHostException) {
            part.delete()
            Log.w(TAG, "unduh gagal: host tidak terjangkau")
            throw UpdateException(
                "Tidak bisa menjangkau server unduhan. " +
                    "Periksa koneksi internet, lalu coba lagi."
            )
        } catch (e: SocketTimeoutException) {
            part.delete()
            Log.w(TAG, "unduh gagal: timeout")
            throw UpdateException(
                "Unduhan kehabisan waktu, koneksi terlalu lambat atau terputus. Coba lagi."
            )
        } catch (e: SSLException) {
            part.delete()
            Log.w(TAG, "unduh gagal SSLException: ${e.message}")
            throw UpdateException(
                "Koneksi aman ke server gagal. Coba lagi, atau ganti jaringan."
            )
        } catch (e: IOException) {
            part.delete()
            // Pembatalan OkHttp muncul sebagai IOException("Canceled"),
            // bukan CancellationException; bedakan dari putus koneksi.
            if (!currentCoroutineContext().isActive) {
                Log.i(TAG, "unduh dibatalkan user, file .part dihapus")
                throw CancellationException("Unduhan dibatalkan")
            }
            Log.w(TAG, "unduh gagal IOException: ${e.message}")
            throw UpdateException(
                "Unduhan terputus di tengah jalan (${e.message ?: "koneksi bermasalah"}). " +
                    "Coba lagi."
            )
        } finally {
            cancelHandle.dispose()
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

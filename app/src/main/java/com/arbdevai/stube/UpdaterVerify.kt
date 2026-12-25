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
 * Verifikasi sebelum installer dibuka: ukuran persis sama dengan
 * asset rilis, APK terbaca PackageManager, package name sama, dan
 * versionCode lebih baru dari yang terpasang. Gagal = pesan jelas,
 * file rusak dihapus agar Coba lagi mengunduh ulang yang bersih.
 */
internal suspend fun Updater.verify(context: Context, info: UpdateInfo, file: File) {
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

/** Buka panel pemasang Android untuk APK yang sudah terverifikasi. */
internal fun Updater.launchInstaller(context: Context, file: File) {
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

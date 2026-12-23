package com.arbdevai.stube

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

data class UpdateInfo(val version: String, val downloadUrl: String, val sizeBytes: Long)

/**
 * Cek update diam-diam tiap aplikasi dibuka; popup hanya bila ada versi
 * lebih baru. Kegagalan dicatat ke logcat tag STubeUpdate, tidak senyap.
 */
object Updater {
    private const val API =
        "https://api.github.com/repos/Sahalarbani/stube/releases/latest"
    private const val ASSET_PREFIX = "STube-"
    private val client = OkHttpClient()

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(API)
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("STubeUpdate", "cek gagal HTTP ${resp.code}")
                    return@withContext null
                }
                val json = JSONObject(resp.body?.string() ?: "{}")
                val tag = json.optString("tag_name").removePrefix("v")
                val assets = json.optJSONArray("assets")
                var found: UpdateInfo? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name")
                        if (name.startsWith(ASSET_PREFIX) && name.endsWith(".apk")) {
                            found = UpdateInfo(
                                version = tag,
                                downloadUrl = asset.optString("browser_download_url"),
                                sizeBytes = asset.optLong("size")
                            )
                            break
                        }
                    }
                }
                Log.i(
                    "STubeUpdate",
                    "cek update: lokal=${BuildConfig.VERSION_NAME} tag=$tag " +
                        "asset=${found != null}"
                )
                if (found != null && isNewer(tag, BuildConfig.VERSION_NAME)) found else null
            }
        } catch (e: Exception) {
            Log.w("STubeUpdate", "cek gagal: ${e.message}")
            null
        }
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    suspend fun downloadAndInstall(context: Context, info: UpdateInfo) {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "STube-${info.version}.apk")
            val request = Request.Builder().url(info.downloadUrl).build()
            client.newCall(request).execute().use { resp ->
                check(resp.isSuccessful) { "Unduhan gagal HTTP ${resp.code}" }
                val body = resp.body ?: error("Unduhan kosong")
                target.outputStream().use { out -> body.byteStream().copyTo(out) }
            }
            target
        }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

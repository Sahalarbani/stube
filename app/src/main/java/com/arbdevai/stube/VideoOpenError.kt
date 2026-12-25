package com.arbdevai.stube

/**
 * Klasifikasi kegagalan membuka video (murni, unit-test JVM).
 *
 * Bukti HP 2026-12-25 22:10: extractor melempar
 * `Got error UNPLAYABLE: "This video is not available"` dan UI
 * menampilkannya mentah sebagai error feed penuh, daftar video
 * hilang, terasa freeze. Video seperti ini permanen tidak bisa
 * diputar dari STube: pesan harus bahasa Indonesia yang jujur,
 * daftar tetap tampil, dan autoplay antrean melewatinya, bukan
 * berhenti mati di video itu.
 */
data class VideoOpenFailure(
    /** true = mencoba lagi video sama tidak akan berhasil. */
    val permanent: Boolean,
    /** Pesan siap tampil ke user (Indonesia). */
    val message: String
)

object VideoOpenError {

    fun classify(rawMessage: String?): VideoOpenFailure {
        val raw = rawMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            "unplayable" in lower ||
                "this video is not available" in lower ||
                "video unavailable" in lower ||
                "not available in your country" in lower ||
                "blocked in your country" in lower ->
                VideoOpenFailure(
                    permanent = true,
                    message = "Video ini tidak tersedia untuk " +
                        "diputar (dihapus, dibatasi wilayah, " +
                        "atau diblokir pemiliknya). Pilih " +
                        "video lain."
                )
            "private video" in lower ||
                "this video is private" in lower ->
                VideoOpenFailure(
                    permanent = true,
                    message = "Video ini privat, tidak bisa " +
                        "diputar. Pilih video lain."
                )
            "age" in lower && "restrict" in lower ||
                "sign in to confirm your age" in lower ->
                VideoOpenFailure(
                    permanent = true,
                    message = "Video ini dibatasi umur dan " +
                        "butuh verifikasi akun. Pilih video lain."
                )
            "copyright" in lower ||
                "removed by the uploader" in lower ||
                "account associated with this video has been " +
                "terminated" in lower ->
                VideoOpenFailure(
                    permanent = true,
                    message = "Video ini sudah dihapus atau " +
                        "diblokir hak cipta. Pilih video lain."
                )
            "tidak ada stream yang bisa diputar" in lower ->
                VideoOpenFailure(
                    permanent = true,
                    message = "Video ini tidak punya stream " +
                        "yang bisa diputar. Pilih video lain."
                )
            else -> VideoOpenFailure(
                permanent = false,
                message = "Gagal membuka video, jaringan " +
                    "mungkin lambat atau terputus. Coba lagi " +
                    "atau pilih video lain."
            )
        }
    }
}

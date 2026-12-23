package com.arbdevai.stube

/**
 * Deskripsi video (Rilis C): fungsi murni, unit-test JVM.
 * StreamInfo.description YouTube umumnya HTML; tag tidak boleh
 * bocor ke UI, line break dipertahankan, link eksternal jadi
 * teks biasa (keputusan roxmax tahap 1), timestamp bisa ditekan.
 */
object DescriptionText {
    const val MAX_CHARS = 10_000

    fun stripHtml(raw: String): String = raw
        .replace(Regex("<br[^>]*>", RegexOption.IGNORE_CASE), "\n")
        .replace(
            Regex("</(p|div|h[1-6])\\s*>", RegexOption.IGNORE_CASE),
            "\n\n"
        )
        .replace(Regex("</li\\s*>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("&#(\\d+);")) { m ->
            m.groupValues[1].toIntOrNull()
                ?.takeIf { it in 1..0x10FFFF }
                ?.let { String(Character.toChars(it)) }
                ?: m.value
        }
        .replace(Regex("&#[xX]([0-9a-fA-F]+);")) { m ->
            m.groupValues[1].toIntOrNull(16)
                ?.takeIf { it in 1..0x10FFFF }
                ?.let { String(Character.toChars(it)) }
                ?: m.value
        }
        // &amp; terakhir agar &amp;lt; tidak jadi <.
        .replace("&amp;", "&")
        .lines().joinToString("\n") { it.trimEnd() }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    /** Null bila kosong; cap panjang agar extras sesi aman. */
    fun clean(raw: String?): String? {
        val text = raw?.let { stripHtml(it) }
            ?.takeIf { it.isNotBlank() } ?: return null
        if (text.length <= MAX_CHARS) return text
        // Potong di batas kata + penanda, jangan tengah kata/
        // timestamp (syarat roxmax).
        val cut = text.take(MAX_CHARS)
        val boundary = cut.lastIndexOf(' ')
            .takeIf { it > MAX_CHARS - 200 } ?: MAX_CHARS
        return cut.take(boundary).trimEnd() + " \u2026"
    }

    data class Timestamp(val start: Int, val end: Int, val ms: Long)

    private val TS = Regex(
        "(?<![0-9A-Za-z:])" +
            "(?:(\\d{1,2}):([0-5]\\d):([0-5]\\d)" +
            "|(\\d{1,3}):([0-5]\\d))" +
            "(?![0-9:])"
    )

    fun timestamps(
        text: String,
        durationMs: Long = 0
    ): List<Timestamp> =
        TS.findAll(text).map { m ->
            val h = m.groupValues[1].toLongOrNull() ?: 0
            val min = m.groupValues[2].toLongOrNull()
                ?: m.groupValues[4].toLong()
            val sec = m.groupValues[3].toLongOrNull()
                ?: m.groupValues[5].toLong()
            Timestamp(
                m.range.first, m.range.last + 1,
                ((h * 60 + min) * 60 + sec) * 1000
            )
        }.filter { durationMs <= 0 || it.ms <= durationMs }
            .toList()

    /** "3 hari lalu" dari epoch ms; null bila tidak diketahui. */
    fun relativeUpload(uploadMs: Long, nowMs: Long): String? {
        if (uploadMs <= 0) return null
        val diff = nowMs - uploadMs
        if (diff < 0) return null
        val menit = diff / 60_000
        val jam = menit / 60
        val hari = jam / 24
        return when {
            menit < 1 -> "baru saja"
            menit < 60 -> "$menit menit lalu"
            jam < 24 -> "$jam jam lalu"
            hari < 7 -> "$hari hari lalu"
            hari < 30 -> "${hari / 7} minggu lalu"
            hari < 365 -> "${hari / 30} bulan lalu"
            else -> "${hari / 365} tahun lalu"
        }
    }
}

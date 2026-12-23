package com.arbdevai.stube

/**
 * Identitas channel kanonis (murni, unit-test JVM): ID UC dari
 * /channel/UC... adalah identitas utama; @handle cadangan;
 * nama channel TIDAK pernah jadi identitas (dua channel bisa
 * bernama sama, vonis roxmax halaman channel).
 */
fun canonicalChannelUrl(raw: String?): String? {
    val url = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val id = Regex("""/channel/(UC[A-Za-z0-9_-]+)""")
        .find(url)?.groupValues?.get(1)
    if (id != null) return "https://www.youtube.com/channel/$id"
    val handle = Regex("""youtube\.com/(@[A-Za-z0-9_.-]+)""")
        .find(url)?.groupValues?.get(1)
    if (handle != null) return "https://www.youtube.com/$handle"
    // Legacy /c/... dan /user/... eksplisit saja; URL
    // youtube.com lain (/watch, /results) BUKAN channel dan
    // harus null agar jalur resolve-on-press yang bekerja.
    val legacy = Regex(
        """youtube\\.com/((?:c|user)/[A-Za-z0-9_.-]+)"""
    ).find(url)?.groupValues?.get(1)
    if (legacy != null) return "https://www.youtube.com/$legacy"
    return null
}

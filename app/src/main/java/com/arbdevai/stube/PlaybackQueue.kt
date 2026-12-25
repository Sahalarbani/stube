package com.arbdevai.stube

/**
 * Satu entri antrean pemutaran: identitas halaman video (belum
 * ter-resolve jadi stream). Stream di-resolve service tepat saat
 * entri akan diputar, bukan di muka untuk seluruh antrean (URL
 * stream kedaluwarsa, resolve massal boros jaringan).
 */
data class QueueEntry(
    val url: String,
    val title: String,
    val uploader: String,
    val thumbnail: String?,
    val durationSec: Long,
    val viewCount: Long,
    val isLive: Boolean = false,
    val uploaderAvatar: String? = null,
    val uploaderUrl: String? = null,
    val description: String? = null,
    val likeCount: Long = -1,
    val uploadDateMs: Long = -1
) {
    fun toVideoItem(): VideoItem = VideoItem(
        url = url,
        title = title,
        uploader = uploader,
        durationSec = durationSec,
        viewCount = viewCount,
        thumbnail = thumbnail,
        isLive = isLive,
        uploaderAvatar = uploaderAvatar,
        uploaderUrl = uploaderUrl
    )

    companion object {
        fun of(item: VideoItem): QueueEntry = QueueEntry(
            url = item.url,
            title = item.title,
            uploader = item.uploader,
            thumbnail = item.thumbnail,
            durationSec = item.durationSec,
            viewCount = item.viewCount,
            isLive = item.isLive,
            uploaderAvatar = item.uploaderAvatar,
            uploaderUrl = item.uploaderUrl
        )
    }
}

/**
 * Antrean pemutaran MILIK service (murni, tanpa Android, unit-test
 * JVM). Inilah yang membuat tombol next/prev panel/notifikasi/
 * headset benar-benar bekerja walau activity mati: service yang
 * memegang current + upcoming + history, bukan handler UI.
 *
 * Pola peek/commit: entri berikutnya hanya benar-benar berpindah
 * sesudah resolve stream berhasil; resolve gagal tidak menelan
 * entri antrean.
 */
class PlaybackQueue {
    var current: QueueEntry? = null
        private set
    var upcoming: List<QueueEntry> = emptyList()
        private set
    var history: List<QueueEntry> = emptyList()
        private set
    var autoplay: Boolean = true

    val hasNext: Boolean get() = upcoming.isNotEmpty()
    val hasPrevious: Boolean get() = history.isNotEmpty()

    /**
     * Item baru diputar dari UI. URL sama = ganti kualitas item
     * yang sama, antrean dipertahankan. URL beda = sesi antrean
     * baru: upcoming/history lama dibuang sampai UI menyinkronkan
     * antrean barunya (syncUpcoming), agar next tidak melompat ke
     * antrean video sebelumnya.
     */
    fun setCurrent(entry: QueueEntry) {
        if (current?.url == entry.url) {
            current = entry
            return
        }
        current = entry
        upcoming = emptyList()
        history = emptyList()
    }

    /**
     * Sinkron antrean dari UI (hasil ranker Berikutnya). Hanya
     * diterima bila [forCurrentUrl] masih video yang diputar;
     * sinkron basi (user sudah pindah video) ditolak agar tidak
     * menimpa antrean yang benar. Mengembalikan true bila diterima.
     */
    fun syncUpcoming(
        forCurrentUrl: String,
        entries: List<QueueEntry>,
        autoplay: Boolean
    ): Boolean {
        if (current?.url != forCurrentUrl) return false
        upcoming = entries.filter { it.url != forCurrentUrl }
            .distinctBy { it.url }
        this.autoplay = autoplay
        return true
    }

    fun peekNext(): QueueEntry? = upcoming.firstOrNull()

    /** Pindah ke entri berikutnya sesudah resolve berhasil. */
    fun commitNext(): QueueEntry? {
        val next = upcoming.firstOrNull() ?: return null
        current?.let { history = (history + it).takeLast(MAX_HISTORY) }
        upcoming = upcoming.drop(1)
        current = next
        return next
    }

    /**
     * Buang entri berikutnya yang terbukti permanen tidak bisa
     * diputar (UNPLAYABLE/privat/dihapus) agar autoplay lanjut
     * ke entri sesudahnya, bukan berhenti mati. Hanya membuang
     * bila kepala antrean masih entri itu; mengembalikan true
     * bila benar dibuang.
     */
    fun dropNext(url: String): Boolean {
        if (upcoming.firstOrNull()?.url != url) return false
        upcoming = upcoming.drop(1)
        return true
    }

    fun peekPrevious(): QueueEntry? = history.lastOrNull()

    /** Kembali ke entri sebelumnya sesudah resolve berhasil. */
    fun commitPrevious(): QueueEntry? {
        val previous = history.lastOrNull() ?: return null
        history = history.dropLast(1)
        current?.let { upcoming = listOf(it) + upcoming }
        current = previous
        return previous
    }

    fun clear() {
        current = null
        upcoming = emptyList()
        history = emptyList()
    }

    companion object {
        const val MAX_HISTORY = 20
    }
}

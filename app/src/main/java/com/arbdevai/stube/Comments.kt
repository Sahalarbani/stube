package com.arbdevai.stube

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem

/**
 * Komentar Rilis D (pilihan user 2026-12-23: kartu preview
 * di bawah deskripsi, ketuk = sheet semua komentar seperti
 * YouTube ori). API exact NewPipeExtractor v0.27.2
 * diverifikasi artefak JitPack resmi
 * (review/stube-comments-api-v0272.txt): CommentsInfo
 * .getInfo(url watch), getMoreItems(info, page),
 * isCommentsDisabled, getCommentsCount (-1 mati, 0 bisa
 * gagal hitung -> label angka hanya >0). StreamInfo tidak
 * punya jumlah komentar, jadi preview fetch halaman pertama
 * di latar sesudah player jalan (tidak menahan ekstraksi/
 * playback), sheet memakai data yang sama + pagination.
 * Balasan tahap 2 (jumlah saja ditampilkan), tap komentator
 * ke channel tahap 2.
 */

data class CommentItem(
    val id: String,
    val author: String,
    val avatar: String?,
    val text: String,
    val likeCount: Int,
    val replyCount: Int,
    val pinned: Boolean,
    val heartedByUploader: Boolean,
    val channelOwner: Boolean,
    val edited: Boolean,
    val textualDate: String?,
    val streamPositionSec: Int
)

data class CommentsData(
    val url: String,
    val disabled: Boolean,
    val count: Int,
    val items: List<CommentItem>,
    // Opaque pagination extractor; hanya hidup di memori.
    val info: CommentsInfo? = null,
    val nextPage: Page? = null
)

/** Logika murni pagination komentar; unit-test JVM. */
object CommentsMerge {
    /**
     * Batas item terakumulasi per video (syarat merge
     * roxmax): cache + daftar sheet tidak tumbuh tanpa
     * batas saat user scroll pagination jauh. 300 sama
     * dengan cap antrean manual playlist.
     */
    const val MAX_ITEMS = 300

    /** Potong ke batas item, urutan asli jaga. */
    fun cap(items: List<CommentItem>): List<CommentItem> =
        if (items.size <= MAX_ITEMS) items
        else items.take(MAX_ITEMS)

    /** Append halaman berikut, dedup id, urutan asli jaga. */
    fun append(
        existing: List<CommentItem>,
        page: List<CommentItem>
    ): List<CommentItem> {
        val seen = existing.mapTo(mutableSetOf()) { it.id }
        return cap(existing + page.filter { seen.add(it.id) })
    }

    /**
     * Boleh minta halaman berikut: ada continuation, tidak
     * sedang memuat, dan error sebelumnya sudah di-retry
     * manual (bukan loop otomatis saat scroll diam).
     */
    fun shouldLoadMore(
        hasNextPage: Boolean,
        loadingMore: Boolean,
        moreError: Boolean,
        itemCount: Int = 0
    ): Boolean = hasNextPage && !loadingMore && !moreError &&
        itemCount < MAX_ITEMS

    /** Preview kartu = komentar pertama urutan YouTube. */
    fun preview(data: CommentsData?): CommentItem? =
        data?.items?.firstOrNull()
}

object CommentsRepo {
    // Cache per video selama sesi player: buka-tutup sheet /
    // minimize-expand tidak fetch ulang di jaringan jittery.
    // Item terakumulasi pagination ikut tersimpan.
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val cache =
        mutableMapOf<String, Pair<Long, CommentsData>>()

    private fun CommentsInfoItem.toItem(): CommentItem =
        CommentItem(
            id = commentId ?: "",
            author = uploaderName ?: "",
            avatar = uploaderAvatars
                .maxByOrNull { it.width }?.url,
            text = DescriptionText.stripHtml(
                commentText?.content() ?: ""
            ),
            likeCount = likeCount,
            replyCount = replyCount,
            pinned = isPinned,
            heartedByUploader = isHeartedByUploader,
            channelOwner = isChannelOwner,
            edited = isEdited,
            textualDate = textualUploadDate
                ?.takeIf { it.isNotBlank() },
            streamPositionSec = streamPosition
        )

    suspend fun first(
        url: String,
        forceRefresh: Boolean = false
    ): CommentsData = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        if (!forceRefresh) {
            synchronized(cache) {
                cache[url]?.let { (at, data) ->
                    if (System.currentTimeMillis() - at <
                        CACHE_TTL_MS
                    ) {
                        return@withContext data
                    }
                }
            }
        }
        val info = CommentsInfo.getInfo(url)
        val items = CommentsMerge.cap(
            info.relatedItems
                .map { it.toItem() }
                .filter { it.id.isNotEmpty() }
                .distinctBy { it.id }
        )
        val data = CommentsData(
            url = url,
            disabled = info.isCommentsDisabled,
            count = info.commentsCount,
            items = items,
            info = info,
            nextPage = info.nextPage?.takeIf {
                items.size < CommentsMerge.MAX_ITEMS
            }
        )
        Log.i(
            "STubeComments",
            "first items=${items.size} count=${data.count} " +
                "disabled=${data.disabled} " +
                "next=${data.nextPage != null}"
        )
        store(data)
        data
    }

    /**
     * Halaman berikut. Kosong + errors = gagal (throw agar UI
     * menampilkan baris Coba lagi, daftar utuh); kosong tanpa
     * error / tanpa item baru = berhenti jujur (next null),
     * tidak loop continuation yang sama.
     */
    suspend fun more(
        data: CommentsData
    ): CommentsData = withContext(Dispatchers.IO) {
        ExtractorRepo.ensureInit()
        val info = data.info ?: return@withContext data
        val page = data.nextPage
            ?.takeIf { !it.url.isNullOrEmpty() }
            ?: return@withContext data.copy(nextPage = null)
        val more = CommentsInfo.getMoreItems(info, page)
        val pageItems = more.items
            .map { it.toItem() }
            .filter { it.id.isNotEmpty() }
        if (pageItems.isEmpty() && more.errors.isNotEmpty()) {
            throw IllegalStateException(
                "Halaman komentar berikut gagal dimuat."
            )
        }
        val merged = CommentsMerge.append(data.items, pageItems)
        val grew = merged.size > data.items.size
        val capped = merged.size >= CommentsMerge.MAX_ITEMS
        val updated = data.copy(
            items = merged,
            nextPage = if (grew && !capped) more.nextPage else null
        )
        Log.i(
            "STubeComments",
            "more +${merged.size - data.items.size} " +
                "total=${merged.size} " +
                "next=${updated.nextPage != null}"
        )
        store(updated)
        updated
    }

    private fun store(data: CommentsData) {
        // Pertahanan terakhir batas cache: apa pun jalur
        // masuknya, item tersimpan tidak lewat MAX_ITEMS;
        // terpotong = pagination berhenti (next null),
        // bukan continuation melompat item yang dibuang.
        val bounded = if (
            data.items.size > CommentsMerge.MAX_ITEMS
        ) {
            data.copy(
                items = CommentsMerge.cap(data.items),
                nextPage = null
            )
        } else {
            data
        }
        synchronized(cache) {
            cache[bounded.url] =
                System.currentTimeMillis() to bounded
            if (cache.size > 8) {
                cache.remove(cache.keys.first())
            }
        }
    }

    /** Cache segar tanpa fetch (preview instan expand ulang). */
    fun cached(url: String): CommentsData? =
        synchronized(cache) {
            cache[url]?.takeIf {
                System.currentTimeMillis() - it.first <
                    CACHE_TTL_MS
            }?.second
        }

    /** Buang cache video (retry manual sesudah gagal total). */
    fun evict(url: String) {
        synchronized(cache) { cache.remove(url) }
    }
}

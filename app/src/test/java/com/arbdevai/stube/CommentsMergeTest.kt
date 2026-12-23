package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentsMergeTest {
    private fun item(id: String) = CommentItem(
        id = id, author = "@$id", avatar = null,
        text = "isi $id", likeCount = 0, replyCount = 0,
        pinned = false, heartedByUploader = false,
        channelOwner = false, edited = false,
        textualDate = null, streamPositionSec = -1
    )

    @Test
    fun appendDedupIdUrutanJaga() {
        val merged = CommentsMerge.append(
            listOf(item("a"), item("b")),
            listOf(item("b"), item("c"), item("c"), item("d"))
        )
        assertEquals(
            listOf("a", "b", "c", "d"),
            merged.map { it.id }
        )
    }

    @Test
    fun appendHalamanKosongTidakBerubah() {
        val existing = listOf(item("a"))
        assertEquals(
            existing,
            CommentsMerge.append(existing, emptyList())
        )
    }

    @Test
    fun shouldLoadMoreHanyaBilaAman() {
        assertTrue(
            CommentsMerge.shouldLoadMore(
                hasNextPage = true,
                loadingMore = false,
                moreError = false
            )
        )
        assertFalse(
            CommentsMerge.shouldLoadMore(
                hasNextPage = false,
                loadingMore = false,
                moreError = false
            )
        )
        assertFalse(
            CommentsMerge.shouldLoadMore(
                hasNextPage = true,
                loadingMore = true,
                moreError = false
            )
        )
        // Error halaman berikut: retry manual, bukan loop
        // otomatis selama scroll diam di bawah.
        assertFalse(
            CommentsMerge.shouldLoadMore(
                hasNextPage = true,
                loadingMore = false,
                moreError = true
            )
        )
    }

    @Test
    fun capBatasItemCacheDanPaginationBerhenti() {
        val many = (0 until CommentsMerge.MAX_ITEMS + 50)
            .map { item("id$it") }
        assertEquals(
            CommentsMerge.MAX_ITEMS,
            CommentsMerge.cap(many).size
        )
        // Append melewati batas terpotong, bukan tumbuh.
        val merged = CommentsMerge.append(
            many.take(CommentsMerge.MAX_ITEMS - 1),
            listOf(item("baru1"), item("baru2"))
        )
        assertEquals(CommentsMerge.MAX_ITEMS, merged.size)
        assertEquals("baru1", merged.last().id)
        // Di batas: pagination tidak minta halaman lagi.
        assertFalse(
            CommentsMerge.shouldLoadMore(
                hasNextPage = true,
                loadingMore = false,
                moreError = false,
                itemCount = CommentsMerge.MAX_ITEMS
            )
        )
        assertTrue(
            CommentsMerge.shouldLoadMore(
                hasNextPage = true,
                loadingMore = false,
                moreError = false,
                itemCount = CommentsMerge.MAX_ITEMS - 1
            )
        )
    }

    @Test
    fun previewKomentarPertamaAtauNull() {
        assertNull(CommentsMerge.preview(null))
        assertNull(
            CommentsMerge.preview(
                CommentsData(
                    url = "u", disabled = true,
                    count = -1, items = emptyList()
                )
            )
        )
        val data = CommentsData(
            url = "u", disabled = false, count = 2,
            items = listOf(item("x"), item("y"))
        )
        assertEquals("x", CommentsMerge.preview(data)?.id)
    }
}

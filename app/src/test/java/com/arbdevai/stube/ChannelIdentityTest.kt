package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelIdentityTest {
    @Test
    fun idUcKanonis() {
        assertEquals(
            "https://www.youtube.com/channel/UCabc-123_X",
            canonicalChannelUrl(
                "https://www.youtube.com/channel/UCabc-123_X" +
                    "?si=xyz"
            )
        )
    }

    @Test
    fun handleCadangan() {
        assertEquals(
            "https://www.youtube.com/@anggaraofficiall",
            canonicalChannelUrl(
                "https://www.youtube.com/@anggaraofficiall/videos"
            )
        )
    }

    @Test
    fun kosongDanBukanYoutubeNull() {
        assertNull(canonicalChannelUrl(null))
        assertNull(canonicalChannelUrl(""))
        assertNull(canonicalChannelUrl("Anggara Officiall Dj"))
    }

    @Test
    fun urlWatchBukanChannel() {
        assertNull(
            canonicalChannelUrl(
                "https://www.youtube.com/watch?v=abc"
            )
        )
        assertNull(
            canonicalChannelUrl(
                "https://www.youtube.com/results?search_query=x"
            )
        )
    }

    @Test
    fun legacyCDanUserKanonis() {
        assertEquals(
            "https://www.youtube.com/c/NamaChannel",
            canonicalChannelUrl(
                "https://www.youtube.com/c/NamaChannel/videos"
            )
        )
        assertEquals(
            "https://www.youtube.com/user/namachannel",
            canonicalChannelUrl(
                "https://www.youtube.com/user/namachannel"
            )
        )
    }

    @Test
    fun uploaderUrlAntreanTidakHilang() {
        val item = VideoItem(
            url = "https://www.youtube.com/watch?v=abc",
            title = "t",
            uploader = "c",
            durationSec = 10,
            viewCount = 0,
            thumbnail = null,
            uploaderUrl =
                "https://www.youtube.com/channel/UCabc"
        )
        assertEquals(
            item.uploaderUrl,
            QueueEntry.of(item).toVideoItem().uploaderUrl
        )
    }
}

package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DescriptionTest {
    @Test fun stripHtmlJagaLineBreakDanEntitas() {
        val out = DescriptionText.stripHtml(
            "Halo <b>dunia</b><br>baris &amp; dua &lt;3" +
                "<br><a href=\"https://x\">link</a>"
        )
        assertEquals("Halo dunia\nbaris & dua <3\nlink", out)
    }

    @Test fun cleanKosongNullDanCap() {
        assertNull(DescriptionText.clean(null))
        assertNull(DescriptionText.clean("<br>  "))
        val capped = DescriptionText.clean(
            "kata ".repeat(5_000)
        )!!
        assertTrue(capped.length <= DescriptionText.MAX_CHARS + 2)
        assertTrue(capped.endsWith("\u2026"))
    }

    @Test fun timestampParse() {
        val ts = DescriptionText.timestamps(
            "intro 0:00 verse 1:23 chorus 1:02:03 bukan 12:99"
        )
        assertEquals(3, ts.size)
        assertEquals(0L, ts[0].ms)
        assertEquals(83_000L, ts[1].ms)
        assertEquals(3_723_000L, ts[2].ms)
    }

    @Test fun stripEntitasNumerikDanBlok() {
        assertEquals(
            "a\u2019b\n\nc\n\nd",
            DescriptionText.stripHtml(
                "<p>a&#8217;b</p><div>c</div>" +
                    "<ul><li>d</li></ul>"
            )
        )
        // &amp;lt; tetap teks literal, bukan <
        assertEquals(
            "&lt;b&gt;",
            DescriptionText.stripHtml("&amp;lt;b&amp;gt;")
        )
    }

    @Test fun timestampMenitPanjangDanGuardDurasi() {
        val ts = DescriptionText.timestamps(
            "bab 75:30 jam 19:45 kode abc1:23 rasio 16:9"
        )
        assertEquals(2, ts.size)
        assertEquals(4_530_000L, ts[0].ms)
        // Durasi 10 menit: 19:45 (jam dinding) bukan tombol seek.
        val pendek = DescriptionText.timestamps(
            "mulai 0:30 jam 19:45", durationMs = 600_000
        )
        assertEquals(1, pendek.size)
        assertEquals(30_000L, pendek[0].ms)
    }

    @Test fun relatifIndonesia() {
        val now = 1_700_000_000_000L
        assertNull(DescriptionText.relativeUpload(-1, now))
        assertEquals(
            "3 hari lalu",
            DescriptionText.relativeUpload(now - 3 * 86_400_000L, now)
        )
        assertEquals(
            "2 tahun lalu",
            DescriptionText.relativeUpload(now - 800 * 86_400_000L, now)
        )
        assertTrue(
            DescriptionText.relativeUpload(now, now) == "baru saja"
        )
    }
}

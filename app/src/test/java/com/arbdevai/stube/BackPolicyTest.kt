package com.arbdevai.stube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackPolicyTest {
    @Test
    fun berandaKeluarTabLainPulangBeranda() {
        assertEquals(
            BackAction.EXIT_APP,
            BackPolicy.decide(BackState())
        )
        assertEquals(
            BackAction.GO_HOME_TAB,
            BackPolicy.decide(BackState(homeTabActive = false))
        )
    }

    @Test
    fun lapisanChannelPlaylistBertingkat() {
        assertEquals(
            BackAction.CLOSE_CHANNEL_ABOVE_PLAYLIST,
            BackPolicy.decide(
                BackState(
                    channelAbovePlaylist = true,
                    channelOpen = true,
                    playlistOpen = true,
                    homeTabActive = false
                )
            )
        )
        assertEquals(
            BackAction.CLOSE_PLAYLIST,
            BackPolicy.decide(
                BackState(channelOpen = true, playlistOpen = true)
            )
        )
        assertEquals(
            BackAction.CLOSE_CHANNEL,
            BackPolicy.decide(BackState(channelOpen = true))
        )
    }

    @Test
    fun playerFullscreenSheetSearchDiAtasLapisan() {
        val layers = BackState(
            channelOpen = true,
            playlistOpen = true,
            searchOpen = true
        )
        assertEquals(
            BackAction.CLOSE_DIALOG_OR_SHEET,
            BackPolicy.decide(
                layers.copy(dialogOpen = true, fullscreen = true)
            )
        )
        assertEquals(
            BackAction.EXIT_FULLSCREEN,
            BackPolicy.decide(
                layers.copy(
                    fullscreen = true,
                    playerSheetOpen = true,
                    playerExpanded = true
                )
            )
        )
        assertEquals(
            BackAction.CLOSE_PLAYER_SHEET,
            BackPolicy.decide(
                layers.copy(
                    playerSheetOpen = true,
                    playerExpanded = true
                )
            )
        )
        assertEquals(
            BackAction.MINIMIZE_PLAYER,
            BackPolicy.decide(layers.copy(playerExpanded = true))
        )
        assertEquals(
            BackAction.CLOSE_SEARCH,
            BackPolicy.decide(layers)
        )
    }

    @Test
    fun resolvingDanErrorChannelBisaDibatalkanBack() {
        assertEquals(
            BackAction.CANCEL_CHANNEL_RESOLVING,
            BackPolicy.decide(
                BackState(
                    channelResolving = true,
                    channelErrorOpen = true,
                    playlistOpen = true
                )
            )
        )
        assertEquals(
            BackAction.CLOSE_CHANNEL_ERROR,
            BackPolicy.decide(
                BackState(
                    channelErrorOpen = true,
                    playlistOpen = true
                )
            )
        )
    }

    @Test
    fun webPopupGoBackLaluPulangBeranda() {
        val web = BackState(
            webTabActive = true,
            homeTabActive = false
        )
        assertEquals(
            BackAction.CLOSE_WEB_POPUP,
            BackPolicy.decide(
                web.copy(webPopupOpen = true, webCanGoBack = true)
            )
        )
        assertEquals(
            BackAction.WEB_GO_BACK,
            BackPolicy.decide(web.copy(webCanGoBack = true))
        )
        assertEquals(
            BackAction.GO_HOME_TAB,
            BackPolicy.decide(web)
        )
    }

    @Test
    fun openingDibatalkanBackSebelumMinimize() {
        assertEquals(
            BackAction.CANCEL_OPENING,
            BackPolicy.decide(
                BackState(opening = true, playerExpanded = true)
            )
        )
    }

    @Test
    fun navbarSembunyiDiChannelPlaylist() {
        fun visible(
            channel: Boolean = false,
            playlist: Boolean = false
        ) = BackPolicy.navbarVisible(
            fullscreen = false,
            keyboardOpen = false,
            searchOpen = false,
            playerExpanded = false,
            channelOpen = channel,
            playlistOpen = playlist
        )
        assertTrue(visible())
        assertFalse(visible(channel = true))
        assertFalse(visible(playlist = true))
        assertFalse(visible(channel = true, playlist = true))
    }
}

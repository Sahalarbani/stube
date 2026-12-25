package com.arbdevai.stube

/**
 * Matriks back resmi STube (vonis roxmax 2026-12-23).
 * Satu tabel keputusan murni; BackHandler di UI mengikuti
 * urutan ini, bukan menebak sendiri-sendiri.
 *
 * Urutan: dialog/sheet -> fullscreen lepas -> sheet
 * komentar/kualitas -> player expanded jadi mini -> search
 * -> channelResolving/channelError -> channel di atas
 * playlist -> playlist -> channel -> WebFeed popup/goBack
 * -> tab non-Beranda pulang Beranda -> Beranda keluar.
 */
enum class BackAction {
    CLOSE_DIALOG_OR_SHEET,
    EXIT_FULLSCREEN,
    CLOSE_PLAYER_SHEET,
    CANCEL_OPENING,
    MINIMIZE_PLAYER,
    CLOSE_SEARCH,
    CANCEL_CHANNEL_RESOLVING,
    CLOSE_CHANNEL_ERROR,
    CLOSE_CHANNEL_ABOVE_PLAYLIST,
    CLOSE_PLAYLIST,
    CLOSE_CHANNEL,
    CLOSE_WEB_POPUP,
    WEB_GO_BACK,
    GO_HOME_TAB,
    EXIT_APP
}

data class BackState(
    val dialogOpen: Boolean = false,
    val fullscreen: Boolean = false,
    val playerSheetOpen: Boolean = false,
    val playerExpanded: Boolean = false,
    val opening: Boolean = false,
    val searchOpen: Boolean = false,
    val channelResolving: Boolean = false,
    val channelErrorOpen: Boolean = false,
    val channelAbovePlaylist: Boolean = false,
    val channelOpen: Boolean = false,
    val playlistOpen: Boolean = false,
    val webTabActive: Boolean = false,
    val webPopupOpen: Boolean = false,
    val webCanGoBack: Boolean = false,
    val homeTabActive: Boolean = true
)

object BackPolicy {
    fun decide(state: BackState): BackAction = when {
        state.dialogOpen -> BackAction.CLOSE_DIALOG_OR_SHEET
        state.fullscreen -> BackAction.EXIT_FULLSCREEN
        state.playerSheetOpen -> BackAction.CLOSE_PLAYER_SHEET
        state.opening -> BackAction.CANCEL_OPENING
        state.playerExpanded -> BackAction.MINIMIZE_PLAYER
        state.searchOpen -> BackAction.CLOSE_SEARCH
        state.channelResolving ->
            BackAction.CANCEL_CHANNEL_RESOLVING
        state.channelErrorOpen -> BackAction.CLOSE_CHANNEL_ERROR
        state.channelAbovePlaylist && state.channelOpen ->
            BackAction.CLOSE_CHANNEL_ABOVE_PLAYLIST
        state.playlistOpen -> BackAction.CLOSE_PLAYLIST
        state.channelOpen -> BackAction.CLOSE_CHANNEL
        state.webTabActive && state.webPopupOpen ->
            BackAction.CLOSE_WEB_POPUP
        state.webTabActive && state.webCanGoBack ->
            BackAction.WEB_GO_BACK
        !state.homeTabActive -> BackAction.GO_HOME_TAB
        else -> BackAction.EXIT_APP
    }

    /**
     * Navbar hanya di permukaan tab biasa: sembunyi saat
     * channel/playlist terbuka (gejala HP user: klik Profil
     * di channel tidak terasa karena tab berganti di bawah
     * lapisan), search, fullscreen, keyboard, player expanded.
     */
    fun navbarVisible(
        fullscreen: Boolean,
        keyboardOpen: Boolean,
        searchOpen: Boolean,
        playerExpanded: Boolean,
        channelOpen: Boolean,
        playlistOpen: Boolean
    ): Boolean = !fullscreen && !keyboardOpen && !searchOpen &&
        !playerExpanded && !channelOpen && !playlistOpen
}

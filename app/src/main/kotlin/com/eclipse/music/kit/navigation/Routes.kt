package com.eclipse.music.kit.navigation

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val TAG_EDITOR = "tag_editor/{fileUri}"
    const val PLAYER_LYRICS = "player_lyrics/{fileUri}/{title}/{artist}"

    fun tagEditor(fileUri: String): String = "tag_editor/${android.net.Uri.encode(fileUri)}"
    fun playerLyrics(fileUri: String, title: String, artist: String): String =
        "player_lyrics/${android.net.Uri.encode(fileUri)}/${android.net.Uri.encode(title)}/${android.net.Uri.encode(artist)}"
}
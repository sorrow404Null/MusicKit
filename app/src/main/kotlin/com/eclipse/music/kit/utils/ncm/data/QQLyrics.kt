package com.eclipse.music.kit.utils.ncm.data

import kotlinx.serialization.Serializable

@Serializable
data class QQSearchResponse(val data: QQSearchData)

@Serializable
data class QQSearchData(val song: QQSearchSong)

@Serializable
data class QQSearchSong(val list: List<QQSearchSongItem>)

@Serializable
data class QQSearchSongItem(val songmid: String)

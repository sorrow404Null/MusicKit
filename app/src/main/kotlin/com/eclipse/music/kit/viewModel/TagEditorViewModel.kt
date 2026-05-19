package com.eclipse.music.kit.viewModel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kyant.taglib.TagLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TagEditorState(
    val isLoading: Boolean = true,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val composer: String = "",
    val lyricist: String = "",
    val genre: String = "",
    val trackNumber: String = "",
    val year: String = ""
)

class TagEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(TagEditorState())
    val state: StateFlow<TagEditorState> = _state

    fun loadTags(uriString: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)

            val context = getApplication<Application>().applicationContext
            val uri = uriString.toUri()

            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        val metadata = TagLib.getMetadata(pfd.dup().detachFd(), false)

                        if (metadata != null) {
                            val map = metadata.propertyMap

                            _state.value = _state.value.copy(
                                title = map["TITLE"]?.firstOrNull() ?: "",
                                artist = map["ARTIST"]?.firstOrNull() ?: "",
                                album = map["ALBUM"]?.firstOrNull() ?: "",
                                composer = map["COMPOSER"]?.firstOrNull() ?: "",
                                lyricist = map["LYRICIST"]?.firstOrNull() ?: "",
                                genre = map["GENRE"]?.firstOrNull() ?: "",
                                trackNumber = map["TRACKNUMBER"]?.firstOrNull() ?: "",
                                year = map["DATE"]?.firstOrNull() ?: ""
                            )
                        }
                    }
                }
            }

            _state.value = _state.value.copy(isLoading = false)
        }
    }

    fun saveTags(
        uriString: String,
        title: String,
        artist: String,
        album: String,
        composer: String,
        lyricist: String,
        genre: String,
        trackNumber: String,
        year: String,
        onComplete: () -> Unit
    ) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)

            val context = getApplication<Application>().applicationContext
            val uri = uriString.toUri()

            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                        val existingMetadata = TagLib.getMetadata(pfd.dup().detachFd(), false)
                        val props = HashMap<String, Array<String>>()

                        existingMetadata?.propertyMap?.forEach { (key, value) ->
                            props[key] = value
                        }

                        if (title.isNotBlank()) props["TITLE"] = arrayOf(title) else props.remove("TITLE")
                        if (artist.isNotBlank()) props["ARTIST"] = arrayOf(artist) else props.remove("ARTIST")
                        if (album.isNotBlank()) props["ALBUM"] = arrayOf(album) else props.remove("ALBUM")
                        if (composer.isNotBlank()) props["COMPOSER"] = arrayOf(composer) else props.remove("COMPOSER")
                        if (lyricist.isNotBlank()) props["LYRICIST"] = arrayOf(lyricist) else props.remove("LYRICIST")
                        if (genre.isNotBlank()) props["GENRE"] = arrayOf(genre) else props.remove("GENRE")
                        if (trackNumber.isNotBlank()) props["TRACKNUMBER"] = arrayOf(trackNumber) else props.remove("TRACKNUMBER")
                        if (year.isNotBlank()) props["DATE"] = arrayOf(year) else props.remove("DATE")

                        TagLib.savePropertyMap(pfd.dup().detachFd(), props)
                    }
                }
            }

            _state.value = _state.value.copy(isLoading = false)
            withContext(Dispatchers.Main) {
                onComplete()
            }
        }
    }
}

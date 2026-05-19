package com.eclipse.music.kit.utils

import android.content.Context
import com.eclipse.music.kit.utils.ncm.data.MusicLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest

data class LyricLine(
    val startTimeMs: Long,
    val text: String
)

interface LyricsProvider {
    suspend fun fetchLyrics(songId: Long, title: String, artist: String): String?
}

class NetEaseLyricsProvider : LyricsProvider {
    private val httpClient = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetchLyrics(songId: Long, title: String, artist: String): String? = withContext(Dispatchers.IO) {
        if (songId <= 0) return@withContext null
        runCatching {
            val url = "https://music.163.com/api/song/media?id=$songId"
            httpClient.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                if (body.contains("nolyric")) return@runCatching null
                json.decodeFromString<MusicLyrics>(body).lyric.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }
}

class LrcLibLyricsProvider : LyricsProvider {
    private val httpClient = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun fetchLyrics(songId: Long, title: String, artist: String): String? = withContext(Dispatchers.IO) {
        if (title.isBlank() || artist.isBlank()) return@withContext null
        runCatching {
            val query = URLEncoder.encode("$title $artist", "UTF-8")
            val url = "https://lrclib.net/api/search?q=$query"
            httpClient.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val array = json.decodeFromString<JsonArray>(body)
                if (array.isEmpty()) return@runCatching null

                val firstResult = array[0] as? JsonObject ?: return@runCatching null
                val syncedLyrics = firstResult["syncedLyrics"]?.jsonPrimitive?.content

                syncedLyrics.takeIf { !it.isNullOrBlank() }
            }
        }.getOrNull()
    }
}

object LyricsManager {
    private val providers = listOf(
        NetEaseLyricsProvider(),
        LrcLibLyricsProvider()
    )

    fun parseLrc(lrcContent: String): List<LyricLine> {
        val lines = lrcContent.split("\n")
        val parsedLines = mutableListOf<LyricLine>()
        val timeRegex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})\]""")

        for (line in lines) {
            val matches = timeRegex.findAll(line)
            val text = line.replace(timeRegex, "").trim()
            if (text.isEmpty()) continue

            for (match in matches) {
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                var millisText = match.groupValues[3]
                if (millisText.length == 2) millisText += "0"
                val millis = millisText.toLong()

                val timeMs = minutes * 60 * 1000 + seconds * 1000 + millis
                parsedLines.add(LyricLine(timeMs, text))
            }
        }

        parsedLines.sortBy { it.startTimeMs }
        return parsedLines
    }

    fun getCacheDir(context: Context): File {
        val dir = File(context.cacheDir, "lyrics_cache")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun md5(input: String): String {
        val md = MessageDigest.getInstance("MD5")
        return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    suspend fun getLyrics(context: Context, songId: Long, title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cacheKey = if (songId > 0) songId.toString() else md5("$title$artist")
        val cacheFile = File(getCacheDir(context), "$cacheKey.lrc")

        if (cacheFile.exists()) {
            return@withContext cacheFile.readText()
        }

        var lyrics: String? = null

        for (provider in providers) {
            lyrics = provider.fetchLyrics(songId, title, artist)
            if (!lyrics.isNullOrBlank()) {
                break
            }
        }

        if (lyrics != null && lyrics.isNotBlank()) {
            cacheFile.writeText(lyrics)
            lyrics
        } else {
            null
        }
    }

    // Kept for backward compatibility with NcmConverter
    fun fetchNetEaseLyricsSync(id: Long): String? {
        val provider = NetEaseLyricsProvider()
        return kotlinx.coroutines.runBlocking {
            provider.fetchLyrics(id, "", "")
        }
    }
}

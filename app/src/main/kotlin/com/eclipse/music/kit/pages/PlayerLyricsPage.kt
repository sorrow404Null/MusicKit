package com.eclipse.music.kit.pages

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBackIosNew
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.eclipse.music.kit.utils.LyricLine
import com.eclipse.music.kit.utils.LyricsManager
import com.kyant.taglib.TagLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import android.graphics.Bitmap

@OptIn(ExperimentalMaterial3Api::class)
@RequiresApi(Build.VERSION_CODES.R)
@Composable
fun PlayerLyricsPage(
    navController: NavHostController,
    fileUri: String,
    title: String,
    artist: String
) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(0) }
    var lyricsLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(fileUri) {
        // Fetch lyrics
        val lyricsText = LyricsManager.getLyrics(context, 0, title, artist)
        if (!lyricsText.isNullOrBlank()) {
            lyricsLines = LyricsManager.parseLrc(lyricsText)
        } else {
            lyricsLines = emptyList()
        }

        // Fetch album cover
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openFileDescriptor(Uri.parse(fileUri), "r")?.use { pfd ->
                    val pics = TagLib.getPictures(pfd.dup().detachFd())
                    pics?.firstOrNull()?.data?.let { data ->
                        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
                        coverBitmap = bmp
                    }
                }
            }
        }
    }

    DisposableEffect(fileUri) {
        var isDisposed = false
        val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.IO)

        scope.launch {
            val mp = MediaPlayer.create(context, Uri.parse(fileUri))
            if (isDisposed) {
                mp?.release()
                return@launch
            }

            withContext(Dispatchers.Main) {
                if (isDisposed) {
                    mp?.release()
                    return@withContext
                }
                mp?.let {
                    duration = it.duration
                    it.setOnCompletionListener {
                        isPlaying = false
                        currentPosition = 0
                    }
                    it.start()
                    isPlaying = true
                }
                mediaPlayer = mp
            }
        }

        onDispose {
            isDisposed = true
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            mediaPlayer?.let {
                currentPosition = it.currentPosition
            }
            delay(100)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(artist, style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Outlined.ArrowBackIosNew, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // Blurred background
            coverBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(50.dp),
                    contentScale = ContentScale.Crop,
                    alpha = 0.3f
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Bottom
            ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (lyricsLines.isEmpty()) {
                    Text("No Lyrics Found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(vertical = 120.dp)
                    ) {
                        itemsIndexed(lyricsLines) { index, line ->
                            val isActive = currentPosition >= line.startTimeMs &&
                                    (index == lyricsLines.lastIndex || currentPosition < lyricsLines[index + 1].startTimeMs)

                            LaunchedEffect(isActive) {
                                if (isActive && !listState.isScrollInProgress) {
                                    scope.launch {
                                        listState.animateScrollToItem(index)
                                    }
                                }
                            }

                            Text(
                                text = line.text,
                                fontSize = if (isActive) 24.sp else 18.sp,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 24.dp)
                            )
                        }
                    }
                }
            }

            // Media Controls
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = {
                    mediaPlayer?.let {
                        if (isPlaying) {
                            it.pause()
                            isPlaying = false
                        } else {
                            it.start()
                            isPlaying = true
                        }
                    }
                }) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = "Play/Pause"
                    )
                }
            }
            }
        }
    }
}

package com.yetiplayer.tv.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.yetiplayer.tv.data.ArtworkRepository
import com.yetiplayer.tv.data.MediaFile
import com.yetiplayer.tv.data.MediaRepository
import com.yetiplayer.tv.data.MediaType
import com.yetiplayer.tv.data.durationLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val Background = Color(0xFF080B14)
private val Panel = Color(0xFF111827)
private val PanelRaised = Color(0xFF192438)
private val Muted = Color(0xFF9AA7BC)
private val Accent = Color(0xFF9B8CFF)
private val Teal = Color(0xFF54D6C8)

private enum class LibraryFilter { ALL, AUDIO, VIDEO }

@Composable
fun YetiPlayerApp(hasStoragePermission: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            setParameters(buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true))
        }
    }
    val player = remember {
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .build()
            .apply {
                setAudioAttributes(AudioAttributes.DEFAULT, true)
                playWhenReady = false
            }
    }

    var media by remember { mutableStateOf<List<MediaFile>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var permissionGranted by remember { mutableStateOf(hasStoragePermission) }
    var permissionRequested by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var currentIndex by remember { mutableIntStateOf(-1) }
    var videoEnabled by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        permissionRequested = true
        if (granted) refreshToken++
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(Unit) {
        if (!permissionGranted && !permissionRequested) {
            permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            permissionRequested = true
        }
    }

    LaunchedEffect(permissionGranted, refreshToken) {
        if (!permissionGranted) {
            media = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        loadError = null
        try {
            media = MediaRepository.scan(context)
        } catch (error: Exception) {
            loadError = error.message ?: "Nie udało się odczytać biblioteki."
        } finally {
            loading = false
        }
    }

    val visibleMedia = when (filter) {
        LibraryFilter.ALL -> media
        LibraryFilter.AUDIO -> media.filter { it.type == MediaType.AUDIO }
        LibraryFilter.VIDEO -> media.filter { it.type == MediaType.VIDEO }
    }

    fun startMedia(item: MediaFile) {
        val index = media.indexOfFirst { it.uri == item.uri }
        if (index < 0) return
        val queue = media.map { file ->
            MediaItem.Builder()
                .setMediaId(file.uri.toString())
                .setUri(file.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(file.title)
                        .setArtist(file.artist)
                        .build()
                )
                .build()
        }
        videoEnabled = false
        trackSelector.setParameters(
            trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
        )
        player.setMediaItems(queue, index, 0L)
        player.prepare()
        player.play()
        currentIndex = index
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val newIndex = player.currentMediaItemIndex
                if (newIndex >= 0) {
                    currentIndex = newIndex
                    videoEnabled = false
                    trackSelector.setParameters(
                        trackSelector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    )
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    BackHandler(enabled = currentIndex >= 0) {
        player.pause()
        currentIndex = -1
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0D1220), Background, Color(0xFF101327))
                )
            )
            .padding(22.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        SideRail(
            selected = filter,
            onSelect = { selected ->
                currentIndex = -1
                player.pause()
                filter = selected
            },
            modifier = Modifier.width(190.dp)
        )

        AnimatedContent(
            targetState = currentIndex >= 0,
            label = "main-content",
            modifier = Modifier.weight(1f).fillMaxHeight()
        ) { isPlayer ->
            if (isPlayer && currentIndex in media.indices) {
                PlayerScreen(
                    media = media,
                    currentIndex = currentIndex,
                    player = player,
                    videoEnabled = videoEnabled,
                    onVideoEnabledChange = { enabled ->
                        videoEnabled = enabled
                        trackSelector.setParameters(
                            trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
                        )
                    },
                    onBack = {
                        player.pause()
                        currentIndex = -1
                    },
                    onIndexChanged = { currentIndex = it }
                )
            } else {
                LibraryScreen(
                    media = visibleMedia,
                    allMedia = media,
                    filter = filter,
                    loading = loading,
                    permissionGranted = permissionGranted,
                    loadError = loadError,
                    onRefresh = { refreshToken++ },
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                    },
                    onPlay = ::startMedia
                )
            }
        }
    }
}

@Composable
private fun SideRail(
    selected: LibraryFilter,
    onSelect: (LibraryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xAA111827))
            .padding(horizontal = 15.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Accent, Teal))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF111322), modifier = Modifier.size(30.dp))
            }
            Column {
                Text("YETI", fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("PLAYER", fontSize = 10.sp, color = Muted, letterSpacing = 2.5.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("BIBLIOTEKA", color = Muted, fontSize = 10.sp, letterSpacing = 1.8.sp, modifier = Modifier.padding(start = 9.dp, bottom = 4.dp))
        RailButton("Wszystko", Icons.Default.Home, selected == LibraryFilter.ALL) { onSelect(LibraryFilter.ALL) }
        RailButton("Muzyka", Icons.Default.LibraryMusic, selected == LibraryFilter.AUDIO) { onSelect(LibraryFilter.AUDIO) }
        RailButton("Wideo", Icons.Default.VideoLibrary, selected == LibraryFilter.VIDEO) { onSelect(LibraryFilter.VIDEO) }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF151E2E))
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.FolderOpen, null, tint = Teal, modifier = Modifier.size(18.dp))
            Column {
                Text("LOKALNA", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("MP3  •  MP4", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun RailButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, label = "rail-scale")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(15.dp))
            .background(if (selected) Color(0xFF252342) else if (focused) Color(0xFF1B273B) else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .focusable()
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Accent else Muted, modifier = Modifier.size(20.dp))
        Text(label, color = if (selected) Color.White else Muted, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
private fun LibraryScreen(
    media: List<MediaFile>,
    allMedia: List<MediaFile>,
    filter: LibraryFilter,
    loading: Boolean,
    permissionGranted: Boolean,
    loadError: String?,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onPlay: (MediaFile) -> Unit
) {
    val title = when (filter) {
        LibraryFilter.ALL -> "Twoje multimedia"
        LibraryFilter.AUDIO -> "Twoja muzyka"
        LibraryFilter.VIDEO -> "Twoje wideo"
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 29.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    if (permissionGranted) "${media.size} ${if (media.size == 1) "plik" else "plików"}  •  MP3 i MP4"
                    else "Przyznaj dostęp, aby wczytać pliki z projektora",
                    fontSize = 12.sp,
                    color = Muted,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            HeaderTag("SZYBKI ODTWARZACZ")
            Spacer(Modifier.width(10.dp))
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(PanelRaised)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Odśwież bibliotekę", tint = Color.White)
            }
        }

        when {
            !permissionGranted -> EmptyState(
                icon = Icons.Default.FolderOpen,
                title = "Potrzebny dostęp do multimediów",
                description = "Yeti Player odczytuje wyłącznie pliki MP3 i MP4 z pamięci projektora.",
                actionLabel = "PRZYZNAJ DOSTĘP",
                onAction = onRequestPermission
            )
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(color = Accent)
                    Text("Skanuję bibliotekę…", color = Muted, fontSize = 14.sp)
                }
            }
            loadError != null -> EmptyState(
                icon = Icons.Default.Tune,
                title = "Nie udało się wczytać plików",
                description = loadError,
                actionLabel = "SPRÓBUJ PONOWNIE",
                onAction = onRefresh
            )
            media.isEmpty() -> EmptyState(
                icon = if (filter == LibraryFilter.VIDEO) Icons.Default.Movie else Icons.Default.LibraryMusic,
                title = if (filter == LibraryFilter.ALL) "Biblioteka jest pusta" else "Nie znaleziono plików",
                description = "Skopiuj pliki do /sdcard/Movies/YetiPlayer, a następnie odśwież bibliotekę.",
                actionLabel = "ODŚWIEŻ BIBLIOTEKĘ",
                onAction = onRefresh
            )
            else -> {
                val relatedVideo = remember(allMedia) { allMedia.filter { it.type == MediaType.VIDEO } }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 245.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 2.dp, end = 12.dp, top = 5.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(17.dp),
                    verticalArrangement = Arrangement.spacedBy(17.dp)
                ) {
                    items(media, key = { it.uri.toString() }) { entry ->
                        val matchingVideo = if (entry.type == MediaType.AUDIO) {
                            findRelatedVideo(entry, relatedVideo)
                        } else null
                        MediaTile(
                            media = entry,
                            relatedLocalVideo = matchingVideo,
                            onClick = { onPlay(entry) }
                        )
                    }
                }
            }
        }
    }
}

private fun findRelatedVideo(audio: MediaFile, videos: List<MediaFile>): MediaFile? {
    if (videos.isEmpty()) return null
    val title = normalizeForMatch(audio.title)
    if (title.length < 4) return null
    return videos.firstOrNull { video ->
        val videoTitle = normalizeForMatch(video.title)
        videoTitle.contains(title) || title.contains(videoTitle)
    }
}

private fun normalizeForMatch(value: String): String = value
    .lowercase()
    .replace(Regex("\\.[a-z0-9]{2,4}$"), "")
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()

@Composable
private fun MediaTile(
    media: MediaFile,
    relatedLocalVideo: MediaFile?,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var cover by remember(media.uri) { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, label = "tile-scale")

    LaunchedEffect(media.uri, relatedLocalVideo?.uri) {
        cover = ArtworkRepository.coverFor(context, media, relatedLocalVideo)
    }

    Column(modifier = Modifier.animateContentSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(RoundedCornerShape(21.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF29264D), Color(0xFF142C3B), Color(0xFF101827))))
                .onFocusChanged { focused = it.isFocused }
                .clickable(onClick = onClick)
                .focusable(),
            contentAlignment = Alignment.Center
        ) {
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(
                            if (media.type == MediaType.AUDIO)
                                listOf(Color(0xFF302B65), Color(0xFF174B56))
                            else listOf(Color(0xFF173B52), Color(0xFF2C2452))
                        )
                    )
                )
                Icon(
                    if (media.type == MediaType.AUDIO) Icons.Default.LibraryMusic else Icons.Default.Movie,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(48.dp)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE8000000))))
            )
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(11.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(color = Color(0xB90A1020), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        if (media.type == MediaType.AUDIO) "MP3" else "MP4",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(11.dp),
                color = Color(0xB90A1020),
                shape = RoundedCornerShape(7.dp)
            ) {
                Text(media.durationLabel(), color = Color.White, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            if (focused) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.07f)))
                Box(Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(18.dp)).background(Color.Transparent))
            }
        }
        Text(
            media.title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 3.dp, top = 9.dp, end = 3.dp)
        )
        Text(
            if (media.type == MediaType.AUDIO && media.artist.isNotBlank()) media.artist else media.displayName,
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 3.dp, top = 3.dp, end = 3.dp)
        )
    }
}

@Composable
private fun PlayerScreen(
    media: List<MediaFile>,
    currentIndex: Int,
    player: ExoPlayer,
    videoEnabled: Boolean,
    onVideoEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onIndexChanged: (Int) -> Unit
) {
    val current = media.getOrNull(currentIndex) ?: return
    val context = LocalContext.current
    var cover by remember(current.uri) { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    var position by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var duration by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    var dragging by remember { mutableStateOf(false) }
    var draggedPosition by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(current.uri) {
        cover = ArtworkRepository.coverFor(context, current)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                duration = player.duration.coerceAtLeast(0L)
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                if (index >= 0) onIndexChanged(index)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player) {
        while (isActive) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            playing = player.isPlaying
            delay(450)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(42.dp).clip(CircleShape).background(PanelRaised)) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Wróć", tint = Color.White)
            }
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("TERAZ ODTWARZANE", color = Teal, fontSize = 10.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Text(current.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(color = PanelRaised, shape = RoundedCornerShape(10.dp)) {
                Text(if (current.type == MediaType.AUDIO) "AUDIO · MP3" else "WIDEO · MP4", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }

        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1.7f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF151A2B)),
                contentAlignment = Alignment.Center
            ) {
                if (current.type == MediaType.VIDEO && videoEnabled) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewContext ->
                            PlayerView(viewContext).apply {
                                this.player = player
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { it.player = player }
                    )
                } else {
                    if (cover != null) {
                        AsyncImage(
                            model = cover,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF302B65), Color(0xFF174B56)))))
                        Icon(
                            if (current.type == MediaType.AUDIO) Icons.Default.LibraryMusic else Icons.Default.Movie,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(75.dp)
                        )
                    }
                    if (current.type == MediaType.VIDEO) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomStart).padding(15.dp),
                            color = Color(0xC60A1020),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text("DŹWIĘK WŁĄCZONY  •  OBRAZ WYŁĄCZONY", color = Color.White, fontSize = 10.sp, letterSpacing = 0.7.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(vertical = 5.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(current.title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        current.artist.ifBlank { if (current.type == MediaType.VIDEO) "Plik wideo" else "Nieznany wykonawca" },
                        color = Muted,
                        fontSize = 14.sp
                    )
                    if (current.album.isNotBlank()) Text(current.album, color = Muted.copy(alpha = 0.8f), fontSize = 12.sp)
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (current.type == MediaType.VIDEO) {
                        Surface(
                            color = Panel,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF29364C))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = if (videoEnabled) Teal else Accent, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Obraz wideo", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(if (videoEnabled) "Włączony" else "Wyłączony · oszczędza zasoby", color = Muted, fontSize = 10.sp)
                                }
                                Button(
                                    onClick = { onVideoEnabledChange(!videoEnabled) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (videoEnabled) Color(0xFF234A49) else Color(0xFF302C5B),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp)
                                ) {
                                    Text(if (videoEnabled) "WYŁĄCZ" else "WŁĄCZ", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Text("PLIK LOKALNY", color = Teal, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Text(current.displayName, color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(top = 17.dp)) {
            val durationValue = duration.coerceAtLeast(current.durationMs).coerceAtLeast(1L)
            val progress = if (dragging) draggedPosition else (position.toFloat() / durationValue.toFloat()).coerceIn(0f, 1f)
            Slider(
                value = progress,
                onValueChange = {
                    dragging = true
                    draggedPosition = it
                },
                onValueChangeFinished = {
                    player.seekTo((draggedPosition * durationValue).toLong())
                    dragging = false
                },
                modifier = Modifier.fillMaxWidth().height(22.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(position), color = Muted, fontSize = 10.sp)
                Text(formatTime(durationValue), color = Muted, fontSize = 10.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportButton(Icons.Default.SkipPrevious, "Poprzedni") {
                    player.seekToPreviousMediaItem()
                }
                Spacer(Modifier.width(26.dp))
                Button(
                    onClick = {
                        if (player.isPlaying) player.pause() else player.play()
                    },
                    modifier = Modifier.size(62.dp),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF101020))
                ) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (playing) "Pauza" else "Odtwórz", modifier = Modifier.size(31.dp))
                }
                Spacer(Modifier.width(26.dp))
                TransportButton(Icons.Default.SkipNext, "Następny") {
                    player.seekToNextMediaItem()
                }
            }
        }
    }
}

@Composable
private fun TransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).clip(CircleShape).background(PanelRaised)
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(25.dp))
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0L) / 1000L).toInt()
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainder = seconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, remainder)
    else "%d:%02d".format(minutes, remainder)
}

@Composable
private fun HeaderTag(text: String) {
    Surface(color = Color(0xFF172B35), shape = RoundedCornerShape(10.dp)) {
        Row(modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Teal))
            Text(text, color = Teal, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        }
    }
}

@Composable
private fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.width(460.dp).clip(RoundedCornerShape(24.dp)).background(Panel).padding(30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                modifier = Modifier.size(66.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF29264D)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(31.dp))
            }
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(description, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF101020)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(actionLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            }
        }
    }
}

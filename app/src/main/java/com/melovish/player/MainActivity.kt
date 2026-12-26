package com.melovish.player

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayList
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Hoisted shapes & brushes (zero per-frame / per-recomposition allocations at 120Hz/165Hz+)
private val MainSheetShapeTop28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val MainNavDeckShape30 = RoundedCornerShape(30.dp)
private val MainDialogShape28 = RoundedCornerShape(28.dp)
private val MainNavPillShape25 = RoundedCornerShape(25.dp)
private val MainBarShape24 = RoundedCornerShape(24.dp)
private val MainCardShape20 = RoundedCornerShape(20.dp)
private val MainCardShape18 = RoundedCornerShape(18.dp)
private val MainCardShape16 = RoundedCornerShape(16.dp)
private val MainCardShape14 = RoundedCornerShape(14.dp)
private val MainChipShape12 = RoundedCornerShape(12.dp)
private val MainThumbShape10 = RoundedCornerShape(10.dp)
private val MainBtnShape8 = RoundedCornerShape(8.dp)
private val MainSkeletonBarShape4 = RoundedCornerShape(4.dp)
private val MainHandleShape3 = RoundedCornerShape(3.dp)

private val MainCardScrimBrush = Brush.verticalGradient(
    listOf(Color.Transparent, Color(0x88000000), Color(0xDE000000))
)
private val MainHeroScrimBrush = Brush.verticalGradient(
    listOf(Color.Transparent, Color(0xB3000000), Color(0xF2000000))
)
private val MainRainbowSweepBrush = Brush.sweepGradient(
    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
)

// =========================================================================
// 📌 CUSTOM VECTOR ICONS (Cached Paths & Strokes via drawWithCache)
// =========================================================================

@Composable
fun SortListVector(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height

            val stemLeft = w * 0.16f
            val stemWidth = w * 0.14f
            val stemTop = h * 0.16f
            val stemBottom = h * 0.64f
            val stemCorner = CornerRadius(stemWidth / 2f, stemWidth / 2f)
            val stemTopLeft = Offset(stemLeft, stemTop)
            val stemSize = Size(stemWidth, stemBottom - stemTop)

            val arrowHead = Path().apply {
                val centerX = stemLeft + (stemWidth / 2f)
                moveTo(centerX, h * 0.86f)
                lineTo(w * 0.05f, h * 0.65f)
                quadraticBezierTo(w * 0.02f, h * 0.58f, w * 0.11f, h * 0.58f)
                lineTo(centerX, h * 0.66f)
                lineTo(w * 0.35f, h * 0.58f)
                quadraticBezierTo(w * 0.44f, h * 0.58f, w * 0.41f, h * 0.65f)
                close()
            }

            val startY = h * 0.19f
            val gapY = h * 0.18f
            val dotRadius = w * 0.055f
            val dotCenterX = w * 0.47f + dotRadius
            val barLeft = w * 0.62f
            val barWidth = w * 0.32f
            val barHeight = h * 0.11f
            val barCorner = CornerRadius(barHeight / 2f, barHeight / 2f)
            val barSize = Size(barWidth, barHeight)

            onDrawBehind {
                drawRoundRect(color = tint, topLeft = stemTopLeft, size = stemSize, cornerRadius = stemCorner)
                drawPath(arrowHead, color = tint)
                for (i in 0..3) {
                    val cy = startY + (i * gapY)
                    drawCircle(color = tint, radius = dotRadius, center = Offset(dotCenterX, cy))
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(barLeft, cy - (barHeight / 2f)),
                        size = barSize,
                        cornerRadius = barCorner
                    )
                }
            }
        }
    )
}

@Composable
fun ShuffleActionVector(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val strokeStyle = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round)

            val path1 = Path().apply {
                moveTo(w * 0.08f, h * 0.32f)
                lineTo(w * 0.30f, h * 0.32f)
                cubicTo(w * 0.46f, h * 0.32f, w * 0.54f, h * 0.68f, w * 0.70f, h * 0.68f)
                lineTo(w * 0.82f, h * 0.68f)
            }
            val path2 = Path().apply {
                moveTo(w * 0.08f, h * 0.68f)
                lineTo(w * 0.30f, h * 0.68f)
                cubicTo(w * 0.46f, h * 0.68f, w * 0.54f, h * 0.32f, w * 0.70f, h * 0.32f)
                lineTo(w * 0.82f, h * 0.32f)
            }
            val upperArrow = Path().apply {
                moveTo(w * 0.94f, h * 0.32f)
                lineTo(w * 0.70f, h * 0.12f)
                lineTo(w * 0.70f, h * 0.52f)
                close()
            }
            val lowerArrow = Path().apply {
                moveTo(w * 0.94f, h * 0.68f)
                lineTo(w * 0.70f, h * 0.48f)
                lineTo(w * 0.70f, h * 0.88f)
                close()
            }

            onDrawBehind {
                drawPath(path = path1, color = tint, style = strokeStyle)
                drawPath(path = path2, color = tint, style = strokeStyle)
                drawPath(upperArrow, color = tint)
                drawPath(lowerArrow, color = tint)
            }
        }
    )
}

@Composable
fun AddTrackActionVector(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val strokeW = w * 0.16f
            val hStart = Offset(w * 0.20f, h * 0.50f)
            val hEnd = Offset(w * 0.80f, h * 0.50f)
            val vStart = Offset(w * 0.50f, h * 0.20f)
            val vEnd = Offset(w * 0.50f, h * 0.80f)

            onDrawBehind {
                drawLine(color = tint, start = hStart, end = hEnd, strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(color = tint, start = vStart, end = vEnd, strokeWidth = strokeW, cap = StrokeCap.Round)
            }
        }
    )
}

// =========================================================================
// 📌 ROOT ARCHITECTURE & APP ENGINE
// =========================================================================

@UnstableApi
class MusicViewModel(application: Application) : AndroidViewModel(application) {
    val manager: MusicManager = MusicManager.activeInstance ?: MusicManager(application.applicationContext)

    override fun onCleared() {
        super.onCleared()
        if (!MediaPlaybackService.isServiceRunning && !manager.isPlaying && !manager.isAlwaysPlay) {
            manager.release()
        }
    }
}

@UnstableApi
class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<MusicViewModel>()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.READ_MEDIA_AUDIO] == true ||
            permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        if (audioGranted) {
            viewModel.manager.scanStorage()
        }
    }

    private val scopedStorageWriteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.manager.executePendingStorageWrite()
        } else {
            viewModel.manager.clearPendingStorageWrite()
            Toast.makeText(this, "Permission denied to edit file", Toast.LENGTH_SHORT).show()
        }
    }

    private val scopedStorageDeleteLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.manager.onDeletePermissionGranted()
        } else {
            viewModel.manager.clearPendingDelete()
            Toast.makeText(this, "Deletion cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.manager.attachActivity(this)
        viewModel.manager.writeRequestLauncher = scopedStorageWriteLauncher
        viewModel.manager.deleteRequestLauncher = scopedStorageDeleteLauncher

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    display
                } else {
                    @Suppress("DEPRECATION")
                    windowManager.defaultDisplay
                }
                val modes = display?.supportedModes
                val maxRefreshMode = modes?.maxByOrNull { it.refreshRate }
                if (maxRefreshMode != null && maxRefreshMode.refreshRate >= 90f) {
                    val params = window.attributes
                    params.preferredDisplayModeId = maxRefreshMode.modeId
                    window.attributes = params
                }
            } catch (_: Exception) {}
        }

        requestRequiredPermissions()

        setContent {
            MelovishRootApp(viewModel.manager)
        }
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }

        if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
        } else {
            viewModel.manager.scanStorage()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        viewModel.manager.detachActivity()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            try {
                coil.Coil.imageLoader(this).memoryCache?.clear()
            } catch (_: Exception) {}
            viewModel.manager.trimMemory(level)
        }
    }
}

private sealed class RootScreenRoute(val isDetail: Boolean) {
    data object Settings : RootScreenRoute(true)
    data object Profile : RootScreenRoute(true)
    data class Artist(val artist: ArtistItem) : RootScreenRoute(true)
    data class Album(val albumName: String) : RootScreenRoute(true)
    data class PlaylistDetail(val playlist: Playlist) : RootScreenRoute(true)
    data class Folder(val folderName: String) : RootScreenRoute(true)
    data class SmartCollection(val type: SmartCollectionType) : RootScreenRoute(true)
    data object MainTabs : RootScreenRoute(false)
}

// Synchronous Frame-1 Caches (Eliminates "No Audio Files Found" / "No Folders Found" flash on tab switches)
private object HomeSortedSongsCache {
    private var lastKey: Pair<Int, SongSortOrder>? = null
    private var lastList: ImmutableList<Song> = persistentListOf()

    fun get(libraryVersion: Int, order: SongSortOrder, songs: List<Song>): ImmutableList<Song> {
        val key = libraryVersion to order
        if (lastKey == key && (lastList.isNotEmpty() || songs.isEmpty())) return lastList
        val computed = when (order) {
            SongSortOrder.A_TO_Z -> songs.sortedBy { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.Z_TO_A -> songs.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.NEWEST -> songs.sortedByDescending { it.id }
            SongSortOrder.OLDEST -> songs.sortedBy { it.id }
            SongSortOrder.ARTIST -> songs.sortedBy { it.artist.lowercase(Locale.getDefault()) }
            SongSortOrder.DURATION -> songs.sortedByDescending { it.duration }
            SongSortOrder.FILE_SIZE -> songs.sortedByDescending { it.size }
            SongSortOrder.MOST_PLAYED -> songs.sortedWith(
                compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
            )
        }.toImmutableList()
        lastKey = key
        lastList = computed
        return computed
    }
}

private object LibraryFoldersCache {
    private var lastKey: Pair<Int, FolderSortOrder>? = null
    private var lastResult: Pair<ImmutableList<String>, Map<String, List<Song>>> = persistentListOf<String>() to emptyMap()

    fun get(libraryVersion: Int, order: FolderSortOrder, songs: List<Song>): Pair<ImmutableList<String>, Map<String, List<Song>>> {
        val key = libraryVersion to order
        if (lastKey == key && (lastResult.first.isNotEmpty() || songs.isEmpty())) return lastResult
        val grouped = songs.groupBy { it.folderName }
        val sorted = when (order) {
            FolderSortOrder.A_TO_Z -> grouped.keys.sortedBy { it.lowercase(Locale.getDefault()) }
            FolderSortOrder.Z_TO_A -> grouped.keys.sortedByDescending { it.lowercase(Locale.getDefault()) }
            FolderSortOrder.LATEST -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.maxOfOrNull { it.id } ?: 0L }
            FolderSortOrder.OLDEST -> grouped.keys.sortedBy { folder -> grouped[folder]?.minOfOrNull { it.id } ?: 0L }
            FolderSortOrder.MOST_PLAYED -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.sumOf { it.playCount } ?: 0 }
            FolderSortOrder.LARGEST_SIZE -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.sumOf { it.size } ?: 0L }
            FolderSortOrder.MOST_SONGS -> grouped.keys.sortedByDescending { folder -> grouped[folder]?.size ?: 0 }
        }.toImmutableList()
        val result = sorted to grouped
        lastKey = key
        lastResult = result
        return result
    }
}

@UnstableApi
@Composable
fun MelovishRootApp(manager: MusicManager) {
    val context = LocalContext.current
    val activity = context as? Activity
    val systemDark = isSystemInDarkTheme()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        AudioEffectsManager.init(context)
        ArtistDataManager.init(context)
        MelovishMultiQueueManager.init(context)
    }

    val isDark = when (manager.themeMode) {
        "Light" -> false
        "Dark" -> true
        else -> systemDark
    }

    LaunchedEffect(isDark) {
        manager.isDarkMode = isDark
    }

    var activeScreen by remember { mutableStateOf(manager.defaultStartupTab) }
    var previousActiveScreen by remember { mutableStateOf(manager.defaultStartupTab) }

    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var selectedArtist by remember { mutableStateOf<ArtistItem?>(null) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var selectedSmartCollection by remember { mutableStateOf<SmartCollectionType?>(null) }

    // Unified 1:1 continuous morph state: 0f = MiniPlayer, 1f = FullPlayer (zero jitter / zero flicker)
    val playerExpandProgress = remember { Animatable(0f) }
    val playerMorphSpring = remember { spring<Float>(dampingRatio = 0.82f, stiffness = 380f) }
    val isPlayerSheetMounted by remember { derivedStateOf { playerExpandProgress.value > 0.001f } }
    val isPlayerExpanded by remember { derivedStateOf { playerExpandProgress.value > 0.5f } }

    val expandFullPlayer: () -> Unit = {
        if (manager.currentSong != null) {
            coroutineScope.launch {
                playerExpandProgress.animateTo(1f, playerMorphSpring)
            }
        }
    }

    val collapseFullPlayer: () -> Unit = {
        coroutineScope.launch {
            playerExpandProgress.animateTo(0f, playerMorphSpring)
        }
    }

    val settlePlayerExpand: (Float) -> Unit = { velocityY ->
        coroutineScope.launch {
            val cur = playerExpandProgress.value
            val target = when {
                velocityY < -900f -> 1f
                velocityY > 900f -> 0f
                cur >= 0.42f -> 1f
                else -> 0f
            }
            playerExpandProgress.animateTo(target, playerMorphSpring)
        }
    }

    var isSettingsEqOpen by remember { mutableStateOf(false) }
    var isMiniPlayerDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(manager.isPlaying, manager.currentSong?.id) {
        if (manager.isPlaying) {
            isMiniPlayerDismissed = false
        }
        if (manager.currentSong == null && playerExpandProgress.value > 0f) {
            playerExpandProgress.snapTo(0f)
        }
    }

    var focusSearchTrigger by remember { mutableLongStateOf(0L) }

    // =========================================================================
    // 📌 GLOBAL MULTI-SELECT STATE (O(S) Lookup via MusicManager.getSongById)
    // =========================================================================
    var selectedSongIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showBulkMoreMenu by remember { mutableStateOf(false) }

    val startSongSelection: (Song) -> Unit = { song ->
        manager.triggerHapticFeedback(true)
        selectedSongIds = selectedSongIds + song.id
    }

    val toggleSongSelection: (Song) -> Unit = { song ->
        manager.triggerHapticFeedback(false)
        selectedSongIds = if (song.id in selectedSongIds) {
            selectedSongIds - song.id
        } else {
            selectedSongIds + song.id
        }
    }

    val clearSongSelection: () -> Unit = {
        selectedSongIds = emptySet()
        showBulkMoreMenu = false
        showBulkAddToPlaylistDialog = false
    }

    val selectedSongsList = remember(selectedSongIds, manager.libraryVersion) {
        if (selectedSongIds.isEmpty()) emptyList()
        else selectedSongIds.mapNotNull { manager.getSongById(it) }
    }

    val currentSelectablePool: List<Song> = remember(
        activeScreen,
        selectedFolder,
        selectedPlaylist,
        selectedArtist,
        selectedAlbum,
        selectedSmartCollection,
        manager.libraryVersion,
        manager.parsedArtistsList.size
    ) {
        when {
            selectedArtist != null -> {
                val artistName = selectedArtist!!.name
                manager.parsedArtistsList.find { it.name.equals(artistName, ignoreCase = true) }?.songs ?: selectedArtist!!.songs
            }
            selectedAlbum != null -> manager.allSongs.filter { it.album.equals(selectedAlbum!!, ignoreCase = true) }
            selectedPlaylist != null -> {
                selectedPlaylist!!.songIds.mapNotNull { manager.getSongById(it) }
            }
            selectedFolder != null -> manager.allSongs.filter { it.folderName == selectedFolder }
            selectedSmartCollection != null -> computeSmartCollectionSongs(selectedSmartCollection!!, manager.allSongs)
            else -> manager.allSongs.toList()
        }
    }

    val handleSmartSongClick: (Song, List<Song>, String) -> Unit = { song, list, source ->
        if (selectedSongIds.isNotEmpty()) {
            toggleSongSelection(song)
        } else {
            isMiniPlayerDismissed = false
            if (manager.currentSong?.id == song.id) {
                if (!manager.isPlaying) {
                    manager.togglePlayPause()
                }
                expandFullPlayer()
            } else {
                manager.playSong(song, list, source)
            }
        }
    }

    var showRootCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showRootManagePlaylistsDialog by remember { mutableStateOf(false) }
    var showRootArrangePlaylistsDialog by remember { mutableStateOf(false) }
    var showRootQuickQueuesSheet by remember { mutableStateOf(false) }
    var showRootAutoEqSheet by remember { mutableStateOf(false) }
    var showRootStatsSummaryDialog by remember { mutableStateOf(false) }
    var selectedRootStatsPeriod by remember { mutableStateOf(StatsTimePeriod.WEEKLY) }
    var rootCustomizingFolder by remember { mutableStateOf<String?>(null) }
    var rootCustomizingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var rootSelectedArtistForActions by remember { mutableStateOf<ArtistItem?>(null) }
    var rootSelectedArtistSongForAction by remember { mutableStateOf<Pair<Song, String>?>(null) }
    var showRootDarkSubStyleDialog by remember { mutableStateOf(false) }
    var showRootLightSubStyleDialog by remember { mutableStateOf(false) }
    var rootColorPickerMode by remember { mutableStateOf<String?>(null) }
    var showRootCreateArtistDialog by remember { mutableStateOf(false) }
    var showRootGridSizeDialog by remember { mutableStateOf(false) }
    var showRootArtistAddSongsDialog by remember { mutableStateOf(false) }
    var activePlaylistForAddSearch by remember { mutableStateOf<Playlist?>(null) }

    SideEffect {
        if (activity != null) {
            val windowInsetsController = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            windowInsetsController.isAppearanceLightStatusBars = !isDark && !isPlayerExpanded
        }
    }

    var activeSongForMenu by remember { mutableStateOf<Song?>(null) }
    var activeTagEditSong by remember { mutableStateOf<Song?>(null) }
    var activeSongInfo by remember { mutableStateOf<Song?>(null) }
    var activeAddToPlaylistSong by remember { mutableStateOf<Song?>(null) }

    // =========================================================================
    // 📌 HOISTED PERSISTENT SCROLL STATES & ISOLATED SECTION MEMORY
    // =========================================================================

    val homeListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val libraryListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val libraryGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val artistsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val artistsGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val searchListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val profileListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val settingsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val folderListStates = remember { mutableMapOf<String, LazyListState>() }
    val folderGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val playlistListStates = remember { mutableMapOf<String, LazyListState>() }
    val playlistGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val artistListStates = remember { mutableMapOf<String, LazyListState>() }
    val artistGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val albumListStates = remember { mutableMapOf<String, LazyListState>() }
    val albumGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val smartCollectionListStates = remember { mutableMapOf<SmartCollectionType, LazyListState>() }
    val smartCollectionGridStates = remember { mutableMapOf<SmartCollectionType, LazyGridState>() }

    var isTopBarVisible by remember { mutableStateOf(true) }
    var isNavMinimized by remember { mutableStateOf(false) }

    val isMainTabScreen = (activeScreen == "home" || activeScreen == "library" || activeScreen == "artists" || activeScreen == "search") &&
        selectedFolder == null && selectedPlaylist == null && selectedArtist == null &&
        selectedAlbum == null && selectedSmartCollection == null

    LaunchedEffect(activeScreen, isMainTabScreen) {
        isNavMinimized = false
        isTopBarVisible = true
    }

    val isAnyRootModalOpen = showBulkAddToPlaylistDialog || showRootCreatePlaylistDialog || showRootManagePlaylistsDialog ||
        showRootArrangePlaylistsDialog || showRootQuickQueuesSheet || showRootAutoEqSheet || showRootStatsSummaryDialog ||
        rootCustomizingFolder != null || rootCustomizingPlaylist != null ||
        rootSelectedArtistForActions != null || rootSelectedArtistSongForAction != null ||
        showRootDarkSubStyleDialog || showRootLightSubStyleDialog || rootColorPickerMode != null ||
        showRootCreateArtistDialog || showRootGridSizeDialog || showRootArtistAddSongsDialog ||
        activePlaylistForAddSearch != null || isSettingsEqOpen || activeSongForMenu != null ||
        activeTagEditSong != null || activeAddToPlaylistSong != null || activeSongInfo != null

    // Live 1:1 blur tracker synced with every root bottom sheet, dialog AND the FullPlayer morph
    val rootBlurTracker = remember { ModalBlurTracker() }
    val playerBlurToken = remember(rootBlurTracker) { rootBlurTracker.allocateId() }

    DisposableEffect(rootBlurTracker, playerBlurToken) {
        onDispose {
            rootBlurTracker.remove(playerBlurToken)
        }
    }

    LaunchedEffect(rootBlurTracker, playerBlurToken) {
        snapshotFlow { playerExpandProgress.value.coerceIn(0f, 1f) }.collect { p ->
            if (p <= 0.001f) {
                rootBlurTracker.remove(playerBlurToken)
            } else {
                rootBlurTracker.update(playerBlurToken, p)
            }
        }
    }

    val topBarNestedScrollConnection = remember(isMainTabScreen, isAnyRootModalOpen) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isMainTabScreen || isAnyRootModalOpen || source != NestedScrollSource.UserInput) return Offset.Zero
                val delta = available.y
                if (delta < -10f) {
                    if (isTopBarVisible) isTopBarVisible = false
                    if (!isNavMinimized) isNavMinimized = true
                } else if (delta > 8f) {
                    if (!isTopBarVisible) isTopBarVisible = true
                    if (isNavMinimized) isNavMinimized = false
                }
                return Offset.Zero
            }
        }
    }

    // Auto-reset TopBar & BottomNav when reaching top on ANY main tab (Home, Library, Artists, Search)
    LaunchedEffect(activeScreen, isMainTabScreen, manager.libraryFoldersViewMode, manager.artistsViewMode) {
        if (!isMainTabScreen) return@LaunchedEffect
        snapshotFlow {
            when (activeScreen) {
                "home" -> homeListState.firstVisibleItemIndex == 0 && homeListState.firstVisibleItemScrollOffset == 0
                "library" -> if (manager.libraryFoldersViewMode == GridViewMode.LIST) {
                    libraryListState.firstVisibleItemIndex == 0 && libraryListState.firstVisibleItemScrollOffset == 0
                } else {
                    libraryGridState.firstVisibleItemIndex == 0 && libraryGridState.firstVisibleItemScrollOffset == 0
                }
                "artists" -> if (manager.artistsViewMode == GridViewMode.LIST) {
                    artistsListState.firstVisibleItemIndex == 0 && artistsListState.firstVisibleItemScrollOffset == 0
                } else {
                    artistsGridState.firstVisibleItemIndex == 0 && artistsGridState.firstVisibleItemScrollOffset == 0
                }
                "search" -> searchListState.firstVisibleItemIndex == 0 && searchListState.firstVisibleItemScrollOffset == 0
                else -> false
            }
        }.collect { isAtTop ->
            if (isAtTop) {
                isTopBarVisible = true
                isNavMinimized = false
            }
        }
    }

    val canGoBack = isAnyRootModalOpen || showBulkMoreMenu || isPlayerSheetMounted || selectedSongIds.isNotEmpty() ||
        activeScreen == "settings" || activeScreen == "profile" || selectedArtist != null ||
        selectedAlbum != null || selectedPlaylist != null || selectedFolder != null ||
        selectedSmartCollection != null || activeScreen != "home"

    BackHandler(enabled = canGoBack) {
        when {
            showBulkAddToPlaylistDialog -> showBulkAddToPlaylistDialog = false
            showBulkMoreMenu -> showBulkMoreMenu = false
            showRootQuickQueuesSheet -> showRootQuickQueuesSheet = false
            showRootAutoEqSheet -> showRootAutoEqSheet = false
            showRootStatsSummaryDialog -> showRootStatsSummaryDialog = false
            activeSongForMenu != null -> activeSongForMenu = null
            activeTagEditSong != null -> activeTagEditSong = null
            activeAddToPlaylistSong != null -> activeAddToPlaylistSong = null
            activeSongInfo != null -> activeSongInfo = null
            activePlaylistForAddSearch != null -> activePlaylistForAddSearch = null
            showRootCreatePlaylistDialog -> showRootCreatePlaylistDialog = false
            showRootManagePlaylistsDialog -> showRootManagePlaylistsDialog = false
            showRootArrangePlaylistsDialog -> showRootArrangePlaylistsDialog = false
            rootCustomizingFolder != null -> rootCustomizingFolder = null
            rootCustomizingPlaylist != null -> rootCustomizingPlaylist = null
            rootSelectedArtistForActions != null -> rootSelectedArtistForActions = null
            rootSelectedArtistSongForAction != null -> rootSelectedArtistSongForAction = null
            showRootDarkSubStyleDialog -> showRootDarkSubStyleDialog = false
            showRootLightSubStyleDialog -> showRootLightSubStyleDialog = false
            rootColorPickerMode != null -> rootColorPickerMode = null
            showRootCreateArtistDialog -> showRootCreateArtistDialog = false
            showRootGridSizeDialog -> showRootGridSizeDialog = false
            showRootArtistAddSongsDialog -> showRootArtistAddSongsDialog = false
            isSettingsEqOpen -> isSettingsEqOpen = false
            isPlayerSheetMounted -> collapseFullPlayer()
            selectedSongIds.isNotEmpty() -> clearSongSelection()
            activeScreen == "settings" -> {
                activeScreen = if (previousActiveScreen != "settings") previousActiveScreen else "home"
            }
            activeScreen == "profile" -> {
                activeScreen = if (previousActiveScreen != "profile") previousActiveScreen else "home"
            }
            selectedArtist != null -> selectedArtist = null
            selectedAlbum != null -> selectedAlbum = null
            selectedPlaylist != null -> selectedPlaylist = null
            selectedFolder != null -> selectedFolder = null
            selectedSmartCollection != null -> selectedSmartCollection = null
            else -> activeScreen = "home"
        }
    }

    // Android 15/16 Predictive Back: live edge-swipe smoothly pulls FullPlayer down & unblurs background 1:1
    PredictiveBackHandler(enabled = isPlayerSheetMounted && !isAnyRootModalOpen && !showBulkMoreMenu) { backFlow ->
        try {
            backFlow.collect { backEvent ->
                val target = (1f - (backEvent.progress * 0.85f)).coerceIn(0.15f, 1f)
                playerExpandProgress.snapTo(target)
            }
            playerExpandProgress.animateTo(0f, playerMorphSpring)
        } catch (_: CancellationException) {
            playerExpandProgress.animateTo(1f, playerMorphSpring)
        }
    }

    val dynamicBg by animateColorAsState(
        targetValue = manager.getCurrentBackgroundColor(),
        animationSpec = MelovishMotion.effectSpring(),
        label = "rootDynamicBg"
    )
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusBarScrimBrush = remember(dynamicBg) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to dynamicBg.copy(alpha = 0.94f),
                0.65f to dynamicBg.copy(alpha = 0.60f),
                1.0f to Color.Transparent
            )
        )
    }

    val currentRoute: RootScreenRoute = when {
        activeScreen == "settings" -> RootScreenRoute.Settings
        activeScreen == "profile" -> RootScreenRoute.Profile
        selectedArtist != null -> RootScreenRoute.Artist(selectedArtist!!)
        selectedAlbum != null -> RootScreenRoute.Album(selectedAlbum!!)
        selectedPlaylist != null -> RootScreenRoute.PlaylistDetail(selectedPlaylist!!)
        selectedFolder != null -> RootScreenRoute.Folder(selectedFolder!!)
        selectedSmartCollection != null -> RootScreenRoute.SmartCollection(selectedSmartCollection!!)
        else -> RootScreenRoute.MainTabs
    }

    val onBottomTabSelected: (String, Boolean) -> Unit = { tab, shouldFocusSearch ->
        clearSongSelection()
        isNavMinimized = false
        if (shouldFocusSearch) {
            focusSearchTrigger = System.currentTimeMillis()
        }
        if (activeScreen == tab) {
            coroutineScope.launch {
                isTopBarVisible = true
                when (tab) {
                    "home" -> homeListState.animateScrollToItem(0)
                    "library" -> {
                        launch { libraryListState.animateScrollToItem(0) }
                        launch { libraryGridState.animateScrollToItem(0) }
                    }
                    "artists" -> {
                        launch { artistsListState.animateScrollToItem(0) }
                        launch { artistsGridState.animateScrollToItem(0) }
                    }
                    "search" -> searchListState.animateScrollToItem(0)
                }
            }
        } else {
            when (activeScreen) {
                "library" -> {
                    folderListStates.clear()
                    folderGridStates.clear()
                    coroutineScope.launch {
                        libraryListState.scrollToItem(0)
                        libraryGridState.scrollToItem(0)
                    }
                }
                "artists" -> {
                    artistListStates.clear()
                    artistGridStates.clear()
                    coroutineScope.launch {
                        artistsListState.scrollToItem(0)
                        artistsGridState.scrollToItem(0)
                    }
                }
                "home" -> {
                    playlistListStates.clear()
                    playlistGridStates.clear()
                    albumListStates.clear()
                    albumGridStates.clear()
                    coroutineScope.launch {
                        homeListState.scrollToItem(0)
                    }
                }
                "search" -> {
                    smartCollectionListStates.clear()
                    smartCollectionGridStates.clear()
                    coroutineScope.launch {
                        searchListState.scrollToItem(0)
                    }
                }
            }
            selectedFolder = null
            selectedPlaylist = null
            selectedArtist = null
            selectedAlbum = null
            selectedSmartCollection = null

            isTopBarVisible = true
            activeScreen = tab
        }
    }

    // Keep MiniPlayer & BottomNav mounted during morph so they crossfade & blur smoothly with zero pop-in
    val showMiniPlayer = manager.currentSong != null && !isMiniPlayerDismissed && selectedSongIds.isEmpty()
    val showBottomNav = isMainTabScreen && selectedSongIds.isEmpty()
    val iosEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    // Un-delegated State<Float> so 120Hz/165Hz+ nav morph NEVER recomposes MelovishRootApp or HomeScreen's LazyColumn
    val deckCollapsedTarget = if (!showBottomNav || isNavMinimized) 1f else 0f
    val navMorphProgressState = animateFloatAsState(
        targetValue = deckCollapsedTarget,
        animationSpec = tween(durationMillis = 260, easing = iosEase),
        label = "dualCapsuleMorph"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = dynamicBg
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dynamicBg)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        MelovishTouchOrigin.record(
                            x = down.position.x,
                            y = down.position.y,
                            width = size.width.toFloat(),
                            height = size.height.toFloat()
                        )
                    }
                }
                .nestedScroll(topBarNestedScrollConnection)
        ) {
            // Isolated live blur host: smoothly blurs/unblurs 1:1 as FullPlayer OR ANY root modal drags down
            ModalBlurHostBox(
                tracker = rootBlurTracker,
                hasFallbackModal = isAnyRootModalOpen,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusBarTopPadding)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = currentRoute,
                            contentKey = { route ->
                                when (route) {
                                    RootScreenRoute.Settings -> "route_settings"
                                    RootScreenRoute.Profile -> "route_profile"
                                    is RootScreenRoute.Artist -> "route_artist_${route.artist.name}"
                                    is RootScreenRoute.Album -> "route_album_${route.albumName}"
                                    is RootScreenRoute.PlaylistDetail -> "route_playlist_${route.playlist.id}"
                                    is RootScreenRoute.Folder -> "route_folder_${route.folderName}"
                                    is RootScreenRoute.SmartCollection -> "route_smart_${route.type.name}"
                                    RootScreenRoute.MainTabs -> "route_main_tabs"
                                }
                            },
                            transitionSpec = {
                                val slideSpec = tween<IntOffset>(durationMillis = 260, easing = iosEase)
                                val fadeSpec = tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)

                                val openingProfileFromLeft =
                                    initialState is RootScreenRoute.MainTabs && targetState is RootScreenRoute.Profile
                                val closingProfileToLeft =
                                    initialState is RootScreenRoute.Profile && targetState is RootScreenRoute.MainTabs
                                val openingProfileFromSettings =
                                    initialState is RootScreenRoute.Settings && targetState is RootScreenRoute.Profile
                                val closingProfileToSettings =
                                    initialState is RootScreenRoute.Profile && targetState is RootScreenRoute.Settings

                                val pushingFromRight =
                                    (!initialState.isDetail && targetState.isDetail) || openingProfileFromSettings
                                val poppingToRight =
                                    (initialState.isDetail && !targetState.isDetail) || closingProfileToSettings

                                when {
                                    openingProfileFromLeft -> ContentTransform(
                                        targetContentEnter = slideInHorizontally(animationSpec = slideSpec) { -it },
                                        initialContentExit = slideOutHorizontally(animationSpec = slideSpec) { it / 4 } + fadeOut(fadeSpec),
                                        targetContentZIndex = 1f
                                    )
                                    closingProfileToLeft -> ContentTransform(
                                        targetContentEnter = slideInHorizontally(animationSpec = slideSpec) { it / 4 } + fadeIn(fadeSpec),
                                        initialContentExit = slideOutHorizontally(animationSpec = slideSpec) { -it },
                                        targetContentZIndex = 0f
                                    )
                                    pushingFromRight -> ContentTransform(
                                        targetContentEnter = slideInHorizontally(animationSpec = slideSpec) { it },
                                        initialContentExit = slideOutHorizontally(animationSpec = slideSpec) { -it / 4 } + fadeOut(fadeSpec),
                                        targetContentZIndex = 1f
                                    )
                                    poppingToRight -> ContentTransform(
                                        targetContentEnter = slideInHorizontally(animationSpec = slideSpec) { -it / 4 } + fadeIn(fadeSpec),
                                        initialContentExit = slideOutHorizontally(animationSpec = slideSpec) { it },
                                        targetContentZIndex = 0f
                                    )
                                    else -> ContentTransform(
                                        targetContentEnter = fadeIn(tween(110)),
                                        initialContentExit = fadeOut(tween(90))
                                    )
                                }
                            },
                            label = "rootNavigationTransition"
                        ) { route ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(dynamicBg)
                            ) {
                                when (route) {
                                    RootScreenRoute.Settings -> SettingsScreen(
                                        manager = manager,
                                        listState = settingsListState,
                                        onBackClick = {
                                            activeScreen = if (previousActiveScreen != "settings") previousActiveScreen else "home"
                                        },
                                        onOpenProfile = {
                                            if (activeScreen != "profile") previousActiveScreen = activeScreen
                                            activeScreen = "profile"
                                        },
                                        onOpenEqualizer = { isSettingsEqOpen = true },
                                        onOpenAutoEq = { showRootAutoEqSheet = true },
                                        onDarkSubStyleClick = { showRootDarkSubStyleDialog = true },
                                        onLightSubStyleClick = { showRootLightSubStyleDialog = true },
                                        onOpenAccentPicker = { rootColorPickerMode = "accent" }
                                    )
                                    RootScreenRoute.Profile -> ProfileScreen(
                                        manager = manager,
                                        listState = profileListState,
                                        onBackClick = {
                                            clearSongSelection()
                                            activeScreen = if (previousActiveScreen != "profile") previousActiveScreen else "home"
                                        },
                                        onOpenStatsSummary = { period ->
                                            selectedRootStatsPeriod = period
                                            showRootStatsSummaryDialog = true
                                        },
                                        onSongMenuClick = { song -> activeSongForMenu = song },
                                        selectedSongIds = selectedSongIds,
                                        onSongLongClick = startSongSelection,
                                        onToggleSongSelection = toggleSongSelection
                                    )
                                    is RootScreenRoute.Artist -> {
                                        val curArtist = route.artist
                                        val curListState = artistListStates.getOrPut(curArtist.name) { LazyListState() }
                                        val curGridState = artistGridStates.getOrPut(curArtist.name) { LazyGridState() }

                                        ArtistDetailScreen(
                                            artistItem = curArtist,
                                            manager = manager,
                                            isDark = isDark,
                                            listState = curListState,
                                            gridState = curGridState,
                                            onBack = {
                                                clearSongSelection()
                                                selectedArtist = null
                                            },
                                            onSongMenuClick = { song: Song ->
                                                rootSelectedArtistSongForAction = Pair(song, curArtist.name)
                                            },
                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, curArtist.name) },
                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true },
                                            onOpenAddSongsDialog = { showRootArtistAddSongsDialog = true },
                                            selectedSongIds = selectedSongIds,
                                            onSongLongClick = startSongSelection,
                                            onToggleSongSelection = toggleSongSelection
                                        )
                                    }
                                    is RootScreenRoute.Album -> {
                                        val curAlbum = route.albumName
                                        val albumSongs = remember(curAlbum, manager.libraryVersion) {
                                            manager.allSongs.filter { it.album.equals(curAlbum, ignoreCase = true) }.toImmutableList()
                                        }
                                        val curListState = albumListStates.getOrPut(curAlbum) { LazyListState() }
                                        val curGridState = albumGridStates.getOrPut(curAlbum) { LazyGridState() }

                                        FilteredSongsScreen(
                                            title = "Album: $curAlbum",
                                            collectionKey = "album_$curAlbum",
                                            songs = albumSongs,
                                            manager = manager,
                                            isDark = isDark,
                                            listState = curListState,
                                            gridState = curGridState,
                                            currentViewMode = manager.filteredSongsViewMode,
                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true },
                                            onBack = {
                                                clearSongSelection()
                                                selectedAlbum = null
                                            },
                                            onSongMenuClick = { song: Song -> activeSongForMenu = song },
                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, "Album: $curAlbum") },
                                            selectedSongIds = selectedSongIds,
                                            onSongLongClick = startSongSelection,
                                            onToggleSongSelection = toggleSongSelection
                                        )
                                    }
                                    is RootScreenRoute.PlaylistDetail -> {
                                        val curPlaylist = manager.customPlaylists.find { it.id == route.playlist.id } ?: route.playlist
                                        val curListState = playlistListStates.getOrPut(curPlaylist.id) { LazyListState() }
                                        val curGridState = playlistGridStates.getOrPut(curPlaylist.id) { LazyGridState() }

                                        PlaylistDetailScreen(
                                            playlist = curPlaylist,
                                            manager = manager,
                                            isDark = isDark,
                                            listState = curListState,
                                            gridState = curGridState,
                                            onBack = {
                                                clearSongSelection()
                                                selectedPlaylist = null
                                            },
                                            onSongMenuClick = { song: Song -> activeSongForMenu = song },
                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, curPlaylist.name) },
                                            onFolderClick = { folder: String -> selectedFolder = folder },
                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true },
                                            onOpenAddSongsDialog = { activePlaylistForAddSearch = curPlaylist },
                                            selectedSongIds = selectedSongIds,
                                            onSongLongClick = startSongSelection,
                                            onToggleSongSelection = toggleSongSelection
                                        )
                                    }
                                    is RootScreenRoute.Folder -> {
                                        val curFolder = route.folderName
                                        val curListState = folderListStates.getOrPut(curFolder) { LazyListState() }
                                        val curGridState = folderGridStates.getOrPut(curFolder) { LazyGridState() }

                                        FolderSongsScreen(
                                            folderName = curFolder,
                                            manager = manager,
                                            isDark = isDark,
                                            listState = curListState,
                                            gridState = curGridState,
                                            onBack = {
                                                clearSongSelection()
                                                selectedFolder = null
                                            },
                                            onSongMenuClick = { song: Song -> activeSongForMenu = song },
                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, curFolder) },
                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true },
                                            selectedSongIds = selectedSongIds,
                                            onSongLongClick = startSongSelection,
                                            onToggleSongSelection = toggleSongSelection
                                        )
                                    }
                                    is RootScreenRoute.SmartCollection -> {
                                        val curType = route.type
                                        val collectionSongs = remember(curType, manager.libraryVersion) {
                                            computeSmartCollectionSongs(curType, manager.allSongs)
                                        }
                                        val curListState = smartCollectionListStates.getOrPut(curType) { LazyListState() }
                                        val curGridState = smartCollectionGridStates.getOrPut(curType) { LazyGridState() }
                                        val fastScrollOrder = when (curType) {
                                            SmartCollectionType.MOST_PLAYED -> SongSortOrder.MOST_PLAYED
                                            SmartCollectionType.RECENTLY_ADDED -> SongSortOrder.NEWEST
                                            else -> SongSortOrder.A_TO_Z
                                        }

                                        FilteredSongsScreen(
                                            title = "${curType.emoji} ${curType.title}",
                                            collectionKey = "smart_${curType.name}",
                                            songs = collectionSongs,
                                            manager = manager,
                                            isDark = isDark,
                                            listState = curListState,
                                            gridState = curGridState,
                                            currentViewMode = manager.filteredSongsViewMode,
                                            fastScrollSortOrder = fastScrollOrder,
                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true },
                                            onBack = {
                                                clearSongSelection()
                                                selectedSmartCollection = null
                                            },
                                            onSongMenuClick = { song: Song -> activeSongForMenu = song },
                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, curType.title) },
                                            selectedSongIds = selectedSongIds,
                                            onSongLongClick = startSongSelection,
                                            onToggleSongSelection = toggleSongSelection
                                        )
                                    }
                                    RootScreenRoute.MainTabs -> {
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            AnimatedVisibility(
                                                visible = isTopBarVisible,
                                                enter = expandVertically(
                                                    animationSpec = MelovishMotion.intSizeSpring()
                                                ) + fadeIn(animationSpec = tween(150)),
                                                exit = shrinkVertically(
                                                    animationSpec = MelovishMotion.intSizeSpring()
                                                ) + fadeOut(animationSpec = tween(120))
                                            ) {
                                                TopBar(
                                                    manager = manager,
                                                    isGearAnimating = !isPlayerExpanded && !isAnyRootModalOpen,
                                                    onProfileClick = {
                                                        clearSongSelection()
                                                        if (activeScreen != "profile") previousActiveScreen = activeScreen
                                                        activeScreen = "profile"
                                                    },
                                                    onSettingsClick = {
                                                        clearSongSelection()
                                                        if (activeScreen != "settings") previousActiveScreen = activeScreen
                                                        activeScreen = "settings"
                                                    },
                                                    onTitleClick = {
                                                        if (isMiniPlayerDismissed && manager.currentSong != null) {
                                                            manager.triggerHapticFeedback(false)
                                                            isMiniPlayerDismissed = false
                                                            if (!manager.isPlaying) {
                                                                manager.togglePlayPause()
                                                            }
                                                        }
                                                    },
                                                    onTitleLongClick = {
                                                        showRootQuickQueuesSheet = true
                                                    }
                                                )
                                            }

                                            Box(modifier = Modifier.weight(1f)) {
                                                AnimatedContent(
                                                    targetState = activeScreen,
                                                    transitionSpec = {
                                                        fadeIn(tween(100)) togetherWith fadeOut(tween(80))
                                                    },
                                                    label = "mainTabCrossfade"
                                                ) { tab ->
                                                    when (tab) {
                                                        "artists" -> ArtistsScreen(
                                                            manager = manager,
                                                            listState = artistsListState,
                                                            gridState = artistsGridState,
                                                            onArtistClick = { artist: ArtistItem -> selectedArtist = artist },
                                                            onArtistLongClick = { artist: ArtistItem -> rootSelectedArtistForActions = artist },
                                                            onOpenCreateArtist = { showRootCreateArtistDialog = true },
                                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true }
                                                        )
                                                        "search" -> SearchScreen(
                                                            manager = manager,
                                                            listState = searchListState,
                                                            focusSearchTrigger = focusSearchTrigger,
                                                            onSongMenuClick = { song: Song -> activeSongForMenu = song },
                                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, "Search Results") },
                                                            onArtistClick = { artist: ArtistItem -> selectedArtist = artist },
                                                            onFolderClick = { folder: String -> selectedFolder = folder },
                                                            onAlbumClick = { album: String -> selectedAlbum = album },
                                                            onPlaylistClick = { pl: Playlist -> selectedPlaylist = pl },
                                                            onSmartCollectionClick = { type: SmartCollectionType -> selectedSmartCollection = type },
                                                            selectedSongIds = selectedSongIds,
                                                            onSongLongClick = startSongSelection,
                                                            onToggleSongSelection = toggleSongSelection
                                                        )
                                                        "library" -> LibraryScreen(
                                                            manager = manager,
                                                            listState = libraryListState,
                                                            gridState = libraryGridState,
                                                            onFolderClick = { folder: String -> selectedFolder = folder },
                                                            onFolderLongClick = { folder: String -> rootCustomizingFolder = folder },
                                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true }
                                                        )
                                                        else -> HomeScreen(
                                                            manager = manager,
                                                            listState = homeListState,
                                                            navMorphProgressProvider = { navMorphProgressState.value.coerceIn(0f, 1f) },
                                                            onPlaylistClick = { pl: Playlist -> selectedPlaylist = pl },
                                                            onResumeClick = {
                                                                isMiniPlayerDismissed = false
                                                                manager.resumeLastPlayed()
                                                            },
                                                            onResumeLongClick = {
                                                                showRootQuickQueuesSheet = true
                                                            },
                                                            onSongClick = { song, songs -> handleSmartSongClick(song, songs, "All Songs") },
                                                            onSongMenuClick = { song: Song -> activeSongForMenu = song },
                                                            onOpenCreatePlaylist = { showRootCreatePlaylistDialog = true },
                                                            onOpenManagePlaylists = { showRootManagePlaylistsDialog = true },
                                                            onOpenArrangePlaylists = { showRootArrangePlaylistsDialog = true },
                                                            onPlaylistLongClick = { pl: Playlist -> rootCustomizingPlaylist = pl },
                                                            onOpenGridSizeDialog = { showRootGridSizeDialog = true },
                                                            selectedSongIds = selectedSongIds,
                                                            onSongLongClick = startSongSelection,
                                                            onToggleSongSelection = toggleSongSelection
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Isolated Dual Floating Capsules Overlay (1:1 finger-tracked MiniPlayer drag-up morphs into FullPlayer)
                if (showMiniPlayer || showBottomNav) {
                    DualFloatingCapsulesOverlay(
                        manager = manager,
                        activeScreen = activeScreen,
                        showMiniPlayer = showMiniPlayer,
                        showBottomNav = showBottomNav,
                        navMorphProgressState = navMorphProgressState,
                        playerExpandProgressProvider = { playerExpandProgress.value.coerceIn(0f, 1f) },
                        onPlayerExpandDrag = { deltaFrac ->
                            coroutineScope.launch {
                                playerExpandProgress.snapTo((playerExpandProgress.value + deltaFrac).coerceIn(0f, 1f))
                            }
                        },
                        onPlayerExpandDragEnd = { velocityY ->
                            settlePlayerExpand(velocityY)
                        },
                        onTabSelected = onBottomTabSelected,
                        onExpandOrb = { isNavMinimized = false },
                        onOpenFullPlayer = expandFullPlayer,
                        onDismissMiniPlayer = { isMiniPlayerDismissed = true },
                        onOpenQuickQueues = { showRootQuickQueuesSheet = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .zIndex(20f)
                    )
                }

                // Frosted Multi-Select Batch Action Bar (Blurs seamlessly behind Add-to-Playlist modal)
                AnimatedVisibility(
                    visible = selectedSongIds.isNotEmpty() && !isPlayerExpanded,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = MelovishMotion.intOffsetSpring()) + fadeIn(tween(150)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(140)) + fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .zIndex(25f)
                ) {
                    val barCardBg = manager.getCurrentSurfaceColor()
                    val barDialogBg = manager.getCurrentDialogColor()
                    val barBorder = manager.getGlassBorderBrush()
                    val barText = manager.getCurrentTextColor()
                    val accent = manager.accentColor
                    val accentBorder = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
                    val allSelected = currentSelectablePool.isNotEmpty() && currentSelectablePool.all { it.id in selectedSongIds }

                    val baseScrimAlpha = (0.62f + (manager.frostedGlassOpacity * 0.34f)).coerceIn(0.56f, 0.96f)
                    val barScrim = if (isDark) {
                        Color(0xFF060913).copy(alpha = baseScrimAlpha)
                    } else {
                        Color(0xFFEFF3F8).copy(alpha = baseScrimAlpha)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(20.dp, MainBarShape24, spotColor = if (isDark) Color.Black.copy(alpha = 0.85f) else accent.copy(alpha = 0.32f))
                            .clip(MainBarShape24)
                            .background(barScrim)
                            .background(barDialogBg)
                            .border(1.4.dp, barBorder, MainBarShape24)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            clearSongSelection()
                                        }
                                        .clip(CircleShape)
                                        .background(barCardBg)
                                        .border(1.dp, barBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("✕", color = barText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "${selectedSongIds.size} selected",
                                    color = barText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(MainThumbShape10)
                                    .background(if (allSelected) accent.copy(alpha = 0.2f) else barCardBg)
                                    .border(1.dp, if (allSelected) accentBorder else barBorder, MainThumbShape10)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        selectedSongIds = if (allSelected) {
                                            emptySet()
                                        } else {
                                            currentSelectablePool.map { it.id }.toSet()
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (allSelected) "Deselect All" else "Select All",
                                    color = if (allSelected) accent else barText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(MainChipShape12)
                                    .background(accent)
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(true)
                                        manager.addSongsToQueue(selectedSongsList)
                                        clearSongSelection()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Add to Queue", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(MainChipShape12)
                                    .background(barCardBg)
                                    .border(1.2.dp, barBorder, MainChipShape12)
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        manager.playSongsNextInQueue(selectedSongsList)
                                        clearSongSelection()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Play Next", color = barText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(MainChipShape12)
                                    .background(barCardBg)
                                    .border(1.2.dp, barBorder, MainChipShape12)
                                    .pressScale()
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        showBulkAddToPlaylistDialog = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("+ Playlist", color = barText, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            showBulkMoreMenu = true
                                        }
                                        .clip(MainChipShape12)
                                        .background(barCardBg)
                                        .border(1.2.dp, barBorder, MainChipShape12),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("⋮", color = barText, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                GlassmorphicDropdownMenu(
                                    expanded = showBulkMoreMenu,
                                    onDismissRequest = { showBulkMoreMenu = false },
                                    manager = manager
                                ) {
                                    GlassDropdownMenuItem(
                                        text = "🔗 Share (${selectedSongsList.size})",
                                        isSelected = false,
                                        manager = manager,
                                        onClick = {
                                            showBulkMoreMenu = false
                                            val uris = ArrayList<Uri>(selectedSongsList.map { it.uri })
                                            if (uris.isNotEmpty()) {
                                                val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                                    type = "audio/*"
                                                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                                }
                                                context.startActivity(Intent.createChooser(shareIntent, "Share ${uris.size} tracks"))
                                            }
                                            clearSongSelection()
                                        }
                                    )
                                    GlassDropdownMenuItem(
                                        text = "🙈 Hide Audio (${selectedSongsList.size})",
                                        isSelected = false,
                                        manager = manager,
                                        onClick = {
                                            showBulkMoreMenu = false
                                            manager.hideAudioList(selectedSongsList.map { it.id })
                                            clearSongSelection()
                                        }
                                    )
                                    GlassDropdownMenuItem(
                                        text = "🗑 Delete (${selectedSongsList.size})",
                                        isSelected = false,
                                        manager = manager,
                                        onClick = {
                                            showBulkMoreMenu = false
                                            manager.requestDeleteSongs(selectedSongsList)
                                            clearSongSelection()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Soft status bar top gradient (lives inside ModalBlurHostBox so it blurs naturally behind modals)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarTopPadding + 14.dp)
                        .align(Alignment.TopCenter)
                        .background(statusBarScrimBrush)
                )
            }

            // Continuous 1:1 FullPlayer Sheet (Zero-recomposition GPU morph driven by playerExpandProgress)
            if (manager.currentSong != null && isPlayerSheetMounted) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(200f)
                ) {
                    FullPlayerSheet(
                        manager = manager,
                        expandProgressProvider = { playerExpandProgress.value.coerceIn(0f, 1f) },
                        onExpandDragDelta = { deltaFrac ->
                            coroutineScope.launch {
                                playerExpandProgress.snapTo((playerExpandProgress.value + deltaFrac).coerceIn(0f, 1f))
                            }
                        },
                        onExpandDragEnd = { velocityY ->
                            settlePlayerExpand(velocityY)
                        },
                        onDismiss = collapseFullPlayer,
                        onGoToArtist = { artistName ->
                            val matchingArtist = manager.parsedArtistsList.find { it.name.equals(artistName, ignoreCase = true) }
                                ?: ArtistItem(
                                    name = artistName,
                                    songs = manager.allSongs.filter { it.artist.contains(artistName, ignoreCase = true) }.toImmutableList()
                                )
                            selectedFolder = null
                            selectedPlaylist = null
                            selectedAlbum = null
                            selectedSmartCollection = null
                            selectedArtist = matchingArtist
                            collapseFullPlayer()
                        }
                    )
                }
            }

            // All root modals stream live 1:1 drag/minimize blur progress into rootBlurTracker
            CompositionLocalProvider(LocalModalBlurTracker provides rootBlurTracker) {
                if (showRootQuickQueuesSheet) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        QuickQueuesGlobalSheet(
                            manager = manager,
                            isPlayerSurfaceVisible = !isMiniPlayerDismissed || isPlayerExpanded,
                            onRestoreMiniPlayer = { isMiniPlayerDismissed = false },
                            onOpenFullPlayer = {
                                isMiniPlayerDismissed = false
                                expandFullPlayer()
                            },
                            onDismiss = { showRootQuickQueuesSheet = false }
                        )
                    }
                }

                if (showRootAutoEqSheet) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        PerDeviceAutoEqSheet(
                            manager = manager,
                            onDismiss = { showRootAutoEqSheet = false }
                        )
                    }
                }

                if (showRootStatsSummaryDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        ListeningStatsSummaryDialog(
                            manager = manager,
                            initialPeriod = selectedRootStatsPeriod,
                            onDismiss = { showRootStatsSummaryDialog = false }
                        )
                    }
                }

                if (showBulkAddToPlaylistDialog && selectedSongsList.isNotEmpty()) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        AddMultipleToPlaylistDialog(
                            manager = manager,
                            songs = selectedSongsList,
                            onDismiss = { showBulkAddToPlaylistDialog = false },
                            onDone = {
                                Toast.makeText(context, "Added ${selectedSongsList.size} tracks to playlist", Toast.LENGTH_SHORT).show()
                                clearSongSelection()
                            }
                        )
                    }
                }

                if (isSettingsEqOpen) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        EqualizerSheet(manager = manager, onDismiss = { isSettingsEqOpen = false })
                    }
                }

                if (showRootCreatePlaylistDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        CreatePlaylistDialog(
                            manager = manager,
                            onDismiss = { showRootCreatePlaylistDialog = false }
                        )
                    }
                }

                if (showRootCreateArtistDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        CreateArtistDialog(
                            manager = manager,
                            onDismiss = { showRootCreateArtistDialog = false }
                        )
                    }
                }

                if (showRootArtistAddSongsDialog && selectedArtist != null) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        ArtistAddSongsDialog(
                            artistName = selectedArtist!!.name,
                            manager = manager,
                            onDismiss = { showRootArtistAddSongsDialog = false }
                        )
                    }
                }

                if (activePlaylistForAddSearch != null) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        PlaylistAddSearchDialog(
                            playlist = activePlaylistForAddSearch!!,
                            manager = manager,
                            onDismiss = { activePlaylistForAddSearch = null },
                            onNavigateToFolder = { folder ->
                                activePlaylistForAddSearch = null
                                selectedFolder = folder
                            }
                        )
                    }
                }

                if (showRootManagePlaylistsDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        ManagePlaylistsDialog(
                            manager = manager,
                            isDark = isDark,
                            onAddNew = { showRootCreatePlaylistDialog = true },
                            onDismiss = { showRootManagePlaylistsDialog = false }
                        )
                    }
                }

                if (showRootArrangePlaylistsDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        ArrangePlaylistsDialog(
                            manager = manager,
                            isDark = isDark,
                            onDismiss = { showRootArrangePlaylistsDialog = false }
                        )
                    }
                }

                if (showRootGridSizeDialog) {
                    val currentMode = when {
                        selectedArtist != null -> manager.artistInnerViewMode
                        selectedAlbum != null || selectedSmartCollection != null -> manager.filteredSongsViewMode
                        selectedFolder != null -> manager.folderInnerViewMode
                        selectedPlaylist != null -> manager.playlistInnerViewMode
                        activeScreen == "library" -> manager.libraryFoldersViewMode
                        activeScreen == "artists" -> manager.artistsViewMode
                        else -> manager.homeViewMode
                    }
                    Box(modifier = Modifier.zIndex(999f)) {
                        GridSizeDialog(
                            currentMode = currentMode,
                            isDark = isDark,
                            accent = manager.accentColor,
                            onSelectMode = { newMode ->
                                when {
                                    selectedArtist != null -> manager.updateArtistInnerViewMode(newMode)
                                    selectedAlbum != null || selectedSmartCollection != null -> manager.updateFilteredSongsViewMode(newMode)
                                    selectedFolder != null -> manager.updateFolderInnerViewMode(newMode)
                                    selectedPlaylist != null -> manager.updatePlaylistInnerViewMode(newMode)
                                    activeScreen == "library" -> manager.updateLibraryFoldersViewMode(newMode)
                                    activeScreen == "artists" -> manager.updateArtistsViewMode(newMode)
                                    else -> manager.updateHomeViewMode(newMode)
                                }
                            },
                            onDismiss = { showRootGridSizeDialog = false }
                        )
                    }
                }

                if (showRootDarkSubStyleDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        DarkThemeVariantDialog(
                            manager = manager,
                            currentStyle = manager.darkThemeSubStyle,
                            accent = manager.accentColor,
                            isDark = isDark,
                            onSelect = { selected ->
                                manager.triggerHapticFeedback(true)
                                manager.setDarkSubStyle(selected)
                                manager.setTheme("Dark")
                                showRootDarkSubStyleDialog = false
                            },
                            onOpenColorWheel = {
                                showRootDarkSubStyleDialog = false
                                rootColorPickerMode = "dark_theme"
                            },
                            onDismiss = { showRootDarkSubStyleDialog = false }
                        )
                    }
                }

                if (showRootLightSubStyleDialog) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        LightThemeVariantDialog(
                            manager = manager,
                            currentStyle = manager.lightThemeSubStyle,
                            accent = manager.accentColor,
                            isDark = isDark,
                            onSelect = { selected ->
                                manager.triggerHapticFeedback(true)
                                manager.setLightSubStyle(selected)
                                manager.setTheme("Light")
                                showRootLightSubStyleDialog = false
                            },
                            onOpenColorWheel = {
                                showRootLightSubStyleDialog = false
                                rootColorPickerMode = "light_theme"
                            },
                            onDismiss = { showRootLightSubStyleDialog = false }
                        )
                    }
                }

                if (rootColorPickerMode != null) {
                    val mode = rootColorPickerMode!!
                    val pickerTitle = when (mode) {
                        "accent" -> "Select Accent Color"
                        "dark_theme" -> "Custom Dark Frosted Hue"
                        else -> "Custom Frosted Hue"
                    }

                    val initialCol = when (mode) {
                        "dark_theme" -> manager.customDarkFrostedHueColor
                        "light_theme" -> manager.customFrostedHueColor
                        else -> manager.accentColor
                    }

                    Box(modifier = Modifier.zIndex(999f)) {
                        FolderColourPickerDialog(
                            manager = manager,
                            title = pickerTitle,
                            initialColor = initialCol,
                            onColorSelected = { col ->
                                manager.triggerHapticFeedback(true)
                                when (mode) {
                                    "accent" -> {
                                        manager.updateAccent(col)
                                    }
                                    "dark_theme" -> {
                                        manager.setCustomDarkFrostedHue(col)
                                        manager.setTheme("Dark")
                                    }
                                    "light_theme" -> {
                                        manager.setCustomFrostedHue(col)
                                        manager.setTheme("Light")
                                    }
                                }
                                rootColorPickerMode = null
                            },
                            onDismiss = { rootColorPickerMode = null }
                        )
                    }
                }

                if (rootCustomizingFolder != null) {
                    val folder = rootCustomizingFolder!!
                    var showRainbowWheelForFolder by remember(folder) { mutableStateOf(false) }
                    BackHandler(enabled = showRainbowWheelForFolder) {
                        showRainbowWheelForFolder = false
                    }
                    Box(modifier = Modifier.zIndex(999f)) {
                        if (!showRainbowWheelForFolder) {
                            FolderColorDialog(
                                manager = manager,
                                folderName = folder,
                                currentColor = manager.getFolderColor(folder),
                                isDark = isDark,
                                onColorSelected = { newColor ->
                                    manager.updateFolderColorOnly(folder, newColor.toArgb().toLong())
                                    rootCustomizingFolder = null
                                },
                                onOpenRainbowPicker = { showRainbowWheelForFolder = true },
                                onDismiss = { rootCustomizingFolder = null }
                            )
                        } else {
                            FolderColourPickerDialog(
                                manager = manager,
                                title = "Colour Picker",
                                initialColor = manager.getFolderColor(folder),
                                onColorSelected = { newColor ->
                                    manager.updateFolderColorOnly(folder, newColor.toArgb().toLong())
                                    rootCustomizingFolder = null
                                },
                                onDismiss = { showRainbowWheelForFolder = false }
                            )
                        }
                    }
                }

                if (rootCustomizingPlaylist != null) {
                    val pl = rootCustomizingPlaylist!!
                    var showRainbowWheelForPl by remember(pl.id) { mutableStateOf(false) }
                    BackHandler(enabled = showRainbowWheelForPl) {
                        showRainbowWheelForPl = false
                    }
                    Box(modifier = Modifier.zIndex(999f)) {
                        if (!showRainbowWheelForPl) {
                            FavouritePlaylistLongPressDialog(
                                playlist = pl,
                                manager = manager,
                                isDark = isDark,
                                onOpenRainbowPicker = { showRainbowWheelForPl = true },
                                onDismiss = { rootCustomizingPlaylist = null }
                            )
                        } else {
                            FolderColourPickerDialog(
                                manager = manager,
                                title = "Colour Picker",
                                initialColor = Color(pl.iconColorHex),
                                onColorSelected = { newColor ->
                                    manager.updatePlaylistColorOnly(pl, newColor.toArgb().toLong())
                                    rootCustomizingPlaylist = null
                                },
                                onDismiss = { showRainbowWheelForPl = false }
                            )
                        }
                    }
                }

                if (rootSelectedArtistForActions != null) {
                    val targetArtist = rootSelectedArtistForActions!!
                    Box(modifier = Modifier.zIndex(999f)) {
                        RootArtistActionModal(
                            artist = targetArtist,
                            manager = manager,
                            isDark = isDark,
                            onDismiss = { rootSelectedArtistForActions = null }
                        )
                    }
                }

                if (rootSelectedArtistSongForAction != null) {
                    val (song, artistName) = rootSelectedArtistSongForAction!!
                    var showMoveTargetDialog by remember(song.id) { mutableStateOf(false) }
                    val cardBg = manager.getCurrentSurfaceColor()
                    val glassBorderBrush = manager.getGlassBorderBrush()

                    Box(modifier = Modifier.zIndex(999f)) {
                        if (!showMoveTargetDialog) {
                            AnimatedSheetContainer(
                                manager = manager,
                                onDismiss = { rootSelectedArtistSongForAction = null }
                            ) { dismissSheet ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .clip(MainSheetShapeTop28)
                                        .background(manager.getCurrentDialogColor())
                                        .border(1.2.dp, glassBorderBrush, MainSheetShapeTop28)
                                        .padding(22.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(song.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = manager.getCurrentTextColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Spacer(modifier = Modifier.height(4.dp))

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MainChipShape12)
                                                .clickable { showMoveTargetDialog = true }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("➡", fontSize = 18.sp)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text("Move track to another artist...", fontSize = 15.sp, color = manager.getCurrentTextColor(), fontWeight = FontWeight.SemiBold)
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MainChipShape12)
                                                .clickable {
                                                    ArtistDataManager.removeSongFromArtist(artistName, song.id)
                                                    manager.refreshArtistsInBackground()
                                                    rootSelectedArtistSongForAction = null
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("🗑", fontSize = 18.sp)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text("Remove track from this artist", fontSize = 15.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MainChipShape12)
                                                .clickable {
                                                    rootSelectedArtistSongForAction = null
                                                    activeSongForMenu = song
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("⚙️", fontSize = 18.sp)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text("Other song options...", fontSize = 15.sp, color = manager.getCurrentTextColor(), fontWeight = FontWeight.SemiBold)
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = dismissSheet,
                                            modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                            border = BorderStroke(1.2.dp, glassBorderBrush),
                                            shape = MainChipShape12
                                        ) {
                                            Text("Cancel", color = manager.getCurrentTextColor(), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else {
                            var destSearch by remember { mutableStateOf("") }
                            val destCandidates by produceState(
                                initialValue = emptyList<ArtistItem>(),
                                artistName,
                                destSearch,
                                manager.parsedArtistsList.size
                            ) {
                                val snap = manager.parsedArtistsList.toList()
                                val q = destSearch.trim()
                                if (q.isNotEmpty()) delay(50L)
                                value = withContext(Dispatchers.Default) {
                                    snap.filter { it.name != artistName && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
                                }
                            }

                            AnimatedSheetContainer(
                                manager = manager,
                                onDismiss = { showMoveTargetDialog = false }
                            ) { dismissMove ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(0.85f)
                                        .imePadding()
                                        .navigationBarsPadding()
                                        .clip(MainSheetShapeTop28)
                                        .background(manager.getCurrentDialogColor())
                                        .border(1.2.dp, glassBorderBrush, MainSheetShapeTop28)
                                        .padding(20.dp)
                                ) {
                                    Column {
                                        Text("Move '${song.title}' to:", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = manager.getCurrentTextColor())
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = destSearch,
                                            onValueChange = { destSearch = it },
                                            placeholder = { Text("Search target artist...") },
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = manager.getCurrentTextColor(),
                                                unfocusedTextColor = manager.getCurrentTextColor(),
                                                focusedContainerColor = cardBg,
                                                unfocusedContainerColor = cardBg,
                                                focusedBorderColor = manager.accentColor,
                                                cursorColor = manager.accentColor
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))

                                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(
                                                items = destCandidates,
                                                key = { it.name },
                                                contentType = { "move_dest_row" }
                                            ) { target ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(MainChipShape12)
                                                        .background(cardBg)
                                                        .border(1.2.dp, glassBorderBrush, MainChipShape12)
                                                        .clickable {
                                                            ArtistDataManager.moveSongToArtist(song, artistName, target.name)
                                                            manager.refreshArtistsInBackground()
                                                            Toast.makeText(context, "Moved to ${target.name}", Toast.LENGTH_SHORT).show()
                                                            rootSelectedArtistSongForAction = null
                                                        }
                                                        .padding(12.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("🎙️", fontSize = 18.sp)
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(target.name, color = manager.getCurrentTextColor(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = dismissMove,
                                            modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                            border = BorderStroke(1.2.dp, glassBorderBrush),
                                            shape = MainChipShape12
                                        ) {
                                            Text("Back", color = manager.getCurrentTextColor(), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeSongForMenu != null) {
                    val s = activeSongForMenu!!
                    Box(modifier = Modifier.zIndex(999f)) {
                        SongItemActionModal(
                            manager = manager,
                            song = s,
                            isDark = isDark,
                            isShuffleBlacklisted = s.id in manager.shuffleBlacklistedSongIds,
                            onDismiss = { activeSongForMenu = null },
                            onPlayNext = {
                                manager.playNextInQueue(s)
                                activeSongForMenu = null
                            },
                            onAddToQueue = {
                                manager.addSongsToQueue(listOf(s))
                                activeSongForMenu = null
                            },
                            onAddToPlaylist = {
                                activeAddToPlaylistSong = s
                                activeSongForMenu = null
                            },
                            onGoToAlbum = {
                                selectedAlbum = s.album
                                activeSongForMenu = null
                            },
                            onGoToArtist = {
                                val matchingArtist = manager.parsedArtistsList.find { it.name.equals(s.artist, ignoreCase = true) }
                                    ?: ArtistItem(name = s.artist, songs = listOf(s).toImmutableList())
                                selectedArtist = matchingArtist
                                activeSongForMenu = null
                            },
                            onShare = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/*"
                                    putExtra(Intent.EXTRA_STREAM, s.uri)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share ${s.title}"))
                                activeSongForMenu = null
                            },
                            onTagEditor = {
                                activeTagEditSong = s
                                activeSongForMenu = null
                            },
                            onDetails = {
                                activeSongInfo = s
                                activeSongForMenu = null
                            },
                            onSetRingtone = {
                                manager.setAsRingtone(s)
                                activeSongForMenu = null
                            },
                            onToggleShuffleBlacklist = {
                                manager.triggerHapticFeedback(false)
                                manager.toggleShuffleBlacklistSong(s.id)
                                activeSongForMenu = null
                            },
                            onDelete = {
                                manager.deleteSongFromDevice(s)
                                activeSongForMenu = null
                            }
                        )
                    }
                }

                if (activeTagEditSong != null) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        TagEditorDialog(manager = manager, song = activeTagEditSong!!, onDismiss = { activeTagEditSong = null })
                    }
                }

                if (activeAddToPlaylistSong != null) {
                    Box(modifier = Modifier.zIndex(999f)) {
                        AddToPlaylistDialog(manager = manager, song = activeAddToPlaylistSong!!, onDismiss = { activeAddToPlaylistSong = null })
                    }
                }

                if (activeSongInfo != null) {
                    val s = activeSongInfo!!
                    Box(modifier = Modifier.zIndex(999f)) {
                        SongInfoDialog(manager = manager, song = s, isDark = isDark, onDismiss = { activeSongInfo = null })
                    }
                }
            }
        }
    }
}

// Isolated Overlay so 120Hz/165Hz+ nav-morph & player-morph progress never recompose MelovishRootApp or HomeScreen
@UnstableApi
@Composable
private fun DualFloatingCapsulesOverlay(
    manager: MusicManager,
    activeScreen: String,
    showMiniPlayer: Boolean,
    showBottomNav: Boolean,
    navMorphProgressState: State<Float>,
    playerExpandProgressProvider: () -> Float,
    onPlayerExpandDrag: (Float) -> Unit,
    onPlayerExpandDragEnd: (Float) -> Unit,
    onTabSelected: (String, Boolean) -> Unit,
    onExpandOrb: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onDismissMiniPlayer: () -> Unit,
    onOpenQuickQueues: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val isCompactEnabled = manager.isCompactNavMorphEnabled
    val floatOffsetPx = with(density) { 68.dp.toPx() }
    val slideOutPx = with(density) { 82.dp.toPx() }
    val miniLiftPx = with(density) { 38.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 10.dp)
            .height(if (showBottomNav) 132.dp else 66.dp)
    ) {
        // 1. Lower Deck: Full BottomNavBar (draw-phase graphicsLayer reads both nav & player morph -> zero recomposition)
        if (showBottomNav) {
            BottomNavBar(
                manager = manager,
                activeTab = activeScreen,
                onTabSelected = { tab, focusSearch ->
                    if (navMorphProgressState.value < 0.45f && playerExpandProgressProvider() < 0.15f) {
                        onTabSelected(tab, focusSearch)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .graphicsLayer {
                        val p = navMorphProgressState.value.coerceIn(0f, 1f)
                        val ep = playerExpandProgressProvider().coerceIn(0f, 1f)
                        val playerFade = (1f - (ep * 2.4f)).coerceIn(0f, 1f)
                        if (isCompactEnabled) {
                            transformOrigin = TransformOrigin(0.08f, 0.5f)
                            scaleX = 1f - (0.65f * p)
                            scaleY = 1f - (0.12f * p)
                            translationY = slideOutPx * 0.45f * ep
                            alpha = ((1f - (p * 1.55f)).coerceIn(0f, 1f)) * playerFade
                        } else {
                            translationY = (slideOutPx * p) + (slideOutPx * 0.45f * ep)
                            val s = 1f - (0.06f * p)
                            scaleX = s
                            scaleY = s
                            alpha = ((1f - (p * 1.35f)).coerceIn(0f, 1f)) * playerFade
                        }
                    }
            )
        }

        // 2. Option B Left Glass Orb (draw-phase graphicsLayer reads state -> zero recomposition)
        if (showBottomNav && isCompactEnabled) {
            CompactNavOrbButton(
                activeTab = activeScreen,
                manager = manager,
                onClick = {
                    val orbProgress = ((navMorphProgressState.value.coerceIn(0f, 1f) - 0.20f) / 0.80f).coerceIn(0f, 1f)
                    if (orbProgress > 0.4f && playerExpandProgressProvider() < 0.15f) {
                        manager.triggerHapticFeedback(false)
                        onExpandOrb()
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 2.dp)
                    .graphicsLayer {
                        val p = navMorphProgressState.value.coerceIn(0f, 1f)
                        val ep = playerExpandProgressProvider().coerceIn(0f, 1f)
                        val orbProgress = ((p - 0.20f) / 0.80f).coerceIn(0f, 1f)
                        val playerFade = (1f - (ep * 2.4f)).coerceIn(0f, 1f)
                        val s = 0.68f + (0.32f * orbProgress)
                        scaleX = s
                        scaleY = s
                        alpha = orbProgress * playerFade
                    }
            )
        }

        // 3. Single Persistent MiniPlayerDock (smoothly lifts & fades out 0f -> 0.35f as FullPlayer takes over)
        if (showMiniPlayer) {
            val p = navMorphProgressState.value.coerceIn(0f, 1f)
            val startPad = when {
                !showBottomNav -> 14.dp
                isCompactEnabled -> (24f + (50f * p)).dp
                else -> (24f - (12f * p)).dp
            }
            val endPad = when {
                !showBottomNav -> 14.dp
                isCompactEnabled -> (24f - (14f * p)).dp
                else -> (24f - (12f * p)).dp
            }

            MiniPlayerDock(
                manager = manager,
                onClick = onOpenFullPlayer,
                onDismiss = onDismissMiniPlayer,
                onLongClick = onOpenQuickQueues,
                onExpandDragDelta = onPlayerExpandDrag,
                onExpandDragEnd = onPlayerExpandDragEnd,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = startPad, end = endPad)
                    .offset {
                        IntOffset(0, if (showBottomNav) (-floatOffsetPx * (1f - navMorphProgressState.value.coerceIn(0f, 1f))).roundToInt() else 0)
                    }
                    .graphicsLayer {
                        val ep = playerExpandProgressProvider().coerceIn(0f, 1f)
                        val miniFade = (1f - (ep * 2.8f)).coerceIn(0f, 1f)
                        val s = 1f + (0.05f * ep)
                        scaleX = s
                        scaleY = s
                        translationY = -miniLiftPx * ep
                        alpha = miniFade
                    }
            )
        }
    }
}

// =========================================================================
// 📌 HOME SCREEN (Lazy Grid Chunking + Zero-Recomp Resume FAB + Fast Scroller)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun HomeScreen(
    manager: MusicManager,
    listState: LazyListState,
    navMorphProgressProvider: () -> Float = { 0f },
    onPlaylistClick: (Playlist) -> Unit,
    onResumeClick: () -> Unit,
    onResumeLongClick: () -> Unit = {},
    onSongClick: (Song, List<Song>) -> Unit,
    onSongMenuClick: (Song) -> Unit,
    onOpenCreatePlaylist: () -> Unit,
    onOpenManagePlaylists: () -> Unit,
    onOpenArrangePlaylists: () -> Unit,
    onPlaylistLongClick: (Playlist) -> Unit,
    onOpenGridSizeDialog: () -> Unit,
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val isSelectionMode = selectedSongIds.isNotEmpty()
    val density = LocalDensity.current

    var showSortMenu by remember { mutableStateOf(false) }

    val sortedSongs: ImmutableList<Song> = remember(manager.libraryVersion, manager.currentSortOrder) {
        HomeSortedSongsCache.get(manager.libraryVersion, manager.currentSortOrder, manager.allSongs)
    }

    val recents: ImmutableList<Song> = remember(manager.historyVersion, manager.historySongs.size) {
        manager.historySongs.take(30).toImmutableList()
    }

    // Lazily chunk ONLY for the currently active view mode (zero wasted sub-list allocations in LIST mode)
    val homeMode = manager.homeViewMode
    val activeGridRows = remember(sortedSongs, homeMode) {
        when (homeMode) {
            GridViewMode.LIST -> emptyList()
            GridViewMode.GRID_2, GridViewMode.HERO_GRID -> sortedSongs.chunked(2)
            GridViewMode.GRID_3 -> sortedSongs.chunked(3)
            GridViewMode.GRID_4 -> sortedSongs.chunked(4)
        }
    }

    val configuration = LocalConfiguration.current
    val cardWidth = ((configuration.screenWidthDp - 32 - (3 * 8)) / 4).coerceAtLeast(76).dp
    val showSkeleton = (manager.isScanningStorage || manager.isInitialLoading) && manager.allSongs.isEmpty()

    val fabLiftPx = with(density) { 66.dp.toPx() }
    val fabInsetEndPx = with(density) { 14.dp.toPx() }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "home_recents_section", contentType = "recents_carousel") {
                Text(text = "Recently Played", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Spacer(modifier = Modifier.height(10.dp))

                if (showSkeleton) {
                    val brush = shimmerBrush(isDark)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(4) {
                            Box(
                                modifier = Modifier
                                    .width(116.dp)
                                    .height(116.dp)
                                    .clip(MainCardShape20)
                                    .background(brush)
                            )
                        }
                    }
                } else if (recents.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(MainCardShape18)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, MainCardShape18),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No recently played tracks yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(
                            items = recents,
                            key = { it.id },
                            contentType = { "recent_song_card" }
                        ) { song ->
                            RecentlyPlayedCard(
                                song = song,
                                manager = manager,
                                onClick = { onSongClick(song, manager.historySongs) }
                            )
                        }
                    }
                }
            }

            item(key = "home_playlists_section", contentType = "playlists_carousel") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Favourite Playlists", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            onOpenManagePlaylists()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = manager.accentColor),
                        shape = MainChipShape12,
                        modifier = Modifier.pressScale()
                    ) {
                        Text("Manage", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (showSkeleton) {
                    val brush = shimmerBrush(isDark)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(4) {
                            Box(
                                modifier = Modifier
                                    .size(cardWidth)
                                    .clip(MainCardShape16)
                                    .background(brush)
                            )
                        }
                    }
                } else if (manager.customPlaylists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .clip(MainCardShape18)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, MainCardShape18),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No playlists yet. Tap 'Manage' to add.", color = Color(0xFF64748B), fontSize = 13.sp)
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(
                            items = manager.customPlaylists,
                            key = { _, pl -> pl.id },
                            contentType = { _, _ -> "favourite_playlist_card" }
                        ) { _, pl ->
                            Box(
                                modifier = Modifier
                                    .size(cardWidth)
                                    .clip(MainCardShape16)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, MainCardShape16)
                                    .combinedClickable(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            onPlaylistClick(pl)
                                        },
                                        onLongClick = {
                                            manager.triggerHapticFeedback(true)
                                            onPlaylistLongClick(pl)
                                        }
                                    )
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    GlassmorphicFolderIcon(
                                        folderColor = Color(pl.iconColorHex),
                                        modifier = Modifier.size(46.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        pl.name,
                                        color = textColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        "${pl.songIds.size}",
                                        color = Color(pl.iconColorHex),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "home_all_songs_header", contentType = "all_songs_header") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("All Songs", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val displayCount = if (manager.totalSongsCount > 0) manager.totalSongsCount else manager.allSongs.size
                        Box(
                            modifier = Modifier
                                .clip(MainChipShape12)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, MainChipShape12)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(if (showSkeleton) "Loading..." else "$displayCount Songs", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(6.dp))

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        manager.cycleNextHomeViewMode()
                                    },
                                    onLongClick = {
                                        manager.triggerHapticFeedback(true)
                                        onOpenGridSizeDialog()
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            GridViewModeVectorIcon(mode = homeMode, tint = accent, modifier = Modifier.size(16.dp))
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        showSortMenu = true
                                    }
                                    .clip(CircleShape)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                SortListVector(tint = accent, modifier = Modifier.size(18.dp))
                            }

                            GlassmorphicDropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                                manager = manager
                            ) {
                                listOf(
                                    Pair("A to Z", SongSortOrder.A_TO_Z),
                                    Pair("Z to A", SongSortOrder.Z_TO_A),
                                    Pair("Newest First", SongSortOrder.NEWEST),
                                    Pair("Oldest First", SongSortOrder.OLDEST),
                                    Pair("By Artist", SongSortOrder.ARTIST),
                                    Pair("By File Size", SongSortOrder.FILE_SIZE),
                                    Pair("By Duration", SongSortOrder.DURATION),
                                    Pair("Most Played", SongSortOrder.MOST_PLAYED)
                                ).forEach { (label, order) ->
                                    GlassDropdownMenuItem(
                                        text = label,
                                        isSelected = manager.currentSortOrder == order,
                                        manager = manager,
                                        onClick = {
                                            manager.setPersistentSongSort(order)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .bounceClick {
                                    if (sortedSongs.isNotEmpty()) {
                                        manager.triggerHapticFeedback(true)
                                        manager.playShuffled(sortedSongs, "All Songs")
                                    }
                                }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            ShuffleActionVector(tint = accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            if (showSkeleton) {
                when (homeMode) {
                    GridViewMode.LIST -> items(8) { ShimmerSkeletonRow(isDark = isDark) }
                    GridViewMode.GRID_2 -> items(4) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(modifier = Modifier.weight(1f)) { ShimmerSkeletonGridItem(aspectRatio = 1f, isDark = isDark) }
                            Box(modifier = Modifier.weight(1f)) { ShimmerSkeletonGridItem(aspectRatio = 1f, isDark = isDark) }
                        }
                    }
                    GridViewMode.GRID_3 -> items(4) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (i in 0 until 3) {
                                Box(modifier = Modifier.weight(1f)) { ShimmerSkeletonGridItem(aspectRatio = 1f, isDark = isDark) }
                            }
                        }
                    }
                    GridViewMode.GRID_4 -> items(4) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 0 until 4) {
                                Box(modifier = Modifier.weight(1f)) { ShimmerSkeletonGridItem(aspectRatio = 1f, isDark = isDark) }
                            }
                        }
                    }
                    GridViewMode.HERO_GRID -> items(3) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(modifier = Modifier.weight(1f)) { ShimmerSkeletonGridItem(aspectRatio = 1f, isDark = isDark, isHero = true) }
                            Box(modifier = Modifier.weight(1f)) { ShimmerSkeletonGridItem(aspectRatio = 1f, isDark = isDark, isHero = true) }
                        }
                    }
                }
            } else if (sortedSongs.isEmpty()) {
                item(key = "home_empty_state", contentType = "empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp)
                            .clip(MainCardShape20)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, MainCardShape20)
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(text = "🎵", fontSize = 42.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No Audio Files Found",
                                color = textColor,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add MP3 or audio files to your device storage to see them here.",
                                color = Color(0xFF64748B),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                when (homeMode) {
                    GridViewMode.LIST -> {
                        items(
                            items = sortedSongs,
                            key = { it.id },
                            contentType = { "home_song_row" }
                        ) { song ->
                            UniversalSongRow(
                                song = song,
                                manager = manager,
                                isDark = isDark,
                                isSelected = song.id in selectedSongIds,
                                isSelectionMode = isSelectionMode,
                                onPlay = {
                                    if (isSelectionMode) onToggleSongSelection(song)
                                    else onSongClick(song, sortedSongs)
                                },
                                onLongClick = { onSongLongClick(song) },
                                onMenuClick = { onSongMenuClick(song) }
                            )
                        }
                    }
                    GridViewMode.GRID_2 -> {
                        items(
                            items = activeGridRows,
                            key = { it.first().id },
                            contentType = { "home_grid_2" }
                        ) { rowSongs ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                rowSongs.forEach { song ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        SquareAlbumOverlayCard(
                                            song = song,
                                            manager = manager,
                                            isDark = isDark,
                                            isSelected = song.id in selectedSongIds,
                                            isSelectionMode = isSelectionMode,
                                            onPlay = {
                                                if (isSelectionMode) onToggleSongSelection(song)
                                                else onSongClick(song, sortedSongs)
                                            },
                                            onLongClick = { onSongLongClick(song) },
                                            onMenuClick = { onSongMenuClick(song) }
                                        )
                                    }
                                }
                                if (rowSongs.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    GridViewMode.GRID_3 -> {
                        items(
                            items = activeGridRows,
                            key = { it.first().id },
                            contentType = { "home_grid_3" }
                        ) { rowSongs ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowSongs.forEach { song ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        SquareAlbumOverlayCard(
                                            song = song,
                                            manager = manager,
                                            isDark = isDark,
                                            isSelected = song.id in selectedSongIds,
                                            isSelectionMode = isSelectionMode,
                                            onPlay = {
                                                if (isSelectionMode) onToggleSongSelection(song)
                                                else onSongClick(song, sortedSongs)
                                            },
                                            onLongClick = { onSongLongClick(song) },
                                            onMenuClick = { onSongMenuClick(song) }
                                        )
                                    }
                                }
                                for (i in rowSongs.size until 3) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    GridViewMode.GRID_4 -> {
                        items(
                            items = activeGridRows,
                            key = { it.first().id },
                            contentType = { "home_grid_4" }
                        ) { rowSongs ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowSongs.forEach { song ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        SquareAlbumOverlayCard(
                                            song = song,
                                            manager = manager,
                                            isDark = isDark,
                                            isSelected = song.id in selectedSongIds,
                                            isSelectionMode = isSelectionMode,
                                            onPlay = {
                                                if (isSelectionMode) onToggleSongSelection(song)
                                                else onSongClick(song, sortedSongs)
                                            },
                                            onLongClick = { onSongLongClick(song) },
                                            onMenuClick = { onSongMenuClick(song) }
                                        )
                                    }
                                }
                                for (i in rowSongs.size until 4) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    GridViewMode.HERO_GRID -> {
                        items(
                            items = activeGridRows,
                            key = { it.first().id },
                            contentType = { "home_grid_hero" }
                        ) { rowSongs ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowSongs.forEach { song ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        HeroAlbumCard(
                                            song = song,
                                            manager = manager,
                                            isDark = isDark,
                                            isSelected = song.id in selectedSongIds,
                                            isSelectionMode = isSelectionMode,
                                            onPlay = {
                                                if (isSelectionMode) onToggleSongSelection(song)
                                                else onSongClick(song, sortedSongs)
                                            },
                                            onLongClick = { onSongLongClick(song) },
                                            onMenuClick = { onSongMenuClick(song) }
                                        )
                                    }
                                }
                                if (rowSongs.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (!showSkeleton && sortedSongs.size >= 12) {
            val fastScrollRowCount = if (homeMode == GridViewMode.LIST) sortedSongs.size else activeGridRows.size
            MelovishFastScroller(
                listState = listState,
                itemCount = fastScrollRowCount,
                headerItemCount = 3,
                minItemsToShow = 1,
                topPadding = 8.dp,
                bottomPadding = 148.dp,
                manager = manager,
                labelForIndex = { rowIdx ->
                    val song = if (homeMode == GridViewMode.LIST) sortedSongs[rowIdx] else activeGridRows[rowIdx].first()
                    songFastScrollLabel(song, manager.currentSortOrder)
                }
            )
        }

        // Option 1: 56dp Floating Play Button (layout-phase offset -> zero HomeScreen recompositions)
        AnimatedVisibility(
            visible = manager.currentSong == null && !showSkeleton && sortedSongs.isNotEmpty() && !isSelectionMode,
            enter = scaleIn(initialScale = 0.7f, animationSpec = MelovishMotion.snappySpring()) + fadeIn(tween(150)),
            exit = scaleOut(targetScale = 0.7f) + fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(bottom = 12.dp, end = 10.dp)
                .offset {
                    val p = navMorphProgressProvider().coerceIn(0f, 1f)
                    IntOffset(
                        x = (-fabInsetEndPx * (1f - p)).roundToInt(),
                        y = (-fabLiftPx * (1f - p)).roundToInt()
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .pressScale(scaleDown = 0.90f)
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        spotColor = manager.accentColor
                    )
                    .clip(CircleShape)
                    .background(manager.accentColor)
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .combinedClickable(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            onResumeClick()
                        },
                        onLongClick = {
                            manager.triggerHapticFeedback(true)
                            onResumeLongClick()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Spacer(
                    modifier = Modifier
                        .size(23.dp)
                        .offset(x = 1.5.dp)
                        .drawWithCache {
                            val path = Path().apply {
                                moveTo(size.width * 0.18f, size.height * 0.12f)
                                lineTo(size.width * 0.88f, size.height * 0.50f)
                                lineTo(size.width * 0.18f, size.height * 0.88f)
                                close()
                            }
                            onDrawBehind {
                                drawPath(path, color = Color.White)
                            }
                        }
                )
            }
        }
    }
}

// =========================================================================
// 📌 LIBRARY SCREEN (Slide-Only Fast Scroller Active Whenever Scrollable)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun LibraryScreen(
    manager: MusicManager,
    listState: LazyListState,
    gridState: LazyGridState,
    onFolderClick: (String) -> Unit,
    onFolderLongClick: (String) -> Unit,
    onOpenGridSizeDialog: () -> Unit = {}
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    var showFolderSortMenu by remember { mutableStateOf(false) }

    val folderState = remember(manager.libraryVersion, manager.currentFolderSortOrder) {
        LibraryFoldersCache.get(manager.libraryVersion, manager.currentFolderSortOrder, manager.allSongs)
    }
    val sortedFolders = folderState.first
    val folderMap = folderState.second

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Folders & Storage", color = textColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    manager.cycleNextLibraryFoldersViewMode()
                                },
                                onLongClick = {
                                    manager.triggerHapticFeedback(true)
                                    onOpenGridSizeDialog()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.libraryFoldersViewMode, tint = accent, modifier = Modifier.size(16.dp))
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    showFolderSortMenu = true
                                }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accent, modifier = Modifier.size(18.dp))
                        }

                        GlassmorphicDropdownMenu(
                            expanded = showFolderSortMenu,
                            onDismissRequest = { showFolderSortMenu = false },
                            manager = manager
                        ) {
                            listOf(
                                Pair("A to Z", FolderSortOrder.A_TO_Z),
                                Pair("Z to A", FolderSortOrder.Z_TO_A),
                                Pair("Latest Added", FolderSortOrder.LATEST),
                                Pair("Oldest Added", FolderSortOrder.OLDEST),
                                Pair("Most Played", FolderSortOrder.MOST_PLAYED),
                                Pair("Largest Size", FolderSortOrder.LARGEST_SIZE),
                                Pair("Most Songs", FolderSortOrder.MOST_SONGS)
                            ).forEach { (label, order) ->
                                GlassDropdownMenuItem(
                                    text = label,
                                    isSelected = manager.currentFolderSortOrder == order,
                                    manager = manager,
                                    onClick = {
                                        manager.setPersistentFolderSort(order)
                                        showFolderSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (sortedFolders.isEmpty() && !manager.isScanningStorage && !manager.isInitialLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(text = "📁", fontSize = 42.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No Audio Folders Found",
                            color = textColor,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No folders containing audio tracks were detected.",
                            color = Color(0xFF64748B),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                AnimatedContent(
                    targetState = manager.libraryFoldersViewMode,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "libraryFoldersViewMorph"
                ) { mode ->
                    when (mode) {
                        GridViewMode.LIST -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = sortedFolders,
                                    key = { it },
                                    contentType = { "folder_list_row" }
                                ) { folderName ->
                                    val songs = folderMap[folderName] ?: emptyList()
                                    val totalSize = remember(songs) { songs.sumOf { it.size } }
                                    val fColor = manager.getFolderColor(folderName)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MainCardShape18)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, MainCardShape18)
                                            .combinedClickable(
                                                onClick = {
                                                    manager.triggerHapticFeedback(false)
                                                    onFolderClick(folderName)
                                                },
                                                onLongClick = {
                                                    manager.triggerHapticFeedback(true)
                                                    onFolderLongClick(folderName)
                                                }
                                            )
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(42.dp))
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(folderName, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                            Text("${formatFileSize(totalSize)} • ${songs.size} songs", color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                        Text("›", color = fColor, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        GridViewMode.GRID_2 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedFolders,
                                    key = { it },
                                    contentType = { "folder_grid_card_2" }
                                ) { folderName ->
                                    val songs = folderMap[folderName] ?: emptyList()
                                    val totalSize = remember(songs) { songs.sumOf { it.size } }
                                    val fColor = manager.getFolderColor(folderName)

                                    LibraryFolderSquareCard(
                                        folderName = folderName,
                                        totalSize = totalSize,
                                        songCount = songs.size,
                                        folderColor = fColor,
                                        isDark = isDark,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        isHero = false,
                                        gridColumns = 2,
                                        onClick = { onFolderClick(folderName) },
                                        onLongClick = { onFolderLongClick(folderName) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_3 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedFolders,
                                    key = { it },
                                    contentType = { "folder_grid_card_3" }
                                ) { folderName ->
                                    val songs = folderMap[folderName] ?: emptyList()
                                    val totalSize = remember(songs) { songs.sumOf { it.size } }
                                    val fColor = manager.getFolderColor(folderName)

                                    LibraryFolderSquareCard(
                                        folderName = folderName,
                                        totalSize = totalSize,
                                        songCount = songs.size,
                                        folderColor = fColor,
                                        isDark = isDark,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        isHero = false,
                                        gridColumns = 3,
                                        onClick = { onFolderClick(folderName) },
                                        onLongClick = { onFolderLongClick(folderName) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_4 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedFolders,
                                    key = { it },
                                    contentType = { "folder_grid_card_4" }
                                ) { folderName ->
                                    val songs = folderMap[folderName] ?: emptyList()
                                    val totalSize = remember(songs) { songs.sumOf { it.size } }
                                    val fColor = manager.getFolderColor(folderName)

                                    LibraryFolderSquareCard(
                                        folderName = folderName,
                                        totalSize = totalSize,
                                        songCount = songs.size,
                                        folderColor = fColor,
                                        isDark = isDark,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        isHero = false,
                                        gridColumns = 4,
                                        onClick = { onFolderClick(folderName) },
                                        onLongClick = { onFolderLongClick(folderName) }
                                    )
                                }
                            }
                        }
                        GridViewMode.HERO_GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 150.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = sortedFolders,
                                    key = { it },
                                    contentType = { "folder_grid_hero" }
                                ) { folderName ->
                                    val songs = folderMap[folderName] ?: emptyList()
                                    val totalSize = remember(songs) { songs.sumOf { it.size } }
                                    val fColor = manager.getFolderColor(folderName)

                                    LibraryFolderSquareCard(
                                        folderName = folderName,
                                        totalSize = totalSize,
                                        songCount = songs.size,
                                        folderColor = fColor,
                                        isDark = isDark,
                                        cardBg = cardBg,
                                        glassBorderBrush = glassBorderBrush,
                                        isHero = true,
                                        gridColumns = 2,
                                        onClick = { onFolderClick(folderName) },
                                        onLongClick = { onFolderLongClick(folderName) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sortedFolders.isNotEmpty()) {
            if (manager.libraryFoldersViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = sortedFolders.size,
                    manager = manager,
                    minItemsToShow = 6,
                    topPadding = 56.dp,
                    bottomPadding = 148.dp,
                    labelForIndex = { idx ->
                        val fName = sortedFolders[idx]
                        folderFastScrollLabel(fName, folderMap[fName] ?: emptyList(), manager.currentFolderSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = sortedFolders.size,
                    manager = manager,
                    minItemsToShow = 6,
                    topPadding = 56.dp,
                    bottomPadding = 148.dp,
                    labelForIndex = { idx ->
                        val fName = sortedFolders[idx]
                        folderFastScrollLabel(fName, folderMap[fName] ?: emptyList(), manager.currentFolderSortOrder)
                    }
                )
            }
        }
    }
}
// --- END OF PART 1 (Append Part 2 directly below this line) ---
// =========================================================================
// 📌 PLAYLIST DETAIL SCREEN (O(P) Lookup + In-Screen Search + View Morph)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit,
    onSongMenuClick: (Song) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit,
    onFolderClick: (String) -> Unit,
    listState: LazyListState,
    gridState: LazyGridState,
    onOpenGridSizeDialog: () -> Unit = {},
    onOpenAddSongsDialog: () -> Unit = {},
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val isSelectionMode = selectedSongIds.isNotEmpty()
    var showSortMenu by remember { mutableStateOf(false) }
    var isSearchFieldVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(enabled = !isSelectionMode && isSearchFieldVisible) {
        isSearchFieldVisible = false
        searchQuery = ""
    }

    val innerSort = manager.playlistInnerSortOrder
    val sortedSongs: ImmutableList<Song> = remember(playlist.songIds, manager.libraryVersion, innerSort) {
        val matched = playlist.songIds.mapNotNull { manager.getSongById(it) }
        when (innerSort) {
            SongSortOrder.A_TO_Z -> matched.sortedBy { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.Z_TO_A -> matched.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.DURATION -> matched.sortedByDescending { it.duration }
            SongSortOrder.FILE_SIZE -> matched.sortedByDescending { it.size }
            SongSortOrder.NEWEST -> matched.sortedByDescending { it.id }
            SongSortOrder.OLDEST -> matched.sortedBy { it.id }
            SongSortOrder.ARTIST -> matched.sortedBy { it.artist.lowercase(Locale.getDefault()) }
            SongSortOrder.MOST_PLAYED -> matched.sortedWith(
                compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
            )
        }.toImmutableList()
    }

    val filteredSearchSongs: ImmutableList<Song> by produceState(
        initialValue = sortedSongs,
        sortedSongs,
        searchQuery
    ) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            value = sortedSongs
        } else {
            delay(60L)
            val snap = sortedSongs
            value = withContext(Dispatchers.Default) {
                snap.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }.toImmutableList()
            }
        }
    }

    val isActivelyFiltering = searchQuery.isNotBlank()
    val displayedSongs: ImmutableList<Song> = if (!isActivelyFiltering) sortedSongs else filteredSearchSongs

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    GlassBackButton(isDark = isDark, onClick = onBack)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(playlist.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (isActivelyFiltering) {
                                "${displayedSongs.size} of ${sortedSongs.size} tracks"
                            } else {
                                "${sortedSongs.size} tracks"
                            },
                            fontSize = 12.sp,
                            color = if (isActivelyFiltering) accent else Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                isSearchFieldVisible = !isSearchFieldVisible
                                if (!isSearchFieldVisible) searchQuery = ""
                            }
                            .clip(CircleShape)
                            .background(if (isSearchFieldVisible || searchQuery.isNotEmpty()) accent.copy(alpha = 0.22f) else cardBg)
                            .border(
                                1.2.dp,
                                if (isSearchFieldVisible || searchQuery.isNotEmpty()) accentBorderBrush else glassBorderBrush,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔍", fontSize = 14.sp)
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                onOpenAddSongsDialog()
                            }
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AddTrackActionVector(tint = accent, modifier = Modifier.size(17.dp))
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    manager.cycleNextPlaylistInnerViewMode()
                                },
                                onLongClick = {
                                    manager.triggerHapticFeedback(true)
                                    onOpenGridSizeDialog()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.playlistInnerViewMode, tint = accent, modifier = Modifier.size(15.dp))
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    showSortMenu = true
                                }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accent, modifier = Modifier.size(17.dp))
                        }

                        GlassmorphicDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            manager = manager
                        ) {
                            listOf(
                                Pair("A to Z", SongSortOrder.A_TO_Z),
                                Pair("Z to A", SongSortOrder.Z_TO_A),
                                Pair("Duration", SongSortOrder.DURATION),
                                Pair("File Size", SongSortOrder.FILE_SIZE),
                                Pair("Newest First", SongSortOrder.NEWEST),
                                Pair("Most Played", SongSortOrder.MOST_PLAYED)
                            ).forEach { (label, order) ->
                                GlassDropdownMenuItem(
                                    text = label,
                                    isSelected = manager.playlistInnerSortOrder == order,
                                    manager = manager,
                                    onClick = {
                                        manager.setPersistentPlaylistInnerSort(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                if (isActivelyFiltering) {
                                    if (displayedSongs.isNotEmpty()) {
                                        manager.triggerHapticFeedback(true)
                                        manager.playShuffled(displayedSongs, playlist.name)
                                    }
                                } else {
                                    manager.triggerHapticFeedback(true)
                                    manager.shufflePlaylist(playlist)
                                }
                            }
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        ShuffleActionVector(tint = accent, modifier = Modifier.size(19.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchFieldVisible,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(130))
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search in ${playlist.name}...", color = Color(0xFF64748B), fontSize = 13.5.sp) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    shape = MainCardShape16,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accent
                    ),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = Color(0xFF64748B),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        searchQuery = ""
                                    }
                                    .padding(8.dp)
                            )
                        }
                    },
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayedSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isActivelyFiltering) {
                            "No tracks match \"${searchQuery.trim()}\"."
                        } else {
                            "Playlist is empty. Tap '+' to search and add tracks."
                        },
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AnimatedContent(
                    targetState = manager.playlistInnerViewMode,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "playlistDetailViewMorph"
                ) { viewMode ->
                    when (viewMode) {
                        GridViewMode.LIST -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = 120.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "playlist_song_row" }
                                ) { song ->
                                    UniversalSongRow(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_2 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "playlist_song_card_2" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_3 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "playlist_song_card_3" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_4 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "playlist_song_card_4" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.HERO_GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "playlist_song_card_hero" }
                                ) { song ->
                                    HeroAlbumCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (displayedSongs.isNotEmpty()) {
            if (manager.playlistInnerViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], manager.playlistInnerSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], manager.playlistInnerSortOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 FOLDER SONGS SCREEN (Synchronous Sort + In-Screen Search + View Morph)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun FolderSongsScreen(
    folderName: String,
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit,
    onSongMenuClick: (Song) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit,
    listState: LazyListState,
    gridState: LazyGridState,
    onOpenGridSizeDialog: () -> Unit = {},
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val isSelectionMode = selectedSongIds.isNotEmpty()
    var showSortMenu by remember { mutableStateOf(false) }
    var isSearchFieldVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(enabled = !isSelectionMode && isSearchFieldVisible) {
        isSearchFieldVisible = false
        searchQuery = ""
    }

    val innerSort = manager.folderInnerSortOrder
    val sortedSongs: ImmutableList<Song> = remember(folderName, manager.libraryVersion, innerSort) {
        val matched = manager.allSongs.filter { it.folderName == folderName }
        when (innerSort) {
            SongSortOrder.A_TO_Z -> matched.sortedBy { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.Z_TO_A -> matched.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
            SongSortOrder.DURATION -> matched.sortedByDescending { it.duration }
            SongSortOrder.FILE_SIZE -> matched.sortedByDescending { it.size }
            SongSortOrder.NEWEST -> matched.sortedByDescending { it.id }
            SongSortOrder.OLDEST -> matched.sortedBy { it.id }
            SongSortOrder.ARTIST -> matched.sortedBy { it.artist.lowercase(Locale.getDefault()) }
            SongSortOrder.MOST_PLAYED -> matched.sortedWith(
                compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
            )
        }.toImmutableList()
    }

    val filteredSearchSongs: ImmutableList<Song> by produceState(
        initialValue = sortedSongs,
        sortedSongs,
        searchQuery
    ) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            value = sortedSongs
        } else {
            delay(60L)
            val snap = sortedSongs
            value = withContext(Dispatchers.Default) {
                snap.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }.toImmutableList()
            }
        }
    }

    val isActivelyFiltering = searchQuery.isNotBlank()
    val displayedSongs: ImmutableList<Song> = if (!isActivelyFiltering) sortedSongs else filteredSearchSongs

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    GlassBackButton(isDark = isDark, onClick = onBack)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(folderName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (isActivelyFiltering) {
                                "${displayedSongs.size} of ${sortedSongs.size} tracks"
                            } else {
                                "${sortedSongs.size} tracks"
                            },
                            fontSize = 12.sp,
                            color = if (isActivelyFiltering) accent else Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                isSearchFieldVisible = !isSearchFieldVisible
                                if (!isSearchFieldVisible) searchQuery = ""
                            }
                            .clip(CircleShape)
                            .background(if (isSearchFieldVisible || searchQuery.isNotEmpty()) accent.copy(alpha = 0.22f) else cardBg)
                            .border(
                                1.2.dp,
                                if (isSearchFieldVisible || searchQuery.isNotEmpty()) accentBorderBrush else glassBorderBrush,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔍", fontSize = 15.sp)
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    manager.cycleNextFolderInnerViewMode()
                                },
                                onLongClick = {
                                    manager.triggerHapticFeedback(true)
                                    onOpenGridSizeDialog()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = manager.folderInnerViewMode, tint = accent, modifier = Modifier.size(16.dp))
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    showSortMenu = true
                                }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accent, modifier = Modifier.size(18.dp))
                        }

                        GlassmorphicDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            manager = manager
                        ) {
                            listOf(
                                Pair("A to Z", SongSortOrder.A_TO_Z),
                                Pair("Z to A", SongSortOrder.Z_TO_A),
                                Pair("Duration", SongSortOrder.DURATION),
                                Pair("File Size", SongSortOrder.FILE_SIZE),
                                Pair("Newest First", SongSortOrder.NEWEST),
                                Pair("Most Played", SongSortOrder.MOST_PLAYED)
                            ).forEach { (label, order) ->
                                GlassDropdownMenuItem(
                                    text = label,
                                    isSelected = manager.folderInnerSortOrder == order,
                                    manager = manager,
                                    onClick = {
                                        manager.setPersistentFolderInnerSort(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .bounceClick {
                                if (displayedSongs.isNotEmpty()) {
                                    manager.triggerHapticFeedback(true)
                                    manager.playShuffled(displayedSongs, folderName)
                                }
                            }
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        ShuffleActionVector(tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchFieldVisible,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(130))
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search in $folderName...", color = Color(0xFF64748B), fontSize = 13.5.sp) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    shape = MainCardShape16,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accent
                    ),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = Color(0xFF64748B),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        searchQuery = ""
                                    }
                                    .padding(8.dp)
                            )
                        }
                    },
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayedSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isActivelyFiltering) {
                            "No tracks match \"${searchQuery.trim()}\"."
                        } else {
                            "Folder is empty."
                        },
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AnimatedContent(
                    targetState = manager.folderInnerViewMode,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "folderSongsViewMorph"
                ) { viewMode ->
                    when (viewMode) {
                        GridViewMode.LIST -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = 120.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "folder_inner_row" }
                                ) { song ->
                                    UniversalSongRow(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_2 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "folder_inner_card_2" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_3 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "folder_inner_card_3" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_4 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "folder_inner_card_4" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.HERO_GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "folder_inner_card_hero" }
                                ) { song ->
                                    HeroAlbumCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (displayedSongs.isNotEmpty()) {
            if (manager.folderInnerViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], manager.folderInnerSortOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], manager.folderInnerSortOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 MANAGE PLAYLISTS DIALOG (Tap-Origin Sheet + 120Hz Drag + Swipe Actions)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ManagePlaylistsDialog(
    manager: MusicManager,
    isDark: Boolean,
    onAddNew: () -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val itemHeightPx = with(density) { 68.dp.toPx() }
    val edgeZonePx = with(density) { 84.dp.toPx() }
    val extraReachPx = with(density) { 180.dp.toPx() }
    val minScrollSpeedPxPerSec = with(density) { 150.dp.toPx() }
    val maxScrollSpeedPxPerSec = with(density) { 2100.dp.toPx() }
    val swipeThresholdPx = with(density) { 82.dp.toPx() }
    val maxSwipePx = with(density) { 126.dp.toPx() }

    val tempList = remember { mutableStateListOf<Playlist>() }
    var draggingPlaylistId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(manager.customPlaylists.size) {
        if (draggingPlaylistId != null) return@LaunchedEffect
        tempList.clear()
        tempList.addAll(manager.customPlaylists)
    }

    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var fingerYInList by remember { mutableFloatStateOf(0f) }
    var grabOffsetY by remember { mutableFloatStateOf(itemHeightPx / 2f) }

    var undoRemovedPlaylist by remember { mutableStateOf<Pair<Int, Playlist>?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(undoRemovedPlaylist) {
        if (undoRemovedPlaylist != null) {
            delay(4000L)
            undoRemovedPlaylist = null
        }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(2200L)
            statusBanner = null
        }
    }

    val dialogScrollInterceptor = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                return if (draggingPlaylistId != null) available else Offset.Zero
            }
        }
    }

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    LaunchedEffect(draggingPlaylistId) {
        if (draggingPlaylistId != null) {
            var currentVelocity = 0f
            var lastFrameTimeNanos = 0L
            val totalRampPx = (edgeZonePx + extraReachPx).coerceAtLeast(1f)

            while (isActive && draggingPlaylistId != null) {
                val dt = withFrameNanos { currentFrameTimeNanos ->
                    if (lastFrameTimeNanos == 0L) {
                        lastFrameTimeNanos = currentFrameTimeNanos
                        0f
                    } else {
                        val delta = ((currentFrameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        lastFrameTimeNanos = currentFrameTimeNanos
                        delta
                    }
                }
                if (dt <= 0f) continue

                if (containerHeightPx > 0f) {
                    val y = fingerYInList
                    val bottomEdgeStart = (containerHeightPx - edgeZonePx).coerceAtLeast(edgeZonePx)

                    val targetVelocity = when {
                        y < edgeZonePx && listState.canScrollBackward -> {
                            val penetration = (edgeZonePx - y).coerceAtLeast(0f)
                            val t = (penetration / totalRampPx).coerceIn(0f, 1f)
                            -(minScrollSpeedPxPerSec + (maxScrollSpeedPxPerSec - minScrollSpeedPxPerSec) * t.pow(1.75f))
                        }
                        y > bottomEdgeStart && listState.canScrollForward -> {
                            val penetration = (y - bottomEdgeStart).coerceAtLeast(0f)
                            val t = (penetration / totalRampPx).coerceIn(0f, 1f)
                            +(minScrollSpeedPxPerSec + (maxScrollSpeedPxPerSec - minScrollSpeedPxPerSec) * t.pow(1.75f))
                        }
                        else -> 0f
                    }

                    val responsiveness = if (targetVelocity == 0f) 18f else 12f
                    val alpha = 1f - exp(-responsiveness * dt)
                    currentVelocity += (targetVelocity - currentVelocity) * alpha
                    if (targetVelocity == 0f && abs(currentVelocity) < 8f) {
                        currentVelocity = 0f
                    }

                    if (abs(currentVelocity) > 0.5f) {
                        listState.dispatchRawDelta(currentVelocity * dt)
                    }
                }

                val currentId = draggingPlaylistId ?: break
                val visibleItems = listState.layoutInfo.visibleItemsInfo
                val fromIndex = tempList.indexOfFirst { it.id == currentId }
                if (fromIndex != -1 && visibleItems.isNotEmpty()) {
                    val clampedY = fingerYInList.coerceIn(0f, containerHeightPx.coerceAtLeast(1f))
                    val hovered = visibleItems.minByOrNull { item ->
                        abs(clampedY - (item.offset + (item.size / 2f)))
                    }
                    if (hovered != null && hovered.index != fromIndex) {
                        val toIndex = hovered.index.coerceIn(0, tempList.size - 1)
                        val shouldSwap = if (toIndex < fromIndex) {
                            clampedY < hovered.offset + (hovered.size * 0.65f)
                        } else {
                            clampedY > hovered.offset + (hovered.size * 0.35f)
                        }
                        if (shouldSwap) {
                            val firstIdx = listState.firstVisibleItemIndex
                            val firstOff = listState.firstVisibleItemScrollOffset
                            manager.triggerHapticFeedback(false)
                            val moved = tempList.removeAt(fromIndex)
                            tempList.add(toIndex, moved)
                            if (fromIndex == firstIdx || toIndex == firstIdx) {
                                listState.scrollToItem(firstIdx, firstOff)
                            }
                        }
                    }
                }
            }
        }
    }

    AnimatedSheetContainer(
        manager = manager,
        dragToDismissEnabled = draggingPlaylistId == null,
        onDismiss = {
            if (draggingPlaylistId == null) onDismiss()
        }
    ) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.80f)
                .imePadding()
                .navigationBarsPadding()
                .nestedScroll(dialogScrollInterceptor)
                .clip(MainSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(22.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Manage Playlists", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("Swipe → pin to top • Swipe ← remove • Hold ≡ to drag", color = Color(0xFF64748B), fontSize = 11.5.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onDismiss()
                            onAddNew()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = MainThumbShape10,
                        modifier = Modifier.pressScale()
                    ) {
                        Text("+ New", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { containerHeightPx = it.height.toFloat() }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val handleZoneWidthPx = 68.dp.toPx()
                                    if (startOffset.x < size.width - handleZoneWidthPx) return@detectDragGesturesAfterLongPress

                                    val touchedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        startOffset.y >= item.offset && startOffset.y <= (item.offset + item.size)
                                    }
                                    if (touchedItem != null && touchedItem.index in tempList.indices) {
                                        manager.triggerHapticFeedback(true)
                                        val pl = tempList[touchedItem.index]
                                        fingerYInList = startOffset.y
                                        grabOffsetY = (startOffset.y - touchedItem.offset).coerceIn(0f, touchedItem.size.toFloat())
                                        draggingPlaylistId = pl.id
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    if (draggingPlaylistId != null) {
                                        change.consume()
                                        fingerYInList += dragAmount.y
                                    }
                                },
                                onDragEnd = {
                                    if (draggingPlaylistId != null) {
                                        manager.triggerHapticFeedback(true)
                                        manager.reorderCustomPlaylists(tempList)
                                    }
                                    draggingPlaylistId = null
                                },
                                onDragCancel = {
                                    if (draggingPlaylistId != null) {
                                        manager.reorderCustomPlaylists(tempList)
                                    }
                                    draggingPlaylistId = null
                                }
                            )
                        }
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 52.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(
                            items = tempList,
                            key = { _, pl -> pl.id }
                        ) { _, pl ->
                            val isBeingDragged = draggingPlaylistId == pl.id
                            val swipeOffsetX = remember(pl.id) { Animatable(0f) }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.90f))
                                    .clip(MainCardShape14)
                            ) {
                                if (abs(swipeOffsetX.value) > 4f) {
                                    val isRight = swipeOffsetX.value > 0f
                                    val armed = abs(swipeOffsetX.value) >= swipeThresholdPx
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .background(
                                                if (isRight) accent.copy(alpha = if (armed) 0.90f else 0.45f)
                                                else Color(0xFFEF4444).copy(alpha = if (armed) 0.90f else 0.48f)
                                            )
                                            .padding(horizontal = 18.dp),
                                        contentAlignment = if (isRight) Alignment.CenterStart else Alignment.CenterEnd
                                    ) {
                                        Text(
                                            text = if (isRight) "📌 Pin to Top" else "🗑 Remove",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            translationX = swipeOffsetX.value
                                            alpha = if (isBeingDragged) 0.20f else 1f
                                        }
                                        .pointerInput(pl.id, draggingPlaylistId != null) {
                                            if (draggingPlaylistId != null) return@pointerInput
                                            val touchSlop = viewConfiguration.touchSlop
                                            val handleGuardPx = 68.dp.toPx()
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                if (down.position.x > size.width - handleGuardPx) return@awaitEachGesture

                                                var totalDx = 0f
                                                var totalDy = 0f
                                                var isSwipingH = false
                                                var triggeredHaptic = false

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) {
                                                        if (isSwipingH) {
                                                            val finalX = swipeOffsetX.value
                                                            if (finalX >= swipeThresholdPx) {
                                                                val idx = tempList.indexOfFirst { it.id == pl.id }
                                                                if (idx > 0) {
                                                                    manager.triggerHapticFeedback(true)
                                                                    val moved = tempList.removeAt(idx)
                                                                    tempList.add(0, moved)
                                                                    manager.reorderCustomPlaylists(tempList)
                                                                    statusBanner = "📌 Pinned \"${pl.name}\" to top"
                                                                    scope.launch { listState.animateScrollToItem(0) }
                                                                } else {
                                                                    statusBanner = "\"${pl.name}\" is already at top"
                                                                }
                                                                scope.launch { swipeOffsetX.animateTo(0f, spring(stiffness = 650f, dampingRatio = 0.85f)) }
                                                            } else if (finalX <= -swipeThresholdPx) {
                                                                val idx = tempList.indexOfFirst { it.id == pl.id }
                                                                if (idx != -1) {
                                                                    manager.triggerHapticFeedback(true)
                                                                    val removed = tempList.removeAt(idx)
                                                                    manager.removePlaylist(removed)
                                                                    undoRemovedPlaylist = idx to removed
                                                                }
                                                                scope.launch { swipeOffsetX.snapTo(0f) }
                                                            } else {
                                                                scope.launch { swipeOffsetX.animateTo(0f, spring(stiffness = 650f, dampingRatio = 0.85f)) }
                                                            }
                                                        }
                                                        break
                                                    }

                                                    val delta = change.position - change.previousPosition
                                                    if (!isSwipingH) {
                                                        totalDx += delta.x
                                                        totalDy += delta.y
                                                        if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) break
                                                        if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.25f) {
                                                            isSwipingH = true
                                                            change.consume()
                                                        }
                                                    } else {
                                                        change.consume()
                                                        val nextX = (swipeOffsetX.value + delta.x).coerceIn(-maxSwipePx, maxSwipePx)
                                                        if (!triggeredHaptic && abs(nextX) >= swipeThresholdPx) {
                                                            triggeredHaptic = true
                                                            manager.triggerHapticFeedback(false)
                                                        } else if (triggeredHaptic && abs(nextX) < swipeThresholdPx * 0.8f) {
                                                            triggeredHaptic = false
                                                        }
                                                        scope.launch { swipeOffsetX.snapTo(nextX) }
                                                    }
                                                }
                                            }
                                        }
                                        .clip(MainCardShape14)
                                        .background(if (isBeingDragged) accent.copy(alpha = 0.12f) else cardBg)
                                        .border(
                                            width = if (isBeingDragged) 1.5.dp else 1.2.dp,
                                            brush = if (isBeingDragged) accentBorderBrush else glassBorderBrush,
                                            shape = MainCardShape14
                                        )
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        GlassmorphicFolderIcon(folderColor = Color(pl.iconColorHex), modifier = Modifier.size(34.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(pl.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pl.songIds.size} songs", color = Color(0xFF64748B), fontSize = 11.sp)
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .bounceClick {
                                                    if (draggingPlaylistId == null) {
                                                        val idx = tempList.indexOfFirst { it.id == pl.id }
                                                        if (idx != -1) {
                                                            manager.triggerHapticFeedback(true)
                                                            val removed = tempList.removeAt(idx)
                                                            manager.removePlaylist(removed)
                                                            undoRemovedPlaylist = idx to removed
                                                        }
                                                    }
                                                }
                                                .clip(CircleShape)
                                                .background(Color(0x1AEF4444)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🗑", fontSize = 14.sp)
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Box(
                                            modifier = Modifier.size(42.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            ReorderDragHandle(
                                                tint = Color(0xFF64748B),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (draggingPlaylistId != null) {
                        val draggedPl = tempList.find { it.id == draggingPlaylistId }
                        if (draggedPl != null) {
                            val floatingTop = (fingerYInList - grabOffsetY).coerceIn(
                                -16f,
                                (containerHeightPx - itemHeightPx + 16f).coerceAtLeast(0f)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset { IntOffset(0, floatingTop.roundToInt()) }
                                    .zIndex(100f)
                                    .graphicsLayer {
                                        scaleX = 1.04f
                                        scaleY = 1.04f
                                    }
                                    .shadow(24.dp, MainCardShape14, spotColor = accent)
                                    .clip(MainCardShape14)
                                    .background(accent.copy(alpha = 0.28f))
                                    .background(dialogSurface)
                                    .border(1.5.dp, accent, MainCardShape14)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    GlassmorphicFolderIcon(folderColor = Color(draggedPl.iconColorHex), modifier = Modifier.size(34.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(draggedPl.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${draggedPl.songIds.size} songs", color = Color(0xFF64748B), fontSize = 11.sp)
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x1AEF4444)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("🗑", fontSize = 14.sp)
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Box(
                                        modifier = Modifier.size(42.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        ReorderDragHandle(
                                            tint = accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ManagePlaylistsStatusPills(
                        isDark = isDark,
                        accent = accent,
                        glassBorderBrush = glassBorderBrush,
                        undoRemovedPlaylist = undoRemovedPlaylist,
                        statusBanner = statusBanner,
                        onUndoRemove = { origIdx, removedPl ->
                            manager.triggerHapticFeedback(true)
                            val safeIdx = origIdx.coerceIn(0, tempList.size)
                            tempList.add(safeIdx, removedPl)
                            manager.reorderCustomPlaylists(tempList)
                            undoRemovedPlaylist = null
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .zIndex(60f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        manager.reorderCustomPlaylists(tempList)
                        dismissSheet()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = MainChipShape12
                ) {
                    Text("Done", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ManagePlaylistsStatusPills(
    isDark: Boolean,
    accent: Color,
    glassBorderBrush: Brush,
    undoRemovedPlaylist: Pair<Int, Playlist>?,
    statusBanner: String?,
    onUndoRemove: (Int, Playlist) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = undoRemovedPlaylist != null,
            enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it })
        ) {
            undoRemovedPlaylist?.let { (origIdx, removedPl) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(12.dp, MainCardShape14)
                        .clip(MainCardShape14)
                        .background(if (isDark) Color(0xEE0F172A) else Color(0xEE1E293B))
                        .border(1.2.dp, glassBorderBrush, MainCardShape14)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Removed \"${removedPl.name}\"",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "UNDO",
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .bounceClick { onUndoRemove(origIdx, removedPl) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = statusBanner != null && undoRemovedPlaylist == null,
            enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it })
        ) {
            Box(
                modifier = Modifier
                    .shadow(10.dp, MainCardShape14)
                    .clip(MainCardShape14)
                    .background(if (isDark) Color(0xEE0F172A) else Color(0xEE1E293B))
                    .border(1.2.dp, accent.copy(alpha = 0.6f), MainCardShape14)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = statusBanner ?: "",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// =========================================================================
// 📌 CREATE PLAYLIST DIALOG (Tap-Origin Sheet + Grouped Folders + Multi-Select)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun CreatePlaylistDialog(manager: MusicManager, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var folderQuery by remember { mutableStateOf("") }
    val selectedFolders = remember { mutableStateListOf<String>() }

    val folderCountsByName: Map<String, Int> by produceState(
        initialValue = emptyMap(),
        manager.libraryVersion
    ) {
        val snapshot = manager.allSongs.toList()
        value = withContext(Dispatchers.Default) {
            val map = HashMap<String, Int>()
            for (s in snapshot) {
                map[s.folderName] = (map[s.folderName] ?: 0) + 1
            }
            map
        }
    }

    val alreadyPinnedFolders = remember(manager.customPlaylists.size) {
        manager.customPlaylists
            .mapNotNull { it.folderName?.lowercase(Locale.getDefault()) }
            .toHashSet()
    }

    val groupedFolders = remember(folderCountsByName, folderQuery, alreadyPinnedFolders) {
        val q = folderQuery.trim()
        val allSorted = folderCountsByName.keys
            .filter { q.isEmpty() || it.contains(q, ignoreCase = true) }
            .sortedBy { it.lowercase(Locale.getDefault()) }
        val unpinned = allSorted.filter { it.lowercase(Locale.getDefault()) !in alreadyPinnedFolders }
        val pinned = allSorted.filter { it.lowercase(Locale.getDefault()) in alreadyPinnedFolders }
        unpinned to pinned
    }
    val unpinnedFolders = groupedFolders.first
    val pinnedFolders = groupedFolders.second
    val allUnpinnedSelected = unpinnedFolders.isNotEmpty() && unpinnedFolders.all { it in selectedFolders }

    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .imePadding()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(horizontal = 22.dp, vertical = 18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Text(
                    text = "Create or Add Folders",
                    color = textColor,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Custom Playlist Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MainCardShape14,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accent,
                        focusedLabelColor = accent,
                        unfocusedLabelColor = Color(0xFF64748B)
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pin Device Folders (${unpinnedFolders.size} available)",
                        color = textColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (unpinnedFolders.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(MainThumbShape10)
                                .background(if (allUnpinnedSelected) accent.copy(alpha = 0.18f) else cardBg)
                                .border(
                                    1.dp,
                                    if (allUnpinnedSelected) accentBorderBrush else glassBorderBrush,
                                    MainThumbShape10
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    if (allUnpinnedSelected) {
                                        selectedFolders.removeAll(unpinnedFolders.toSet())
                                    } else {
                                        unpinnedFolders.forEach { if (it !in selectedFolders) selectedFolders.add(it) }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (allUnpinnedSelected) "Deselect All" else "Select All",
                                color = if (allUnpinnedSelected) accent else textColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = folderQuery,
                    onValueChange = { folderQuery = it },
                    placeholder = { Text("Search folders...", color = Color(0xFF64748B), fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MainCardShape14,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accent
                    ),
                    trailingIcon = {
                        if (folderQuery.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = Color(0xFF64748B),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { folderQuery = "" }
                                    .padding(8.dp)
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (unpinnedFolders.isEmpty() && pinnedFolders.isEmpty()) {
                        item(key = "no_folders_found") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("No matching folders found.", color = Color(0xFF64748B), fontSize = 13.sp)
                            }
                        }
                    }

                    items(items = unpinnedFolders, key = { "unpinned_$it" }) { folder ->
                        val isSel = folder in selectedFolders
                        val fColor = manager.getFolderColor(folder)
                        val count = folderCountsByName[folder] ?: 0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MainCardShape14)
                                .background(if (isSel) accent.copy(alpha = 0.16f) else cardBg)
                                .border(
                                    width = if (isSel) 1.5.dp else 1.1.dp,
                                    brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                    shape = MainCardShape14
                                )
                                .combinedClickable(
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        if (isSel) selectedFolders.remove(folder) else selectedFolders.add(folder)
                                    },
                                    onLongClick = {
                                        manager.triggerHapticFeedback(true)
                                        if (isSel) selectedFolders.remove(folder) else selectedFolders.add(folder)
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(34.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(folder, color = if (isSel) accent else textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$count ${if (count == 1) "track" else "tracks"}", color = Color(0xFF64748B), fontSize = 11.5.sp)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) accent else Color.Transparent)
                                    .border(1.5.dp, if (isSel) accent else Color(0xFF64748B), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isSel,
                                    enter = scaleIn(initialScale = 0.4f, animationSpec = MelovishMotion.snappySpring()) + fadeIn(tween(100)),
                                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(80))
                                ) {
                                    Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    if (pinnedFolders.isNotEmpty()) {
                        item(key = "already_pinned_hdr") {
                            Text(
                                text = "Already Added (${pinnedFolders.size})",
                                color = Color(0xFF64748B),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }
                        items(items = pinnedFolders, key = { "pinned_$it" }) { folder ->
                            val fColor = manager.getFolderColor(folder)
                            val count = folderCountsByName[folder] ?: 0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = 0.50f }
                                    .clip(MainCardShape14)
                                    .background(cardBg)
                                    .border(1.dp, glassBorderBrush, MainCardShape14)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(32.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(folder, color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("$count tracks • Added", color = Color(0xFF64748B), fontSize = 11.sp)
                                    }
                                }
                                Text("✓ Added", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = dismissSheet,
                        modifier = Modifier.weight(0.42f).height(48.dp).pressScale(),
                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                        border = BorderStroke(1.2.dp, glassBorderBrush),
                        shape = MainChipShape12
                    ) {
                        Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                    }

                    val canSubmit = selectedFolders.isNotEmpty() || name.isNotBlank()
                    val ctaLabel = when {
                        selectedFolders.isNotEmpty() && name.isNotBlank() -> "Add (${selectedFolders.size}) + Create"
                        selectedFolders.isNotEmpty() -> "Add Selected (${selectedFolders.size})"
                        else -> "Create Playlist"
                    }

                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            val added = if (selectedFolders.isNotEmpty()) {
                                manager.pinFoldersAsPlaylists(selectedFolders.toList())
                            } else 0
                            if (name.isNotBlank()) {
                                manager.createPlaylist(name.trim())
                            }
                            if (added > 0) {
                                Toast.makeText(context, "Added $added folder(s) to Favourites!", Toast.LENGTH_SHORT).show()
                            }
                            dismissSheet()
                        },
                        enabled = canSubmit,
                        modifier = Modifier.weight(0.58f).height(48.dp).pressScale(enabled = canSubmit),
                        shape = MainChipShape12,
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Text(ctaLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

// Helpers & Shimmer Skeletons
@Composable
fun shimmerBrush(isDark: Boolean): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerFloat"
    )
    val shimmerColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFF1E293B).copy(alpha = 0.6f),
                Color(0xFF334155).copy(alpha = 0.25f),
                Color(0xFF1E293B).copy(alpha = 0.6f)
            )
        } else {
            listOf(
                Color(0xFFE2E8F0).copy(alpha = 0.6f),
                Color(0xFFF8FAFC).copy(alpha = 0.85f),
                Color(0xFFE2E8F0).copy(alpha = 0.6f)
            )
        }
    }
    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnim - 400f, translateAnim - 400f),
        end = Offset(translateAnim, translateAnim)
    )
}

@Composable
fun ShimmerSkeletonRow(isDark: Boolean) {
    val brush = shimmerBrush(isDark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MainCardShape16)
            .background(if (isDark) Color(0xFF131B2E) else Color.White)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(46.dp).clip(MainThumbShape10).background(brush))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(modifier = Modifier.fillMaxWidth(0.65f).height(14.dp).clip(MainSkeletonBarShape4).background(brush))
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.fillMaxWidth(0.40f).height(10.dp).clip(MainSkeletonBarShape4).background(brush))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.size(36.dp, 12.dp).clip(MainSkeletonBarShape4).background(brush))
    }
}

@Composable
fun ShimmerSkeletonGridItem(aspectRatio: Float = 1f, isDark: Boolean, isHero: Boolean = false) {
    val brush = shimmerBrush(isDark)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(if (isHero) MainCardShape20 else MainCardShape18)
            .background(brush)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun SquareAlbumOverlayCard(
    song: Song,
    manager: MusicManager,
    isDark: Boolean,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onMenuClick: () -> Unit
) {
    val isPlayingThis = manager.currentSong?.id == song.id
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val glassBorderBrush = manager.getGlassBorderBrush()

    val cachedArt = remember(song.id) { manager.getCachedAlbumArt(song.id) }
    var albumArtBitmap by remember(song.id) { mutableStateOf(cachedArt) }
    var artRevealed by remember(song.id) { mutableStateOf(cachedArt != null) }

    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
            artRevealed = true
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }
    val artAlpha by animateFloatAsState(
        targetValue = if (safeBmp != null && artRevealed) 1f else 0f,
        animationSpec = tween(140),
        label = "sqArtReveal_${song.id}"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MainCardShape18)
            .background(Color(0xFF1E293B))
            .border(
                width = if (isSelected || isPlayingThis) 2.2.dp else 1.2.dp,
                brush = if (isSelected || isPlayingThis) accentBorderBrush else glassBorderBrush,
                shape = MainCardShape18
            )
            .combinedClickable(
                onClick = { onPlay() },
                onLongClick = { onLongClick() }
            )
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("🎵", fontSize = 36.sp)
        }
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = artAlpha }
            )
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accent else Color(0x88000000))
                    .border(1.5.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(initialScale = 0.4f, animationSpec = MelovishMotion.snappySpring()) + fadeIn(tween(100)),
                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(80))
                ) {
                    Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MainCardScrimBrush)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = if (isPlayingThis || isSelected) accent else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (song.artist.isNotBlank()) song.artist else "Unknown",
                        color = Color(0xFFCBD5E1),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!isSelectionMode) {
                    Box(modifier = Modifier.clickable { onMenuClick() }.padding(start = 4.dp)) {
                        Text("⋮", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun HeroAlbumCard(
    song: Song,
    manager: MusicManager,
    isDark: Boolean,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onMenuClick: () -> Unit
) {
    val isPlayingThis = manager.currentSong?.id == song.id
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val glassBorderBrush = manager.getGlassBorderBrush()

    val cachedArt = remember(song.id) { manager.getCachedAlbumArt(song.id) }
    var albumArtBitmap by remember(song.id) { mutableStateOf(cachedArt) }
    var artRevealed by remember(song.id) { mutableStateOf(cachedArt != null) }

    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
            artRevealed = true
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }
    val artAlpha by animateFloatAsState(
        targetValue = if (safeBmp != null && artRevealed) 1f else 0f,
        animationSpec = tween(140),
        label = "heroArtReveal_${song.id}"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MainCardShape20)
            .background(Color(0xFF1E293B))
            .border(
                width = if (isSelected || isPlayingThis) 2.5.dp else 1.2.dp,
                brush = if (isSelected || isPlayingThis) accentBorderBrush else glassBorderBrush,
                shape = MainCardShape20
            )
            .combinedClickable(
                onClick = { onPlay() },
                onLongClick = { onLongClick() }
            )
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("🎵", fontSize = 48.sp)
        }
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = artAlpha }
            )
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accent else Color(0x88000000))
                    .border(1.5.dp, if (isSelected) Color.White else Color.White.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(initialScale = 0.4f, animationSpec = MelovishMotion.snappySpring()) + fadeIn(tween(100)),
                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(80))
                ) {
                    Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MainHeroScrimBrush)
                .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = song.title,
                    color = if (isPlayingThis || isSelected) accent else Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!isSelectionMode) {
                    Box(modifier = Modifier.clickable { onMenuClick() }.padding(start = 6.dp)) {
                        Text("⋮", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
fun GridViewModeVectorIcon(mode: GridViewMode, tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val s = 2.dp.toPx()
            val c4 = CornerRadius(4f, 4f)
            val c5 = CornerRadius(5f, 5f)
            val r3 = 2.5f.dp.toPx()
            val r4 = 1.8f.dp.toPx()

            onDrawBehind {
                when (mode) {
                    GridViewMode.LIST -> {
                        drawLine(tint, Offset(0f, h * 0.20f), Offset(w, h * 0.20f), s)
                        drawLine(tint, Offset(0f, h * 0.50f), Offset(w, h * 0.50f), s)
                        drawLine(tint, Offset(0f, h * 0.80f), Offset(w, h * 0.80f), s)
                    }
                    GridViewMode.GRID_2 -> {
                        val sz = Size(w * 0.44f, h * 0.44f)
                        drawRoundRect(tint, Offset(0f, 0f), sz, c4)
                        drawRoundRect(tint, Offset(w * 0.56f, 0f), sz, c4)
                        drawRoundRect(tint, Offset(0f, h * 0.56f), sz, c4)
                        drawRoundRect(tint, Offset(w * 0.56f, h * 0.56f), sz, c4)
                    }
                    GridViewMode.GRID_3 -> {
                        val step = w / 3.4f
                        for (r in 0..2) {
                            for (c in 0..2) {
                                drawCircle(tint, r3, Offset(c * step + step * 0.5f, r * step + step * 0.5f))
                            }
                        }
                    }
                    GridViewMode.GRID_4 -> {
                        val step = w / 4.4f
                        for (r in 0..3) {
                            for (c in 0..3) {
                                drawCircle(tint, r4, Offset(c * step + step * 0.5f, r * step + step * 0.5f))
                            }
                        }
                    }
                    GridViewMode.HERO_GRID -> {
                        val sz = Size(w * 0.46f, h)
                        drawRoundRect(tint, Offset(0f, 0f), sz, c5)
                        drawRoundRect(tint, Offset(w * 0.54f, 0f), sz, c5)
                    }
                }
            }
        }
    )
}

// =========================================================================
// 📌 FROSTED GLASS VIEW OPTIONS (GRID SIZE) DIALOG
// =========================================================================

@UnstableApi
@Composable
fun GridSizeDialog(
    currentMode: GridViewMode,
    isDark: Boolean,
    accent: Color,
    onSelectMode: (GridViewMode) -> Unit,
    onDismiss: () -> Unit
) {
    val manager = MusicManager.activeInstance ?: return
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogBg = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogBg)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(22.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 6.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text("Grid Size", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                Spacer(modifier = Modifier.height(4.dp))

                listOf(
                    Pair(GridViewMode.LIST, "Standard List View"),
                    Pair(GridViewMode.GRID_2, "Big (2 Cards Grid)"),
                    Pair(GridViewMode.GRID_3, "Medium (3 Cards Grid)"),
                    Pair(GridViewMode.GRID_4, "Small (4 Cards Grid)"),
                    Pair(GridViewMode.HERO_GRID, "Hero Album Grid")
                ).forEach { (mode, name) ->
                    val isSel = currentMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MainCardShape14)
                            .background(if (isSel) accent.copy(alpha = 0.16f) else Color.Transparent)
                            .border(
                                width = if (isSel) 1.2.dp else 0.dp,
                                color = if (isSel) accent.copy(alpha = 0.5f) else Color.Transparent,
                                shape = MainCardShape14
                            )
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                onSelectMode(mode)
                                dismissSheet()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GridViewModeVectorIcon(mode = mode, tint = if (isSel) accent else textColor, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(name, color = if (isSel) accent else textColor, fontSize = 14.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                        }
                        if (isSel) {
                            Text("✓", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = MainChipShape12
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@UnstableApi
@Composable
fun ArrangePlaylistsDialog(
    manager: MusicManager,
    isDark: Boolean,
    onDismiss: () -> Unit
) {
    ManagePlaylistsDialog(
        manager = manager,
        isDark = isDark,
        onAddNew = {},
        onDismiss = onDismiss
    )
}

@UnstableApi
@Composable
fun FolderColorDialog(
    manager: MusicManager,
    folderName: String,
    currentColor: Color,
    isDark: Boolean,
    onColorSelected: (Color) -> Unit,
    onOpenRainbowPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val isFolderBlacklisted = folderName in manager.shuffleBlacklistedFolders
    val presetColors = remember {
        listOf(
            Color(0xFFF59E0B), Color(0xFF00B4D8), Color(0xFF10B981), Color(0xFF39FF14), Color(0xFFFF2A85),
            Color(0xFFEF4444), Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFFFF6B35)
        )
    }

    val dialogBg = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogBg)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(22.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text(
                    text = "Folder: $folderName",
                    color = textColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(MainCardShape16)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, MainCardShape16),
                    contentAlignment = Alignment.Center
                ) {
                    GlassmorphicFolderIcon(folderColor = currentColor, modifier = Modifier.size(52.dp))
                }
                Spacer(modifier = Modifier.height(16.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        presetColors.take(5).forEach { color ->
                            val isSel = currentColor == color
                            val s by animateFloatAsState(if (isSel) 1.15f else 1f, MelovishMotion.snappySpring(), label = "fc1")
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .graphicsLayer { scaleX = s; scaleY = s }
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(2.dp, if (isSel) Color.White else Color.Transparent, CircleShape)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        onColorSelected(color)
                                        dismissSheet()
                                    }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        presetColors.drop(5).take(4).forEach { color ->
                            val isSel = currentColor == color
                            val s by animateFloatAsState(if (isSel) 1.15f else 1f, MelovishMotion.snappySpring(), label = "fc2")
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .graphicsLayer { scaleX = s; scaleY = s }
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(2.dp, if (isSel) Color.White else Color.Transparent, CircleShape)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        onColorSelected(color)
                                        dismissSheet()
                                    }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MainRainbowSweepBrush)
                                .border(2.dp, Color.White, CircleShape)
                                .clickable { onOpenRainbowPicker() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        manager.triggerHapticFeedback(false)
                        manager.toggleShuffleBlacklistFolder(folderName)
                        dismissSheet()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFolderBlacklisted) Color(0x2210B981) else Color(0x22EF4444)
                    ),
                    shape = MainChipShape12,
                    modifier = Modifier.fillMaxWidth().height(46.dp).pressScale()
                ) {
                    Text(
                        text = if (isFolderBlacklisted) "✅ Include Folder in Shuffle" else "🚫 Exclude Folder from Shuffle",
                        color = if (isFolderBlacklisted) Color(0xFF10B981) else Color(0xFFEF4444),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = dismissSheet,
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = MainChipShape12,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale()
                ) {
                    Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@UnstableApi
@Composable
fun FavouritePlaylistLongPressDialog(
    playlist: Playlist,
    manager: MusicManager,
    isDark: Boolean,
    onOpenRainbowPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogBg = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    val preset9Colors = remember {
        listOf(
            Color(0xFFF59E0B), Color(0xFF00B4D8), Color(0xFF10B981), Color(0xFF39FF14), Color(0xFFFF2A85),
            Color(0xFFEF4444), Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFFFF6B35)
        )
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogBg)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(22.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text(
                    text = playlist.name,
                    color = textColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(MainCardShape16)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, MainCardShape16),
                    contentAlignment = Alignment.Center
                ) {
                    GlassmorphicFolderIcon(folderColor = Color(playlist.iconColorHex), modifier = Modifier.size(52.dp))
                }
                Spacer(modifier = Modifier.height(16.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        preset9Colors.take(5).forEach { color ->
                            val isSel = Color(playlist.iconColorHex) == color
                            val s by animateFloatAsState(if (isSel) 1.15f else 1f, MelovishMotion.snappySpring(), label = "plc1")
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .graphicsLayer { scaleX = s; scaleY = s }
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(2.dp, if (isSel) Color.White else Color.Transparent, CircleShape)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        manager.updatePlaylistColorOnly(playlist, color.toArgb().toLong())
                                        dismissSheet()
                                    }
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        preset9Colors.drop(5).take(4).forEach { color ->
                            val isSel = Color(playlist.iconColorHex) == color
                            val s by animateFloatAsState(if (isSel) 1.15f else 1f, MelovishMotion.snappySpring(), label = "plc2")
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .graphicsLayer { scaleX = s; scaleY = s }
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(2.dp, if (isSel) Color.White else Color.Transparent, CircleShape)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        manager.updatePlaylistColorOnly(playlist, color.toArgb().toLong())
                                        dismissSheet()
                                    }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MainRainbowSweepBrush)
                                .border(2.dp, Color.White, CircleShape)
                                .clickable { onOpenRainbowPicker() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(Color.White))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        manager.triggerHapticFeedback(true)
                        manager.removePlaylist(playlist)
                        dismissSheet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x22EF4444)),
                    shape = MainChipShape12,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale()
                ) {
                    Text("🗑 Remove from Favourites", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = dismissSheet,
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = MainChipShape12,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale()
                ) {
                    Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@UnstableApi
@Composable
fun FolderColourPickerDialog(
    manager: MusicManager,
    title: String = "Colour Picker",
    initialColor: Color = Color.Red,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(initialColor) { mutableFloatStateOf(if (initialHsv[1] == 0f) 1f else initialHsv[1]) }
    var value by remember(initialColor) { mutableFloatStateOf(if (initialHsv[2] == 0f) 1f else initialHsv[2]) }

    val hsvScratch = remember { FloatArray(3) }
    val currentColor = remember(hue, sat, value) {
        hsvScratch[0] = hue
        hsvScratch[1] = sat
        hsvScratch[2] = value
        Color(android.graphics.Color.HSVToColor(hsvScratch))
    }
    val pureHueColor = remember(hue) {
        hsvScratch[0] = hue
        hsvScratch[1] = 1f
        hsvScratch[2] = 1f
        Color(android.graphics.Color.HSVToColor(hsvScratch))
    }
    val sweepBrush = remember {
        val sweepColors = (0..360 step 30).map {
            Color(android.graphics.Color.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f)))
        }
        Brush.sweepGradient(sweepColors)
    }
    val horizontalHueBrush = remember(pureHueColor) {
        Brush.horizontalGradient(listOf(Color.White, pureHueColor))
    }
    val verticalDarkBrush = remember {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
    }

    val textColor = manager.getCurrentTextColor()
    val dialogBg = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedCenterDialog(manager = manager, onDismiss = onDismiss) { dismissDialog ->
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(MainDialogShape28)
                .background(dialogBg)
                .border(1.5.dp, glassBorderBrush, MainDialogShape28)
                .padding(20.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("✕", fontSize = 18.sp, color = Color(0xFF64748B), modifier = Modifier.bounceClick { dismissDialog() })
                }
                Spacer(modifier = Modifier.height(16.dp))
                Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change: PointerInputChange, _ ->
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val touch = change.position
                                    val dx = (touch.x - center.x).toDouble()
                                    val dy = (touch.y - center.y).toDouble()
                                    val dist = sqrt(dx * dx + dy * dy)
                                    val radius = (size.width / 2f).toDouble()
                                    if (dist >= radius * 0.65) {
                                        var angle = Math.toDegrees(atan2(dy, dx)).toFloat()
                                        if (angle < 0f) angle += 360f
                                        hue = angle
                                    } else {
                                        val halfInner = (radius * 0.55).toFloat()
                                        val normX = ((touch.x - (center.x - halfInner)) / (halfInner * 2f)).coerceIn(0f, 1f)
                                        val normY = ((touch.y - (center.y - halfInner)) / (halfInner * 2f)).coerceIn(0f, 1f)
                                        sat = normX
                                        value = 1f - normY
                                    }
                                }
                            }
                    ) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.width / 2f
                        val ringThickness = radius * 0.28f
                        drawCircle(brush = sweepBrush, radius = radius - (ringThickness / 2f), style = Stroke(width = ringThickness))

                        val thumbRad = Math.toRadians(hue.toDouble())
                        val thumbDist = (radius - (ringThickness / 2f)).toDouble()
                        val thumbPos = Offset((center.x.toDouble() + (thumbDist * cos(thumbRad))).toFloat(), (center.y.toDouble() + (thumbDist * sin(thumbRad))).toFloat())
                        drawCircle(Color.White, radius = 12.dp.toPx(), center = thumbPos, style = Stroke(3.dp.toPx()))
                        drawCircle(pureHueColor, radius = 9.dp.toPx(), center = thumbPos)

                        val halfBox = (radius * 0.55f)
                        val boxTopLeft = Offset(center.x - halfBox, center.y - halfBox)
                        val boxSize = Size(halfBox * 2f, halfBox * 2f)
                        drawRect(brush = horizontalHueBrush, topLeft = boxTopLeft, size = boxSize)
                        drawRect(brush = verticalDarkBrush, topLeft = boxTopLeft, size = boxSize)
                        val targetPos = Offset(boxTopLeft.x + (sat * boxSize.width), boxTopLeft.y + ((1f - value) * boxSize.height))
                        drawCircle(Color.White, radius = 8.dp.toPx(), center = targetPos, style = Stroke(2.5f.dp.toPx()))
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        onColorSelected(currentColor)
                        dismissDialog()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    shape = MainChipShape12,
                    colors = ButtonDefaults.buttonColors(containerColor = currentColor)
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryFolderSquareCard(
    folderName: String,
    totalSize: Long,
    songCount: Int,
    folderColor: Color,
    isDark: Boolean,
    cardBg: Color,
    glassBorderBrush: Brush,
    isHero: Boolean,
    gridColumns: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val textColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MainCardShape18)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, MainCardShape18)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (gridColumns == 4) 24.dp else if (isHero) 32.dp else 28.dp),
            contentAlignment = Alignment.Center
        ) {
            val iconFraction = when (gridColumns) {
                2 -> if (isHero) 0.54f else 0.52f
                3 -> 0.50f
                else -> 0.48f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(iconFraction)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                GlassmorphicFolderIcon(
                    folderColor = folderColor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = if (gridColumns == 4) 6.dp else 10.dp,
                    end = if (gridColumns == 4) 6.dp else 10.dp,
                    bottom = if (gridColumns == 4) 8.dp else if (isHero) 14.dp else 10.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = folderName,
                    color = textColor,
                    fontSize = when (gridColumns) {
                        2 -> if (isHero) 14.5.sp else 13.5.sp
                        3 -> 12.sp
                        else -> 10.5.sp
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (!isHero && gridColumns < 4) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$songCount songs • ${formatFileSize(totalSize)}",
                        color = Color(0xFF64748B),
                        fontSize = if (gridColumns == 2) 10.sp else 9.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// =========================================================================
// 📌 PLAYLIST ADD SEARCH DIALOG (Live Reactive Playlist + O(1) Membership Set)
// =========================================================================

@UnstableApi
@Composable
fun PlaylistAddSearchDialog(
    playlist: Playlist,
    manager: MusicManager,
    onDismiss: () -> Unit,
    onNavigateToFolder: (String) -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val accent = manager.accentColor
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val tabLabels = remember { listOf("Search All", "By Folder", "Playlists") }

    // Always resolve the live playlist so checkmarks update instantaneously on tap
    val livePlaylist = manager.customPlaylists.find { it.id == playlist.id } ?: playlist
    val liveSongIdSet = remember(livePlaylist.songIds) { livePlaylist.songIds.toHashSet() }

    val filteredSongs: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        searchQuery,
        manager.libraryVersion
    ) {
        val q = searchQuery.trim()
        val snapshot = manager.allSongs.toList()
        if (q.isNotEmpty()) delay(80L)
        value = withContext(Dispatchers.Default) {
            if (q.isEmpty()) snapshot.toImmutableList()
            else snapshot.filter {
                it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true)
            }.toImmutableList()
        }
    }

    val folderData by produceState<Pair<ImmutableList<String>, Map<String, Int>>>(
        initialValue = Pair(persistentListOf<String>(), emptyMap<String, Int>()),
        manager.libraryVersion
    ) {
        val snapshot = manager.allSongs.toList()
        value = withContext(Dispatchers.Default) {
            val counts = HashMap<String, Int>()
            for (s in snapshot) {
                counts[s.folderName] = (counts[s.folderName] ?: 0) + 1
            }
            val names = counts.keys.sortedBy { it.lowercase(Locale.getDefault()) }.toImmutableList()
            names to counts
        }
    }
    val folders = folderData.first
    val folderCounts = folderData.second

    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .imePadding()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Add Songs to ${livePlaylist.name}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = dismissSheet,
                        shape = MainBtnShape8,
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.pressScale()
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LiquidGlassSegmentedBar(
                    items = tabLabels,
                    selectedIndex = selectedTab,
                    onItemSelected = { selectedTab = it },
                    manager = manager,
                    height = 42.dp,
                    cornerRadius = 21.dp,
                    fontSize = 12.5.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(tween(130)) togetherWith fadeOut(tween(100))
                    },
                    modifier = Modifier.weight(1f),
                    label = "playlistAddSearchTabSlide"
                ) { tab ->
                    when (tab) {
                        0 -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search songs or artists...") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = textColor,
                                        unfocusedTextColor = textColor,
                                        focusedContainerColor = cardBg,
                                        unfocusedContainerColor = cardBg,
                                        focusedBorderColor = accent,
                                        cursorColor = accent
                                    )
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(
                                        items = filteredSongs,
                                        key = { it.id },
                                        contentType = { "dialog_search_row" }
                                    ) { s ->
                                        val isAdded = s.id in liveSongIdSet
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MainChipShape12)
                                                .background(cardBg)
                                                .border(1.2.dp, glassBorderBrush, MainChipShape12)
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    if (isAdded) manager.removeSongFromPlaylist(s.id, livePlaylist)
                                                    else manager.addSongToPlaylist(s.id, livePlaylist)
                                                }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(s.title, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                Text("${formatFileSize(s.size)} • ${s.artist}", color = Color(0xFF64748B), fontSize = 11.sp)
                                            }
                                            Text(if (isAdded) "✓ Added" else "+ Add", color = if (isAdded) manager.accentColor else Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    items = folders,
                                    key = { it },
                                    contentType = { "dialog_folder_row" }
                                ) { folder ->
                                    val count = folderCounts[folder] ?: 0
                                    val folderColor = manager.getFolderColor(folder)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MainChipShape12)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, MainChipShape12)
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f).clickable { onNavigateToFolder(folder) }
                                        ) {
                                            GlassmorphicFolderIcon(folderColor = folderColor, modifier = Modifier.size(28.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(folder, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                Text("$count songs • Tap to view", color = manager.accentColor, fontSize = 11.sp)
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                manager.triggerHapticFeedback(true)
                                                val folderSongIds = manager.allSongs.filter { it.folderName == folder }.map { it.id }
                                                manager.addSongsToPlaylist(folderSongIds, livePlaylist)
                                            },
                                            shape = MainBtnShape8,
                                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                                            modifier = Modifier.pressScale()
                                        ) {
                                            Text("Add All", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            val otherPlaylists: ImmutableList<Playlist> = remember(manager.customPlaylists.size, livePlaylist.id) {
                                manager.customPlaylists
                                    .filter { it.id != livePlaylist.id }
                                    .sortedBy { it.name.lowercase(Locale.getDefault()) }
                                    .toImmutableList()
                            }
                            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    items = otherPlaylists,
                                    key = { it.id },
                                    contentType = { "dialog_copy_playlist_row" }
                                ) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MainChipShape12)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, MainChipShape12)
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            GlassmorphicFolderIcon(folderColor = Color(pl.iconColorHex), modifier = Modifier.size(28.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(pl.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Button(
                                            onClick = {
                                                manager.triggerHapticFeedback(true)
                                                manager.addSongsToPlaylist(pl.songIds, livePlaylist)
                                            },
                                            shape = MainBtnShape8,
                                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                                            modifier = Modifier.pressScale()
                                        ) {
                                            Text("Copy All", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 FILTERED SONGS SCREEN (100% Parity: Search + Smart Default Sort + View Mode)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun FilteredSongsScreen(
    title: String,
    collectionKey: String = title,
    songs: ImmutableList<Song>,
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit,
    onSongMenuClick: (Song) -> Unit,
    onSongClick: (Song, List<Song>) -> Unit = { song, list -> manager.playSong(song, list, title) },
    listState: LazyListState,
    gridState: LazyGridState,
    currentViewMode: GridViewMode = manager.filteredSongsViewMode,
    fastScrollSortOrder: SongSortOrder = SongSortOrder.A_TO_Z,
    onOpenGridSizeDialog: () -> Unit = {},
    extraHeaderActions: (@Composable () -> Unit)? = null,
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val isSelectionMode = selectedSongIds.isNotEmpty()

    var showSortMenu by remember { mutableStateOf(false) }
    var isSearchFieldVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(enabled = !isSelectionMode && isSearchFieldVisible) {
        isSearchFieldVisible = false
        searchQuery = ""
    }

    val selectedSortKey = manager.getFilteredSortOrder(collectionKey)
    val sortedSongs: ImmutableList<Song> = remember(songs, selectedSortKey) {
        if (selectedSortKey == "DEFAULT") {
            songs
        } else {
            val parsed = try {
                SongSortOrder.valueOf(selectedSortKey)
            } catch (_: Exception) {
                null
            }
            when (parsed) {
                SongSortOrder.A_TO_Z -> songs.sortedBy { it.title.lowercase(Locale.getDefault()) }.toImmutableList()
                SongSortOrder.Z_TO_A -> songs.sortedByDescending { it.title.lowercase(Locale.getDefault()) }.toImmutableList()
                SongSortOrder.DURATION -> songs.sortedByDescending { it.duration }.toImmutableList()
                SongSortOrder.FILE_SIZE -> songs.sortedByDescending { it.size }.toImmutableList()
                SongSortOrder.NEWEST -> songs.sortedByDescending { it.id }.toImmutableList()
                SongSortOrder.OLDEST -> songs.sortedBy { it.id }.toImmutableList()
                SongSortOrder.ARTIST -> songs.sortedBy { it.artist.lowercase(Locale.getDefault()) }.toImmutableList()
                SongSortOrder.MOST_PLAYED -> songs.sortedWith(
                    compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
                ).toImmutableList()
                null -> songs
            }
        }
    }

    val activeFastScrollOrder = remember(selectedSortKey, fastScrollSortOrder) {
        if (selectedSortKey == "DEFAULT") {
            fastScrollSortOrder
        } else {
            try {
                SongSortOrder.valueOf(selectedSortKey)
            } catch (_: Exception) {
                fastScrollSortOrder
            }
        }
    }

    var previousSortKey by remember(collectionKey) { mutableStateOf(selectedSortKey) }
    LaunchedEffect(selectedSortKey) {
        if (selectedSortKey != previousSortKey) {
            previousSortKey = selectedSortKey
            try { listState.scrollToItem(0) } catch (_: Exception) {}
            try { gridState.scrollToItem(0) } catch (_: Exception) {}
        }
    }

    val filteredSearchSongs: ImmutableList<Song> by produceState(
        initialValue = sortedSongs,
        sortedSongs,
        searchQuery
    ) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            value = sortedSongs
        } else {
            delay(60L)
            val snap = sortedSongs
            value = withContext(Dispatchers.Default) {
                snap.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.album.contains(q, ignoreCase = true)
                }.toImmutableList()
            }
        }
    }

    val isActivelyFiltering = searchQuery.isNotBlank()
    val displayedSongs: ImmutableList<Song> = if (!isActivelyFiltering) sortedSongs else filteredSearchSongs

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    GlassBackButton(isDark = isDark, onClick = onBack)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (isActivelyFiltering) {
                                "${displayedSongs.size} of ${sortedSongs.size} tracks"
                            } else {
                                "${sortedSongs.size} tracks"
                            },
                            fontSize = 12.sp,
                            color = if (isActivelyFiltering) accent else Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (extraHeaderActions != null) {
                        extraHeaderActions()
                        Spacer(modifier = Modifier.width(5.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                isSearchFieldVisible = !isSearchFieldVisible
                                if (!isSearchFieldVisible) searchQuery = ""
                            }
                            .clip(CircleShape)
                            .background(if (isSearchFieldVisible || searchQuery.isNotEmpty()) accent.copy(alpha = 0.22f) else cardBg)
                            .border(
                                1.2.dp,
                                if (isSearchFieldVisible || searchQuery.isNotEmpty()) accentBorderBrush else glassBorderBrush,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "🔍", fontSize = 14.sp)
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .combinedClickable(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    manager.cycleNextFilteredSongsViewMode()
                                },
                                onLongClick = {
                                    manager.triggerHapticFeedback(true)
                                    onOpenGridSizeDialog()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        GridViewModeVectorIcon(mode = currentViewMode, tint = accent, modifier = Modifier.size(15.dp))
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .bounceClick {
                                    manager.triggerHapticFeedback(false)
                                    showSortMenu = true
                                }
                                .clip(CircleShape)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            SortListVector(tint = accent, modifier = Modifier.size(17.dp))
                        }

                        GlassmorphicDropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            manager = manager
                        ) {
                            listOf(
                                Pair("Smart Default", "DEFAULT"),
                                Pair("A to Z", SongSortOrder.A_TO_Z.name),
                                Pair("Z to A", SongSortOrder.Z_TO_A.name),
                                Pair("Duration", SongSortOrder.DURATION.name),
                                Pair("File Size", SongSortOrder.FILE_SIZE.name),
                                Pair("Newest First", SongSortOrder.NEWEST.name),
                                Pair("Most Played", SongSortOrder.MOST_PLAYED.name)
                            ).forEach { (label, key) ->
                                GlassDropdownMenuItem(
                                    text = label,
                                    isSelected = selectedSortKey == key,
                                    manager = manager,
                                    onClick = {
                                        manager.setFilteredSortOrder(collectionKey, key)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .bounceClick {
                                if (displayedSongs.isNotEmpty()) {
                                    manager.triggerHapticFeedback(true)
                                    manager.playShuffled(displayedSongs, title)
                                }
                            }
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        ShuffleActionVector(tint = accent, modifier = Modifier.size(19.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = isSearchFieldVisible,
                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(160)),
                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(130))
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search in $title...", color = Color(0xFF64748B), fontSize = 13.5.sp) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    shape = MainCardShape16,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accent
                    ),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = Color(0xFF64748B),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        searchQuery = ""
                                    }
                                    .padding(8.dp)
                            )
                        }
                    },
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayedSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (isActivelyFiltering) {
                            "No tracks match \"${searchQuery.trim()}\"."
                        } else {
                            "No songs found in this category."
                        },
                        color = Color(0xFF64748B),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AnimatedContent(
                    targetState = currentViewMode,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "filteredSongsViewMorph"
                ) { viewMode ->
                    when (viewMode) {
                        GridViewMode.LIST -> {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = 120.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "filtered_song_row" }
                                ) { song ->
                                    UniversalSongRow(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_2 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "filtered_song_card_2" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_3 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "filtered_song_card_3" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.GRID_4 -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "filtered_song_card_4" }
                                ) { song ->
                                    SquareAlbumOverlayCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                        GridViewMode.HERO_GRID -> {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id },
                                    contentType = { "filtered_song_card_hero" }
                                ) { song ->
                                    HeroAlbumCard(
                                        song = song,
                                        manager = manager,
                                        isDark = isDark,
                                        isSelected = song.id in selectedSongIds,
                                        isSelectionMode = isSelectionMode,
                                        onPlay = {
                                            if (isSelectionMode) onToggleSongSelection(song)
                                            else onSongClick(song, displayedSongs)
                                        },
                                        onLongClick = { onSongLongClick(song) },
                                        onMenuClick = { onSongMenuClick(song) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (displayedSongs.isNotEmpty()) {
            if (currentViewMode == GridViewMode.LIST) {
                MelovishFastScroller(
                    listState = listState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], activeFastScrollOrder)
                    }
                )
            } else {
                MelovishFastScroller(
                    gridState = gridState,
                    itemCount = displayedSongs.size,
                    manager = manager,
                    minItemsToShow = 8,
                    topPadding = if (isSearchFieldVisible) 124.dp else 64.dp,
                    labelForIndex = { idx ->
                        songFastScrollLabel(displayedSongs[idx], activeFastScrollOrder)
                    }
                )
            }
        }
    }
}

// =========================================================================
// 📌 SONG ACTION MODAL & DIALOGS (Tap-Origin AnimatedSheetContainer)
// =========================================================================

@UnstableApi
@Composable
fun SongItemActionModal(
    manager: MusicManager,
    song: Song,
    isDark: Boolean,
    isShuffleBlacklisted: Boolean = false,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit = {},
    onAddToPlaylist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit,
    onShare: () -> Unit,
    onTagEditor: () -> Unit,
    onDetails: () -> Unit,
    onSetRingtone: () -> Unit,
    onToggleShuffleBlacklist: () -> Unit = {},
    onDelete: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 8.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text(
                    text = "${song.title} - ${if (song.artist.isNotBlank()) song.artist else "Unknown"}",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))

                ModalActionRow("▶≡", "Play next", textColor) { onPlayNext() }
                ModalActionRow("≡♪", "Add to queue", textColor) { onAddToQueue() }
                ModalActionRow("≡+", "Add to playlist", textColor) { onAddToPlaylist() }
                ModalActionRow("◎", "Go to album", textColor) { onGoToAlbum() }
                ModalActionRow("👤", "Go to artist", textColor) { onGoToArtist() }
                ModalActionRow("🔗", "Share", textColor) { onShare() }
                ModalActionRow("🏷", "Tag editor", textColor) { onTagEditor() }
                ModalActionRow("ℹ️", "Details", textColor) { onDetails() }
                ModalActionRow("🔔", "Set as ringtone", textColor) { onSetRingtone() }
                ModalActionRow(
                    if (isShuffleBlacklisted) "✅" else "🚫",
                    if (isShuffleBlacklisted) "Include in shuffle" else "Exclude from shuffle",
                    textColor
                ) { onToggleShuffleBlacklist() }
                ModalActionRow("🗑", "Delete from device", Color(0xFFEF4444)) { onDelete() }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = MainChipShape12
                ) {
                    Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ModalActionRow(icon: String, title: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MainChipShape12)
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 20.sp, color = color, modifier = Modifier.width(30.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@UnstableApi
@Composable
fun SongInfoDialog(manager: MusicManager, song: Song, isDark: Boolean, onDismiss: () -> Unit) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(MainSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, MainSheetShapeTop28)
                .padding(22.dp)
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(MainHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text("Details", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Title: ${song.title}", color = textColor, fontSize = 14.sp)
                Text("Artist: ${if (song.artist.isNotBlank()) song.artist else "Unknown"}", color = Color(0xFF64748B), fontSize = 13.sp)
                Text("Album: ${song.album}", color = Color(0xFF64748B), fontSize = 13.sp)
                Text("Size: ${formatFileSize(song.size)}", color = Color(0xFF64748B), fontSize = 13.sp)
                Text("Duration: ${formatTime(song.duration)}", color = Color(0xFF64748B), fontSize = 13.sp)
                Text("Path: ${song.path}", color = Color(0xFF64748B), fontSize = 11.sp, maxLines = 2)
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = MainChipShape12
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =========================================================================
// 📌 APPLE "LIQUID GLASS" MAX-WIDTH FLOATING BOTTOM NAV + COMPACT ORB
// =========================================================================

private val MELOVISH_NAV_TABS = listOf(
    Triple("home", "Home", "🏠"),
    Triple("library", "Library", "📚"),
    Triple("artists", "Artists", "🎙"),
    Triple("search", "Search", "🔍")
)

@UnstableApi
@Composable
fun BottomNavBar(
    manager: MusicManager,
    activeTab: String,
    onTabSelected: (tab: String, shouldFocusSearch: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = manager.isDarkMode
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    var lastSearchClickTimestamp by remember { mutableLongStateOf(0L) }

    val selectedIndex = MELOVISH_NAV_TABS.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)
    var deckWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val insetDp = 5.dp
    val insetPx = with(density) { insetDp.toPx() }
    val tabWidthPx = ((deckWidthPx - (insetPx * 2f)).coerceAtLeast(1f)) / MELOVISH_NAV_TABS.size.toFloat()

    // Un-delegated State<Float> read inside .offset { } so sliding the pill never recomposes the 4 tabs
    val animatedPillXState = animateFloatAsState(
        targetValue = selectedIndex * tabWidthPx,
        animationSpec = MelovishMotion.pillSpring(),
        label = "floatingNavGlassPillX"
    )

    val baseScrimAlpha = (0.62f + (manager.frostedGlassOpacity * 0.34f)).coerceIn(0.56f, 0.96f)
    val deckScrim = if (isDark) Color(0xFF060913).copy(alpha = baseScrimAlpha) else Color(0xFFEFF3F8).copy(alpha = baseScrimAlpha)
    val deckDialogBg = manager.getCurrentDialogColor()

    val pillGradient = remember(isDark, accent) {
        Brush.verticalGradient(
            listOf(
                accent.copy(alpha = if (isDark) 0.36f else 0.24f),
                accent.copy(alpha = if (isDark) 0.18f else 0.12f)
            )
        )
    }
    val pillRim = remember(isDark, accent) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.55f else 0.95f),
                accent.copy(alpha = 0.45f)
            )
        )
    }

    Box(
        modifier = modifier
            .height(60.dp)
            .shadow(
                elevation = 20.dp,
                shape = MainNavDeckShape30,
                spotColor = if (isDark) Color.Black.copy(alpha = 0.85f) else accent.copy(alpha = 0.28f)
            )
            .clip(MainNavDeckShape30)
            .background(deckScrim)
            .background(deckDialogBg)
            .border(1.3.dp, glassBorderBrush, MainNavDeckShape30)
            .onSizeChanged { deckWidthPx = it.width }
            .padding(insetDp)
    ) {
        if (deckWidthPx > 0) {
            val pillWidthDp = with(density) { tabWidthPx.toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(animatedPillXState.value.roundToInt(), 0) }
                    .width(pillWidthDp)
                    .fillMaxHeight()
                    .clip(MainNavPillShape25)
                    .background(pillGradient)
                    .border(1.2.dp, pillRim, MainNavPillShape25)
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MELOVISH_NAV_TABS.forEachIndexed { idx, (key, label, icon) ->
                val isSel = idx == selectedIndex
                val labelColor by animateColorAsState(
                    targetValue = if (isSel) accent else textColor.copy(alpha = 0.68f),
                    animationSpec = MelovishMotion.effectSpring(),
                    label = "navLabelColor_$key"
                )
                val iconScaleState = animateFloatAsState(
                    targetValue = if (isSel) 1.14f else 0.96f,
                    animationSpec = MelovishMotion.snappySpring(),
                    label = "navIconPop_$key"
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(MainNavPillShape25)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            manager.triggerHapticFeedback(false)
                            if (key == "search") {
                                val now = System.currentTimeMillis()
                                val isDoubleClick = (now - lastSearchClickTimestamp) < 350L
                                val isAlreadyOnSearch = (activeTab == "search")
                                lastSearchClickTimestamp = now

                                val shouldOpenKeyboard = isDoubleClick || isAlreadyOnSearch
                                onTabSelected(key, shouldOpenKeyboard)
                            } else {
                                onTabSelected(key, false)
                            }
                        }
                ) {
                    Text(
                        text = icon,
                        fontSize = 18.sp,
                        modifier = Modifier.graphicsLayer {
                            val s = iconScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                    )
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        color = labelColor,
                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun CompactNavOrbButton(
    activeTab: String,
    manager: MusicManager,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = manager.isDarkMode
    val accent = manager.accentColor
    val currentIcon = MELOVISH_NAV_TABS.find { it.first == activeTab }?.third ?: "🏠"
    val baseScrimAlpha = (0.64f + (manager.frostedGlassOpacity * 0.32f)).coerceIn(0.58f, 0.96f)
    val orbScrim = if (isDark) Color(0xFF060913).copy(alpha = baseScrimAlpha) else Color(0xFFEFF3F8).copy(alpha = baseScrimAlpha)
    val orbRimBrush = remember(isDark, accent) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (isDark) 0.55f else 0.95f), accent.copy(alpha = 0.55f)))
    }

    Box(
        modifier = modifier
            .size(56.dp)
            .bounceClick(scaleDown = 0.88f, onClick = onClick)
            .shadow(16.dp, CircleShape, spotColor = accent.copy(alpha = 0.40f))
            .clip(CircleShape)
            .background(orbScrim)
            .background(manager.getCurrentDialogColor())
            .border(1.4.dp, orbRimBrush, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(text = currentIcon, fontSize = 21.sp)
    }
}

@UnstableApi
@Composable
fun RecentlyPlayedCard(song: Song, manager: MusicManager, onClick: () -> Unit) {
    val glassBorderBrush = manager.getGlassBorderBrush()
    val cachedArt = remember(song.id) { manager.getCachedAlbumArt(song.id) }
    var albumArtBitmap by remember(song.id) { mutableStateOf(cachedArt) }
    var artRevealed by remember(song.id) { mutableStateOf(cachedArt != null) }

    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
            artRevealed = true
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }
    val artAlpha by animateFloatAsState(
        targetValue = if (safeBmp != null && artRevealed) 1f else 0f,
        animationSpec = tween(140),
        label = "recentArtReveal_${song.id}"
    )

    Box(
        modifier = Modifier
            .width(116.dp)
            .height(116.dp)
            .clip(MainCardShape20)
            .background(Color(0xFF1E293B))
            .border(1.2.dp, glassBorderBrush, MainCardShape20)
            .clickable { onClick() }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("🎵", fontSize = 36.sp)
        }
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = artAlpha }
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MainCardScrimBrush)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text = song.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun LiveMechanicalGearIcon(
    isDark: Boolean,
    isAnimating: Boolean = true,
    modifier: Modifier = Modifier
) {
    val rotationState: State<Float>? = if (isAnimating) {
        val infiniteTransition = rememberInfiniteTransition(label = "gearRotation")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "gearAngle"
        )
    } else {
        null
    }

    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(if (isDark) Color(0x33FFFFFF) else Color(0x1A000000))
            .border(1.5.dp, if (isDark) Color(0x44FFFFFF) else Color(0x22000000), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Spacer(
            modifier = Modifier
                .size(34.dp)
                .graphicsLayer { rotationZ = rotationState?.value ?: 0f }
                .drawWithCache {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.width / 2f
                    val toothDepth = outerRadius * 0.22f
                    val innerRingRadius = outerRadius - toothDepth
                    val teethCount = 12
                    val gearColor = if (isDark) Color(0xFFE2E8F0) else Color(0xFF334155)

                    val path = Path().apply {
                        for (i in 0 until teethCount) {
                            val angleStep = (2.0 * Math.PI / teethCount).toFloat()
                            val a1 = i * angleStep
                            val a2 = a1 + (angleStep * 0.35f)
                            val a3 = a1 + (angleStep * 0.65f)
                            val a4 = (i + 1) * angleStep

                            val p1 = Offset((center.x.toDouble() + (innerRingRadius * cos(a1.toDouble()))).toFloat(), (center.y.toDouble() + (innerRingRadius * sin(a1.toDouble()))).toFloat())
                            val p2 = Offset((center.x.toDouble() + (outerRadius * cos(a2.toDouble()))).toFloat(), (center.y.toDouble() + (outerRadius * sin(a2.toDouble()))).toFloat())
                            val p3 = Offset((center.x.toDouble() + (outerRadius * cos(a3.toDouble()))).toFloat(), (center.y.toDouble() + (outerRadius * sin(a3.toDouble()))).toFloat())
                            val p4 = Offset((center.x.toDouble() + (innerRingRadius * cos(a4.toDouble()))).toFloat(), (center.y.toDouble() + (innerRingRadius * sin(a4.toDouble()))).toFloat())

                            if (i == 0) moveTo(p1.x, p1.y) else lineTo(p1.x, p1.y)
                            lineTo(p2.x, p2.y)
                            lineTo(p3.x, p3.y)
                            lineTo(p4.x, p4.y)
                        }
                        close()
                    }

                    val cavityRadius = innerRingRadius * 0.72f
                    val hubRadius = innerRingRadius * 0.32f
                    val spokeStrokeWidth = 2.5f.dp.toPx()
                    val bgColor = if (isDark) Color(0xFF0F172A) else Color(0xFFE2E8F0)
                    val spokeEnds = Array(3) { s ->
                        val spAngle = (s * 2.0 * Math.PI / 3.0)
                        Offset(
                            (center.x + cavityRadius * cos(spAngle)).toFloat(),
                            (center.y + cavityRadius * sin(spAngle)).toFloat()
                        )
                    }

                    onDrawBehind {
                        drawPath(path, gearColor)
                        drawCircle(color = bgColor, radius = cavityRadius, center = center)
                        drawCircle(color = gearColor, radius = hubRadius, center = center)
                        for (s in 0 until 3) {
                            drawLine(color = gearColor, start = center, end = spokeEnds[s], strokeWidth = spokeStrokeWidth)
                        }
                    }
                }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun TopBar(
    manager: MusicManager,
    isGearAnimating: Boolean = true,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onTitleClick: () -> Unit = {},
    onTitleLongClick: () -> Unit = {}
) {
    val textColor = manager.getCurrentTextColor()
    val avatarPath = manager.profileImagePath
    val existingAvatarFile by produceState<File?>(initialValue = null, key1 = avatarPath) {
        value = if (avatarPath.isNullOrBlank()) null
        else withContext(Dispatchers.IO) { File(avatarPath).takeIf { it.exists() } }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .bounceClick(scaleDown = 0.90f) {
                    manager.triggerHapticFeedback(false)
                    onProfileClick()
                }
                .shadow(6.dp, CircleShape, spotColor = manager.accentColor)
                .clip(CircleShape)
                .background(manager.getCurrentSurfaceColor())
                .border(1.5.dp, manager.getGlassBorderBrush(), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (existingAvatarFile != null) {
                AsyncImage(
                    model = existingAvatarFile,
                    contentDescription = "Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                DefaultProfileAvatar(
                    modifier = Modifier.fillMaxSize(),
                    backgroundColor = Color.Transparent
                )
            }
        }

        Text(
            text = "Melovish",
            color = textColor,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onTitleClick() },
                onLongClick = {
                    manager.triggerHapticFeedback(true)
                    onTitleLongClick()
                }
            )
        )

        LiveMechanicalGearIcon(
            isDark = manager.isDarkMode,
            isAnimating = isGearAnimating,
            modifier = Modifier.bounceClick(scaleDown = 0.90f) {
                manager.triggerHapticFeedback(false)
                onSettingsClick()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun UniversalSongRow(
    song: Song,
    manager: MusicManager,
    isDark: Boolean,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onPlay: () -> Unit,
    onLongClick: () -> Unit = {},
    onMenuClick: () -> Unit
) {
    val isPlayingThis = manager.currentSong?.id == song.id
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    val textColor = if (isSelected || isPlayingThis) accent else manager.getCurrentTextColor()
    val cardBg = when {
        isSelected -> accent.copy(alpha = 0.20f)
        isPlayingThis -> accent.copy(alpha = 0.12f)
        else -> manager.getCurrentSurfaceColor()
    }
    val glassBorderBrush = if (isSelected || isPlayingThis) accentBorderBrush else manager.getGlassBorderBrush()

    val cachedArt = remember(song.id) { manager.getCachedAlbumArt(song.id) }
    var albumArtBitmap by remember(song.id) { mutableStateOf(cachedArt) }
    var artRevealed by remember(song.id) { mutableStateOf(cachedArt != null) }

    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
            artRevealed = true
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }
    val artAlpha by animateFloatAsState(
        targetValue = if (safeBmp != null && artRevealed) 1f else 0f,
        animationSpec = tween(140),
        label = "songRowArtReveal_${song.id}"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MainCardShape16)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, MainCardShape16)
            .combinedClickable(
                onClick = { onPlay() },
                onLongClick = { onLongClick() }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(MainThumbShape10)
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            Text("🎵", fontSize = 20.sp)
            if (safeBmp != null) {
                Image(
                    bitmap = safeBmp.asImageBitmap(),
                    contentDescription = "Art",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = artAlpha },
                    contentScale = ContentScale.Crop
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = song.title, color = textColor, fontSize = 14.sp, fontWeight = if (isPlayingThis || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = "${formatFileSize(song.size)} • ${if (song.artist.isNotBlank()) song.artist else "Unknown"}", color = Color(0xFF64748B), fontSize = 11.sp, maxLines = 1)
        }

        if (isSelectionMode) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accent else Color.Transparent)
                    .border(1.6.dp, if (isSelected) accent else Color(0xFF64748B), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(initialScale = 0.4f, animationSpec = MelovishMotion.snappySpring()) + fadeIn(tween(100)),
                    exit = scaleOut(targetScale = 0.4f) + fadeOut(tween(80))
                ) {
                    Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }
        } else {
            if (isPlayingThis) {
                LiveAudioWaveEqualizer(isAnimating = manager.isPlaying, accentColor = accent)
            } else {
                Text(formatTime(song.duration), color = Color(0xFF94A3B8), fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onMenuClick() },
                contentAlignment = Alignment.Center
            ) {
                Text("⋮", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

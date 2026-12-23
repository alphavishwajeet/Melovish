package com.melovish.player

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Immutable
private data class TopArtistSummary(
    val name: String,
    val totalPlays: Int,
    val songs: ImmutableList<Song>
)

@Immutable
private data class TopFolderSummary(
    val name: String,
    val totalPlays: Int,
    val songs: ImmutableList<Song>
)

@Immutable
private data class ProfileAnalyticsSnapshot(
    val mostPlayed: ImmutableList<Song>,
    val lessPlayed: ImmutableList<Song>,
    val recentlyAdded: ImmutableList<Song>,
    val topArtists: ImmutableList<TopArtistSummary>,
    val topFolders: ImmutableList<TopFolderSummary>
)

private object ProfileAnalyticsCache {
    private var lastKey: Triple<Int, Int, Int>? = null
    private var lastSnapshot: ProfileAnalyticsSnapshot? = null

    fun getOrCompute(
        libraryVersion: Int,
        historyVersion: Int,
        artistsCount: Int,
        allSongs: List<Song>,
        parsedArtists: List<ArtistItem>
    ): ProfileAnalyticsSnapshot {
        val key = Triple(libraryVersion, historyVersion, artistsCount)
        val cached = lastSnapshot
        if (lastKey == key && cached != null) return cached

        val liveSongsById = allSongs.associateBy { it.id }

        val mostPlayed = allSongs.filter { it.playCount > 0 }
            .sortedByDescending { it.playCount }
            .take(999)
            .toImmutableList()

        val lessPlayed = allSongs.sortedWith(
            compareBy<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
        ).take(999).toImmutableList()

        val recentlyAdded = allSongs.sortedByDescending { it.id }
            .take(150)
            .toImmutableList()

        val topArtists = if (parsedArtists.isNotEmpty()) {
            parsedArtists
                .filter { !it.name.equals("Unknown Artist", ignoreCase = true) && !it.name.equals("Others", ignoreCase = true) }
                .map { a ->
                    val liveSongs = a.songs.map { liveSongsById[it.id] ?: it }
                        .sortedByDescending { it.playCount }
                    TopArtistSummary(
                        name = a.name,
                        totalPlays = liveSongs.sumOf { it.playCount },
                        songs = liveSongs.toImmutableList()
                    )
                }
                .filter { it.totalPlays > 0 }
                .sortedByDescending { it.totalPlays }
                .take(5)
                .toImmutableList()
        } else {
            allSongs
                .groupBy { it.artist.ifBlank { "Unknown Artist" } }
                .filterKeys { !it.equals("Unknown Artist", ignoreCase = true) }
                .map { (name, list) ->
                    val sorted = list.sortedByDescending { it.playCount }
                    TopArtistSummary(
                        name = name,
                        totalPlays = sorted.sumOf { it.playCount },
                        songs = sorted.toImmutableList()
                    )
                }
                .filter { it.totalPlays > 0 }
                .sortedByDescending { it.totalPlays }
                .take(5)
                .toImmutableList()
        }

        val topFolders = allSongs
            .groupBy { it.folderName.ifBlank { "Music" } }
            .map { (name, list) ->
                val sorted = list.sortedByDescending { it.playCount }
                TopFolderSummary(
                    name = name,
                    totalPlays = sorted.sumOf { it.playCount },
                    songs = sorted.toImmutableList()
                )
            }
            .filter { it.totalPlays > 0 }
            .sortedByDescending { it.totalPlays }
            .take(5)
            .toImmutableList()

        return ProfileAnalyticsSnapshot(
            mostPlayed = mostPlayed,
            lessPlayed = lessPlayed,
            recentlyAdded = recentlyAdded,
            topArtists = topArtists,
            topFolders = topFolders
        ).also {
            lastKey = key
            lastSnapshot = it
        }
    }
}

@UnstableApi
@Composable
fun ProfileScreen(
    manager: MusicManager,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    onBackClick: () -> Unit,
    onSongMenuClick: (Song) -> Unit = {},
    selectedSongIds: Set<Long> = emptySet(),
    onSongLongClick: (Song) -> Unit = {},
    onToggleSongSelection: (Song) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val isSelectionMode = selectedSongIds.isNotEmpty()

    LaunchedEffect(Unit) {
        ListeningStatsManager.ensureStarted(context)
        ArtistDataManager.init(context)
        if (manager.parsedArtistsList.isEmpty() && manager.allSongs.isNotEmpty()) {
            manager.refreshArtistsInBackground()
        }
    }

    var isEditMode by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(manager.profileName) }
    var editEmail by remember { mutableStateOf(manager.profileEmail) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var showBigPicturePreview by remember { mutableStateOf(false) }
    var showStatsSummaryDialog by remember { mutableStateOf(false) }
    var selectedStatsPeriod by remember { mutableStateOf(StatsTimePeriod.WEEKLY) }
    var viewingAllType by remember { mutableStateOf<String?>(null) }
    var viewingCustomTitle by remember { mutableStateOf<String?>(null) }
    var viewingCustomSongs by remember { mutableStateOf<ImmutableList<Song>>(persistentListOf()) }

    var isBackupBusy by remember { mutableStateOf(false) }
    var backupStatusMessage by remember { mutableStateOf<String?>(null) }

    val statsPeriods = remember { StatsTimePeriod.values().toList() }

    val mostPlayedSubListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val lessPlayedSubListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val historySubListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val recentlyAddedSubListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val customGroupSubListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    BackHandler(enabled = !isSelectionMode && (viewingAllType != null || showBigPicturePreview || showStatsSummaryDialog)) {
        when {
            showStatsSummaryDialog -> showStatsSummaryDialog = false
            showBigPicturePreview -> showBigPicturePreview = false
            else -> {
                viewingAllType = null
                viewingCustomTitle = null
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pickedImageUri = uri
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && !isBackupBusy) {
            isBackupBusy = true
            backupStatusMessage = "Exporting full Melovish backup..."
            coroutineScope.launch {
                val res = MelovishBackupManager.exportFullBackup(context, manager, uri)
                isBackupBusy = false
                res.onSuccess { summary ->
                    val msg = "Exported ${summary.playlistsCount} playlists, ${summary.playCountEntries} play stats & ${summary.prefsFilesCount} settings modules."
                    backupStatusMessage = "✓ $msg"
                    Toast.makeText(context, "Backup saved!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    backupStatusMessage = "⚠ Export failed: ${err.message ?: "Unknown error"}"
                    Toast.makeText(context, "Backup failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !isBackupBusy) {
            isBackupBusy = true
            backupStatusMessage = "Restoring Melovish backup..."
            coroutineScope.launch {
                val res = MelovishBackupManager.importFullBackup(context, manager, uri)
                isBackupBusy = false
                res.onSuccess { summary ->
                    val msg = "Restored ${summary.playlistsCount} playlists, DSP effects, stats & ${summary.prefsFilesCount} settings modules. Restart app to apply all theme prefs."
                    backupStatusMessage = "✓ $msg"
                    Toast.makeText(context, "Backup restored!", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    backupStatusMessage = "⚠ Restore failed: ${err.message ?: "Invalid file"}"
                    Toast.makeText(context, "Restore failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val savedAvatarPath = manager.profileImagePath
    val existingAvatarFile by produceState<File?>(initialValue = null, key1 = savedAvatarPath) {
        value = if (savedAvatarPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                File(savedAvatarPath).takeIf { it.exists() }
            }
        }
    }
    val avatarModel: Any? = pickedImageUri ?: existingAvatarFile

    val analytics = remember(
        manager.libraryVersion,
        manager.historyVersion,
        manager.parsedArtistsList.size
    ) {
        ProfileAnalyticsCache.getOrCompute(
            libraryVersion = manager.libraryVersion,
            historyVersion = manager.historyVersion,
            artistsCount = manager.parsedArtistsList.size,
            allSongs = manager.allSongs.toList(),
            parsedArtists = manager.parsedArtistsList.toList()
        )
    }
    val mostPlayed = analytics.mostPlayed
    val lessPlayed = analytics.lessPlayed
    val recentlyAdded = analytics.recentlyAdded
    val topArtists = analytics.topArtists
    val topFolders = analytics.topFolders

    val historyList: ImmutableList<Song> = remember(manager.historyVersion, manager.historySongs.size) {
        manager.historySongs.toImmutableList()
    }

    val animatedProfileBlur by animateDpAsState(
        targetValue = if (showBigPicturePreview || showStatsSummaryDialog) 22.dp else 0.dp,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "profileBlurAnim"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = viewingAllType,
            transitionSpec = {
                val isDrillingIn = targetState != null
                if (isDrillingIn) {
                    (slideInHorizontally(animationSpec = MelovishMotion.intOffsetSpring()) { it } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(150)))
                } else {
                    (slideInHorizontally(animationSpec = MelovishMotion.intOffsetSpring()) { -it / 4 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(140)))
                }
            },
            label = "profileSubPageTransition"
        ) { activeSubType ->
            if (activeSubType != null) {
                val isMostPlayedView = activeSubType == "most_played"
                val isLessPlayedView = activeSubType == "less_played"
                val isRecentlyAddedView = activeSubType == "recently_added"
                val isCustomGroupView = activeSubType == "custom_group"

                val rawList = when {
                    isMostPlayedView -> mostPlayed
                    isLessPlayedView -> lessPlayed
                    isRecentlyAddedView -> recentlyAdded
                    isCustomGroupView -> viewingCustomSongs
                    else -> historyList
                }
                val fullList: ImmutableList<Song> = remember(rawList) {
                    if (rawList.size <= 999) rawList else rawList.take(999).toImmutableList()
                }

                val pageTitle = when {
                    isMostPlayedView -> "Most Played"
                    isLessPlayedView -> "Least Played"
                    isRecentlyAddedView -> "Recently Added"
                    isCustomGroupView -> viewingCustomTitle ?: "Tracks"
                    else -> "Recently Played"
                }

                val activeSubListState = when {
                    isMostPlayedView -> mostPlayedSubListState
                    isLessPlayedView -> lessPlayedSubListState
                    isRecentlyAddedView -> recentlyAddedSubListState
                    isCustomGroupView -> customGroupSubListState
                    else -> historySubListState
                }

                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            GlassBackButton(
                                isDark = isDark,
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    viewingAllType = null
                                    viewingCustomTitle = null
                                }
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = pageTitle,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("${fullList.size} tracks available", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        }

                        if (activeSubType == "history" && fullList.isNotEmpty()) {
                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(true)
                                    manager.clearHistory()
                                    viewingAllType = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0x1AEF4444)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.pressScale()
                            ) {
                                Text("Clear", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    if (fullList.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No tracks found.", color = Color(0xFF64748B))
                        }
                    } else {
                        LazyColumn(
                            state = activeSubListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = fullList,
                                key = { _, s -> s.id },
                                contentType = { _, _ -> "profile_expanded_song_row" }
                            ) { index, song ->
                                ProfileSongRow(
                                    song = song,
                                    manager = manager,
                                    isDark = isDark,
                                    accent = accent,
                                    showPlayCount = isMostPlayedView || isLessPlayedView,
                                    rank = if (isMostPlayedView || isLessPlayedView) index + 1 else null,
                                    customEmoji = if (isLessPlayedView) "🧊" else "🔥",
                                    customCountColor = if (isLessPlayedView) Color(0xFF38BDF8) else Color(0xFFEF4444),
                                    isSelected = song.id in selectedSongIds,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            onToggleSongSelection(song)
                                        } else {
                                            manager.playSong(song, fullList, pageTitle)
                                        }
                                    },
                                    onLongClick = { onSongLongClick(song) },
                                    onMenuClick = { onSongMenuClick(song) }
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(animatedProfileBlur)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "profile_top_bar", contentType = "header") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassBackButton(
                                isDark = isDark,
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    onBackClick()
                                }
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(text = "My Profile", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
                        }
                    }

                    // 1. Profile Info Card (Smooth Edit Expansion)
                    item(key = "profile_info_card", contentType = "user_info_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                .animateContentSize(animationSpec = MelovishMotion.intSizeSpring())
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Profile Info", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = textColor)
                                Button(
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        if (isEditMode) {
                                            manager.savePermanentProfile(editName, editEmail, pickedImageUri)
                                            isEditMode = false
                                        } else {
                                            editName = manager.profileName
                                            editEmail = manager.profileEmail
                                            isEditMode = true
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.pressScale()
                                ) {
                                    Text(if (isEditMode) "Save" else "Edit", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .pressScale(scaleDown = 0.92f)
                                        .shadow(6.dp, CircleShape, spotColor = accent)
                                        .clip(CircleShape)
                                        .background(cardBg)
                                        .border(2.dp, accent, CircleShape)
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            if (isEditMode) photoPicker.launch("image/*") else showBigPicturePreview = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarModel != null) {
                                        AsyncImage(
                                            model = avatarModel,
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

                                    if (isEditMode) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                                .border(1.5.dp, Color.White, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("📷", fontSize = 12.sp)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(18.dp))

                                if (isEditMode) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        OutlinedTextField(
                                            value = editName,
                                            onValueChange = { editName = it },
                                            label = { Text("Your Name") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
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
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = editEmail,
                                            onValueChange = { editEmail = it },
                                            label = { Text("Email (Optional)") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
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
                                    }
                                } else {
                                    Column {
                                        Text(manager.profileName, color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                        if (manager.profileEmail.isNotBlank()) {
                                            Text(manager.profileEmail, color = Color(0xFF64748B), fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Listening Stats & Streak Card (Tap to Expand Weekly/Monthly/Yearly/All-Time Frosted Dialog)
                    item(key = "profile_listening_stats", contentType = "stats_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    selectedStatsPeriod = StatsTimePeriod.WEEKLY
                                    showStatsSummaryDialog = true
                                }
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Listening Stats", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text("Tap to open full summary & share card ›", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x22F59E0B))
                                        .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = "🔥 ${ListeningStatsManager.currentStreakDays}d Streak",
                                        color = Color(0xFFF59E0B),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ProfileStatTile(
                                    label = "Today",
                                    value = ListeningStatsManager.formatDuration(ListeningStatsManager.todayListeningSec),
                                    accent = accent,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    borderBrush = glassBorderBrush,
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        selectedStatsPeriod = StatsTimePeriod.WEEKLY
                                        showStatsSummaryDialog = true
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileStatTile(
                                    label = "This Week",
                                    value = ListeningStatsManager.formatDuration(ListeningStatsManager.weekListeningSec),
                                    accent = accent,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    borderBrush = glassBorderBrush,
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        selectedStatsPeriod = StatsTimePeriod.WEEKLY
                                        showStatsSummaryDialog = true
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                ProfileStatTile(
                                    label = "All-Time",
                                    value = ListeningStatsManager.formatDuration(ListeningStatsManager.allTimeListeningSec),
                                    accent = accent,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    borderBrush = glassBorderBrush,
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        selectedStatsPeriod = StatsTimePeriod.ALL_TIME
                                        showStatsSummaryDialog = true
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Quick Timeframe Pills (Weekly • Monthly • Yearly • All-Time)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                statsPeriods.forEach { period ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(accent.copy(alpha = 0.13f))
                                            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                                            .pressScale(scaleDown = 0.94f)
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                selectedStatsPeriod = period
                                                showStatsSummaryDialog = true
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = period.label,
                                            color = accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (ListeningStatsManager.bestStreakDays > 0) {
                                Text(
                                    text = "Best listening streak: ${ListeningStatsManager.bestStreakDays} ${if (ListeningStatsManager.bestStreakDays == 1) "day" else "days"}",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // 3. Top Artists & Top Folders (Strictly by Most Played)
                    if (topArtists.isNotEmpty() || topFolders.isNotEmpty()) {
                        item(key = "profile_top_artists_folders", contentType = "top_groups_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                if (topArtists.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Top Artists", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            items(topArtists, key = { it.name }) { artist ->
                                                ProfileTopArtistPill(
                                                    artist = artist,
                                                    manager = manager,
                                                    accent = accent,
                                                    textColor = textColor,
                                                    cardBg = cardBg,
                                                    borderBrush = glassBorderBrush,
                                                    onClick = {
                                                        manager.triggerHapticFeedback(false)
                                                        viewingCustomTitle = artist.name
                                                        viewingCustomSongs = artist.songs
                                                        viewingAllType = "custom_group"
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (topFolders.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Top Folders", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(topFolders, key = { it.name }) { folder ->
                                                val folderColor = manager.getFolderColor(folder.name)
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(cardBg)
                                                        .border(1.1.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                                        .pressScale()
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            viewingCustomTitle = folder.name
                                                            viewingCustomSongs = folder.songs
                                                            viewingAllType = "custom_group"
                                                        }
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    GlassmorphicFolderIcon(folderColor = folderColor, modifier = Modifier.size(30.dp))
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column {
                                                        Text(
                                                            text = folder.name,
                                                            color = textColor,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${folder.totalPlays} ${if (folder.totalPlays == 1) "play" else "plays"}",
                                                            color = Color(0xFF64748B),
                                                            fontSize = 10.5.sp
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

                    // 4. Recently Added Strip
                    if (recentlyAdded.isNotEmpty()) {
                        item(key = "profile_recently_added", contentType = "analytics_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Recently Added", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        Text("Newest tracks on your device", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        SectionPlayPauseButton(
                                            sectionName = "Recently Added",
                                            songs = recentlyAdded,
                                            manager = manager,
                                            accent = accent
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(cardBg)
                                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                                .pressScale()
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    viewingAllType = "recently_added"
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("View all ›", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(recentlyAdded.take(12), key = { it.id }) { song ->
                                        ProfileCompactSongCard(
                                            song = song,
                                            manager = manager,
                                            accent = accent,
                                            textColor = textColor,
                                            cardBg = cardBg,
                                            borderBrush = glassBorderBrush,
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                manager.playSong(song, recentlyAdded, "Recently Added")
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Recently Played Strip
                    item(key = "profile_history", contentType = "analytics_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Recently Played", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    Text("Jump back into your recent sessions.", color = Color(0xFF64748B), fontSize = 12.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SectionPlayPauseButton(
                                        sectionName = "Recently Played",
                                        songs = historyList,
                                        manager = manager,
                                        accent = accent
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                viewingAllType = "history"
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("View all ›", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (historyList.isEmpty()) {
                                Box(modifier = Modifier.fillMaxWidth().height(76.dp), contentAlignment = Alignment.Center) {
                                    Text("No playback history yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                                }
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(historyList.take(12), key = { it.id }) { song ->
                                        ProfileCompactSongCard(
                                            song = song,
                                            manager = manager,
                                            accent = accent,
                                            textColor = textColor,
                                            cardBg = cardBg,
                                            borderBrush = glassBorderBrush,
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                manager.playSong(song, historyList, "Recently Played")
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. Most Played Card
                    item(key = "profile_most_played", contentType = "analytics_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Most Played", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text("Your all-time favorite songs.", color = Color(0xFF64748B), fontSize = 12.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SectionPlayPauseButton(
                                        sectionName = "Most Played",
                                        songs = mostPlayed,
                                        manager = manager,
                                        accent = accent
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                viewingAllType = "most_played"
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("View all ›", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (mostPlayed.isEmpty()) {
                                Box(modifier = Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                                    Text("No songs played yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    mostPlayed.take(5).forEachIndexed { index, song ->
                                        ProfileSongRow(
                                            song = song,
                                            manager = manager,
                                            isDark = isDark,
                                            accent = accent,
                                            showPlayCount = true,
                                            rank = index + 1,
                                            customEmoji = "🔥",
                                            customCountColor = Color(0xFFEF4444),
                                            isSelected = song.id in selectedSongIds,
                                            isSelectionMode = isSelectionMode,
                                            onClick = {
                                                if (isSelectionMode) {
                                                    onToggleSongSelection(song)
                                                } else {
                                                    manager.playSong(song, mostPlayed, "Most Played")
                                                }
                                            },
                                            onLongClick = { onSongLongClick(song) },
                                            onMenuClick = { onSongMenuClick(song) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 7. Least Played Card
                    item(key = "profile_less_played", contentType = "analytics_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                .padding(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Least Played", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Text("Rarely or haven’t listened songs.", color = Color(0xFF64748B), fontSize = 12.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SectionPlayPauseButton(
                                        sectionName = "Least Played",
                                        songs = lessPlayed,
                                        manager = manager,
                                        accent = accent
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                            .pressScale()
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                viewingAllType = "less_played"
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("View all ›", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            if (lessPlayed.isEmpty()) {
                                Box(modifier = Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                                    Text("No songs found in storage.", color = Color(0xFF64748B), fontSize = 13.sp)
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    lessPlayed.take(5).forEachIndexed { index, song ->
                                        ProfileSongRow(
                                            song = song,
                                            manager = manager,
                                            isDark = isDark,
                                            accent = accent,
                                            showPlayCount = true,
                                            rank = index + 1,
                                            customEmoji = "🧊",
                                            customCountColor = Color(0xFF38BDF8),
                                            isSelected = song.id in selectedSongIds,
                                            isSelectionMode = isSelectionMode,
                                            onClick = {
                                                if (isSelectionMode) {
                                                    onToggleSongSelection(song)
                                                } else {
                                                    manager.playSong(song, lessPlayed, "Least Played")
                                                }
                                            },
                                            onLongClick = { onSongLongClick(song) },
                                            onMenuClick = { onSongMenuClick(song) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 8. 1-Tap Local Backup & Restore (Full JSON)
                    item(key = "profile_backup_card", contentType = "backup_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(24.dp))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column {
                                Text("Local Backup & Restore", color = textColor, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Saves playlists, play counts, stats & streak, artist rules, DSP & EQ curves, themes, folder colours & all preferences into one JSON file.",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.sp
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        manager.triggerHapticFeedback(true)
                                        exportBackupLauncher.launch(MelovishBackupManager.defaultBackupFileName())
                                    },
                                    enabled = !isBackupBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(46.dp).pressScale()
                                ) {
                                    Text(
                                        text = if (isBackupBusy) "Working..." else "Export JSON",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(cardBg)
                                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(14.dp))
                                        .pressScale(enabled = !isBackupBusy)
                                        .clickable(enabled = !isBackupBusy) {
                                            manager.triggerHapticFeedback(true)
                                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Restore JSON",
                                        color = textColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (!backupStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = backupStatusMessage!!,
                                    color = if (backupStatusMessage!!.startsWith("✓")) accent else Color(0xFFEF4444),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showBigPicturePreview) {
            AnimatedCenterDialog(
                manager = manager,
                onDismiss = { showBigPicturePreview = false }
            ) {
                Box(
                    modifier = Modifier
                        .size(320.dp)
                        .shadow(16.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(manager.getCurrentDialogColor())
                        .border(1.5.dp, manager.getGlassBorderBrush(), RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarModel != null) {
                        AsyncImage(
                            model = avatarModel,
                            contentDescription = "Big Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        DefaultProfileAvatar(
                            modifier = Modifier.size(240.dp),
                            backgroundColor = Color.Transparent
                        )
                    }
                }
            }
        }

        if (showStatsSummaryDialog) {
            ListeningStatsSummaryDialog(
                manager = manager,
                initialPeriod = selectedStatsPeriod,
                onDismiss = { showStatsSummaryDialog = false }
            )
        }
    }
}

@UnstableApi
@Composable
private fun SectionPlayPauseButton(
    sectionName: String,
    songs: ImmutableList<Song>,
    manager: MusicManager,
    accent: Color
) {
    if (songs.isEmpty()) return
    val isThisSectionActive = manager.currentSectionName == sectionName &&
        manager.currentSong != null &&
        songs.any { it.id == manager.currentSong?.id }
    val isThisSectionPlaying = isThisSectionActive && manager.isPlaying

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent)
            .bounceClick {
                manager.triggerHapticFeedback(false)
                if (isThisSectionActive) {
                    manager.togglePlayPause()
                } else {
                    manager.playSong(songs.first(), songs, sectionName)
                }
            }
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = if (isThisSectionPlaying) "⏸ Pause" else "▶ Play",
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun ProfileStatTile(
    label: String,
    value: String,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderBrush, RoundedCornerShape(16.dp))
            .pressScale(scaleDown = 0.96f)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = accent,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@UnstableApi
@Composable
private fun ProfileTopArtistPill(
    artist: TopArtistSummary,
    manager: MusicManager,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    onClick: () -> Unit
) {
    val customImgPath = ArtistDataManager.customArtistImages[artist.name]
    val existingCustomFile by produceState<File?>(initialValue = null, key1 = customImgPath) {
        value = if (customImgPath.isNullOrBlank()) null
        else withContext(Dispatchers.IO) { File(customImgPath).takeIf { it.exists() } }
    }
    val firstSong = artist.songs.firstOrNull()
    var artBmp by remember(firstSong?.id, customImgPath) {
        mutableStateOf(if (customImgPath == null && firstSong != null) manager.getCachedAlbumArt(firstSong.id) else null)
    }
    LaunchedEffect(firstSong?.id, customImgPath) {
        if (customImgPath == null && firstSong != null && (artBmp == null || artBmp?.isRecycled == true)) {
            artBmp = manager.loadAlbumArtAsync(firstSong)
        }
    }
    val safeBmp = artBmp?.takeIf { !it.isRecycled }

    Column(
        modifier = Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderBrush, RoundedCornerShape(16.dp))
            .pressScale()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
                .border(1.4.dp, accent.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (existingCustomFile != null) {
                AsyncImage(
                    model = existingCustomFile,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (safeBmp != null) {
                Image(
                    bitmap = safeBmp.asImageBitmap(),
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("🎙️", fontSize = 20.sp)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = artist.name,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${artist.totalPlays} ${if (artist.totalPlays == 1) "play" else "plays"}",
            color = Color(0xFF64748B),
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@UnstableApi
@Composable
private fun ProfileCompactSongCard(
    song: Song,
    manager: MusicManager,
    accent: Color,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    onClick: () -> Unit
) {
    val isPlayingThis = manager.currentSong?.id == song.id
    var artBmp by remember(song.id) { mutableStateOf(manager.getCachedAlbumArt(song.id)) }
    LaunchedEffect(song.id) {
        if (artBmp == null || artBmp?.isRecycled == true) {
            artBmp = manager.loadAlbumArtAsync(song)
        }
    }
    val safeBmp = artBmp?.takeIf { !it.isRecycled }
    val activeBorder = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val animatedCardBg by animateColorAsState(
        targetValue = if (isPlayingThis) accent.copy(alpha = 0.14f) else cardBg,
        animationSpec = MelovishMotion.effectSpring(),
        label = "compactSongBg_${song.id}"
    )

    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(animatedCardBg)
            .border(1.1.dp, if (isPlayingThis) activeBorder else borderBrush, RoundedCornerShape(16.dp))
            .pressScale()
            .clickable(onClick = onClick)
            .padding(9.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(94.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (safeBmp != null) {
                Image(
                    bitmap = safeBmp.asImageBitmap(),
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("🎵", fontSize = 26.sp)
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = song.title,
            color = if (isPlayingThis) accent else textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist.ifBlank { "Unknown Artist" },
            color = Color(0xFF64748B),
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ProfileSongRow(
    song: Song,
    manager: MusicManager,
    isDark: Boolean,
    accent: Color,
    showPlayCount: Boolean,
    rank: Int? = null,
    customEmoji: String = "🔥",
    customCountColor: Color = Color(0xFFEF4444),
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onMenuClick: (() -> Unit)? = null
) {
    val isPlayingThis = manager.currentSong?.id == song.id
    val textColor by animateColorAsState(
        targetValue = if (isSelected || isPlayingThis) accent else manager.getCurrentTextColor(),
        animationSpec = MelovishMotion.effectSpring(),
        label = "profileRowText_${song.id}"
    )
    val cardBg by animateColorAsState(
        targetValue = when {
            isSelected -> accent.copy(alpha = 0.20f)
            isPlayingThis -> accent.copy(alpha = 0.12f)
            else -> manager.getCurrentSurfaceColor()
        },
        animationSpec = MelovishMotion.effectSpring(),
        label = "profileRowBg_${song.id}"
    )
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val glassBorderBrush = if (isSelected || isPlayingThis) accentBorderBrush else manager.getGlassBorderBrush()
    var albumArtBitmap by remember(song.id) { mutableStateOf(manager.getCachedAlbumArt(song.id)) }

    LaunchedEffect(song.id) {
        if (albumArtBitmap == null || albumArtBitmap?.isRecycled == true) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(14.dp))
            .pressScale()
            .combinedClickable(
                onClick = {
                    manager.triggerHapticFeedback(false)
                    onClick()
                },
                onLongClick = {
                    manager.triggerHapticFeedback(true)
                    onLongClick()
                }
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            Text(
                text = "#$rank",
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.width(30.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (safeBmp != null) {
                Image(
                    bitmap = safeBmp.asImageBitmap(),
                    contentDescription = "Art",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("🎵", fontSize = 20.sp)
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = textColor,
                fontSize = 14.sp,
                fontWeight = if (isPlayingThis || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (song.artist.isNotBlank()) song.artist else "Unknown Artist",
                color = Color(0xFF64748B),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isSelectionMode) {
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
            } else if (showPlayCount) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(customEmoji, fontSize = 12.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${song.playCount}",
                        color = customCountColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                Text(
                    text = formatTime(song.duration),
                    color = Color(0xFF64748B),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            if (onMenuClick != null) {
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .bounceClick {
                            manager.triggerHapticFeedback(false)
                            onMenuClick()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("⋮", color = manager.getCurrentTextColor(), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

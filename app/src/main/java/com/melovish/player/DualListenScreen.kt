package com.melovish.player

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.util.Locale
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun DualListenScreen(
    manager: MusicManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val dynamicBg = manager.getCurrentBackgroundColor()
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    val leftAccent = accent
    val rightAccent = remember(accent) { Color(0xFF10B981) }

    LaunchedEffect(Unit) {
        DualListenEngine.ensureInitialized(context)
        if (manager.isPlaying) {
            manager.togglePlayPause()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            DualListenEngine.releaseAll()
        }
    }

    var pickerTargetDeck by remember { mutableStateOf<DualDeckController?>(null) }
    var pickerTitle by remember { mutableStateOf("") }

    val topDeck = DualListenEngine.topDeck
    val bottomDeck = DualListenEngine.bottomDeck

    val topFlipRotation by animateFloatAsState(
        targetValue = if (DualListenEngine.isTopDeckFlipped) 180f else 0f,
        animationSpec = spring(stiffness = 320f, dampingRatio = 0.80f),
        label = "topDeckFlip"
    )

    val isAnyModalOpen = pickerTargetDeck != null
    val animatedBlur by animateDpAsState(
        targetValue = if (isAnyModalOpen) 28.dp else 0.dp,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "dualRootBlur"
    )

    // Full-screen edge-to-edge Dialog (same pattern as AudioStudioScreen)
    Dialog(
        onDismissRequest = {
            if (pickerTargetDeck != null) {
                pickerTargetDeck = null
            } else {
                DualListenEngine.releaseAll()
                onBack()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { win ->
                win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                win.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                win.setDimAmount(0f)
                win.addFlags(
                    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                )

                val lp = win.attributes
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    lp.fitInsetsTypes = 0
                    lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                win.attributes = lp

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    win.isStatusBarContrastEnforced = false
                    win.isNavigationBarContrastEnforced = false
                }
                @Suppress("DEPRECATION")
                win.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                win.navigationBarColor = android.graphics.Color.TRANSPARENT
                WindowCompat.setDecorFitsSystemWindows(win, false)

                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = !isDark && !isAnyModalOpen
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dynamicBg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .blur(animatedBlur)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        GlassBackButton(
                            isDark = isDark,
                            onClick = {
                                manager.triggerHapticFeedback(false)
                                DualListenEngine.releaseAll()
                                onBack()
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Friend Mode", color = textColor, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Split L & R earbuds • 2 independent songs", color = Color(0xFF64748B), fontSize = 11.5.sp)
                        }
                    }
                }

                if (topDeck != null && bottomDeck != null) {
                    val topAccent = if (topDeck.channel == EarbudChannel.LEFT) leftAccent else rightAccent
                    DualEarbudDeckCard(
                        deck = topDeck,
                        deckOwnerLabel = "Friend",
                        deckAccent = topAccent,
                        manager = manager,
                        isDark = isDark,
                        onPickMusic = {
                            manager.triggerHapticFeedback(false)
                            pickerTitle = if (topDeck.channel == EarbudChannel.LEFT) "Pick Music — Left Earbud" else "Pick Music — Right Earbud"
                            pickerTargetDeck = topDeck
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .graphicsLayer { rotationZ = topFlipRotation }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isFlipped = DualListenEngine.isTopDeckFlipped
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isFlipped) accent.copy(alpha = 0.20f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isFlipped) Brush.linearGradient(listOf(accent, accent)) else glassBorderBrush,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    DualListenEngine.isTopDeckFlipped = !DualListenEngine.isTopDeckFlipped
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isFlipped) "↻ Unflip Top" else "↻ Flip Top 180°",
                                color = if (isFlipped) accent else textColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        val anyPlaying = topDeck.isPlaying || bottomDeck.isPlaying
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent)
                                .clickable {
                                    manager.triggerHapticFeedback(true)
                                    if (manager.isPlaying) manager.togglePlayPause()
                                    DualListenEngine.togglePlayPauseBoth()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (anyPlaying) "⏸ Pause Both" else "▶ Play Both",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Transparent)
                                .border(1.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                .clickable {
                                    manager.triggerHapticFeedback(true)
                                    DualListenEngine.swapChannels()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "⇄ Swap L / R",
                                color = textColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    val bottomAccent = if (bottomDeck.channel == EarbudChannel.LEFT) leftAccent else rightAccent
                    DualEarbudDeckCard(
                        deck = bottomDeck,
                        deckOwnerLabel = "You",
                        deckAccent = bottomAccent,
                        manager = manager,
                        isDark = isDark,
                        onPickMusic = {
                            manager.triggerHapticFeedback(false)
                            pickerTitle = if (bottomDeck.channel == EarbudChannel.LEFT) "Pick Music — Left Earbud" else "Pick Music — Right Earbud"
                            pickerTargetDeck = bottomDeck
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Edge-to-edge continuous scrim (covers status bar seamlessly, identical to AudioStudioScreen)
            AnimatedVisibility(
                visible = isAnyModalOpen,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.zIndex(100f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isDark) Color(0x77000000) else Color(0x4D000000))
                )
            }

            if (pickerTargetDeck != null) {
                val target = pickerTargetDeck!!
                Box(modifier = Modifier.fillMaxSize().zIndex(200f)) {
                    DualDeckMusicPickerModal(
                        title = pickerTitle,
                        manager = manager,
                        isDark = isDark,
                        onDismiss = { pickerTargetDeck = null },
                        onSelectSongs = { songs, startSong, label, shuffle ->
                            if (manager.isPlaying) manager.togglePlayPause()
                            target.loadAndPlay(
                                songs = songs,
                                startSong = startSong,
                                label = label,
                                shuffle = shuffle
                            )
                            pickerTargetDeck = null
                        }
                    )
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun DualEarbudDeckCard(
    deck: DualDeckController,
    deckOwnerLabel: String,
    deckAccent: Color,
    manager: MusicManager,
    isDark: Boolean,
    onPickMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val song = deck.currentSong

    var artBmp by remember(song?.id) {
        mutableStateOf(song?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(song?.id) {
        if (song != null && artBmp == null) {
            artBmp = manager.loadAlbumArtAsync(song)
        }
    }

    val playBtnCorner by animateDpAsState(
        targetValue = if (deck.isPlaying) 14.dp else 24.dp,
        animationSpec = spring(stiffness = 450f, dampingRatio = 0.74f),
        label = "deckPlayCorner"
    )

    val channelTag = if (deck.channel == EarbudChannel.LEFT) "L • LEFT EARBUD" else "R • RIGHT EARBUD"

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(cardBg)
            .border(
                width = 1.4.dp,
                brush = Brush.linearGradient(
                    listOf(deckAccent.copy(alpha = 0.65f), Color.White.copy(alpha = 0.16f))
                ),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(deckAccent.copy(alpha = 0.20f))
                        .border(1.dp, deckAccent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "$channelTag ($deckOwnerLabel)",
                        color = deckAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = deck.sourceLabel,
                    color = Color(0xFF64748B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(deckAccent)
                    .clickable { onPickMusic() }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("Pick Music", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (song == null) onPickMusic() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color(0xFF1E293B))
                    .border(1.dp, deckAccent.copy(alpha = 0.45f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (artBmp != null) {
                    Image(
                        bitmap = artBmp!!.asImageBitmap(),
                        contentDescription = "Cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("🎧", fontSize = 22.sp)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song?.title ?: "No track selected",
                    color = textColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (song != null) {
                        "${if (song.artist.isNotBlank()) song.artist else "Unknown Artist"} • ${deck.queue.size} in queue"
                    } else {
                        "Tap 'Pick Music' to choose a folder, playlist, or song"
                    },
                    color = Color(0xFF64748B),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (deck.isPlaying) {
                Spacer(modifier = Modifier.width(8.dp))
                LiveAudioWaveEqualizer(isAnimating = true, accentColor = deckAccent)
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            val dur = deck.duration.coerceAtLeast(1L)
            MelovishPillSlider(
                value = deck.currentPosition.coerceIn(0L, dur).toFloat(),
                valueRange = 0f..dur.toFloat(),
                onValueChange = { pos ->
                    deck.seekTo(pos.toLong())
                },
                accent = deckAccent,
                isDark = isDark,
                enabled = song != null,
                dotCount = 8,
                modifier = Modifier.height(24.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTime(deck.currentPosition), color = Color(0xFF64748B), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Text(formatTime(deck.duration), color = Color(0xFF64748B), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RepeatControlIcon(
                repeatMode = if (deck.isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF,
                tint = if (deck.isRepeatOne) deckAccent else textColor,
                modifier = Modifier
                    .size(22.dp)
                    .bounceClick {
                        manager.triggerHapticFeedback(false)
                        deck.toggleRepeatOne()
                    }
            )

            PreviousControlIcon(
                tint = textColor,
                modifier = Modifier
                    .size(24.dp)
                    .bounceClick {
                        manager.triggerHapticFeedback(false)
                        deck.playPrevious()
                    }
            )

            val shape = RoundedCornerShape(playBtnCorner)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .bounceClick(scaleDown = 0.88f) {
                        manager.triggerHapticFeedback(true)
                        if (song == null) {
                            onPickMusic()
                        } else {
                            if (manager.isPlaying) manager.togglePlayPause()
                            deck.togglePlayPause()
                        }
                    }
                    .shadow(6.dp, shape, spotColor = deckAccent)
                    .clip(shape)
                    .background(deckAccent),
                contentAlignment = Alignment.Center
            ) {
                if (deck.isPlaying) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(modifier = Modifier.size(4.5.dp, 18.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                        Box(modifier = Modifier.size(4.5.dp, 18.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                    }
                } else {
                    Canvas(modifier = Modifier.size(18.dp).offset(x = 1.5.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.18f, size.height * 0.12f)
                            lineTo(size.width * 0.88f, size.height * 0.50f)
                            lineTo(size.width * 0.18f, size.height * 0.88f)
                            close()
                        }
                        drawPath(path, color = Color.White)
                    }
                }
            }

            NextControlIcon(
                tint = textColor,
                modifier = Modifier
                    .size(24.dp)
                    .bounceClick {
                        manager.triggerHapticFeedback(false)
                        deck.playNext()
                    }
            )

            ShuffleControlIcon(
                isShuffleOn = deck.isShuffleOn,
                tint = if (deck.isShuffleOn) deckAccent else textColor,
                modifier = Modifier
                    .size(22.dp)
                    .bounceClick {
                        manager.triggerHapticFeedback(false)
                        deck.toggleShuffle()
                    }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (deck.volume <= 0.01f) "🔇" else "🔊",
                fontSize = 14.sp,
                modifier = Modifier.clickable {
                    manager.triggerHapticFeedback(false)
                    deck.updateVolume(if (deck.volume > 0.01f) 0f else 0.85f)
                }
            )
            Spacer(modifier = Modifier.width(6.dp))
            MelovishPillSlider(
                value = deck.volume,
                valueRange = 0f..1f,
                onValueChange = { v -> deck.updateVolume(v) },
                accent = deckAccent,
                isDark = isDark,
                dotCount = 8,
                modifier = Modifier.weight(1f).height(24.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${(deck.volume * 100).roundToInt()}%",
                color = deckAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(34.dp)
            )
        }
    }
}

@UnstableApi
@Composable
private fun DualDeckMusicPickerModal(
    title: String,
    manager: MusicManager,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onSelectSongs: (songs: List<Song>, startSong: Song, label: String, shuffle: Boolean) -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var openedFolder by remember { mutableStateOf<String?>(null) }
    var openedPlaylist by remember { mutableStateOf<Playlist?>(null) }

    val folders = remember(manager.allSongs.size) {
        manager.allSongs.groupBy { it.folderName }
            .toList()
            .sortedBy { it.first.lowercase(Locale.getDefault()) }
    }

    val songLookup = remember(manager.allSongs.size) {
        manager.allSongs.associateBy { it.id }
    }

    val filteredAllSongs = remember(searchQuery, manager.allSongs.size) {
        val q = searchQuery.trim()
        val base = manager.getSortedSongs()
        if (q.isEmpty()) base
        else base.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.folderName.contains(q, ignoreCase = true)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .imePadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (openedFolder != null || openedPlaylist != null) {
                            GlassBackButton(
                                isDark = isDark,
                                onClick = {
                                    openedFolder = null
                                    openedPlaylist = null
                                }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = openedFolder ?: openedPlaylist?.name ?: title,
                            color = textColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "✕",
                        color = Color(0xFF64748B),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onDismiss() }.padding(6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (openedFolder == null && openedPlaylist == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Folders", 1 to "Playlists", 2 to "All Songs").forEach { (idx, label) ->
                            val isSel = selectedTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) accent else Color.Transparent)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        selectedTab = idx
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (isSel) Color.White else textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                when {
                    openedFolder != null -> {
                        val folderSongs = remember(openedFolder, manager.allSongs.size) {
                            manager.allSongs
                                .filter { it.folderName == openedFolder }
                                .sortedBy { it.title.lowercase(Locale.getDefault()) }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (folderSongs.isNotEmpty()) {
                                        onSelectSongs(folderSongs, folderSongs.first(), openedFolder!!, false)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("▶ Play Folder", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    if (folderSongs.isNotEmpty()) {
                                        onSelectSongs(folderSongs, folderSongs.random(), openedFolder!!, true)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.2.dp, glassBorderBrush),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("🔀 Shuffle Folder", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(folderSongs, key = { it.id }) { song ->
                                PickerSongRow(
                                    song = song,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    glassBorderBrush = glassBorderBrush,
                                    accent = accent,
                                    onClick = { onSelectSongs(folderSongs, song, openedFolder!!, false) }
                                )
                            }
                        }
                    }

                    openedPlaylist != null -> {
                        val pl = openedPlaylist!!
                        val plSongs = remember(pl.songIds, songLookup) {
                            pl.songIds.mapNotNull { songLookup[it] }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (plSongs.isNotEmpty()) {
                                        onSelectSongs(plSongs, plSongs.first(), pl.name, false)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("▶ Play Playlist", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    if (plSongs.isNotEmpty()) {
                                        onSelectSongs(plSongs, plSongs.random(), pl.name, true)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.2.dp, glassBorderBrush),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("🔀 Shuffle", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(plSongs, key = { it.id }) { song ->
                                PickerSongRow(
                                    song = song,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    glassBorderBrush = glassBorderBrush,
                                    accent = accent,
                                    onClick = { onSelectSongs(plSongs, song, pl.name, false) }
                                )
                            }
                        }
                    }

                    selectedTab == 0 -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(folders, key = { it.first }) { (folderName, songsInFolder) ->
                                val fColor = manager.getFolderColor(folderName)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(cardBg)
                                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                        .clickable { openedFolder = folderName }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(34.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(folderName, color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${songsInFolder.size} songs • Tap to browse", color = Color(0xFF64748B), fontSize = 11.5.sp)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(accent.copy(alpha = 0.16f))
                                            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                            .clickable {
                                                val sorted = songsInFolder.sortedBy { it.title.lowercase(Locale.getDefault()) }
                                                if (sorted.isNotEmpty()) {
                                                    onSelectSongs(sorted, sorted.first(), folderName, false)
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("▶ Play", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    selectedTab == 1 -> {
                        if (manager.customPlaylists.isEmpty()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No playlists created yet.", color = Color(0xFF64748B), fontSize = 13.sp)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                items(manager.customPlaylists, key = { it.id }) { pl ->
                                    val plSongs = pl.songIds.mapNotNull { songLookup[it] }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                            .clickable { openedPlaylist = pl }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            GlassmorphicFolderIcon(folderColor = Color(pl.iconColorHex), modifier = Modifier.size(34.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(pl.name, color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${plSongs.size} songs • Tap to browse", color = Color(0xFF64748B), fontSize = 11.5.sp)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(accent.copy(alpha = 0.16f))
                                                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    if (plSongs.isNotEmpty()) {
                                                        onSelectSongs(plSongs, plSongs.first(), pl.name, false)
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("▶ Play", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search songs, artists, or folders...", color = Color(0xFF64748B)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = textColor,
                                unfocusedTextColor = textColor,
                                focusedContainerColor = cardBg,
                                unfocusedContainerColor = cardBg,
                                focusedBorderColor = accent,
                                unfocusedBorderColor = manager.getCurrentBorderColor(),
                                cursorColor = accent
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(filteredAllSongs, key = { it.id }) { song ->
                                PickerSongRow(
                                    song = song,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    glassBorderBrush = glassBorderBrush,
                                    accent = accent,
                                    onClick = { onSelectSongs(filteredAllSongs, song, "All Songs", false) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerSongRow(
    song: Song,
    textColor: Color,
    cardBg: Color,
    glassBorderBrush: Brush,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.1.dp, glassBorderBrush, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${if (song.artist.isNotBlank()) song.artist else "Unknown"} • ${song.folderName}",
                color = Color(0xFF64748B),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatTime(song.duration),
            color = accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

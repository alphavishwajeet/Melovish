package com.melovish.player

import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// Hoisted shapes & static brushes (zero per-frame / per-recomposition allocations)
private val DualSheetShapeTop28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val DualCardShape26 = RoundedCornerShape(26.dp)
private val DualCardShape24 = RoundedCornerShape(24.dp)
private val DualCardShape22 = RoundedCornerShape(22.dp)
private val DualPillShape20 = RoundedCornerShape(20.dp)
private val DualCardShape16 = RoundedCornerShape(16.dp)
private val DualCardShape14 = RoundedCornerShape(14.dp)
private val DualThumbShape13 = RoundedCornerShape(13.dp)
private val DualBtnShape12 = RoundedCornerShape(12.dp)
private val DualPillShape10 = RoundedCornerShape(10.dp)
private val DualBadgeShape6 = RoundedCornerShape(6.dp)
private val DualBarShape3 = RoundedCornerShape(3.dp)
private val DualBarShape2 = RoundedCornerShape(2.dp)

private val DualArtBorderBrush42 = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f))
)
private val DualMiniArtBorderBrush35 = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.12f))
)
private val DualVolumeBorderBrush22 = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.10f))
)
private val DualArtScrimBrush = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.44f),
        Color.Black.copy(alpha = 0.60f),
        Color.Black.copy(alpha = 0.78f)
    )
)

private enum class DualFocusMode {
    SPLIT, TOP_EXPANDED, BOTTOM_EXPANDED
}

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
    val rightAccent = remember { Color(0xFF10B981) }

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
    var pickerHasSubView by remember { mutableStateOf(false) }
    var pickerStepBackSignal by remember { mutableIntStateOf(0) }
    var focusMode by remember { mutableStateOf(DualFocusMode.SPLIT) }

    val topDeck = DualListenEngine.topDeck
    val bottomDeck = DualListenEngine.bottomDeck

    // Un-delegated State<Float> read inside graphicsLayer -> zero recomposition during 180° Friend-flip
    val topFlipRotationState = animateFloatAsState(
        targetValue = if (DualListenEngine.isTopDeckFlipped) 180f else 0f,
        animationSpec = spring(stiffness = 320f, dampingRatio = 0.80f),
        label = "topDeckFlip"
    )

    val isAnyModalOpen = pickerTargetDeck != null
    val dualBlurTracker = remember { ModalBlurTracker() }

    Dialog(
        onDismissRequest = {
            if (pickerTargetDeck != null) {
                if (pickerHasSubView) {
                    pickerStepBackSignal++
                } else {
                    pickerTargetDeck = null
                }
            } else if (focusMode != DualFocusMode.SPLIT) {
                focusMode = DualFocusMode.SPLIT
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
            // Conditional zero-overhead blur host synced 1:1 with picker drag-to-dismiss
            ModalBlurHostBox(
                tracker = dualBlurTracker,
                hasFallbackModal = isAnyModalOpen,
                maxBlur = 28.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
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
                                Text("Independent L & R earbuds", color = Color(0xFF64748B), fontSize = 11.5.sp)
                            }
                        }

                        if (focusMode != DualFocusMode.SPLIT) {
                            Box(
                                modifier = Modifier
                                    .clip(DualCardShape14)
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, DualCardShape14)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        focusMode = DualFocusMode.SPLIT
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Split 50/50",
                                    color = accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (topDeck != null && bottomDeck != null) {
                        val topAccent = if (topDeck.channel == EarbudChannel.LEFT) leftAccent else rightAccent
                        val bottomAccent = if (bottomDeck.channel == EarbudChannel.LEFT) leftAccent else rightAccent

                        val topModifier = if (focusMode == DualFocusMode.BOTTOM_EXPANDED) {
                            Modifier
                                .fillMaxWidth()
                                .height(74.dp)
                                .animateContentSize(spring(stiffness = 380f, dampingRatio = 0.82f))
                                .graphicsLayer { rotationZ = topFlipRotationState.value }
                        } else {
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .animateContentSize(spring(stiffness = 380f, dampingRatio = 0.82f))
                                .graphicsLayer { rotationZ = topFlipRotationState.value }
                        }

                        if (focusMode == DualFocusMode.BOTTOM_EXPANDED) {
                            DualCompactMiniDeck(
                                deck = topDeck,
                                deckOwnerLabel = "Friend",
                                deckAccent = topAccent,
                                manager = manager,
                                isDark = isDark,
                                onExpandOrSplit = {
                                    manager.triggerHapticFeedback(false)
                                    focusMode = DualFocusMode.SPLIT
                                },
                                onPickMusic = {
                                    manager.triggerHapticFeedback(false)
                                    pickerTitle = if (topDeck.channel == EarbudChannel.LEFT) "Pick Music — Left Earbud" else "Pick Music — Right Earbud"
                                    pickerHasSubView = false
                                    pickerTargetDeck = topDeck
                                },
                                modifier = topModifier
                            )
                        } else {
                            DualEarbudDeckCard(
                                deck = topDeck,
                                deckOwnerLabel = "Friend",
                                deckAccent = topAccent,
                                manager = manager,
                                isDark = isDark,
                                isExpanded = focusMode == DualFocusMode.TOP_EXPANDED,
                                onToggleExpand = {
                                    manager.triggerHapticFeedback(false)
                                    focusMode = if (focusMode == DualFocusMode.TOP_EXPANDED) {
                                        DualFocusMode.SPLIT
                                    } else {
                                        DualFocusMode.TOP_EXPANDED
                                    }
                                },
                                onPickMusic = {
                                    manager.triggerHapticFeedback(false)
                                    pickerTitle = if (topDeck.channel == EarbudChannel.LEFT) "Pick Music — Left Earbud" else "Pick Music — Right Earbud"
                                    pickerHasSubView = false
                                    pickerTargetDeck = topDeck
                                },
                                modifier = topModifier
                            )
                        }

                        DualCenterBridgeBar(
                            topDeck = topDeck,
                            bottomDeck = bottomDeck,
                            leftAccent = leftAccent,
                            rightAccent = rightAccent,
                            manager = manager,
                            onToggleFlip = {
                                manager.triggerHapticFeedback(false)
                                DualListenEngine.isTopDeckFlipped = !DualListenEngine.isTopDeckFlipped
                            },
                            onTogglePlayBoth = {
                                manager.triggerHapticFeedback(true)
                                if (manager.isPlaying) manager.togglePlayPause()
                                DualListenEngine.togglePlayPauseBoth()
                            },
                            onSwapChannels = {
                                manager.triggerHapticFeedback(true)
                                DualListenEngine.swapChannels()
                            }
                        )

                        val bottomModifier = if (focusMode == DualFocusMode.TOP_EXPANDED) {
                            Modifier
                                .fillMaxWidth()
                                .height(74.dp)
                                .animateContentSize(spring(stiffness = 380f, dampingRatio = 0.82f))
                        } else {
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .animateContentSize(spring(stiffness = 380f, dampingRatio = 0.82f))
                        }

                        if (focusMode == DualFocusMode.TOP_EXPANDED) {
                            DualCompactMiniDeck(
                                deck = bottomDeck,
                                deckOwnerLabel = "You",
                                deckAccent = bottomAccent,
                                manager = manager,
                                isDark = isDark,
                                onExpandOrSplit = {
                                    manager.triggerHapticFeedback(false)
                                    focusMode = DualFocusMode.SPLIT
                                },
                                onPickMusic = {
                                    manager.triggerHapticFeedback(false)
                                    pickerTitle = if (bottomDeck.channel == EarbudChannel.LEFT) "Pick Music — Left Earbud" else "Pick Music — Right Earbud"
                                    pickerHasSubView = false
                                    pickerTargetDeck = bottomDeck
                                },
                                modifier = bottomModifier
                            )
                        } else {
                            DualEarbudDeckCard(
                                deck = bottomDeck,
                                deckOwnerLabel = "You",
                                deckAccent = bottomAccent,
                                manager = manager,
                                isDark = isDark,
                                isExpanded = focusMode == DualFocusMode.BOTTOM_EXPANDED,
                                onToggleExpand = {
                                    manager.triggerHapticFeedback(false)
                                    focusMode = if (focusMode == DualFocusMode.BOTTOM_EXPANDED) {
                                        DualFocusMode.SPLIT
                                    } else {
                                        DualFocusMode.BOTTOM_EXPANDED
                                    }
                                },
                                onPickMusic = {
                                    manager.triggerHapticFeedback(false)
                                    pickerTitle = if (bottomDeck.channel == EarbudChannel.LEFT) "Pick Music — Left Earbud" else "Pick Music — Right Earbud"
                                    pickerHasSubView = false
                                    pickerTargetDeck = bottomDeck
                                },
                                modifier = bottomModifier
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }

            CompositionLocalProvider(LocalModalBlurTracker provides dualBlurTracker) {
                if (pickerTargetDeck != null) {
                    val target = pickerTargetDeck!!
                    Box(modifier = Modifier.fillMaxSize().zIndex(200f)) {
                        DualDeckMusicPickerModal(
                            title = pickerTitle,
                            manager = manager,
                            isDark = isDark,
                            stepBackSignal = pickerStepBackSignal,
                            onSubViewStateChange = { pickerHasSubView = it },
                            onDismiss = {
                                pickerHasSubView = false
                                pickerTargetDeck = null
                            },
                            onSelectSongs = { songs, startSong, label, shuffle ->
                                if (manager.isPlaying) manager.togglePlayPause()
                                target.loadAndPlay(
                                    songs = songs,
                                    startSong = startSong,
                                    label = label,
                                    shuffle = shuffle
                                )
                                pickerHasSubView = false
                                pickerTargetDeck = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun DualCenterBridgeBar(
    topDeck: DualDeckController,
    bottomDeck: DualDeckController,
    leftAccent: Color,
    rightAccent: Color,
    manager: MusicManager,
    onToggleFlip: () -> Unit,
    onTogglePlayBoth: () -> Unit,
    onSwapChannels: () -> Unit
) {
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val textColor = manager.getCurrentTextColor()
    val isFlipped = DualListenEngine.isTopDeckFlipped
    val anyPlaying = topDeck.isPlaying || bottomDeck.isPlaying
    val flippedBorderBrush = remember(leftAccent) { Brush.linearGradient(listOf(leftAccent, leftAccent)) }
    val bridgeGradientBrush = remember(leftAccent, rightAccent) {
        Brush.horizontalGradient(listOf(leftAccent, rightAccent))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DualCardShape24)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, DualCardShape24)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .bounceClick(scaleDown = 0.88f) { onToggleFlip() }
                .clip(CircleShape)
                .background(if (isFlipped) leftAccent.copy(alpha = 0.20f) else Color.Transparent)
                .border(
                    width = 1.2.dp,
                    brush = if (isFlipped) flippedBorderBrush else glassBorderBrush,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            FlipRotateIcon(
                tint = if (isFlipped) leftAccent else textColor,
                modifier = Modifier.size(19.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .bounceClick(scaleDown = 0.94f) { onTogglePlayBoth() }
                .shadow(8.dp, DualPillShape20, spotColor = leftAccent.copy(alpha = 0.45f))
                .clip(DualPillShape20)
                .background(bridgeGradientBrush)
                .border(1.dp, Color.White.copy(alpha = 0.28f), DualPillShape20),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (anyPlaying) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.size(3.5.dp, 12.dp).clip(DualBarShape2).background(Color.White))
                        Box(modifier = Modifier.size(3.5.dp, 12.dp).clip(DualBarShape2).background(Color.White))
                    }
                    Text("Pause Both", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                } else {
                    PlayTriangleVector(tint = Color.White, modifier = Modifier.size(12.dp))
                    Text("Play Both", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .bounceClick(scaleDown = 0.88f) { onSwapChannels() }
                .clip(CircleShape)
                .background(Color.Transparent)
                .border(1.2.dp, glassBorderBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SwapChannelsIcon(
                tint = textColor,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

// Isolated leaf backdrop so playback/accent recompositions never re-invalidate the GPU blur node
@Composable
private fun DualDeckBlurredBackdrop(
    artBmp: Bitmap?,
    deckAccent: Color,
    isDark: Boolean
) {
    val safeBmp = artBmp?.takeIf { !it.isRecycled }
    if (safeBmp != null) {
        Image(
            bitmap = safeBmp.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(26.dp)
                .graphicsLayer { alpha = 0.90f }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DualArtScrimBrush)
        )
    } else {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val c = Offset(size.width * 0.20f, size.height * 0.22f)
                    val r = (size.maxDimension * 0.65f).coerceAtLeast(1f)
                    val glowBrush = Brush.radialGradient(
                        colors = listOf(
                            deckAccent.copy(alpha = if (isDark) 0.24f else 0.16f),
                            Color.Transparent
                        ),
                        center = c,
                        radius = r
                    )
                    onDrawBehind {
                        drawCircle(brush = glowBrush, radius = r, center = c)
                    }
                }
        )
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
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onPickMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val song = deck.currentSong
    var artBmp by remember(song?.id) {
        mutableStateOf(song?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(song?.id) {
        if (song != null &&
            !manager.hasConfirmedNoAlbumArt(song.id) &&
            (artBmp == null || artBmp?.isRecycled == true)
        ) {
            artBmp = manager.loadAlbumArtAsync(song)
        }
    }
    val safeArtBmp = artBmp?.takeIf { !it.isRecycled }

    var dynamicDeckAccent by remember(song?.id, deckAccent) { mutableStateOf(deckAccent) }
    LaunchedEffect(song?.id, safeArtBmp, isDark, deckAccent) {
        dynamicDeckAccent = if (safeArtBmp != null && manager.isColorfulPlayer) {
            extractMaterialYouPaletteAsync(safeArtBmp, isDarkMode = true, fallbackAccent = deckAccent).primaryAccent
        } else {
            deckAccent
        }
    }
    val smoothAccent by animateColorAsState(
        targetValue = dynamicDeckAccent,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "deckAccentAnim"
    )

    val hasArtBackdrop = safeArtBmp != null
    val primaryTextColor = if (hasArtBackdrop) Color.White else manager.getCurrentTextColor()
    val secondaryTextColor = if (hasArtBackdrop) Color.White.copy(alpha = 0.74f) else Color(0xFF64748B)

    Box(
        modifier = modifier
            .shadow(
                elevation = if (hasArtBackdrop) 14.dp else 6.dp,
                shape = DualCardShape26,
                spotColor = smoothAccent.copy(alpha = 0.35f)
            )
            .clip(DualCardShape26)
            .background(manager.getCurrentSurfaceColor())
            .border(
                width = 1.2.dp,
                brush = if (hasArtBackdrop) DualArtBorderBrush42 else manager.getGlassBorderBrush(),
                shape = DualCardShape26
            )
    ) {
        DualDeckBlurredBackdrop(
            artBmp = safeArtBmp,
            deckAccent = deckAccent,
            isDark = isDark
        )

        if (isExpanded) {
            DualExpandedDeckContent(
                deck = deck,
                song = song,
                artBmp = safeArtBmp,
                deckOwnerLabel = deckOwnerLabel,
                accent = smoothAccent,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                hasArtBackdrop = hasArtBackdrop,
                isDark = isDark || hasArtBackdrop,
                manager = manager,
                onToggleExpand = onToggleExpand,
                onPickMusic = onPickMusic
            )
        } else {
            DualSplitDeckContent(
                deck = deck,
                song = song,
                artBmp = safeArtBmp,
                deckOwnerLabel = deckOwnerLabel,
                accent = smoothAccent,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                hasArtBackdrop = hasArtBackdrop,
                isDark = isDark || hasArtBackdrop,
                manager = manager,
                onToggleExpand = onToggleExpand,
                onPickMusic = onPickMusic
            )
        }
    }
}

@UnstableApi
@Composable
private fun DualSplitDeckContent(
    deck: DualDeckController,
    song: Song?,
    artBmp: Bitmap?,
    deckOwnerLabel: String,
    accent: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    hasArtBackdrop: Boolean,
    isDark: Boolean,
    manager: MusicManager,
    onToggleExpand: () -> Unit,
    onPickMusic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DualDeckArtTile(
                artBmp = artBmp,
                isPlaying = deck.isPlaying,
                accent = accent,
                size = 86.dp,
                cornerRadius = 20.dp,
                onClick = {
                    if (song == null) onPickMusic() else onToggleExpand()
                }
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                DualDeckHeaderRow(
                    deck = deck,
                    deckOwnerLabel = deckOwnerLabel,
                    accent = accent,
                    primaryTextColor = primaryTextColor,
                    hasArtBackdrop = hasArtBackdrop,
                    hasSong = song != null,
                    isExpanded = false,
                    onToggleExpand = onToggleExpand,
                    onPickMusic = onPickMusic
                )

                Text(
                    text = song?.title ?: "Select a track",
                    color = primaryTextColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (song != null) {
                        "${if (song.artist.isNotBlank()) song.artist else "Unknown Artist"} • ${deck.queue.size} tracks"
                    } else {
                        "Choose a folder, playlist, or song"
                    },
                    color = secondaryTextColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        DualDeckSeekSection(
            song = song,
            deck = deck,
            accent = accent,
            timestampColor = secondaryTextColor,
            isDark = isDark,
            manager = manager
        )

        DualDeckTransportRow(
            deck = deck,
            song = song,
            accent = accent,
            iconTint = primaryTextColor,
            playButtonSize = 48.dp,
            manager = manager,
            onPickMusic = onPickMusic
        )

        DualDeckVolumeCapsule(
            deck = deck,
            accent = accent,
            iconTint = primaryTextColor,
            hasArtBackdrop = hasArtBackdrop,
            isDark = isDark,
            manager = manager
        )
    }
}

@UnstableApi
@Composable
private fun DualExpandedDeckContent(
    deck: DualDeckController,
    song: Song?,
    artBmp: Bitmap?,
    deckOwnerLabel: String,
    accent: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    hasArtBackdrop: Boolean,
    isDark: Boolean,
    manager: MusicManager,
    onToggleExpand: () -> Unit,
    onPickMusic: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        DualDeckHeaderRow(
            deck = deck,
            deckOwnerLabel = deckOwnerLabel,
            accent = accent,
            primaryTextColor = primaryTextColor,
            hasArtBackdrop = hasArtBackdrop,
            hasSong = song != null,
            isExpanded = true,
            onToggleExpand = onToggleExpand,
            onPickMusic = onPickMusic
        )

        DualDeckArtTile(
            artBmp = artBmp,
            isPlaying = deck.isPlaying,
            accent = accent,
            size = 176.dp,
            cornerRadius = 26.dp,
            onClick = {
                if (song == null) onPickMusic() else onToggleExpand()
            }
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = song?.title ?: "Select a track",
                color = primaryTextColor,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (song != null) {
                    "${if (song.artist.isNotBlank()) song.artist else "Unknown Artist"} • ${deck.sourceLabel}"
                } else {
                    "Tap cover or + Pick to load music"
                },
                color = secondaryTextColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        DualDeckSeekSection(
            song = song,
            deck = deck,
            accent = accent,
            timestampColor = secondaryTextColor,
            isDark = isDark,
            manager = manager
        )

        DualDeckTransportRow(
            deck = deck,
            song = song,
            accent = accent,
            iconTint = primaryTextColor,
            playButtonSize = 56.dp,
            manager = manager,
            onPickMusic = onPickMusic
        )

        DualDeckVolumeCapsule(
            deck = deck,
            accent = accent,
            iconTint = primaryTextColor,
            hasArtBackdrop = hasArtBackdrop,
            isDark = isDark,
            manager = manager
        )
    }
}

@UnstableApi
@Composable
private fun DualCompactMiniDeck(
    deck: DualDeckController,
    deckOwnerLabel: String,
    deckAccent: Color,
    manager: MusicManager,
    isDark: Boolean,
    onExpandOrSplit: () -> Unit,
    onPickMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val song = deck.currentSong
    var artBmp by remember(song?.id) {
        mutableStateOf(song?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(song?.id) {
        if (song != null &&
            !manager.hasConfirmedNoAlbumArt(song.id) &&
            (artBmp == null || artBmp?.isRecycled == true)
        ) {
            artBmp = manager.loadAlbumArtAsync(song)
        }
    }
    val safeArtBmp = artBmp?.takeIf { !it.isRecycled }

    val hasArt = safeArtBmp != null
    val primaryTextColor = if (hasArt) Color.White else manager.getCurrentTextColor()
    val secondaryTextColor = if (hasArt) Color.White.copy(alpha = 0.72f) else Color(0xFF64748B)
    val channelLetter = if (deck.channel == EarbudChannel.LEFT) "L" else "R"

    val miniCorner by animateDpAsState(
        targetValue = if (deck.isPlaying) 12.dp else 20.dp,
        animationSpec = spring(stiffness = 450f, dampingRatio = 0.74f),
        label = "miniDeckCorner"
    )

    Box(
        modifier = modifier
            .clip(DualCardShape22)
            .background(manager.getCurrentSurfaceColor())
            .border(
                1.2.dp,
                if (hasArt) DualMiniArtBorderBrush35 else manager.getGlassBorderBrush(),
                DualCardShape22
            )
            .clickable { onExpandOrSplit() }
    ) {
        if (safeArtBmp != null) {
            Image(
                bitmap = safeArtBmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(20.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(DualThumbShape13)
                    .background(if (isDark) Color(0x33FFFFFF) else Color(0x220F172A))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), DualThumbShape13),
                contentAlignment = Alignment.Center
            ) {
                if (safeArtBmp != null) {
                    Image(
                        bitmap = safeArtBmp.asImageBitmap(),
                        contentDescription = "Art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    EmptyMusicNoteIcon(tint = deckAccent, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(DualBadgeShape6)
                            .background(deckAccent.copy(alpha = 0.24f))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "$channelLetter • $deckOwnerLabel",
                            color = if (hasArt) Color.White else deckAccent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    if (deck.isPlaying) {
                        LiveAudioWaveEqualizer(
                            isAnimating = true,
                            accentColor = if (hasArt) Color.White else deckAccent,
                            modifier = Modifier.height(12.dp).width(14.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = song?.title ?: "No track • Tap to expand",
                    color = primaryTextColor,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song?.artist?.ifBlank { "Unknown Artist" } ?: "Tap to return to split view",
                    color = secondaryTextColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            val btnShape = RoundedCornerShape(miniCorner)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .bounceClick(scaleDown = 0.88f) {
                        manager.triggerHapticFeedback(true)
                        if (song == null) {
                            onPickMusic()
                        } else {
                            if (manager.isPlaying) manager.togglePlayPause()
                            deck.togglePlayPause()
                        }
                    }
                    .clip(btnShape)
                    .background(deckAccent),
                contentAlignment = Alignment.Center
            ) {
                if (deck.isPlaying) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.5.dp)) {
                        Box(modifier = Modifier.size(3.5.dp, 13.dp).clip(DualBarShape2).background(Color.White))
                        Box(modifier = Modifier.size(3.5.dp, 13.dp).clip(DualBarShape2).background(Color.White))
                    }
                } else {
                    PlayTriangleVector(
                        tint = Color.White,
                        modifier = Modifier.size(15.dp).offset(x = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DualDeckArtTile(
    artBmp: Bitmap?,
    isPlaying: Boolean,
    accent: Color,
    size: Dp,
    cornerRadius: Dp,
    onClick: () -> Unit
) {
    val safeBmp = artBmp?.takeIf { !it.isRecycled }
    val artScaleState = animateFloatAsState(
        targetValue = if (safeBmp == null) 1f else if (isPlaying) 1f else 0.90f,
        animationSpec = spring(stiffness = 340f, dampingRatio = 0.70f),
        label = "dualArtScale"
    )
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val borderBrush = remember(accent) {
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.52f), accent.copy(alpha = 0.30f))
        )
    }

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                val s = artScaleState.value
                scaleX = s
                scaleY = s
            }
            .shadow(if (isPlaying) 18.dp else 8.dp, shape, spotColor = accent.copy(alpha = 0.45f))
            .clip(shape)
            .background(
                if (safeBmp != null) Color(0xFF0F172A)
                else accent.copy(alpha = 0.14f)
            )
            .border(
                width = 1.4.dp,
                brush = borderBrush,
                shape = shape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (safeBmp != null) {
            Image(
                bitmap = safeBmp.asImageBitmap(),
                contentDescription = "Cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            EmptyMusicNoteIcon(
                tint = accent,
                modifier = Modifier.size(size * 0.40f)
            )
        }
    }
}

@UnstableApi
@Composable
private fun DualDeckHeaderRow(
    deck: DualDeckController,
    deckOwnerLabel: String,
    accent: Color,
    primaryTextColor: Color,
    hasArtBackdrop: Boolean,
    hasSong: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onPickMusic: () -> Unit
) {
    val channelTag = if (deck.channel == EarbudChannel.LEFT) "L • $deckOwnerLabel" else "R • $deckOwnerLabel"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(DualPillShape10)
                .background(if (hasArtBackdrop) Color.White.copy(alpha = 0.16f) else accent.copy(alpha = 0.16f))
                .border(
                    1.dp,
                    if (hasArtBackdrop) Color.White.copy(alpha = 0.30f) else accent.copy(alpha = 0.45f),
                    DualPillShape10
                )
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = channelTag,
                color = if (hasArtBackdrop) Color.White else accent,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            if (deck.isPlaying) {
                LiveAudioWaveEqualizer(
                    isAnimating = true,
                    accentColor = if (hasArtBackdrop) Color.White else accent,
                    modifier = Modifier.height(11.dp).width(14.dp)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isExpanded) {
                Box(
                    modifier = Modifier
                        .clip(DualPillShape10)
                        .background(if (hasArtBackdrop) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                        .border(1.dp, primaryTextColor.copy(alpha = 0.25f), DualPillShape10)
                        .clickable { onToggleExpand() }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text("Split", color = primaryTextColor, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Box(
                modifier = Modifier
                    .clip(DualPillShape10)
                    .background(if (hasArtBackdrop) Color.White.copy(alpha = 0.20f) else accent)
                    .border(
                        1.dp,
                        if (hasArtBackdrop) Color.White.copy(alpha = 0.35f) else Color.Transparent,
                        DualPillShape10
                    )
                    .clickable { onPickMusic() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (hasSong) "Change" else "+ Pick",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun DualDeckSeekSection(
    song: Song?,
    deck: DualDeckController,
    accent: Color,
    timestampColor: Color,
    isDark: Boolean,
    manager: MusicManager
) {
    val safeDuration = deck.duration.coerceAtLeast(1L)
    val safePosition = deck.currentPosition.coerceIn(0L, safeDuration)

    if (song != null && manager.isWaveformSeekbarEnabled) {
        MelovishPlayerScrubber(
            song = song,
            currentPositionMs = safePosition,
            durationMs = safeDuration,
            accentColor = accent,
            textColor = timestampColor,
            isDark = isDark,
            isWaveformEnabled = true,
            loopStartMs = null,
            loopEndMs = null,
            isAbLoopActive = false,
            onSeek = {
                manager.triggerHapticFeedback(false)
                deck.seekTo(it)
            }
        )
    } else {
        DualSlimLineSeekbar(
            positionMs = safePosition,
            durationMs = safeDuration,
            accent = accent,
            timestampColor = timestampColor,
            isDark = isDark,
            enabled = song != null,
            onSeek = {
                manager.triggerHapticFeedback(false)
                deck.seekTo(it)
            }
        )
    }
}

@Composable
private fun DualSlimLineSeekbar(
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    timestampColor: Color,
    isDark: Boolean,
    enabled: Boolean,
    onSeek: (Long) -> Unit
) {
    val safeDur = durationMs.coerceAtLeast(1L)
    val latestPosState = rememberUpdatedState(positionMs)
    var isScrubbing by remember { mutableStateOf(false) }
    val thumbRadiusState = animateDpAsState(
        targetValue = if (isScrubbing) 7.dp else 5.dp,
        animationSpec = spring(stiffness = 600f, dampingRatio = 0.80f),
        label = "slimThumbRadius"
    )
    val latestOnSeek by rememberUpdatedState(onSeek)
    val posSec = (positionMs / 1000L).coerceAtLeast(0L)
    val posLabel = remember(posSec) { formatTime(posSec * 1000L) }
    val durLabel = remember(enabled, durationMs) { formatTime(if (enabled) durationMs else 0L) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .pointerInput(enabled, safeDur) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        isScrubbing = true
                        val pad = 6.dp.toPx()
                        val usable = (size.width - pad * 2).coerceAtLeast(1f)
                        fun emitX(x: Float) {
                            val f = ((x - pad) / usable).coerceIn(0f, 1f)
                            latestOnSeek((f * safeDur).toLong())
                        }
                        emitX(down.position.x)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.pressed) {
                                    change.consume()
                                    emitX(change.position.x)
                                } else {
                                    break
                                }
                            }
                        } finally {
                            isScrubbing = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val cy = size.height / 2f
                        val pad = 6.dp.toPx()
                        val usable = (size.width - pad * 2).coerceAtLeast(1f)
                        val trackH = 3.5.dp.toPx()
                        val inactiveCol = if (isDark) Color.White.copy(alpha = 0.22f) else Color(0xFF94A3B8).copy(alpha = 0.32f)
                        val activeCol = if (enabled) accent else inactiveCol
                        val haloCol = activeCol.copy(alpha = 0.28f)
                        val trackStart = Offset(pad, cy)
                        val trackEnd = Offset(pad + usable, cy)

                        onDrawBehind {
                            val frac = (latestPosState.value.coerceIn(0L, safeDur).toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                            val activeX = pad + (frac * usable)

                            drawLine(
                                color = inactiveCol,
                                start = trackStart,
                                end = trackEnd,
                                strokeWidth = trackH,
                                cap = StrokeCap.Round
                            )
                            if (activeX > pad) {
                                drawLine(
                                    color = activeCol,
                                    start = trackStart,
                                    end = Offset(activeX, cy),
                                    strokeWidth = trackH,
                                    cap = StrokeCap.Round
                                )
                            }
                            if (enabled) {
                                val thumbR = thumbRadiusState.value.toPx()
                                val thumbCenter = Offset(activeX, cy)
                                drawCircle(color = haloCol, radius = thumbR * 1.7f, center = thumbCenter)
                                drawCircle(color = Color.White, radius = thumbR, center = thumbCenter)
                                drawCircle(color = activeCol, radius = thumbR * 0.65f, center = thumbCenter)
                            }
                        }
                    }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(posLabel, color = timestampColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text(durLabel, color = timestampColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@UnstableApi
@Composable
private fun DualDeckTransportRow(
    deck: DualDeckController,
    song: Song?,
    accent: Color,
    iconTint: Color,
    playButtonSize: Dp,
    manager: MusicManager,
    onPickMusic: () -> Unit
) {
    val playBtnCorner by animateDpAsState(
        targetValue = if (deck.isPlaying) (playButtonSize * 0.30f) else (playButtonSize * 0.50f),
        animationSpec = spring(stiffness = 450f, dampingRatio = 0.74f),
        label = "deckPlayCorner"
    )

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RepeatControlIcon(
            repeatMode = if (deck.isRepeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF,
            tint = if (deck.isRepeatOne) accent else iconTint,
            modifier = Modifier
                .size(22.dp)
                .bounceClick {
                    manager.triggerHapticFeedback(false)
                    deck.toggleRepeatOne()
                }
        )

        PreviousControlIcon(
            tint = iconTint,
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
                .size(playButtonSize)
                .bounceClick(scaleDown = 0.88f) {
                    manager.triggerHapticFeedback(true)
                    if (song == null) {
                        onPickMusic()
                    } else {
                        if (manager.isPlaying) manager.togglePlayPause()
                        deck.togglePlayPause()
                    }
                }
                .shadow(10.dp, shape, spotColor = accent)
                .clip(shape)
                .background(accent)
                .border(1.dp, Color.White.copy(alpha = 0.28f), shape),
            contentAlignment = Alignment.Center
        ) {
            if (deck.isPlaying) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(5.dp, playButtonSize * 0.36f).clip(DualBarShape3).background(Color.White))
                    Box(modifier = Modifier.size(5.dp, playButtonSize * 0.36f).clip(DualBarShape3).background(Color.White))
                }
            } else {
                PlayTriangleVector(
                    tint = Color.White,
                    modifier = Modifier.size(playButtonSize * 0.38f).offset(x = 1.5.dp)
                )
            }
        }

        NextControlIcon(
            tint = iconTint,
            modifier = Modifier
                .size(24.dp)
                .bounceClick {
                    manager.triggerHapticFeedback(false)
                    deck.playNext()
                }
        )

        ShuffleControlIcon(
            isShuffleOn = deck.isShuffleOn,
            tint = if (deck.isShuffleOn) accent else iconTint,
            modifier = Modifier
                .size(22.dp)
                .bounceClick {
                    manager.triggerHapticFeedback(false)
                    deck.toggleShuffle()
                }
        )
    }
}

@UnstableApi
@Composable
private fun DualDeckVolumeCapsule(
    deck: DualDeckController,
    accent: Color,
    iconTint: Color,
    hasArtBackdrop: Boolean,
    isDark: Boolean,
    manager: MusicManager
) {
    val latestOnVol by rememberUpdatedState<(Float) -> Unit> { deck.updateVolume(it) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DualCardShape14)
            .background(
                if (hasArtBackdrop) Color.White.copy(alpha = 0.12f)
                else if (isDark) Color.White.copy(alpha = 0.06f)
                else Color(0x0D0F172A)
            )
            .border(
                width = 1.dp,
                brush = if (hasArtBackdrop) DualVolumeBorderBrush22 else manager.getGlassBorderBrush(),
                shape = DualCardShape14
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VolumeSpeakerIcon(
            volume = deck.volume,
            tint = iconTint,
            modifier = Modifier
                .size(18.dp)
                .clickable {
                    manager.triggerHapticFeedback(false)
                    deck.updateVolume(if (deck.volume > 0.01f) 0f else 0.85f)
                }
        )

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .height(20.dp)
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pad = 4.dp.toPx()
                        val usable = (size.width - pad * 2).coerceAtLeast(1f)
                        fun emitX(x: Float) {
                            latestOnVol(((x - pad) / usable).coerceIn(0f, 1f))
                        }
                        var totalDx = 0f
                        var totalDy = 0f
                        var dragging = false
                        var cancelled = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!dragging && !cancelled && !change.isConsumed) emitX(change.position.x)
                                break
                            }
                            if (!dragging) {
                                val d = change.position - change.previousPosition
                                totalDx += d.x
                                totalDy += d.y
                                if (change.isConsumed || (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx))) {
                                    cancelled = true
                                    break
                                }
                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                    dragging = true
                                    change.consume()
                                    emitX(change.position.x)
                                }
                            } else {
                                change.consume()
                                emitX(change.position.x)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val cy = size.height / 2f
                        val pad = 4.dp.toPx()
                        val usable = (size.width - pad * 2).coerceAtLeast(1f)
                        val trackH = 4.dp.toPx()
                        val trackTop = cy - trackH / 2f
                        val trackCorner = CornerRadius(trackH / 2f, trackH / 2f)
                        val inactiveCol = if (isDark) Color.White.copy(alpha = 0.22f) else Color(0xFF94A3B8).copy(alpha = 0.35f)
                        val outerR = 5.dp.toPx()
                        val innerR = 3.2.dp.toPx()

                        onDrawBehind {
                            val activeX = pad + (deck.volume.coerceIn(0f, 1f) * usable)
                            drawRoundRect(
                                color = inactiveCol,
                                topLeft = Offset(pad, trackTop),
                                size = Size(usable, trackH),
                                cornerRadius = trackCorner
                            )
                            if (activeX > pad) {
                                drawRoundRect(
                                    color = accent,
                                    topLeft = Offset(pad, trackTop),
                                    size = Size(activeX - pad, trackH),
                                    cornerRadius = trackCorner
                                )
                            }
                            val knob = Offset(activeX, cy)
                            drawCircle(color = Color.White, radius = outerR, center = knob)
                            drawCircle(color = accent, radius = innerR, center = knob)
                        }
                    }
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = "${(deck.volume * 100).roundToInt()}%",
            color = if (hasArtBackdrop) Color.White else accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(32.dp)
        )
    }
}

@Composable
private fun PlayTriangleVector(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val p = Path().apply {
                moveTo(size.width * 0.18f, size.height * 0.12f)
                lineTo(size.width * 0.88f, size.height * 0.50f)
                lineTo(size.width * 0.18f, size.height * 0.88f)
                close()
            }
            onDrawBehind {
                drawPath(p, color = tint)
            }
        }
    )
}

@Composable
private fun VolumeSpeakerIcon(volume: Float, tint: Color, modifier: Modifier = Modifier) {
    val latestVolState = rememberUpdatedState(volume)
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val strokeW = 1.8.dp.toPx()
            val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val body = Path().apply {
                moveTo(w * 0.14f, h * 0.38f)
                lineTo(w * 0.32f, h * 0.38f)
                lineTo(w * 0.54f, h * 0.18f)
                lineTo(w * 0.54f, h * 0.82f)
                lineTo(w * 0.32f, h * 0.62f)
                lineTo(w * 0.14f, h * 0.62f)
                close()
            }
            val arc1 = Path().apply {
                moveTo(w * 0.66f, h * 0.34f)
                quadraticBezierTo(w * 0.78f, h * 0.50f, w * 0.66f, h * 0.66f)
            }
            val arc2 = Path().apply {
                moveTo(w * 0.76f, h * 0.22f)
                quadraticBezierTo(w * 0.94f, h * 0.50f, w * 0.76f, h * 0.78f)
            }
            val x1Start = Offset(w * 0.66f, h * 0.36f)
            val x1End = Offset(w * 0.90f, h * 0.64f)
            val x2Start = Offset(w * 0.90f, h * 0.36f)
            val x2End = Offset(w * 0.66f, h * 0.64f)

            onDrawBehind {
                val vol = latestVolState.value
                drawPath(body, color = tint)
                if (vol <= 0.01f) {
                    drawLine(tint, x1Start, x1End, strokeW, StrokeCap.Round)
                    drawLine(tint, x2Start, x2End, strokeW, StrokeCap.Round)
                } else {
                    drawPath(arc1, color = tint, style = stroke)
                    if (vol > 0.45f) {
                        drawPath(arc2, color = tint, style = stroke)
                    }
                }
            }
        }
    )
}

@Composable
private fun FlipRotateIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val arc = Path().apply {
                moveTo(w * 0.78f, h * 0.30f)
                cubicTo(w * 0.64f, h * 0.12f, w * 0.30f, h * 0.14f, w * 0.20f, h * 0.42f)
                cubicTo(w * 0.12f, h * 0.68f, w * 0.36f, h * 0.88f, w * 0.64f, h * 0.82f)
                cubicTo(w * 0.76f, h * 0.79f, w * 0.84f, h * 0.70f, w * 0.86f, h * 0.58f)
            }
            val arrow = Path().apply {
                moveTo(w * 0.62f, h * 0.32f)
                lineTo(w * 0.80f, h * 0.32f)
                lineTo(w * 0.80f, h * 0.14f)
            }
            onDrawBehind {
                drawPath(arc, color = tint, style = stroke)
                drawPath(arrow, color = tint, style = stroke)
            }
        }
    )
}

@Composable
private fun SwapChannelsIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val strokeW = 2.dp.toPx()
            val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val l1Start = Offset(w * 0.18f, h * 0.34f)
            val l1End = Offset(w * 0.82f, h * 0.34f)
            val a1 = Path().apply {
                moveTo(w * 0.66f, h * 0.18f)
                lineTo(w * 0.82f, h * 0.34f)
                lineTo(w * 0.66f, h * 0.50f)
            }
            val l2Start = Offset(w * 0.82f, h * 0.66f)
            val l2End = Offset(w * 0.18f, h * 0.66f)
            val a2 = Path().apply {
                moveTo(w * 0.34f, h * 0.50f)
                lineTo(w * 0.18f, h * 0.66f)
                lineTo(w * 0.34f, h * 0.82f)
            }
            onDrawBehind {
                drawLine(tint, l1Start, l1End, strokeW, StrokeCap.Round)
                drawPath(a1, color = tint, style = stroke)
                drawLine(tint, l2Start, l2End, strokeW, StrokeCap.Round)
                drawPath(a2, color = tint, style = stroke)
            }
        }
    )
}

@Composable
private fun EmptyMusicNoteIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val stem = Path().apply {
                moveTo(w * 0.36f, h * 0.72f)
                lineTo(w * 0.36f, h * 0.24f)
                lineTo(w * 0.78f, h * 0.16f)
                lineTo(w * 0.78f, h * 0.64f)
            }
            val headR = w * 0.13f
            val c1 = Offset(w * 0.26f, h * 0.74f)
            val c2 = Offset(w * 0.68f, h * 0.66f)
            onDrawBehind {
                drawPath(stem, color = tint, style = stroke)
                drawCircle(color = tint, radius = headR, center = c1)
                drawCircle(color = tint, radius = headR, center = c2)
            }
        }
    )
}

@UnstableApi
@Composable
private fun DualDeckMusicPickerModal(
    title: String,
    manager: MusicManager,
    isDark: Boolean,
    stepBackSignal: Int = 0,
    onSubViewStateChange: (Boolean) -> Unit = {},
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

    LaunchedEffect(openedFolder, openedPlaylist) {
        onSubViewStateChange(openedFolder != null || openedPlaylist != null)
    }

    LaunchedEffect(stepBackSignal) {
        if (stepBackSignal > 0) {
            openedFolder = null
            openedPlaylist = null
        }
    }

    val folders: ImmutableList<Pair<String, ImmutableList<Song>>> by produceState<ImmutableList<Pair<String, ImmutableList<Song>>>>(
        initialValue = persistentListOf(),
        manager.libraryVersion
    ) {
        val snapshot = manager.allSongs.toList()
        value = withContext(Dispatchers.Default) {
            snapshot.groupBy { it.folderName }
                .entries
                .sortedBy { it.key.lowercase(Locale.getDefault()) }
                .map { (name, list) ->
                    name to list.sortedBy { it.title.lowercase(Locale.getDefault()) }.toImmutableList()
                }
                .toImmutableList()
        }
    }

    val filteredAllSongs: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        searchQuery,
        manager.libraryVersion,
        manager.currentSortOrder
    ) {
        val q = searchQuery.trim()
        val snapshot = manager.allSongs.toList()
        val sortOrder = manager.currentSortOrder
        if (q.isNotEmpty()) delay(60L)
        value = withContext(Dispatchers.Default) {
            val matched = if (q.isEmpty()) {
                snapshot
            } else {
                snapshot.filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.artist.contains(q, ignoreCase = true) ||
                        it.folderName.contains(q, ignoreCase = true)
                }
            }
            when (sortOrder) {
                SongSortOrder.A_TO_Z -> matched.sortedBy { it.title.lowercase(Locale.getDefault()) }
                SongSortOrder.Z_TO_A -> matched.sortedByDescending { it.title.lowercase(Locale.getDefault()) }
                SongSortOrder.NEWEST -> matched.sortedByDescending { it.id }
                SongSortOrder.OLDEST -> matched.sortedBy { it.id }
                SongSortOrder.ARTIST -> matched.sortedBy { it.artist.lowercase(Locale.getDefault()) }
                SongSortOrder.DURATION -> matched.sortedByDescending { it.duration }
                SongSortOrder.FILE_SIZE -> matched.sortedByDescending { it.size }
                SongSortOrder.MOST_PLAYED -> matched.sortedWith(
                    compareByDescending<Song> { it.playCount }.thenBy { it.title.lowercase(Locale.getDefault()) }
                )
            }.toImmutableList()
        }
    }

    val tabLabels = remember { listOf("Folders", "Playlists", "All Songs") }

    AnimatedSheetContainer(
        manager = manager,
        onDismiss = onDismiss
    ) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .imePadding()
                .navigationBarsPadding()
                .clip(DualSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, DualSheetShapeTop28)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 22.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(DualBarShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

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
                        modifier = Modifier.bounceClick { dismissSheet() }.padding(6.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (openedFolder == null && openedPlaylist == null) {
                    LiquidGlassSegmentedBar(
                        items = tabLabels,
                        selectedIndex = selectedTab,
                        onItemSelected = { selectedTab = it },
                        manager = manager,
                        height = 40.dp,
                        cornerRadius = 20.dp,
                        fontSize = 12.5.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }

                when {
                    openedFolder != null -> {
                        val activeFolder = openedFolder!!
                        val folderSongs = remember(activeFolder, folders) {
                            folders.find { it.first == activeFolder }?.second ?: persistentListOf()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (folderSongs.isNotEmpty()) {
                                        onSelectSongs(folderSongs, folderSongs.first(), activeFolder, false)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = DualBtnShape12
                            ) {
                                Text("▶ Play Folder", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    if (folderSongs.isNotEmpty()) {
                                        onSelectSongs(folderSongs, folderSongs.random(), activeFolder, true)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.2.dp, glassBorderBrush),
                                shape = DualBtnShape12
                            ) {
                                Text("🔀 Shuffle Folder", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(
                                items = folderSongs,
                                key = { it.id },
                                contentType = { "picker_folder_song" }
                            ) { song ->
                                PickerSongRow(
                                    song = song,
                                    textColor = textColor,
                                    cardBg = cardBg,
                                    glassBorderBrush = glassBorderBrush,
                                    accent = accent,
                                    onClick = { onSelectSongs(folderSongs, song, activeFolder, false) }
                                )
                            }
                        }
                    }

                    openedPlaylist != null -> {
                        val pl = openedPlaylist!!
                        val plSongs = remember(pl.songIds, manager.libraryVersion) {
                            pl.songIds.mapNotNull { manager.getSongById(it) }.toImmutableList()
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
                                modifier = Modifier.weight(1f).height(42.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = DualBtnShape12
                            ) {
                                Text("▶ Play Playlist", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    if (plSongs.isNotEmpty()) {
                                        onSelectSongs(plSongs, plSongs.random(), pl.name, true)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(42.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.2.dp, glassBorderBrush),
                                shape = DualBtnShape12
                            ) {
                                Text("🔀 Shuffle", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(
                                items = plSongs,
                                key = { it.id },
                                contentType = { "picker_playlist_song" }
                            ) { song ->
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
                            items(
                                items = folders,
                                key = { it.first },
                                contentType = { "picker_folder_row" }
                            ) { (folderName, songsInFolder) ->
                                val fColor = manager.getFolderColor(folderName)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DualCardShape16)
                                        .background(cardBg)
                                        .border(1.2.dp, glassBorderBrush, DualCardShape16)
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
                                            .clip(DualPillShape10)
                                            .background(accent.copy(alpha = 0.16f))
                                            .border(1.dp, accent.copy(alpha = 0.6f), DualPillShape10)
                                            .clickable {
                                                if (songsInFolder.isNotEmpty()) {
                                                    onSelectSongs(songsInFolder, songsInFolder.first(), folderName, false)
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
                                items(
                                    items = manager.customPlaylists,
                                    key = { it.id },
                                    contentType = { "picker_playlist_row" }
                                ) { pl ->
                                    val plSongs = remember(pl.id, pl.songIds, manager.libraryVersion) {
                                        pl.songIds.mapNotNull { manager.getSongById(it) }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(DualCardShape16)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, DualCardShape16)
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
                                                .clip(DualPillShape10)
                                                .background(accent.copy(alpha = 0.16f))
                                                .border(1.dp, accent.copy(alpha = 0.6f), DualPillShape10)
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
                            shape = DualCardShape14,
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    Text(
                                        text = "✕",
                                        color = Color(0xFF64748B),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { searchQuery = "" }
                                            .padding(8.dp)
                                    )
                                }
                            },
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
                            items(
                                items = filteredAllSongs,
                                key = { it.id },
                                contentType = { "picker_all_song_row" }
                            ) { song ->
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
            .clip(DualCardShape14)
            .background(cardBg)
            .border(1.1.dp, glassBorderBrush, DualCardShape14)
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

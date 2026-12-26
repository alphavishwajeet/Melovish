package com.melovish.player

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.media3.common.util.UnstableApi
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

// Hoisted shapes (zero per-recomposition allocations at 120Hz/165Hz+)
private val StudioSheetShapeTop28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val StudioCardShape22 = RoundedCornerShape(22.dp)
private val StudioCardShape20 = RoundedCornerShape(20.dp)
private val StudioCardShape18 = RoundedCornerShape(18.dp)
private val StudioCardShape16 = RoundedCornerShape(16.dp)
private val StudioCardShape14 = RoundedCornerShape(14.dp)
private val StudioThumbShape13 = RoundedCornerShape(13.dp)
private val StudioChipShape12 = RoundedCornerShape(12.dp)
private val StudioChipShape11 = RoundedCornerShape(11.dp)
private val StudioPillShape10 = RoundedCornerShape(10.dp)
private val StudioBadgeShape9 = RoundedCornerShape(9.dp)
private val StudioBadgeShape8 = RoundedCornerShape(8.dp)
private val StudioHandleShape3 = RoundedCornerShape(3.dp)

private enum class StudioPickerTarget {
    SOURCE,
    MERGE_ADD,
    INSERT_CLIP,
    MIXER_BASE,
    MIXER_OVERLAY
}

// Allocation-light MM:SS.cc formatter (avoids String.format GC churn at 25Hz preview ticks)
fun formatStudioTimeMs(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val centis = (safe % 1000L) / 10L
    return buildString(8) {
        if (mins < 10L) append('0')
        append(mins)
        append(':')
        if (secs < 10L) append('0')
        append(secs)
        append('.')
        if (centis < 10L) append('0')
        append(centis)
    }
}

// Leaf Timestamp (Isolates 40ms previewPositionMs updates from AudioStudioScreen root)
@Composable
private fun StudioPreviewTimestampText(
    engine: AudioStudioEngine,
    textColor: Color
) {
    Text(
        text = formatStudioTimeMs(engine.previewPositionMs),
        color = textColor,
        fontSize = 14.sp,
        fontWeight = FontWeight.ExtraBold
    )
}

@UnstableApi
@Composable
fun AudioStudioScreen(
    manager: MusicManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val engine = remember(context) { AudioStudioEngine(context) }

    // Pause active playback on enter & automatically resume when closing Audio Studio
    DisposableEffect(engine) {
        val wasPlayingBeforeStudio = manager.isPlaying
        if (wasPlayingBeforeStudio) {
            manager.togglePlayPause()
        }
        onDispose {
            engine.release()
            if (wasPlayingBeforeStudio && !manager.isPlaying && manager.currentSong != null) {
                manager.togglePlayPause()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (engine.activeSourceUri == null) {
            val initial = manager.currentSong ?: manager.allSongs.firstOrNull()
            if (initial != null) engine.loadSong(initial)
        }
    }

    val isDark = manager.isDarkMode
    val dynamicBg = manager.getCurrentBackgroundColor()
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val studioTabs = remember { StudioTab.values().toList() }
    val studioTabLabels = remember { studioTabs.map { it.label } }

    var pickerTarget by remember { mutableStateOf<StudioPickerTarget?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var exportAsRingtoneMode by remember { mutableStateOf(false) }
    var showSplitTools by remember { mutableStateOf(false) }
    var showInsertTools by remember { mutableStateOf(false) }

    val isAnyStudioModalOpen = pickerTarget != null || showExportSheet
    val studioBlurTracker = remember { ModalBlurTracker() }

    val videoAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            engine.loadExternalMedia(uri)
            Toast.makeText(context, "Loaded media audio into Studio", Toast.LENGTH_SHORT).show()
        }
    }

    val contactRingtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { contactUri ->
        val savedUri = engine.lastExportResult?.uri
        if (contactUri != null && savedUri != null) {
            val ok = engine.assignRingtoneToContact(contactUri, savedUri)
            Toast.makeText(
                context,
                if (ok) "Assigned custom ringtone to contact!" else "Could not update contact ringtone.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val canExport = when (engine.activeTab) {
        StudioTab.TRIM, StudioTab.FX -> engine.activeSourceUri != null
        StudioTab.MERGE -> engine.mergeItems.size >= 2
        StudioTab.MIXER -> engine.mixerBaseSong != null && engine.mixerOverlaySong != null
    }

    Dialog(
        onDismissRequest = {
            when {
                pickerTarget != null -> pickerTarget = null
                showExportSheet && !engine.isExporting -> showExportSheet = false
                showExportSheet && engine.isExporting -> {}
                else -> onBack()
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
                controller.isAppearanceLightStatusBars = !isDark && !isAnyStudioModalOpen
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dynamicBg)
        ) {
            // Conditional zero-overhead blur host synced 1:1 with Studio sheets
            ModalBlurHostBox(
                tracker = studioBlurTracker,
                hasFallbackModal = isAnyStudioModalOpen,
                maxBlur = 28.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp)
                ) {
                    // 1. Top Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassBackButton(
                                isDark = isDark,
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    onBack()
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Audio Studio",
                                    color = textColor,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Offline DSP • Original Art & Name",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Button(
                            onClick = {
                                manager.triggerHapticFeedback(true)
                                exportAsRingtoneMode = false
                                engine.lastExportResult = null
                                engine.lastExportError = null
                                showExportSheet = true
                            },
                            enabled = canExport,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                disabledContainerColor = accent.copy(alpha = 0.35f)
                            ),
                            shape = StudioCardShape14,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.pressScale(enabled = canExport)
                        ) {
                            Text(
                                text = "Export",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // 2. Liquid Glass Segmented Tab Bar (Trim / FX / Merge / Mixer)
                    LiquidGlassSegmentedBar(
                        items = studioTabLabels,
                        selectedIndex = studioTabs.indexOf(engine.activeTab).coerceAtLeast(0),
                        onItemSelected = { idx ->
                            engine.activeTab = studioTabs[idx]
                        },
                        manager = manager,
                        height = 42.dp,
                        cornerRadius = 18.dp,
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. Main Scrollable Workspace
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (engine.activeTab) {
                            StudioTab.TRIM -> StudioTrimTab(
                                manager = manager,
                                engine = engine,
                                showSplitTools = showSplitTools,
                                onToggleSplitTools = { showSplitTools = !showSplitTools },
                                showInsertTools = showInsertTools,
                                onToggleInsertTools = { showInsertTools = !showInsertTools },
                                onPickSong = { pickerTarget = StudioPickerTarget.SOURCE },
                                onPickInsertClip = { pickerTarget = StudioPickerTarget.INSERT_CLIP },
                                onPickVideo = { videoAudioLauncher.launch(arrayOf("video/*", "audio/*")) },
                                onExportSplit = {
                                    exportAsRingtoneMode = false
                                    engine.lastExportResult = null
                                    engine.lastExportError = null
                                    showExportSheet = true
                                    engine.exportSplitTracks()
                                }
                            )
                            StudioTab.FX -> StudioFxTab(
                                manager = manager,
                                engine = engine
                            )
                            StudioTab.MERGE -> StudioMergeTab(
                                manager = manager,
                                engine = engine,
                                onAddTrack = { pickerTarget = StudioPickerTarget.MERGE_ADD }
                            )
                            StudioTab.MIXER -> StudioMixerTab(
                                manager = manager,
                                engine = engine,
                                onPickBase = { pickerTarget = StudioPickerTarget.MIXER_BASE },
                                onPickOverlay = { pickerTarget = StudioPickerTarget.MIXER_OVERLAY }
                            )
                        }
                    }

                    // 4. Floating Mini Preview Dock
                    if ((engine.activeTab == StudioTab.TRIM || engine.activeTab == StudioTab.FX) && engine.activeSourceUri != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(top = 8.dp, bottom = 28.dp)
                                .height(68.dp)
                                .shadow(12.dp, StudioCardShape22, spotColor = accent.copy(alpha = 0.30f))
                                .clip(StudioCardShape22)
                                .background(manager.getCurrentDialogColor())
                                .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .bounceClick(scaleDown = 0.90f) {
                                            manager.triggerHapticFeedback(true)
                                            engine.togglePreview()
                                        }
                                        .clip(StudioCardShape14)
                                        .background(accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (engine.isPreviewPlaying) "❚❚" else "▶",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    StudioPreviewTimestampText(engine = engine, textColor = textColor)
                                    Text(
                                        text = "Sel: ${formatStudioTimeMs((engine.trimEndMs - engine.trimStartMs).coerceAtLeast(0L))}",
                                        color = Color(0xFF64748B),
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(StudioChipShape12)
                                        .background(if (engine.isPreviewLooping) accent.copy(alpha = 0.18f) else cardBg)
                                        .border(
                                            1.dp,
                                            if (engine.isPreviewLooping) accentBorderBrush else glassBorderBrush,
                                            StudioChipShape12
                                        )
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            engine.isPreviewLooping = !engine.isPreviewLooping
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "Loop",
                                        color = if (engine.isPreviewLooping) accent else textColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .clip(StudioChipShape12)
                                        .background(cardBg)
                                        .border(1.dp, glassBorderBrush, StudioChipShape12)
                                        .clickable {
                                            manager.triggerHapticFeedback(true)
                                            exportAsRingtoneMode = true
                                            engine.lastExportResult = null
                                            engine.lastExportError = null
                                            showExportSheet = true
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "🔔 Ringtone",
                                        color = textColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalModalBlurTracker provides studioBlurTracker) {
                if (pickerTarget != null) {
                    val target = pickerTarget!!
                    Box(modifier = Modifier.fillMaxSize().zIndex(200f)) {
                        StudioSongPickerSheet(
                            manager = manager,
                            title = when (target) {
                                StudioPickerTarget.SOURCE -> "Select Track to Edit"
                                StudioPickerTarget.MERGE_ADD -> "Add Track to Merge"
                                StudioPickerTarget.INSERT_CLIP -> "Select Clip to Insert"
                                StudioPickerTarget.MIXER_BASE -> "Select Base Track (Track 1)"
                                StudioPickerTarget.MIXER_OVERLAY -> "Select Overlay Track (Track 2)"
                            },
                            onSelect = { song ->
                                manager.triggerHapticFeedback(false)
                                when (target) {
                                    StudioPickerTarget.SOURCE -> engine.loadSong(song)
                                    StudioPickerTarget.MERGE_ADD -> engine.addMergeSong(song)
                                    StudioPickerTarget.INSERT_CLIP -> {
                                        engine.insertSilenceMs = 0L
                                        engine.insertClipSong = song
                                    }
                                    StudioPickerTarget.MIXER_BASE -> {
                                        engine.mixerBaseSong = song
                                        engine.outputTitle = song.title
                                    }
                                    StudioPickerTarget.MIXER_OVERLAY -> engine.mixerOverlaySong = song
                                }
                                pickerTarget = null
                            },
                            onDismiss = { pickerTarget = null }
                        )
                    }
                }

                if (showExportSheet) {
                    Box(modifier = Modifier.fillMaxSize().zIndex(200f)) {
                        StudioExportSheet(
                            manager = manager,
                            engine = engine,
                            isRingtoneMode = exportAsRingtoneMode,
                            onPickContactForRingtone = { contactRingtoneLauncher.launch(null) },
                            onDismiss = {
                                if (!engine.isExporting) showExportSheet = false
                            }
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 1: TRIM, PINCH-TO-ZOOM CLEAN TONAL WAVEFORM, SPLIT, SILENCE & INSERT
// =========================================================================

@UnstableApi
@Composable
private fun StudioTrimTab(
    manager: MusicManager,
    engine: AudioStudioEngine,
    showSplitTools: Boolean,
    onToggleSplitTools: () -> Unit,
    showInsertTools: Boolean,
    onToggleInsertTools: () -> Unit,
    onPickSong: () -> Unit,
    onPickInsertClip: () -> Unit,
    onPickVideo: () -> Unit,
    onExportSplit: () -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val cutModes = remember { StudioCutMode.values().toList() }
    val cutModeLabels = remember { cutModes.map { it.label } }
    val fadeCurves = remember { StudioFadeCurve.values().toList() }
    val equalSplitParts = remember { listOf(2, 3, 4) }

    val activeSong = engine.activeSong
    var coverBitmap by remember(activeSong?.id) {
        mutableStateOf(activeSong?.let { manager.getCachedAlbumArt(it.id) })
    }
    LaunchedEffect(activeSong?.id) {
        if (activeSong != null &&
            !manager.hasConfirmedNoAlbumArt(activeSong.id) &&
            (coverBitmap == null || coverBitmap?.isRecycled == true)
        ) {
            coverBitmap = manager.loadAlbumArtAsync(activeSong)
        }
    }
    val safeCoverBmp = coverBitmap?.takeIf { !it.isRecycled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "trim_source_card", contentType = "source_card") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape20)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape20)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(StudioThumbShape13)
                        .background(if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)),
                    contentAlignment = Alignment.Center
                ) {
                    if (safeCoverBmp != null) {
                        Image(
                            bitmap = safeCoverBmp.asImageBitmap(),
                            contentDescription = "Cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(if (engine.externalSourceUri != null) "🎬" else "🎵", fontSize = 22.sp)
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = engine.activeDisplayTitle,
                        color = textColor,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${engine.activeDisplayArtist} • ${formatTime(engine.sourceDurationMs)}",
                        color = Color(0xFF64748B),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(StudioPillShape10)
                            .background(accent.copy(alpha = 0.16f))
                            .border(1.dp, accent.copy(alpha = 0.55f), StudioPillShape10)
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                onPickSong()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Pick Song", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(StudioPillShape10)
                            .background(cardBg)
                            .border(1.dp, glassBorderBrush, StudioPillShape10)
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                onPickVideo()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Video→Audio", color = textColor, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item(key = "trim_waveform_card", contentType = "waveform_card") {
            StudioWaveformEditorCard(
                manager = manager,
                engine = engine
            )
        }

        item(key = "trim_controls_card", contentType = "controls_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassSegmentedBar(
                    items = cutModeLabels,
                    selectedIndex = cutModes.indexOf(engine.fxConfig.cutMode).coerceAtLeast(0),
                    onItemSelected = { idx ->
                        val mode = cutModes[idx]
                        if (engine.fxConfig.cutMode != mode) {
                            engine.pushUndoState()
                            engine.updateFx { it.copy(cutMode = mode) }
                        }
                    },
                    manager = manager,
                    height = 38.dp,
                    cornerRadius = 14.dp,
                    fontSize = 12.5.sp
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Fade In", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            String.format(Locale.US, "%.1fs", engine.fxConfig.fadeInSec),
                            color = accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    MelovishPillSlider(
                        value = engine.fxConfig.fadeInSec,
                        valueRange = 0f..10f,
                        onValueChange = { v ->
                            val snapped = (v * 10f).roundToInt() / 10f
                            engine.updateFx { it.copy(fadeInSec = snapped) }
                        },
                        accent = accent,
                        isDark = isDark,
                        dotCount = 10
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Fade Out", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            String.format(Locale.US, "%.1fs", engine.fxConfig.fadeOutSec),
                            color = accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    MelovishPillSlider(
                        value = engine.fxConfig.fadeOutSec,
                        valueRange = 0f..10f,
                        onValueChange = { v ->
                            val snapped = (v * 10f).roundToInt() / 10f
                            engine.updateFx { it.copy(fadeOutSec = snapped) }
                        },
                        accent = accent,
                        isDark = isDark,
                        dotCount = 10
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fadeCurves.forEach { curve ->
                        val isSel = engine.fxConfig.fadeCurve == curve
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(StudioPillShape10)
                                .background(if (isSel) accent.copy(alpha = 0.16f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                    StudioPillShape10
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.updateFx { it.copy(fadeCurve = curve) }
                                }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = curve.label,
                                color = if (isSel) accent else textColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioQuickActionChip(
                        label = "✂ Split (${engine.splitMarkersMs.size})",
                        isActive = showSplitTools || engine.splitMarkersMs.isNotEmpty(),
                        accent = accent,
                        textColor = textColor,
                        borderBrush = glassBorderBrush,
                        modifier = Modifier.weight(1f)
                    ) {
                        manager.triggerHapticFeedback(false)
                        onToggleSplitTools()
                    }
                    StudioQuickActionChip(
                        label = "✨ Auto-Trim",
                        isActive = false,
                        accent = accent,
                        textColor = textColor,
                        borderBrush = glassBorderBrush,
                        modifier = Modifier.weight(1f)
                    ) {
                        manager.triggerHapticFeedback(true)
                        val ok = engine.autoTrimSilence()
                        Toast.makeText(
                            context,
                            if (ok) "Trimmed leading & trailing silence" else "Waveform still loading...",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioQuickActionChip(
                        label = if (engine.fxConfig.reverseAudio) "↺ Reverse ON" else "↺ Reverse",
                        isActive = engine.fxConfig.reverseAudio,
                        accent = accent,
                        textColor = textColor,
                        borderBrush = glassBorderBrush,
                        modifier = Modifier.weight(1f)
                    ) {
                        manager.triggerHapticFeedback(false)
                        engine.pushUndoState()
                        engine.updateFx { it.copy(reverseAudio = !it.reverseAudio) }
                    }
                    StudioQuickActionChip(
                        label = if (engine.insertClipSong != null || engine.insertSilenceMs > 0L) "➕ Insert ON" else "➕ Insert",
                        isActive = showInsertTools || engine.insertClipSong != null || engine.insertSilenceMs > 0L,
                        accent = accent,
                        textColor = textColor,
                        borderBrush = glassBorderBrush,
                        modifier = Modifier.weight(1f)
                    ) {
                        manager.triggerHapticFeedback(false)
                        onToggleInsertTools()
                    }
                }

                AnimatedVisibility(
                    visible = showSplitTools,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StudioCardShape14)
                            .background(if (isDark) Color(0x33000000) else Color(0x12000000))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Multi-Split Track", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioQuickActionChip(
                                label = "+ Mark @ Playhead",
                                isActive = false,
                                accent = accent,
                                textColor = textColor,
                                borderBrush = glassBorderBrush,
                                modifier = Modifier.weight(1.4f)
                            ) {
                                manager.triggerHapticFeedback(false)
                                val pos = engine.previewPositionMs.takeIf { it > 500L } ?: (engine.sourceDurationMs / 2L)
                                engine.addSplitMarker(pos)
                            }
                            equalSplitParts.forEach { parts ->
                                StudioQuickActionChip(
                                    label = "${parts}x",
                                    isActive = false,
                                    accent = accent,
                                    textColor = textColor,
                                    borderBrush = glassBorderBrush,
                                    modifier = Modifier.weight(0.55f)
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    engine.splitByEqualParts(parts)
                                }
                            }
                        }

                        if (engine.splitMarkersMs.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(engine.splitMarkersMs, key = { it }) { marker ->
                                    Box(
                                        modifier = Modifier
                                            .clip(StudioPillShape10)
                                            .background(accent.copy(alpha = 0.16f))
                                            .border(1.dp, accent.copy(alpha = 0.5f), StudioPillShape10)
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                engine.removeSplitMarker(marker)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text("${formatStudioTimeMs(marker)} ✕", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(true)
                                    onExportSplit()
                                },
                                modifier = Modifier.fillMaxWidth().height(42.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = StudioChipShape12
                            ) {
                                Text(
                                    "Export ${engine.splitMarkersMs.size + 1} Split Parts",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showInsertTools,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StudioCardShape14)
                            .background(if (isDark) Color(0x33000000) else Color(0x12000000))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Insert Clip or Silence", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            if (engine.insertClipSong != null || engine.insertSilenceMs > 0L) {
                                Text(
                                    "Clear",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable {
                                        engine.insertClipSong = null
                                        engine.insertSilenceMs = 0L
                                    }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioQuickActionChip(
                                label = engine.insertClipSong?.title?.take(14) ?: "Pick Audio Clip",
                                isActive = engine.insertClipSong != null,
                                accent = accent,
                                textColor = textColor,
                                borderBrush = glassBorderBrush,
                                modifier = Modifier.weight(1f)
                            ) {
                                engine.insertTimestampMs = engine.previewPositionMs
                                onPickInsertClip()
                            }
                            StudioQuickActionChip(
                                label = if (engine.insertSilenceMs > 0L) "Silence ${engine.insertSilenceMs / 1000}s" else "+2s Silence",
                                isActive = engine.insertSilenceMs > 0L,
                                accent = accent,
                                textColor = textColor,
                                borderBrush = glassBorderBrush,
                                modifier = Modifier.weight(1f)
                            ) {
                                engine.insertClipSong = null
                                engine.insertTimestampMs = engine.previewPositionMs
                                engine.insertSilenceMs = if (engine.insertSilenceMs == 0L) 2000L else (engine.insertSilenceMs + 1000L).coerceAtMost(10000L)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Insert @ ${formatStudioTimeMs(engine.insertTimestampMs)}",
                                color = Color(0xFF64748B),
                                fontSize = 11.5.sp
                            )
                            Text(
                                text = if (engine.insertSpliceMode) "Mode: Splice (Push)" else "Mode: Overlay Mix",
                                color = accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable {
                                    engine.insertSpliceMode = !engine.insertSpliceMode
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// CLEAN SINGLE-BAR REAL DYNAMIC WAVEFORM (PINCH-TO-ZOOM 1x - 16x + drawWithCache)
// =========================================================================

@UnstableApi
@Composable
private fun StudioWaveformEditorCard(
    manager: MusicManager,
    engine: AudioStudioEngine
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val zoomPresets = remember { listOf(1f, 2f, 4f, 8f) }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    var zoomLevel by remember(engine.activeSourceUri) { mutableFloatStateOf(1f) }
    var scrollFraction by remember(engine.activeSourceUri) { mutableFloatStateOf(0f) }

    val durationMs = engine.sourceDurationMs.coerceAtLeast(1000L)
    val startFrac = (engine.trimStartMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val endFrac = (engine.trimEndMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)

    val latestStartFrac by rememberUpdatedState(startFrac)
    val latestEndFrac by rememberUpdatedState(endFrac)
    val latestDurationMs by rememberUpdatedState(durationMs)

    val visibleSpan = (1f / zoomLevel.coerceIn(1f, 16f))
    val maxScroll = (1f - visibleSpan).coerceAtLeast(0f)
    val safeScroll = scrollFraction.coerceIn(0f, maxScroll)

    val bassToneColor = remember(accent, isDark) {
        lerp(accent, Color(0xFF0F172A), 0.25f)
    }
    val trebleToneColor = remember(accent, isDark) {
        lerp(accent, Color.White, if (isDark) 0.34f else 0.22f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(StudioCardShape22)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, StudioCardShape22)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Selection: ${formatStudioTimeMs((engine.trimEndMs - engine.trimStartMs).coerceAtLeast(0L))}",
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pinch to zoom (${String.format(Locale.US, "%.1fx", zoomLevel)}) • Drag handles",
                    color = Color(0xFF64748B),
                    fontSize = 10.5.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (engine.canUndo) {
                    Box(
                        modifier = Modifier
                            .clip(StudioBadgeShape8)
                            .background(cardBg)
                            .border(1.dp, glassBorderBrush, StudioBadgeShape8)
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                engine.undo()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("↶", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (engine.canRedo) {
                    Box(
                        modifier = Modifier
                            .clip(StudioBadgeShape8)
                            .background(cardBg)
                            .border(1.dp, glassBorderBrush, StudioBadgeShape8)
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                engine.redo()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("↷", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                zoomPresets.forEach { z ->
                    val isSel = abs(zoomLevel - z) < 0.25f
                    Box(
                        modifier = Modifier
                            .clip(StudioBadgeShape8)
                            .background(if (isSel) accent else Color.Transparent)
                            .border(
                                1.dp,
                                if (isSel) accentBorderBrush else glassBorderBrush,
                                StudioBadgeShape8
                            )
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                val center = safeScroll + (visibleSpan * 0.5f)
                                zoomLevel = z
                                val newSpan = 1f / z
                                scrollFraction = (center - newSpan * 0.5f).coerceIn(0f, (1f - newSpan).coerceAtLeast(0f))
                            }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${z.toInt()}x",
                            color = if (isSel) Color.White else textColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(StudioCardShape16)
                .background(if (isDark) Color(0x55050811) else Color(0x160F172A))
                .border(1.dp, glassBorderBrush, StudioCardShape16)
                .clipToBounds()
                .pointerInput(engine.activeSourceUri) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val curSpan = 1f / zoomLevel.coerceIn(1f, 16f)
                        val curScroll = scrollFraction.coerceIn(0f, (1f - curSpan).coerceAtLeast(0f))

                        val startX = ((latestStartFrac - curScroll) / curSpan) * w
                        val endX = ((latestEndFrac - curScroll) / curSpan) * w
                        val hitRadius = 32.dp.toPx()

                        var dragMode = when {
                            abs(down.position.x - startX) <= hitRadius -> 1
                            abs(down.position.x - endX) <= hitRadius -> 2
                            else -> 0
                        }
                        if (dragMode == 1 || dragMode == 2) {
                            engine.pushUndoState()
                            manager.triggerHapticFeedback(false)
                        }

                        var moved = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.count { it.pressed }
                            if (activePointers == 0) break

                            if (activePointers >= 2) {
                                dragMode = 3
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid()

                                if (zoomChange != 1f || abs(panChange.x) > 0.5f) {
                                    moved = true
                                    val oldZoom = zoomLevel
                                    val oldSpan = 1f / oldZoom
                                    val focusFrac = (scrollFraction + (centroid.x / w) * oldSpan).coerceIn(0f, 1f)

                                    val newZoom = (oldZoom * zoomChange).coerceIn(1f, 16f)
                                    val newSpan = 1f / newZoom
                                    val panFrac = -(panChange.x / w) * newSpan
                                    val newScroll = (focusFrac - (centroid.x / w) * newSpan + panFrac)
                                        .coerceIn(0f, (1f - newSpan).coerceAtLeast(0f))

                                    zoomLevel = newZoom
                                    scrollFraction = newScroll
                                    event.changes.forEach { it.consume() }
                                }
                            } else {
                                val change = event.changes.firstOrNull() ?: break
                                val dx = change.position.x - change.previousPosition.x
                                if (abs(dx) > 1.5f) moved = true

                                val spanNow = 1f / zoomLevel.coerceIn(1f, 16f)
                                val scrollNow = scrollFraction.coerceIn(0f, (1f - spanNow).coerceAtLeast(0f))
                                val touchFrac = (scrollNow + (change.position.x / w) * spanNow).coerceIn(0f, 1f)

                                when (dragMode) {
                                    1 -> {
                                        change.consume()
                                        val newStartMs = (touchFrac * latestDurationMs).toLong()
                                        engine.updateTrimRange(newStartMs, engine.trimEndMs)
                                    }
                                    2 -> {
                                        change.consume()
                                        val newEndMs = (touchFrac * latestDurationMs).toLong()
                                        engine.updateTrimRange(engine.trimStartMs, newEndMs)
                                    }
                                    0 -> {
                                        if (zoomLevel > 1.02f && abs(dx) > 0.5f) {
                                            change.consume()
                                            val deltaFrac = -(dx / w) * spanNow
                                            scrollFraction = (scrollNow + deltaFrac).coerceIn(0f, (1f - spanNow).coerceAtLeast(0f))
                                        }
                                    }
                                }
                            }
                        }

                        if (!moved && dragMode == 0) {
                            val spanNow = 1f / zoomLevel.coerceIn(1f, 16f)
                            val scrollNow = scrollFraction.coerceIn(0f, (1f - spanNow).coerceAtLeast(0f))
                            val tapFrac = (scrollNow + (down.position.x / w) * spanNow).coerceIn(0f, 1f)
                            engine.seekPreview((tapFrac * latestDurationMs).toLong())
                            manager.triggerHapticFeedback(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (engine.isLoadingWaveform && engine.waveformData.isEmpty) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Analyzing Waveform ${(engine.waveformLoadProgress * 100).toInt()}%",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { engine.waveformLoadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.width(160.dp).height(5.dp).clip(CircleShape),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.2f)
                    )
                }
            } else {
                val wf = engine.waveformData
                val amps = wf.amplitudes
                val tones = wf.tonalBrightness
                val isRemoveMiddle = engine.fxConfig.cutMode == StudioCutMode.REMOVE_MIDDLE
                val splitMarkers = engine.splitMarkersMs

                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val midY = h / 2f
                            val barCount = 96
                            val barSlot = w / barCount
                            val barWidth = (barSlot * 0.54f).coerceAtLeast(1.8.dp.toPx())
                            val barCorner = CornerRadius(barWidth / 2f, barWidth / 2f)
                            val minBarH = 3.dp.toPx()
                            val stroke2 = 2.dp.toPx()
                            val stroke3 = 3.dp.toPx()
                            val r7 = 7.dp.toPx()
                            val r3 = 3.dp.toPx()
                            val handleYTop = 12.dp.toPx()
                            val handleYBot = h - handleYTop

                            val removeBandColor = Color(0x2EEF4444)
                            val keepBandColor = accent.copy(alpha = 0.14f)
                            val removeBarColor = Color(0xFFEF4444).copy(alpha = 0.88f)
                            val inactiveBarColor = if (isDark) {
                                Color(0xFF475569).copy(alpha = 0.72f)
                            } else {
                                Color(0xFF94A3B8).copy(alpha = 0.78f)
                            }
                            val splitMarkerColor = Color(0xFFF59E0B)
                            val playheadColor = if (isDark) Color.White else Color(0xFF0F172A)
                            val handleColor = if (isRemoveMiddle) Color(0xFFEF4444) else accent
                            val bandColor = if (isRemoveMiddle) removeBandColor else keepBandColor

                            onDrawBehind {
                                // Read previewPositionMs strictly inside Draw phase (zero parent recompositions at 25Hz)
                                val playFrac = (engine.previewPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

                                val startPx = ((startFrac - safeScroll) / visibleSpan) * w
                                val endPx = ((endFrac - safeScroll) / visibleSpan) * w

                                val selLeft = startPx.coerceIn(0f, w)
                                val selRight = endPx.coerceIn(0f, w)
                                if (selRight > selLeft) {
                                    drawRect(
                                        color = bandColor,
                                        topLeft = Offset(selLeft, 0f),
                                        size = Size(selRight - selLeft, h)
                                    )
                                }

                                val hasAmps = amps.isNotEmpty()
                                val hasTones = hasAmps && tones.size == amps.size
                                val lastAmpIdx = amps.lastIndex

                                for (i in 0 until barCount) {
                                    val barFrac = safeScroll + ((i + 0.5f) / barCount.toFloat()) * visibleSpan
                                    val amp: Float
                                    val tone: Float
                                    if (hasAmps) {
                                        val exact = barFrac * lastAmpIdx
                                        val idx0 = floor(exact).toInt().coerceIn(0, lastAmpIdx)
                                        val idx1 = (idx0 + 1).coerceAtMost(lastAmpIdx)
                                        val f = (exact - idx0).coerceIn(0f, 1f)
                                        amp = amps[idx0] * (1f - f) + amps[idx1] * f
                                        tone = if (hasTones) {
                                            tones[idx0] * (1f - f) + tones[idx1] * f
                                        } else 0.5f
                                    } else {
                                        amp = 0.16f
                                        tone = 0.5f
                                    }

                                    val inSelection = barFrac in startFrac..endFrac
                                    val barColor = when {
                                        inSelection && isRemoveMiddle -> removeBarColor
                                        inSelection -> {
                                            if (tone < 0.5f) lerp(bassToneColor, accent, tone * 2f)
                                            else lerp(accent, trebleToneColor, (tone - 0.5f) * 2f)
                                        }
                                        else -> inactiveBarColor
                                    }

                                    val barH = (amp * h * 0.78f).coerceAtLeast(minBarH)
                                    val x = i * barSlot + (barSlot - barWidth) * 0.5f
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, midY - barH * 0.5f),
                                        size = Size(barWidth, barH),
                                        cornerRadius = barCorner
                                    )
                                }

                                for (idx in splitMarkers.indices) {
                                    val mMs = splitMarkers[idx]
                                    val mFrac = (mMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    val mx = ((mFrac - safeScroll) / visibleSpan) * w
                                    if (mx in 0f..w) {
                                        drawLine(
                                            color = splitMarkerColor,
                                            start = Offset(mx, 0f),
                                            end = Offset(mx, h),
                                            strokeWidth = stroke2,
                                            pathEffect = dashEffect
                                        )
                                    }
                                }

                                val playX = ((playFrac - safeScroll) / visibleSpan) * w
                                if (playX in 0f..w) {
                                    drawLine(
                                        color = playheadColor,
                                        start = Offset(playX, 0f),
                                        end = Offset(playX, h),
                                        strokeWidth = stroke2,
                                        cap = StrokeCap.Round
                                    )
                                }

                                if (startPx in -8f..(w + 8f)) {
                                    drawLine(handleColor, Offset(startPx, 0f), Offset(startPx, h), strokeWidth = stroke3)
                                    drawCircle(handleColor, radius = r7, center = Offset(startPx, handleYTop))
                                    drawCircle(Color.White, radius = r3, center = Offset(startPx, handleYTop))
                                    drawCircle(handleColor, radius = r7, center = Offset(startPx, handleYBot))
                                }
                                if (endPx in -8f..(w + 8f)) {
                                    drawLine(handleColor, Offset(endPx, 0f), Offset(endPx, h), strokeWidth = stroke3)
                                    drawCircle(handleColor, radius = r7, center = Offset(endPx, handleYTop))
                                    drawCircle(Color.White, radius = r3, center = Offset(endPx, handleYTop))
                                    drawCircle(handleColor, radius = r7, center = Offset(endPx, handleYBot))
                                }
                            }
                        }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val viewStartMs = (safeScroll * durationMs).toLong()
            val viewEndMs = ((safeScroll + visibleSpan).coerceAtMost(1f) * durationMs).toLong()
            Text(formatStudioTimeMs(viewStartMs), color = Color(0xFF64748B), fontSize = 10.sp)
            if (zoomLevel > 1.05f) {
                Text(
                    "Reset Zoom",
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        zoomLevel = 1f
                        scrollFraction = 0f
                    }
                )
            }
            Text(formatStudioTimeMs(viewEndMs), color = Color(0xFF64748B), fontSize = 10.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.Start) {
                Text("START  ${formatStudioTimeMs(engine.trimStartMs)}", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioNudgePill("-0.1s", textColor, cardBg, glassBorderBrush) {
                        manager.triggerHapticFeedback(false)
                        engine.nudgeStart(-100L)
                    }
                    StudioNudgePill("+0.1s", textColor, cardBg, glassBorderBrush) {
                        manager.triggerHapticFeedback(false)
                        engine.nudgeStart(100L)
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text("END  ${formatStudioTimeMs(engine.trimEndMs)}", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioNudgePill("-0.1s", textColor, cardBg, glassBorderBrush) {
                        manager.triggerHapticFeedback(false)
                        engine.nudgeEnd(-100L)
                    }
                    StudioNudgePill("+0.1s", textColor, cardBg, glassBorderBrush) {
                        manager.triggerHapticFeedback(false)
                        engine.nudgeEnd(100L)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioNudgePill(
    label: String,
    textColor: Color,
    cardBg: Color,
    borderBrush: Brush,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(StudioPillShape10)
            .background(cardBg)
            .border(1.dp, borderBrush, StudioPillShape10)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(label, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StudioQuickActionChip(
    label: String,
    isActive: Boolean,
    accent: Color,
    textColor: Color,
    borderBrush: Brush,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val activeBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    Box(
        modifier = modifier
            .clip(StudioChipShape12)
            .background(if (isActive) accent.copy(alpha = 0.18f) else Color.Transparent)
            .border(
                1.1.dp,
                if (isActive) activeBorderBrush else borderBrush,
                StudioChipShape12
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) accent else textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// =========================================================================
// TAB 2: STUDIO FX (GAIN, NORMALIZE, TEMPO/PITCH, REVERB, VOICE, PAN, EQ)
// =========================================================================

@UnstableApi
@Composable
private fun StudioFxTab(
    manager: MusicManager,
    engine: AudioStudioEngine
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val reverbPresets = remember { StudioReverbPreset.values().toList() }
    val eqPresets = remember { StudioEqPreset.values().toList() }
    val voicePresets = remember { StudioVoicePreset.values().toList() }
    val channelModes = remember { StudioChannelMode.values().toList() }
    val fx = engine.fxConfig

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "fx_gain_card", contentType = "fx_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Volume & Loudness", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Reset All FX",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            manager.triggerHapticFeedback(true)
                            engine.resetFx()
                        }
                    )
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Output Gain", color = Color(0xFF64748B), fontSize = 12.5.sp)
                        Text("${(fx.gainMultiplier * 100f).roundToInt()}%", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    MelovishPillSlider(
                        value = fx.gainMultiplier,
                        valueRange = 0f..3f,
                        onValueChange = { v ->
                            val snapped = (v * 20f).roundToInt() / 20f
                            engine.updateFx { it.copy(gainMultiplier = snapped) }
                        },
                        accent = accent,
                        isDark = isDark,
                        dotCount = 12
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Auto-Normalize (-1 dB Peak)", color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("Balances quiet tracks with a soft-knee anti-clip limiter.", color = Color(0xFF64748B), fontSize = 11.5.sp)
                    }
                    Switch(
                        checked = fx.autoNormalize,
                        onCheckedChange = { enabled ->
                            manager.triggerHapticFeedback(false)
                            engine.pushUndoState()
                            engine.updateFx { it.copy(autoNormalize = enabled) }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                    )
                }
            }
        }

        item(key = "fx_tempo_pitch_card", contentType = "fx_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Tempo & Pitch", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioQuickActionChip(
                        label = "🌙 Slowed+Reverb",
                        isActive = fx.tempo < 0.90f && fx.reverbPreset != StudioReverbPreset.NONE,
                        accent = accent,
                        textColor = textColor,
                        borderBrush = glassBorderBrush,
                        modifier = Modifier.weight(1f)
                    ) {
                        manager.triggerHapticFeedback(true)
                        engine.pushUndoState()
                        engine.updateFx {
                            it.copy(
                                tempo = 0.85f,
                                pitchSemitones = -2.0f,
                                reverbPreset = StudioReverbPreset.LOFI_DREAM,
                                reverbWet = 0.42f
                            )
                        }
                    }
                    StudioQuickActionChip(
                        label = "⚡ Nightcore",
                        isActive = fx.tempo > 1.15f && fx.pitchSemitones > 1.5f,
                        accent = accent,
                        textColor = textColor,
                        borderBrush = glassBorderBrush,
                        modifier = Modifier.weight(1f)
                    ) {
                        manager.triggerHapticFeedback(true)
                        engine.pushUndoState()
                        engine.updateFx {
                            it.copy(
                                tempo = 1.25f,
                                pitchSemitones = 3.0f,
                                reverbPreset = StudioReverbPreset.NONE
                            )
                        }
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tempo (Speed)", color = Color(0xFF64748B), fontSize = 12.5.sp)
                        Text(String.format(Locale.US, "%.2fx", fx.tempo), color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    MelovishPillSlider(
                        value = fx.tempo,
                        valueRange = 0.5f..2.0f,
                        onValueChange = { v ->
                            val snapped = (v * 20f).roundToInt() / 20f
                            engine.updateFx { it.copy(tempo = snapped) }
                        },
                        accent = accent,
                        isDark = isDark,
                        dotCount = 12
                    )
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pitch Shift", color = Color(0xFF64748B), fontSize = 12.5.sp)
                        Text(
                            String.format(Locale.US, "%+.1f st", fx.pitchSemitones),
                            color = accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    MelovishPillSlider(
                        value = fx.pitchSemitones,
                        valueRange = -6f..6f,
                        onValueChange = { v ->
                            val snapped = (v * 2f).roundToInt() / 2f
                            engine.updateFx { it.copy(pitchSemitones = snapped) }
                        },
                        accent = accent,
                        isDark = isDark,
                        dotCount = 12
                    )
                }
            }
        }

        item(key = "fx_reverb_card", contentType = "fx_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Reverb & Ambience", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(reverbPresets, key = { it.name }) { preset ->
                        val isSel = fx.reverbPreset == preset
                        Box(
                            modifier = Modifier
                                .clip(StudioChipShape12)
                                .background(if (isSel) accent else Color.Transparent)
                                .border(
                                    1.1.dp,
                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                    StudioChipShape12
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.pushUndoState()
                                    engine.updateFx {
                                        it.copy(
                                            reverbPreset = preset,
                                            reverbWet = if (preset == StudioReverbPreset.NONE) 0f else preset.defaultWet
                                        )
                                    }
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Text(preset.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AnimatedVisibility(visible = fx.reverbPreset != StudioReverbPreset.NONE) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Reverb Wet Mix", color = Color(0xFF64748B), fontSize = 12.5.sp)
                            Text("${(fx.reverbWet * 100f).roundToInt()}%", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                        MelovishPillSlider(
                            value = fx.reverbWet,
                            valueRange = 0.05f..0.85f,
                            onValueChange = { v -> engine.updateFx { it.copy(reverbWet = v) } },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 8
                        )
                    }
                }
            }
        }

        item(key = "fx_eq_voice_card", contentType = "fx_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Baked Equalizer Preset", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(eqPresets, key = { it.name }) { preset ->
                        val isSel = fx.eqPreset == preset
                        Box(
                            modifier = Modifier
                                .clip(StudioChipShape12)
                                .background(if (isSel) accent else Color.Transparent)
                                .border(
                                    1.1.dp,
                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                    StudioChipShape12
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.pushUndoState()
                                    engine.updateFx { it.copy(eqPreset = preset) }
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Text(preset.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text("Voice & Character Filter", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(voicePresets, key = { it.name }) { preset ->
                        val isSel = fx.voicePreset == preset
                        Box(
                            modifier = Modifier
                                .clip(StudioChipShape12)
                                .background(if (isSel) accent else Color.Transparent)
                                .border(
                                    1.1.dp,
                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                    StudioChipShape12
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.pushUndoState()
                                    engine.updateFx { it.copy(voicePreset = preset) }
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp)
                        ) {
                            Text(preset.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item(key = "fx_channel_pan_card", contentType = "fx_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Stereo Field & Pan", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    channelModes.forEach { mode ->
                        val isSel = fx.channelMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(StudioChipShape12)
                                .background(if (isSel) accent else Color.Transparent)
                                .border(
                                    1.1.dp,
                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                    StudioChipShape12
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.pushUndoState()
                                    engine.updateFx { it.copy(channelMode = mode) }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("L / R Balance", color = Color(0xFF64748B), fontSize = 12.5.sp)
                        val panLabel = when {
                            abs(fx.pan) < 0.05f -> "Center"
                            fx.pan < 0f -> "Left ${(abs(fx.pan) * 100f).roundToInt()}%"
                            else -> "Right ${(fx.pan * 100f).roundToInt()}%"
                        }
                        Text(panLabel, color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    MelovishPillSlider(
                        value = fx.pan,
                        valueRange = -1f..1f,
                        onValueChange = { v ->
                            val snapped = if (abs(v) < 0.06f) 0f else v
                            engine.updateFx { it.copy(pan = snapped) }
                        },
                        accent = accent,
                        isDark = isDark,
                        dotCount = 10
                    )
                }
            }
        }
    }
}

// =========================================================================
// TAB 3: MULTI-TRACK MERGER & MASHUP
// =========================================================================

@UnstableApi
@Composable
private fun StudioMergeTab(
    manager: MusicManager,
    engine: AudioStudioEngine,
    onAddTrack: () -> Unit
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val mergeTransitions = remember { StudioMergeTransition.values().toList() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "merge_header_card", contentType = "merge_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Audio Merger (${engine.mergeItems.size})", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Auto-resamples mixed 44.1kHz / 48kHz tracks seamlessly.",
                            color = Color(0xFF64748B),
                            fontSize = 11.5.sp
                        )
                    }
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            onAddTrack()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = StudioChipShape12,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.pressScale()
                    ) {
                        Text("+ Add Track", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    mergeTransitions.forEach { mode ->
                        val isSel = engine.mergeTransition == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(StudioChipShape11)
                                .background(if (isSel) accent else Color.Transparent)
                                .border(
                                    1.1.dp,
                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                    StudioChipShape11
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.mergeTransition = mode
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(mode.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AnimatedVisibility(visible = engine.mergeTransition != StudioMergeTransition.GAPLESS) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                if (engine.mergeTransition == StudioMergeTransition.CROSSFADE) "Crossfade Duration" else "Silence Gap",
                                color = Color(0xFF64748B),
                                fontSize = 12.sp
                            )
                            Text(
                                String.format(Locale.US, "%.1fs", engine.mergeTransitionSec),
                                color = accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        MelovishPillSlider(
                            value = engine.mergeTransitionSec,
                            valueRange = 0.5f..8.0f,
                            onValueChange = { v ->
                                engine.mergeTransitionSec = (v * 2f).roundToInt() / 2f
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 10
                        )
                    }
                }

                if (engine.mergeItems.size >= 2) {
                    Text(
                        text = "Est. Merged Length: ${formatTime(engine.estimatedOutputDurationMs())}",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (engine.mergeItems.isEmpty()) {
            item(key = "merge_empty", contentType = "merge_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(StudioCardShape22)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                        .clickable { onAddTrack() }
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🔗", fontSize = 36.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Add 2 or more songs to merge", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Tap here to pick tracks from your Melovish library", color = Color(0xFF64748B), fontSize = 12.sp)
                    }
                }
            }
        } else {
            itemsIndexed(
                items = engine.mergeItems,
                key = { _, item -> item.uid },
                contentType = { _, _ -> "merge_item_row" }
            ) { index, item ->
                val isArtSource = engine.mergeArtworkIndex == index
                var artBmp by remember(item.song.id) { mutableStateOf(manager.getCachedAlbumArt(item.song.id)) }
                LaunchedEffect(item.song.id) {
                    if (!manager.hasConfirmedNoAlbumArt(item.song.id) &&
                        (artBmp == null || artBmp?.isRecycled == true)
                    ) {
                        artBmp = manager.loadAlbumArtAsync(item.song)
                    }
                }
                val safeArtBmp = artBmp?.takeIf { !it.isRecycled }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(StudioCardShape20)
                        .background(cardBg)
                        .border(
                            width = if (isArtSource) 1.5.dp else 1.2.dp,
                            brush = if (isArtSource) accentBorderBrush else glassBorderBrush,
                            shape = StudioCardShape20
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(StudioChipShape11)
                                .background(if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (safeArtBmp != null) {
                                Image(
                                    bitmap = safeArtBmp.asImageBitmap(),
                                    contentDescription = "Cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("🎵", fontSize = 18.sp)
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${index + 1}. ${item.song.title}",
                                color = textColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatTime(item.startMs)} – ${formatTime(item.endMs)} • Vol ${(item.volume * 100f).roundToInt()}%",
                                color = Color(0xFF64748B),
                                fontSize = 11.5.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (index > 0) {
                                Text(
                                    "▲",
                                    color = textColor,
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable {
                                        manager.triggerHapticFeedback(false)
                                        engine.moveMergeItem(index, index - 1)
                                    }.padding(4.dp)
                                )
                            }
                            if (index < engine.mergeItems.lastIndex) {
                                Text(
                                    "▼",
                                    color = textColor,
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable {
                                        manager.triggerHapticFeedback(false)
                                        engine.moveMergeItem(index, index + 1)
                                    }.padding(4.dp)
                                )
                            }
                            Text(
                                "✕",
                                color = Color(0xFFEF4444),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.removeMergeItem(item.uid)
                                }.padding(4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(StudioBadgeShape9)
                                .background(if (isArtSource) accent.copy(alpha = 0.18f) else Color.Transparent)
                                .border(
                                    1.dp,
                                    if (isArtSource) accentBorderBrush else glassBorderBrush,
                                    StudioBadgeShape9
                                )
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.mergeArtworkIndex = index
                                    engine.outputTitle = item.song.title
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isArtSource) "✓ Cover & Name" else "Use Cover",
                                color = if (isArtSource) accent else textColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        MelovishPillSlider(
                            value = item.volume,
                            valueRange = 0.2f..1.8f,
                            onValueChange = { v ->
                                engine.updateMergeItem(item.uid) { it.copy(volume = v) }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 8,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 4: DUAL-TRACK MIXER (SIMULTANEOUS OVERLAY)
// =========================================================================

@UnstableApi
@Composable
private fun StudioMixerTab(
    manager: MusicManager,
    engine: AudioStudioEngine,
    onPickBase: () -> Unit,
    onPickOverlay: () -> Unit
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "mixer_track1_card", contentType = "mixer_card") {
            StudioMixerTrackCard(
                manager = manager,
                trackLabel = "Track 1 • Base Layer (Keeps Name & Cover)",
                song = engine.mixerBaseSong,
                volume = engine.mixerBaseVolume,
                onVolumeChange = { engine.mixerBaseVolume = it },
                onPickSong = onPickBase
            )
        }

        item(key = "mixer_track2_card", contentType = "mixer_card") {
            StudioMixerTrackCard(
                manager = manager,
                trackLabel = "Track 2 • Overlay Layer (Beat / Vocals / Ambience)",
                song = engine.mixerOverlaySong,
                volume = engine.mixerOverlayVolume,
                onVolumeChange = { engine.mixerOverlayVolume = it },
                onPickSong = onPickOverlay
            )
        }

        item(key = "mixer_offset_card", contentType = "mixer_offset") {
            val maxOffsetSec = ((engine.mixerBaseSong?.duration ?: 60_000L) / 1000f).coerceIn(5f, 180f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(StudioCardShape22)
                    .background(cardBg)
                    .border(1.2.dp, glassBorderBrush, StudioCardShape22)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Track 2 Start Delay", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        formatStudioTimeMs(engine.mixerOffsetMs),
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                MelovishPillSlider(
                    value = (engine.mixerOffsetMs / 1000f).coerceIn(0f, maxOffsetSec),
                    valueRange = 0f..maxOffsetSec,
                    onValueChange = { sec ->
                        engine.mixerOffsetMs = (sec * 1000f).toLong()
                    },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 10
                )
                Text(
                    text = "Both tracks are mixed simultaneously with soft-knee peak protection.",
                    color = Color(0xFF64748B),
                    fontSize = 11.5.sp
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun StudioMixerTrackCard(
    manager: MusicManager,
    trackLabel: String,
    song: Song?,
    volume: Float,
    onVolumeChange: (Float) -> Unit,
    onPickSong: () -> Unit
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(StudioCardShape22)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, StudioCardShape22)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(trackLabel, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = song?.title ?: "No track selected",
                    color = textColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (song != null) "${song.artist.ifBlank { "Unknown" }} • ${formatTime(song.duration)}" else "Tap Pick to choose from library",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
            Button(
                onClick = {
                    manager.triggerHapticFeedback(false)
                    onPickSong()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = StudioChipShape11,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.pressScale()
            ) {
                Text(if (song == null) "Pick" else "Change", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Layer Volume", color = Color(0xFF64748B), fontSize = 12.sp)
                Text("${(volume * 100f).roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            MelovishPillSlider(
                value = volume,
                valueRange = 0f..1.5f,
                onValueChange = onVolumeChange,
                accent = accent,
                isDark = isDark,
                dotCount = 10
            )
        }
    }
}

// =========================================================================
// MELOVISH FROSTED SONG PICKER SHEET (AnimatedSheetContainer + OFF-THREAD SEARCH)
// =========================================================================

@UnstableApi
@Composable
private fun StudioSongPickerSheet(
    manager: MusicManager,
    title: String,
    onSelect: (Song) -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    var query by remember { mutableStateOf("") }

    val filtered: ImmutableList<Song> by produceState<ImmutableList<Song>>(
        initialValue = persistentListOf(),
        query,
        manager.libraryVersion
    ) {
        val q = query.trim()
        val snapshot = manager.allSongs.toList()
        if (q.isNotEmpty()) delay(60L)
        value = withContext(Dispatchers.Default) {
            if (q.isEmpty()) snapshot.toImmutableList()
            else snapshot.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.folderName.contains(q, ignoreCase = true)
            }.toImmutableList()
        }
    }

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
                .clip(StudioSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, StudioSheetShapeTop28)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(StudioHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = textColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("✕", color = Color(0xFF64748B), fontSize = 20.sp, modifier = Modifier.bounceClick { dismissSheet() }.padding(4.dp))
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search songs or artists...", color = Color(0xFF94A3B8)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = StudioCardShape14,
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            Text(
                                text = "✕",
                                color = Color(0xFF64748B),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { query = "" }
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = filtered,
                        key = { it.id },
                        contentType = { "studio_picker_song" }
                    ) { song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(StudioCardShape14)
                                .background(cardBg)
                                .border(1.dp, glassBorderBrush, StudioCardShape14)
                                .clickable { onSelect(song) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = song.title,
                                    color = textColor,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artist.ifBlank { "Unknown" }} • ${formatTime(song.duration)}",
                                    color = Color(0xFF64748B),
                                    fontSize = 11.5.sp,
                                    maxLines = 1
                                )
                            }
                            Text(formatFileSize(song.size), color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// MELOVISH FROSTED EXPORT SHEET (AnimatedSheetContainer + AUTO LIBRARY RESCAN)
// =========================================================================

@UnstableApi
@Composable
private fun StudioExportSheet(
    manager: MusicManager,
    engine: AudioStudioEngine,
    isRingtoneMode: Boolean,
    onPickContactForRingtone: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogSurface = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val outputFormats = remember { StudioOutputFormat.values().toList() }
    val bitratePresets = remember { listOf(96, 128, 192, 256, 320) }

    // Refresh Melovish library automatically when an export finishes
    LaunchedEffect(engine.lastExportResult?.uri) {
        if (engine.lastExportResult != null) {
            manager.scanStorage()
        }
    }

    AnimatedSheetContainer(
        manager = manager,
        dragToDismissEnabled = !engine.isExporting,
        onDismiss = {
            if (!engine.isExporting) onDismiss()
        }
    ) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clip(StudioSheetShapeTop28)
                .background(dialogSurface)
                .border(1.5.dp, glassBorderBrush, StudioSheetShapeTop28)
                .padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 36.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(StudioHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isRingtoneMode) "Export as Ringtone" else "Export Audio",
                            color = textColor,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Saves with original name, tags & embedded album art.",
                            color = Color(0xFF64748B),
                            fontSize = 11.5.sp
                        )
                    }
                    if (!engine.isExporting) {
                        Text("✕", color = Color(0xFF64748B), fontSize = 20.sp, modifier = Modifier.bounceClick { dismissSheet() }.padding(4.dp))
                    }
                }

                if (engine.isExporting) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StudioCardShape16)
                            .background(cardBg)
                            .border(1.dp, glassBorderBrush, StudioCardShape16)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(engine.exportStatusText.ifBlank { "Processing..." }, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(
                            progress = { engine.exportProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                            color = accent,
                            trackColor = accent.copy(alpha = 0.2f)
                        )
                        Text("${(engine.exportProgress * 100f).roundToInt()}%", color = accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Button(
                            onClick = { engine.cancelExport() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = StudioPillShape10,
                            modifier = Modifier.pressScale()
                        ) {
                            Text("Cancel Export", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (engine.lastExportResult != null) {
                    val result = engine.lastExportResult!!
                    val resolvedMime = when {
                        result.displayName.endsWith(".mp3", ignoreCase = true) -> StudioOutputFormat.MP3_DIRECT.mimeType
                        result.displayName.endsWith(".wav", ignoreCase = true) -> StudioOutputFormat.WAV_LOSSLESS.mimeType
                        else -> StudioOutputFormat.M4A_AAC.mimeType
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StudioCardShape18)
                            .background(accent.copy(alpha = 0.12f))
                            .border(1.2.dp, accent.copy(alpha = 0.55f), StudioCardShape18)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (engine.lastBatchExportCount > 1) {
                                "✓ Saved ${engine.lastBatchExportCount} split files!"
                            } else {
                                "✓ Saved Successfully!"
                            },
                            color = accent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(result.displayName, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${formatTime(result.durationMs)} • ${formatFileSize(result.sizeBytes)} • Music/Melovish Studio",
                            color = Color(0xFF64748B),
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val ok = engine.setAsDefaultRingtone(result.uri)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Set as default ringtone!" else "Allow Modify System Settings to set ringtone.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.weight(1f).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = StudioChipShape11
                            ) {
                                Text("Default Ringtone", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Button(
                                onClick = { onPickContactForRingtone() },
                                modifier = Modifier.weight(1f).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.dp, glassBorderBrush),
                                shape = StudioChipShape11
                            ) {
                                Text("Contact Ringtone", color = textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = resolvedMime
                                        putExtra(Intent.EXTRA_STREAM, result.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Audio"))
                                },
                                modifier = Modifier.weight(1f).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.dp, glassBorderBrush),
                                shape = StudioChipShape11
                            ) {
                                Text("Share", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = dismissSheet,
                                modifier = Modifier.weight(1f).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = StudioChipShape11
                            ) {
                                Text("Done", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    // Computed only when pre-export form is visible (zero wasted work during export progress ticks)
                    val estSizeBytes = engine.estimatedOutputSizeBytes()
                    val estDurationMs = engine.estimatedOutputDurationMs()
                    val mp3Notice = if (engine.outputFormat == StudioOutputFormat.MP3_DIRECT) {
                        engine.directMp3UnavailableReason()
                    } else {
                        null
                    }

                    if (!engine.lastExportError.isNullOrBlank()) {
                        Text(
                            text = "⚠ ${engine.lastExportError}",
                            color = Color(0xFFEF4444),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = engine.outputTitle,
                        onValueChange = { engine.outputTitle = it },
                        label = { Text("Output Name (Original by default)", color = Color(0xFF64748B), fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = StudioCardShape14,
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

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        outputFormats.forEach { fmt ->
                            val isSel = engine.outputFormat == fmt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(StudioChipShape12)
                                    .background(if (isSel) accent else cardBg)
                                    .border(
                                        1.2.dp,
                                        if (isSel) accentBorderBrush else glassBorderBrush,
                                        StudioChipShape12
                                    )
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        engine.outputFormat = fmt
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = fmt.label,
                                    color = if (isSel) Color.White else textColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (mp3Notice != null) {
                        Text(
                            text = "ℹ $mp3Notice",
                            color = Color(0xFFF59E0B),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val showBitratePicker = engine.outputFormat == StudioOutputFormat.MP3_DIRECT ||
                        engine.outputFormat == StudioOutputFormat.M4A_AAC
                    if (showBitratePicker) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Quality / Audio Compression (Bitrate)", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                bitratePresets.forEach { kbps ->
                                    val isSel = engine.outputBitrateKbps == kbps
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(StudioPillShape10)
                                            .background(if (isSel) accent.copy(alpha = 0.20f) else cardBg)
                                            .border(
                                                1.dp,
                                                if (isSel) accentBorderBrush else glassBorderBrush,
                                                StudioPillShape10
                                            )
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                engine.outputBitrateKbps = kbps
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${kbps}k", color = if (isSel) accent else textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(StudioChipShape12)
                            .background(cardBg)
                            .border(1.dp, glassBorderBrush, StudioChipShape12)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Est. Duration: ${formatTime(estDurationMs)}", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Est. Size: ~${formatFileSize(estSizeBytes)}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            when (engine.activeTab) {
                                StudioTab.TRIM, StudioTab.FX -> engine.exportTrimOrFx(isRingtone = isRingtoneMode)
                                StudioTab.MERGE -> engine.exportMergedTracks(isRingtone = isRingtoneMode)
                                StudioTab.MIXER -> engine.exportMixedTracks(isRingtone = isRingtoneMode)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp).pressScale(),
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = StudioCardShape14
                    ) {
                        Text(
                            text = if (isRingtoneMode) "Save Ringtone" else "Start Offline Export",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

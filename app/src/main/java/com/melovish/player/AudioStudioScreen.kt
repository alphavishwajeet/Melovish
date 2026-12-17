package com.melovish.player

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.util.UnstableApi
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun AudioStudioScreen(
    manager: MusicManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val dialogBg = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    val engine = remember(manager) { AudioStudioEngine(context.applicationContext, manager) }
    val studioListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    // Picker modes: null, "trim_song", "merge_add", "mixer_a", "mixer_b"
    var activeSongPicker by remember { mutableStateOf<String?>(null) }
    var pickerQuery by remember { mutableStateOf("") }
    var showExportSheet by remember { mutableStateOf(false) }

    val mediaExtractLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast("/") ?: "Extracted Audio"
            engine.loadExternalUri(uri, name, 180_000L)
        }
    }

    DisposableEffect(engine) {
        onDispose { engine.release() }
    }

    BackHandler(enabled = !engine.isProcessing) {
        when {
            showExportSheet -> showExportSheet = false
            activeSongPicker != null -> activeSongPicker = null
            else -> {
                manager.triggerHapticFeedback(false)
                onBack()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = studioListState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Top Header Bar
            item(key = "studio_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlassBackButton(
                            isDark = isDark,
                            onClick = {
                                if (!engine.isProcessing) {
                                    manager.triggerHapticFeedback(false)
                                    onBack()
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Audio Studio", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
                            Text("Offline Editor • Original Name & Art", fontSize = 11.5.sp, color = Color(0xFF64748B))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (engine.canUndo && engine.selectedTab == 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, RoundedCornerShape(12.dp))
                                    .clickable { engine.undoEdit() }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text("Undo", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = {
                                if (!engine.isProcessing) {
                                    manager.triggerHapticFeedback(false)
                                    showExportSheet = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Export", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            // 2. Four Studio Tabs: Trim, FX, Merge, Mixer
            item(key = "studio_tabs") {
                val tabs = listOf(0 to "Trim", 1 to "FX", 2 to "Merge", 3 to "Mixer")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tabs.forEach { (idx, label) ->
                        val isSel = engine.selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) accent else Color.Transparent)
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    engine.selectedTab = idx
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSel) Color.White else textColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Active Processing Banner (if running silence scan or export)
            if (engine.isProcessing) {
                item(key = "studio_progress") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.4.dp, accent, RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(engine.processingLabel, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${(engine.processingProgress * 100f).roundToInt()}%", color = accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { engine.processingProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = accent,
                            trackColor = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                        )
                    }
                }
            }

            // Post-Save Result Card
            val saved = engine.lastExportResult
            if (saved != null && !engine.isProcessing) {
                item(key = "studio_saved_banner") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(accent.copy(alpha = 0.14f))
                            .border(1.4.dp, accent, RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    ) {
                        Text("Saved: ${saved.displayName}", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${formatFileSize(saved.sizeBytes)} • Kept original title & cover art", color = Color(0xFF64748B), fontSize = 11.5.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { engine.playSavedResultInMelovish(saved) },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Play Track", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "audio/*"
                                        putExtra(Intent.EXTRA_STREAM, saved.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share Audio"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                border = BorderStroke(1.dp, glassBorderBrush),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Share", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // =====================================================================
            // TAB 0: TRIM, CUT, SPLIT & ZOOMABLE WAVEFORM
            // =====================================================================
            if (engine.selectedTab == 0) {
                item(key = "trim_source_card") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(20.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val coverBmp = remember(engine.activeCoverBytes) {
                            engine.activeCoverBytes?.let { bytes ->
                                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (coverBmp != null) {
                                Image(bitmap = coverBmp, contentDescription = "Cover", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Text("🎵", fontSize = 22.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = engine.activeSong?.title ?: engine.exportTitle.ifBlank { "Select Audio or Video" },
                                color = textColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${engine.activeSourceLabel} • ${formatTime(engine.activeSourceDurationMs)}",
                                color = Color(0xFF64748B),
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(1.dp, accent, RoundedCornerShape(10.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        pickerQuery = ""
                                        activeSongPicker = "trim_song"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("Track", color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(cardBg)
                                    .border(1.dp, glassBorderBrush, RoundedCornerShape(10.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        mediaExtractLauncher.launch(arrayOf("video/*", "audio/*"))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("Video/File", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Pinch-to-Zoom Waveform Card
                item(key = "trim_waveform_card") {
                    val durMs = engine.activeSourceDurationMs.coerceAtLeast(1000L)
                    val selDurationMs = (engine.trimEndMs - engine.trimStartMs).coerceAtLeast(0L)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Selection: ${formatMillisPrecise(selDurationMs)}", color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    text = if (engine.zoomScale > 1.05f) {
                                        String.format(Locale.US, "Zoom %.1fx • Pinch or drag to pan", engine.zoomScale)
                                    } else {
                                        "Pinch waveform in/out to zoom (1x–16x)"
                                    },
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(1f to "1x", 2f to "2x", 4f to "4x", 8f to "8x").forEach { (zVal, zLabel) ->
                                    val isZSel = abs(engine.zoomScale - zVal) < 0.35f && (zVal > 1f || engine.zoomScale < 1.35f)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (isZSel) accent else Color.Transparent)
                                            .border(1.dp, if (isZSel) accent else glassBorderBrush, RoundedCornerShape(9.dp))
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                engine.setZoom(zVal)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Text(zLabel, color = if (isZSel) Color.White else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        PinchZoomWaveformEditor(
                            peaks = engine.waveformPeaks,
                            isLoading = engine.isLoadingWaveform,
                            loadProgress = engine.waveformProgress,
                            durationMs = durMs,
                            startMs = engine.trimStartMs,
                            endMs = engine.trimEndMs,
                            playheadMs = engine.previewPositionMs,
                            splitMarkersMs = engine.splitMarkersMs.toList(),
                            zoomScale = engine.zoomScale,
                            panFraction = engine.panFraction,
                            accent = accent,
                            textColor = textColor,
                            isDark = isDark,
                            onTransform = { zoomFactor, panDeltaFrac ->
                                val nextZoom = (engine.zoomScale * zoomFactor).coerceIn(1f, 16f)
                                val span = 1f / nextZoom
                                val maxPan = (1f - span).coerceAtLeast(0f)
                                val nextPan = (engine.panFraction + panDeltaFrac).coerceIn(0f, maxPan)
                                engine.setZoom(nextZoom, nextPan)
                            },
                            onResetZoom = {
                                manager.triggerHapticFeedback(false)
                                engine.resetZoom()
                            },
                            onStartChange = { newStart ->
                                engine.trimStartMs = newStart.coerceIn(0L, (engine.trimEndMs - 200L).coerceAtLeast(0L))
                            },
                            onEndChange = { newEnd ->
                                engine.trimEndMs = newEnd.coerceIn((engine.trimStartMs + 200L).coerceAtMost(durMs), durMs)
                            },
                            onHandleDragStart = { engine.pushUndoSnapshot() }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Start & End Precision Readouts + -0.1s / +0.1s Nudge Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("START ${formatMillisPrecise(engine.trimStartMs)}", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NudgeChip("-0.1s", cardBg, glassBorderBrush, textColor) { engine.nudgeStart(-100L) }
                                    NudgeChip("+0.1s", cardBg, glassBorderBrush, textColor) { engine.nudgeStart(100L) }
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text("END ${formatMillisPrecise(engine.trimEndMs)}", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    NudgeChip("-0.1s", cardBg, glassBorderBrush, textColor) { engine.nudgeEnd(-100L) }
                                    NudgeChip("+0.1s", cardBg, glassBorderBrush, textColor) { engine.nudgeEnd(100L) }
                                }
                            }
                        }
                    }
                }

                // Cut Mode, Fades & Quick Actions Card
                item(key = "trim_controls_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Keep Selection vs Remove Middle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color(0x26000000) else Color(0x14000000))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StudioCutMode.values().forEach { mode ->
                                val isSel = engine.cutMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) accent else Color.Transparent)
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            engine.pushUndoSnapshot()
                                            engine.cutMode = mode
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(mode.label, color = if (isSel) Color.White else textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Fade In & Fade Out Sliders + Curve
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Fade In / Out", color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StudioFadeCurve.values().forEach { curve ->
                                    val isCSel = engine.fadeCurve == curve
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isCSel) accent.copy(alpha = 0.20f) else Color.Transparent)
                                            .border(1.dp, if (isCSel) accent else glassBorderBrush, RoundedCornerShape(8.dp))
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                engine.fadeCurve = curve
                                            }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(curve.label, color = if (isCSel) accent else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Fade In", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text(String.format(Locale.US, "%.1fs", engine.fadeInSec), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.fadeInSec,
                                valueRange = 0f..10f,
                                onValueChange = { engine.fadeInSec = ((it * 10f).roundToInt() / 10f).coerceIn(0f, 10f) },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Fade Out", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text(String.format(Locale.US, "%.1fs", engine.fadeOutSec), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.fadeOutSec,
                                valueRange = 0f..10f,
                                onValueChange = { engine.fadeOutSec = ((it * 10f).roundToInt() / 10f).coerceIn(0f, 10f) },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }

                        // Action Chips: Split Marker, Trim Silence, Reverse
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioActionPill(
                                label = if (engine.splitMarkersMs.isEmpty()) "+ Split" else "Split (${engine.splitMarkersMs.size})",
                                modifier = Modifier.weight(1f),
                                bg = cardBg,
                                borderBrush = glassBorderBrush,
                                textColor = textColor
                            ) {
                                engine.addSplitMarkerAtCurrent()
                            }
                            StudioActionPill(
                                label = "Auto-Trim",
                                modifier = Modifier.weight(1f),
                                bg = cardBg,
                                borderBrush = glassBorderBrush,
                                textColor = textColor
                            ) {
                                engine.autoTrimSilence()
                            }
                            StudioActionPill(
                                label = if (engine.fxConfig.reverse) "Reverse ON" else "Reverse",
                                modifier = Modifier.weight(1f),
                                bg = if (engine.fxConfig.reverse) accent.copy(alpha = 0.20f) else cardBg,
                                borderBrush = if (engine.fxConfig.reverse) Brush.linearGradient(listOf(accent, accent)) else glassBorderBrush,
                                textColor = if (engine.fxConfig.reverse) accent else textColor
                            ) {
                                manager.triggerHapticFeedback(false)
                                engine.updateFx { it.copy(reverse = !it.reverse) }
                            }
                        }
                    }
                }
            }

            // =====================================================================
            // TAB 1: STUDIO FX (Speed, Pitch, Reverb, Voice, Stereo/Pan, Gain)
            // =====================================================================
            if (engine.selectedTab == 1) {
                item(key = "fx_tempo_pitch") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Tempo & Pitch", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Reset FX", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { engine.resetFx() })
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Speed (Tempo)", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text(String.format(Locale.US, "%.2fx", engine.fxConfig.speed), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.fxConfig.speed,
                                valueRange = 0.5f..2.0f,
                                onValueChange = { s ->
                                    val snapped = ((s * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                                    engine.updateFx { it.copy(speed = snapped) }
                                },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 12
                            )
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Pitch Shift", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text(String.format(Locale.US, "%+.1f st", engine.fxConfig.pitchSemitones), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.fxConfig.pitchSemitones,
                                valueRange = -6f..6f,
                                onValueChange = { p ->
                                    val snapped = ((p * 2f).roundToInt() / 2f).coerceIn(-6f, 6f)
                                    engine.updateFx { it.copy(pitchSemitones = snapped) }
                                },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 12
                            )
                        }
                    }
                }

                item(key = "fx_reverb_voice") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Reverb & Spatializer", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StudioReverbPreset.values()) { rev ->
                                val isSel = engine.fxConfig.reverb == rev
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSel) accent else Color.Transparent)
                                        .border(1.dp, if (isSel) accent else glassBorderBrush, RoundedCornerShape(12.dp))
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            engine.updateFx { it.copy(reverb = rev) }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(rev.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Text("Voice & Character Presets", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(StudioVoicePreset.values()) { vp ->
                                val isSel = engine.fxConfig.voicePreset == vp
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSel) accent else Color.Transparent)
                                        .border(1.dp, if (isSel) accent else glassBorderBrush, RoundedCornerShape(12.dp))
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            engine.updateFx { it.copy(voicePreset = vp) }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(vp.label, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Stereo Width", color = Color(0xFF64748B), fontSize = 12.sp)
                                val wLabel = when {
                                    engine.fxConfig.stereoWidth < 0.05f -> "Mono"
                                    abs(engine.fxConfig.stereoWidth - 1f) < 0.05f -> "100% Stereo"
                                    else -> "${(engine.fxConfig.stereoWidth * 100f).roundToInt()}% Wide"
                                }
                                Text(wLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.fxConfig.stereoWidth,
                                valueRange = 0f..1.8f,
                                onValueChange = { w -> engine.updateFx { it.copy(stereoWidth = w) } },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Left / Right Pan", color = Color(0xFF64748B), fontSize = 12.sp)
                                val panText = when {
                                    abs(engine.fxConfig.pan) < 0.05f -> "Center"
                                    engine.fxConfig.pan < 0f -> "L ${(abs(engine.fxConfig.pan) * 100f).roundToInt()}%"
                                    else -> "R ${(engine.fxConfig.pan * 100f).roundToInt()}%"
                                }
                                Text(panText, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.fxConfig.pan,
                                valueRange = -1f..1f,
                                onValueChange = { p -> engine.updateFx { it.copy(pan = p) } },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }
                    }
                }

                item(key = "fx_gain_normalize") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Output Volume Gain", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${engine.fxConfig.gainPercent.roundToInt()}%", color = accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        MelovishPillSlider(
                            value = engine.fxConfig.gainPercent,
                            valueRange = 0f..300f,
                            onValueChange = { g -> engine.updateFx { it.copy(gainPercent = g.roundToInt().toFloat()) } },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 12
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Normalize (-1 dB Peak)", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("Balances peak loudness & applies soft-knee limiter.", color = Color(0xFF64748B), fontSize = 11.5.sp)
                            }
                            Switch(
                                checked = engine.fxConfig.autoNormalize,
                                onCheckedChange = { norm ->
                                    manager.triggerHapticFeedback(false)
                                    engine.updateFx { it.copy(autoNormalize = norm) }
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                            )
                        }
                    }
                }
            }

            // =====================================================================
            // TAB 2: MULTI-TRACK MERGER (Original Name & Art from Chosen Track)
            // =====================================================================
            if (engine.selectedTab == 2) {
                item(key = "merge_header_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Merge Queue (${engine.mergeTracks.size} tracks)", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("Auto-aligns mixed sample rates • Keeps art & name", color = Color(0xFF64748B), fontSize = 11.5.sp)
                            }
                            Button(
                                onClick = {
                                    manager.triggerHapticFeedback(false)
                                    pickerQuery = ""
                                    activeSongPicker = "merge_add"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("+ Add Track", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioMergeTransition.values().forEach { tr ->
                                val isSel = engine.mergeTransition == tr
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) accent else Color.Transparent)
                                        .border(1.dp, if (isSel) accent else glassBorderBrush, RoundedCornerShape(10.dp))
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            engine.mergeTransition = tr
                                        }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(tr.label, color = if (isSel) Color.White else textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (engine.mergeTransition != StudioMergeTransition.GAPLESS) {
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        if (engine.mergeTransition == StudioMergeTransition.CROSSFADE) "Crossfade Overlap" else "Silence Gap",
                                        color = Color(0xFF64748B),
                                        fontSize = 12.sp
                                    )
                                    Text(String.format(Locale.US, "%.1fs", engine.mergeTransitionSec), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                MelovishPillSlider(
                                    value = engine.mergeTransitionSec,
                                    valueRange = 0.5f..8.0f,
                                    onValueChange = { t -> engine.mergeTransitionSec = ((t * 2f).roundToInt() / 2f).coerceIn(0.5f, 8.0f) },
                                    accent = accent,
                                    isDark = isDark,
                                    dotCount = 10
                                )
                            }
                        }
                    }
                }

                itemsIndexed(engine.mergeTracks, key = { _, item -> item.id }) { index, item ->
                    val isArtSource = index == engine.mergeCoverSourceIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.2.dp, if (isArtSource) accent else glassBorderBrush, RoundedCornerShape(18.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "▲",
                                fontSize = 12.sp,
                                color = if (index > 0) textColor else Color(0xFF64748B),
                                modifier = Modifier.clickable(enabled = index > 0) { engine.moveMergeTrack(index, index - 1) }
                            )
                            Text(
                                text = "▼",
                                fontSize = 12.sp,
                                color = if (index < engine.mergeTracks.lastIndex) textColor else Color(0xFF64748B),
                                modifier = Modifier.clickable(enabled = index < engine.mergeTracks.lastIndex) { engine.moveMergeTrack(index, index + 1) }
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${index + 1}. ${item.song.title}", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${formatTime(item.song.duration)} • ${if (isArtSource) "Using Name & Art" else "Tap Art to use name/cover"}",
                                color = if (isArtSource) accent else Color(0xFF64748B),
                                fontSize = 11.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isArtSource) accent.copy(alpha = 0.20f) else Color.Transparent)
                                .border(1.dp, if (isArtSource) accent else glassBorderBrush, RoundedCornerShape(8.dp))
                                .clickable { engine.selectMergeCoverFromTrack(index) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text("Art", color = if (isArtSource) accent else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "✕",
                            color = Color(0xFFEF4444),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { engine.removeMergeTrack(index) }.padding(horizontal = 4.dp)
                        )
                    }
                }
            }

            // =====================================================================
            // TAB 3: DUAL-TRACK MIXER
            // =====================================================================
            if (engine.selectedTab == 3) {
                item(key = "mixer_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Dual-Track Overlay Mixer", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)

                        // Track A
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Track A (Base)", color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                Text(engine.mixerTrackA?.title ?: "None selected", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(1.dp, accent, RoundedCornerShape(10.dp))
                                    .clickable {
                                        pickerQuery = ""
                                        activeSongPicker = "mixer_a"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Pick A", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Track A Volume", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text("${engine.mixerVolA.roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.mixerVolA,
                                valueRange = 0f..150f,
                                onValueChange = { v -> engine.mixerVolA = v.roundToInt().toFloat() },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }

                        // Track B
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Track B (Overlay)", color = accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                Text(engine.mixerTrackB?.title ?: "None selected", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .border(1.dp, accent, RoundedCornerShape(10.dp))
                                    .clickable {
                                        pickerQuery = ""
                                        activeSongPicker = "mixer_b"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Pick B", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Track B Volume", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text("${engine.mixerVolB.roundToInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = engine.mixerVolB,
                                valueRange = 0f..150f,
                                onValueChange = { v -> engine.mixerVolB = v.roundToInt().toFloat() },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Track B Start Offset", color = Color(0xFF64748B), fontSize = 12.sp)
                                Text(String.format(Locale.US, "+%.1fs", engine.mixerOffsetBMs / 1000f), color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            MelovishPillSlider(
                                value = (engine.mixerOffsetBMs / 1000f).coerceIn(0f, 30f),
                                valueRange = 0f..30f,
                                onValueChange = { sec -> engine.mixerOffsetBMs = (((sec * 2f).roundToInt() / 2f) * 1000f).toLong() },
                                accent = accent,
                                isDark = isDark,
                                dotCount = 10
                            )
                        }
                    }
                }
            }
        }

        // Bottom Preview Bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .shadow(14.dp, RoundedCornerShape(22.dp), spotColor = accent)
                .clip(RoundedCornerShape(22.dp))
                .background(dialogBg)
                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .bounceClick {
                            manager.triggerHapticFeedback(true)
                            engine.togglePreview()
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    if (engine.isPreviewPlaying) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(modifier = Modifier.size(3.5.dp, 14.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                            Box(modifier = Modifier.size(3.5.dp, 14.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                        }
                    } else {
                        Canvas(modifier = Modifier.size(16.dp).offset(x = 1.dp)) {
                            val p = Path().apply {
                                moveTo(size.width * 0.2f, size.height * 0.14f)
                                lineTo(size.width * 0.86f, size.height * 0.5f)
                                lineTo(size.width * 0.2f, size.height * 0.86f)
                                close()
                            }
                            drawPath(p, Color.White)
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (engine.isPreviewPlaying) "Previewing..." else "Audition Selection",
                        color = textColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatMillisPrecise(engine.previewPositionMs),
                        color = accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (engine.isPreviewLooping) accent.copy(alpha = 0.20f) else Color.Transparent)
                        .border(1.dp, if (engine.isPreviewLooping) accent else glassBorderBrush, RoundedCornerShape(10.dp))
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            engine.isPreviewLooping = !engine.isPreviewLooping
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Loop", color = if (engine.isPreviewLooping) accent else textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        manager.triggerHapticFeedback(false)
                        showExportSheet = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Save", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Track Picker Overlay
        val pickerMode = activeSongPicker
        if (pickerMode != null) {
            val filtered = remember(pickerQuery, manager.allSongs.size) {
                val q = pickerQuery.trim()
                if (q.isEmpty()) manager.allSongs
                else manager.allSongs.filter { it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(200f)
                    .background(Color(0x88000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { activeSongPicker = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(520.dp)
                        .imePadding()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(dialogBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .clickable(enabled = false) {}
                        .padding(18.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Choose Song", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("✕", color = Color(0xFF64748B), fontSize = 20.sp, modifier = Modifier.clickable { activeSongPicker = null })
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text("Search library...", color = Color(0xFF64748B)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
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
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(cardBg)
                                    .border(1.dp, glassBorderBrush, RoundedCornerShape(14.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        when (pickerMode) {
                                            "merge_add" -> engine.addMergeSong(s)
                                            "mixer_a" -> engine.setMixerA(s)
                                            "mixer_b" -> engine.setMixerB(s)
                                            else -> engine.loadSongForEditing(s)
                                        }
                                        activeSongPicker = null
                                    }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.title, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${if (s.artist.isNotBlank()) s.artist else "Unknown"} • ${formatTime(s.duration)}", color = Color(0xFF64748B), fontSize = 11.5.sp)
                                }
                                Text("+", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Export & Compression Sheet (Preserves Original Name & Cover Art)
        if (showExportSheet) {
            val estBytes = engine.estimateCompressedBytes()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(210f)
                    .background(Color(0x88000000))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showExportSheet = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(dialogBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .clickable(enabled = false) {}
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Export Audio", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Est. size: ${formatFileSize(estBytes)} • Original cover art embedded", color = Color(0xFF64748B), fontSize = 12.sp)

                    OutlinedTextField(
                        value = engine.exportTitle,
                        onValueChange = { engine.exportTitle = it },
                        label = { Text("File Name (Original Title)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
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

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudioExportFormat.values().forEach { fmt ->
                            val isSel = engine.exportFormat == fmt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) accent else cardBg)
                                    .border(1.2.dp, if (isSel) Brush.linearGradient(listOf(accent, accent)) else glassBorderBrush, RoundedCornerShape(12.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        engine.exportFormat = fmt
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(fmt.label, color = if (isSel) Color.White else textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    AnimatedVisibility(visible = engine.exportFormat == StudioExportFormat.M4A) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(128, 192, 256, 320).forEach { kbps ->
                                val isBSel = engine.exportBitrateKbps == kbps
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isBSel) accent.copy(alpha = 0.20f) else cardBg)
                                        .border(1.dp, if (isBSel) accent else glassBorderBrush, RoundedCornerShape(10.dp))
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            engine.exportBitrateKbps = kbps
                                        }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${kbps}k", color = if (isBSel) accent else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Also flag as Ringtone", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = engine.saveAsRingtone,
                            onCheckedChange = { engine.saveAsRingtone = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showExportSheet = false },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                            border = BorderStroke(1.2.dp, glassBorderBrush),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancel", color = textColor, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                showExportSheet = false
                                engine.exportStudioOutput()
                            },
                            modifier = Modifier.weight(1.4f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Save File", color = Color.White, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinchZoomWaveformEditor(
    peaks: FloatArray,
    isLoading: Boolean,
    loadProgress: Float,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    splitMarkersMs: List<Long>,
    zoomScale: Float,
    panFraction: Float,
    accent: Color,
    textColor: Color,
    isDark: Boolean,
    onTransform: (zoomFactor: Float, panDeltaFrac: Float) -> Unit,
    onResetZoom: () -> Unit,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onHandleDragStart: () -> Unit
) {
    val latestOnTransform by rememberUpdatedState(onTransform)
    val latestOnStartChange by rememberUpdatedState(onStartChange)
    val latestOnEndChange by rememberUpdatedState(onEndChange)
    val latestOnHandleStart by rememberUpdatedState(onHandleDragStart)
    val latestOnResetZoom by rememberUpdatedState(onResetZoom)

    var activeHandle by remember { mutableIntStateOf(0) } // 0 = none, 1 = start, 2 = end

    val viewSpan = (1f / zoomScale.coerceAtLeast(1f)).coerceIn(0.06f, 1f)
    val viewStart = panFraction.coerceIn(0f, (1f - viewSpan).coerceAtLeast(0f))
    val viewEnd = (viewStart + viewSpan).coerceAtMost(1f)

    fun msToViewX(ms: Long, widthPx: Float): Float {
        val globalFrac = (ms.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        return (((globalFrac - viewStart) / viewSpan) * widthPx)
    }

    fun viewXToMs(xPx: Float, widthPx: Float): Long {
        val relFrac = (xPx / widthPx.coerceAtLeast(1f))
        val globalFrac = (viewStart + relFrac * viewSpan).coerceIn(0f, 1f)
        return (globalFrac * durationMs.coerceAtLeast(1L)).toLong()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isDark) Color(0x36000000) else Color(0x16000000))
            .border(1.dp, if (isDark) Color(0x28FFFFFF) else Color(0x20000000), RoundedCornerShape(16.dp))
            .pointerInput(zoomScale, viewSpan, viewStart, durationMs) {
                detectTransformGestures(panZoomLock = false) { _, pan, zoom, _ ->
                    if (abs(zoom - 1f) > 0.008f || (zoomScale > 1.02f && abs(pan.x) > 0.5f)) {
                        val panFracDelta = -(pan.x / size.width.coerceAtLeast(1)) * viewSpan
                        latestOnTransform(zoom, panFracDelta)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { latestOnResetZoom() }
                )
            }
    ) {
        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Extracting waveform (${(loadProgress * 100f).roundToInt()}%)...", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { loadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(0.7f).height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 14.dp)) {
                val w = size.width
                val h = size.height
                val midY = h * 0.54f
                val maxBarH = h * 0.44f

                val startX = msToViewX(startMs, w)
                val endX = msToViewX(endMs, w)

                // Highlighted selection window
                val selLeft = max(0f, min(startX, endX))
                val selRight = min(w, max(startX, endX))
                if (selRight > selLeft) {
                    drawRect(
                        color = accent.copy(alpha = 0.14f),
                        topLeft = Offset(selLeft, 0f),
                        size = Size(selRight - selLeft, h)
                    )
                }

                // Time ruler ticks at top (adapts resolution to zoom level)
                val rulerY = 4.dp.toPx()
                val stepMs = when {
                    zoomScale >= 8f -> 500L
                    zoomScale >= 4f -> 1000L
                    zoomScale >= 2f -> 5000L
                    else -> 10000L
                }
                val startTickMs = ((viewStart * durationMs).toLong() / stepMs) * stepMs
                val endTickMs = min(durationMs, (((viewEnd * durationMs).toLong() / stepMs) + 1) * stepMs)
                var tMs = startTickMs
                while (tMs <= endTickMs) {
                    val tx = msToViewX(tMs, w)
                    if (tx in 0f..w) {
                        drawLine(
                            color = textColor.copy(alpha = 0.25f),
                            start = Offset(tx, 0f),
                            end = Offset(tx, rulerY + 5.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    tMs += stepMs
                }

                // Render visible PCM peaks
                if (peaks.isNotEmpty()) {
                    val totalPeaks = peaks.size
                    val firstPeak = (viewStart * totalPeaks).toInt().coerceIn(0, totalPeaks - 1)
                    val lastPeak = (viewEnd * totalPeaks).toInt().coerceIn(firstPeak, totalPeaks - 1)
                    val visiblePeaks = (lastPeak - firstPeak + 1).coerceAtLeast(1)
                    val barStep = w / visiblePeaks.toFloat()
                    val barW = (barStep * 0.58f).coerceIn(1.5.dp.toPx(), 6.dp.toPx())

                    for (idx in firstPeak..lastPeak) {
                        val relIdx = idx - firstPeak
                        val cx = (relIdx + 0.5f) * barStep
                        val amp = peaks[idx].coerceIn(0.05f, 1f)
                        val barHalf = max(2.dp.toPx(), amp * maxBarH)
                        val inRange = cx >= startX && cx <= endX
                        val col = if (inRange) accent else textColor.copy(alpha = 0.30f)

                        drawRoundRect(
                            color = col,
                            topLeft = Offset(cx - barW / 2f, midY - barHalf),
                            size = Size(barW, barHalf * 2f),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                // Split markers
                splitMarkersMs.forEach { mMs ->
                    val mx = msToViewX(mMs, w)
                    if (mx in 0f..w) {
                        drawLine(
                            color = Color(0xFFF59E0B),
                            start = Offset(mx, 0f),
                            end = Offset(mx, h),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Playhead line
                val phX = msToViewX(playheadMs, w)
                if (phX in 0f..w) {
                    drawLine(
                        color = textColor,
                        start = Offset(phX, 0f),
                        end = Offset(phX, h),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Start & End boundary lines
                if (startX in -12f..(w + 12f)) {
                    drawLine(accent, Offset(startX, 0f), Offset(startX, h), 2.5.dp.toPx(), StrokeCap.Round)
                    drawCircle(accent, radius = 6.dp.toPx(), center = Offset(startX, 8.dp.toPx()))
                }
                if (endX in -12f..(w + 12f)) {
                    drawLine(accent, Offset(endX, 0f), Offset(endX, h), 2.5.dp.toPx(), StrokeCap.Round)
                    drawCircle(accent, radius = 6.dp.toPx(), center = Offset(endX, 8.dp.toPx()))
                }
            }

            // Touch handle overlay for single-finger Start/End dragging without blocking pinch/pan
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp)
                    .pointerInput(zoomScale, viewSpan, viewStart, startMs, endMs, durationMs) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (currentEvent.changes.size > 1) return@awaitEachGesture

                            val wPx = size.width.toFloat().coerceAtLeast(1f)
                            val sX = msToViewX(startMs, wPx)
                            val eX = msToViewX(endMs, wPx)
                            val touchX = down.position.x
                            val hitThresholdPx = 28.dp.toPx()

                            val handle = when {
                                abs(touchX - sX) <= hitThresholdPx && abs(touchX - sX) <= abs(touchX - eX) -> 1
                                abs(touchX - eX) <= hitThresholdPx -> 2
                                else -> 0
                            }

                            if (handle != 0) {
                                down.consume()
                                activeHandle = handle
                                latestOnHandleStart()
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    if (ev.changes.size > 1) break
                                    val ch = ev.changes.firstOrNull() ?: break
                                    if (!ch.pressed) break
                                    ch.consume()
                                    val targetMs = viewXToMs(ch.position.x, wPx)
                                    if (handle == 1) latestOnStartChange(targetMs) else latestOnEndChange(targetMs)
                                }
                                activeHandle = 0
                            }
                        }
                    }
            )
        }
    }
}

@Composable
private fun NudgeChip(
    label: String,
    bg: Color,
    borderBrush: Brush,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderBrush, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StudioActionPill(
    label: String,
    modifier: Modifier,
    bg: Color,
    borderBrush: Brush,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.1.dp, borderBrush, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

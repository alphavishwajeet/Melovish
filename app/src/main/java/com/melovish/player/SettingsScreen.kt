package com.melovish.player

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private enum class SettingsCardPosition {
    TOP, MIDDLE, BOTTOM, SINGLE
}

@Composable
private fun SettingsCardSlot(
    position: SettingsCardPosition,
    cardBg: Color,
    glassBorderBrush: Brush,
    topGap: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val cornerDp = 22.dp
    val outerTopPadding = if (position == SettingsCardPosition.TOP || position == SettingsCardPosition.SINGLE) topGap else 0.dp
    val innerTopPadding = if (position == SettingsCardPosition.TOP || position == SettingsCardPosition.SINGLE) 18.dp else 7.dp
    val innerBottomPadding = if (position == SettingsCardPosition.BOTTOM || position == SettingsCardPosition.SINGLE) 18.dp else 7.dp

    val cardModifier = when (position) {
        SettingsCardPosition.SINGLE -> {
            val shape = RoundedCornerShape(cornerDp)
            Modifier
                .fillMaxWidth()
                .padding(top = outerTopPadding)
                .clip(shape)
                .background(cardBg)
                .border(1.2.dp, glassBorderBrush, shape)
        }
        SettingsCardPosition.TOP -> {
            val shape = RoundedCornerShape(topStart = cornerDp, topEnd = cornerDp)
            Modifier
                .fillMaxWidth()
                .padding(top = outerTopPadding)
                .clip(shape)
                .background(cardBg)
                .drawWithCache {
                    val strokeW = 1.2.dp.toPx()
                    val half = strokeW / 2f
                    val r = (cornerDp.toPx() - half).coerceAtLeast(1f)
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(half, h)
                        lineTo(half, r + half)
                        arcTo(Rect(half, half, half + 2f * r, half + 2f * r), 180f, 90f, false)
                        lineTo(w - r - half, half)
                        arcTo(Rect(w - half - 2f * r, half, w - half, half + 2f * r), 270f, 90f, false)
                        lineTo(w - half, h)
                    }
                    val stroke = Stroke(width = strokeW)
                    onDrawWithContent {
                        drawContent()
                        drawPath(path = path, brush = glassBorderBrush, style = stroke)
                    }
                }
        }
        SettingsCardPosition.MIDDLE -> {
            Modifier
                .fillMaxWidth()
                .background(cardBg)
                .drawWithCache {
                    val strokeW = 1.2.dp.toPx()
                    val half = strokeW / 2f
                    val w = size.width
                    val h = size.height
                    onDrawWithContent {
                        drawContent()
                        drawLine(glassBorderBrush, Offset(half, 0f), Offset(half, h), strokeWidth = strokeW)
                        drawLine(glassBorderBrush, Offset(w - half, 0f), Offset(w - half, h), strokeWidth = strokeW)
                    }
                }
        }
        SettingsCardPosition.BOTTOM -> {
            val shape = RoundedCornerShape(bottomStart = cornerDp, bottomEnd = cornerDp)
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(cardBg)
                .drawWithCache {
                    val strokeW = 1.2.dp.toPx()
                    val half = strokeW / 2f
                    val r = (cornerDp.toPx() - half).coerceAtLeast(1f)
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(half, 0f)
                        lineTo(half, h - r - half)
                        arcTo(Rect(half, h - half - 2f * r, half + 2f * r, h - half), 180f, -90f, false)
                        lineTo(w - r - half, h - half)
                        arcTo(Rect(w - half - 2f * r, h - half - 2f * r, w - half, h - half), 90f, -90f, false)
                        lineTo(w - half, 0f)
                    }
                    val stroke = Stroke(width = strokeW)
                    onDrawWithContent {
                        drawContent()
                        drawPath(path = path, brush = glassBorderBrush, style = stroke)
                    }
                }
        }
    }

    Column(
        modifier = cardModifier.padding(
            start = 18.dp,
            end = 18.dp,
            top = innerTopPadding,
            bottom = innerBottomPadding
        ),
        content = content
    )
}

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun SettingsScreen(
    manager: MusicManager,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    onBackClick: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onDarkSubStyleClick: () -> Unit = {},
    onLightSubStyleClick: () -> Unit = {},
    onOpenAccentPicker: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    LaunchedEffect(Unit) {
        LyricsEngine.init(context)
        AutoEqManager.init(context)
        MelovishWidgetUpdater.loadStudioPrefs(context)
    }

    var activeSubScreen by remember { mutableStateOf<String?>(null) }
    var isBackupBusy by remember { mutableStateOf(false) }
    var backupStatusMessage by remember { mutableStateOf<String?>(null) }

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
                    Toast.makeText(context, "Backup exported successfully!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    backupStatusMessage = "⚠ Export failed: ${err.message ?: "Unknown error"}"
                    Toast.makeText(context, "Failed to export backup.", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(context, "Backup restored successfully!", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    backupStatusMessage = "⚠ Restore failed: ${err.message ?: "Invalid file"}"
                    Toast.makeText(context, "Invalid or unreadable backup file.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    BackHandler(enabled = activeSubScreen != null) {
        activeSubScreen = null
    }

    val avatarPath = manager.profileImagePath
    val existingAvatarFile by produceState<File?>(initialValue = null, key1 = avatarPath) {
        value = if (avatarPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                File(avatarPath).takeIf { it.exists() }
            }
        }
    }

    val paletteColors = remember {
        listOf(
            Color(0xFFFF2D78), // Vibrant Pink
            Color(0xFF16A34A), // Grass Green
            Color(0xFF7C3AED), // Royal Violet
            Color(0xFF0EA5E9), // Ocean Blue
            Color(0xFFF59E0B)  // Amber Gold
        )
    }
    val rainbowBrush = remember {
        Brush.sweepGradient(
            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
        )
    }
    val themeModes = remember { listOf("System", "Light", "Dark") }
    val startupTabs = remember {
        listOf(
            Pair("home", "Home"),
            Pair("library", "Library"),
            Pair("artists", "Artists")
        )
    }
    val audioOutputOptions = remember {
        listOf(
            Triple("Phone", "📱  Phone", "Built-in Speaker"),
            Triple("Speaker", "🔊  Speaker", "Ext / BT Speaker"),
            Triple("Buds", "🎧  Buds", "Earphones / BT")
        )
    }
    val lyricsDisplayModes = remember { listOf("Full-Screen", "Flip on Art") }
    val playerLayouts = remember { MusicPlayerLayout.values().toList() }
    val transitionEffects = remember { PagerTransitionEffect.values().toList() }
    val actionButtonModifier = remember { Modifier.width(92.dp).height(40.dp).pressScale() }
    val actionButtonPadding = remember { PaddingValues(horizontal = 0.dp, vertical = 0.dp) }
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = activeSubScreen,
            transitionSpec = {
                val isForward = targetState != null
                if (isForward) {
                    (slideInHorizontally(animationSpec = MelovishMotion.intOffsetSpring()) { it } + fadeIn(tween(150))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(180, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(120)))
                } else {
                    (slideInHorizontally(animationSpec = MelovishMotion.intOffsetSpring()) { -it / 4 } + fadeIn(tween(150))) togetherWith
                        (slideOutHorizontally(animationSpec = tween(170, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(120)))
                }
            },
            label = "settingsSubScreenTransition"
        ) { subScreen ->
            when (subScreen) {
                "hide_folders" -> {
                    ManageHiddenFoldersFullScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "hide_audio" -> {
                    ManageHiddenAudioFullScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "shuffle_blacklist" -> {
                    ManageShuffleBlacklistFullScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "artist_rules" -> {
                    ArtistRulesScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "bulk_renamer" -> {
                    BulkRenamerStudioScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "audio_studio" -> {
                    AudioStudioScreen(manager = manager, onBack = { activeSubScreen = null })
                }
                "friend_mode" -> {
                    DualListenScreen(manager = manager, onBack = { activeSubScreen = null })
                }
                "auto_eq" -> {
                    AutoEqProfilesScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "missing_covers" -> {
                    MissingCoverFixerScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                "widget_studio" -> {
                    WidgetStudioScreen(manager = manager, isDark = isDark, onBack = { activeSubScreen = null })
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.Top
                    ) {
                        item(key = "settings_header", contentType = "header") {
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
                                Text(text = "Settings", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = textColor)
                            }
                        }

                        // 1. Profile Section
                        item(key = "profile_section", contentType = "profile_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(cardBg)
                                    .border(1.2.dp, glassBorderBrush, RoundedCornerShape(22.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        onOpenProfile()
                                    }
                                    .padding(18.dp)
                            ) {
                                Text("Profile", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Manage your profile information and preferences.", color = Color(0xFF64748B), fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(cardBg)
                                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .shadow(4.dp, CircleShape, spotColor = accent)
                                            .clip(CircleShape)
                                            .background(cardBg)
                                            .border(2.dp, accent, CircleShape),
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

                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(manager.profileName, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                        Text(if (manager.profileEmail.isNotBlank()) manager.profileEmail else "Personal Account", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Text("›", fontSize = 22.sp, color = accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 2. Appearance Section
                        item(key = "appearance_section", contentType = "appearance_card") {
                            SettingsCardSlot(
                                position = SettingsCardPosition.SINGLE,
                                cardBg = cardBg,
                                glassBorderBrush = glassBorderBrush
                            ) {
                                Text("Appearance", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Customize theme, style variants, and accent colors.", color = Color(0xFF64748B), fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Theme", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Hold Light / Dark for variants", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.height(8.dp))

                                val selectedThemeIdx = themeModes.indexOf(manager.themeMode).coerceAtLeast(0)
                                var themeBarWidthPx by remember { mutableIntStateOf(0) }
                                val density = LocalDensity.current
                                val insetDp = 4.dp
                                val insetPx = with(density) { insetDp.toPx() }
                                val themeTabWidthPx = ((themeBarWidthPx - (insetPx * 2f)).coerceAtLeast(1f)) / themeModes.size.toFloat()
                                val animatedThemePillX by animateFloatAsState(
                                    targetValue = selectedThemeIdx * themeTabWidthPx,
                                    animationSpec = MelovishMotion.pillSpring(),
                                    label = "themeGlassPillX"
                                )
                                val themeOuterShape = RoundedCornerShape(25.dp)
                                val themePillShape = RoundedCornerShape(21.dp)

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .clip(themeOuterShape)
                                        .background(cardBg)
                                        .border(1.2.dp, glassBorderBrush, themeOuterShape)
                                        .onSizeChanged { themeBarWidthPx = it.width }
                                        .padding(insetDp)
                                ) {
                                    if (themeBarWidthPx > 0) {
                                        val pillWidthDp = with(density) { themeTabWidthPx.toDp() }
                                        Box(
                                            modifier = Modifier
                                                .offset { IntOffset(animatedThemePillX.roundToInt(), 0) }
                                                .width(pillWidthDp)
                                                .fillMaxHeight()
                                                .clip(themePillShape)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            accent.copy(alpha = if (isDark) 0.34f else 0.22f),
                                                            accent.copy(alpha = if (isDark) 0.18f else 0.10f)
                                                        )
                                                    )
                                                )
                                                .border(
                                                    1.1.dp,
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.White.copy(alpha = if (isDark) 0.55f else 0.95f),
                                                            accent.copy(alpha = 0.45f)
                                                        )
                                                    ),
                                                    themePillShape
                                                )
                                        )
                                    }

                                    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                                        themeModes.forEach { mode ->
                                            val isSel = manager.themeMode == mode
                                            val labelColor by animateColorAsState(
                                                targetValue = if (isSel) accent else textColor,
                                                animationSpec = MelovishMotion.effectSpring(),
                                                label = "themeModeLabel_$mode"
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(themePillShape)
                                                    .combinedClickable(
                                                        onClick = {
                                                            manager.triggerHapticFeedback(false)
                                                            manager.setTheme(mode)
                                                        },
                                                        onLongClick = {
                                                            manager.triggerHapticFeedback(true)
                                                            when (mode) {
                                                                "Dark" -> onDarkSubStyleClick()
                                                                "Light" -> onLightSubStyleClick()
                                                            }
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(mode, color = labelColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                    if (mode == "Dark" && isSel) {
                                                        Text(
                                                            when (manager.darkThemeSubStyle) {
                                                                DarkThemeSubStyle.AMOLED_BLACK -> "BLACK"
                                                                DarkThemeSubStyle.BLUISH -> "Slate"
                                                                DarkThemeSubStyle.EMERALD_GREEN -> "Emerald"
                                                                DarkThemeSubStyle.OLIVE_EMBER -> "Olive"
                                                                DarkThemeSubStyle.MIDNIGHT_WINE -> "Wine"
                                                                DarkThemeSubStyle.CUSTOM -> "Custom"
                                                            },
                                                            color = accent.copy(alpha = 0.85f),
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    } else if (mode == "Light" && isSel) {
                                                        Text(
                                                            when (manager.lightThemeSubStyle) {
                                                                LightThemeSubStyle.WHITE -> "White"
                                                                LightThemeSubStyle.CREAM -> "Cream"
                                                                LightThemeSubStyle.MINT_FROST -> "Mint"
                                                                LightThemeSubStyle.BUTTER_CREAM -> "Butter"
                                                                LightThemeSubStyle.LILAC_FROST -> "Lilac"
                                                                LightThemeSubStyle.CUSTOM -> "Custom"
                                                            },
                                                            color = accent.copy(alpha = 0.85f),
                                                            fontSize = 9.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Color Palette", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    paletteColors.forEach { col ->
                                        val isSel = manager.accentColor == col
                                        val swatchScale by animateFloatAsState(
                                            targetValue = if (isSel) 1.15f else 1.0f,
                                            animationSpec = MelovishMotion.snappySpring(),
                                            label = "paletteSwatchScale_${col.hashCode()}"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .graphicsLayer {
                                                    scaleX = swatchScale
                                                    scaleY = swatchScale
                                                }
                                                .clip(CircleShape)
                                                .background(col)
                                                .border(2.dp, if (isSel) Color.White else Color.Transparent, CircleShape)
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    manager.updateAccent(col)
                                                }
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(rainbowBrush)
                                            .border(2.dp, Color.White, CircleShape)
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                onOpenAccentPicker()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(Color.White))
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text("Default Startup Tab", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(8.dp))

                                LiquidGlassSegmentedBar(
                                    items = startupTabs.map { it.second },
                                    selectedIndex = startupTabs.indexOfFirst { it.first == manager.defaultStartupTab }.coerceAtLeast(0),
                                    onItemSelected = { idx -> manager.setStartupTab(startupTabs[idx].first) },
                                    manager = manager,
                                    height = 42.dp,
                                    cornerRadius = 21.dp,
                                    fontSize = 12.5.sp
                                )

                                Spacer(modifier = Modifier.height(16.dp))
                                SettingSwitchRow(
                                    icon = "🧭",
                                    title = "Compact Morph Nav on Scroll",
                                    subtitle = if (manager.isCompactNavMorphEnabled) {
                                        "Morphs nav into a compact glass orb."
                                    } else {
                                        "Slides nav bar away while scrolling."
                                    },
                                    checked = manager.isCompactNavMorphEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleCompactNavMorph(it)
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🧩", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Home Screen Widgets", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Customize 4×1, 4×2 & 4×4 frosted glass widgets.", color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "widget_studio"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Studio", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // 3. Frosted Glass Styling Section
                        item(key = "frosted_glass_section", contentType = "frosted_glass_card") {
                            SettingsCardSlot(SettingsCardPosition.SINGLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "✨",
                                    title = "Frosted Glass Effect",
                                    subtitle = "Enable glassmorphism with depth blur",
                                    checked = manager.isFrostedGlassEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(true)
                                    manager.toggleFrostedGlass(it)
                                }

                                AnimatedVisibility(
                                    visible = manager.isFrostedGlassEnabled,
                                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Glass Visibility", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            val label = when {
                                                manager.frostedGlassOpacity <= 0.25f -> "Clear"
                                                manager.frostedGlassOpacity <= 0.70f -> "Frosted"
                                                else -> "Opaque"
                                            }
                                            Text(
                                                "$label (${(manager.frostedGlassOpacity * 100).toInt()}%)",
                                                color = accent,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(34.dp)
                                                .pointerInput(Unit) {
                                                    val touchSlop = viewConfiguration.touchSlop
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                        val trackPadding = 8.dp.toPx()
                                                        val usableW = (size.width - (trackPadding * 2)).coerceAtLeast(1f)

                                                        fun processPosition(rawX: Float) {
                                                            val rawFraction = ((rawX - trackPadding) / usableW).coerceIn(0f, 1f)
                                                            val snappedStep = (rawFraction * 20f).roundToInt() / 20f
                                                            val diff = abs(rawFraction - snappedStep)
                                                            val finalFrac = if (diff < 0.022f) snappedStep else rawFraction

                                                            val oldPercent = (manager.frostedGlassOpacity * 100).toInt()
                                                            val newPercent = (finalFrac * 100).toInt()
                                                            if (newPercent != oldPercent && newPercent % 5 == 0) {
                                                                manager.triggerHapticFeedback(newPercent % 25 == 0)
                                                            }
                                                            manager.updateFrostedGlassOpacity(finalFrac)
                                                        }

                                                        var totalDx = 0f
                                                        var totalDy = 0f
                                                        var isDraggingHorizontal = false
                                                        var cancelledByVerticalScroll = false

                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                                            if (!change.pressed) {
                                                                if (!isDraggingHorizontal && !cancelledByVerticalScroll && !change.isConsumed) {
                                                                    processPosition(change.position.x)
                                                                }
                                                                break
                                                            }

                                                            if (!isDraggingHorizontal) {
                                                                val delta = change.position - change.previousPosition
                                                                totalDx += delta.x
                                                                totalDy += delta.y

                                                                if (change.isConsumed || (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx))) {
                                                                    cancelledByVerticalScroll = true
                                                                    break
                                                                }
                                                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                                                    isDraggingHorizontal = true
                                                                    change.consume()
                                                                    processPosition(change.position.x)
                                                                }
                                                            } else {
                                                                change.consume()
                                                                processPosition(change.position.x)
                                                            }
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                val centerY = size.height / 2f
                                                val trackPadding = 8.dp.toPx()
                                                val trackWidth = size.width - (trackPadding * 2)
                                                val trackHeight = 10.dp.toPx()
                                                val trackRadius = trackHeight / 2f

                                                val currentFraction = manager.frostedGlassOpacity.coerceIn(0f, 1f)
                                                val thumbCenterX = trackPadding + (currentFraction * trackWidth)

                                                val thumbIndicatorWidth = 3.5.dp.toPx()
                                                val thumbHeight = 15.dp.toPx()
                                                val clearanceGap = 4.dp.toPx()

                                                val activeEndX = (thumbCenterX - (thumbIndicatorWidth / 2f) - clearanceGap).coerceAtLeast(trackPadding)
                                                val activeFillWidth = activeEndX - trackPadding
                                                if (activeFillWidth > 0f) {
                                                    drawRoundRect(
                                                        color = accent,
                                                        topLeft = Offset(trackPadding, centerY - (trackHeight / 2f)),
                                                        size = Size(activeFillWidth, trackHeight),
                                                        cornerRadius = CornerRadius(trackRadius, trackRadius)
                                                    )
                                                }

                                                val inactiveStartX = (thumbCenterX + (thumbIndicatorWidth / 2f) + clearanceGap).coerceAtMost(trackPadding + trackWidth)
                                                val inactiveWidth = (trackPadding + trackWidth) - inactiveStartX
                                                if (inactiveWidth > 0f) {
                                                    val inactiveColor = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                                                    drawRoundRect(
                                                        color = inactiveColor,
                                                        topLeft = Offset(inactiveStartX, centerY - (trackHeight / 2f)),
                                                        size = Size(inactiveWidth, trackHeight),
                                                        cornerRadius = CornerRadius(trackRadius, trackRadius)
                                                    )

                                                    for (i in 0..20) {
                                                        val dotFraction = i / 20f
                                                        val dotX = trackPadding + (dotFraction * trackWidth)

                                                        if (dotX >= inactiveStartX + 2.dp.toPx()) {
                                                            val isProminent = (i % 5 == 0)
                                                            val dotRadius = if (isProminent) 2.4.dp.toPx() else 1.4.dp.toPx()
                                                            val dotColor = if (isProminent) accent else accent.copy(alpha = 0.55f)

                                                            drawCircle(
                                                                color = dotColor,
                                                                radius = dotRadius,
                                                                center = Offset(dotX, centerY)
                                                            )
                                                        }
                                                    }
                                                }

                                                drawRoundRect(
                                                    color = accent,
                                                    topLeft = Offset(thumbCenterX - (thumbIndicatorWidth / 2f), centerY - (thumbHeight / 2f)),
                                                    size = Size(thumbIndicatorWidth, thumbHeight),
                                                    cornerRadius = CornerRadius(thumbIndicatorWidth / 2f, thumbIndicatorWidth / 2f)
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp)
                                        ) {
                                            Text(
                                                text = "Clear",
                                                color = Color(0xFF64748B),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.align(Alignment.CenterStart)
                                            )

                                            Text(
                                                text = "Frosted",
                                                color = Color(0xFF64748B),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.align(Alignment.Center)
                                            )

                                            Text(
                                                text = "Opaque",
                                                color = Color(0xFF64748B),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.align(Alignment.CenterEnd)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Player Settings Section
                        item(key = "player_hdr_always_play", contentType = "section_top_switch") {
                            SettingsCardSlot(SettingsCardPosition.TOP, cardBg, glassBorderBrush) {
                                Text("Player Settings", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Configure playback behavior.", color = Color(0xFF64748B), fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(16.dp))
                                SettingSwitchRow(
                                    icon = "🔄",
                                    title = "Always play",
                                    subtitle = "Always play audio in background",
                                    checked = manager.isAlwaysPlay,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleAlwaysPlay(it)
                                }
                            }
                        }

                        item(key = "player_colorful", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "🎨",
                                    title = "Colourful Player",
                                    subtitle = "Player background adapts to album art.",
                                    checked = manager.isColorfulPlayer,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.isColorfulPlayer = it
                                    manager.managerScope.launch(Dispatchers.IO) {
                                        manager.prefs.edit().putBoolean("colorful_player", it).apply()
                                    }
                                }
                            }
                        }

                        item(key = "player_anim_bg", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "🌌",
                                    title = "Animated Background",
                                    subtitle = "Fluid album-art aura motion behind the player.",
                                    checked = manager.isAnimatedBackgroundEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleAnimatedBackground(it)
                                }
                            }
                        }

                        item(key = "player_reactive_glow", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "💫",
                                    title = "Reactive Album Glow",
                                    subtitle = "Beat-synced ambient halo behind album art.",
                                    checked = manager.isReactiveGlowEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleReactiveGlow(it)
                                }
                            }
                        }

                        item(key = "player_waveform", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "〰️",
                                    title = "Waveform Seekbar",
                                    subtitle = "Real audio waveform with 3D liquid glass playhead.",
                                    checked = manager.isWaveformSeekbarEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleWaveformSeekbar(it)
                                }
                            }
                        }

                        // Lyrics Display Mode Toggle (Full-Screen Immersive vs Flip on Art)
                        item(key = "player_lyrics_mode", contentType = "section_mid_segmented") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("📜", fontSize = 20.sp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Lyrics Display Mode", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = if (LyricsEngine.isFullScreenImmersiveMode) {
                                                "Apple Music–style blurred full-screen overlay."
                                            } else {
                                                "Flips album art card into synced lyrics."
                                            },
                                            color = Color(0xFF64748B),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                LiquidGlassSegmentedBar(
                                    items = lyricsDisplayModes,
                                    selectedIndex = if (LyricsEngine.isFullScreenImmersiveMode) 0 else 1,
                                    onItemSelected = { idx ->
                                        manager.triggerHapticFeedback(false)
                                        LyricsEngine.isFullScreenImmersiveMode = (idx == 0)
                                    },
                                    manager = manager,
                                    height = 42.dp,
                                    cornerRadius = 21.dp,
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        item(key = "player_resume_first", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "⏭️",
                                    title = "Resume the First File",
                                    subtitle = "Playback will only resume for the first track.",
                                    checked = manager.isResumeFirstOnly,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.isResumeFirstOnly = it
                                    manager.managerScope.launch(Dispatchers.IO) {
                                        manager.prefs.edit().putBoolean("resume_first", it).apply()
                                    }
                                }
                            }
                        }

                        item(key = "player_headset_resume", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "🎧",
                                    title = "Headset Auto-Resume",
                                    subtitle = "Auto-resume playback when buds or headphones connect.",
                                    checked = manager.isHeadsetAutoResumeEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleHeadsetAutoResume(it)
                                }
                            }
                        }

                        item(key = "player_persist_speed", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "⏱️",
                                    title = "Remember Playback Speed",
                                    subtitle = "Keep custom playback speed across tracks.",
                                    checked = manager.isPersistPlaybackSpeed,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.togglePersistPlaybackSpeed(it)
                                }
                            }
                        }

                        item(key = "player_silence_trim", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "♾️",
                                    title = "Silence Trimming",
                                    subtitle = "Automatically skips silent gaps in audio tracks.",
                                    checked = manager.isSilenceTrimmingEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleSilenceTrimming(it)
                                }
                            }
                        }

                        item(key = "player_fade_start", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "🔊",
                                    title = "Fade on start",
                                    subtitle = "Gently fades in audio when playback begins.",
                                    checked = manager.isFadeOnStart,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.isFadeOnStart = it
                                    manager.managerScope.launch(Dispatchers.IO) {
                                        manager.prefs.edit().putBoolean("fade_start", it).apply()
                                    }
                                }
                            }
                        }

                        item(key = "player_crossfade", contentType = "section_mid_expandable_slider") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "↔️",
                                    title = "Crossfade",
                                    subtitle = "Adjust the fade duration between tracks.",
                                    checked = manager.isCrossfadeEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.isCrossfadeEnabled = it
                                    manager.managerScope.launch(Dispatchers.IO) {
                                        manager.prefs.edit().putBoolean("crossfade_enabled", it).apply()
                                    }
                                }

                                AnimatedVisibility(
                                    visible = manager.isCrossfadeEnabled,
                                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Duration", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            Text("${manager.crossfadeDuration.toInt()}s", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        MelovishPillSlider(
                                            value = manager.crossfadeDuration,
                                            valueRange = 1f..12f,
                                            onValueChange = { newValue ->
                                                val targetInt = newValue.roundToInt().coerceIn(1, 12)
                                                val targetFloat = targetInt.toFloat()
                                                if (targetFloat != manager.crossfadeDuration) {
                                                    manager.triggerHapticFeedback(false)
                                                    manager.crossfadeDuration = targetFloat
                                                    manager.managerScope.launch(Dispatchers.IO) {
                                                        manager.prefs.edit().putFloat("crossfade_duration", targetFloat).apply()
                                                    }
                                                }
                                            },
                                            accent = accent,
                                            isDark = isDark,
                                            dotCount = 11
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "player_layouts", contentType = "section_mid_chips") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Text("🖼️", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Music Player Layouts", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Choose your full-screen player design", color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                    }
                                    Switch(
                                        checked = manager.isMusicPlayerLayoutsEnabled,
                                        onCheckedChange = { enabled ->
                                            manager.triggerHapticFeedback(false)
                                            manager.toggleMusicPlayerLayouts(enabled)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = accent
                                        )
                                    )
                                }

                                AnimatedVisibility(
                                    visible = manager.isMusicPlayerLayoutsEnabled,
                                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                                ) {
                                    Column {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(playerLayouts, key = { it.name }) { layout ->
                                                val isSel = manager.musicPlayerLayout == layout
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(if (isSel) accent else cardBg)
                                                        .border(
                                                            width = 1.2.dp,
                                                            brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            manager.setMusicPlayerLayout(layout)
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = layout.label,
                                                        color = if (isSel) Color.White else textColor,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "player_transitions", contentType = "section_bot_chips") {
                            SettingsCardSlot(SettingsCardPosition.BOTTOM, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Text("📲", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Swipe Transition Effect", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Select track change animation", color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                    }
                                    Switch(
                                        checked = manager.isPagerTransitionEnabled,
                                        onCheckedChange = { isEnabled ->
                                            manager.triggerHapticFeedback(false)
                                            manager.togglePagerTransitionEnabled(isEnabled)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = accent
                                        )
                                    )
                                }

                                AnimatedVisibility(
                                    visible = manager.isPagerTransitionEnabled,
                                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                                ) {
                                    Column {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(transitionEffects, key = { it.name }) { effect ->
                                                val isSel = manager.pagerTransitionEffect == effect
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(if (isSel) accent else cardBg)
                                                        .border(
                                                            width = 1.2.dp,
                                                            brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            manager.selectCustomPagerTransition(effect)
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = effect.label,
                                                        color = if (isSel) Color.White else textColor,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 5. Audio Section
                        item(key = "audio_hdr_lossless", contentType = "section_top_switch") {
                            SettingsCardSlot(SettingsCardPosition.TOP, cardBg, glassBorderBrush) {
                                Text("Audio", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Adjust audio playback settings.", color = Color(0xFF64748B), fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(16.dp))
                                SettingSwitchRow(
                                    icon = "📶",
                                    title = "Lossless Audio",
                                    subtitle = "Use Dolby Atmos and Hi-Res Audio.",
                                    checked = manager.isLosslessEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleLosslessAudio(it)
                                }
                            }
                        }

                        item(key = "audio_vol_norm", contentType = "section_mid_switch") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "🔉",
                                    title = "Volume Normalization",
                                    subtitle = "Balance track loudness using ReplayGain tags.",
                                    checked = manager.isVolumeNormalized,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleVolumeNormalization(it)
                                }
                            }
                        }

                        item(key = "audio_mono", contentType = "section_mid_expandable_slider") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                SettingSwitchRow(
                                    icon = "🎚",
                                    title = "Mono Audio",
                                    subtitle = "Combine left and right channels.",
                                    checked = manager.isMonoAudio,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleMonoAudio(it)
                                }

                                AnimatedVisibility(
                                    visible = manager.isMonoAudio,
                                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, end = 4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Channel Output", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            val balLabel = when {
                                                manager.monoChannelBalance <= -0.95f -> "Left Only"
                                                manager.monoChannelBalance >= 0.95f -> "Right Only"
                                                abs(manager.monoChannelBalance) <= 0.05f -> "Both (Center)"
                                                manager.monoChannelBalance < 0f -> "Left (${((-manager.monoChannelBalance) * 100).roundToInt()}%)"
                                                else -> "Right (${((manager.monoChannelBalance) * 100).roundToInt()}%)"
                                            }
                                            Text(balLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        MelovishPillSlider(
                                            value = manager.monoChannelBalance,
                                            valueRange = -1f..1f,
                                            onValueChange = { raw ->
                                                val snapped = when {
                                                    abs(raw) < 0.08f -> 0f
                                                    raw < -0.92f -> -1f
                                                    raw > 0.92f -> 1f
                                                    else -> (raw * 20f).roundToInt() / 20f
                                                }
                                                if (snapped != manager.monoChannelBalance) {
                                                    if (snapped == 0f || snapped == -1f || snapped == 1f) {
                                                        manager.triggerHapticFeedback(snapped == 0f)
                                                    }
                                                    manager.setMonoChannelBalance(snapped)
                                                }
                                            },
                                            accent = accent,
                                            isDark = isDark,
                                            dotCount = 10
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp)
                                        ) {
                                            Text("Left (L)", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart))
                                            Text("Both", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                                            Text("Right (R)", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterEnd))
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "audio_vol_boost", contentType = "section_mid_expandable_slider") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Text("📢", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Volume Boost", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = if (manager.isVolumeBoostEnabled) {
                                                    "Increase the maximum volume (${manager.volumeBoostLevel.toInt()}%)."
                                                } else {
                                                    "Increase the maximum volume beyond 100%."
                                                },
                                                color = Color(0xFF64748B),
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = manager.isVolumeBoostEnabled,
                                        onCheckedChange = { isEnabled ->
                                            manager.triggerHapticFeedback(false)
                                            manager.toggleVolumeBoostEnabled(isEnabled)
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = accent
                                        )
                                    )
                                }

                                AnimatedVisibility(
                                    visible = manager.isVolumeBoostEnabled,
                                    enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                    exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                                ) {
                                    Column {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        MelovishPillSlider(
                                            value = manager.volumeBoostLevel,
                                            valueRange = 100f..200f,
                                            onValueChange = { liveLevel ->
                                                val rounded = liveLevel.roundToInt().coerceIn(100, 200)
                                                if (rounded != manager.volumeBoostLevel.toInt()) {
                                                    if (rounded % 10 == 0) manager.triggerHapticFeedback(false)
                                                    manager.updateVolumeBoostSlider(rounded.toFloat())
                                                }
                                            },
                                            accent = accent,
                                            isDark = isDark,
                                            dotCount = 10
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "audio_friend_mode", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🎧", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Friend Mode", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            Text("Play different songs in L & R earbuds.", color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "friend_mode"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Open", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "audio_output_routing", contentType = "section_mid_output") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Text("Audio Output", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(8.dp))
                                LiquidGlassSegmentedBar(
                                    items = audioOutputOptions.map { it.second },
                                    selectedIndex = audioOutputOptions.indexOfFirst { it.first == manager.effectiveAudioOutput }.coerceAtLeast(0),
                                    onItemSelected = { idx ->
                                        val outputKey = audioOutputOptions[idx].first
                                        manager.triggerHapticFeedback(true)
                                        if (manager.userSelectedAudioOutput == outputKey) {
                                            manager.setAudioOutputRouting("Auto")
                                        } else {
                                            manager.setAudioOutputRouting(outputKey)
                                        }
                                    },
                                    manager = manager,
                                    height = 46.dp,
                                    cornerRadius = 23.dp,
                                    fontSize = 12.5.sp
                                )
                            }
                        }

                        item(key = "audio_auto_eq", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("🎛️", fontSize = 20.sp)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Per-Device Auto-EQ", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            val autoEqSub = if (AutoEqManager.isAutoEqEnabled) {
                                                "Active • ${AutoEqManager.activeDeviceName} (${AutoEqManager.savedProfiles.size} saved)"
                                            } else {
                                                "Auto-switch EQ & Bass on Bluetooth/wired connect."
                                            }
                                            Text(autoEqSub, color = Color(0xFF64748B), fontSize = 12.sp)
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "auto_eq"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                        border = BorderStroke(1.2.dp, glassBorderBrush),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Manage", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "audio_equalizer_row", contentType = "section_bot_eq") {
                            SettingsCardSlot(SettingsCardPosition.BOTTOM, cardBg, glassBorderBrush) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Equalizer", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        val eqSub = when {
                                            !manager.isEqEnabled -> "Off"
                                            AudioEffectsManager.isProEqModeActive -> "Pro Studio DSP"
                                            else -> manager.selectedEqPreset
                                        }
                                        Text(eqSub, color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = {
                                                manager.triggerHapticFeedback(false)
                                                onOpenEqualizer()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                            border = BorderStroke(1.2.dp, glassBorderBrush),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.pressScale()
                                        ) {
                                            Text("Adjust", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Switch(
                                            checked = manager.isEqEnabled,
                                            onCheckedChange = {
                                                manager.triggerHapticFeedback(false)
                                                manager.toggleEqualizer(it)
                                            },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = accent
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        // 6. Custom Audio Effects Section
                        item(key = "custom_audio_effects_section", contentType = "custom_dsp_card") {
                            Box(modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                                AudioEffectsSettingsSection(
                                    manager = manager,
                                    isDark = isDark
                                )
                            }
                        }

                        // 7. Content Manager Section
                        item(key = "content_hdr_hide_folders", contentType = "section_top_action") {
                            SettingsCardSlot(SettingsCardPosition.TOP, cardBg, glassBorderBrush) {
                                Text("Content Manager", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Manage what music appears in your library and how it is organized.", color = Color(0xFF64748B), fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Hide Folders", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Exclude specific folders from library.", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "hide_folders"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                        border = BorderStroke(1.2.dp, glassBorderBrush),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Manage", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "content_hide_audio", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Hide Audio", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Hide specific audio files from library.", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "hide_audio"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                        border = BorderStroke(1.2.dp, glassBorderBrush),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Manage", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "content_shuffle_blacklist", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                val blFoldersCount = manager.shuffleBlacklistedFolders.size
                                val blSongsCount = manager.shuffleBlacklistedSongIds.size
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Shuffle Blacklist", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = if (blFoldersCount == 0 && blSongsCount == 0) {
                                                "Skip specific folders or songs during Shuffle."
                                            } else {
                                                "$blFoldersCount folder(s), $blSongsCount song(s) skipped in Shuffle."
                                            },
                                            color = Color(0xFF64748B),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "shuffle_blacklist"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                        border = BorderStroke(1.2.dp, glassBorderBrush),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Manage", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "content_artist_rules", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Artist Grouping Rules", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "Min ${ArtistDataManager.minSongsForArtist} track(s) • ${ArtistDataManager.splitDelimiters.size} delimiters",
                                            color = Color(0xFF64748B),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "artist_rules"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                        border = BorderStroke(1.2.dp, glassBorderBrush),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Manage", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "content_missing_covers", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Missing-Cover Fixer", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Fetch & embed 600×600 cover art into MP3s.", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "missing_covers"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Open", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "content_bulk_renamer", contentType = "section_mid_action") {
                            SettingsCardSlot(SettingsCardPosition.MIDDLE, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Bulk Song Renamer", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Auto clean, format titles and batch rename", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "bulk_renamer"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Open", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item(key = "content_audio_studio", contentType = "section_bot_action") {
                            SettingsCardSlot(SettingsCardPosition.BOTTOM, cardBg, glassBorderBrush) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text("Audio Studio", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Trim, merge, mix & apply offline studio FX", color = Color(0xFF64748B), fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(false)
                                            activeSubScreen = "audio_studio"
                                        },
                                        modifier = actionButtonModifier,
                                        contentPadding = actionButtonPadding,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Open", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // 8. Haptics & Feedback Section
                        item(key = "haptics_section", contentType = "haptics_card") {
                            SettingsCardSlot(SettingsCardPosition.SINGLE, cardBg, glassBorderBrush) {
                                Text("Haptics & Feedback", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Configure tactile vibration responses for sliders and controls.", color = Color(0xFF64748B), fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(16.dp))

                                SettingSwitchRow(
                                    icon = "📳",
                                    title = "Haptic Feedback",
                                    subtitle = "Vibrate when adjusting sliders, switches, and scrubbers",
                                    checked = manager.isHapticsEnabled,
                                    textColor = textColor,
                                    accentColor = accent
                                ) {
                                    manager.toggleHaptics(it)
                                }
                            }
                        }

                        // 9. Backup & Restore Section
                        item(key = "backup_restore_section", contentType = "backup_card") {
                            SettingsCardSlot(SettingsCardPosition.SINGLE, cardBg, glassBorderBrush) {
                                Text("Backup & Restore", color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Saves playlists, play counts, stats & streak, artist rules, DSP & EQ curves, themes, folder colours & all preferences into one JSON file.",
                                    color = Color(0xFF64748B),
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(14.dp))

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(true)
                                            exportBackupLauncher.launch(MelovishBackupManager.defaultBackupFileName())
                                        },
                                        enabled = !isBackupBusy,
                                        modifier = Modifier.weight(1f).height(46.dp).pressScale(enabled = !isBackupBusy),
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = if (isBackupBusy) "Working..." else "Export JSON",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            manager.triggerHapticFeedback(true)
                                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        enabled = !isBackupBusy,
                                        modifier = Modifier.weight(1f).height(46.dp).pressScale(enabled = !isBackupBusy),
                                        colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                                        border = BorderStroke(1.2.dp, glassBorderBrush),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Restore JSON", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (!backupStatusMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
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
        }
    }
}

@UnstableApi
@Composable
fun DarkThemeVariantDialog(
    manager: MusicManager,
    currentStyle: DarkThemeSubStyle,
    accent: Color,
    isDark: Boolean,
    onSelect: (DarkThemeSubStyle) -> Unit,
    onOpenColorWheel: () -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val rainbowBrush = remember {
        Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
    }
    val darkOptions = remember {
        listOf(
            Triple(DarkThemeSubStyle.AMOLED_BLACK, Pair("Pure Pitch Black", "True pure AMOLED black (Default)"), Color(0xFF000000)),
            Triple(DarkThemeSubStyle.BLUISH, Pair("Midnight Bluish Slate", "Deep slate blue background"), Color(0xFF0A0F1D)),
            Triple(DarkThemeSubStyle.EMERALD_GREEN, Pair("Dark Emerald Green", "Deep forest emerald dark tint"), Color(0xFF122B16)),
            Triple(DarkThemeSubStyle.OLIVE_EMBER, Pair("Dark Olive Ember", "Deep warm dark olive tint"), Color(0xFF282712)),
            Triple(DarkThemeSubStyle.MIDNIGHT_WINE, Pair("Midnight Wine Dark", "Deep burgundy wine atmosphere"), Color(0xFF2B1419))
        )
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 6.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text("Select Dark Mode Variant", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                Text("Choose your preferred dark background aesthetic.", color = Color(0xFF64748B), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))

                darkOptions.forEach { (style, textPair, swatchColor) ->
                    val isSel = currentStyle == style
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) accent.copy(alpha = 0.15f) else cardBg)
                            .border(
                                width = 1.2.dp,
                                brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelect(style) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.4.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(textPair.first, color = if (isSel) accent else textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(textPair.second, color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                        }
                        if (isSel) Text("✓", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (currentStyle == DarkThemeSubStyle.CUSTOM) accent.copy(alpha = 0.15f) else cardBg)
                        .border(
                            width = 1.2.dp,
                            brush = if (currentStyle == DarkThemeSubStyle.CUSTOM) accentBorderBrush else glassBorderBrush,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onOpenColorWheel() }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(rainbowBrush)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Custom Dark Frosted Hue", color = if (currentStyle == DarkThemeSubStyle.CUSTOM) accent else textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Pick any custom atmosphere colour tint", color = Color(0xFF64748B), fontSize = 11.sp)
                        }
                    }
                    if (currentStyle == DarkThemeSubStyle.CUSTOM) Text("✓", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@UnstableApi
@Composable
fun LightThemeVariantDialog(
    manager: MusicManager,
    currentStyle: LightThemeSubStyle,
    accent: Color,
    isDark: Boolean,
    onSelect: (LightThemeSubStyle) -> Unit,
    onOpenColorWheel: () -> Unit,
    onDismiss: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val rainbowBrush = remember {
        Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
    }
    val lightOptions = remember {
        listOf(
            Triple(LightThemeSubStyle.WHITE, Pair("Pure Porcelain White", "Clean modern white background (Default)"), Color(0xFFF8FAFC)),
            Triple(LightThemeSubStyle.CREAM, Pair("Pale Warm Cream", "Gentle white cream background"), Color(0xFFFBF8F2)),
            Triple(LightThemeSubStyle.MINT_FROST, Pair("Soft Mint Frost", "Cool pastel mint-aqua frost tint"), Color(0xFFC7F9E5)),
            Triple(LightThemeSubStyle.BUTTER_CREAM, Pair("Warm Butter Cream", "Soft pastel butter-yellow warmth"), Color(0xFFF8F2C8)),
            Triple(LightThemeSubStyle.LILAC_FROST, Pair("Dreamy Lilac Frost", "Soft pastel lavender-lilac haze"), Color(0xFFE7D4FA))
        )
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 6.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Text("Select Light Mode Variant", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
                Text("Choose your preferred light background shade or tint.", color = Color(0xFF64748B), fontSize = 12.sp)
                Spacer(modifier = Modifier.height(6.dp))

                lightOptions.forEach { (style, textPair, swatchColor) ->
                    val isSel = currentStyle == style
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) accent.copy(alpha = 0.15f) else cardBg)
                            .border(
                                width = 1.2.dp,
                                brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelect(style) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(1.4.dp, Color(0xFF94A3B8).copy(alpha = 0.65f), CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(textPair.first, color = if (isSel) accent else textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(textPair.second, color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                        }
                        if (isSel) Text("✓", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (currentStyle == LightThemeSubStyle.CUSTOM) accent.copy(alpha = 0.15f) else cardBg)
                        .border(
                            width = 1.2.dp,
                            brush = if (currentStyle == LightThemeSubStyle.CUSTOM) accentBorderBrush else glassBorderBrush,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onOpenColorWheel() }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(rainbowBrush)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Custom Frosted Hue", color = if (currentStyle == LightThemeSubStyle.CUSTOM) accent else textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Pick any custom atmosphere colour tint", color = Color(0xFF64748B), fontSize = 11.sp)
                        }
                    }
                    if (currentStyle == LightThemeSubStyle.CUSTOM) Text("✓", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SettingSwitchRow(
    icon: String,
    title: String,
    subtitle: String,
    checked: Boolean,
    textColor: Color,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentColor
            )
        )
    }
}

// =========================================================================
// 📌 MANAGE HIDDEN FOLDERS FULL SCREEN (120Hz Glide Animation)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ManageHiddenFoldersFullScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    val allFolders by produceState(initialValue = emptyList<String>(), manager.libraryVersion, manager.rawStorageSongs.size) {
        val snapshot = manager.rawStorageSongs.toList()
        value = withContext(Dispatchers.Default) {
            snapshot.map { it.folderName }.distinct().sorted()
        }
    }

    val hiddenSet = HashSet(manager.hiddenFolders)
    val hiddenList = remember(allFolders, hiddenSet) { allFolders.filter { it in hiddenSet } }
    val visibleList = remember(allFolders, hiddenSet) { allFolders.filter { it !in hiddenSet } }

    val hiddenFoldersListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(
                isDark = isDark,
                onClick = {
                    manager.triggerHapticFeedback(false)
                    onBack()
                }
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text("Manage Folders", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Tap hidden folder to unhide, or visible to hide", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }

        LazyColumn(
            state = hiddenFoldersListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hiddenList.isNotEmpty()) {
                item(key = "hidden_folders_hdr", contentType = "section_header") {
                    Text(
                        text = "Hidden Folders (${hiddenList.size}) — Tap to Restore",
                        color = Color(0xFFE53935),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                    )
                }

                items(items = hiddenList, key = { "hidden_$it" }, contentType = { "hidden_folder_row" }) { folder ->
                    val fColor = manager.getFolderColor(folder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (isDark) Color(0x1AE53935) else Color.White)
                            .border(1.2.dp, Color(0x66E53935), RoundedCornerShape(18.dp))
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                manager.toggleHideFolder(folder)
                            }
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(42.dp))
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(folder, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("Excluded • Tap to unhide", color = Color(0xFFE57373), fontSize = 12.sp)
                            }
                        }
                        Text("👁", fontSize = 18.sp)
                    }
                }
            }

            item(key = "visible_folders_hdr", contentType = "section_header") {
                Text(
                    text = "Visible Folders (${visibleList.size}) — Tap to Exclude",
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                )
            }

            items(items = visibleList, key = { "visible_$it" }, contentType = { "visible_folder_row" }) { folder ->
                val fColor = manager.getFolderColor(folder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            manager.toggleHideFolder(folder)
                        }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        GlassmorphicFolderIcon(folderColor = fColor, modifier = Modifier.size(42.dp))
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(folder, color = textColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Active • Tap to hide", color = Color(0xFF64748B), fontSize = 12.sp)
                        }
                    }
                    Text("✓", color = Color(0xFFE91E63), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =========================================================================
// 📌 MANAGE INDIVIDUAL AUDIO FULL SCREEN
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ManageHiddenAudioFullScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    var query by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            manager.flushPendingHideAudioSync()
        }
    }

    val durationPresets = remember { listOf(5, 15, 30, 60) }
    val isMinDurationEnabled = manager.minDurationFilterSeconds > 0
    var isCustomDurationSelected by remember {
        mutableStateOf(
            manager.minDurationFilterSeconds > 0 && manager.minDurationFilterSeconds !in durationPresets
        )
    }
    var customSliderSeconds by remember {
        mutableIntStateOf(
            (if (manager.minDurationFilterSeconds > 0) manager.minDurationFilterSeconds else manager.rememberedMinDurationSec).coerceIn(1, 180)
        )
    }

    LaunchedEffect(customSliderSeconds, isCustomDurationSelected, isMinDurationEnabled) {
        if (isMinDurationEnabled && isCustomDurationSelected && customSliderSeconds != manager.minDurationFilterSeconds) {
            delay(250L)
            manager.saveRememberedMinDurationSec(customSliderSeconds)
            manager.setMinDurationFilter(customSliderSeconds)
        }
    }

    val searchedSongs by produceState(
        initialValue = emptyList<Song>(),
        query,
        manager.rawStorageSongs.size
    ) {
        val rawSnapshot = manager.rawStorageSongs.toList()
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) delay(80L)
        value = withContext(Dispatchers.Default) {
            if (trimmed.isEmpty()) rawSnapshot
            else rawSnapshot.filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.artist.contains(trimmed, ignoreCase = true)
            }
        }
    }

    val hiddenIdsSnapshot = manager.hiddenAudioIds.toHashSet()
    val filteredHidden = remember(searchedSongs, hiddenIdsSnapshot) {
        searchedSongs.filter { it.id in hiddenIdsSnapshot }
    }
    val filteredVisible = remember(searchedSongs, hiddenIdsSnapshot) {
        searchedSongs.filter { it.id !in hiddenIdsSnapshot }
    }

    val hiddenAudioListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(
                isDark = isDark,
                onClick = {
                    manager.triggerHapticFeedback(false)
                    manager.flushPendingHideAudioSync()
                    onBack()
                }
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text("Manage Audio Files", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Search and tap files to hide or unhide", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search songs to hide or unhide...", color = Color(0xFF94A3B8)) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
                focusedContainerColor = cardBg,
                unfocusedContainerColor = cardBg,
                focusedBorderColor = accent,
                unfocusedBorderColor = manager.getCurrentBorderColor(),
                cursorColor = accent
            ),
            singleLine = true
        )

        LazyColumn(
            state = hiddenAudioListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "hide_audio_min_duration_card", contentType = "min_duration_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Minimum Track Duration", color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (isMinDurationEnabled) {
                                    "Hiding tracks shorter than ${if (isCustomDurationSelected) customSliderSeconds else manager.minDurationFilterSeconds}s."
                                } else {
                                    "Hide short voice notes, notifications, and clips."
                                },
                                color = Color(0xFF64748B),
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = isMinDurationEnabled,
                            onCheckedChange = { enabled ->
                                manager.triggerHapticFeedback(false)
                                if (enabled) {
                                    val target = manager.rememberedMinDurationSec.coerceIn(1, 180)
                                    isCustomDurationSelected = target !in durationPresets
                                    customSliderSeconds = target
                                    manager.setMinDurationFilter(target)
                                } else {
                                    if (manager.minDurationFilterSeconds > 0) {
                                        manager.saveRememberedMinDurationSec(manager.minDurationFilterSeconds)
                                    }
                                    manager.setMinDurationFilter(0)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = accent
                            )
                        )
                    }

                    AnimatedVisibility(
                        visible = isMinDurationEnabled,
                        enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                        exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                durationPresets.forEach { secs ->
                                    val isSel = !isCustomDurationSelected && manager.minDurationFilterSeconds == secs
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSel) accent.copy(alpha = 0.16f) else cardBg)
                                            .border(
                                                width = if (isSel) 1.5.dp else 1.2.dp,
                                                brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                manager.triggerHapticFeedback(false)
                                                isCustomDurationSelected = false
                                                customSliderSeconds = secs
                                                manager.saveRememberedMinDurationSec(secs)
                                                manager.setMinDurationFilter(secs)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${secs}s",
                                            color = if (isSel) accent else textColor,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCustomDurationSelected) accent.copy(alpha = 0.16f) else cardBg)
                                        .border(
                                            width = if (isCustomDurationSelected) 1.5.dp else 1.2.dp,
                                            brush = if (isCustomDurationSelected) accentBorderBrush else glassBorderBrush,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            isCustomDurationSelected = true
                                            customSliderSeconds = manager.minDurationFilterSeconds.coerceIn(1, 180)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Custom",
                                        color = if (isCustomDurationSelected) accent else textColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isCustomDurationSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = isCustomDurationSelected,
                                enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
                                exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Custom Duration", color = Color(0xFF64748B), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Text("${customSliderSeconds}s", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    MelovishPillSlider(
                                        value = customSliderSeconds.toFloat(),
                                        valueRange = 1f..180f,
                                        onValueChange = { rawVal ->
                                            val rounded = rawVal.roundToInt().coerceIn(1, 180)
                                            if (rounded != customSliderSeconds) {
                                                if (rounded % 5 == 0) manager.triggerHapticFeedback(false)
                                                customSliderSeconds = rounded
                                            }
                                        },
                                        accent = accent,
                                        isDark = isDark,
                                        dotCount = 12
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredHidden.isNotEmpty()) {
                item(key = "hidden_audio_hdr", contentType = "section_header") {
                    Text(
                        text = "Hidden Audio (${filteredHidden.size}) — Tap to Restore",
                        color = Color(0xFFE53935),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }

                items(items = filteredHidden, key = { "hidden_${it.id}" }, contentType = { "hidden_audio_row" }) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (isDark) Color(0x1AE53935) else Color.White)
                            .border(1.2.dp, Color(0x66E53935), RoundedCornerShape(18.dp))
                            .clickable {
                                manager.triggerHapticFeedback(false)
                                manager.toggleHideAudio(song.id)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text("🎵", fontSize = 22.sp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(song.title, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${formatFileSize(song.size)} • ${if (song.artist.isNotBlank()) song.artist else "Unknown"} • Hidden", color = Color(0xFFE57373), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        Text("👁️", fontSize = 18.sp)
                    }
                }
            }

            item(key = "visible_audio_hdr", contentType = "section_header") {
                Text(
                    text = "Visible Audio (${filteredVisible.size}) — Tap to Exclude",
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                )
            }

            items(items = filteredVisible, key = { "visible_${it.id}" }, contentType = { "visible_audio_row" }) { song ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, RoundedCornerShape(18.dp))
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            manager.toggleHideAudio(song.id)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text("🎵", fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(song.title, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatFileSize(song.size)} • ${if (song.artist.isNotBlank()) song.artist else "Unknown"}", color = Color(0xFF64748B), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    Text("✓", color = Color(0xFFE91E63), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =========================================================================
// 📌 SHUFFLE BLACKLIST MANAGER SCREEN (Liquid Glass Tabs + 120Hz Glide)
// =========================================================================

@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun ManageShuffleBlacklistFullScreen(
    manager: MusicManager,
    isDark: Boolean,
    onBack: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    var selectedTab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val foldersListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val songsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val allFolders by produceState(initialValue = emptyList<String>(), manager.libraryVersion, manager.allSongs.size) {
        val snapshot = manager.allSongs.toList()
        value = withContext(Dispatchers.Default) {
            snapshot.map { it.folderName }.distinct().sorted()
        }
    }

    val blFolderSet = HashSet(manager.shuffleBlacklistedFolders)
    val blFolders = remember(allFolders, blFolderSet) { allFolders.filter { it in blFolderSet } }
    val activeFolders = remember(allFolders, blFolderSet) { allFolders.filter { it !in blFolderSet } }

    val blSongSet = HashSet(manager.shuffleBlacklistedSongIds)
    val songListsPair by produceState(
        initialValue = Pair(emptyList<Song>(), emptyList<Song>()),
        query,
        manager.libraryVersion,
        manager.allSongs.size,
        blSongSet
    ) {
        val snapshot = manager.allSongs.toList()
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) delay(80L)
        value = withContext(Dispatchers.Default) {
            val bl = ArrayList<Song>()
            val ok = ArrayList<Song>(snapshot.size)
            for (song in snapshot) {
                val matches = trimmed.isEmpty() ||
                    song.title.contains(trimmed, ignoreCase = true) ||
                    song.artist.contains(trimmed, ignoreCase = true)
                if (!matches) continue
                if (song.id in blSongSet) bl.add(song) else ok.add(song)
            }
            bl to ok
        }
    }
    val blSongs = songListsPair.first
    val activeSongs = songListsPair.second

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(
                isDark = isDark,
                onClick = {
                    manager.triggerHapticFeedback(false)
                    onBack()
                }
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text("Shuffle Blacklist", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("Excluded items stay in library but skip during Shuffle", color = Color(0xFF64748B), fontSize = 11.5.sp)
            }
        }

        LiquidGlassSegmentedBar(
            items = listOf(
                "Folders (${blFolders.size})",
                "Songs (${manager.shuffleBlacklistedSongIds.size})"
            ),
            selectedIndex = selectedTab,
            onItemSelected = { selectedTab = it },
            manager = manager,
            height = 42.dp,
            cornerRadius = 21.dp
        )

        AnimatedVisibility(
            visible = selectedTab == 1,
            enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(140)),
            exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(110))
        ) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search songs...", color = Color(0xFF94A3B8)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedContainerColor = cardBg,
                        unfocusedContainerColor = cardBg,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = manager.getCurrentBorderColor(),
                        cursorColor = accent
                    ),
                    singleLine = true
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                fadeIn(tween(130)) togetherWith fadeOut(tween(100))
            },
            modifier = Modifier.weight(1f),
            label = "shuffleBlacklistTabSlide"
        ) { tab ->
            if (tab == 0) {
                LazyColumn(
                    state = foldersListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (blFolders.isNotEmpty()) {
                        item(key = "bl_folders_hdr", contentType = "section_header") {
                            Text("Skipped in Shuffle (${blFolders.size}) — Tap to Include", color = Color(0xFFE53935), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        items(blFolders, key = { "bl_f_$it" }, contentType = { "bl_folder_row" }) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isDark) Color(0x1AE53935) else Color.White)
                                    .border(1.2.dp, Color(0x66E53935), RoundedCornerShape(16.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        manager.toggleShuffleBlacklistFolder(folder)
                                    }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    GlassmorphicFolderIcon(folderColor = manager.getFolderColor(folder), modifier = Modifier.size(38.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(folder, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Text("Excluded from Shuffle", color = Color(0xFFE57373), fontSize = 11.5.sp)
                                    }
                                }
                                Text("🚫", fontSize = 18.sp)
                            }
                        }
                    }

                    item(key = "ok_folders_hdr", contentType = "section_header") {
                        Text("Included in Shuffle (${activeFolders.size}) — Tap to Skip", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(activeFolders, key = { "ok_f_$it" }, contentType = { "ok_folder_row" }) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                                .clip(RoundedCornerShape(16.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleShuffleBlacklistFolder(folder)
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                GlassmorphicFolderIcon(folderColor = manager.getFolderColor(folder), modifier = Modifier.size(38.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(folder, color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("✓", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = songsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (blSongs.isNotEmpty()) {
                        item(key = "bl_songs_hdr", contentType = "section_header") {
                            Text("Skipped in Shuffle (${blSongs.size}) — Tap to Include", color = Color(0xFFE53935), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        items(blSongs, key = { "bl_s_${it.id}" }, contentType = { "bl_song_row" }) { song ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isDark) Color(0x1AE53935) else Color.White)
                                    .border(1.2.dp, Color(0x66E53935), RoundedCornerShape(16.dp))
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        manager.toggleShuffleBlacklistSong(song.id)
                                    }
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(song.title, color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${song.folderName} • Excluded from Shuffle", color = Color(0xFFE57373), fontSize = 11.5.sp, maxLines = 1)
                                }
                                Text("🚫", fontSize = 18.sp)
                            }
                        }
                    }

                    item(key = "ok_songs_hdr", contentType = "section_header") {
                        Text("Included in Shuffle (${activeSongs.size}) — Tap to Skip", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(activeSongs, key = { "ok_s_${it.id}" }, contentType = { "ok_song_row" }) { song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.88f))
                                .clip(RoundedCornerShape(16.dp))
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, RoundedCornerShape(16.dp))
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    manager.toggleShuffleBlacklistSong(song.id)
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(song.title, color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${formatFileSize(song.size)} • ${if (song.artist.isNotBlank()) song.artist else "Unknown"}", color = Color(0xFF64748B), fontSize = 11.5.sp, maxLines = 1)
                            }
                            Text("✓", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@UnstableApi
@Composable
fun CircularColorPickerDialog(
    manager: MusicManager,
    title: String = "Select Accent / Glass Tint",
    currentColor: Color,
    onColorSelected: (Color) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(currentColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(currentColor.toArgb(), it) }
    }
    var hue by remember(currentColor) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(currentColor) { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 1f)) }
    var value by remember(currentColor) { mutableFloatStateOf(initialHsv[2].coerceIn(0f, 1f)) }
    val selectedColor = remember(hue, sat, value) {
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    }
    val sweepColors = remember {
        (0..360 step 30).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it.toFloat(), 1f, 1f))) }
    }

    val textColor = manager.getCurrentTextColor()

    AnimatedCenterDialog(manager = manager, onDismiss = onDismiss) { dismissDialog ->
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(28.dp))
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, manager.getGlassBorderBrush(), RoundedCornerShape(28.dp))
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
                        val pureHueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                        drawCircle(brush = Brush.sweepGradient(sweepColors, center), radius = radius - (ringThickness / 2f), style = Stroke(width = ringThickness))

                        val thumbRad = Math.toRadians(hue.toDouble())
                        val thumbDist = (radius - (ringThickness / 2f)).toDouble()
                        val thumbPos = Offset((center.x.toDouble() + (thumbDist * cos(thumbRad))).toFloat(), (center.y.toDouble() + (thumbDist * sin(thumbRad))).toFloat())
                        drawCircle(Color.White, radius = 12.dp.toPx(), center = thumbPos, style = Stroke(3.dp.toPx()))
                        drawCircle(pureHueColor, radius = 9.dp.toPx(), center = thumbPos)

                        val halfBox = (radius * 0.55f)
                        val boxTopLeft = Offset(center.x - halfBox, center.y - halfBox)
                        val boxSize = Size(halfBox * 2f, halfBox * 2f)
                        drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)), topLeft = boxTopLeft, size = boxSize)
                        drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), topLeft = boxTopLeft, size = boxSize)
                        val targetPos = Offset(boxTopLeft.x + (sat * boxSize.width), boxTopLeft.y + ((1f - value) * boxSize.height))
                        drawCircle(Color.White, radius = 8.dp.toPx(), center = targetPos, style = Stroke(2.5f.dp.toPx()))
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        onColorSelected(selectedColor)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = selectedColor)
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

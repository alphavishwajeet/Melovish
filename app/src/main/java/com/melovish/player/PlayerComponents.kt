package com.melovish.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Hoisted shapes & brushes (zero per-frame / per-recomposition allocations at 120Hz/165Hz+)
private val PlayerSheetShape28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val PlayerCardShape33 = RoundedCornerShape(33.dp)
private val PlayerCardShape32 = RoundedCornerShape(32.dp)
private val PlayerCardShape30 = RoundedCornerShape(30.dp)
private val PlayerCardShape28 = RoundedCornerShape(28.dp)
private val PlayerCardShape26 = RoundedCornerShape(26.dp)
private val PlayerCardShape24 = RoundedCornerShape(24.dp)
private val PlayerCardShape23 = RoundedCornerShape(23.dp)
private val PlayerCardShape22 = RoundedCornerShape(22.dp)
private val PlayerCardShape18 = RoundedCornerShape(18.dp)
private val PlayerCardShape16 = RoundedCornerShape(16.dp)
private val PlayerCardShape14 = RoundedCornerShape(14.dp)
private val PlayerCardShape12 = RoundedCornerShape(12.dp)
private val PlayerCardShape11 = RoundedCornerShape(11.dp)
private val PlayerCardShape10 = RoundedCornerShape(10.dp)
private val PlayerChipShape9 = RoundedCornerShape(9.dp)
private val PlayerChipShape8 = RoundedCornerShape(8.dp)
private val PlayerChipShape7 = RoundedCornerShape(7.dp)
private val PlayerHandleShape3 = RoundedCornerShape(3.dp)
private val PlayerBarShape2 = RoundedCornerShape(2.dp)
private val PlayerRetroBottomLipShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
private val PlayerZeroCornerShape = RoundedCornerShape(0.dp)

private val PlayerEdgeFadeMaskBrush = Brush.verticalGradient(
    0.0f to Color.Black,
    0.82f to Color.Black,
    0.90f to Color.Black.copy(alpha = 0.62f),
    0.96f to Color.Black.copy(alpha = 0.18f),
    1.0f to Color.Transparent
)
private val PlayerGlassBackdropScrimBrush = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.42f),
        Color.Black.copy(alpha = 0.56f),
        Color.Black.copy(alpha = 0.72f)
    )
)
private val PlayerGlassBorderWhite55 = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.15f))
)
private val PlayerGlassBorderWhite45 = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.12f))
)
private val PlayerGlassBorderWhite36 = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.10f))
)
private val VinylGrooveSweepBrush = Brush.sweepGradient(
    listOf(
        Color.Transparent,
        Color.White.copy(alpha = 0.14f),
        Color.Transparent,
        Color.White.copy(alpha = 0.10f),
        Color.Transparent
    )
)
private val HeartSparkleColors = arrayOf(
    Color(0xFFFF2A55),
    Color(0xFFFFD166),
    Color(0xFFFF5E8A),
    Color(0xFFFFFFFF)
)

// =========================================================================
// 📌 UNIFIED MELOVISH 120Hz SPRING MOTION ENGINE & LIVE MODAL BLUR TRACKER
// =========================================================================

object MelovishMotion {
    fun <T> spatialSpring(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 700f)
    fun <T> snappySpring(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 820f)
    fun <T> pillSpring(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 720f)
    fun <T> effectSpring(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = 950f)
    fun intSizeSpring(): SpringSpec<IntSize> = spring(dampingRatio = 0.92f, stiffness = 760f)
    fun intOffsetSpring(): SpringSpec<IntOffset> = spring(dampingRatio = 0.92f, stiffness = 780f)
}

// Zero-allocation tracker for exact tap coordinates so modals bloom from where you click
object MelovishTouchOrigin {
    @Volatile var lastNormX: Float = 0.5f
    @Volatile var lastNormY: Float = 0.85f
    @Volatile var lastRawX: Float = 540f
    @Volatile var lastRawY: Float = 1200f
    @Volatile var screenWidthPx: Float = 1080f
    @Volatile var screenHeightPx: Float = 2400f

    fun record(x: Float, y: Float, width: Float, height: Float) {
        if (width > 0f && height > 0f) {
            screenWidthPx = width
            screenHeightPx = height
            lastRawX = x
            lastRawY = y
            lastNormX = (x / width).coerceIn(0.08f, 0.92f)
            lastNormY = (y / height).coerceIn(0.08f, 0.92f)
        }
    }
}

// Scoped live blur tracker: drives 1:1 finger-tracked background blur fading for ALL bottom sheets & dialogs
class ModalBlurTracker {
    private val fractions = mutableStateMapOf<Int, Float>()
    private var nextId = 1

    fun allocateId(): Int = nextId++

    fun update(id: Int, fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        if (fractions[id] != clamped) {
            fractions[id] = clamped
        }
    }

    fun remove(id: Int) {
        fractions.remove(id)
    }

    val hasReporters: Boolean
        get() = fractions.isNotEmpty()

    val maxFraction: Float
        get() = fractions.values.maxOrNull()?.coerceIn(0f, 1f) ?: 0f
}

val LocalModalBlurTracker = compositionLocalOf<ModalBlurTracker?> { null }

// Isolated blur host box so live 120Hz blur updates never recompose heavy screen trees
@Composable
fun ModalBlurHostBox(
    tracker: ModalBlurTracker,
    hasFallbackModal: Boolean,
    maxBlur: Dp = 26.dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val hasReporters = tracker.hasReporters
    val fallbackBlur by animateDpAsState(
        targetValue = if (hasFallbackModal && !hasReporters) maxBlur else 0.dp,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "modalFallbackBlur"
    )
    val liveBlur = if (hasReporters) (maxBlur.value * tracker.maxFraction).dp else 0.dp
    val effectiveBlur = maxOf(liveBlur, fallbackBlur)

    Box(
        modifier = modifier.then(if (effectiveBlur > 0.5.dp) Modifier.blur(effectiveBlur) else Modifier),
        content = content
    )
}

// Non-consuming tactile squish modifier (use on buttons, pills, nav & modals)
fun Modifier.pressScale(
    enabled: Boolean = true,
    scaleDown: Float = 0.965f
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 820f),
        label = "melovishPressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                waitForUpOrCancellation()
                isPressed = false
            }
        }
}

// Reusable Apple "Liquid Glass" Sliding Pill Segmented Bar
@UnstableApi
@Composable
fun LiquidGlassSegmentedBar(
    items: List<String>,
    selectedIndex: Int,
    onItemSelected: (Int) -> Unit,
    manager: MusicManager,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    cornerRadius: Dp = 22.dp,
    fontSize: TextUnit = 12.5.sp
) {
    if (items.isEmpty()) return
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val isDark = manager.isDarkMode
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    var totalWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val insetDp = 4.dp
    val insetPx = with(density) { insetDp.toPx() }
    val segmentWidthPx = ((totalWidthPx - (insetPx * 2f)).coerceAtLeast(1f)) / items.size.toFloat()

    val animatedPillOffsetPx by animateFloatAsState(
        targetValue = safeIndex * segmentWidthPx,
        animationSpec = MelovishMotion.pillSpring(),
        label = "liquidGlassPillOffset"
    )

    val outerShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val pillShape = remember(cornerRadius) { RoundedCornerShape((cornerRadius - 3.dp).coerceAtLeast(10.dp)) }
    val pillFillBrush = remember(isDark, accent) {
        Brush.verticalGradient(
            listOf(
                accent.copy(alpha = if (isDark) 0.92f else 0.96f),
                accent.copy(alpha = if (isDark) 0.72f else 0.82f)
            )
        )
    }
    val pillRimBrush = remember(isDark, accent) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.50f else 0.90f),
                accent.copy(alpha = 0.35f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(outerShape)
            .background(cardBg)
            .border(1.2.dp, glassBorderBrush, outerShape)
            .onSizeChanged { totalWidthPx = it.width }
            .padding(insetDp)
    ) {
        if (totalWidthPx > 0) {
            val pillWidthDp = with(density) { segmentWidthPx.toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(animatedPillOffsetPx.roundToInt(), 0) }
                    .width(pillWidthDp)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(pillFillBrush)
                    .border(1.dp, pillRimBrush, pillShape)
            )
        }

        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { idx, label ->
                val isSel = idx == safeIndex
                val labelColor by animateColorAsState(
                    targetValue = if (isSel) Color.White else textColor.copy(alpha = 0.82f),
                    animationSpec = MelovishMotion.effectSpring(),
                    label = "segLabelColor_$idx"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (idx != safeIndex) {
                                manager.triggerHapticFeedback(false)
                                onItemSelected(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = labelColor,
                        fontSize = fontSize,
                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// Unified Fluid Bottom Sheet with 120Hz Finger-Tracking Swipe-to-Dismiss, Straight-Down Glide Minimize
// & Live 1:1 Background Blur + Scrim Fading (Identical smoothness to QueueSheet across ALL dialogs)
@UnstableApi
@Composable
fun AnimatedSheetContainer(
    manager: MusicManager,
    onDismiss: () -> Unit,
    scrimAlphaDark: Float = 0.50f,
    scrimAlphaLight: Float = 0.32f,
    dragToDismissEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(requestDismiss: () -> Unit) -> Unit
) {
    val isDark = manager.isDarkMode
    val targetScrimAlpha = if (isDark) scrimAlphaDark else scrimAlphaLight
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val fallbackHeightPx = with(density) { 420.dp.toPx() }

    val blurTracker = LocalModalBlurTracker.current
    val blurToken = remember(blurTracker) { blurTracker?.allocateId() ?: -1 }

    val progress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    val innerScrollConsumed = remember { booleanArrayOf(false) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val originX = remember { MelovishTouchOrigin.lastNormX }

    DisposableEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) {
            blurTracker.update(blurToken, 0f)
        }
        onDispose {
            if (blurTracker != null && blurToken != -1) {
                blurTracker.remove(blurToken)
            }
        }
    }

    // Stream live visibility fraction (0f..1f) to host ModalBlurHostBox so background blur fades 1:1 with finger drag
    LaunchedEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) {
            snapshotFlow {
                val h = if (sheetHeightPx > 1f) sheetHeightPx else fallbackHeightPx
                val dragFade = (1f - (dragOffsetY.value / h).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                progress.value.coerceIn(0f, 1f) * dragFade
            }.collect { frac ->
                blurTracker.update(blurToken, frac)
            }
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 580f))
    }

    val dismissWithGlide: (Float) -> Unit = { velocityY ->
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                val targetY = if (sheetHeightPx > 1f) sheetHeightPx else fallbackHeightPx
                val remainingPx = (targetY - dragOffsetY.value).coerceAtLeast(0f)
                val speedFactor = (velocityY / 2800f).coerceIn(0f, 0.55f)
                val durationMs = ((175f * (1f - speedFactor)) * (remainingPx / targetY).coerceIn(0.30f, 1f))
                    .roundToInt()
                    .coerceIn(85, 175)
                dragOffsetY.animateTo(
                    targetValue = targetY,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                )
                if (blurTracker != null && blurToken != -1) {
                    blurTracker.update(blurToken, 0f)
                }
                latestOnDismiss()
            }
        }
    }

    // Button / Scrim / Back close glides straight down smoothly just like QueueSheet (fading scrim + blur 1:1)
    val requestDismiss: () -> Unit = {
        dismissWithGlide(0f)
    }

    val settleOrDismiss: (Float) -> Unit = { velocityY ->
        val h = sheetHeightPx.coerceAtLeast(with(density) { 280.dp.toPx() })
        val dismissThresholdPx = (h * 0.24f).coerceIn(
            with(density) { 78.dp.toPx() },
            with(density) { 190.dp.toPx() }
        )
        val shouldClose = (velocityY > 1150f && dragOffsetY.value > with(density) { 24.dp.toPx() }) ||
            dragOffsetY.value > dismissThresholdPx
        if (shouldClose) {
            manager.triggerHapticFeedback(false)
            dismissWithGlide(velocityY)
        } else {
            scope.launch {
                dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 640f))
            }
        }
    }

    val sheetNestedScrollConnection = remember(dragToDismissEnabled) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!dragToDismissEnabled || isDismissing || source != NestedScrollSource.UserInput) return Offset.Zero
                if (dragOffsetY.value > 0f && available.y != 0f) {
                    val nextOffset = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    val consumedY = nextOffset - dragOffsetY.value
                    scope.launch { dragOffsetY.snapTo(nextOffset) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!dragToDismissEnabled || isDismissing || source != NestedScrollSource.UserInput) return Offset.Zero
                if (abs(consumed.y) > 0.5f) {
                    innerScrollConsumed[0] = true
                }
                if (available.y > 0f && !innerScrollConsumed[0]) {
                    val nextOffset = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(nextOffset) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!dragToDismissEnabled || isDismissing) return Velocity.Zero
                if (dragOffsetY.value > 0f) {
                    settleOrDismiss(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!dragToDismissEnabled || isDismissing) return Velocity.Zero
                if (dragOffsetY.value > 0f) {
                    settleOrDismiss(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    BackHandler(enabled = !isDismissing) {
        requestDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(999f)
            .drawBehind {
                val h = if (sheetHeightPx > 1f) sheetHeightPx else fallbackHeightPx
                val dragFade = (1f - (dragOffsetY.value / h).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                val effectiveAlpha = targetScrimAlpha * progress.value.coerceIn(0f, 1f) * dragFade
                drawRect(Color.Black.copy(alpha = effectiveAlpha))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { requestDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { sheetHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(dragToDismissEnabled) {
                    if (!dragToDismissEnabled) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        innerScrollConsumed[0] = false
                    }
                }
                .pointerInput(dragToDismissEnabled) {
                    if (!dragToDismissEnabled) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        var totalDx = 0f
                        var totalDy = 0f
                        var isDraggingSheet = false
                        var liveDragY = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            if (!change.pressed) {
                                if (isDraggingSheet && !isDismissing) {
                                    val velY = velocityTracker.calculateVelocity().y
                                    settleOrDismiss(velY)
                                }
                                break
                            }

                            if (isDismissing) break

                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val delta = change.position - change.previousPosition

                            if (!isDraggingSheet) {
                                if (change.isConsumed) break
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.1f) {
                                    break
                                }
                                if (totalDy > touchSlop && totalDy > abs(totalDx) * 1.25f) {
                                    isDraggingSheet = true
                                    change.consume()
                                    liveDragY = (dragOffsetY.value + (totalDy - touchSlop)).coerceAtLeast(0f)
                                    val snapTarget = liveDragY
                                    scope.launch { dragOffsetY.snapTo(snapTarget) }
                                }
                            } else {
                                change.consume()
                                liveDragY = (liveDragY + delta.y).coerceAtLeast(0f)
                                val snapTarget = liveDragY
                                scope.launch { dragOffsetY.snapTo(snapTarget) }
                            }
                        }
                    }
                }
                .graphicsLayer {
                    val p = progress.value
                    val inv = 1f - p
                    val scale = 0.90f + (0.10f * p)
                    transformOrigin = TransformOrigin(originX.coerceIn(0.18f, 0.82f), 0.92f)
                    scaleX = scale
                    scaleY = scale
                    translationX = inv * (originX - 0.5f) * size.width * 0.26f
                    translationY = (inv * (size.height * 0.30f).coerceAtLeast(180f)) + dragOffsetY.value
                    alpha = p.coerceIn(0f, 1f)
                }
                .nestedScroll(sheetNestedScrollConnection)
                .clickable(enabled = false) {},
            contentAlignment = Alignment.BottomCenter
        ) {
            content(requestDismiss)
        }
    }
}

// Tap-Origin Fluid Center Dialog with Synchronized Live Background Blur Fading
@UnstableApi
@Composable
fun AnimatedCenterDialog(
    manager: MusicManager,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(requestDismiss: () -> Unit) -> Unit
) {
    val isDark = manager.isDarkMode
    val targetScrimAlpha = if (isDark) 0.54f else 0.34f
    val scope = rememberCoroutineScope()
    val blurTracker = LocalModalBlurTracker.current
    val blurToken = remember(blurTracker) { blurTracker?.allocateId() ?: -1 }
    val progress = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    val startOffsetX = remember {
        val sw = MelovishTouchOrigin.screenWidthPx.coerceAtLeast(1f)
        ((MelovishTouchOrigin.lastRawX - (sw / 2f)) * 0.65f).coerceIn(-sw * 0.38f, sw * 0.38f)
    }
    val startOffsetY = remember {
        val sh = MelovishTouchOrigin.screenHeightPx.coerceAtLeast(1f)
        ((MelovishTouchOrigin.lastRawY - (sh / 2f)) * 0.65f).coerceIn(-sh * 0.38f, sh * 0.38f)
    }

    DisposableEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) {
            blurTracker.update(blurToken, 0f)
        }
        onDispose {
            if (blurTracker != null && blurToken != -1) {
                blurTracker.remove(blurToken)
            }
        }
    }

    LaunchedEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) {
            snapshotFlow { progress.value.coerceIn(0f, 1f) }.collect { frac ->
                blurTracker.update(blurToken, frac)
            }
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.84f, stiffness = 620f))
    }

    val requestDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                progress.animateTo(0f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
                if (blurTracker != null && blurToken != -1) {
                    blurTracker.update(blurToken, 0f)
                }
                onDismiss()
            }
        }
    }

    BackHandler(enabled = !isDismissing) {
        requestDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(999f)
            .drawBehind {
                drawRect(Color.Black.copy(alpha = targetScrimAlpha * progress.value.coerceIn(0f, 1f)))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { requestDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val p = progress.value
                    val inv = 1f - p
                    val scale = 0.72f + (0.28f * p)
                    scaleX = scale
                    scaleY = scale
                    translationX = inv * startOffsetX
                    translationY = inv * startOffsetY
                    alpha = p.coerceIn(0f, 1f)
                }
                .clickable(enabled = false) {},
            contentAlignment = Alignment.Center
        ) {
            content(requestDismiss)
        }
    }
}

// =========================================================================
// 📌 SORT-AWARE SLIDE-ONLY FLOATING FAST SCROLLER (TRUE OVERLAY, 120Hz)
// =========================================================================

private val monthYearFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
}

private fun formatTimestampMonthYear(rawDate: String): String {
    val parsed = rawDate.toLongOrNull() ?: return "Recent"
    if (parsed <= 0L) return "Recent"
    val millis = if (parsed < 10_000_000_000L) parsed * 1000L else parsed
    return try {
        monthYearFormatter.get()?.format(Date(millis)) ?: "Recent"
    } catch (_: Exception) {
        "Recent"
    }
}

fun songFastScrollLabel(song: Song, sortOrder: SongSortOrder): String {
    return when (sortOrder) {
        SongSortOrder.A_TO_Z, SongSortOrder.Z_TO_A -> {
            val ch = song.title.trimStart().firstOrNull()?.uppercaseChar() ?: '#'
            if (ch in 'A'..'Z') ch.toString() else "#"
        }
        SongSortOrder.ARTIST -> {
            val src = song.artist.ifBlank { "Unknown" }
            val ch = src.trimStart().firstOrNull()?.uppercaseChar() ?: '#'
            if (ch in 'A'..'Z') ch.toString() else "#"
        }
        SongSortOrder.DURATION -> formatTime(song.duration)
        SongSortOrder.FILE_SIZE -> formatFileSize(song.size)
        SongSortOrder.MOST_PLAYED -> if (song.playCount == 1) "1 play" else "${song.playCount} plays"
        SongSortOrder.NEWEST, SongSortOrder.OLDEST -> formatTimestampMonthYear(song.releaseDate)
    }
}

fun folderFastScrollLabel(folderName: String, songs: List<Song>, sortOrder: FolderSortOrder): String {
    return when (sortOrder) {
        FolderSortOrder.A_TO_Z, FolderSortOrder.Z_TO_A -> {
            val ch = folderName.trimStart().firstOrNull()?.uppercaseChar() ?: '#'
            if (ch in 'A'..'Z') ch.toString() else "#"
        }
        FolderSortOrder.MOST_SONGS -> if (songs.size == 1) "1 song" else "${songs.size} songs"
        FolderSortOrder.LARGEST_SIZE -> formatFileSize(songs.sumOf { it.size })
        FolderSortOrder.MOST_PLAYED -> {
            val plays = songs.sumOf { it.playCount }
            if (plays == 1) "1 play" else "$plays plays"
        }
        FolderSortOrder.LATEST -> {
            val newest = songs.maxByOrNull { it.id }?.releaseDate ?: ""
            formatTimestampMonthYear(newest)
        }
        FolderSortOrder.OLDEST -> {
            val oldest = songs.minByOrNull { it.id }?.releaseDate ?: ""
            formatTimestampMonthYear(oldest)
        }
    }
}

fun artistFastScrollLabel(artist: ArtistItem, sortOrder: ArtistSortOrder): String {
    return when (sortOrder) {
        ArtistSortOrder.NAME_A_TO_Z, ArtistSortOrder.NAME_Z_TO_A -> {
            val ch = artist.name.trimStart().firstOrNull()?.uppercaseChar() ?: '#'
            if (ch in 'A'..'Z') ch.toString() else "#"
        }
        ArtistSortOrder.MOST_TRACKS, ArtistSortOrder.FEWEST_TRACKS -> {
            if (artist.songs.size == 1) "1 track" else "${artist.songs.size} tracks"
        }
        ArtistSortOrder.MOST_PLAYED, ArtistSortOrder.LEAST_PLAYED -> {
            val plays = artist.songs.sumOf { it.playCount }
            if (plays == 1) "1 play" else "$plays plays"
        }
    }
}

@UnstableApi
@Composable
fun MelovishFastScroller(
    listState: LazyListState,
    itemCount: Int,
    manager: MusicManager,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
    headerItemCount: Int = 0,
    minItemsToShow: Int = 25,
    bottomPadding: Dp = 96.dp,
    topPadding: Dp = 8.dp
) {
    val coroutineScope = rememberCoroutineScope()
    val visibleCount by remember(listState) {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1) }
    }
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    MelovishFastScrollerCore(
        firstVisibleItemIndex = listState.firstVisibleItemIndex,
        visibleItemsCount = visibleCount,
        isScrollInProgress = listState.isScrollInProgress,
        canScroll = canScroll,
        itemCount = itemCount,
        headerItemCount = headerItemCount,
        minItemsToShow = minItemsToShow,
        bottomPadding = bottomPadding,
        topPadding = topPadding,
        manager = manager,
        labelForIndex = labelForIndex,
        onScrollToIndex = { targetIdx ->
            coroutineScope.launch {
                try { listState.scrollToItem(targetIdx) } catch (_: Exception) {}
            }
        },
        modifier = modifier
    )
}

@UnstableApi
@Composable
fun MelovishFastScroller(
    gridState: LazyGridState,
    itemCount: Int,
    manager: MusicManager,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
    minItemsToShow: Int = 25,
    bottomPadding: Dp = 96.dp,
    topPadding: Dp = 8.dp
) {
    val coroutineScope = rememberCoroutineScope()
    val visibleCount by remember(gridState) {
        derivedStateOf { gridState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1) }
    }
    val canScroll by remember(gridState) {
        derivedStateOf { gridState.canScrollForward || gridState.canScrollBackward }
    }
    MelovishFastScrollerCore(
        firstVisibleItemIndex = gridState.firstVisibleItemIndex,
        visibleItemsCount = visibleCount,
        isScrollInProgress = gridState.isScrollInProgress,
        canScroll = canScroll,
        itemCount = itemCount,
        headerItemCount = 0,
        minItemsToShow = minItemsToShow,
        bottomPadding = bottomPadding,
        topPadding = topPadding,
        manager = manager,
        labelForIndex = labelForIndex,
        onScrollToIndex = { targetIdx ->
            coroutineScope.launch {
                try { gridState.scrollToItem(targetIdx) } catch (_: Exception) {}
            }
        },
        modifier = modifier
    )
}

@UnstableApi
@Composable
private fun MelovishFastScrollerCore(
    firstVisibleItemIndex: Int,
    visibleItemsCount: Int,
    isScrollInProgress: Boolean,
    canScroll: Boolean,
    itemCount: Int,
    headerItemCount: Int,
    minItemsToShow: Int,
    bottomPadding: Dp,
    topPadding: Dp,
    manager: MusicManager,
    labelForIndex: (Int) -> String,
    onScrollToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    if (itemCount < minItemsToShow || (!canScroll && !isDragging)) return

    val density = LocalDensity.current
    val accentColor = manager.accentColor
    val dialogBg = manager.getCurrentDialogColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    var isThumbVisible by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var lastHapticLabel by remember { mutableStateOf("") }

    val latestOnScroll by rememberUpdatedState(onScrollToIndex)
    val latestLabelProvider by rememberUpdatedState(labelForIndex)

    LaunchedEffect(isScrollInProgress, isDragging) {
        if (isScrollInProgress || isDragging) {
            isThumbVisible = true
        } else {
            delay(1200L)
            isThumbVisible = false
        }
    }

    val thumbAlpha by animateFloatAsState(
        targetValue = if (isThumbVisible || isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = if (isThumbVisible || isDragging) 140 else 280),
        label = "fastScrollerAlpha"
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 5.5.dp,
        animationSpec = MelovishMotion.snappySpring(),
        label = "fastScrollerThumbWidth"
    )

    val scrollableSpan = (itemCount - visibleItemsCount.coerceAtLeast(1)).coerceAtLeast(1)
    val adjustedFirst = (firstVisibleItemIndex - headerItemCount).coerceIn(0, scrollableSpan)
    val listFraction = (adjustedFirst.toFloat() / scrollableSpan.toFloat()).coerceIn(0f, 1f)
    val activeFraction = if (isDragging) dragFraction else listFraction

    val targetItemIndex = (activeFraction * (itemCount - 1).coerceAtLeast(0))
        .roundToInt()
        .coerceIn(0, (itemCount - 1).coerceAtLeast(0))

    val activeLabel = if (isDragging && itemCount > 0) latestLabelProvider(targetItemIndex) else ""

    LaunchedEffect(activeLabel, isDragging) {
        if (isDragging && activeLabel.isNotBlank() && activeLabel != lastHapticLabel) {
            lastHapticLabel = activeLabel
            manager.triggerHapticFeedback(false)
        } else if (!isDragging) {
            lastHapticLabel = ""
        }
    }

    val thumbHeightDp = 46.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val usableTrackPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
    val thumbTopOffsetPx = (activeFraction * usableTrackPx).roundToInt()
    val dragBorderBrush = remember {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.3f)))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = topPadding, bottom = bottomPadding)
            .zIndex(15f)
    ) {
        AnimatedVisibility(
            visible = isDragging && activeLabel.isNotBlank(),
            enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.78f, animationSpec = MelovishMotion.snappySpring()),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.82f, animationSpec = tween(140)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(
                        x = with(density) { (-38).dp.roundToPx() },
                        y = thumbTopOffsetPx
                    )
                }
        ) {
            val isSingleChar = activeLabel.length <= 1
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 46.dp, minHeight = 46.dp)
                    .animateContentSize(animationSpec = MelovishMotion.intSizeSpring())
                    .shadow(14.dp, PlayerCardShape23, spotColor = accentColor.copy(alpha = 0.45f))
                    .clip(PlayerCardShape23)
                    .background(dialogBg)
                    .border(1.4.dp, glassBorderBrush, PlayerCardShape23)
                    .padding(horizontal = if (isSingleChar) 0.dp else 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeLabel,
                    color = accentColor,
                    fontSize = if (isSingleChar) 20.sp else 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(if (isThumbVisible || isDragging) 24.dp else 16.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat() }
                .pointerInput(itemCount, headerItemCount) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val thumbHalf = thumbHeightPx / 2f
                        val usable = (size.height - thumbHeightPx).coerceAtLeast(1f)
                        var lastScrolledIdx = -1
                        var totalDx = 0f
                        var totalDy = 0f
                        var dragLocked = false

                        fun scrubToY(yPos: Float) {
                            val frac = ((yPos - thumbHalf) / usable).coerceIn(0f, 1f)
                            dragFraction = frac
                            val idx = (frac * (itemCount - 1).coerceAtLeast(0))
                                .roundToInt()
                                .coerceIn(0, (itemCount - 1).coerceAtLeast(0))
                            if (idx != lastScrolledIdx) {
                                lastScrolledIdx = idx
                                latestOnScroll(headerItemCount + idx)
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break

                            if (!dragLocked) {
                                val delta = change.position - change.previousPosition
                                totalDx += delta.x
                                totalDy += delta.y
                                if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                    break
                                }
                                if (abs(totalDy) > touchSlop && abs(totalDy) >= abs(totalDx)) {
                                    dragLocked = true
                                    isDragging = true
                                    isThumbVisible = true
                                    change.consume()
                                    scrubToY(change.position.y)
                                }
                            } else {
                                change.consume()
                                scrubToY(change.position.y)
                            }
                        }
                        if (dragLocked) {
                            isDragging = false
                        }
                    }
                }
        ) {
            if (thumbAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 4.dp)
                        .offset { IntOffset(0, thumbTopOffsetPx) }
                        .width(thumbWidth)
                        .height(thumbHeightDp)
                        .graphicsLayer { alpha = thumbAlpha }
                        .shadow(if (isDragging) 10.dp else 4.dp, CircleShape, spotColor = accentColor)
                        .clip(CircleShape)
                        .background(if (isDragging) accentColor else dialogBg.copy(alpha = 0.88f))
                        .border(
                            width = 1.dp,
                            brush = if (isDragging) dragBorderBrush else glassBorderBrush,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}

// =========================================================================
// 📌 SEAMLESS FROSTED GLASS DROPDOWN MENU (Slider Controlled, Single Corner)
// =========================================================================

@UnstableApi
@Composable
fun GlassmorphicDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    manager: MusicManager,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 8.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = manager.isDarkMode
    val glassBorderBrush = manager.getGlassBorderBrush()
    val dialogColor = manager.getCurrentDialogColor()

    val baseScrimAlpha = (0.75f + (manager.frostedGlassOpacity * 0.22f)).coerceIn(0.68f, 0.98f)
    val diffusionUnderlay = if (isDark) {
        Color(0xFF0F172A).copy(alpha = baseScrimAlpha)
    } else {
        Color(0xFFF8FAFC).copy(alpha = baseScrimAlpha)
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        shape = PlayerCardShape18,
        containerColor = Color.Transparent,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        border = null,
        modifier = modifier
            .shadow(
                elevation = 20.dp,
                shape = PlayerCardShape18,
                spotColor = if (isDark) Color.Black.copy(alpha = 0.90f) else Color(0x66000000),
                ambientColor = if (isDark) Color.Black else Color(0x33000000)
            )
            .clip(PlayerCardShape18)
            .background(diffusionUnderlay)
            .background(dialogColor)
            .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
            .padding(vertical = 4.dp),
        content = content
    )
}

@UnstableApi
@Composable
fun GlassDropdownMenuItem(
    text: String,
    isSelected: Boolean,
    manager: MusicManager,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor = manager.getCurrentTextColor()
    val accent = manager.accentColor
    val itemBg = if (isSelected) accent.copy(alpha = 0.15f) else Color.Transparent

    DropdownMenuItem(
        text = {
            Text(
                text = text,
                color = if (isSelected) accent else textColor,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
        },
        onClick = onClick,
        colors = MenuDefaults.itemColors(
            textColor = textColor,
            leadingIconColor = textColor,
            trailingIconColor = textColor
        ),
        modifier = modifier
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(PlayerCardShape12)
            .background(itemBg)
    )
}

// Expressive Spring Bounce Click Modifier for Transport Controls
fun Modifier.bounceClick(
    scaleDown: Float = 0.88f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) scaleDown else 1f,
        animationSpec = spring(stiffness = 780f, dampingRatio = 0.68f),
        label = "bounceClickScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

// Live Animated 4-Bar Equalizer (Pauses infinite transition cleanly when not animating)
@Composable
fun LiveAudioWaveEqualizer(isAnimating: Boolean, accentColor: Color, modifier: Modifier = Modifier) {
    if (!isAnimating) {
        Row(
            modifier = modifier.height(16.dp).width(20.dp),
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxHeight(0.30f).clip(PlayerBarShape2).background(accentColor))
            Box(modifier = Modifier.weight(1f).fillMaxHeight(0.40f).clip(PlayerBarShape2).background(accentColor))
            Box(modifier = Modifier.weight(1f).fillMaxHeight(0.35f).clip(PlayerBarShape2).background(accentColor))
            Box(modifier = Modifier.weight(1f).fillMaxHeight(0.25f).clip(PlayerBarShape2).background(accentColor))
        }
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "audioWave")
    val h1 by infiniteTransition.animateFloat(0.25f, 0.95f, infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse), label = "h1")
    val h2 by infiniteTransition.animateFloat(0.85f, 0.20f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse), label = "h2")
    val h3 by infiniteTransition.animateFloat(0.35f, 1.0f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "h3")
    val h4 by infiniteTransition.animateFloat(0.70f, 0.30f, infiniteRepeatable(tween(510, easing = LinearEasing), RepeatMode.Reverse), label = "h4")

    Row(
        modifier = modifier.height(16.dp).width(20.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight(h1).clip(PlayerBarShape2).background(accentColor))
        Box(modifier = Modifier.weight(1f).fillMaxHeight(h2).clip(PlayerBarShape2).background(accentColor))
        Box(modifier = Modifier.weight(1f).fillMaxHeight(h3).clip(PlayerBarShape2).background(accentColor))
        Box(modifier = Modifier.weight(1f).fillMaxHeight(h4).clip(PlayerBarShape2).background(accentColor))
    }
}

// Vector Curved Back Arrow Icon
@Composable
fun CurvedBackArrowIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.12f, h * 0.50f)
                lineTo(w * 0.48f, h * 0.20f)
                lineTo(w * 0.48f, h * 0.38f)
                cubicTo(w * 0.65f, h * 0.39f, w * 0.85f, h * 0.54f, w * 0.94f, h * 0.80f)
                cubicTo(w * 0.74f, h * 0.63f, w * 0.58f, h * 0.62f, w * 0.48f, h * 0.62f)
                lineTo(w * 0.48f, h * 0.80f)
                close()
            }
            onDrawBehind {
                drawPath(path, color = tint)
            }
        }
    )
}

// Circular Embossed Glass Back Button with Haptic & Spring Response
@OptIn(UnstableApi::class)
@Composable
fun GlassBackButton(isDark: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(38.dp)
            .bounceClick(scaleDown = 0.88f) {
                MusicManager.activeInstance?.triggerHapticFeedback(false)
                onClick()
            }
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(if (isDark) Color(0x33FFFFFF) else Color(0xFFF1F5F9))
            .border(1.2.dp, if (isDark) Color(0x44FFFFFF) else Color(0xFFCBD5E1), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        CurvedBackArrowIcon(tint = if (isDark) Color.White else Color(0xFF0F172A), modifier = Modifier.size(20.dp))
    }
}

// Glassmorphic Folder Icon
@Composable
fun GlassmorphicFolderIcon(folderColor: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val backPath = Path().apply {
                moveTo(w * 0.12f, h * 0.22f)
                quadraticBezierTo(w * 0.12f, h * 0.14f, w * 0.20f, h * 0.14f)
                lineTo(w * 0.42f, h * 0.14f)
                quadraticBezierTo(w * 0.48f, h * 0.14f, w * 0.52f, h * 0.22f)
                lineTo(w * 0.56f, h * 0.28f)
                lineTo(w * 0.82f, h * 0.28f)
                quadraticBezierTo(w * 0.88f, h * 0.28f, w * 0.88f, h * 0.35f)
                lineTo(w * 0.88f, h * 0.82f)
                quadraticBezierTo(w * 0.88f, h * 0.88f, w * 0.80f, h * 0.88f)
                lineTo(w * 0.18f, h * 0.88f)
                quadraticBezierTo(w * 0.12f, h * 0.88f, w * 0.12f, h * 0.82f)
                close()
            }
            val glassPath = Path().apply {
                moveTo(w * 0.15f, h * 0.44f)
                quadraticBezierTo(w * 0.15f, h * 0.38f, w * 0.21f, h * 0.38f)
                lineTo(w * 0.86f, h * 0.38f)
                quadraticBezierTo(w * 0.92f, h * 0.38f, w * 0.91f, h * 0.46f)
                lineTo(w * 0.83f, h * 0.88f)
                quadraticBezierTo(w * 0.81f, h * 0.92f, w * 0.75f, h * 0.92f)
                lineTo(w * 0.15f, h * 0.92f)
                quadraticBezierTo(w * 0.10f, h * 0.92f, w * 0.12f, h * 0.86f)
                close()
            }
            val backBrush = Brush.verticalGradient(listOf(folderColor, folderColor.copy(alpha = 0.85f)))
            val glassBrush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.50f), folderColor.copy(alpha = 0.58f)))
            val strokeBrush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.25f)))
            val strokeStyle = Stroke(width = 1.6f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

            onDrawBehind {
                drawPath(backPath, brush = backBrush)
                drawPath(glassPath, brush = glassBrush)
                drawPath(glassPath, brush = strokeBrush, style = strokeStyle)
            }
        }
    )
}

// Minimalist Vector Avatar Supporting Dynamic Theme Atmosphere Tinting
@Composable
fun DefaultProfileAvatar(
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.Transparent
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val bodyBrush = Brush.verticalGradient(listOf(Color(0xFFCBD6FF), Color(0xFF5B82FC)), startY = h * 0.48f, endY = h * 0.95f)
            val bodyPath = Path().apply {
                moveTo(w * 0.16f, h * 0.88f)
                cubicTo(w * 0.16f, h * 0.66f, w * 0.28f, h * 0.49f, w * 0.50f, h * 0.49f)
                cubicTo(w * 0.72f, h * 0.49f, w * 0.84f, h * 0.66f, w * 0.84f, h * 0.88f)
                cubicTo(w * 0.76f, h * 0.95f, w * 0.24f, h * 0.95f, w * 0.16f, h * 0.88f)
                close()
            }
            val headRadius = w * 0.235f
            val headCenter = Offset(w * 0.5f, h * 0.285f)
            val headBrush = Brush.verticalGradient(listOf(Color(0xFFE2F1FE), Color(0xFF7FA8FE)), startY = headCenter.y - headRadius, endY = headCenter.y + headRadius)

            onDrawBehind {
                if (backgroundColor != Color.Transparent) {
                    drawCircle(color = backgroundColor, radius = w / 2f, center = Offset(w / 2f, h / 2f))
                }
                drawPath(bodyPath, brush = bodyBrush)
                drawCircle(brush = headBrush, radius = headRadius, center = headCenter)
            }
        }
    )
}

@Immutable
data class MaterialYouPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val primaryAccent: Color,
    val surface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val meshOrb1: Color,
    val meshOrb2: Color,
    val meshOrb3: Color
)

private fun buildHarmoniousMeshOrbs(hue: Float, sat: Float, isDarkMode: Boolean): Triple<Color, Color, Color> {
    val h1 = hue
    val h2 = (hue + 34f) % 360f
    val h3 = (hue + 320f) % 360f
    return if (isDarkMode) {
        Triple(
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h1, (sat * 0.85f).coerceIn(0.35f, 0.90f), 0.75f))).copy(alpha = 0.34f),
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h2, (sat * 0.80f).coerceIn(0.30f, 0.85f), 0.65f))).copy(alpha = 0.28f),
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h3, (sat * 0.75f).coerceIn(0.28f, 0.80f), 0.60f))).copy(alpha = 0.26f)
        )
    } else {
        Triple(
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h1, (sat * 0.45f).coerceIn(0.18f, 0.55f), 0.95f))).copy(alpha = 0.55f),
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h2, (sat * 0.40f).coerceIn(0.15f, 0.50f), 0.94f))).copy(alpha = 0.48f),
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h3, (sat * 0.38f).coerceIn(0.15f, 0.48f), 0.92f))).copy(alpha = 0.44f)
        )
    }
}

suspend fun extractMaterialYouPaletteAsync(bitmap: Bitmap?, isDarkMode: Boolean, fallbackAccent: Color): MaterialYouPalette = withContext(Dispatchers.Default) {
    val fallbackHsv = FloatArray(3)
    android.graphics.Color.colorToHSV(fallbackAccent.toArgb(), fallbackHsv)
    val defaultOrbs = buildHarmoniousMeshOrbs(fallbackHsv[0], fallbackHsv[1].coerceIn(0.45f, 0.85f), isDarkMode)

    if (bitmap == null || bitmap.isRecycled) {
        return@withContext if (isDarkMode) {
            MaterialYouPalette(
                Color(0xFF1E1F28), Color(0xFF0B0C10), fallbackAccent, Color(0x33FFFFFF),
                Color(0xFFF8FAFC), Color(0xFF94A3B8),
                defaultOrbs.first, defaultOrbs.second, defaultOrbs.third
            )
        } else {
            MaterialYouPalette(
                Color(0xFFFAF7F2), Color(0xFFEBE5DB), fallbackAccent, Color(0x66FFFFFF),
                Color(0xFF0F172A), Color(0xFF475569),
                defaultOrbs.first, defaultOrbs.second, defaultOrbs.third
            )
        }
    }
    var scaled: Bitmap? = null
    try {
        scaled = Bitmap.createScaledBitmap(bitmap, 16, 16, false)
        var totalR = 0L; var totalG = 0L; var totalB = 0L; var count = 0
        var maxSat = -1f; var vibrantColor = android.graphics.Color.WHITE
        var secondSat = -1f; var secondColor = android.graphics.Color.WHITE
        val hsv = FloatArray(3)
        val vibHsv = FloatArray(3)

        for (x in 0 until scaled.width) {
            for (y in 0 until scaled.height) {
                val p = scaled.getPixel(x, y)
                totalR += android.graphics.Color.red(p)
                totalG += android.graphics.Color.green(p)
                totalB += android.graphics.Color.blue(p)
                count++
                android.graphics.Color.colorToHSV(p, hsv)
                if (hsv[1] > maxSat && hsv[2] > 0.22f && hsv[2] < 0.95f) {
                    maxSat = hsv[1]
                    vibrantColor = p
                }
            }
        }
        android.graphics.Color.colorToHSV(vibrantColor, vibHsv)
        for (x in 0 until scaled.width) {
            for (y in 0 until scaled.height) {
                val p = scaled.getPixel(x, y)
                android.graphics.Color.colorToHSV(p, hsv)
                val hueDiff = abs(hsv[0] - vibHsv[0]).let { if (it > 180f) 360f - it else it }
                if (hueDiff > 28f && hsv[1] > secondSat && hsv[2] > 0.20f && hsv[2] < 0.95f) {
                    secondSat = hsv[1]
                    secondColor = p
                }
            }
        }

        val avgColor = android.graphics.Color.rgb((totalR / count).toInt(), (totalG / count).toInt(), (totalB / count).toInt())
        val dom = if (maxSat > 0.28f) vibrantColor else avgColor
        android.graphics.Color.colorToHSV(dom, hsv)
        val hue = hsv[0]
        val sat = hsv[1].coerceIn(0.35f, 0.85f)

        val secondHsv = FloatArray(3)
        android.graphics.Color.colorToHSV(if (secondSat > 0.22f) secondColor else avgColor, secondHsv)
        val orb2Hue = if (secondSat > 0.22f) secondHsv[0] else (hue + 38f) % 360f
        val orb3Hue = (hue + 315f) % 360f

        val orbs = if (isDarkMode) {
            Triple(
                Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, (sat * 0.90f).coerceIn(0.35f, 0.92f), 0.78f))).copy(alpha = 0.36f),
                Color(android.graphics.Color.HSVToColor(floatArrayOf(orb2Hue, (sat * 0.85f).coerceIn(0.30f, 0.88f), 0.68f))).copy(alpha = 0.30f),
                Color(android.graphics.Color.HSVToColor(floatArrayOf(orb3Hue, (sat * 0.78f).coerceIn(0.28f, 0.82f), 0.58f))).copy(alpha = 0.26f)
            )
        } else {
            Triple(
                Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, (sat * 0.48f).coerceIn(0.18f, 0.58f), 0.96f))).copy(alpha = 0.58f),
                Color(android.graphics.Color.HSVToColor(floatArrayOf(orb2Hue, (sat * 0.42f).coerceIn(0.15f, 0.52f), 0.94f))).copy(alpha = 0.50f),
                Color(android.graphics.Color.HSVToColor(floatArrayOf(orb3Hue, (sat * 0.38f).coerceIn(0.15f, 0.48f), 0.92f))).copy(alpha = 0.44f)
            )
        }

        if (isDarkMode) {
            val top = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat * 0.65f, 0.20f)))
            val bot = Color(android.graphics.Color.HSVToColor(floatArrayOf((hue + 18f) % 360f, sat * 0.8f, 0.08f)))
            val acc = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat * 0.9f, 0.90f)))
            val surf = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat * 0.35f, 0.28f))).copy(alpha = 0.55f)
            MaterialYouPalette(top, bot, acc, surf, Color(0xFFF8FAFC), Color(0xFFCBD5E1), orbs.first, orbs.second, orbs.third)
        } else {
            val top = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat * 0.25f, 0.97f)))
            val bot = Color(android.graphics.Color.HSVToColor(floatArrayOf((hue + 16f) % 360f, sat * 0.40f, 0.88f)))
            val acc = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, 0.55f)))
            val surf = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat * 0.12f, 0.99f))).copy(alpha = 0.75f)
            MaterialYouPalette(top, bot, acc, surf, Color(0xFF0F172A), Color(0xFF334155), orbs.first, orbs.second, orbs.third)
        }
    } catch (_: Exception) {
        MaterialYouPalette(
            bgTop = if (isDarkMode) Color(0xFF1E1F28) else Color(0xFFFAF7F2),
            bgBottom = if (isDarkMode) Color(0xFF0B0C10) else Color(0xFFEBE5DB),
            primaryAccent = fallbackAccent,
            surface = if (isDarkMode) Color(0x33FFFFFF) else Color(0x66FFFFFF),
            textPrimary = if (isDarkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A),
            textSecondary = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569),
            meshOrb1 = defaultOrbs.first,
            meshOrb2 = defaultOrbs.second,
            meshOrb3 = defaultOrbs.third
        )
    } finally {
        if (scaled != null && scaled !== bitmap && !scaled.isRecycled) {
            try { scaled.recycle() } catch (_: Exception) {}
        }
    }
}

// Fluid Animated Mesh Gradient Aura (Zero per-frame Brush/List allocations via cached translated gradients)
@Composable
fun AnimatedMeshBackdrop(
    isPlaying: Boolean,
    orb1Color: Color,
    orb2Color: Color,
    orb3Color: Color,
    modifier: Modifier = Modifier
) {
    val phaseState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        phaseState.floatValue = (phaseState.floatValue + dt * 0.42f) % (Math.PI.toFloat() * 2f)
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val maxDim = maxOf(w, h).coerceAtLeast(1f)
                val r1 = maxDim * 0.62f
                val r2 = maxDim * 0.58f
                val r3 = maxDim * 0.54f

                val brush1 = Brush.radialGradient(
                    colors = listOf(orb1Color, Color.Transparent),
                    center = Offset.Zero,
                    radius = r1
                )
                val brush2 = Brush.radialGradient(
                    colors = listOf(orb2Color, Color.Transparent),
                    center = Offset.Zero,
                    radius = r2
                )
                val brush3 = Brush.radialGradient(
                    colors = listOf(orb3Color, Color.Transparent),
                    center = Offset.Zero,
                    radius = r3
                )

                onDrawBehind {
                    val phase = phaseState.floatValue

                    val c1x = w * (0.28f + 0.22f * cos(phase))
                    val c1y = h * (0.24f + 0.14f * sin(phase * 0.85f))
                    translate(left = c1x, top = c1y) {
                        drawCircle(brush = brush1, radius = r1, center = Offset.Zero)
                    }

                    val c2x = w * (0.76f + 0.20f * sin(phase + 1.4f))
                    val c2y = h * (0.48f + 0.18f * cos(phase * 0.75f + 0.8f))
                    translate(left = c2x, top = c2y) {
                        drawCircle(brush = brush2, radius = r2, center = Offset.Zero)
                    }

                    val c3x = w * (0.42f + 0.24f * cos(phase * 0.9f + 2.7f))
                    val c3y = h * (0.80f + 0.12f * sin(phase + 2.1f))
                    translate(left = c3x, top = c3y) {
                        drawCircle(brush = brush3, radius = r3, center = Offset.Zero)
                    }
                }
            }
    )
}

// Leaf Reactive Glow Halo (Zero per-frame Brush allocations — GPU graphicsLayer drives beat scale & alpha)
@UnstableApi
@Composable
private fun ReactiveAlbumGlowHalo(
    isActiveGlow: Boolean,
    glowTint: Color,
    userAccent: Color,
    maxGlowAlpha: Float = 0.48f,
    maxAccentAlpha: Float = 0.28f,
    scaleMultiplier: Float = 0.16f,
    baseScale: Float = 1.05f,
    includeAccentStop: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!isActiveGlow) return
    val energyState = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (isActive) {
            val target = AudioEffectsManager.visualizerProcessor.bassEnergy.coerceIn(0f, 1f)
            val cur = energyState.floatValue
            energyState.floatValue = cur + (target - cur) * 0.35f
            delay(33L)
        }
    }

    Spacer(
        modifier = modifier
            .graphicsLayer {
                val e = energyState.floatValue
                val s = baseScale + (e * scaleMultiplier)
                scaleX = s
                scaleY = s
                alpha = if (e <= 0.02f) 0f else e
            }
            .drawWithCache {
                val r = (size.minDimension * 0.54f).coerceAtLeast(1f)
                val c = Offset(size.width / 2f, size.height / 2f)
                val colors = if (includeAccentStop) {
                    listOf(
                        glowTint.copy(alpha = 0.38f.coerceAtMost(maxGlowAlpha)),
                        userAccent.copy(alpha = 0.20f.coerceAtMost(maxAccentAlpha)),
                        Color.Transparent
                    )
                } else {
                    listOf(
                        glowTint.copy(alpha = 0.36f.coerceAtMost(maxGlowAlpha)),
                        Color.Transparent
                    )
                }
                val glowBrush = Brush.radialGradient(
                    colors = colors,
                    center = c,
                    radius = r
                )
                onDrawBehind {
                    drawCircle(brush = glowBrush, radius = r, center = c)
                }
            }
    )
}

// Draw-phase Beat Pulse + Play/Pause Scale + 3D Double-Tap Recoil Modifier
@UnstableApi
private fun Modifier.reactiveBeatArtScale(
    baseScale: Float,
    isPulseActive: Boolean,
    tiltYProvider: () -> Float = { 0f },
    compositingOffscreen: Boolean = false
): Modifier = composed {
    val beatEnergyState = remember { mutableFloatStateOf(0f) }
    val latestBaseScale by rememberUpdatedState(baseScale)

    LaunchedEffect(isPulseActive) {
        if (isPulseActive) {
            while (isActive) {
                val target = AudioEffectsManager.visualizerProcessor.bassEnergy.coerceIn(0f, 1f)
                val cur = beatEnergyState.floatValue
                beatEnergyState.floatValue = cur + (target - cur) * 0.35f
                delay(33L)
            }
        } else {
            beatEnergyState.floatValue = 0f
        }
    }

    this.graphicsLayer {
        val combined = latestBaseScale * (1f + (beatEnergyState.floatValue * 0.018f))
        scaleX = combined
        scaleY = combined
        val tilt = tiltYProvider()
        if (abs(tilt) > 0.01f) {
            rotationY = tilt
            cameraDistance = 16f * density
        }
        if (compositingOffscreen) {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    }
}

// Leaf Scrubber Wrapper (Isolates 120ms manager.currentPosition updates from the full player page)
@UnstableApi
@Composable
private fun PlayerScrubberSection(
    manager: MusicManager,
    pageSong: Song,
    isCurrentActiveTrack: Boolean,
    accentColor: Color,
    textColor: Color,
    isDark: Boolean
) {
    val displayedPos = if (isCurrentActiveTrack) manager.currentPosition else 0L
    val displayedDuration = pageSong.duration.coerceAtLeast(1L)

    MelovishPlayerScrubber(
        song = pageSong,
        currentPositionMs = displayedPos,
        durationMs = displayedDuration,
        accentColor = accentColor,
        textColor = textColor,
        isDark = isDark,
        isWaveformEnabled = manager.isWaveformSeekbarEnabled,
        loopStartMs = if (isCurrentActiveTrack) manager.abLoopStartMs else null,
        loopEndMs = if (isCurrentActiveTrack) manager.abLoopEndMs else null,
        isAbLoopActive = isCurrentActiveTrack && manager.isAbLoopActive,
        onSeek = {
            manager.triggerHapticFeedback(false)
            manager.seekTo(it)
        }
    )
}

// Leaf Sleep Timer Dock Button (Isolates 1s countdown updates from the full player page)
@UnstableApi
@Composable
private fun SleepTimerDockButton(
    manager: MusicManager,
    userAccent: Color,
    defaultTint: Color,
    onClick: () -> Unit
) {
    val remaining = manager.sleepTimerRemainingSeconds
    val isTimerActive = remaining > 0
    val timerTint by animateColorAsState(
        targetValue = if (isTimerActive) userAccent else defaultTint,
        animationSpec = MelovishMotion.effectSpring(),
        label = "sleepDockTint"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
            .bounceClick(onClick = onClick)
    ) {
        SleepTimerClockIcon(
            isActive = isTimerActive,
            tint = timerTint,
            modifier = Modifier.size(24.dp)
        )
        AnimatedVisibility(
            visible = isTimerActive,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.8f) + expandHorizontally(),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f) + shrinkHorizontally()
        ) {
            Text(
                text = " ${remaining / 60}m",
                fontSize = 12.5.sp,
                color = userAccent,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

// =========================================================================
// 📌 UNIFIED 5-BUTTON FULL PLAYER DOCK VECTOR ICONS (24dp, 2.3dp BOLDNESS)
// =========================================================================

// Option H1: Sculpted Luxury Heart with Always-On Favorites Glow + Fireworks Sparkle Burst + Elastic Double-Beat
@Composable
fun HeartIconVector(
    isFavorite: Boolean,
    defaultTint: Color,
    modifier: Modifier = Modifier,
    songId: Long = 0L
) {
    val glowAlphaState = animateFloatAsState(
        targetValue = if (isFavorite) 1f else 0f,
        animationSpec = tween(durationMillis = if (isFavorite) 240 else 200, easing = FastOutSlowInEasing),
        label = "heartPersistentGlow"
    )
    val popScale = remember(songId) { Animatable(1f) }
    val burstProgress = remember(songId) { Animatable(0f) }
    var previousFav by remember(songId) { mutableStateOf(isFavorite) }

    LaunchedEffect(songId, isFavorite) {
        if (isFavorite && !previousFav) {
            launch {
                popScale.snapTo(0.72f)
                popScale.animateTo(1.38f, spring(dampingRatio = 0.42f, stiffness = 780f))
                popScale.animateTo(0.94f, tween(durationMillis = 85, easing = FastOutSlowInEasing))
                popScale.animateTo(1.12f, spring(dampingRatio = 0.48f, stiffness = 620f))
                popScale.animateTo(1.0f, spring(dampingRatio = 0.68f, stiffness = 480f))
            }
            launch {
                burstProgress.snapTo(0.001f)
                burstProgress.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
                burstProgress.snapTo(0f)
            }
        } else if (!isFavorite && previousFav) {
            popScale.snapTo(0.86f)
            popScale.animateTo(1.0f, MelovishMotion.snappySpring())
        }
        previousFav = isFavorite
    }

    Box(modifier = modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier
                .requiredSize(56.dp)
                .drawWithCache {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    val glowR = maxR * 0.94f
                    val glowBrush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFFFF1E4D).copy(alpha = 0.64f),
                            0.46f to Color(0xFFFF4D7D).copy(alpha = 0.34f),
                            0.78f to Color(0xFFFF2A55).copy(alpha = 0.12f),
                            1.0f to Color.Transparent
                        ),
                        center = c,
                        radius = glowR
                    )
                    val cosAngles = FloatArray(8) { i -> cos(Math.toRadians((i * 45.0) - 22.5)).toFloat() }
                    val sinAngles = FloatArray(8) { i -> sin(Math.toRadians((i * 45.0) - 22.5)).toFloat() }
                    val ringColorBase = Color(0xFFFF4D7D)
                    val dpToPx = 1.dp.toPx()

                    onDrawBehind {
                        val glowAlpha = glowAlphaState.value
                        val p = burstProgress.value
                        if (glowAlpha <= 0.01f && p <= 0.005f) return@onDrawBehind

                        if (glowAlpha > 0.01f) {
                            drawCircle(
                                brush = glowBrush,
                                radius = glowR,
                                center = c,
                                alpha = glowAlpha
                            )
                        }

                        if (p > 0.005f && p < 0.995f) {
                            val fade = (1f - p).coerceIn(0f, 1f)
                            val easeOut = 1f - (1f - p) * (1f - p)

                            drawCircle(
                                color = ringColorBase.copy(alpha = 0.68f * fade),
                                radius = (maxR * 0.36f) + (maxR * 0.56f * easeOut),
                                center = c,
                                style = Stroke(width = (2.4f * fade * dpToPx).coerceAtLeast(0.6f))
                            )

                            for (i in 0 until 8) {
                                val isOuter = (i % 2 == 0)
                                val dist = (maxR * (if (isOuter) 0.40f else 0.34f)) +
                                    (maxR * (if (isOuter) 0.56f else 0.44f) * easeOut)
                                val sx = c.x + (dist * cosAngles[i])
                                val sy = c.y + (dist * sinAngles[i])
                                val dotRadius = ((if (isOuter) 2.5f else 1.8f) * (0.35f + 0.65f * fade)) * dpToPx
                                drawCircle(
                                    color = HeartSparkleColors[i % HeartSparkleColors.size].copy(alpha = fade),
                                    radius = dotRadius,
                                    center = Offset(sx, sy)
                                )
                            }
                        }
                    }
                }
        )

        Spacer(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val heartPath = Path().apply {
                        moveTo(w * 0.50f, h * 0.90f)
                        cubicTo(w * 0.14f, h * 0.65f, w * 0.04f, h * 0.45f, w * 0.04f, h * 0.30f)
                        cubicTo(w * 0.04f, h * 0.14f, w * 0.17f, h * 0.06f, w * 0.30f, h * 0.06f)
                        cubicTo(w * 0.40f, h * 0.06f, w * 0.46f, h * 0.13f, w * 0.50f, h * 0.21f)
                        cubicTo(w * 0.54f, h * 0.13f, w * 0.60f, h * 0.06f, w * 0.70f, h * 0.06f)
                        cubicTo(w * 0.83f, h * 0.06f, w * 0.96f, h * 0.14f, w * 0.96f, h * 0.30f)
                        cubicTo(w * 0.96f, h * 0.45f, w * 0.86f, h * 0.65f, w * 0.50f, h * 0.90f)
                        close()
                    }
                    val shineArc = Path().apply {
                        moveTo(w * 0.16f, h * 0.31f)
                        cubicTo(w * 0.16f, h * 0.21f, w * 0.22f, h * 0.16f, w * 0.30f, h * 0.16f)
                    }
                    val favFillBrush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFF6B95), Color(0xFFFF1E4D), Color(0xFFD90429)),
                        start = Offset.Zero,
                        end = Offset(w, h)
                    )
                    val favRimBrush = Brush.verticalGradient(listOf(Color(0xFFFF9EB8), Color(0xFFFF1744)))
                    val haloStroke = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val rimStroke = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val shineStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    val outlineStroke = Stroke(width = 2.3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val favActive = isFavorite
                    val outlineTint = defaultTint

                    onDrawBehind {
                        if (favActive) {
                            drawPath(path = heartPath, color = Color(0x77FF2A55), style = haloStroke)
                            drawPath(path = heartPath, brush = favFillBrush, style = Fill)
                            drawPath(path = heartPath, brush = favRimBrush, style = rimStroke)
                            drawPath(path = shineArc, color = Color.White.copy(alpha = 0.60f), style = shineStroke)
                        } else {
                            drawPath(path = heartPath, color = outlineTint, style = outlineStroke)
                        }
                    }
                }
        )
    }
}

// Vector Bold Clock Icon with Top Timer Crown (24dp, 2.3dp stroke)
@Composable
fun SleepTimerClockIcon(
    isActive: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier.size(24.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val center = Offset(w * 0.5f, h * 0.54f)
            val radius = w * 0.40f
            val strokeW = 2.3f.dp.toPx()
            val circleStroke = Stroke(width = strokeW)
            val dotR = 2.4f.dp.toPx()

            onDrawBehind {
                drawLine(
                    color = tint,
                    start = Offset(w * 0.40f, h * 0.06f),
                    end = Offset(w * 0.60f, h * 0.06f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.06f),
                    end = Offset(w * 0.50f, h * 0.14f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = tint,
                    radius = radius,
                    center = center,
                    style = circleStroke
                )
                drawLine(
                    color = tint,
                    start = center,
                    end = Offset(center.x - radius * 0.42f, center.y - radius * 0.35f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = center,
                    end = Offset(center.x + radius * 0.52f, center.y - radius * 0.48f),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = tint,
                    radius = dotR,
                    center = center
                )
            }
        }
    )
}

// Vector 3-Sliders Equalizer Icon (24dp, 2.3dp stroke)
@Composable
fun EqualizerSlidersIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier.size(24.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val strokeW = 2.3f.dp.toPx()
            val knobRadius = 3.2f.dp.toPx()
            val knobStroke = Stroke(strokeW)

            val y1 = h * 0.22f
            val knobX1 = w * 0.30f
            val y2 = h * 0.50f
            val knobX2 = w * 0.70f
            val y3 = h * 0.78f
            val knobX3 = w * 0.45f

            onDrawBehind {
                drawLine(tint, Offset(w * 0.08f, y1), Offset(knobX1 - knobRadius, y1), strokeW, StrokeCap.Round)
                drawLine(tint, Offset(knobX1 + knobRadius, y1), Offset(w * 0.92f, y1), strokeW, StrokeCap.Round)
                drawCircle(tint, knobRadius, Offset(knobX1, y1), style = knobStroke)

                drawLine(tint, Offset(w * 0.08f, y2), Offset(knobX2 - knobRadius, y2), strokeW, StrokeCap.Round)
                drawLine(tint, Offset(knobX2 + knobRadius, y2), Offset(w * 0.92f, y2), strokeW, StrokeCap.Round)
                drawCircle(tint, knobRadius, Offset(knobX2, y2), style = knobStroke)

                drawLine(tint, Offset(w * 0.08f, y3), Offset(knobX3 - knobRadius, y3), strokeW, StrokeCap.Round)
                drawLine(tint, Offset(knobX3 + knobRadius, y3), Offset(w * 0.92f, y3), strokeW, StrokeCap.Round)
                drawCircle(tint, knobRadius, Offset(knobX3, y3), style = knobStroke)
            }
        }
    )
}

// Custom 24dp Queue Vector Icon (3 Bold Rounded Bars + Bold Musical Note — matches 2.3dp boldness)
@Composable
fun QueueMusicVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier.size(24.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val strokeW = 2.3f.dp.toPx()

            val noteFlag = Path().apply {
                moveTo(w * 0.74f, h * 0.74f)
                lineTo(w * 0.74f, h * 0.36f)
                quadraticBezierTo(w * 0.87f, h * 0.38f, w * 0.93f, h * 0.48f)
            }
            val noteStroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

            onDrawBehind {
                drawLine(tint, Offset(w * 0.08f, h * 0.22f), Offset(w * 0.88f, h * 0.22f), strokeW, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.08f, h * 0.50f), Offset(w * 0.56f, h * 0.50f), strokeW, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.08f, h * 0.78f), Offset(w * 0.46f, h * 0.78f), strokeW, StrokeCap.Round)

                drawPath(noteFlag, color = tint, style = noteStroke)
                drawOval(
                    color = tint,
                    topLeft = Offset(w * 0.54f, h * 0.65f),
                    size = Size(w * 0.24f, h * 0.20f)
                )
            }
        }
    )
}

// Custom 24dp Horizontal More Dots Icon (3 Crisp Bold Circles — exact visual weight match)
@Composable
fun MoreOptionsVectorIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier.size(24.dp).drawWithCache {
            val cy = size.height * 0.50f
            val dotR = 2.4f.dp.toPx()
            val c1 = Offset(size.width * 0.18f, cy)
            val c2 = Offset(size.width * 0.50f, cy)
            val c3 = Offset(size.width * 0.82f, cy)
            onDrawBehind {
                drawCircle(color = tint, radius = dotR, center = c1)
                drawCircle(color = tint, radius = dotR, center = c2)
                drawCircle(color = tint, radius = dotR, center = c3)
            }
        }
    )
}

// Triple-Line Drag Handle Icon
@Composable
fun ReorderDragHandle(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val strokeW = 3.2f.dp.toPx()
            onDrawBehind {
                drawLine(color = tint, start = Offset(w * 0.10f, h * 0.25f), end = Offset(w * 0.90f, h * 0.25f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(color = tint, start = Offset(w * 0.10f, h * 0.50f), end = Offset(w * 0.90f, h * 0.50f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawLine(color = tint, start = Offset(w * 0.10f, h * 0.75f), end = Offset(w * 0.90f, h * 0.75f), strokeWidth = strokeW, cap = StrokeCap.Round)
            }
        }
    )
}

// =========================================================================
// 📌 GLITCH-FREE ALBUM ART VOLUME + VELOCITY-GATED FLICK GESTURE ENGINE
// =========================================================================

@UnstableApi
private fun Modifier.albumArtVolumeAndFlickGesture(
    enabled: Boolean,
    context: Context,
    manager: MusicManager,
    onVolumeDragStart: (Float) -> Unit,
    onVolumeFractionChange: (Float) -> Unit,
    onVolumeDragEnd: () -> Unit,
    onVolumeDragCancel: () -> Unit,
    onFlickUp: () -> Unit,
    onFlickDown: () -> Unit
): Modifier = composed {
    if (!enabled) return@composed this
    val latestOnStart by rememberUpdatedState(onVolumeDragStart)
    val latestOnChange by rememberUpdatedState(onVolumeFractionChange)
    val latestOnEnd by rememberUpdatedState(onVolumeDragEnd)
    val latestOnCancel by rememberUpdatedState(onVolumeDragCancel)
    val latestOnFlickUp by rememberUpdatedState(onFlickUp)
    val latestOnFlickDown by rememberUpdatedState(onFlickDown)

    this.pointerInput(enabled) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val touchSlop = viewConfiguration.touchSlop
        val flickMinDistPx = 42.dp.toPx()
        val flickVelocityPx = 950f
        val fullSweepHeightPx = 225.dp.toPx().coerceAtLeast(1f)

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)

            val minVol = if (audioManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try { audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC) } catch (_: Exception) { 0 }
            } else {
                0
            }
            val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
            val volRange = (maxVol - minVol).coerceAtLeast(1)
            val initialVolStep = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            val initialFraction = ((initialVolStep - minVol).toFloat() / volRange.toFloat()).coerceIn(0f, 1f)

            var totalDx = 0f
            var totalDy = 0f
            var verticalLocked = false
            var lockTimeMs = 0L
            var volumeEngaged = false
            var volumeAnchorY = down.position.y
            var lastAppliedStep = initialVolStep
            var lastFraction = initialFraction
            var cancelledByOther = false

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                if (!change.pressed) {
                    if (verticalLocked && !cancelledByOther) {
                        val velY = velocityTracker.calculateVelocity().y
                        val gestureDurationMs = (change.uptimeMillis - down.uptimeMillis).coerceAtLeast(1L)

                        val isFastUpFlick = (velY < -flickVelocityPx && totalDy < -flickMinDistPx) ||
                            (!volumeEngaged && totalDy < -(flickMinDistPx * 1.15f) && gestureDurationMs < 280L)
                        val isFastDownFlick = (velY > flickVelocityPx && totalDy > flickMinDistPx) ||
                            (!volumeEngaged && totalDy > (flickMinDistPx * 1.15f) && gestureDurationMs < 280L)

                        val allowFlick = !volumeEngaged || (gestureDurationMs < 250L && abs(velY) > 1080f)

                        if (allowFlick && isFastUpFlick) {
                            if (volumeEngaged && lastAppliedStep != initialVolStep) {
                                try { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, initialVolStep, 0) } catch (_: Exception) {}
                            }
                            if (volumeEngaged) latestOnCancel()
                            manager.triggerHapticFeedback(false)
                            latestOnFlickUp()
                        } else if (allowFlick && isFastDownFlick) {
                            if (volumeEngaged && lastAppliedStep != initialVolStep) {
                                try { audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, initialVolStep, 0) } catch (_: Exception) {}
                            }
                            if (volumeEngaged) latestOnCancel()
                            manager.triggerHapticFeedback(false)
                            latestOnFlickDown()
                        } else if (volumeEngaged) {
                            latestOnEnd()
                        }
                    }
                    break
                }

                velocityTracker.addPosition(change.uptimeMillis, change.position)
                val delta = change.position - change.previousPosition
                totalDx += delta.x
                totalDy += delta.y

                if (!verticalLocked) {
                    if (change.isConsumed || (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.1f)) {
                        cancelledByOther = true
                        break
                    }
                    if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx) * 1.25f) {
                        verticalLocked = true
                        lockTimeMs = change.uptimeMillis
                        volumeAnchorY = change.position.y
                        change.consume()
                    }
                } else {
                    change.consume()
                    val heldSinceLockMs = change.uptimeMillis - lockTimeMs
                    if (!volumeEngaged) {
                        val instantVelY = abs(velocityTracker.calculateVelocity().y)
                        val shouldEngageVolume = (heldSinceLockMs >= 95L && instantVelY < 900f) || heldSinceLockMs >= 170L
                        if (shouldEngageVolume) {
                            volumeEngaged = true
                            volumeAnchorY = change.position.y
                            latestOnStart(initialFraction)
                        }
                    }
                    if (volumeEngaged && audioManager != null) {
                        val deltaYFromAnchor = volumeAnchorY - change.position.y
                        val newFraction = (initialFraction + (deltaYFromAnchor / fullSweepHeightPx)).coerceIn(0f, 1f)
                        if (abs(newFraction - lastFraction) > 0.002f) {
                            lastFraction = newFraction
                            latestOnChange(newFraction)
                        }
                        val targetStep = (minVol + (newFraction * volRange).roundToInt()).coerceIn(minVol, maxVol)
                        if (targetStep != lastAppliedStep) {
                            lastAppliedStep = targetStep
                            try {
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                            } catch (_: Exception) {}
                            manager.triggerHapticFeedback(targetStep == minVol || targetStep == maxVol)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 📌 OPTION V1: VERTICAL LIQUID GLASS VOLUME PILL HUD (120Hz)
// =========================================================================

@Composable
private fun VolumeSpeakerVectorIcon(
    level: Float,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val strokeW = 1.7.dp.toPx()

        val speakerBody = Path().apply {
            moveTo(w * 0.10f, h * 0.36f)
            lineTo(w * 0.28f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.50f, h * 0.84f)
            lineTo(w * 0.28f, h * 0.64f)
            lineTo(w * 0.10f, h * 0.64f)
            close()
        }
        drawPath(speakerBody, color = tint, style = Fill)

        if (level <= 0.01f) {
            drawLine(
                color = Color(0xFFFF5C77),
                start = Offset(w * 0.62f, h * 0.34f),
                end = Offset(w * 0.90f, h * 0.66f),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFFF5C77),
                start = Offset(w * 0.90f, h * 0.34f),
                end = Offset(w * 0.62f, h * 0.66f),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        } else {
            drawArc(
                color = tint.copy(alpha = 0.88f),
                startAngle = -42f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(w * 0.44f, h * 0.28f),
                size = Size(w * 0.28f, h * 0.44f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
            if (level > 0.52f) {
                drawArc(
                    color = tint,
                    startAngle = -46f,
                    sweepAngle = 92f,
                    useCenter = false,
                    topLeft = Offset(w * 0.50f, h * 0.16f),
                    size = Size(w * 0.44f, h * 0.68f),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun AlbumArtVolumeHud(
    visible: Boolean,
    volumeFraction: Float,
    accentColor: Color,
    glowTint: Color,
    manager: MusicManager,
    modifier: Modifier = Modifier
) {
    val isDark = manager.isDarkMode
    val animatedFill by animateFloatAsState(
        targetValue = volumeFraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 920f),
        label = "volumeLiquidFill"
    )
    val percent = (animatedFill * 100f).roundToInt().coerceIn(0, 100)
    val baseScrim = if (isDark) Color(0xBB090E1A) else Color(0xCCFFFFFF)
    val contentTint = if (isDark) Color.White else Color(0xFF0F172A)
    val hudBorderBrush = remember(isDark, accentColor) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.55f else 0.92f),
                accentColor.copy(alpha = 0.42f)
            )
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) +
            scaleIn(initialScale = 0.84f, animationSpec = MelovishMotion.snappySpring()) +
            slideInHorizontally(animationSpec = MelovishMotion.snappySpring()) { it / 2 },
        exit = fadeOut(tween(240, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.88f, animationSpec = tween(220)) +
            slideOutHorizontally(animationSpec = tween(220)) { it / 2 },
        modifier = modifier.zIndex(30f)
    ) {
        Column(
            modifier = Modifier
                .width(46.dp)
                .shadow(16.dp, PlayerCardShape24, spotColor = accentColor.copy(alpha = 0.45f))
                .clip(PlayerCardShape24)
                .background(baseScrim)
                .background(manager.getCurrentDialogColor().copy(alpha = 0.42f))
                .border(width = 1.2.dp, brush = hudBorderBrush, shape = PlayerCardShape24)
                .padding(vertical = 11.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$percent%",
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )

            Canvas(
                modifier = Modifier
                    .width(12.dp)
                    .height(114.dp)
            ) {
                val r = size.width / 2f
                val grooveColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0F172A).copy(alpha = 0.12f)
                drawRoundRect(
                    color = grooveColor,
                    cornerRadius = CornerRadius(r, r)
                )

                val fillH = (size.height * animatedFill).coerceIn(0f, size.height)
                if (fillH > 1.5f) {
                    val topY = size.height - fillH
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(glowTint, accentColor),
                            startY = topY,
                            endY = size.height
                        ),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, fillH),
                        cornerRadius = CornerRadius(r, r)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.65f),
                        radius = (size.width * 0.24f),
                        center = Offset(size.width / 2f, (topY + r).coerceAtMost(size.height - r))
                    )
                }
            }

            VolumeSpeakerVectorIcon(
                level = animatedFill,
                tint = contentTint
            )
        }
    }
}

// =========================================================================
// 📌 OPTION D1 + DIRECTIONAL AURORA BEAM: LUXURY DOUBLE-TAP SKIP OVERLAY
// =========================================================================

@Composable
private fun LuxuryDoubleTapSkipOverlay(
    side: Int,
    accumulatedSeconds: Int,
    pulseKey: Int,
    accentColor: Color,
    glowTint: Color
) {
    val rippleProgress = remember { Animatable(0f) }
    val chevronWave = remember { Animatable(0f) }
    var renderedSide by remember { mutableIntStateOf(0) }
    var renderedSeconds by remember { mutableIntStateOf(10) }

    if (side != 0) {
        renderedSide = side
        renderedSeconds = accumulatedSeconds.coerceAtLeast(10)
    }

    LaunchedEffect(pulseKey) {
        if (pulseKey > 0 && side != 0) {
            launch {
                rippleProgress.snapTo(0f)
                rippleProgress.animateTo(1f, tween(durationMillis = 460, easing = FastOutSlowInEasing))
            }
            launch {
                chevronWave.snapTo(0f)
                chevronWave.animateTo(1f, tween(durationMillis = 520, easing = LinearEasing))
            }
        }
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (side != 0) 1f else 0f,
        animationSpec = tween(durationMillis = if (side != 0) 90 else 280, easing = FastOutSlowInEasing),
        label = "luxurySkipOverlayAlpha"
    )

    if (overlayAlpha <= 0.01f || renderedSide == 0) return

    val isRight = renderedSide > 0
    val auroraBrush = remember(isRight, accentColor, glowTint) {
        if (isRight) {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.32f to Color.Transparent,
                    0.68f to accentColor.copy(alpha = 0.22f),
                    0.90f to glowTint.copy(alpha = 0.42f),
                    1.0f to Color.White.copy(alpha = 0.28f)
                )
            )
        } else {
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.0f to Color.White.copy(alpha = 0.28f),
                    0.10f to glowTint.copy(alpha = 0.42f),
                    0.32f to accentColor.copy(alpha = 0.22f),
                    0.68f to Color.Transparent
                )
            )
        }
    }
    val pillBorderBrush = remember(glowTint) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.65f),
                glowTint.copy(alpha = 0.55f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val origin = Offset(
                        x = if (isRight) w * 1.12f else -w * 0.12f,
                        y = h * 0.50f
                    )
                    val rimStroke = Stroke(width = 1.6.dp.toPx())
                    onDrawBehind {
                        val rp = rippleProgress.value.coerceIn(0f, 1f)
                        val rippleFade = (1f - rp).coerceIn(0f, 1f)

                        drawRect(brush = auroraBrush, size = size)

                        val baseRadius = w * (0.30f + (0.34f * rp))
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.24f),
                                    0.68f to accentColor.copy(alpha = 0.18f * (0.45f + 0.55f * rippleFade)),
                                    0.92f to glowTint.copy(alpha = 0.34f * rippleFade),
                                    1.0f to Color.Transparent
                                ),
                                center = origin,
                                radius = baseRadius
                            ),
                            radius = baseRadius,
                            center = origin
                        )

                        if (rippleFade > 0.04f) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.55f * rippleFade),
                                radius = baseRadius * 0.96f,
                                center = origin,
                                style = rimStroke
                            )
                        }
                    }
                }
        )

        Column(
            modifier = Modifier
                .align(if (isRight) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Spacer(
                modifier = Modifier
                    .width(54.dp)
                    .height(22.dp)
                    .drawWithCache {
                        val cw = size.width
                        val ch = size.height
                        val strokeStyle = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val shiftPx = 3.dp.toPx()
                        val armW = 5.5.dp.toPx()
                        val armH = ch * 0.36f
                        val chevronPath = Path()

                        onDrawBehind {
                            val wave = chevronWave.value
                            for (i in 0..2) {
                                val orderIdx = if (isRight) i else (2 - i)
                                val localPhase = ((wave * 1.6f) - (orderIdx * 0.28f)).coerceIn(0f, 1f)
                                val chevronAlpha = (0.30f + (0.70f * sin(localPhase * Math.PI.toFloat()))).coerceIn(0.28f, 1f)
                                val shiftX = (if (isRight) 1f else -1f) * (localPhase * shiftPx)
                                val cx = (cw * (0.20f + i * 0.30f)) + shiftX

                                chevronPath.reset()
                                if (isRight) {
                                    chevronPath.moveTo(cx - armW * 0.5f, ch * 0.5f - armH)
                                    chevronPath.lineTo(cx + armW * 0.5f, ch * 0.5f)
                                    chevronPath.lineTo(cx - armW * 0.5f, ch * 0.5f + armH)
                                } else {
                                    chevronPath.moveTo(cx + armW * 0.5f, ch * 0.5f - armH)
                                    chevronPath.lineTo(cx - armW * 0.5f, ch * 0.5f)
                                    chevronPath.lineTo(cx + armW * 0.5f, ch * 0.5f + armH)
                                }
                                drawPath(
                                    path = chevronPath,
                                    color = Color.White.copy(alpha = chevronAlpha),
                                    style = strokeStyle
                                )
                            }
                        }
                    }
            )

            Box(
                modifier = Modifier
                    .shadow(10.dp, PlayerCardShape16, spotColor = accentColor.copy(alpha = 0.55f))
                    .clip(PlayerCardShape16)
                    .background(Color(0x990A0F1E))
                    .border(width = 1.1.dp, brush = pillBorderBrush, shape = PlayerCardShape16)
                    .padding(horizontal = 13.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = renderedSeconds,
                    transitionSpec = {
                        (fadeIn(tween(90)) + scaleIn(initialScale = 0.80f, animationSpec = MelovishMotion.snappySpring())) togetherWith
                            (fadeOut(tween(70)) + scaleOut(targetScale = 1.15f)) using SizeTransform(clip = false)
                    },
                    label = "skipSecondsPop"
                ) { secs ->
                    Text(
                        text = if (isRight) "+${secs}s" else "-${secs}s",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp
                    )
                }
            }
        }
    }
}

// Spinning Cassette Tape Reel for Retro Layout (Draw-phase rotation via angle provider)
@Composable
private fun RetroCassetteReel(
    angleProvider: () -> Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Spacer(
        modifier = modifier
            .graphicsLayer { rotationZ = angleProvider() }
            .drawWithCache {
                val r = size.minDimension / 2f
                val c = Offset(size.width / 2f, size.height / 2f)
                val rimStroke = Stroke(width = 1.6.dp.toPx())
                val spokeW = 2.dp.toPx()
                val starts = Array(6) { i ->
                    val rad = Math.toRadians((i * 60).toDouble())
                    Offset(c.x + (r * 0.38f * cos(rad)).toFloat(), c.y + (r * 0.38f * sin(rad)).toFloat())
                }
                val ends = Array(6) { i ->
                    val rad = Math.toRadians((i * 60).toDouble())
                    Offset(c.x + (r * 0.78f * cos(rad)).toFloat(), c.y + (r * 0.78f * sin(rad)).toFloat())
                }
                onDrawBehind {
                    drawCircle(color = Color(0xFF0F172A), radius = r, center = c)
                    drawCircle(color = Color.White.copy(alpha = 0.78f), radius = r * 0.88f, center = c, style = rimStroke)
                    drawCircle(color = accent.copy(alpha = 0.85f), radius = r * 0.36f, center = c)
                    for (i in 0 until 6) {
                        drawLine(color = Color.White.copy(alpha = 0.88f), start = starts[i], end = ends[i], strokeWidth = spokeW, cap = StrokeCap.Round)
                    }
                    drawCircle(color = Color(0xFF0F172A), radius = r * 0.18f, center = c)
                }
            }
    )
}

// Full Player Sheet with 1:1 Finger-Tracked Morph & Top-Header Drag-to-Dismiss, 7 Layouts,
// Zero-Jitter A-B Loop Bar, Album-Art Volume Gesture, Luxury Aurora Skip & Live 1:1 Blur Fading
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun FullPlayerSheet(
    manager: MusicManager,
    expandProgressProvider: () -> Float = { 1f },
    onExpandDragDelta: (Float) -> Unit = {},
    onExpandDragEnd: (Float) -> Unit = {},
    onDismiss: () -> Unit,
    onGoToArtist: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val playerScope = rememberCoroutineScope()
    val localDensity = LocalDensity.current
    val isDark = manager.isDarkMode
    val userAccent = manager.accentColor
    val monoColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)

    val currentQueue = remember(manager.queueVersion, manager.playbackQueue.size, manager.currentSong?.id) {
        if (manager.playbackQueue.isNotEmpty()) manager.playbackQueue.toList()
        else if (manager.currentSong != null) listOf(manager.currentSong!!)
        else emptyList()
    }

    if (currentQueue.isEmpty()) return

    val latestQueue by rememberUpdatedState(currentQueue)
    val latestOnExpandDragDelta by rememberUpdatedState(onExpandDragDelta)
    val latestOnExpandDragEnd by rememberUpdatedState(onExpandDragEnd)
    val currentSongIndex = currentQueue.indexOfFirst { it.id == manager.currentSong?.id }.coerceAtLeast(0)

    val pagerState = rememberPagerState(
        initialPage = currentSongIndex,
        pageCount = { currentQueue.size }
    )

    var sheetHeightPx by remember { mutableFloatStateOf(with(localDensity) { 800.dp.toPx() }) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var userInitiatedScroll by remember { mutableStateOf(false) }
    var isQueueReorderingActive by remember { mutableStateOf(false) }

    var isAlbumArtLyricsFlipped by remember { mutableStateOf(false) }
    var showMenuModal by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showTagEditorDialog by remember { mutableStateOf(false) }
    var showLyricsDialog by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showAbLoopControls by remember { mutableStateOf(false) }

    // Unified live 1:1 blur tracker for EVERY dialog opened inside FullPlayerSheet
    val playerBlurTracker = remember { ModalBlurTracker() }

    LaunchedEffect(manager.currentSong?.id, currentQueue) {
        val targetIdx = currentQueue.indexOfFirst { it.id == manager.currentSong?.id }
        if (targetIdx != -1 && targetIdx != pagerState.currentPage && !pagerState.isScrollInProgress) {
            isProgrammaticScroll = true
            userInitiatedScroll = false
            try {
                pagerState.scrollToPage(targetIdx)
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    LaunchedEffect(pagerState, isQueueReorderingActive, showQueueSheet) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }.collect { (inProgress, settledPage) ->
            if (inProgress) {
                if (!isProgrammaticScroll) {
                    userInitiatedScroll = true
                }
            } else if (userInitiatedScroll) {
                userInitiatedScroll = false
                if (!isProgrammaticScroll && !isQueueReorderingActive && !showQueueSheet) {
                    val queueSnapshot = latestQueue
                    if (settledPage in queueSnapshot.indices) {
                        val targetSong = queueSnapshot[settledPage]
                        if (targetSong.id != manager.currentSong?.id) {
                            manager.playSong(
                                song = targetSong,
                                queue = queueSnapshot,
                                section = manager.currentSectionName,
                                preserveShuffleState = true,
                                isAlreadyShuffled = manager.isShuffleOn
                            )
                        }
                    }
                }
            }
        }
    }

    // Luxury D1 + Aurora Beam Double-Tap Skip State (with Rapid-Tap Stacking + 3D Art Recoil)
    var activeSkipSide by remember { mutableIntStateOf(0) }
    var activeSkipSeconds by remember { mutableIntStateOf(0) }
    var skipPulseKey by remember { mutableIntStateOf(0) }
    val artSkipTiltY = remember { Animatable(0f) }

    val triggerLuxurySkip: (Int) -> Unit = { direction ->
        manager.triggerHapticFeedback(false)
        val nextSecs = if (activeSkipSide == direction) (activeSkipSeconds + 10).coerceAtMost(90) else 10
        activeSkipSide = direction
        activeSkipSeconds = nextSecs
        skipPulseKey++
        val targetMs = (manager.currentPosition + (direction * 10000L)).coerceIn(0L, manager.duration.coerceAtLeast(1L))
        manager.seekTo(targetMs)

        playerScope.launch {
            artSkipTiltY.stop()
            artSkipTiltY.animateTo(
                targetValue = if (direction < 0) -5.5f else 5.5f,
                animationSpec = tween(durationMillis = 85, easing = FastOutSlowInEasing)
            )
            artSkipTiltY.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.54f, stiffness = 420f)
            )
        }
    }

    val onDoubleTapLeftAction: () -> Unit = { triggerLuxurySkip(-1) }
    val onDoubleTapRightAction: () -> Unit = { triggerLuxurySkip(1) }

    LaunchedEffect(skipPulseKey) {
        if (skipPulseKey > 0) {
            delay(820L)
            activeSkipSide = 0
            activeSkipSeconds = 0
        }
    }

    // Option V1: Vertical Liquid Glass Volume HUD State
    var isVolumeHudVisible by remember { mutableStateOf(false) }
    var isVolumeActivelyDragging by remember { mutableStateOf(false) }
    var liveVolumeFraction by remember { mutableFloatStateOf(0.5f) }
    var volumeHudHideToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(volumeHudHideToken, isVolumeActivelyDragging) {
        if (isVolumeHudVisible && !isVolumeActivelyDragging) {
            delay(750L)
            isVolumeHudVisible = false
        }
    }

    val safeIndex = pagerState.settledPage.coerceIn(0, currentQueue.size - 1)
    val activeSong = if (!pagerState.isScrollInProgress && !userInitiatedScroll) {
        manager.currentSong ?: currentQueue[safeIndex]
    } else {
        currentQueue[safeIndex]
    }
    var albumArtBitmap by remember(activeSong.id) { mutableStateOf(manager.getCachedAlbumArt(activeSong.id)) }
    LaunchedEffect(activeSong.id) {
        if (!manager.hasConfirmedNoAlbumArt(activeSong.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(activeSong)
        }
    }

    val defaultAccentHsv = remember(userAccent) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(userAccent.toArgb(), it) }
    }
    val defaultMeshOrbs = remember(defaultAccentHsv, isDark) {
        buildHarmoniousMeshOrbs(defaultAccentHsv[0], defaultAccentHsv[1].coerceIn(0.45f, 0.85f), isDark)
    }

    val defaultDarkPalette = remember(userAccent, defaultMeshOrbs) {
        MaterialYouPalette(
            bgTop = Color(0xFF1E1F28),
            bgBottom = Color(0xFF0B0C10),
            primaryAccent = userAccent,
            surface = Color(0x33FFFFFF),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            meshOrb1 = defaultMeshOrbs.first,
            meshOrb2 = defaultMeshOrbs.second,
            meshOrb3 = defaultMeshOrbs.third
        )
    }

    val defaultLightPalette = remember(userAccent, defaultMeshOrbs) {
        MaterialYouPalette(
            bgTop = Color(0xFFFAF7F2),
            bgBottom = Color(0xFFEBE5DB),
            primaryAccent = userAccent,
            surface = Color(0x66FFFFFF),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            meshOrb1 = defaultMeshOrbs.first,
            meshOrb2 = defaultMeshOrbs.second,
            meshOrb3 = defaultMeshOrbs.third
        )
    }

    var targetPalette by remember(activeSong.id, isDark, userAccent) {
        mutableStateOf(if (isDark) defaultDarkPalette else defaultLightPalette)
    }

    LaunchedEffect(activeSong.id, albumArtBitmap, isDark, userAccent, manager.isColorfulPlayer) {
        targetPalette = if (manager.isColorfulPlayer) {
            extractMaterialYouPaletteAsync(albumArtBitmap, isDark, userAccent)
        } else {
            if (isDark) defaultDarkPalette else defaultLightPalette
        }
    }

    val animBgTop by animateColorAsState(targetPalette.bgTop, tween(300, easing = FastOutSlowInEasing), label = "bgTop")
    val animBgBottom by animateColorAsState(targetPalette.bgBottom, tween(300, easing = FastOutSlowInEasing), label = "bgBottom")
    val animSurface by animateColorAsState(targetPalette.surface, tween(300, easing = FastOutSlowInEasing), label = "surface")
    val animTextPrimary by animateColorAsState(targetPalette.textPrimary, tween(300, easing = FastOutSlowInEasing), label = "textPrimary")
    val animTextSecondary by animateColorAsState(targetPalette.textSecondary, tween(300, easing = FastOutSlowInEasing), label = "textSecondary")
    val glowTint by animateColorAsState(targetPalette.primaryAccent, tween(300), label = "glowTint")

    val animOrb1 by animateColorAsState(targetPalette.meshOrb1, tween(450, easing = FastOutSlowInEasing), label = "meshOrb1")
    val animOrb2 by animateColorAsState(targetPalette.meshOrb2, tween(450, easing = FastOutSlowInEasing), label = "meshOrb2")
    val animOrb3 by animateColorAsState(targetPalette.meshOrb3, tween(450, easing = FastOutSlowInEasing), label = "meshOrb3")

    BackHandler(enabled = isAlbumArtLyricsFlipped || showMenuModal || showSpeedDialog || showSleepDialog || showEqualizerSheet || showTagEditorDialog || showLyricsDialog || showAddToPlaylistDialog) {
        when {
            showMenuModal -> showMenuModal = false
            showSpeedDialog -> showSpeedDialog = false
            showSleepDialog -> showSleepDialog = false
            showEqualizerSheet -> showEqualizerSheet = false
            showTagEditorDialog -> showTagEditorDialog = false
            showLyricsDialog -> showLyricsDialog = false
            showAddToPlaylistDialog -> showAddToPlaylistDialog = false
            isAlbumArtLyricsFlipped -> isAlbumArtLyricsFlipped = false
        }
    }

    val isAnyPlayerDialogOpen = showMenuModal || showSpeedDialog || showSleepDialog ||
        showEqualizerSheet || showTagEditorDialog || showLyricsDialog || showAddToPlaylistDialog || showQueueSheet

    val activeLayout = manager.musicPlayerLayout
    val isGlassLayout = activeLayout == MusicPlayerLayout.GLASS
    val effectiveTextPrimary = if (isGlassLayout) Color.White else animTextPrimary
    val effectiveTextSecondary = if (isGlassLayout) Color.White.copy(alpha = 0.78f) else animTextSecondary
    val effectiveMonoColor = if (isGlassLayout) Color.White else monoColor
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val safeBackdropBitmap = albumArtBitmap?.takeIf { !it.isRecycled }
    val floatingBorderBrush = remember(userAccent) {
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.65f), userAccent.copy(alpha = 0.35f), Color.White.copy(alpha = 0.15f))
        )
    }

    val latestIsAnyDialogOpen by rememberUpdatedState(isAnyPlayerDialogOpen)
    val latestShowQueueSheet by rememberUpdatedState(showQueueSheet)

    // Reusable 1:1 top-header grab-to-dismiss modifier (tracks finger straight down & unblurs background smoothly)
    val topHeaderDragModifier = Modifier.pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            var totalDx = 0f
            var totalDy = 0f
            var isDraggingDown = false

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break

                if (!change.pressed) {
                    if (isDraggingDown) {
                        val velY = velocityTracker.calculateVelocity().y
                        latestOnExpandDragEnd(velY)
                    }
                    break
                }

                if (latestIsAnyDialogOpen || latestShowQueueSheet) {
                    if (isDraggingDown) latestOnExpandDragEnd(0f)
                    break
                }

                velocityTracker.addPosition(change.uptimeMillis, change.position)
                val delta = change.position - change.previousPosition

                if (!isDraggingDown) {
                    totalDx += delta.x
                    totalDy += delta.y
                    if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.15f) {
                        break
                    }
                    if (totalDy > touchSlop && totalDy > abs(totalDx) * 1.1f) {
                        isDraggingDown = true
                        change.consume()
                        val range = (sheetHeightPx * 0.85f).coerceAtLeast(1f)
                        latestOnExpandDragDelta(-(totalDy - touchSlop) / range)
                    }
                } else {
                    change.consume()
                    val range = (sheetHeightPx * 0.85f).coerceAtLeast(1f)
                    latestOnExpandDragDelta(-delta.y / range)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { sheetHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .graphicsLayer {
                val p = expandProgressProvider().coerceIn(0f, 1f)
                val inv = 1f - p
                val morphScale = 0.94f + (0.06f * p)
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleX = morphScale
                scaleY = morphScale
                translationY = inv * (size.height * 0.92f)
                alpha = (p / 0.14f).coerceIn(0f, 1f)
                val roundTop = p < 0.992f
                shape = if (roundTop) PlayerSheetShape28 else RectangleShape
                clip = roundTop
            }
            .background(Brush.verticalGradient(listOf(animBgTop, animBgBottom)))
            .pointerInput(Unit) {
                val touchSlop = viewConfiguration.touchSlop
                val minFlickDistPx = 38.dp.toPx()
                val slowSwipeDistPx = 76.dp.toPx()
                val minFlickVelPx = 720f

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var totalDx = 0f
                    var totalDy = 0f
                    var verticalDir = 0 // -1 = up (queue), +1 = down (1:1 live dismiss)
                    var cancelled = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if (!change.pressed) {
                            if (!cancelled && !latestIsAnyDialogOpen && !latestShowQueueSheet) {
                                val velY = velocityTracker.calculateVelocity().y
                                if (verticalDir == 1) {
                                    latestOnExpandDragEnd(velY)
                                } else if (verticalDir == -1) {
                                    val isUpFlick = (velY < -minFlickVelPx && totalDy < -minFlickDistPx) || totalDy < -slowSwipeDistPx
                                    if (isUpFlick) {
                                        manager.triggerHapticFeedback(false)
                                        showQueueSheet = true
                                    }
                                }
                            }
                            break
                        }

                        if (latestIsAnyDialogOpen || latestShowQueueSheet) {
                            if (verticalDir == 1) latestOnExpandDragEnd(0f)
                            cancelled = true
                            break
                        }

                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y

                        if (verticalDir == 0) {
                            if (change.isConsumed || (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.1f)) {
                                cancelled = true
                                break
                            }
                            if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx) * 1.25f) {
                                verticalDir = if (totalDy > 0f) 1 else -1
                                change.consume()
                                if (verticalDir == 1) {
                                    val range = (sheetHeightPx * 0.85f).coerceAtLeast(1f)
                                    latestOnExpandDragDelta(-(totalDy - touchSlop) / range)
                                }
                            }
                        } else {
                            change.consume()
                            if (verticalDir == 1) {
                                val range = (sheetHeightPx * 0.85f).coerceAtLeast(1f)
                                latestOnExpandDragDelta(-delta.y / range)
                            }
                        }
                    }
                }
            }
    ) {
        if (isGlassLayout && safeBackdropBitmap != null) {
            Image(
                bitmap = safeBackdropBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
                    .graphicsLayer { alpha = 0.88f }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PlayerGlassBackdropScrimBrush)
            )
        }

        // Isolated live blur host: smoothly blurs/unblurs 1:1 with ANY dialog drag (Queue, EQ, Sleep, Speed, Menu, etc.)
        ModalBlurHostBox(
            tracker = playerBlurTracker,
            hasFallbackModal = isAnyPlayerDialogOpen,
            modifier = Modifier.fillMaxSize()
        ) {
            if (manager.isAnimatedBackgroundEnabled) {
                AnimatedMeshBackdrop(
                    isPlaying = manager.isPlaying && !isAnyPlayerDialogOpen,
                    orb1Color = if (isGlassLayout) animOrb1.copy(alpha = 0.24f) else animOrb1,
                    orb2Color = if (isGlassLayout) animOrb2.copy(alpha = 0.20f) else animOrb2,
                    orb3Color = if (isGlassLayout) animOrb3.copy(alpha = 0.18f) else animOrb3
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarTopPadding)
                        .background(
                            if (manager.isAnimatedBackgroundEnabled || isGlassLayout) Color.Transparent
                            else animBgTop
                        )
                        .then(topHeaderDragModifier)
                )

                HorizontalPager(
                    state = pagerState,
                    pageSpacing = if (activeLayout == MusicPlayerLayout.EDGE) 0.dp else 16.dp,
                    beyondViewportPageCount = 1,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapAnimationSpec = spring(stiffness = 620f, dampingRatio = 0.86f)
                    ),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { pageIndex ->
                    val pageSong = if (
                        pageIndex == pagerState.currentPage &&
                        !pagerState.isScrollInProgress &&
                        !userInitiatedScroll &&
                        manager.currentSong != null
                    ) {
                        manager.currentSong!!
                    } else {
                        currentQueue[pageIndex]
                    }

                    var pageBmp by remember(pageSong.id) { mutableStateOf(manager.getCachedAlbumArt(pageSong.id)) }
                    LaunchedEffect(pageSong.id) {
                        if (!manager.hasConfirmedNoAlbumArt(pageSong.id) &&
                            (pageBmp == null || pageBmp?.isRecycled == true)
                        ) {
                            pageBmp = manager.loadAlbumArtAsync(pageSong)
                        }
                    }
                    val safePageBmp = pageBmp?.takeIf { !it.isRecycled }

                    val pageOffset by remember(pageIndex) {
                        derivedStateOf {
                            (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                        }
                    }

                    val isCurrentActiveTrack = pageSong.id == manager.currentSong?.id
                    val isThisSongPlaying = manager.isPlaying && isCurrentActiveTrack
                    val isPageLyricsFlipped = isAlbumArtLyricsFlipped && isCurrentActiveTrack
                    val isReactivePulseActive = isThisSongPlaying && manager.isReactiveGlowEnabled && !isAnyPlayerDialogOpen && !isPageLyricsFlipped
                    val isAlbumVolumeGestureEnabled = isCurrentActiveTrack && !isPageLyricsFlipped && !isAnyPlayerDialogOpen

                    val playPauseArtScale by animateFloatAsState(
                        targetValue = if (isThisSongPlaying || isPageLyricsFlipped) 1.0f else 0.84f,
                        animationSpec = spring(stiffness = 380f, dampingRatio = 0.72f),
                        label = "artPlayPauseScale"
                    )
                    val edgePlayPauseScale by animateFloatAsState(
                        targetValue = if (isThisSongPlaying || isPageLyricsFlipped) 1.0f else 0.92f,
                        animationSpec = spring(stiffness = 380f, dampingRatio = 0.72f),
                        label = "edgeArtPlayPauseScale"
                    )

                    val discAngleState = remember(pageSong.id) { mutableFloatStateOf(0f) }
                    LaunchedEffect(isThisSongPlaying, activeLayout, isAnyPlayerDialogOpen, isPageLyricsFlipped) {
                        if (isThisSongPlaying && !isAnyPlayerDialogOpen && !isPageLyricsFlipped && (activeLayout == MusicPlayerLayout.VINYL || activeLayout == MusicPlayerLayout.RETRO)) {
                            var lastNanos = 0L
                            val degPerSec = if (activeLayout == MusicPlayerLayout.RETRO) 72f else 36f
                            while (isActive) {
                                withFrameNanos { frameNanos ->
                                    if (lastNanos != 0L) {
                                        val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                                        discAngleState.floatValue = (discAngleState.floatValue + dt * degPerSec) % 360f
                                    }
                                    lastNanos = frameNanos
                                }
                            }
                        }
                    }

                    val playPauseCornerRadius by animateDpAsState(
                        targetValue = if (isThisSongPlaying) 20.dp else 34.dp,
                        animationSpec = spring(stiffness = 520f, dampingRatio = 0.78f),
                        label = "playPauseSquircleMorph"
                    )

                    val artGestureModifier = Modifier.albumArtVolumeAndFlickGesture(
                        enabled = isAlbumVolumeGestureEnabled,
                        context = context,
                        manager = manager,
                        onVolumeDragStart = { startFrac ->
                            liveVolumeFraction = startFrac
                            isVolumeActivelyDragging = true
                            isVolumeHudVisible = true
                        },
                        onVolumeFractionChange = { newFrac ->
                            liveVolumeFraction = newFrac
                        },
                        onVolumeDragEnd = {
                            isVolumeActivelyDragging = false
                            volumeHudHideToken++
                        },
                        onVolumeDragCancel = {
                            isVolumeActivelyDragging = false
                            isVolumeHudVisible = false
                        },
                        onFlickUp = { showQueueSheet = true },
                        onFlickDown = { onDismiss() }
                    )

                    val pageModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = pageOffset
                            when (manager.pagerTransitionEffect) {
                                PagerTransitionEffect.SLIDE -> {
                                    alpha = 1f
                                    translationX = 0f
                                }
                                PagerTransitionEffect.CASCADE -> {
                                    val scale = (1f - (abs(offset) * 0.08f)).coerceIn(0.92f, 1f)
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = (1f - (abs(offset) * 0.35f)).coerceIn(0.65f, 1f)
                                    translationX = offset * -size.width * 0.12f
                                }
                                PagerTransitionEffect.CROSSFADE -> {
                                    alpha = (1f - abs(offset)).coerceIn(0f, 1f)
                                }
                                PagerTransitionEffect.ROTATE -> {
                                    rotationY = (offset * 18f).coerceIn(-30f, 30f)
                                    cameraDistance = 14f * density
                                    alpha = (1f - (abs(offset) * 0.3f)).coerceIn(0.7f, 1f)
                                }
                                PagerTransitionEffect.TUMBLE -> {
                                    rotationZ = (offset * -12f).coerceIn(-18f, 18f)
                                    val scale = (1f - (abs(offset) * 0.10f)).coerceIn(0.90f, 1f)
                                    scaleX = scale
                                    scaleY = scale
                                }
                                PagerTransitionEffect.PAGE -> {
                                    if (offset < 0) {
                                        translationX = -offset * size.width * 0.45f
                                        val scale = (1f + offset * 0.12f).coerceIn(0.88f, 1f)
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                }
                            }
                        }

                    Column(
                        modifier = if (activeLayout == MusicPlayerLayout.EDGE) {
                            pageModifier.padding(top = 4.dp, bottom = 12.dp)
                        } else {
                            pageModifier
                                .padding(horizontal = 24.dp)
                                .padding(top = 4.dp, bottom = 12.dp)
                        }
                    ) {
                        when (activeLayout) {
                            MusicPlayerLayout.EDGE -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(horizontal = 24.dp)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(5.dp)
                                            .clip(PlayerHandleShape3)
                                            .background(effectiveTextSecondary.copy(alpha = 0.45f))
                                            .clickable { onDismiss() }
                                    )
                                    MoreOptionsVectorIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                val artAspectRatio = remember(safePageBmp) {
                                    if (safePageBmp != null && safePageBmp.width > 0 && safePageBmp.height > 0) {
                                        (safePageBmp.width.toFloat() / safePageBmp.height.toFloat()).coerceIn(0.65f, 1.8f)
                                    } else {
                                        1f
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.15f)
                                        .padding(top = 4.dp)
                                        .clipToBounds(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    val edgeShape = if (isPageLyricsFlipped) PlayerCardShape24 else PlayerZeroCornerShape
                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = edgeShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isPageLyricsFlipped) Modifier.padding(horizontal = 24.dp) else Modifier)
                                            .aspectRatio(artAspectRatio)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = edgePlayPauseScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f },
                                                compositingOffscreen = !isPageLyricsFlipped
                                            )
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .drawWithContent {
                                                    drawContent()
                                                    drawRect(
                                                        brush = PlayerEdgeFadeMaskBrush,
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (safePageBmp != null) {
                                                Image(
                                                    bitmap = safePageBmp.asImageBitmap(),
                                                    contentDescription = "Art",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(animSurface),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("🎵", fontSize = 110.sp)
                                                }
                                            }

                                            if (isCurrentActiveTrack) {
                                                LuxuryDoubleTapSkipOverlay(
                                                    side = activeSkipSide,
                                                    accumulatedSeconds = activeSkipSeconds,
                                                    pulseKey = skipPulseKey,
                                                    accentColor = userAccent,
                                                    glowTint = glowTint
                                                )
                                            }
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 16.dp)
                                    )
                                }
                            }

                            MusicPlayerLayout.VINYL -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(5.dp)
                                            .clip(PlayerHandleShape3)
                                            .background(effectiveTextSecondary.copy(alpha = 0.45f))
                                            .clickable { onDismiss() }
                                    )
                                    MoreOptionsVectorIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.15f)
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ReactiveAlbumGlowHalo(
                                        isActiveGlow = isReactivePulseActive,
                                        glowTint = glowTint,
                                        userAccent = userAccent,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .aspectRatio(1f)
                                    )

                                    val vinylShape = if (isPageLyricsFlipped) PlayerCardShape28 else CircleShape
                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = vinylShape,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .aspectRatio(1f)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = playPauseArtScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f }
                                            )
                                            .shadow(if (isThisSongPlaying) 22.dp else 10.dp, vinylShape, spotColor = userAccent)
                                            .background(Color(0xFF12141A))
                                            .border(2.dp, Color.White.copy(alpha = 0.22f), vinylShape)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { rotationZ = discAngleState.floatValue },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Spacer(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .drawWithCache {
                                                        val r = size.minDimension / 2f
                                                        val grooveStroke = Stroke(width = 1.dp.toPx())
                                                        val grooveColor = Color.White.copy(alpha = 0.07f)
                                                        onDrawBehind {
                                                            for (step in 1..6) {
                                                                val gr = r * (0.68f + step * 0.045f)
                                                                drawCircle(color = grooveColor, radius = gr, style = grooveStroke)
                                                            }
                                                            drawCircle(brush = VinylGrooveSweepBrush, radius = r)
                                                        }
                                                    }
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize(0.66f)
                                                    .clip(CircleShape)
                                                    .background(animSurface)
                                                    .border(2.dp, Color.Black.copy(alpha = 0.55f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (safePageBmp != null) {
                                                    Image(
                                                        bitmap = safePageBmp.asImageBitmap(),
                                                        contentDescription = "Vinyl Art",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Text("🎵", fontSize = 68.sp)
                                                }
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFE2E8F0).copy(alpha = 0.90f))
                                                    .border(1.5.dp, Color.Black.copy(alpha = 0.35f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(animBgBottom)
                                                )
                                            }
                                        }

                                        if (isCurrentActiveTrack) {
                                            LuxuryDoubleTapSkipOverlay(
                                                side = activeSkipSide,
                                                accumulatedSeconds = activeSkipSeconds,
                                                pulseKey = skipPulseKey,
                                                accentColor = userAccent,
                                                glowTint = glowTint
                                            )
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 4.dp)
                                    )
                                }
                            }

                            MusicPlayerLayout.MINIMAL -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(5.dp)
                                            .clip(PlayerHandleShape3)
                                            .background(effectiveTextSecondary.copy(alpha = 0.45f))
                                            .clickable { onDismiss() }
                                    )
                                    MoreOptionsVectorIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.05f)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ReactiveAlbumGlowHalo(
                                        isActiveGlow = isReactivePulseActive,
                                        glowTint = glowTint,
                                        userAccent = userAccent,
                                        maxGlowAlpha = 0.46f,
                                        maxAccentAlpha = 0.26f,
                                        modifier = Modifier
                                            .fillMaxHeight(0.84f)
                                            .aspectRatio(1f)
                                    )

                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = PlayerCardShape24,
                                        modifier = Modifier
                                            .fillMaxHeight(0.82f)
                                            .aspectRatio(1f)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = playPauseArtScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f }
                                            )
                                            .shadow(if (isThisSongPlaying) 18.dp else 8.dp, PlayerCardShape24, spotColor = userAccent)
                                            .background(animSurface)
                                            .border(1.2.dp, Color(0x33FFFFFF), PlayerCardShape24)
                                    ) {
                                        if (safePageBmp != null) {
                                            Image(
                                                bitmap = safePageBmp.asImageBitmap(),
                                                contentDescription = "Art",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("🎵", fontSize = 86.sp)
                                        }

                                        if (isCurrentActiveTrack) {
                                            LuxuryDoubleTapSkipOverlay(
                                                side = activeSkipSide,
                                                accumulatedSeconds = activeSkipSeconds,
                                                pulseKey = skipPulseKey,
                                                accentColor = userAccent,
                                                glowTint = glowTint
                                            )
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 6.dp)
                                    )
                                }
                            }

                            MusicPlayerLayout.GLASS -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(5.dp)
                                            .clip(PlayerHandleShape3)
                                            .background(Color.White.copy(alpha = 0.55f))
                                            .clickable { onDismiss() }
                                    )
                                    MoreOptionsVectorIcon(
                                        tint = Color.White,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.08f)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = PlayerCardShape28,
                                        modifier = Modifier
                                            .fillMaxHeight(0.92f)
                                            .aspectRatio(1f)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = playPauseArtScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f }
                                            )
                                            .shadow(24.dp, PlayerCardShape28, spotColor = Color.Black)
                                            .background(Color.White.copy(alpha = 0.14f))
                                            .border(1.6.dp, PlayerGlassBorderWhite55, PlayerCardShape28)
                                    ) {
                                        if (safePageBmp != null) {
                                            Image(
                                                bitmap = safePageBmp.asImageBitmap(),
                                                contentDescription = "Glass Art",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("🎵", fontSize = 96.sp)
                                        }
                                        if (isCurrentActiveTrack) {
                                            LuxuryDoubleTapSkipOverlay(
                                                side = activeSkipSide,
                                                accumulatedSeconds = activeSkipSeconds,
                                                pulseKey = skipPulseKey,
                                                accentColor = userAccent,
                                                glowTint = glowTint
                                            )
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 6.dp)
                                    )
                                }
                            }

                            MusicPlayerLayout.FLOATING -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(PlayerCardShape12)
                                            .background(manager.getCurrentSurfaceColor())
                                            .border(1.dp, manager.getGlassBorderBrush(), PlayerCardShape12)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${pageSong.audioFormat} • ${pageSong.bitDepth}-bit",
                                            color = userAccent,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    MoreOptionsVectorIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.12f)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ReactiveAlbumGlowHalo(
                                        isActiveGlow = isReactivePulseActive,
                                        glowTint = glowTint,
                                        userAccent = userAccent,
                                        maxGlowAlpha = 0.45f,
                                        scaleMultiplier = 0.14f,
                                        baseScale = 1.04f,
                                        includeAccentStop = false,
                                        modifier = Modifier
                                            .fillMaxWidth(0.92f)
                                            .fillMaxHeight(0.92f)
                                    )

                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = PlayerCardShape30,
                                        modifier = Modifier
                                            .fillMaxHeight(0.94f)
                                            .aspectRatio(0.92f)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = playPauseArtScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f }
                                            )
                                            .shadow(if (isThisSongPlaying) 28.dp else 12.dp, PlayerCardShape30, spotColor = userAccent)
                                            .background(animSurface)
                                            .border(2.dp, floatingBorderBrush, PlayerCardShape30)
                                    ) {
                                        if (safePageBmp != null) {
                                            Image(
                                                bitmap = safePageBmp.asImageBitmap(),
                                                contentDescription = "Floating Art",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("🎵", fontSize = 100.sp)
                                        }
                                        if (isCurrentActiveTrack) {
                                            LuxuryDoubleTapSkipOverlay(
                                                side = activeSkipSide,
                                                accumulatedSeconds = activeSkipSeconds,
                                                pulseKey = skipPulseKey,
                                                accentColor = userAccent,
                                                glowTint = glowTint
                                            )
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 6.dp)
                                    )
                                }
                            }

                            MusicPlayerLayout.RETRO -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(5.dp)
                                            .clip(PlayerHandleShape3)
                                            .background(effectiveTextSecondary.copy(alpha = 0.45f))
                                            .clickable { onDismiss() }
                                    )
                                    MoreOptionsVectorIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.10f)
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = PlayerCardShape24,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(if (isPageLyricsFlipped) 1.0f else 1.42f)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = playPauseArtScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f }
                                            )
                                            .shadow(if (isThisSongPlaying) 22.dp else 10.dp, PlayerCardShape24, spotColor = userAccent)
                                            .background(if (isDark) Color(0xCC181B26) else Color(0xDD1E293B))
                                            .border(1.8.dp, PlayerGlassBorderWhite45, PlayerCardShape24)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(14.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(PlayerCardShape16)
                                                    .background(Color(0xFF0F172A)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (safePageBmp != null) {
                                                    Image(
                                                        bitmap = safePageBmp.asImageBitmap(),
                                                        contentDescription = "Cassette Label",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .graphicsLayer { alpha = 0.72f }
                                                    )
                                                }

                                                Row(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .fillMaxWidth()
                                                        .background(Color.Black.copy(alpha = 0.55f))
                                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("SIDE A • HI-FI", color = Color.White.copy(alpha = 0.85f), fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                                    Text(pageSong.audioFormat, color = userAccent, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                                                }

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth(0.84f)
                                                        .height(66.dp)
                                                        .clip(PlayerCardShape33)
                                                        .background(Color.Black.copy(alpha = 0.68f))
                                                        .border(1.2.dp, Color.White.copy(alpha = 0.28f), PlayerCardShape33)
                                                        .padding(horizontal = 14.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    RetroCassetteReel(angleProvider = { discAngleState.floatValue }, accent = userAccent, modifier = Modifier.size(48.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(14.dp)
                                                            .padding(horizontal = 10.dp)
                                                            .clip(PlayerChipShape7)
                                                            .background(Color.White.copy(alpha = 0.14f))
                                                            .border(1.dp, Color.White.copy(alpha = 0.25f), PlayerChipShape7)
                                                    )
                                                    RetroCassetteReel(angleProvider = { discAngleState.floatValue }, accent = userAccent, modifier = Modifier.size(48.dp))
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth(0.56f)
                                                        .height(14.dp)
                                                        .clip(PlayerRetroBottomLipShape)
                                                        .background(Color.Black.copy(alpha = 0.65f))
                                                        .border(1.dp, Color.White.copy(alpha = 0.22f), PlayerRetroBottomLipShape)
                                                )
                                            }

                                            if (isCurrentActiveTrack) {
                                                LuxuryDoubleTapSkipOverlay(
                                                    side = activeSkipSide,
                                                    accumulatedSeconds = activeSkipSeconds,
                                                    pulseKey = skipPulseKey,
                                                    accentColor = userAccent,
                                                    glowTint = glowTint
                                                )
                                            }
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 6.dp)
                                    )
                                }
                            }

                            else -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(topHeaderDragModifier)
                                        .padding(top = 2.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CurvedBackArrowIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                onDismiss()
                                            }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(5.dp)
                                            .clip(PlayerHandleShape3)
                                            .background(effectiveTextSecondary.copy(alpha = 0.45f))
                                            .clickable { onDismiss() }
                                    )
                                    MoreOptionsVectorIcon(
                                        tint = effectiveTextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .bounceClick {
                                                manager.triggerHapticFeedback(false)
                                                showMenuModal = true
                                            }
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1.15f)
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ReactiveAlbumGlowHalo(
                                        isActiveGlow = isReactivePulseActive,
                                        glowTint = glowTint,
                                        userAccent = userAccent,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .aspectRatio(1f)
                                    )

                                    AlbumArtImmersiveLyricsStage(
                                        song = pageSong,
                                        artBitmap = safePageBmp,
                                        manager = manager,
                                        isLyricsFlipped = isPageLyricsFlipped,
                                        onToggleLyricsFlip = { isAlbumArtLyricsFlipped = !isAlbumArtLyricsFlipped },
                                        onDoubleTapLeft = onDoubleTapLeftAction,
                                        onDoubleTapRight = onDoubleTapRightAction,
                                        clipShape = PlayerCardShape32,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .aspectRatio(1f)
                                            .then(artGestureModifier)
                                            .reactiveBeatArtScale(
                                                baseScale = playPauseArtScale,
                                                isPulseActive = isReactivePulseActive,
                                                tiltYProvider = { if (isCurrentActiveTrack) artSkipTiltY.value else 0f }
                                            )
                                            .shadow(if (isThisSongPlaying) 22.dp else 10.dp, PlayerCardShape32, spotColor = userAccent)
                                            .background(animSurface)
                                            .border(1.5.dp, Color(0x33FFFFFF), PlayerCardShape32)
                                    ) {
                                        if (safePageBmp != null) {
                                            Image(
                                                bitmap = safePageBmp.asImageBitmap(),
                                                contentDescription = "Art",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text("🎵", fontSize = 110.sp)
                                        }

                                        if (isCurrentActiveTrack) {
                                            LuxuryDoubleTapSkipOverlay(
                                                side = activeSkipSide,
                                                accumulatedSeconds = activeSkipSeconds,
                                                pulseKey = skipPulseKey,
                                                accentColor = userAccent,
                                                glowTint = glowTint
                                            )
                                        }
                                    }

                                    AlbumArtVolumeHud(
                                        visible = isVolumeHudVisible && isCurrentActiveTrack && !isPageLyricsFlipped,
                                        volumeFraction = liveVolumeFraction,
                                        accentColor = userAccent,
                                        glowTint = glowTint,
                                        manager = manager,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 10.dp)
                                    )
                                }
                            }
                        }

                        // =====================================================
                        // LOWER CONTROLS SECTION (Locked Weighted Slots -> ZERO Jitter on A-B Loop)
                        // =====================================================
                        val lowerContainerModifier = when (activeLayout) {
                            MusicPlayerLayout.EDGE -> Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 28.dp)
                            MusicPlayerLayout.GLASS -> Modifier
                                .fillMaxWidth()
                                .weight(1.06f)
                                .clip(PlayerCardShape28)
                                .background(Color.White.copy(alpha = 0.13f))
                                .border(1.2.dp, PlayerGlassBorderWhite36, PlayerCardShape28)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                            else -> Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        }

                        Column(
                            modifier = lowerContainerModifier,
                            horizontalAlignment = if (activeLayout == MusicPlayerLayout.MINIMAL) Alignment.Start else Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.weight(0.45f))

                            if (activeLayout == MusicPlayerLayout.MINIMAL) {
                                Column(
                                    horizontalAlignment = Alignment.Start,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)
                                ) {
                                    Text(
                                        text = manager.currentSectionName.uppercase(Locale.ENGLISH),
                                        color = userAccent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.2.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = pageSong.title,
                                        color = effectiveTextPrimary,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 2,
                                        lineHeight = 28.sp,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Start
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${if (pageSong.artist.isNotBlank()) pageSong.artist else "Unknown Artist"} • ${formatFileSize(pageSong.size)}",
                                            color = effectiveTextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        AnimatedVisibility(
                                            visible = abs(manager.playbackSpeed - 1.0f) > 0.01f,
                                            enter = fadeIn() + scaleIn(initialScale = 0.8f),
                                            exit = fadeOut() + scaleOut(targetScale = 0.8f)
                                        ) {
                                            Row {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(PlayerChipShape8)
                                                        .background(userAccent.copy(alpha = 0.18f))
                                                        .border(1.dp, userAccent.copy(alpha = 0.6f), PlayerChipShape8)
                                                        .pressScale()
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            showSpeedDialog = true
                                                        }
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = String.format(Locale.US, "%.2fx", manager.playbackSpeed),
                                                        color = userAccent,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = pageSong.title,
                                        color = effectiveTextPrimary,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${formatFileSize(pageSong.size)} • ${if (pageSong.artist.isNotBlank()) pageSong.artist else "Unknown Artist"}",
                                            color = effectiveTextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        AnimatedVisibility(
                                            visible = abs(manager.playbackSpeed - 1.0f) > 0.01f,
                                            enter = fadeIn() + scaleIn(initialScale = 0.8f),
                                            exit = fadeOut() + scaleOut(targetScale = 0.8f)
                                        ) {
                                            Row {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(PlayerChipShape8)
                                                        .background(userAccent.copy(alpha = 0.18f))
                                                        .border(1.dp, userAccent.copy(alpha = 0.6f), PlayerChipShape8)
                                                        .pressScale()
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            showSpeedDialog = true
                                                        }
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = String.format(Locale.US, "%.2fx", manager.playbackSpeed),
                                                        color = userAccent,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.weight(0.55f))

                            PlayerScrubberSection(
                                manager = manager,
                                pageSong = pageSong,
                                isCurrentActiveTrack = isCurrentActiveTrack,
                                accentColor = userAccent,
                                textColor = effectiveTextSecondary,
                                isDark = isDark || isGlassLayout
                            )

                            // Dedicated Zero-Shift A-B Loop Slot (GPU-only fade + scale -> title & buttons never move by 1px)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1.15f)
                                    .defaultMinSize(minHeight = 38.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isCurrentActiveTrack && (showAbLoopControls || manager.abLoopStartMs != null || manager.isAbLoopActive),
                                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                        scaleIn(
                                            initialScale = 0.92f,
                                            animationSpec = spring(dampingRatio = 1.0f, stiffness = 520f)
                                        ),
                                    exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                        scaleOut(
                                            targetScale = 0.92f,
                                            animationSpec = tween(140, easing = FastOutSlowInEasing)
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(PlayerCardShape14)
                                            .background(manager.getCurrentSurfaceColor())
                                            .border(1.dp, manager.getGlassBorderBrush(), PlayerCardShape14)
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(PlayerChipShape8)
                                                .background(if (manager.abLoopStartMs != null) userAccent.copy(alpha = 0.22f) else Color.Transparent)
                                                .border(1.dp, if (manager.abLoopStartMs != null) userAccent else effectiveTextSecondary.copy(alpha = 0.35f), PlayerChipShape8)
                                                .pressScale()
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    manager.setAbLoopPointA()
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = manager.abLoopStartMs?.let { "A ${formatTime(it)}" } ?: "Set A",
                                                color = if (manager.abLoopStartMs != null) userAccent else effectiveTextPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(PlayerChipShape8)
                                                .background(if (manager.abLoopEndMs != null) userAccent.copy(alpha = 0.22f) else Color.Transparent)
                                                .border(1.dp, if (manager.abLoopEndMs != null) userAccent else effectiveTextSecondary.copy(alpha = 0.35f), PlayerChipShape8)
                                                .pressScale()
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    manager.setAbLoopPointB()
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = manager.abLoopEndMs?.let { "B ${formatTime(it)}" } ?: "Set B",
                                                color = if (manager.abLoopEndMs != null) userAccent else effectiveTextPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(PlayerChipShape8)
                                                .background(if (manager.isAbLoopActive) userAccent else Color.Transparent)
                                                .border(1.dp, if (manager.isAbLoopActive) userAccent else effectiveTextSecondary.copy(alpha = 0.35f), PlayerChipShape8)
                                                .pressScale()
                                                .clickable {
                                                    manager.triggerHapticFeedback(false)
                                                    manager.toggleAbLoopActive()
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (manager.isAbLoopActive) "Loop ON" else "Loop OFF",
                                                color = if (manager.isAbLoopActive) Color.White else effectiveTextPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Text(
                                            text = "✕",
                                            color = Color(0xFFEF4444),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier
                                                .bounceClick {
                                                    manager.triggerHapticFeedback(false)
                                                    manager.clearAbLoop()
                                                    showAbLoopControls = false
                                                }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RepeatControlIcon(
                                    repeatMode = manager.repeatModeState,
                                    tint = effectiveMonoColor,
                                    modifier = Modifier
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            manager.toggleRepeat()
                                        }
                                        .padding(8.dp)
                                )

                                PreviousControlIcon(
                                    tint = effectiveMonoColor,
                                    modifier = Modifier
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            manager.playPrevious()
                                        }
                                        .padding(8.dp)
                                )

                                val morphedShape = RoundedCornerShape(playPauseCornerRadius)
                                val playBtnBg = if (isDark || isGlassLayout) Color.White else Color(0xFF0F172A)
                                val iconTint = if (isDark || isGlassLayout) Color(0xFF0F172A) else Color.White

                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .bounceClick(scaleDown = 0.90f) {
                                            manager.triggerHapticFeedback(true)
                                            if (pageSong.id != manager.currentSong?.id) {
                                                manager.playSong(
                                                    song = pageSong,
                                                    queue = currentQueue,
                                                    section = manager.currentSectionName,
                                                    preserveShuffleState = true,
                                                    isAlreadyShuffled = manager.isShuffleOn
                                                )
                                            } else {
                                                manager.togglePlayPause()
                                            }
                                        }
                                        .shadow(8.dp, morphedShape)
                                        .clip(morphedShape)
                                        .background(playBtnBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedContent(
                                        targetState = isThisSongPlaying,
                                        transitionSpec = {
                                            (fadeIn(tween(130)) + scaleIn(initialScale = 0.75f, animationSpec = MelovishMotion.snappySpring())) togetherWith
                                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.75f))
                                        },
                                        label = "fullPlayPauseIconMorph"
                                    ) { playing ->
                                        if (playing) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Box(modifier = Modifier.size(7.5.dp, 28.dp).clip(RoundedCornerShape(4.dp)).background(iconTint))
                                                Box(modifier = Modifier.size(7.5.dp, 28.dp).clip(RoundedCornerShape(4.dp)).background(iconTint))
                                            }
                                        } else {
                                            Spacer(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .offset(x = 2.dp)
                                                    .drawWithCache {
                                                        val path = Path().apply {
                                                            moveTo(size.width * 0.18f, size.height * 0.12f)
                                                            lineTo(size.width * 0.88f, size.height * 0.50f)
                                                            lineTo(size.width * 0.18f, size.height * 0.88f)
                                                            close()
                                                        }
                                                        onDrawBehind {
                                                            drawPath(path, color = iconTint)
                                                        }
                                                    }
                                            )
                                        }
                                    }
                                }

                                NextControlIcon(
                                    tint = effectiveMonoColor,
                                    modifier = Modifier
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            manager.playNext()
                                        }
                                        .padding(8.dp)
                                )

                                ShuffleControlIcon(
                                    isShuffleOn = manager.isShuffleOn,
                                    tint = effectiveMonoColor,
                                    modifier = Modifier
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            manager.toggleShuffle()
                                        }
                                        .padding(8.dp)
                                )
                            }

                            Spacer(modifier = Modifier.weight(0.75f))

                            // Unified 5-Button Frosted Dock: All 5 icons are matched 24dp / 2.3dp-stroke custom vectors
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(PlayerCardShape26)
                                    .background(if (isGlassLayout) Color.White.copy(alpha = 0.14f) else manager.getCurrentSurfaceColor())
                                    .border(1.2.dp, manager.getGlassBorderBrush(), PlayerCardShape26)
                                    .padding(vertical = 8.dp, horizontal = 16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            showEqualizerSheet = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    EqualizerSlidersIcon(tint = effectiveTextPrimary)
                                }

                                SleepTimerDockButton(
                                    manager = manager,
                                    userAccent = userAccent,
                                    defaultTint = effectiveTextPrimary,
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        showSleepDialog = true
                                    }
                                )

                                // O(1) reactive read from MusicManager's single favorites source of truth
                                val isTrackFavorite = manager.isSongFavorite(pageSong.id)

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            manager.triggerHapticFeedback(true)
                                            val currentTrackInList = manager.getSongById(pageSong.id) ?: pageSong
                                            manager.toggleFavorite(currentTrackInList)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    HeartIconVector(
                                        isFavorite = isTrackFavorite,
                                        defaultTint = effectiveTextPrimary,
                                        songId = pageSong.id
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            showQueueSheet = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    QueueMusicVectorIcon(tint = effectiveTextPrimary)
                                }

                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .bounceClick {
                                            manager.triggerHapticFeedback(false)
                                            showMenuModal = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    MoreOptionsVectorIcon(tint = effectiveTextPrimary)
                                }
                            }

                            Spacer(modifier = Modifier.weight(0.35f))
                        }
                    }
                }
            }
        }

        // All FullPlayerSheet modals report live drag/minimize progress to playerBlurTracker automatically
        CompositionLocalProvider(LocalModalBlurTracker provides playerBlurTracker) {
            if (showMenuModal) {
                val menuCardBg = manager.getCurrentSurfaceColor()
                val menuGlassBorder = manager.getGlassBorderBrush()
                val isBlacklisted = activeSong.id in manager.shuffleBlacklistedSongIds
                AnimatedSheetContainer(
                    manager = manager,
                    onDismiss = { showMenuModal = false }
                ) { dismissSheet ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .clip(PlayerSheetShape28)
                            .background(manager.getCurrentDialogColor())
                            .border(1.2.dp, menuGlassBorder, PlayerSheetShape28)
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
                                    .clip(PlayerHandleShape3)
                                    .background(Color(0xFF64748B).copy(alpha = 0.45f))
                            )
                            Text(
                                text = "${activeSong.title} - ${if (activeSong.artist.isNotBlank()) activeSong.artist else "Unknown"}",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = manager.getCurrentTextColor(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            MenuRow("👤", "Artist: ${if (activeSong.artist.isNotBlank()) activeSong.artist else "Unknown"}", isDark) {
                                showMenuModal = false
                                val artistName = if (activeSong.artist.isNotBlank()) activeSong.artist else "Unknown Artist"
                                onDismiss()
                                onGoToArtist(artistName)
                            }
                            MenuRow("🔁", if (showAbLoopControls || manager.abLoopStartMs != null) "Hide A-B Section Loop" else "A-B Section Loop", isDark) {
                                showMenuModal = false
                                if (showAbLoopControls || manager.abLoopStartMs != null) {
                                    manager.clearAbLoop()
                                    showAbLoopControls = false
                                } else {
                                    showAbLoopControls = true
                                }
                            }
                            MenuRow("📜", "Lyrics", isDark) { showMenuModal = false; showLyricsDialog = true }
                            MenuRow("🔗", "Share", isDark) {
                                showMenuModal = false
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/*"
                                    putExtra(Intent.EXTRA_STREAM, activeSong.uri)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Track"))
                            }
                            MenuRow("🎚️", "Equalizer", isDark) { showMenuModal = false; showEqualizerSheet = true }
                            MenuRow("🏷", "Tag Editor", isDark) { showMenuModal = false; showTagEditorDialog = true }
                            MenuRow("➕", "Add to Playlist", isDark) { showMenuModal = false; showAddToPlaylistDialog = true }
                            MenuRow("⏱️", "Playback Speed", isDark) { showMenuModal = false; showSpeedDialog = true }
                            MenuRow(
                                if (isBlacklisted) "✅" else "🚫",
                                if (isBlacklisted) "Include in Shuffle" else "Exclude from Shuffle",
                                isDark
                            ) {
                                showMenuModal = false
                                manager.toggleShuffleBlacklistSong(activeSong.id)
                            }

                            MenuRow("🗑", "Delete from Device", isDark, isDanger = true) {
                                showMenuModal = false
                                manager.deleteSongFromDevice(activeSong)
                                onDismiss()
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = dismissSheet,
                                modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                                colors = ButtonDefaults.buttonColors(containerColor = menuCardBg),
                                border = BorderStroke(1.2.dp, menuGlassBorder),
                                shape = PlayerCardShape12
                            ) {
                                Text("Cancel", color = manager.getCurrentTextColor(), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (showEqualizerSheet) EqualizerSheet(manager = manager, onDismiss = { showEqualizerSheet = false })
            if (showSpeedDialog) MagneticSpeedDialog(manager = manager, onDismiss = { showSpeedDialog = false })
            if (showSleepDialog) SleepTimerDialog(manager = manager, onDismiss = { showSleepDialog = false })

            if (showQueueSheet) {
                QueueSheet(
                    manager = manager,
                    bgTop = animBgTop,
                    bgBottom = animBgBottom,
                    surfaceColor = animSurface,
                    textColor = animTextPrimary,
                    subTextColor = animTextSecondary,
                    accent = userAccent,
                    isDark = isDark,
                    onReorderStateChange = { active ->
                        isQueueReorderingActive = active
                    },
                    onItemMoved = { _, _ -> },
                    onDismiss = { showQueueSheet = false }
                )
            }

            if (showTagEditorDialog) {
                TagEditorDialog(manager = manager, song = activeSong, onDismiss = { showTagEditorDialog = false })
            }
            if (showLyricsDialog) LyricsDialog(song = activeSong, manager = manager, onDismiss = { showLyricsDialog = false })
            if (showAddToPlaylistDialog) AddToPlaylistDialog(manager = manager, song = activeSong, onDismiss = { showAddToPlaylistDialog = false })
        }
    }
}
// --- END OF PART 1 (Append Part 2 directly below this line) ---
private fun formatRemainingQueueTime(totalMs: Long): String {
    val totalSec = (totalMs / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        hrs > 0L -> "${hrs}h ${mins}m left"
        mins > 0L -> "${mins}m ${secs}s left"
        else -> "${secs}s left"
    }
}

@Immutable
private data class QueueEntry(
    val uid: Long,
    val song: Song
)

// Leaf Subtitle (Isolates 120ms manager.currentPosition updates from QueueSheet)
@UnstableApi
@Composable
private fun QueueSubtitleText(
    manager: MusicManager,
    trackCount: Int,
    currentTrackDurationMs: Long,
    upcomingAfterCurrentMs: Long,
    hasCurrentTrack: Boolean,
    accent: Color
) {
    val currentPosSec = manager.currentPosition / 1000L
    val remainingMs = if (!hasCurrentTrack) {
        upcomingAfterCurrentMs
    } else {
        val currentLeft = (currentTrackDurationMs - (currentPosSec * 1000L)).coerceAtLeast(0L)
        currentLeft + upcomingAfterCurrentMs
    }
    Text(
        text = "$trackCount tracks • ${formatRemainingQueueTime(remainingMs)}",
        fontSize = 12.sp,
        color = accent,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

// Queue Sheet with Smooth Finger-Tracking Swipe-to-Dismiss, Proportional Scrim/Blur Brightening (Zero Flicker),
// 120Hz Floating Drag, Swipe Left/Right Actions, Multi-Queue Switcher, Last-6 Restore & Utilities
@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun QueueSheet(
    manager: MusicManager,
    bgTop: Color,
    bgBottom: Color,
    surfaceColor: Color,
    textColor: Color,
    subTextColor: Color,
    accent: Color,
    isDark: Boolean,
    onVisibilityFractionChange: (Float) -> Unit = {},
    onReorderStateChange: (Boolean) -> Unit = {},
    onItemMoved: (Song, Int) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val itemHeightPx = with(density) { 72.dp.toPx() }
    val edgeZonePx = with(density) { 84.dp.toPx() }
    val extraReachPx = with(density) { 180.dp.toPx() }
    val minScrollSpeedPxPerSec = with(density) { 150.dp.toPx() }
    val maxScrollSpeedPxPerSec = with(density) { 2100.dp.toPx() }
    val swipeThresholdPx = with(density) { 86.dp.toPx() }
    val maxSwipePx = with(density) { 132.dp.toPx() }

    val uidCounter = remember { longArrayOf(1L) }
    val tempQueue = remember { mutableStateListOf<QueueEntry>() }
    var draggingEntryUid by remember { mutableStateOf<Long?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    val latestOnReorderStateChange by rememberUpdatedState(onReorderStateChange)

    // Ensure FullPlayerSheet pager lock never gets stuck if QueueSheet disposes mid-drag
    DisposableEffect(Unit) {
        onDispose {
            latestOnReorderStateChange(false)
        }
    }

    LaunchedEffect(manager.queueVersion, manager.playbackQueue.size) {
        if (draggingEntryUid != null) return@LaunchedEffect
        val liveQueue = manager.playbackQueue.toList()
        val sameOrder = tempQueue.size == liveQueue.size &&
            tempQueue.indices.all { i -> tempQueue[i].song.id == liveQueue[i].id }
        if (!sameOrder) {
            tempQueue.clear()
            for (s in liveQueue) {
                tempQueue.add(QueueEntry(uid = uidCounter[0]++, song = s))
            }
        } else {
            for (i in liveQueue.indices) {
                if (tempQueue[i].song != liveQueue[i]) {
                    tempQueue[i] = tempQueue[i].copy(song = liveQueue[i])
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
            val curIdx = manager.playbackQueue.indexOfFirst { it.id == manager.currentSong?.id }
            if (curIdx != -1) {
                listState.scrollToItem((curIdx - 1).coerceAtLeast(0))
            }
        }
    }

    var isSearchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showQueueMenu by remember { mutableStateOf(false) }
    var showSavePlaylistModal by remember { mutableStateOf(false) }
    var showQuickQueuesModal by remember { mutableStateOf(false) }
    var savePlaylistName by remember { mutableStateOf("") }
    var undoRemovedItem by remember { mutableStateOf<Pair<Int, Song>?>(null) }
    var statusBannerText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(undoRemovedItem) {
        if (undoRemovedItem != null) {
            delay(4200L)
            undoRemovedItem = null
        }
    }

    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(2400L)
            statusBannerText = null
        }
    }

    val isSearching = isSearchVisible && searchQuery.isNotBlank()
    val displayedQueue: List<QueueEntry> by remember(isSearchVisible, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim()
            if (!isSearchVisible || q.isEmpty()) tempQueue.toList()
            else tempQueue.filter {
                it.song.title.contains(q, ignoreCase = true) ||
                    it.song.artist.contains(q, ignoreCase = true)
            }
        }
    }

    val currentSongId = manager.currentSong?.id
    val currentSongIndex by remember(currentSongId) {
        derivedStateOf { tempQueue.indexOfFirst { it.song.id == currentSongId } }
    }

    val upcomingAfterCurrentMs by remember(currentSongIndex) {
        derivedStateOf {
            if (tempQueue.isEmpty()) {
                0L
            } else if (currentSongIndex == -1) {
                tempQueue.sumOf { it.song.duration.coerceAtLeast(0L) }
            } else {
                var sum = 0L
                for (i in (currentSongIndex + 1) until tempQueue.size) {
                    sum += tempQueue[i].song.duration.coerceAtLeast(0L)
                }
                sum
            }
        }
    }
    val currentTrackDurationMs = if (currentSongIndex in tempQueue.indices) {
        tempQueue[currentSongIndex].song.duration.coerceAtLeast(0L)
    } else {
        0L
    }

    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var fingerYInList by remember { mutableFloatStateOf(0f) }
    var grabOffsetY by remember { mutableFloatStateOf(itemHeightPx / 2f) }

    val jumpToCurrentDirection by remember(listState, currentSongIndex, draggingEntryUid, isSearching) {
        derivedStateOf {
            if (currentSongIndex == -1 || draggingEntryUid != null || isSearching) return@derivedStateOf 0
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf 0
            when {
                currentSongIndex < visible.first().index -> -1
                currentSongIndex > visible.last().index -> 1
                else -> 0
            }
        }
    }

    // Unified 120Hz Enter, Drag-Brightening & Zero-Flicker Glide-Out Controller
    val blurTracker = LocalModalBlurTracker.current
    val blurToken = remember(blurTracker) { blurTracker?.allocateId() ?: -1 }
    val innerBlurTracker = remember { ModalBlurTracker() }

    val enterProgress = remember { Animatable(0f) }
    val sheetDragOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(1f) }
    var canDismissFromListTop by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnVisibilityChange by rememberUpdatedState(onVisibilityFractionChange)
    val targetScrimAlpha = if (isDark) 0.50f else 0.32f
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }

    DisposableEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) {
            blurTracker.update(blurToken, 0f)
        }
        onDispose {
            if (blurTracker != null && blurToken != -1) {
                blurTracker.remove(blurToken)
            }
        }
    }

    LaunchedEffect(Unit) {
        enterProgress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 580f))
    }

    // Stream live visibility fraction (0f..1f) to FullPlayerSheet's ModalBlurTracker so blur clears 1:1 with finger drag
    LaunchedEffect(blurTracker, blurToken) {
        snapshotFlow {
            val h = sheetHeightPx.coerceAtLeast(1f)
            val dragFade = (1f - (sheetDragOffsetY.value / h).coerceIn(0f, 1f)).coerceIn(0f, 1f)
            enterProgress.value.coerceIn(0f, 1f) * dragFade
        }.collect { frac ->
            latestOnVisibilityChange(frac)
            if (blurTracker != null && blurToken != -1) {
                blurTracker.update(blurToken, frac)
            }
        }
    }

    val requestDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                enterProgress.animateTo(0f, tween(durationMillis = 165, easing = FastOutSlowInEasing))
                latestOnVisibilityChange(0f)
                if (blurTracker != null && blurToken != -1) {
                    blurTracker.update(blurToken, 0f)
                }
                latestOnDismiss()
            }
        }
    }

    val dismissWithGlide: (Float) -> Unit = { velocityY ->
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                val targetY = sheetHeightPx.coerceAtLeast(with(density) { 420.dp.toPx() })
                val remainingPx = (targetY - sheetDragOffsetY.value).coerceAtLeast(0f)
                val speedFactor = (velocityY / 2800f).coerceIn(0f, 0.55f)
                val durationMs = ((195f * (1f - speedFactor)) * (remainingPx / targetY).coerceIn(0.30f, 1f))
                    .roundToInt()
                    .coerceIn(85, 195)
                sheetDragOffsetY.animateTo(
                    targetValue = targetY,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
                )
                latestOnVisibilityChange(0f)
                if (blurTracker != null && blurToken != -1) {
                    blurTracker.update(blurToken, 0f)
                }
                latestOnDismiss()
            }
        }
    }

    val settleOrDismiss: (Float) -> Unit = { velocityY ->
        val h = sheetHeightPx.coerceAtLeast(with(density) { 300.dp.toPx() })
        val dismissThresholdPx = (h * 0.24f).coerceIn(
            with(density) { 80.dp.toPx() },
            with(density) { 200.dp.toPx() }
        )
        val shouldClose = (velocityY > 1150f && sheetDragOffsetY.value > with(density) { 24.dp.toPx() }) ||
            sheetDragOffsetY.value > dismissThresholdPx
        if (shouldClose) {
            manager.triggerHapticFeedback(false)
            dismissWithGlide(velocityY)
        } else {
            scope.launch {
                sheetDragOffsetY.animateTo(0f, spring(stiffness = 620f, dampingRatio = 0.85f))
            }
        }
    }

    BackHandler(enabled = !isDismissing && !showSavePlaylistModal && !showQuickQueuesModal) {
        requestDismiss()
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(
                listState.isScrollInProgress,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }.collect { (scrolling, firstIdx, firstOff) ->
            if (firstIdx > 0 || firstOff > 0) canDismissFromListTop = false
            else if (!scrolling) canDismissFromListTop = true
        }
    }

    LaunchedEffect(draggingEntryUid) {
        latestOnReorderStateChange(draggingEntryUid != null)
        if (draggingEntryUid != null) {
            var currentVelocity = 0f
            var lastFrameTimeNanos = 0L
            val totalRampPx = (edgeZonePx + extraReachPx).coerceAtLeast(1f)

            while (isActive && draggingEntryUid != null) {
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
                            val t = ((edgeZonePx - y).coerceAtLeast(0f) / totalRampPx).coerceIn(0f, 1f)
                            -(minScrollSpeedPxPerSec + (maxScrollSpeedPxPerSec - minScrollSpeedPxPerSec) * t.pow(1.75f))
                        }
                        y > bottomEdgeStart && listState.canScrollForward -> {
                            val t = ((y - bottomEdgeStart).coerceAtLeast(0f) / totalRampPx).coerceIn(0f, 1f)
                            +(minScrollSpeedPxPerSec + (maxScrollSpeedPxPerSec - minScrollSpeedPxPerSec) * t.pow(1.75f))
                        }
                        else -> 0f
                    }
                    val responsiveness = if (targetVelocity == 0f) 18f else 12f
                    val alpha = 1f - exp(-responsiveness * dt)
                    currentVelocity += (targetVelocity - currentVelocity) * alpha
                    if (targetVelocity == 0f && abs(currentVelocity) < 8f) currentVelocity = 0f
                    if (abs(currentVelocity) > 0.5f) listState.dispatchRawDelta(currentVelocity * dt)
                }

                val activeUid = draggingEntryUid ?: break
                val visibleItems = listState.layoutInfo.visibleItemsInfo
                val fromIndex = tempQueue.indexOfFirst { it.uid == activeUid }
                if (fromIndex != -1 && visibleItems.isNotEmpty()) {
                    val clampedY = fingerYInList.coerceIn(0f, containerHeightPx.coerceAtLeast(1f))
                    val hovered = visibleItems.minByOrNull { item -> abs(clampedY - (item.offset + (item.size / 2f))) }
                    if (hovered != null && hovered.index != fromIndex) {
                        val toIndex = hovered.index.coerceIn(0, tempQueue.size - 1)
                        val shouldSwap = if (toIndex < fromIndex) {
                            clampedY < hovered.offset + (hovered.size * 0.65f)
                        } else {
                            clampedY > hovered.offset + (hovered.size * 0.35f)
                        }
                        if (shouldSwap) {
                            val firstIdx = listState.firstVisibleItemIndex
                            val firstOff = listState.firstVisibleItemScrollOffset
                            manager.triggerHapticFeedback(false)
                            val movedEntry = tempQueue.removeAt(fromIndex)
                            tempQueue.add(toIndex, movedEntry)
                            if (fromIndex == firstIdx || toIndex == firstIdx) {
                                listState.scrollToItem(firstIdx, firstOff)
                            }
                        }
                    }
                }
            }
        }
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isDismissing || draggingEntryUid != null || showSavePlaylistModal || showQuickQueuesModal) return Offset.Zero
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (available.y > 0f && atTop && canDismissFromListTop && source == NestedScrollSource.UserInput) {
                    scope.launch { sheetDragOffsetY.snapTo((sheetDragOffsetY.value + available.y).coerceAtLeast(0f)) }
                    return Offset(0f, available.y)
                }
                if (available.y < 0f && sheetDragOffsetY.value > 0f) {
                    val nextOffset = (sheetDragOffsetY.value + available.y).coerceAtLeast(0f)
                    val consumedY = nextOffset - sheetDragOffsetY.value
                    scope.launch { sheetDragOffsetY.snapTo(nextOffset) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!isDismissing && sheetDragOffsetY.value > 0f) {
                    settleOrDismiss(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!isDismissing && sheetDragOffsetY.value > 0f) {
                    settleOrDismiss(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f)
    ) {
        ModalBlurHostBox(
            tracker = innerBlurTracker,
            hasFallbackModal = showQuickQueuesModal || showSavePlaylistModal,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val h = sheetHeightPx.coerceAtLeast(1f)
                        val dragFade = (1f - (sheetDragOffsetY.value / h).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                        val effectiveAlpha = targetScrimAlpha * enterProgress.value.coerceIn(0f, 1f) * dragFade
                        drawRect(Color.Black.copy(alpha = effectiveAlpha))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (draggingEntryUid == null && !showSavePlaylistModal && !showQuickQueuesModal) requestDismiss()
                    },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                        .onSizeChanged { sheetHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                        .graphicsLayer {
                            val p = enterProgress.value
                            val inv = 1f - p
                            val enterTranslate = inv * size.height.coerceAtLeast(360f)
                            translationY = enterTranslate + sheetDragOffsetY.value
                            alpha = p.coerceIn(0f, 1f)
                        }
                        .imePadding()
                        .navigationBarsPadding()
                        .clip(PlayerSheetShape28)
                        .background(manager.getCurrentDialogColor())
                        .border(1.2.dp, manager.getGlassBorderBrush(), PlayerSheetShape28)
                        .nestedScroll(nestedScrollConnection)
                        .clickable(enabled = false) {}
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        QueueSheetHeader(
                            manager = manager,
                            accent = accent,
                            accentBorderBrush = accentBorderBrush,
                            isDark = isDark,
                            trackCount = tempQueue.size,
                            currentTrackDurationMs = currentTrackDurationMs,
                            upcomingAfterCurrentMs = upcomingAfterCurrentMs,
                            hasCurrentTrack = currentSongIndex != -1,
                            isSearchVisible = isSearchVisible,
                            showQueueMenu = showQueueMenu,
                            onToggleSearch = {
                                manager.triggerHapticFeedback(false)
                                isSearchVisible = !isSearchVisible
                                if (!isSearchVisible) searchQuery = ""
                            },
                            onShowMenuChange = { showQueueMenu = it },
                            onOpenQuickQueues = {
                                manager.triggerHapticFeedback(false)
                                showQuickQueuesModal = true
                            },
                            onShuffleUpcoming = {
                                manager.triggerHapticFeedback(true)
                                val count = manager.shuffleUpcomingQueue()
                                statusBannerText = if (count > 0) "Shuffled $count upcoming tracks" else "Nothing upcoming to shuffle"
                            },
                            onOpenSavePlaylist = {
                                manager.triggerHapticFeedback(false)
                                savePlaylistName = "Queue (${tempQueue.size})"
                                showSavePlaylistModal = true
                            },
                            onRemoveDuplicates = {
                                manager.triggerHapticFeedback(false)
                                val removed = manager.removeDuplicateQueueItems()
                                statusBannerText = if (removed > 0) "Removed $removed duplicate track(s)" else "No duplicates found"
                            },
                            onClearUpcoming = {
                                manager.triggerHapticFeedback(true)
                                val cleared = manager.clearUpcomingQueue()
                                statusBannerText = if (cleared > 0) "Cleared $cleared upcoming track(s)" else "No upcoming tracks to clear"
                            },
                            onHeaderDragDelta = { dragAmount ->
                                if (!isDismissing && draggingEntryUid == null) {
                                    scope.launch { sheetDragOffsetY.snapTo((sheetDragOffsetY.value + dragAmount).coerceAtLeast(0f)) }
                                }
                            },
                            onHeaderDragEnd = { lastDelta ->
                                if (!isDismissing) {
                                    if (lastDelta > 16f || sheetDragOffsetY.value > sheetHeightPx * 0.22f) {
                                        manager.triggerHapticFeedback(false)
                                        dismissWithGlide(lastDelta * 90f)
                                    } else {
                                        scope.launch {
                                            sheetDragOffsetY.animateTo(0f, spring(stiffness = 620f, dampingRatio = 0.85f))
                                        }
                                    }
                                }
                            },
                            onHeaderDragCancel = {
                                if (!isDismissing) {
                                    scope.launch {
                                        sheetDragOffsetY.animateTo(0f, spring(stiffness = 620f, dampingRatio = 0.85f))
                                    }
                                }
                            },
                            onDismiss = requestDismiss
                        )

                        // Multi-Queue Switcher Strip (Independent Queues + Lock + Last-6 Restore)
                        MultiQueueSwitcherBar(
                            manager = manager,
                            accent = accent,
                            onOpenQuickQueues = { showQuickQueuesModal = true }
                        )

                        AnimatedVisibility(
                            visible = isSearchVisible,
                            enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(tween(140)),
                            exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut(tween(110))
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Filter queue tracks...", color = Color(0xFF64748B), fontSize = 13.sp) },
                                singleLine = true,
                                shape = PlayerCardShape14,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = manager.getCurrentTextColor(),
                                    unfocusedTextColor = manager.getCurrentTextColor(),
                                    focusedContainerColor = manager.getCurrentSurfaceColor(),
                                    unfocusedContainerColor = manager.getCurrentSurfaceColor(),
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = manager.getCurrentBorderColor(),
                                    cursorColor = accent
                                ),
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        Text(
                                            text = "✕",
                                            color = Color(0xFF64748B),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clickable { searchQuery = "" }
                                                .padding(8.dp)
                                        )
                                    }
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .onSizeChanged { containerHeightPx = it.height.toFloat() }
                                .pointerInput(isSearching) {
                                    if (isSearching) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset ->
                                            val handleZoneWidthPx = 72.dp.toPx()
                                            if (startOffset.x < size.width - handleZoneWidthPx) return@detectDragGesturesAfterLongPress
                                            val touchedItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                                startOffset.y >= item.offset && startOffset.y <= (item.offset + item.size)
                                            }
                                            if (touchedItem != null && touchedItem.index in tempQueue.indices) {
                                                manager.triggerHapticFeedback(true)
                                                val entry = tempQueue[touchedItem.index]
                                                fingerYInList = startOffset.y
                                                grabOffsetY = (startOffset.y - touchedItem.offset).coerceIn(0f, touchedItem.size.toFloat())
                                                dragStartIndex = touchedItem.index
                                                draggingEntryUid = entry.uid
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (draggingEntryUid != null) {
                                                change.consume()
                                                fingerYInList += dragAmount.y
                                            }
                                        },
                                        onDragEnd = {
                                            val draggedUid = draggingEntryUid
                                            val startIdx = dragStartIndex
                                            draggingEntryUid = null
                                            dragStartIndex = -1
                                            if (draggedUid != null) {
                                                manager.triggerHapticFeedback(true)
                                                val finalIndex = tempQueue.indexOfFirst { it.uid == draggedUid }
                                                if (finalIndex != -1 && startIdx in manager.playbackQueue.indices && finalIndex != startIdx) {
                                                    val moved = tempQueue[finalIndex].song
                                                    manager.moveQueueItem(startIdx, finalIndex)
                                                    onItemMoved(moved, finalIndex)
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            val draggedUid = draggingEntryUid
                                            val startIdx = dragStartIndex
                                            draggingEntryUid = null
                                            dragStartIndex = -1
                                            if (draggedUid != null) {
                                                val finalIndex = tempQueue.indexOfFirst { it.uid == draggedUid }
                                                if (finalIndex != -1 && startIdx in manager.playbackQueue.indices && finalIndex != startIdx) {
                                                    val moved = tempQueue[finalIndex].song
                                                    manager.moveQueueItem(startIdx, finalIndex)
                                                    onItemMoved(moved, finalIndex)
                                                }
                                            }
                                        }
                                    )
                                }
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = 64.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = displayedQueue,
                                    key = { entry -> entry.uid },
                                    contentType = { "queue_item_row" }
                                ) { entry ->
                                    val song = entry.song
                                    QueueTrackRow(
                                        song = song,
                                        manager = manager,
                                        accent = accent,
                                        accentBorderBrush = accentBorderBrush,
                                        isCur = song.id == manager.currentSong?.id,
                                        isBeingDragged = draggingEntryUid == entry.uid,
                                        isAnyDragging = draggingEntryUid != null,
                                        isSearching = isSearching,
                                        swipeThresholdPx = swipeThresholdPx,
                                        maxSwipePx = maxSwipePx,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItemPlacement(spring(stiffness = 650f, dampingRatio = 0.90f)),
                                        onSwipeRemove = {
                                            val queueIdx = tempQueue.indexOfFirst { it.uid == entry.uid }
                                            if (queueIdx != -1) {
                                                manager.triggerHapticFeedback(true)
                                                val removed = manager.removeQueueItem(queueIdx)
                                                if (removed != null) {
                                                    if (queueIdx in tempQueue.indices && tempQueue[queueIdx].uid == entry.uid) {
                                                        tempQueue.removeAt(queueIdx)
                                                    }
                                                    undoRemovedItem = queueIdx to removed
                                                }
                                            }
                                        },
                                        onSwipePlayNext = {
                                            val fromIdx = tempQueue.indexOfFirst { it.uid == entry.uid }
                                            val curIdxNow = tempQueue.indexOfFirst { it.song.id == manager.currentSong?.id }
                                            if (fromIdx != -1 && curIdxNow != -1 && fromIdx != curIdxNow) {
                                                val targetIdx = if (fromIdx < curIdxNow) curIdxNow else (curIdxNow + 1).coerceAtMost(tempQueue.lastIndex)
                                                if (fromIdx != targetIdx) {
                                                    manager.triggerHapticFeedback(true)
                                                    val moved = tempQueue.removeAt(fromIdx)
                                                    tempQueue.add(targetIdx, moved)
                                                    manager.moveQueueItem(fromIdx, targetIdx)
                                                    statusBannerText = "Playing next: ${song.title}"
                                                } else {
                                                    statusBannerText = "Already playing next"
                                                }
                                            }
                                        },
                                        onClickTrack = {
                                            manager.triggerHapticFeedback(false)
                                            manager.playSong(
                                                song = song,
                                                queue = manager.playbackQueue.toList(),
                                                section = manager.currentSectionName,
                                                preserveShuffleState = true,
                                                isAlreadyShuffled = manager.isShuffleOn
                                            )
                                            if (isSearching) {
                                                isSearchVisible = false
                                                searchQuery = ""
                                            }
                                        }
                                    )
                                }
                            }

                            val activeDragUid = draggingEntryUid
                            if (activeDragUid != null) {
                                val draggedSong = tempQueue.find { it.uid == activeDragUid }?.song
                                if (draggedSong != null) {
                                    val floatingTop = (fingerYInList - grabOffsetY).coerceIn(
                                        -16f,
                                        (containerHeightPx - itemHeightPx + 16f).coerceAtLeast(0f)
                                    )
                                    QueueFloatingDragCard(
                                        song = draggedSong,
                                        manager = manager,
                                        accent = accent,
                                        floatingTopPx = floatingTop
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .zIndex(60f),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                QueueBottomPills(
                                    manager = manager,
                                    accent = accent,
                                    isDark = isDark,
                                    jumpToCurrentDirection = jumpToCurrentDirection,
                                    undoRemovedItem = undoRemovedItem,
                                    statusBannerText = statusBannerText,
                                    onJumpToCurrent = {
                                        manager.triggerHapticFeedback(false)
                                        if (currentSongIndex in tempQueue.indices) {
                                            scope.launch { listState.animateScrollToItem((currentSongIndex - 1).coerceAtLeast(0)) }
                                        }
                                    },
                                    onUndoRemove = { pair ->
                                        manager.triggerHapticFeedback(true)
                                        manager.insertQueueItem(pair.first, pair.second)
                                        undoRemovedItem = null
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Button(
                            onClick = requestDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .pressScale(),
                            colors = ButtonDefaults.buttonColors(containerColor = manager.getCurrentSurfaceColor()),
                            border = BorderStroke(1.2.dp, manager.getGlassBorderBrush()),
                            shape = PlayerCardShape14
                        ) {
                            Text(
                                text = "Close",
                                color = manager.getCurrentTextColor(),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Inner modals report live blur progress to innerBlurTracker so QueueSheet unblurs 1:1 as they drag down
        CompositionLocalProvider(LocalModalBlurTracker provides innerBlurTracker) {
            if (showSavePlaylistModal) {
                QueueSavePlaylistModal(
                    manager = manager,
                    accent = accent,
                    playlistName = savePlaylistName,
                    onNameChange = { savePlaylistName = it },
                    onDismiss = { showSavePlaylistModal = false },
                    onConfirmSave = {
                        val cleanName = savePlaylistName.trim()
                        if (cleanName.isNotEmpty() && tempQueue.isNotEmpty()) {
                            manager.triggerHapticFeedback(true)
                            manager.createPlaylistAndAddSongs(cleanName, tempQueue.map { it.song.id })
                            showSavePlaylistModal = false
                            statusBannerText = "Saved \"$cleanName\" (${tempQueue.size} tracks)"
                        }
                    }
                )
            }

            if (showQuickQueuesModal) {
                QuickQueuesGlobalSheet(
                    manager = manager,
                    isPlayerSurfaceVisible = true,
                    onRestoreMiniPlayer = {},
                    onOpenFullPlayer = { requestDismiss() },
                    onDismiss = { showQuickQueuesModal = false }
                )
            }
        }
    }
}

@UnstableApi
@Composable
private fun QueueSheetHeader(
    manager: MusicManager,
    accent: Color,
    accentBorderBrush: Brush,
    isDark: Boolean,
    trackCount: Int,
    currentTrackDurationMs: Long,
    upcomingAfterCurrentMs: Long,
    hasCurrentTrack: Boolean,
    isSearchVisible: Boolean,
    showQueueMenu: Boolean,
    onToggleSearch: () -> Unit,
    onShowMenuChange: (Boolean) -> Unit,
    onOpenQuickQueues: () -> Unit,
    onShuffleUpcoming: () -> Unit,
    onOpenSavePlaylist: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onClearUpcoming: () -> Unit,
    onHeaderDragDelta: (Float) -> Unit,
    onHeaderDragEnd: (Float) -> Unit,
    onHeaderDragCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var lastDragDelta = 0f
                detectVerticalDragGestures(
                    onDragStart = { lastDragDelta = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        lastDragDelta = dragAmount
                        onHeaderDragDelta(dragAmount)
                    },
                    onDragEnd = { onHeaderDragEnd(lastDragDelta) },
                    onDragCancel = { onHeaderDragCancel() }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 10.dp)
                .width(44.dp)
                .height(5.dp)
                .clip(PlayerHandleShape3)
                .background(Color(0xFF64748B).copy(alpha = 0.45f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                GlassBackButton(isDark = isDark, onClick = onDismiss)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playing Queue",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = manager.getCurrentTextColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    QueueSubtitleText(
                        manager = manager,
                        trackCount = trackCount,
                        currentTrackDurationMs = currentTrackDurationMs,
                        upcomingAfterCurrentMs = upcomingAfterCurrentMs,
                        hasCurrentTrack = hasCurrentTrack,
                        accent = accent
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .bounceClick { onToggleSearch() }
                        .clip(CircleShape)
                        .background(if (isSearchVisible) accent.copy(alpha = 0.20f) else manager.getCurrentSurfaceColor())
                        .border(
                            1.2.dp,
                            if (isSearchVisible) accentBorderBrush else manager.getGlassBorderBrush(),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔍", fontSize = 15.sp)
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .bounceClick {
                                manager.triggerHapticFeedback(false)
                                onShowMenuChange(true)
                            }
                            .clip(CircleShape)
                            .background(manager.getCurrentSurfaceColor())
                            .border(1.2.dp, manager.getGlassBorderBrush(), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⋮", color = manager.getCurrentTextColor(), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    GlassmorphicDropdownMenu(
                        expanded = showQueueMenu,
                        onDismissRequest = { onShowMenuChange(false) },
                        manager = manager
                    ) {
                        GlassDropdownMenuItem(
                            text = "📚 Queues & Last 6 History",
                            isSelected = false,
                            manager = manager,
                            onClick = {
                                onShowMenuChange(false)
                                onOpenQuickQueues()
                            }
                        )
                        GlassDropdownMenuItem(
                            text = "🔀 Shuffle Upcoming",
                            isSelected = false,
                            manager = manager,
                            onClick = {
                                onShowMenuChange(false)
                                onShuffleUpcoming()
                            }
                        )
                        GlassDropdownMenuItem(
                            text = "💾 Save Queue as Playlist",
                            isSelected = false,
                            manager = manager,
                            onClick = {
                                onShowMenuChange(false)
                                onOpenSavePlaylist()
                            }
                        )
                        GlassDropdownMenuItem(
                            text = "✨ Remove Duplicates",
                            isSelected = false,
                            manager = manager,
                            onClick = {
                                onShowMenuChange(false)
                                onRemoveDuplicates()
                            }
                        )
                        GlassDropdownMenuItem(
                            text = "🧹 Clear Upcoming",
                            isSelected = false,
                            manager = manager,
                            onClick = {
                                onShowMenuChange(false)
                                onClearUpcoming()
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
private fun QueueTrackRow(
    song: Song,
    manager: MusicManager,
    accent: Color,
    accentBorderBrush: Brush,
    isCur: Boolean,
    isBeingDragged: Boolean,
    isAnyDragging: Boolean,
    isSearching: Boolean,
    swipeThresholdPx: Float,
    maxSwipePx: Float,
    modifier: Modifier = Modifier,
    onSwipeRemove: () -> Unit,
    onSwipePlayNext: () -> Unit,
    onClickTrack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val swipeOffsetX = remember(song.id) { Animatable(0f) }
    var albumArtBitmap by remember(song.id) { mutableStateOf(manager.getCachedAlbumArt(song.id)) }
    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }
    val rowBg = when {
        isBeingDragged -> accent.copy(alpha = 0.12f)
        isCur -> accent.copy(alpha = 0.20f)
        else -> manager.getCurrentSurfaceColor()
    }

    Box(modifier = modifier.clip(PlayerCardShape18)) {
        if (abs(swipeOffsetX.value) > 4f) {
            val isRightSwipe = swipeOffsetX.value > 0f
            val armed = abs(swipeOffsetX.value) >= swipeThresholdPx
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        if (isRightSwipe) accent.copy(alpha = if (armed) 0.88f else 0.45f)
                        else Color(0xFFEF4444).copy(alpha = if (armed) 0.90f else 0.48f)
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isRightSwipe) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    text = if (isRightSwipe) "▶≡ Play Next" else "🗑 Remove",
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
                .pointerInput(song.id, isCur, isAnyDragging) {
                    if (isCur || isAnyDragging) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    val handleGuardPx = 68.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (down.position.x > size.width - handleGuardPx) return@awaitEachGesture

                        var totalDx = 0f
                        var totalDy = 0f
                        var isSwipingH = false
                        var triggeredThresholdHaptic = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (isSwipingH) {
                                    val finalX = swipeOffsetX.value
                                    if (finalX <= -swipeThresholdPx) {
                                        onSwipeRemove()
                                        scope.launch { swipeOffsetX.snapTo(0f) }
                                    } else if (finalX >= swipeThresholdPx) {
                                        onSwipePlayNext()
                                        scope.launch { swipeOffsetX.animateTo(0f, spring(stiffness = 650f, dampingRatio = 0.85f)) }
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
                                if (!triggeredThresholdHaptic && abs(nextX) >= swipeThresholdPx) {
                                    triggeredThresholdHaptic = true
                                    manager.triggerHapticFeedback(false)
                                } else if (triggeredThresholdHaptic && abs(nextX) < swipeThresholdPx * 0.8f) {
                                    triggeredThresholdHaptic = false
                                }
                                scope.launch { swipeOffsetX.snapTo(nextX) }
                            }
                        }
                    }
                }
                .clip(PlayerCardShape18)
                .background(rowBg)
                .border(
                    width = if (isBeingDragged || isCur) 1.5.dp else 1.2.dp,
                    brush = if (isBeingDragged || isCur) accentBorderBrush else manager.getGlassBorderBrush(),
                    shape = PlayerCardShape18
                )
                .clickable {
                    if (!isAnyDragging) onClickTrack()
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(PlayerCardShape10)
                    .background(Color(0xFF1E293B))
                    .border(
                        width = if (isCur) 1.5.dp else 0.8.dp,
                        color = if (isCur) accent else Color.White.copy(alpha = 0.20f),
                        shape = PlayerCardShape10
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (safeBmp != null) {
                    Image(
                        bitmap = safeBmp.asImageBitmap(),
                        contentDescription = "Cover",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text("🎵", fontSize = 18.sp)
                }

                if (isCur) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (manager.isPlaying) {
                            LiveAudioWaveEqualizer(isAnimating = true, accentColor = Color.White)
                        } else {
                            Text("▶", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isCur) accent else manager.getCurrentTextColor(),
                    fontSize = 14.5.sp,
                    fontWeight = if (isCur) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${formatFileSize(song.size)} • ${if (song.artist.isNotBlank()) song.artist else "Unknown Artist"}",
                    color = Color(0xFF64748B),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (!isSearching) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ReorderDragHandle(
                        tint = if (isCur) accent else Color(0xFF64748B),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun QueueFloatingDragCard(
    song: Song,
    manager: MusicManager,
    accent: Color,
    floatingTopPx: Float
) {
    val draggedBmp = manager.getCachedAlbumArt(song.id)?.takeIf { !it.isRecycled }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, floatingTopPx.roundToInt()) }
            .zIndex(100f)
            .graphicsLayer {
                scaleX = 1.04f
                scaleY = 1.04f
            }
            .shadow(24.dp, PlayerCardShape18, spotColor = accent)
            .clip(PlayerCardShape18)
            .background(accent.copy(alpha = 0.28f))
            .background(manager.getCurrentDialogColor())
            .border(1.5.dp, accent, PlayerCardShape18)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(PlayerCardShape10)
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (draggedBmp != null) {
                Image(
                    bitmap = draggedBmp.asImageBitmap(),
                    contentDescription = "Cover",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("🎵", fontSize = 18.sp)
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = accent,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${formatFileSize(song.size)} • ${if (song.artist.isNotBlank()) song.artist else "Unknown Artist"}",
                color = Color(0xFF64748B),
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            ReorderDragHandle(
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@UnstableApi
@Composable
private fun QueueBottomPills(
    manager: MusicManager,
    accent: Color,
    isDark: Boolean,
    jumpToCurrentDirection: Int,
    undoRemovedItem: Pair<Int, Song>?,
    statusBannerText: String?,
    onJumpToCurrent: () -> Unit,
    onUndoRemove: (Pair<Int, Song>) -> Unit
) {
    AnimatedVisibility(
        visible = jumpToCurrentDirection != 0 && undoRemovedItem == null && statusBannerText == null,
        enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it / 2 }) + scaleIn(initialScale = 0.88f),
        exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it / 2 })
    ) {
        Row(
            modifier = Modifier
                .shadow(12.dp, PlayerCardShape22, spotColor = accent.copy(alpha = 0.45f))
                .clip(PlayerCardShape22)
                .background(accent)
                .border(1.dp, Color.White.copy(alpha = 0.35f), PlayerCardShape22)
                .pressScale()
                .clickable { onJumpToCurrent() }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (jumpToCurrentDirection < 0) "↑ Now Playing" else "↓ Now Playing",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }

    AnimatedVisibility(
        visible = undoRemovedItem != null,
        enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it })
    ) {
        if (undoRemovedItem != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, PlayerCardShape16)
                    .clip(PlayerCardShape16)
                    .background(if (isDark) Color(0xEE0F172A) else Color(0xEE1E293B))
                    .border(1.2.dp, manager.getGlassBorderBrush(), PlayerCardShape16)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Removed \"${undoRemovedItem.second.title}\"",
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
                        .bounceClick { onUndoRemove(undoRemovedItem) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }

    AnimatedVisibility(
        visible = statusBannerText != null && undoRemovedItem == null,
        enter = fadeIn(tween(140)) + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it })
    ) {
        Box(
            modifier = Modifier
                .shadow(12.dp, PlayerCardShape16)
                .clip(PlayerCardShape16)
                .background(if (isDark) Color(0xEE0F172A) else Color(0xEE1E293B))
                .border(1.2.dp, accent.copy(alpha = 0.6f), PlayerCardShape16)
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(
                text = statusBannerText ?: "",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@UnstableApi
@Composable
private fun QueueSavePlaylistModal(
    manager: MusicManager,
    accent: Color,
    playlistName: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmSave: () -> Unit
) {
    AnimatedCenterDialog(manager = manager, onDismiss = onDismiss) { dismissDialog ->
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(PlayerCardShape22)
                .background(manager.getCurrentDialogColor())
                .border(1.4.dp, manager.getGlassBorderBrush(), PlayerCardShape22)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Save Queue as Playlist",
                color = manager.getCurrentTextColor(),
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
            OutlinedTextField(
                value = playlistName,
                onValueChange = onNameChange,
                placeholder = { Text("Playlist Name", color = Color(0xFF64748B)) },
                singleLine = true,
                shape = PlayerCardShape12,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = manager.getCurrentTextColor(),
                    unfocusedTextColor = manager.getCurrentTextColor(),
                    focusedContainerColor = manager.getCurrentSurfaceColor(),
                    unfocusedContainerColor = manager.getCurrentSurfaceColor(),
                    focusedBorderColor = accent,
                    unfocusedBorderColor = manager.getCurrentBorderColor(),
                    cursorColor = accent
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = dismissDialog,
                    modifier = Modifier.weight(1f).height(46.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = manager.getCurrentSurfaceColor()),
                    border = BorderStroke(1.2.dp, manager.getGlassBorderBrush()),
                    shape = PlayerCardShape12
                ) {
                    Text("Cancel", color = manager.getCurrentTextColor(), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onConfirmSave,
                    modifier = Modifier.weight(1f).height(46.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = PlayerCardShape12
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Unified Sleek Pill Slider with Compact Vertical Indicator
@Composable
fun MelovishPillSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accent: Color,
    isDark: Boolean,
    enabled: Boolean = true,
    dotCount: Int = 10,
    modifier: Modifier = Modifier
) {
    val activeAccent = if (enabled) accent else Color(0xFF64748B)
    val rangeSpan = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val currentFraction = ((value - valueRange.start) / rangeSpan).coerceIn(0f, 1f)
    val currentOnValueChange by rememberUpdatedState(onValueChange)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackPadding = 6.dp.toPx()
                    val usableW = (size.width - (trackPadding * 2)).coerceAtLeast(1f)

                    fun emitFromX(rawX: Float) {
                        val frac = ((rawX - trackPadding) / usableW).coerceIn(0f, 1f)
                        currentOnValueChange(valueRange.start + (frac * rangeSpan))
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
                                emitFromX(change.position.x)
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
                                emitFromX(change.position.x)
                            }
                        } else {
                            change.consume()
                            emitFromX(change.position.x)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            val trackPadding = 6.dp.toPx()
            val trackWidth = size.width - (trackPadding * 2)
            val trackHeight = 10.dp.toPx()
            val trackRadius = trackHeight / 2f
            val trackCorner = CornerRadius(trackRadius, trackRadius)

            val thumbCenterX = trackPadding + (currentFraction * trackWidth)
            val thumbIndicatorWidth = 3.5.dp.toPx()
            val thumbHeight = 15.dp.toPx()
            val clearanceGap = 4.dp.toPx()

            val activeEndX = (thumbCenterX - (thumbIndicatorWidth / 2f) - clearanceGap).coerceAtLeast(trackPadding)
            val activeFillWidth = activeEndX - trackPadding
            if (activeFillWidth > 0f) {
                drawRoundRect(
                    color = activeAccent,
                    topLeft = Offset(trackPadding, centerY - (trackHeight / 2f)),
                    size = Size(activeFillWidth, trackHeight),
                    cornerRadius = trackCorner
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
                    cornerRadius = trackCorner
                )

                val dotColor = activeAccent.copy(alpha = 0.50f)
                val dotMinX = inactiveStartX + 2.dp.toPx()
                val dotRadius = 1.6.dp.toPx()
                for (i in 0..dotCount) {
                    val dotX = trackPadding + ((i / dotCount.toFloat()) * trackWidth)
                    if (dotX >= dotMinX) {
                        drawCircle(
                            color = dotColor,
                            radius = dotRadius,
                            center = Offset(dotX, centerY)
                        )
                    }
                }
            }

            drawRoundRect(
                color = activeAccent,
                topLeft = Offset(thumbCenterX - (thumbIndicatorWidth / 2f), centerY - (thumbHeight / 2f)),
                size = Size(thumbIndicatorWidth, thumbHeight),
                cornerRadius = CornerRadius(thumbIndicatorWidth / 2f, thumbIndicatorWidth / 2f)
            )
        }
    }
}

// =========================================================================
// 📌 PHASE 3: BASIC ↔ PRO STUDIO EQUALIZER SHEET (120Hz Tap-Origin Modal)
// =========================================================================

@UnstableApi
@Composable
private fun ProEqPeakIndicator(isActiveMeter: Boolean) {
    var livePeak by remember { mutableFloatStateOf(0f) }
    var liveClip by remember { mutableStateOf(false) }

    LaunchedEffect(isActiveMeter) {
        if (isActiveMeter) {
            while (isActive) {
                livePeak = AudioEffectsManager.proEqProcessor.peakLinear.coerceIn(0f, 1.2f)
                liveClip = AudioEffectsManager.proEqProcessor.isClipping
                delay(45L)
            }
        } else {
            livePeak = 0f
            liveClip = false
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val ledColor = when {
            liveClip -> Color(0xFFEF4444)
            livePeak > 0.72f -> Color(0xFFF59E0B)
            livePeak > 0.05f -> Color(0xFF10B981)
            else -> Color(0xFF64748B)
        }
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(ledColor)
        )
        Text(
            text = if (liveClip) "CLIP" else "PEAK",
            color = if (liveClip) Color(0xFFEF4444) else Color(0xFF64748B),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@UnstableApi
@Composable
fun EqualizerSheet(manager: MusicManager, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val eqListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    val isProMode = AudioEffectsManager.isProEqModeActive
    var selectedParametricIdx by remember { mutableIntStateOf(0) }
    val topModeTabs = remember { listOf("Basic (5-Band)", "Pro Studio (DSP)") }
    val proModes = remember { ProEqMode.values().toList() }
    val proModeLabels = remember { proModes.map { it.label } }
    val parametricBandLabels = remember { listOf("B1", "B2", "B3", "B4", "B5") }
    val filterTypes = remember { BiquadFilterType.values().toList() }
    val proPresetKeys = remember { AudioEffectsManager.pro10BandPresets.keys.toList() }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .navigationBarsPadding()
                .clip(PlayerSheetShape28)
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, PlayerSheetShape28)
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(PlayerHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isProMode) "Pro Studio EQ" else "Equalizer",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor
                        )
                        val subtitle = when {
                            !manager.isEqEnabled -> "Off (Original Audio)"
                            isProMode && AudioEffectsManager.proEqSubMode == ProEqMode.PARAMETRIC -> "5-Band Parametric DSP"
                            isProMode -> "${AudioEffectsManager.selectedProPreset} (10-Band DSP)"
                            else -> manager.selectedEqPreset
                        }
                        Text(subtitle, fontSize = 12.sp, color = accent, fontWeight = FontWeight.Bold)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

                        Button(
                            onClick = dismissSheet,
                            shape = PlayerCardShape10,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier.pressScale()
                        ) {
                            Text("Save", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LiquidGlassSegmentedBar(
                    items = topModeTabs,
                    selectedIndex = if (isProMode) 1 else 0,
                    onItemSelected = { idx -> manager.setProEqModeActive(idx == 1) },
                    manager = manager,
                    height = 42.dp,
                    cornerRadius = 21.dp
                )

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    state = eqListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "eq_mode_body", contentType = "eq_mode_body") {
                        AnimatedContent(
                            targetState = isProMode,
                            transitionSpec = {
                                fadeIn(tween(130)) togetherWith fadeOut(tween(100))
                            },
                            label = "eqBasicProTransition"
                        ) { proActive ->
                            if (proActive) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    val preampDb = AudioEffectsManager.proEqPreampDb
                                    val curveVersion = AudioEffectsManager.proEqCurveVersion
                                    val eqEnabled = manager.isEqEnabled

                                    val sampledDb = remember(curveVersion, preampDb, eqEnabled) {
                                        val logMin = log10(20.0)
                                        val logMax = log10(20000.0)
                                        val samples = 64
                                        FloatArray(samples + 1) { s ->
                                            if (!eqEnabled) {
                                                0f
                                            } else {
                                                val frac = s.toFloat() / samples.toFloat()
                                                val freq = 10.0.pow(logMin + frac * (logMax - logMin)).toFloat()
                                                AudioEffectsManager.proEqProcessor.computeFrequencyResponseDb(freq, preampDb)
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(PlayerCardShape18)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                            .padding(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Frequency Curve (20Hz–20kHz)", color = textColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                            ProEqPeakIndicator(isActiveMeter = proActive && eqEnabled && manager.isPlaying)
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        Spacer(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(110.dp)
                                                .clip(PlayerCardShape12)
                                                .background(if (isDark) Color(0x44000000) else Color(0x18000000))
                                                .drawWithCache {
                                                    val w = size.width
                                                    val h = size.height
                                                    val midY = h / 2f
                                                    val gridColor = if (isDark) Color(0x28FFFFFF) else Color(0x22000000)
                                                    val midStrokeW = 1.dp.toPx()
                                                    val subStrokeW = 0.7.dp.toPx()

                                                    val samples = sampledDb.size - 1
                                                    val curvePath = Path()
                                                    val fillPath = Path()

                                                    for (s in 0..samples) {
                                                        val frac = s.toFloat() / samples.toFloat()
                                                        val x = frac * w
                                                        val y = (midY - (sampledDb[s] / 18f) * (h * 0.45f)).coerceIn(4f, h - 4f)
                                                        if (s == 0) {
                                                            curvePath.moveTo(x, y)
                                                            fillPath.moveTo(x, midY)
                                                            fillPath.lineTo(x, y)
                                                        } else {
                                                            curvePath.lineTo(x, y)
                                                            fillPath.lineTo(x, y)
                                                        }
                                                    }
                                                    fillPath.lineTo(w, midY)
                                                    fillPath.close()

                                                    val activeCol = if (eqEnabled) accent else Color.Gray
                                                    val fillBrush = Brush.verticalGradient(
                                                        listOf(activeCol.copy(alpha = 0.30f), Color.Transparent)
                                                    )
                                                    val curveStroke = Stroke(
                                                        width = 2.4.dp.toPx(),
                                                        cap = StrokeCap.Round,
                                                        join = StrokeJoin.Round
                                                    )

                                                    onDrawBehind {
                                                        drawLine(gridColor, Offset(0f, midY), Offset(w, midY), midStrokeW)
                                                        drawLine(gridColor, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), subStrokeW)
                                                        drawLine(gridColor, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), subStrokeW)
                                                        drawPath(path = fillPath, brush = fillBrush)
                                                        drawPath(path = curvePath, color = activeCol, style = curveStroke)
                                                    }
                                                }
                                        )
                                    }

                                    LiquidGlassSegmentedBar(
                                        items = proModeLabels,
                                        selectedIndex = proModes.indexOf(AudioEffectsManager.proEqSubMode).coerceAtLeast(0),
                                        onItemSelected = { idx ->
                                            AudioEffectsManager.updateProEqSubMode(proModes[idx])
                                        },
                                        manager = manager,
                                        height = 38.dp,
                                        cornerRadius = 19.dp,
                                        fontSize = 12.sp
                                    )

                                    AnimatedContent(
                                        targetState = AudioEffectsManager.proEqSubMode,
                                        transitionSpec = {
                                            fadeIn(tween(130)) togetherWith fadeOut(tween(100))
                                        },
                                        label = "proEqSubModeTransition"
                                    ) { subMode ->
                                        if (subMode == ProEqMode.GRAPHIC_10) {
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(proPresetKeys, key = { it }) { preset ->
                                                        val isSel = AudioEffectsManager.selectedProPreset == preset && manager.isEqEnabled
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(PlayerCardShape12)
                                                                .background(if (isSel) accent else cardBg)
                                                                .border(
                                                                    1.2.dp,
                                                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                                                    PlayerCardShape12
                                                                )
                                                                .clickable {
                                                                    manager.triggerHapticFeedback(false)
                                                                    AudioEffectsManager.applyPro10Preset(preset)
                                                                    PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                                }
                                                                .padding(horizontal = 13.dp, vertical = 7.dp)
                                                        ) {
                                                            Text(preset, color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(210.dp)
                                                        .clip(PlayerCardShape18)
                                                        .background(cardBg)
                                                        .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                                        .padding(horizontal = 6.dp, vertical = 10.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxSize(),
                                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        for (i in 0 until 10) {
                                                            val gainDb = if (manager.isEqEnabled) AudioEffectsManager.graphic10GainsDb[i] else 0f
                                                            val intDb = gainDb.roundToInt()
                                                            VerticalBandFader(
                                                                level = (gainDb * 100f).roundToInt(),
                                                                minLevel = -1500,
                                                                maxLevel = 1500,
                                                                dbLabel = if (intDb > 0) "+$intDb" else "$intDb",
                                                                freqLabel = ProEqualizerAudioProcessor.GRAPHIC_10_LABELS[i],
                                                                accentColor = if (manager.isEqEnabled) accent else Color.Gray,
                                                                isDark = isDark,
                                                                modifier = Modifier.weight(1f),
                                                                onLevelChange = { newMb ->
                                                                    val newDb = (newMb / 100f).coerceIn(-15f, 15f)
                                                                    if (newDb.roundToInt() != intDb) manager.triggerHapticFeedback(false)
                                                                    AudioEffectsManager.setProGraphicBand(i, newDb)
                                                                    PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            val safeBandIdx = selectedParametricIdx.coerceIn(0, 4)
                                            val activeBand = AudioEffectsManager.parametricBands[safeBandIdx]

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(PlayerCardShape18)
                                                    .background(cardBg)
                                                    .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Select Parametric Band", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                    Text(
                                                        text = "Reset All",
                                                        color = accent,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.bounceClick {
                                                            manager.triggerHapticFeedback(true)
                                                            AudioEffectsManager.resetParametricBands()
                                                            PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                        }
                                                    )
                                                }

                                                LiquidGlassSegmentedBar(
                                                    items = parametricBandLabels,
                                                    selectedIndex = safeBandIdx,
                                                    onItemSelected = { idx -> selectedParametricIdx = idx },
                                                    manager = manager,
                                                    height = 36.dp,
                                                    cornerRadius = 18.dp,
                                                    fontSize = 12.sp
                                                )

                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    items(filterTypes, key = { it.name }) { fType ->
                                                        val isSel = activeBand.type == fType
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(PlayerChipShape8)
                                                                .background(if (isSel) accent.copy(alpha = 0.22f) else cardBg)
                                                                .border(
                                                                    1.dp,
                                                                    if (isSel) accentBorderBrush else glassBorderBrush,
                                                                    PlayerChipShape8
                                                                )
                                                                .clickable {
                                                                    manager.triggerHapticFeedback(false)
                                                                    AudioEffectsManager.updateParametricBand(activeBand.copy(type = fType))
                                                                    PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                                }
                                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                        ) {
                                                            Text(fType.label, color = if (isSel) accent else textColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }

                                                val freqNorm = ((log10(activeBand.freqHz.coerceIn(20f, 20000f).toDouble()) - log10(20.0)) / (log10(20000.0) - log10(20.0))).toFloat().coerceIn(0f, 1f)
                                                val freqDisplay = if (activeBand.freqHz >= 1000f) {
                                                    String.format(Locale.US, "%.1f kHz", activeBand.freqHz / 1000f)
                                                } else {
                                                    "${activeBand.freqHz.roundToInt()} Hz"
                                                }
                                                Column {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Frequency", color = Color(0xFF64748B), fontSize = 12.sp)
                                                        Text(freqDisplay, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    MelovishPillSlider(
                                                        value = freqNorm,
                                                        valueRange = 0f..1f,
                                                        onValueChange = { norm ->
                                                            val newFreq = 10.0.pow(log10(20.0) + norm * (log10(20000.0) - log10(20.0))).toFloat()
                                                            AudioEffectsManager.updateParametricBand(activeBand.copy(freqHz = newFreq))
                                                            PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                        },
                                                        accent = accent,
                                                        isDark = isDark,
                                                        enabled = manager.isEqEnabled,
                                                        dotCount = 10
                                                    )
                                                }

                                                Column {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Gain", color = Color(0xFF64748B), fontSize = 12.sp)
                                                        Text(
                                                            String.format(Locale.US, "%+.1f dB", activeBand.gainDb),
                                                            color = accent,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    MelovishPillSlider(
                                                        value = activeBand.gainDb,
                                                        valueRange = -15f..15f,
                                                        onValueChange = { g ->
                                                            val snapped = (g * 2f).roundToInt() / 2f
                                                            AudioEffectsManager.updateParametricBand(activeBand.copy(gainDb = snapped))
                                                            PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                        },
                                                        accent = accent,
                                                        isDark = isDark,
                                                        enabled = manager.isEqEnabled,
                                                        dotCount = 10
                                                    )
                                                }

                                                Column {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Q-Factor (Bandwidth)", color = Color(0xFF64748B), fontSize = 12.sp)
                                                        Text(
                                                            String.format(Locale.US, "%.2f", activeBand.q),
                                                            color = accent,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    MelovishPillSlider(
                                                        value = activeBand.q,
                                                        valueRange = 0.3f..10f,
                                                        onValueChange = { qVal ->
                                                            AudioEffectsManager.updateParametricBand(activeBand.copy(q = qVal))
                                                            PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                        },
                                                        accent = accent,
                                                        isDark = isDark,
                                                        enabled = manager.isEqEnabled,
                                                        dotCount = 10
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(PlayerCardShape18)
                                            .background(cardBg)
                                            .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Preamp Gain", color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    String.format(Locale.US, "%+.1f dB", AudioEffectsManager.proEqPreampDb),
                                                    color = accent,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            MelovishPillSlider(
                                                value = AudioEffectsManager.proEqPreampDb,
                                                valueRange = -12f..12f,
                                                onValueChange = { db ->
                                                    val snapped = (db * 2f).roundToInt() / 2f
                                                    if (snapped != AudioEffectsManager.proEqPreampDb) {
                                                        if (snapped == 0f) manager.triggerHapticFeedback(true)
                                                        AudioEffectsManager.setProPreampDb(snapped)
                                                        PerDeviceEqManager.notifyManualEqAdjusted(context, manager)
                                                    }
                                                },
                                                accent = accent,
                                                isDark = isDark,
                                                enabled = manager.isEqEnabled,
                                                dotCount = 8
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("Soft-Knee Limiter", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                Text("Prevents harsh distortion on heavy bass & preamp boosts.", color = Color(0xFF64748B), fontSize = 11.sp)
                                            }
                                            Switch(
                                                checked = AudioEffectsManager.isProLimiterEnabled,
                                                onCheckedChange = {
                                                    manager.triggerHapticFeedback(false)
                                                    AudioEffectsManager.setProLimiter(it)
                                                },
                                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Column {
                                        Text("Sound Presets", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(manager.eqPresetNames, key = { it }) { preset ->
                                                val isSel = manager.selectedEqPreset == preset && manager.isEqEnabled
                                                Box(
                                                    modifier = Modifier
                                                        .clip(PlayerCardShape12)
                                                        .background(if (isSel) accent else cardBg)
                                                        .border(
                                                            width = 1.2.dp,
                                                            brush = if (isSel) accentBorderBrush else glassBorderBrush,
                                                            shape = PlayerCardShape12
                                                        )
                                                        .clickable {
                                                            manager.triggerHapticFeedback(false)
                                                            manager.applyEqPreset(preset)
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = preset,
                                                        color = if (isSel) Color.White else textColor,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Column {
                                        Text("Frequency Response (-15dB to +15dB)", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(modifier = Modifier.height(10.dp))

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(210.dp)
                                                .clip(PlayerCardShape18)
                                                .background(cardBg)
                                                .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                for (i in 0 until manager.eqBandsCount) {
                                                    val freq = manager.eqCenterFreqs[i] ?: (60 * (i + 1) * (i + 1))
                                                    val freqLabel = if (freq >= 1000) "${freq / 1000}k" else "$freq"
                                                    val level = if (manager.isEqEnabled) (manager.eqBandLevels[i] ?: 0) else 0
                                                    val levelDb = level / 100

                                                    VerticalBandFader(
                                                        level = level,
                                                        minLevel = manager.eqMinLevel,
                                                        maxLevel = manager.eqMaxLevel,
                                                        dbLabel = if (levelDb > 0) "+$levelDb" else "$levelDb",
                                                        freqLabel = freqLabel,
                                                        accentColor = if (manager.isEqEnabled) accent else Color.Gray,
                                                        isDark = isDark,
                                                        onLevelChange = { newLevel ->
                                                            manager.triggerHapticFeedback(false)
                                                            manager.setEqBandLevel(i, newLevel)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "shared_bass_virt", contentType = "shared_bass") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PlayerCardShape18)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                .padding(16.dp)
                        ) {
                            Text("Bass Boost: ${if (manager.isEqEnabled) manager.bassBoostPercent else 0}%", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            MelovishPillSlider(
                                value = if (manager.isEqEnabled) manager.bassBoostPercent.toFloat() else 0f,
                                valueRange = 0f..100f,
                                onValueChange = {
                                    val rounded = it.roundToInt().coerceIn(0, 100)
                                    if (rounded != manager.bassBoostPercent) {
                                        manager.triggerHapticFeedback(false)
                                        manager.setBassBoost(rounded)
                                    }
                                },
                                accent = accent,
                                isDark = isDark,
                                enabled = manager.isEqEnabled,
                                dotCount = 10
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Text("3D Surround (Virtualizer): ${if (manager.isEqEnabled) manager.virtualizerPercent else 0}%", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            MelovishPillSlider(
                                value = if (manager.isEqEnabled) manager.virtualizerPercent.toFloat() else 0f,
                                valueRange = 0f..100f,
                                onValueChange = {
                                    val rounded = it.roundToInt().coerceIn(0, 100)
                                    if (rounded != manager.virtualizerPercent) {
                                        manager.triggerHapticFeedback(false)
                                        manager.setVirtualizer(rounded)
                                    }
                                },
                                accent = accent,
                                isDark = isDark,
                                enabled = manager.isEqEnabled,
                                dotCount = 10
                            )
                        }
                    }

                    item(key = "shared_vocals_stopbass", contentType = "shared_toggles") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PlayerCardShape18)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, PlayerCardShape18)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Remove Vocals", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("Cancels center vocals so you only hear music.", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                                Switch(
                                    checked = manager.isRemoveVocals,
                                    onCheckedChange = {
                                        manager.triggerHapticFeedback(false)
                                        manager.toggleRemoveVocals(it)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = accent
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Stop Bass (Full Cut)", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text("Cuts sub-bass frequencies.", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                                Switch(
                                    checked = manager.isStopBass,
                                    onCheckedChange = {
                                        manager.triggerHapticFeedback(false)
                                        manager.toggleStopBass(it)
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

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = PlayerCardShape12
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Vertical Line Mixer Slider for Frequency Bands (Supports 5-Band & 10-Band)
@Composable
fun VerticalBandFader(
    level: Int,
    minLevel: Int,
    maxLevel: Int,
    dbLabel: String,
    freqLabel: String,
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier.width(42.dp),
    onLevelChange: (Int) -> Unit
) {
    val totalRange = (maxLevel - minLevel).coerceAtLeast(1)
    val fraction = ((level - minLevel).toFloat() / totalRange.toFloat()).coerceIn(0f, 1f)
    val latestOnLevelChange by rememberUpdatedState(onLevelChange)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = dbLabel,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .pointerInput(minLevel, maxLevel) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val topY = 8.dp.toPx()
                        val bottomY = size.height - 8.dp.toPx()
                        val trackHeight = (bottomY - topY).coerceAtLeast(1f)

                        val newFraction = 1f - ((down.position.y - topY) / trackHeight).coerceIn(0f, 1f)
                        latestOnLevelChange((minLevel + newFraction * totalRange).toInt())

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (change.pressed) {
                                change.consume()
                                val moveFraction = 1f - ((change.position.y - topY) / trackHeight).coerceIn(0f, 1f)
                                latestOnLevelChange((minLevel + moveFraction * totalRange).toInt())
                            } else {
                                break
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val topY = 8.dp.toPx()
                val bottomY = size.height - 8.dp.toPx()
                val trackHeight = bottomY - topY
                val knobY = bottomY - (fraction * trackHeight)
                val strokeW = 3.dp.toPx()

                drawLine(
                    color = if (isDark) Color(0xFF334155) else Color(0xFFCBD5E1),
                    start = Offset(centerX, topY),
                    end = Offset(centerX, bottomY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )

                drawLine(
                    color = accentColor,
                    start = Offset(centerX, bottomY),
                    end = Offset(centerX, knobY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )

                drawCircle(
                    color = accentColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(centerX, knobY)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = freqLabel,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
fun MenuRow(icon: String, text: String, isDark: Boolean, isDanger: Boolean = false, onClick: () -> Unit) {
    val textColor = when {
        isDanger -> Color(0xFFEF4444)
        isDark -> Color(0xFFF8FAFC)
        else -> Color(0xFF0F172A)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PlayerCardShape12)
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 20.sp)
        Spacer(modifier = Modifier.width(14.dp))
        Text(text, fontSize = 15.sp, color = textColor, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// Leaf Thin Progress Line for MiniPlayerDock (Draw-phase 120Hz/165Hz animation — zero per-frame recompositions)
@UnstableApi
@Composable
private fun MiniPlayerProgressLine(
    manager: MusicManager,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val dur = manager.duration.coerceAtLeast(1L)
    val fraction = (manager.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    val animatedFracState = animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "miniProgressFrac"
    )
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .drawWithCache {
                val trackColor = accent.copy(alpha = 0.16f)
                onDrawBehind {
                    drawRect(color = trackColor, size = size)
                    val frac = animatedFracState.value
                    if (frac > 0.002f) {
                        drawRect(color = accent, size = Size(size.width * frac, size.height))
                    }
                }
            }
    )
}

// Option R1: Dead-Center Symmetric Custom Vector Undo Button with 4-Second Draining Liquid Countdown Ring & Tap Spin
@Composable
private fun MiniPlayerUndoRestoreButton(
    snapshotId: String,
    accent: Color,
    isDark: Boolean,
    onRestoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val countdown = remember(snapshotId) { Animatable(1f) }
    val tapSpin = remember(snapshotId) { Animatable(0f) }

    val bgBrush = remember(accent, isDark) {
        Brush.radialGradient(
            listOf(
                accent.copy(alpha = if (isDark) 0.28f else 0.18f),
                accent.copy(alpha = if (isDark) 0.12f else 0.08f)
            )
        )
    }

    LaunchedEffect(snapshotId) {
        countdown.snapTo(1f)
        countdown.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 4150, easing = LinearEasing)
        )
    }

    Box(
        modifier = modifier
            .size(38.dp)
            .bounceClick(scaleDown = 0.86f) {
                scope.launch {
                    tapSpin.animateTo(-180f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
                }
                onRestoreClick()
            }
            .clip(CircleShape)
            .background(bgBrush),
        contentAlignment = Alignment.Center
    ) {
        // 4-Second Draining Countdown Rim Ring (cached strokes & geometry)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val ringStroke = 2.1.dp.toPx()
                    val inset = ringStroke / 2f + 0.5.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                    val topLeft = Offset(inset, inset)
                    val trackColor = accent.copy(alpha = if (isDark) 0.24f else 0.18f)
                    val trackStroke = Stroke(width = ringStroke)
                    val activeStroke = Stroke(width = ringStroke, cap = StrokeCap.Round)

                    onDrawBehind {
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = trackStroke
                        )

                        val sweep = (360f * countdown.value).coerceIn(0f, 360f)
                        if (sweep > 1f) {
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = activeStroke
                            )
                        }
                    }
                }
        )

        // Crisp, Symmetric Counter-Clockwise Replay Vector (cached Path & Stroke)
        Spacer(
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = tapSpin.value }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val r = minOf(w, h) * 0.34f
                    val cx = w * 0.50f
                    val cy = h * 0.55f
                    val arcTopLeft = Offset(cx - r, cy - r)
                    val arcSize = Size(r * 2f, r * 2f)
                    val arcStroke = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round)

                    val tipY = cy - r
                    val arrowHead = Path().apply {
                        moveTo(cx - r * 0.34f, tipY)
                        lineTo(cx + r * 0.22f, tipY - r * 0.44f)
                        lineTo(cx + r * 0.22f, tipY + r * 0.44f)
                        close()
                    }
                    onDrawBehind {
                        drawArc(
                            color = accent,
                            startAngle = -80f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = arcStroke
                        )
                        drawPath(path = arrowHead, color = accent, style = Fill)
                    }
                }
        )
    }
}

// Mini Player Dock with 1:1 Finger-Tracked Drag-Up into FullPlayer, Directional Title Slide,
// Bottom Progress Line, Horizontal Swipe-to-Skip, Squircle Morph & 4-Second Undo Vector
@OptIn(ExperimentalFoundationApi::class)
@UnstableApi
@Composable
fun MiniPlayerDock(
    manager: MusicManager,
    onClick: () -> Unit,
    onDismiss: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onExpandDragDelta: (Float) -> Unit = {},
    onExpandDragEnd: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val song = manager.currentSong ?: return
    val accent = manager.accentColor
    val isDark = manager.isDarkMode
    val undoBanner = MelovishMultiQueueManager.undoBannerState
    var cachedUndoBanner by remember { mutableStateOf<QueueUndoBannerState?>(null) }
    if (undoBanner != null) {
        cachedUndoBanner = undoBanner
    }

    val latestIsPlaying by rememberUpdatedState(manager.isPlaying)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnExpandDragDelta by rememberUpdatedState(onExpandDragDelta)
    val latestOnExpandDragEnd by rememberUpdatedState(onExpandDragEnd)
    val expandDragRangePx = remember(context) {
        (context.resources.displayMetrics.heightPixels.toFloat() * 0.72f).coerceAtLeast(1000f)
    }

    var albumArtBitmap by remember(song.id) { mutableStateOf(manager.getCachedAlbumArt(song.id)) }
    LaunchedEffect(song.id) {
        if (!manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
        }
    }
    val safeBmp = albumArtBitmap?.takeIf { !it.isRecycled }

    val miniPlayCorner by animateDpAsState(
        targetValue = if (manager.isPlaying) 13.dp else 21.dp,
        animationSpec = spring(stiffness = 550f, dampingRatio = 0.78f),
        label = "miniPlaySquircle"
    )

    val baseScrimAlpha = (0.55f + (manager.frostedGlassOpacity * 0.40f)).coerceIn(0.50f, 0.96f)
    val scrimColor = if (isDark) Color(0xFF050811).copy(alpha = baseScrimAlpha) else Color(0xFFE2E8F0).copy(alpha = baseScrimAlpha)
    val dialogColor = manager.getCurrentDialogColor()

    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = PlayerCardShape24,
                spotColor = accent.copy(alpha = 0.35f),
                ambientColor = if (isDark) Color.Black.copy(alpha = 0.70f) else Color(0x44000000)
            )
            .clip(PlayerCardShape24)
            .background(scrimColor)
            .background(dialogColor)
            .border(1.2.dp, manager.getGlassBorderBrush(), PlayerCardShape24)
            .pointerInput(song.id) {
                val touchSlop = viewConfiguration.touchSlop
                val horizontalSkipThresholdPx = 56.dp.toPx()
                val dismissDownThresholdPx = 38.dp.toPx()

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var totalDx = 0f
                    var totalDy = 0f
                    // 0 = undecided, 1 = horizontal skip, 2 = 1:1 vertical expand, 3 = swipe-down dismiss
                    var dragMode = 0
                    var skipOrDismissFired = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if (!change.pressed) {
                            if (dragMode == 2) {
                                val velY = velocityTracker.calculateVelocity().y
                                latestOnExpandDragEnd(velY)
                            }
                            break
                        }

                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y

                        if (dragMode == 0) {
                            if (change.isConsumed) break
                            if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy) * 1.15f) {
                                dragMode = 1
                                change.consume()
                            } else if (totalDy < -touchSlop && abs(totalDy) > abs(totalDx) * 1.1f) {
                                dragMode = 2
                                change.consume()
                                latestOnExpandDragDelta(-(totalDy + touchSlop) / expandDragRangePx)
                            } else if (totalDy > touchSlop && abs(totalDy) > abs(totalDx) * 1.1f) {
                                dragMode = 3
                                change.consume()
                            }
                        } else {
                            change.consume()
                            when (dragMode) {
                                1 -> if (!skipOrDismissFired && abs(totalDx) >= horizontalSkipThresholdPx) {
                                    skipOrDismissFired = true
                                    manager.triggerHapticFeedback(false)
                                    if (totalDx < 0f) manager.playNext() else manager.playPrevious()
                                }
                                2 -> {
                                    latestOnExpandDragDelta(-delta.y / expandDragRangePx)
                                }
                                3 -> if (!skipOrDismissFired && !latestIsPlaying && totalDy >= dismissDownThresholdPx) {
                                    skipOrDismissFired = true
                                    manager.triggerHapticFeedback(false)
                                    latestOnDismiss()
                                }
                            }
                        }
                    }
                }
            }
            .combinedClickable(
                onClick = { onClick() },
                onLongClick = {
                    manager.triggerHapticFeedback(true)
                    onLongClick()
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(PlayerCardShape11)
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
                        Text("🎵", fontSize = 19.sp)
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                AnimatedContent(
                    targetState = song,
                    transitionSpec = {
                        (slideInHorizontally(animationSpec = MelovishMotion.intOffsetSpring()) { it / 3 } + fadeIn(tween(140))) togetherWith
                            (slideOutHorizontally(animationSpec = tween(110)) { -it / 3 } + fadeOut(tween(100)))
                    },
                    modifier = Modifier.weight(1f),
                    label = "miniPlayerTrackMeta"
                ) { current ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = current.title,
                            color = manager.getCurrentTextColor(),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatFileSize(current.size)} • ${if (current.artist.isNotBlank()) current.artist else "Melovish"}",
                            color = accent,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Option R1: Dead-Center Symmetric Vector Undo Button with 4-Second Liquid Countdown Ring
                AnimatedVisibility(
                    visible = undoBanner != null,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.72f, animationSpec = MelovishMotion.snappySpring()) + expandHorizontally(expandFrom = Alignment.End),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.72f) + shrinkHorizontally(shrinkTowards = Alignment.End)
                ) {
                    val activeSnap = undoBanner ?: cachedUndoBanner
                    if (activeSnap != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiniPlayerUndoRestoreButton(
                                snapshotId = activeSnap.snapshotId,
                                accent = accent,
                                isDark = isDark,
                                onRestoreClick = {
                                    manager.triggerHapticFeedback(true)
                                    MelovishMultiQueueManager.restoreRecentQueueSmooth(
                                        context = context,
                                        manager = manager,
                                        snapshotId = activeSnap.snapshotId,
                                        delayMs = 0L
                                    )
                                }
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                        }
                    }
                }

                val miniBtnShape = RoundedCornerShape(miniPlayCorner)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .bounceClick(scaleDown = 0.88f) {
                            manager.triggerHapticFeedback(true)
                            manager.togglePlayPause()
                        }
                        .shadow(elevation = 6.dp, shape = miniBtnShape, spotColor = accent)
                        .clip(miniBtnShape)
                        .background(accent)
                        .border(1.2.dp, Color.White.copy(alpha = 0.25f), miniBtnShape),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = manager.isPlaying,
                        transitionSpec = {
                            (fadeIn(tween(120)) + scaleIn(initialScale = 0.75f, animationSpec = MelovishMotion.snappySpring())) togetherWith
                                (fadeOut(tween(90)) + scaleOut(targetScale = 0.75f))
                        },
                        label = "miniPlayPauseIcon"
                    ) { playing ->
                        if (playing) {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.5.dp)) {
                                Box(modifier = Modifier.size(3.5.dp, 13.dp).clip(PlayerBarShape2).background(Color.White))
                                Box(modifier = Modifier.size(3.5.dp, 13.dp).clip(PlayerBarShape2).background(Color.White))
                            }
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .size(15.dp)
                                    .offset(x = 1.2.dp)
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

            MiniPlayerProgressLine(
                manager = manager,
                accent = accent
            )
        }
    }
}

// Leaf Active Timer Banner (Isolates 1s countdown updates from SleepTimerDialog sliders)
@UnstableApi
@Composable
private fun ActiveSleepTimerBanner(
    manager: MusicManager,
    textColor: Color,
    onEndClick: () -> Unit
) {
    val remaining = manager.sleepTimerRemainingSeconds
    AnimatedVisibility(
        visible = remaining > 0,
        enter = expandVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeIn(),
        exit = shrinkVertically(animationSpec = MelovishMotion.intSizeSpring()) + fadeOut()
    ) {
        Column {
            Spacer(modifier = Modifier.height(14.dp))
            Box(modifier = Modifier.fillMaxWidth().clip(PlayerCardShape16).background(Color(0x1AEF4444)).padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("⏳ Timer Active", color = Color(0xFFEF4444), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${remaining / 60}m ${remaining % 60}s remaining", color = textColor, fontSize = 12.sp)
                    }
                    Button(
                        onClick = onEndClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                        shape = PlayerCardShape10,
                        modifier = Modifier.pressScale()
                    ) {
                        Text("End", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Sleep Timer Dialog with Tap-Origin Entrance & Shake-to-Extend Controls
@UnstableApi
@Composable
fun SleepTimerDialog(manager: MusicManager, onDismiss: () -> Unit) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    val accentBorderBrush = remember(accent) { Brush.linearGradient(listOf(accent, accent)) }
    val presetMinutes = remember { listOf(15, 30, 45, 60) }
    var customHours by remember { mutableIntStateOf(0) }
    var customMinutes by remember { mutableIntStateOf(15) }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(PlayerSheetShape28)
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, PlayerSheetShape28)
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(PlayerHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Sleep Timer", color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text("Gently fades out and pauses after a set time.", color = Color(0xFF64748B), fontSize = 12.sp)
                    }
                    Text("✕", color = Color(0xFF64748B), fontSize = 20.sp, modifier = Modifier.bounceClick { dismissSheet() })
                }

                ActiveSleepTimerBanner(
                    manager = manager,
                    textColor = textColor,
                    onEndClick = {
                        manager.triggerHapticFeedback(true)
                        manager.endSleepTimer()
                        dismissSheet()
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))
                Text("Presets", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    presetMinutes.forEach { mins ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(PlayerCardShape12)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, PlayerCardShape12)
                                .pressScale()
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    manager.setSleepTimer(mins)
                                    dismissSheet()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$mins min", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(PlayerCardShape12)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, PlayerCardShape12)
                        .pressScale()
                        .clickable {
                            manager.triggerHapticFeedback(false)
                            manager.setSleepTimerToEndOfTrack()
                            dismissSheet()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("End of current track", color = textColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text("Custom Timer", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hours: $customHours", color = Color(0xFF64748B), fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        MelovishPillSlider(
                            value = customHours.toFloat(),
                            valueRange = 0f..24f,
                            onValueChange = {
                                val rounded = it.roundToInt().coerceIn(0, 24)
                                if (rounded != customHours) {
                                    manager.triggerHapticFeedback(false)
                                    customHours = rounded
                                }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 6
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Minutes: $customMinutes", color = Color(0xFF64748B), fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        MelovishPillSlider(
                            value = customMinutes.toFloat(),
                            valueRange = 1f..60f,
                            onValueChange = {
                                val rounded = it.roundToInt().coerceIn(1, 60)
                                if (rounded != customMinutes) {
                                    manager.triggerHapticFeedback(false)
                                    customMinutes = rounded
                                }
                            },
                            accent = accent,
                            isDark = isDark,
                            dotCount = 6
                        )
                    }
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            manager.setSleepTimer((customHours * 60) + customMinutes)
                            dismissSheet()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = PlayerCardShape12,
                        modifier = Modifier.height(48.dp).pressScale()
                    ) {
                        Text("Set", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PlayerCardShape16)
                        .background(cardBg)
                        .border(1.2.dp, glassBorderBrush, PlayerCardShape16)
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("📳 Shake to Extend", color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Shake phone while timer runs to add +${manager.shakeExtendMinutes}m.", color = Color(0xFF64748B), fontSize = 11.5.sp)
                        }
                        Switch(
                            checked = manager.isShakeToExtendEnabled,
                            onCheckedChange = {
                                manager.triggerHapticFeedback(false)
                                manager.toggleShakeToExtend(it)
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accent)
                        )
                    }

                    AnimatedVisibility(visible = manager.isShakeToExtendEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presetMinutes.forEach { mins ->
                                val isSel = manager.shakeExtendMinutes == mins
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(PlayerChipShape9)
                                        .background(if (isSel) accent else Color.Transparent)
                                        .border(
                                            1.dp,
                                            if (isSel) accentBorderBrush else glassBorderBrush,
                                            PlayerChipShape9
                                        )
                                        .clickable {
                                            manager.triggerHapticFeedback(false)
                                            manager.setShakeExtendDuration(mins)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("+${mins}m", color = if (isSel) Color.White else textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = PlayerCardShape12
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Lyrics Dialog delegating to MelovishEnhancedLyricsDialog (LRCLIB + Multi-Provider Cascade + Save/Remove)
@UnstableApi
@Composable
fun LyricsDialog(song: Song, manager: MusicManager, onDismiss: () -> Unit) {
    MelovishEnhancedLyricsDialog(
        song = song,
        manager = manager,
        onDismiss = onDismiss
    )
}

// Add to Playlist Dialog with Tap-Origin Spring Entrance
@UnstableApi
@Composable
fun AddToPlaylistDialog(manager: MusicManager, song: Song, onDismiss: () -> Unit) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    var isCreatingNew by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val playlistPickerListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clip(PlayerSheetShape28)
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, PlayerSheetShape28)
                .padding(22.dp)
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(PlayerHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Add to Playlist", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            isCreatingNew = !isCreatingNew
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = PlayerCardShape10,
                        modifier = Modifier.pressScale()
                    ) {
                        Text(if (isCreatingNew) "Cancel" else "+ New", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                AnimatedVisibility(visible = isCreatingNew) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newPlaylistName,
                                onValueChange = { newPlaylistName = it },
                                placeholder = { Text("Playlist Name", color = Color(0xFF64748B)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = PlayerCardShape12,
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
                            Button(
                                onClick = {
                                    if (newPlaylistName.isNotBlank()) {
                                        manager.triggerHapticFeedback(true)
                                        manager.createPlaylistAndAddSong(newPlaylistName.trim(), song.id)
                                        dismissSheet()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = PlayerCardShape12,
                                modifier = Modifier.height(54.dp).pressScale()
                            ) {
                                Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                LazyColumn(
                    state = playlistPickerListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false).height(240.dp)
                ) {
                    items(
                        items = manager.customPlaylists,
                        key = { it.id },
                        contentType = { "playlist_picker_row" }
                    ) { pl ->
                        val isAlreadyIn = song.id in pl.songIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PlayerCardShape12)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, PlayerCardShape12)
                                .clickable {
                                    manager.triggerHapticFeedback(false)
                                    if (isAlreadyIn) {
                                        manager.removeSongFromPlaylist(song.id, pl)
                                    } else {
                                        manager.addSongToPlaylist(song.id, pl)
                                    }
                                    dismissSheet()
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                GlassmorphicFolderIcon(folderColor = Color(pl.iconColorHex), modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(pl.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (isAlreadyIn) {
                                Text("✓ Added", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = PlayerCardShape12
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Bulk Add Multiple Songs to Playlist Dialog (Used by Multi-Select Mode)
@UnstableApi
@Composable
fun AddMultipleToPlaylistDialog(
    manager: MusicManager,
    songs: List<Song>,
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor
    var isCreatingNew by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    val playlistPickerListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val songIds = remember(songs) { songs.map { it.id } }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clip(PlayerSheetShape28)
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, PlayerSheetShape28)
                .padding(22.dp)
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 10.dp)
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(PlayerHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Add ${songs.size} Songs to Playlist", color = textColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(false)
                            isCreatingNew = !isCreatingNew
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = PlayerCardShape10,
                        modifier = Modifier.pressScale()
                    ) {
                        Text(if (isCreatingNew) "Cancel" else "+ New", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                AnimatedVisibility(visible = isCreatingNew) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newPlaylistName,
                                onValueChange = { newPlaylistName = it },
                                placeholder = { Text("Playlist Name", color = Color(0xFF64748B)) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = PlayerCardShape12,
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
                            Button(
                                onClick = {
                                    if (newPlaylistName.isNotBlank()) {
                                        manager.triggerHapticFeedback(true)
                                        manager.createPlaylistAndAddSongs(newPlaylistName.trim(), songIds)
                                        onDone()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = PlayerCardShape12,
                                modifier = Modifier.height(54.dp).pressScale()
                            ) {
                                Text("Create", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                LazyColumn(
                    state = playlistPickerListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false).height(240.dp)
                ) {
                    items(
                        items = manager.customPlaylists,
                        key = { it.id },
                        contentType = { "bulk_playlist_picker_row" }
                    ) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PlayerCardShape12)
                                .background(cardBg)
                                .border(1.2.dp, glassBorderBrush, PlayerCardShape12)
                                .clickable {
                                    manager.triggerHapticFeedback(true)
                                    manager.addSongsToPlaylist(songIds, pl)
                                    onDone()
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                GlassmorphicFolderIcon(folderColor = Color(pl.iconColorHex), modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(pl.name, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("${pl.songIds.size} songs", color = Color(0xFF64748B), fontSize = 12.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = dismissSheet,
                    modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                    colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                    border = BorderStroke(1.2.dp, glassBorderBrush),
                    shape = PlayerCardShape12
                ) {
                    Text("Close", color = textColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Magnetic Speed Dialog with Tap-Origin Spring Entrance, Rolling Readout, MelovishPillSlider & Live Duration Preview
@UnstableApi
@Composable
fun MagneticSpeedDialog(manager: MusicManager, onDismiss: () -> Unit) {
    var speed by remember { mutableFloatStateOf(manager.playbackSpeed.coerceIn(0.25f, 3.0f)) }
    val isDark = manager.isDarkMode
    val accent = manager.accentColor
    val textColor = manager.getCurrentTextColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()

    val originalDurationMs = (manager.currentSong?.duration ?: manager.duration).coerceAtLeast(0L)
    val adjustedDurationMs = if (speed > 0f && originalDurationMs > 0L) {
        (originalDurationMs / speed).toLong().coerceAtLeast(1000L)
    } else {
        originalDurationMs
    }

    val snapAnchors = remember { floatArrayOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f) }

    fun applySpeed(rawSpeed: Float, allowAnchorSnap: Boolean) {
        var stepped = ((rawSpeed.coerceIn(0.25f, 3.0f) * 20f).roundToInt() / 20f).coerceIn(0.25f, 3.0f)
        if (allowAnchorSnap) {
            for (anchor in snapAnchors) {
                if (abs(rawSpeed - anchor) <= 0.03f) {
                    stepped = anchor
                    break
                }
            }
        }
        if (abs(stepped - speed) > 0.001f) {
            manager.triggerHapticFeedback(abs(stepped - 1.0f) < 0.001f)
            speed = manager.setMagneticSpeed(stepped)
        }
    }

    AnimatedSheetContainer(manager = manager, onDismiss = onDismiss) { dismissSheet ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clip(PlayerSheetShape28)
                .background(manager.getCurrentDialogColor())
                .border(1.2.dp, glassBorderBrush, PlayerSheetShape28)
                .padding(22.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.5.dp)
                        .clip(PlayerHandleShape3)
                        .background(Color(0xFF64748B).copy(alpha = 0.45f))
                )
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Playback Speed",
                    color = textColor,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .bounceClick {
                                if (speed > 0.25f) applySpeed(speed - 0.05f, allowAnchorSnap = false)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "−",
                            color = if (speed > 0.25f) textColor else Color(0xFF64748B),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedContent(
                            targetState = String.format(Locale.US, "%.2fx", speed),
                            transitionSpec = {
                                (fadeIn(tween(100)) + scaleIn(initialScale = 0.92f)) togetherWith
                                    fadeOut(tween(80)) using SizeTransform(clip = false)
                            },
                            label = "speedReadoutAnim"
                        ) { formatted ->
                            Text(
                                text = formatted,
                                color = accent,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            text = when {
                                abs(speed - 1.0f) < 0.01f -> "Normal"
                                speed < 1.0f -> "Slowed"
                                else -> "Sped Up"
                            },
                            color = Color(0xFF64748B),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, CircleShape)
                            .bounceClick {
                                if (speed < 3.0f) applySpeed(speed + 0.05f, allowAnchorSnap = false)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            color = if (speed < 3.0f) textColor else Color(0xFF64748B),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (originalDurationMs > 0L) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PlayerCardShape16)
                            .background(cardBg)
                            .border(1.2.dp, glassBorderBrush, PlayerCardShape16)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.Start, modifier = Modifier.weight(1f)) {
                            Text("Original", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(formatTime(originalDurationMs), color = textColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }

                        Text("→", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Black)

                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                            Text(
                                text = "At ${String.format(Locale.US, "%.2fx", speed)}",
                                color = Color(0xFF64748B),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatTime(adjustedDurationMs),
                                color = if (abs(speed - 1.0f) > 0.01f) accent else textColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                MelovishPillSlider(
                    value = speed,
                    valueRange = 0.25f..3.0f,
                    onValueChange = { raw ->
                        applySpeed(raw, allowAnchorSnap = true)
                    },
                    accent = accent,
                    isDark = isDark,
                    dotCount = 11
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("0.25x", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("1.00x", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("3.00x", color = Color(0xFF64748B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (abs(speed - 1.0f) > 0.01f) {
                        Button(
                            onClick = {
                                manager.triggerHapticFeedback(true)
                                manager.resetPlaybackSpeed()
                                speed = 1.0f
                            },
                            modifier = Modifier.weight(1f).height(48.dp).pressScale(),
                            shape = PlayerCardShape12,
                            colors = ButtonDefaults.buttonColors(containerColor = cardBg),
                            border = BorderStroke(1.2.dp, glassBorderBrush)
                        ) {
                            Text("Reset 1.0x", color = textColor, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = {
                            manager.triggerHapticFeedback(true)
                            dismissSheet()
                        },
                        modifier = Modifier.weight(1f).height(48.dp).pressScale(),
                        shape = PlayerCardShape12,
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// Repeat Control Icon (Cached Paths + Draw-Phase Alpha)
@Composable
fun RepeatControlIcon(
    repeatMode: Int,
    tint: Color,
    activeDotColor: Color = tint,
    modifier: Modifier = Modifier
) {
    val isActive = repeatMode != Player.REPEAT_MODE_OFF
    val alphaState = animateFloatAsState(
        targetValue = if (isActive) 1f else 0.38f,
        animationSpec = MelovishMotion.effectSpring(),
        label = "repeatAlpha"
    )
    Box(modifier = modifier.size(26.dp), contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier.fillMaxSize().drawWithCache {
                val stroke = Stroke(width = 2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val w = size.width
                val h = size.height

                val p1 = Path().apply {
                    moveTo(w * 0.22f, h * 0.55f)
                    lineTo(w * 0.22f, h * 0.30f)
                    lineTo(w * 0.78f, h * 0.30f)
                }
                val a1 = Path().apply {
                    moveTo(w * 0.66f, h * 0.18f)
                    lineTo(w * 0.82f, h * 0.30f)
                    lineTo(w * 0.66f, h * 0.42f)
                }
                val p2 = Path().apply {
                    moveTo(w * 0.78f, h * 0.45f)
                    lineTo(w * 0.78f, h * 0.70f)
                    lineTo(w * 0.22f, h * 0.70f)
                }
                val a2 = Path().apply {
                    moveTo(w * 0.34f, h * 0.58f)
                    lineTo(w * 0.18f, h * 0.70f)
                    lineTo(w * 0.34f, h * 0.82f)
                }
                onDrawBehind {
                    val color = tint.copy(alpha = alphaState.value)
                    drawPath(p1, color, style = stroke)
                    drawPath(a1, color, style = stroke)
                    drawPath(p2, color, style = stroke)
                    drawPath(a2, color, style = stroke)
                }
            }
        )
        if (repeatMode == Player.REPEAT_MODE_ONE) {
            Text("1", color = tint, fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
    }
}

// Previous Control Icon
@Composable
fun PreviousControlIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.size(28.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val tri = Path().apply {
                moveTo(w * 0.80f, h * 0.20f)
                lineTo(w * 0.34f, h * 0.50f)
                lineTo(w * 0.80f, h * 0.80f)
                close()
            }
            val strokeW = 3.5f.dp.toPx()
            onDrawBehind {
                drawLine(color = tint, start = Offset(w * 0.22f, h * 0.20f), end = Offset(w * 0.22f, h * 0.80f), strokeWidth = strokeW, cap = StrokeCap.Round)
                drawPath(tri, color = tint)
            }
        }
    )
}

// Next Control Icon
@Composable
fun NextControlIcon(tint: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier.size(28.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val tri = Path().apply {
                moveTo(w * 0.20f, h * 0.20f)
                lineTo(w * 0.66f, h * 0.50f)
                lineTo(w * 0.20f, h * 0.80f)
                close()
            }
            val strokeW = 3.5f.dp.toPx()
            onDrawBehind {
                drawPath(tri, color = tint)
                drawLine(color = tint, start = Offset(w * 0.78f, h * 0.20f), end = Offset(w * 0.78f, h * 0.80f), strokeWidth = strokeW, cap = StrokeCap.Round)
            }
        }
    )
}

// Shuffle Control Icon (Cached Paths + Draw-Phase Alpha)
@Composable
fun ShuffleControlIcon(
    isShuffleOn: Boolean,
    tint: Color,
    activeDotColor: Color = tint,
    modifier: Modifier = Modifier
) {
    val alphaState = animateFloatAsState(
        targetValue = if (isShuffleOn) 1f else 0.38f,
        animationSpec = MelovishMotion.effectSpring(),
        label = "shuffleAlpha"
    )
    Spacer(
        modifier = modifier.size(26.dp).drawWithCache {
            val stroke = Stroke(width = 2.4f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val w = size.width
            val h = size.height

            val p1 = Path().apply {
                moveTo(w * 0.18f, h * 0.28f)
                lineTo(w * 0.36f, h * 0.28f)
                lineTo(w * 0.64f, h * 0.72f)
                lineTo(w * 0.82f, h * 0.72f)
            }
            val a1 = Path().apply {
                moveTo(w * 0.68f, h * 0.60f)
                lineTo(w * 0.84f, h * 0.72f)
                lineTo(w * 0.68f, h * 0.84f)
            }
            val p2 = Path().apply {
                moveTo(w * 0.18f, h * 0.72f)
                lineTo(w * 0.36f, h * 0.72f)
                lineTo(w * 0.46f, h * 0.56f)
            }
            val p2b = Path().apply {
                moveTo(w * 0.54f, h * 0.44f)
                lineTo(w * 0.64f, h * 0.28f)
                lineTo(w * 0.82f, h * 0.28f)
            }
            val a2 = Path().apply {
                moveTo(w * 0.68f, h * 0.16f)
                lineTo(w * 0.84f, h * 0.28f)
                lineTo(w * 0.68f, h * 0.40f)
            }
            onDrawBehind {
                val color = tint.copy(alpha = alphaState.value)
                drawPath(p1, color, style = stroke)
                drawPath(a1, color, style = stroke)
                drawPath(p2, color, style = stroke)
                drawPath(p2b, color, style = stroke)
                drawPath(a2, color, style = stroke)
            }
        }
    )
}

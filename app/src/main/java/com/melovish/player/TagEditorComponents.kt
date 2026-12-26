package com.melovish.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Hoisted shapes & brushes (zero per-recomposition allocations)
private val TagSheetShapeTop28 = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val TagDialogShape28 = RoundedCornerShape(28.dp)
private val TagBtnShape20 = RoundedCornerShape(20.dp)
private val TagCardShape16 = RoundedCornerShape(16.dp)
private val TagFieldShape14 = RoundedCornerShape(14.dp)
private val TagChipShape12 = RoundedCornerShape(12.dp)
private val TagBandShape10 = RoundedCornerShape(10.dp)
private val TagPillShape8 = RoundedCornerShape(8.dp)
private val TagHandleShape3 = RoundedCornerShape(3.dp)

private val WheelTopFadeBrush = Brush.verticalGradient(listOf(Color.White, Color.Transparent))
private val WheelBottomFadeBrush = Brush.verticalGradient(listOf(Color.Transparent, Color.White))

private val tagHeaderDateFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("EEE, MMM dd", Locale.ENGLISH)
}

private val tagFullDateFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
}

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.preScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.preScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return try {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap && !bitmap.isRecycled) {
            try { bitmap.recycle() } catch (_: Exception) {}
        }
        rotated
    } catch (_: Exception) {
        bitmap
    }
}

private fun pruneStaleCroppedCovers(cacheDir: File) {
    try {
        val cutoffMs = System.currentTimeMillis() - (24L * 60L * 60L * 1000L)
        cacheDir.listFiles { file ->
            file.isFile && file.name.startsWith("cropped_cover_") && file.name.endsWith(".jpg")
        }?.forEach { file ->
            if (file.lastModified() < cutoffMs) {
                try { file.delete() } catch (_: Exception) {}
            }
        }
    } catch (_: Exception) {}
}

// =========================================================================
// 1. IN-APP 1:1 SQUARE ALBUM ART CROPPER DIALOG (EXIF + OOM-Safe + 120Hz Draw-Phase)
// =========================================================================

@Composable
fun SquareAlbumArtCropperDialog(
    sourceUri: Uri,
    accentColor: Color,
    onCropped: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var sourceBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var decodeFailed by remember(sourceUri) { mutableStateOf(false) }
    var isSaving by remember(sourceUri) { mutableStateOf(false) }
    val isDisposedRef = remember(sourceUri) { booleanArrayOf(false) }

    LaunchedEffect(sourceUri) {
        val decoded = withContext(Dispatchers.IO) {
            try {
                // Read EXIF orientation so portrait/camera photos aren't rotated sideways
                val orientation = try {
                    context.contentResolver.openInputStream(sourceUri)?.use { exifStream ->
                        ExifInterface(exifStream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL
                } catch (_: Exception) {
                    ExifInterface.ORIENTATION_NORMAL
                }

                // Pass 1: Bounds only (zero pixel allocation)
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }

                val maxDim = 1600
                var inSample = 1
                if (boundsOpts.outWidth > 0 && boundsOpts.outHeight > 0) {
                    while ((boundsOpts.outWidth / (inSample * 2)) >= maxDim ||
                        (boundsOpts.outHeight / (inSample * 2)) >= maxDim
                    ) {
                        inSample *= 2
                    }
                }

                // Pass 2: Safe downsampled decode + EXIF rotation
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = inSample.coerceAtLeast(1)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBmp = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
                if (rawBmp != null) applyExifOrientation(rawBmp, orientation) else null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (BuildConfig.DEBUG) e.printStackTrace()
                null
            }
        }
        if (decoded != null) {
            if (isDisposedRef[0]) {
                if (!decoded.isRecycled) try { decoded.recycle() } catch (_: Exception) {}
            } else {
                sourceBitmap = decoded
            }
        } else {
            decodeFailed = true
            Toast.makeText(context, "Could not load selected image", Toast.LENGTH_SHORT).show()
            onDismiss()
        }
    }

    DisposableEffect(sourceBitmap) {
        val toRecycle = sourceBitmap
        onDispose {
            isDisposedRef[0] = true
            if (toRecycle != null && !toRecycle.isRecycled && !isSaving) {
                try { toRecycle.recycle() } catch (_: Exception) {}
            }
        }
    }

    if (decodeFailed) return

    if (sourceBitmap == null) {
        Dialog(onDismissRequest = onDismiss) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(TagCardShape16)
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                Text("Loading...", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }

    val bmp = sourceBitmap!!
    if (bmp.isRecycled) return

    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
    // Un-delegated states read only inside draw phase -> zero recompositions during 120Hz/165Hz+ pinch/pan
    val scaleState = remember(bmp) { mutableFloatStateOf(1.0f) }
    val offsetState = remember(bmp) { mutableStateOf(Offset.Zero) }
    // [0] = viewportWidth, [1] = viewportHeight, [2] = shiftUpPx (mutated without triggering recomposition)
    val viewportMetrics = remember { floatArrayOf(1f, 1f, 0f) }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060913))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Crop Album Artwork",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Box(
                    modifier = Modifier
                        .clip(TagPillShape8)
                        .background(accentColor.copy(alpha = 0.20f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "1:1 Square Preset",
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
            ) {
                val vpWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val vpHeight = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val boxSizePx = min(vpWidth, vpHeight) * 0.86f
                val naturalTopGap = (vpHeight - boxSizePx) / 2f
                val shiftUp = (naturalTopGap * 0.50f).coerceAtLeast(0f)

                viewportMetrics[0] = vpWidth
                viewportMetrics[1] = vpHeight
                viewportMetrics[2] = shiftUp

                val cropRect = remember(vpWidth, vpHeight, boxSizePx, shiftUp) {
                    Rect(
                        left = (vpWidth - boxSizePx) / 2f,
                        top = naturalTopGap - shiftUp,
                        right = (vpWidth + boxSizePx) / 2f,
                        bottom = (naturalTopGap - shiftUp) + boxSizePx
                    )
                }
                val cropPath = remember(cropRect) {
                    Path().apply { addRect(cropRect) }
                }

                val initialScale = remember(bmp.width, bmp.height, boxSizePx) {
                    max(boxSizePx / bmp.width.toFloat(), boxSizePx / bmp.height.toFloat())
                }

                LaunchedEffect(initialScale) {
                    if (scaleState.floatValue < initialScale) {
                        scaleState.floatValue = initialScale
                    }
                }

                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(bmp, initialScale) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scaleState.floatValue = (scaleState.floatValue * zoom)
                                    .coerceIn(initialScale * 0.75f, initialScale * 5.0f)
                                offsetState.value += pan
                            }
                        }
                        .drawWithCache {
                            val bmpWidth = bmp.width.toFloat()
                            val bmpHeight = bmp.height.toFloat()
                            val borderStroke = Stroke(width = 2.dp.toPx())
                            val gridStrokeW = 1.dp.toPx()
                            val gridColor = Color.White.copy(alpha = 0.35f)
                            val maskColor = Color(0xD9000000)
                            val thirdW = cropRect.width / 3f
                            val thirdH = cropRect.height / 3f
                            val cropTopLeft = Offset(cropRect.left, cropRect.top)
                            val cropSize = Size(cropRect.width, cropRect.height)

                            onDrawBehind {
                                val currentScale = scaleState.floatValue
                                val currentOffset = offsetState.value
                                val scaledW = bmpWidth * currentScale
                                val scaledH = bmpHeight * currentScale

                                val drawLeft = (size.width - scaledW) / 2f + currentOffset.x
                                val drawTop = (size.height - scaledH) / 2f - shiftUp + currentOffset.y

                                drawImage(
                                    image = imageBitmap,
                                    dstOffset = IntOffset(drawLeft.roundToInt(), drawTop.roundToInt()),
                                    dstSize = IntSize(scaledW.roundToInt().coerceAtLeast(1), scaledH.roundToInt().coerceAtLeast(1))
                                )

                                clipPath(cropPath, clipOp = ClipOp.Difference) {
                                    drawRect(maskColor)
                                }

                                drawRect(
                                    color = Color.White,
                                    topLeft = cropTopLeft,
                                    size = cropSize,
                                    style = borderStroke
                                )

                                for (i in 1..2) {
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(cropRect.left + i * thirdW, cropRect.top),
                                        end = Offset(cropRect.left + i * thirdW, cropRect.bottom),
                                        strokeWidth = gridStrokeW
                                    )
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(cropRect.left, cropRect.top + i * thirdH),
                                        end = Offset(cropRect.right, cropRect.top + i * thirdH),
                                        strokeWidth = gridStrokeW
                                    )
                                }
                            }
                        }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 64.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x28FFFFFF)),
                        shape = TagFieldShape14,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text("Cancel", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        enabled = !isSaving,
                        onClick = {
                            if (isSaving || bmp.isRecycled) return@Button
                            isSaving = true

                            val bmpWidth = bmp.width.toFloat()
                            val bmpHeight = bmp.height.toFloat()
                            val viewportW = viewportMetrics[0]
                            val viewportH = viewportMetrics[1]
                            val shiftUp = viewportMetrics[2]
                            val boxSize = min(viewportW, viewportH) * 0.86f
                            val naturalTopGap = (viewportH - boxSize) / 2f

                            val cropLeft = (viewportW - boxSize) / 2f
                            val cropTop = naturalTopGap - shiftUp

                            val safeScale = scaleState.floatValue.coerceAtLeast(0.01f)
                            val curOffset = offsetState.value
                            val scaledW = bmpWidth * safeScale
                            val scaledH = bmpHeight * safeScale

                            val drawLeft = (viewportW - scaledW) / 2f + curOffset.x
                            val drawTop = (viewportH - scaledH) / 2f - shiftUp + curOffset.y

                            val relLeft = (cropLeft - drawLeft) / safeScale
                            val relTop = (cropTop - drawTop) / safeScale
                            val relSize = boxSize / safeScale

                            val x = relLeft.roundToInt().coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
                            val y = relTop.roundToInt().coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
                            val maxW = (bmp.width - x).coerceAtLeast(1)
                            val maxH = (bmp.height - y).coerceAtLeast(1)
                            val width = relSize.roundToInt().coerceIn(1, maxW)
                            val height = relSize.roundToInt().coerceIn(1, maxH)

                            val appContext = context.applicationContext
                            coroutineScope.launch {
                                val croppedUri = withContext(Dispatchers.IO) {
                                    var croppedBmp: Bitmap? = null
                                    var finalBmp: Bitmap? = null
                                    try {
                                        pruneStaleCroppedCovers(appContext.cacheDir)
                                        croppedBmp = Bitmap.createBitmap(bmp, x, y, width, height)
                                        finalBmp = if (croppedBmp.width > 1024 || croppedBmp.height > 1024) {
                                            Bitmap.createScaledBitmap(croppedBmp, 1024, 1024, true)
                                        } else {
                                            croppedBmp
                                        }
                                        val outputFile = File(
                                            appContext.cacheDir,
                                            "cropped_cover_${System.currentTimeMillis()}.jpg"
                                        )
                                        FileOutputStream(outputFile).use { out ->
                                            finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                                        }
                                        Uri.fromFile(outputFile)
                                    } catch (e: Exception) {
                                        if (e is CancellationException) throw e
                                        if (BuildConfig.DEBUG) e.printStackTrace()
                                        null
                                    } finally {
                                        if (finalBmp != null && finalBmp !== croppedBmp && !finalBmp.isRecycled) {
                                            try { finalBmp.recycle() } catch (_: Exception) {}
                                        }
                                        if (croppedBmp != null && croppedBmp !== bmp && !croppedBmp.isRecycled) {
                                            try { croppedBmp.recycle() } catch (_: Exception) {}
                                        }
                                        if (isDisposedRef[0] && !bmp.isRecycled) {
                                            try { bmp.recycle() } catch (_: Exception) {}
                                        }
                                    }
                                }
                                isSaving = false
                                if (croppedUri != null) {
                                    onCropped(croppedUri)
                                } else {
                                    Toast.makeText(context, "Could not save cropped artwork", Toast.LENGTH_SHORT).show()
                                }
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = TagFieldShape14,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (isSaving) "Saving..." else "Crop & Apply",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// 2. WHEEL ROLLER CODE-LOCK DATE PICKER
// =========================================================================

@Composable
fun WheelRollerDatePickerDialog(
    initialDateMillis: Long,
    onDateSelected: (year: Int, month: Int, day: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val blurTracker = LocalModalBlurTracker.current
    val blurToken = remember(blurTracker) { blurTracker?.allocateId() ?: -1 }
    DisposableEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) blurTracker.update(blurToken, 1f)
        onDispose {
            if (blurTracker != null && blurToken != -1) blurTracker.remove(blurToken)
        }
    }

    val initialCal = remember(initialDateMillis) {
        Calendar.getInstance().apply {
            if (initialDateMillis > 0L) timeInMillis = initialDateMillis
        }
    }

    var selectedYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }

    val daysInMonth by remember {
        derivedStateOf {
            val c = Calendar.getInstance().apply {
                set(Calendar.YEAR, selectedYear)
                set(Calendar.MONTH, selectedMonth)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            c.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
    }

    LaunchedEffect(daysInMonth) {
        if (selectedDay > daysInMonth) selectedDay = daysInMonth
    }

    val headerDayOfWeek = remember(selectedYear, selectedMonth, selectedDay) {
        val c = Calendar.getInstance().apply {
            set(Calendar.YEAR, selectedYear)
            set(Calendar.MONTH, selectedMonth)
            set(Calendar.DAY_OF_MONTH, selectedDay)
        }
        tagHeaderDateFormatter.get()?.format(c.time) ?: ""
    }

    val dayLabels = remember(daysInMonth) { (1..daysInMonth).map { it.toString() } }
    val monthNames = remember {
        listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
    }
    val yearsList = remember { (1950..2040).toList() }
    val yearLabels = remember { yearsList.map { it.toString() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .shadow(16.dp, TagCardShape16)
                .clip(TagCardShape16)
                .background(Color.White)
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2E7D32))
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Text(
                    text = selectedYear.toString(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = headerDayOfWeek,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(TagBandShape10)
                        .background(Color(0x15000000))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TumblerWheelColumn(
                        items = dayLabels,
                        selectedIndex = (selectedDay - 1).coerceAtLeast(0),
                        modifier = Modifier.weight(1f),
                        onItemSelected = { index -> selectedDay = index + 1 }
                    )

                    TumblerWheelColumn(
                        items = monthNames,
                        selectedIndex = selectedMonth,
                        modifier = Modifier.weight(1.6f),
                        onItemSelected = { index -> selectedMonth = index }
                    )

                    TumblerWheelColumn(
                        items = yearLabels,
                        selectedIndex = yearsList.indexOf(selectedYear).coerceAtLeast(0),
                        modifier = Modifier.weight(1.2f),
                        onItemSelected = { index -> selectedYear = yearsList[index] }
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(55.dp)
                        .background(WheelTopFadeBrush)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(55.dp)
                        .background(WheelBottomFadeBrush)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CANCEL",
                    color = Color(0xFF2E7D32),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "OK",
                    color = Color(0xFF2E7D32),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            onDateSelected(selectedYear, selectedMonth, selectedDay)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun TumblerWheelColumn(
    items: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onItemSelected: (Int) -> Unit
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val halfRowHeightPx = remember(density) { with(density) { 22.dp.roundToPx() } }

    val currentCenteredIndex by remember(items.size, halfRowHeightPx) {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            val lastIdx = (items.size - 1).coerceAtLeast(0)
            if (offset > halfRowHeightPx) (first + 1).coerceIn(0, lastIdx) else first.coerceIn(0, lastIdx)
        }
    }

    LaunchedEffect(currentCenteredIndex) {
        if (currentCenteredIndex in items.indices && currentCenteredIndex != selectedIndex) {
            onItemSelected(currentCenteredIndex)
            try {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            } catch (_: Exception) {}
        }
    }

    // Settle-snap smoothly only after finger scroll stops (never fights active drag)
    LaunchedEffect(listState.isScrollInProgress, selectedIndex) {
        if (!listState.isScrollInProgress) {
            val target = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            if (listState.firstVisibleItemIndex != target || listState.firstVisibleItemScrollOffset != 0) {
                listState.animateScrollToItem(target)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.height(180.dp),
        contentPadding = PaddingValues(vertical = 68.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(items, key = { idx, item -> "${idx}_$item" }) { index, item ->
            val isSelected = index == currentCenteredIndex
            Text(
                text = item,
                fontSize = if (isSelected) 18.sp else 15.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) Color(0xFF212121) else Color(0xFF9E9E9E),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clickable {
                        coroutineScope.launch { listState.animateScrollToItem(index) }
                    }
                    .padding(vertical = 10.dp)
            )
        }
    }
}

// =========================================================================
// 3. MATERIAL DESIGN ANALOG CLOCK TIME PICKER
// =========================================================================

enum class ClockSelectionMode {
    HOUR, MINUTE
}

@Composable
fun MaterialAnalogClockPickerDialog(
    initialTimeMillis: Long,
    onTimeSelected: (hourOfDay: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val blurTracker = LocalModalBlurTracker.current
    val blurToken = remember(blurTracker) { blurTracker?.allocateId() ?: -1 }
    DisposableEffect(blurTracker, blurToken) {
        if (blurTracker != null && blurToken != -1) blurTracker.update(blurToken, 1f)
        onDispose {
            if (blurTracker != null && blurToken != -1) blurTracker.remove(blurToken)
        }
    }

    val initialCal = remember(initialTimeMillis) {
        Calendar.getInstance().apply {
            if (initialTimeMillis > 0L) timeInMillis = initialTimeMillis
        }
    }

    var isAm by remember { mutableStateOf(initialCal.get(Calendar.AM_PM) == Calendar.AM) }
    var selectedHour12 by remember {
        val h = initialCal.get(Calendar.HOUR)
        mutableIntStateOf(if (h == 0) 12 else h)
    }
    var selectedMinute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var clockMode by remember { mutableStateOf(ClockSelectionMode.HOUR) }

    val view = LocalView.current
    val accent = Color(0xFF6750A4)
    val clockFaceBg = Color(0xFFECE6F0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .shadow(16.dp, TagDialogShape28)
                .clip(TagDialogShape28)
                .background(Color.White)
                .clickable(enabled = false) {}
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Select time",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF49454F),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp, 80.dp)
                        .clip(TagChipShape12)
                        .background(if (clockMode == ClockSelectionMode.HOUR) accent.copy(alpha = 0.22f) else Color(0xFFF3EDF7))
                        .border(
                            2.dp,
                            if (clockMode == ClockSelectionMode.HOUR) accent else Color.Transparent,
                            TagChipShape12
                        )
                        .clickable { clockMode = ClockSelectionMode.HOUR },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedHour12 < 10) "0$selectedHour12" else "$selectedHour12",
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (clockMode == ClockSelectionMode.HOUR) accent else Color(0xFF1D1B20)
                    )
                }

                Text(
                    text = ":",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1D1B20),
                    modifier = Modifier.padding(horizontal = 10.dp)
                )

                Box(
                    modifier = Modifier
                        .size(96.dp, 80.dp)
                        .clip(TagChipShape12)
                        .background(if (clockMode == ClockSelectionMode.MINUTE) accent.copy(alpha = 0.22f) else Color(0xFFF3EDF7))
                        .border(
                            2.dp,
                            if (clockMode == ClockSelectionMode.MINUTE) accent else Color.Transparent,
                            TagChipShape12
                        )
                        .clickable { clockMode = ClockSelectionMode.MINUTE },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (selectedMinute < 10) "0$selectedMinute" else "$selectedMinute",
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (clockMode == ClockSelectionMode.MINUTE) accent else Color(0xFF1D1B20)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .clip(TagPillShape8)
                        .border(1.dp, Color(0xFFCAC4D0), TagPillShape8)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp, 39.dp)
                            .background(if (isAm) accent.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { isAm = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "AM",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isAm) accent else Color(0xFF49454F)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp, 1.dp)
                            .background(Color(0xFFCAC4D0))
                    )
                    Box(
                        modifier = Modifier
                            .size(52.dp, 39.dp)
                            .background(if (!isAm) accent.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { isAm = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PM",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (!isAm) accent else Color(0xFF49454F)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Box(
                modifier = Modifier
                    .size(256.dp)
                    .clip(CircleShape)
                    .background(clockFaceBg),
                contentAlignment = Alignment.Center
            ) {
                AnalogClockDial(
                    mode = clockMode,
                    selectedHour12 = selectedHour12,
                    selectedMinute = selectedMinute,
                    accentColor = accent,
                    onHourChanged = { h ->
                        if (selectedHour12 != h) {
                            selectedHour12 = h
                            try { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } catch (_: Exception) {}
                        }
                    },
                    onMinuteChanged = { m ->
                        if (selectedMinute != m) {
                            selectedMinute = m
                            try { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } catch (_: Exception) {}
                        }
                    },
                    onHourConfirmed = {
                        clockMode = ClockSelectionMode.MINUTE
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cancel",
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Button(
                    onClick = {
                        val finalHour24 = when {
                            isAm && selectedHour12 == 12 -> 0
                            !isAm && selectedHour12 < 12 -> selectedHour12 + 12
                            else -> selectedHour12
                        }
                        onTimeSelected(finalHour24, selectedMinute)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = TagBtnShape20
                ) {
                    Text("OK", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AnalogClockDial(
    mode: ClockSelectionMode,
    selectedHour12: Int,
    selectedMinute: Int,
    accentColor: Color,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit,
    onHourConfirmed: () -> Unit
) {
    val density = LocalDensity.current
    val latestOnHourChanged by rememberUpdatedState(onHourChanged)
    val latestOnMinuteChanged by rememberUpdatedState(onMinuteChanged)
    val latestOnHourConfirmed by rememberUpdatedState(onHourConfirmed)
    val hourLabels = remember { (1..12).map { it.toString() } }
    val minuteLabels = remember {
        (1..12).map { i ->
            val min = (i * 5) % 60
            if (min < 10) "0$min" else "$min"
        }
    }
    val offsetDistance = remember(density) { with(density) { 92.dp.toPx() } }
    val labelOffsets = remember(offsetDistance) {
        Array(12) { idx ->
            val angleDeg = (idx + 1) * 30f
            val rad = (angleDeg - 90f) * (PI.toFloat() / 180f)
            Offset(offsetDistance * cos(rad), offsetDistance * sin(rad))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(mode) {
                    detectTapGestures { offset ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val dx = offset.x - center.x
                        val dy = offset.y - center.y
                        var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (angleDeg < 0f) angleDeg += 360f

                        if (mode == ClockSelectionMode.HOUR) {
                            var h = (angleDeg / 30f).roundToInt()
                            if (h == 0) h = 12
                            if (h > 12) h = 12
                            latestOnHourChanged(h)
                            latestOnHourConfirmed()
                        } else {
                            var m = (angleDeg / 6f).roundToInt()
                            if (m >= 60) m = 0
                            latestOnMinuteChanged(m)
                        }
                    }
                }
                .pointerInput(mode) {
                    detectDragGestures(
                        onDragEnd = {
                            if (mode == ClockSelectionMode.HOUR) latestOnHourConfirmed()
                        }
                    ) { change, _ ->
                        change.consume()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val dx = change.position.x - center.x
                        val dy = change.position.y - center.y
                        var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (angleDeg < 0f) angleDeg += 360f

                        if (mode == ClockSelectionMode.HOUR) {
                            var h = (angleDeg / 30f).roundToInt()
                            if (h == 0) h = 12
                            if (h > 12) h = 12
                            latestOnHourChanged(h)
                        } else {
                            var m = (angleDeg / 6f).roundToInt()
                            if (m >= 60) m = 0
                            latestOnMinuteChanged(m)
                        }
                    }
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.width / 2f
            val pointerLength = radius * 0.72f

            val activeAngleDeg = if (mode == ClockSelectionMode.HOUR) {
                (selectedHour12 % 12) * 30f
            } else {
                selectedMinute * 6f
            }
            val rad = (activeAngleDeg - 90f) * (PI.toFloat() / 180f)
            val handThumb = Offset(center.x + (pointerLength * cos(rad)), center.y + (pointerLength * sin(rad)))

            drawCircle(color = accentColor, radius = 5.dp.toPx(), center = center)

            drawLine(
                color = accentColor,
                start = center,
                end = handThumb,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawCircle(
                color = accentColor,
                radius = 18.dp.toPx(),
                center = handThumb
            )
        }

        for (i in 1..12) {
            val textToDisplay = if (mode == ClockSelectionMode.HOUR) hourLabels[i - 1] else minuteLabels[i - 1]
            val isSelected = if (mode == ClockSelectionMode.HOUR) {
                selectedHour12 == i
            } else {
                selectedMinute == (i * 5) % 60
            }
            val pos = labelOffsets[i - 1]

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = textToDisplay,
                    fontSize = if (mode == ClockSelectionMode.HOUR) 15.sp else 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) Color.White else Color(0xFF1D1B20),
                    modifier = Modifier.graphicsLayer {
                        translationX = pos.x
                        translationY = pos.y
                    }
                )
            }
        }
    }
}

// =========================================================================
// 4. COMPLETE TAG EDITOR DIALOG (AnimatedSheetContainer + Live 1:1 Blur)
// =========================================================================

@UnstableApi
@Composable
fun TagEditorDialog(
    manager: MusicManager,
    song: Song,
    onDismiss: () -> Unit
) {
    val isDark = manager.isDarkMode
    val textColor = manager.getCurrentTextColor()
    val dialogBg = manager.getCurrentDialogColor()
    val cardBg = manager.getCurrentSurfaceColor()
    val glassBorderBrush = manager.getGlassBorderBrush()
    val accent = manager.accentColor

    var title by remember(song.id) { mutableStateOf(song.title) }
    var artist by remember(song.id) { mutableStateOf(song.artist) }
    var album by remember(song.id) { mutableStateOf(song.album) }

    val parsedInitialDate = remember(song.id, song.releaseDate) {
        val parsed = song.releaseDate.toLongOrNull()
        if (parsed != null && parsed > 0L) {
            if (parsed < 10_000_000_000L) parsed * 1000L else parsed
        } else {
            null
        }
    }
    var dateMillis by remember(song.id) {
        mutableLongStateOf(parsedInitialDate ?: System.currentTimeMillis())
    }

    LaunchedEffect(song.id, song.path, parsedInitialDate) {
        if (parsedInitialDate == null && song.path.isNotBlank()) {
            val fileMod = withContext(Dispatchers.IO) {
                try {
                    val f = File(song.path)
                    if (f.exists() && f.lastModified() > 0L) f.lastModified() else null
                } catch (_: Exception) {
                    null
                }
            }
            if (fileMod != null) {
                dateMillis = fileMod
            }
        }
    }

    var selectedCoverUri by remember(song.id) { mutableStateOf<Uri?>(null) }
    var rawPickedUriForCrop by remember(song.id) { mutableStateOf<Uri?>(null) }

    var showWheelDatePicker by remember { mutableStateOf(false) }
    var showAnalogClockPicker by remember { mutableStateOf(false) }

    val tagEditorFormScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    val innerBlurTracker = remember { ModalBlurTracker() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            rawPickedUriForCrop = uri
        }
    }

    val formattedDateString = remember(dateMillis) {
        tagFullDateFormatter.get()?.format(dateMillis) ?: ""
    }

    var albumArtBitmap by remember(song.id, selectedCoverUri) {
        mutableStateOf(manager.getCachedAlbumArt(song.id))
    }
    LaunchedEffect(song.id, selectedCoverUri) {
        if (selectedCoverUri == null &&
            !manager.hasConfirmedNoAlbumArt(song.id) &&
            (albumArtBitmap == null || albumArtBitmap?.isRecycled == true)
        ) {
            albumArtBitmap = manager.loadAlbumArtAsync(song)
        }
    }
    val safeArtBmp = albumArtBitmap?.takeIf { !it.isRecycled }

    val isAnyTagEditorSubDialogOpen = rawPickedUriForCrop != null || showWheelDatePicker || showAnalogClockPicker

    BackHandler(enabled = isAnyTagEditorSubDialogOpen) {
        when {
            rawPickedUriForCrop != null -> rawPickedUriForCrop = null
            showWheelDatePicker -> showWheelDatePicker = false
            showAnalogClockPicker -> showAnalogClockPicker = false
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = textColor,
        unfocusedTextColor = textColor,
        focusedContainerColor = cardBg,
        unfocusedContainerColor = cardBg,
        focusedBorderColor = accent,
        unfocusedBorderColor = accent.copy(alpha = 0.75f),
        cursorColor = accent,
        focusedLabelColor = accent,
        unfocusedLabelColor = accent
    )

    Box(modifier = Modifier.fillMaxSize()) {
        ModalBlurHostBox(
            tracker = innerBlurTracker,
            hasFallbackModal = isAnyTagEditorSubDialogOpen,
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedSheetContainer(
                manager = manager,
                dragToDismissEnabled = !isAnyTagEditorSubDialogOpen,
                onDismiss = { if (!isAnyTagEditorSubDialogOpen) onDismiss() }
            ) { dismissSheet ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                        .imePadding()
                        .navigationBarsPadding()
                        .clip(TagSheetShapeTop28)
                        .background(dialogBg)
                        .border(1.2.dp, glassBorderBrush, TagSheetShapeTop28)
                        .padding(22.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(tagEditorFormScrollState)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 10.dp)
                                .width(42.dp)
                                .height(4.5.dp)
                                .clip(TagHandleShape3)
                                .background(Color(0xFF64748B).copy(alpha = 0.45f))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Audio Tag Editor",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = textColor
                                )
                                Text(
                                    text = "Direct storage file tag modification",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color(0x22FFFFFF) else Color(0xFFF1F5F9))
                                    .bounceClick {
                                        manager.triggerHapticFeedback(false)
                                        dismissSheet()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✕", fontSize = 14.sp, color = textColor, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .shadow(6.dp, TagCardShape16)
                                    .clip(TagCardShape16)
                                    .background(Color(0xFF0F172A))
                                    .border(1.5.dp, accent.copy(alpha = 0.6f), TagCardShape16)
                                    .clickable {
                                        manager.triggerHapticFeedback(false)
                                        photoPickerLauncher.launch("image/*")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selectedCoverUri != null) {
                                    AsyncImage(
                                        model = selectedCoverUri,
                                        contentDescription = "New Cover",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (safeArtBmp != null) {
                                    Image(
                                        bitmap = safeArtBmp.asImageBitmap(),
                                        contentDescription = "Cover",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text("🎵", fontSize = 36.sp)
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Color(0x99000000))
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("📷 Crop 1:1", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Format: ${song.audioFormat} • ${formatFileSize(song.size)}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = song.folderName.ifBlank { "Storage" },
                                    fontSize = 11.sp,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Song Title") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = TagFieldShape14,
                            singleLine = true,
                            colors = fieldColors
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = artist,
                            onValueChange = { artist = it },
                            label = { Text("Artist") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = TagFieldShape14,
                            singleLine = true,
                            colors = fieldColors
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = album,
                            onValueChange = { album = it },
                            label = { Text("Album") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = TagFieldShape14,
                            singleLine = true,
                            colors = fieldColors
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "Created Date and Time",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TagFieldShape14)
                                .background(cardBg)
                                .border(1.2.dp, accent.copy(alpha = 0.75f), TagFieldShape14)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formattedDateString,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textColor
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        showWheelDatePicker = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                                    shape = TagPillShape8,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp).pressScale()
                                ) {
                                    Text("📅 Date", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }

                                Button(
                                    onClick = {
                                        manager.triggerHapticFeedback(false)
                                        showAnalogClockPicker = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6750A4)),
                                    shape = TagPillShape8,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(34.dp).pressScale()
                                ) {
                                    Text("⏰ Time", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(28.dp))

                        Button(
                            onClick = {
                                manager.triggerHapticFeedback(true)
                                manager.requestFileWritePermissionAndSave(
                                    song = song,
                                    newTitle = title.trim(),
                                    newArtist = artist.trim(),
                                    newAlbum = album.trim(),
                                    newDate = dateMillis.toString(),
                                    customCoverUri = selectedCoverUri
                                )
                                dismissSheet()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .pressScale(),
                            shape = TagFieldShape14,
                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                        ) {
                            Text(
                                text = "Save Changes to File",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalModalBlurTracker provides innerBlurTracker) {
            if (rawPickedUriForCrop != null) {
                SquareAlbumArtCropperDialog(
                    sourceUri = rawPickedUriForCrop!!,
                    accentColor = accent,
                    onCropped = { croppedFileUri ->
                        selectedCoverUri = croppedFileUri
                        rawPickedUriForCrop = null
                    },
                    onDismiss = { rawPickedUriForCrop = null }
                )
            }

            if (showWheelDatePicker) {
                WheelRollerDatePickerDialog(
                    initialDateMillis = dateMillis,
                    onDateSelected = { y, m, d ->
                        val c = Calendar.getInstance().apply {
                            timeInMillis = dateMillis
                            set(Calendar.YEAR, y)
                            set(Calendar.MONTH, m)
                            set(Calendar.DAY_OF_MONTH, d)
                        }
                        dateMillis = c.timeInMillis
                    },
                    onDismiss = { showWheelDatePicker = false }
                )
            }

            if (showAnalogClockPicker) {
                MaterialAnalogClockPickerDialog(
                    initialTimeMillis = dateMillis,
                    onTimeSelected = { h24, min ->
                        val c = Calendar.getInstance().apply {
                            timeInMillis = dateMillis
                            set(Calendar.HOUR_OF_DAY, h24)
                            set(Calendar.MINUTE, min)
                        }
                        dateMillis = c.timeInMillis
                    },
                    onDismiss = { showAnalogClockPicker = false }
                )
            }
        }
    }
}

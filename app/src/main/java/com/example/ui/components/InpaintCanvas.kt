package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.engine.LocalBitmapEngine
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private data class MaskStroke(
    val points: List<Offset>, // normalized 0..1 coordinates
    val brushSizePx: Float,   // normalized relative to canvas width
    val isEraser: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InpaintCanvas(
    sourceImageUri: String?,
    maskFilePath: String?,
    onPickDeviceImage: () -> Unit,
    onOpenGalleryPicker: () -> Unit,
    onMaskFileUpdated: (String?) -> Unit
) {
    val context = LocalContext.current
    var isEraser by remember { mutableStateOf(false) }
    var brushSize by remember { mutableFloatStateOf(36f) }
    var maskOpacity by remember { mutableFloatStateOf(60f) }
    var invertedMask by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize(768, 768)) }
    var imageAspect by remember { mutableFloatStateOf(1f) }
    var imageDims by remember { mutableStateOf(768 to 768) }
    var renderTrigger by remember { mutableIntStateOf(0) }

    val strokes = remember { mutableStateListOf<MaskStroke>() }
    val activePoints = remember { mutableStateListOf<Offset>() }

    LaunchedEffect(sourceImageUri) {
        if (sourceImageUri == null) return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            LocalBitmapEngine.loadBitmapFromUri(context, sourceImageUri)
        }
        if (bmp != null) {
            imageDims = bmp.width to bmp.height
            imageAspect = (bmp.width.toFloat() / max(1, bmp.height)).coerceIn(0.4f, 2.2f)
        }
    }

    LaunchedEffect(maskFilePath) {
        if (maskFilePath == null) {
            strokes.clear()
            invertedMask = false
        }
    }

    // Bake mask bitmap whenever strokes or inversion change
    LaunchedEffect(renderTrigger, sourceImageUri) {
        if (sourceImageUri == null) return@LaunchedEffect
        if (strokes.isEmpty() && !invertedMask) {
            onMaskFileUpdated(null)
            return@LaunchedEffect
        }
        val path = withContext(Dispatchers.IO) {
            val w = imageDims.first.coerceIn(256, 1024)
            val h = imageDims.second.coerceIn(256, 1024)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            if (invertedMask) {
                canvas.drawColor(android.graphics.Color.argb(255, 99, 102, 241))
            }
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (s in strokes) {
                if (s.points.isEmpty()) continue
                val strokeW = max(4f, s.brushSizePx * w)
                drawPaint.strokeWidth = strokeW
                val eraseMode = if (invertedMask) !s.isEraser else s.isEraser
                if (eraseMode) {
                    drawPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    drawPaint.color = android.graphics.Color.TRANSPARENT
                } else {
                    drawPaint.xfermode = null
                    drawPaint.color = android.graphics.Color.argb(255, 99, 102, 241)
                }
                val p = android.graphics.Path()
                val first = s.points.first()
                p.moveTo(first.x * w, first.y * h)
                if (s.points.size == 1) {
                    p.lineTo(first.x * w + 0.5f, first.y * h + 0.5f)
                } else {
                    for (i in 1 until s.points.size) {
                        p.lineTo(s.points[i].x * w, s.points[i].y * h)
                    }
                }
                canvas.drawPath(p, drawPaint)
            }
            val dir = File(context.filesDir, "masks").apply { mkdirs() }
            val file = File(dir, "inpaint_mask_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file.absolutePath
        }
        onMaskFileUpdated(path)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { isEraser = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!isEraser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (!isEraser) Color.White else MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("inpaint_brush_btn")
            ) {
                Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(14.dp))
                Text(" Paint", style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = { isEraser = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isEraser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isEraser) Color.White else MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("inpaint_eraser_btn")
            ) {
                Text("Erase", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = {
                    if (strokes.isNotEmpty()) {
                        strokes.removeAt(strokes.lastIndex)
                        renderTrigger++
                    }
                },
                enabled = sourceImageUri != null && strokes.isNotEmpty(),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke", modifier = Modifier.size(14.dp))
                Text(" Undo", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = {
                    invertedMask = !invertedMask
                    renderTrigger++
                },
                enabled = sourceImageUri != null,
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Flip, contentDescription = "Invert mask", modifier = Modifier.size(14.dp))
                Text(" Invert", style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
                onClick = {
                    strokes.clear()
                    invertedMask = false
                    renderTrigger++
                },
                enabled = sourceImageUri != null,
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Clear mask", tint = StudioColors.Rose, modifier = Modifier.size(14.dp))
                Text(" Clear", color = StudioColors.Rose, style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Brush", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${brushSize.roundToInt()}px", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                }
                Slider(
                    value = brushSize,
                    onValueChange = { brushSize = it },
                    valueRange = 6f..96f
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opacity", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${maskOpacity.roundToInt()}%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                }
                Slider(
                    value = maskOpacity,
                    onValueChange = { maskOpacity = it },
                    valueRange = 15f..95f
                )
            }
        }

        if (sourceImageUri == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Load a base image to paint an inpainting mask",
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Pick an image from your device or choose an existing creation from your Gallery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPickDeviceImage, shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Pick Photo", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(onClick = onOpenGalleryPicker, shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Gallery", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(imageAspect)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                StudioImage(
                    imageUri = sourceImageUri,
                    contentDescription = "Inpaint base image",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                val normBrush = remember(brushSize, canvasSize) {
                    brushSize / max(1, canvasSize.width).toFloat()
                }
                val maskColor = StudioColors.IndigoBright

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(isEraser, normBrush) {
                            detectTapGestures { offset ->
                                val w = max(1, size.width).toFloat()
                                val h = max(1, size.height).toFloat()
                                val normPt = Offset((offset.x / w).coerceIn(0f, 1f), (offset.y / h).coerceIn(0f, 1f))
                                strokes += MaskStroke(listOf(normPt), normBrush, isEraser)
                                renderTrigger++
                            }
                        }
                        .pointerInput(isEraser, normBrush) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val w = max(1, size.width).toFloat()
                                    val h = max(1, size.height).toFloat()
                                    activePoints.clear()
                                    activePoints += Offset((offset.x / w).coerceIn(0f, 1f), (offset.y / h).coerceIn(0f, 1f))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = max(1, size.width).toFloat()
                                    val h = max(1, size.height).toFloat()
                                    activePoints += Offset(
                                        (change.position.x / w).coerceIn(0f, 1f),
                                        (change.position.y / h).coerceIn(0f, 1f)
                                    )
                                },
                                onDragEnd = {
                                    if (activePoints.isNotEmpty()) {
                                        strokes += MaskStroke(activePoints.toList(), normBrush, isEraser)
                                        activePoints.clear()
                                        renderTrigger++
                                    }
                                },
                                onDragCancel = {
                                    activePoints.clear()
                                }
                            )
                        }
                ) {
                    val alpha = (maskOpacity / 100f).coerceIn(0.1f, 0.95f)
                    if (invertedMask) {
                        drawRect(color = maskColor.copy(alpha = alpha))
                    }
                    val allStrokes = if (activePoints.isNotEmpty()) {
                        strokes + MaskStroke(activePoints.toList(), normBrush, isEraser)
                    } else strokes

                    for (s in allStrokes) {
                        if (s.points.isEmpty()) continue
                        val strokeWidthPx = max(4f, s.brushSizePx * size.width)
                        val eraseVisual = if (invertedMask) !s.isEraser else s.isEraser
                        val path = Path().apply {
                            val p0 = s.points.first()
                            moveTo(p0.x * size.width, p0.y * size.height)
                            if (s.points.size == 1) {
                                lineTo(p0.x * size.width + 0.5f, p0.y * size.height + 0.5f)
                            } else {
                                for (i in 1 until s.points.size) {
                                    lineTo(s.points[i].x * size.width, s.points[i].y * size.height)
                                }
                            }
                        }
                        drawPath(
                            path = path,
                            color = if (eraseVisual) Color.Black.copy(alpha = 0.01f) else maskColor.copy(alpha = alpha),
                            style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            blendMode = if (eraseVisual) BlendMode.Clear else BlendMode.SrcOver
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${imageDims.first}×${imageDims.second}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = Color.White
                    )
                }
            }
        }
    }
}

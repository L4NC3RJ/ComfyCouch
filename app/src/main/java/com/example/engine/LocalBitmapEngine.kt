package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class LocalRenderOutput(
    val fileUri: String,
    val width: Int,
    val height: Int
)

object LocalBitmapEngine {

    fun loadBitmapFromUri(context: Context, uriString: String): Bitmap? {
        return try {
            when {
                uriString.startsWith("drawable://") -> {
                    val name = uriString.removePrefix("drawable://")
                    val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
                    if (resId != 0) BitmapFactory.decodeResource(context.resources, resId) else null
                }
                uriString.startsWith("file://") -> {
                    val path = Uri.parse(uriString).path ?: return null
                    BitmapFactory.decodeFile(path)
                }
                uriString.startsWith("content://") -> {
                    context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
                uriString.startsWith("data:") -> {
                    val base64Part = uriString.substringAfter("base64,", "")
                    if (base64Part.isEmpty()) return null
                    val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
                else -> BitmapFactory.decodeFile(uriString)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun bitmapToPngBytes(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    fun saveGeneratedBitmap(context: Context, bitmap: Bitmap, prefix: String = "gen"): String {
        val dir = File(context.filesDir, "gallery").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return Uri.fromFile(file).toString()
    }

    suspend fun runLocalTxt2ImgSynthesis(
        context: Context,
        prompt: String,
        seed: Long,
        width: Int,
        height: Int
    ): LocalRenderOutput = withContext(Dispatchers.Default) {
        val outW = min(1024, max(256, width))
        val outH = min(1024, max(256, height))
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        var s = abs(seed).takeIf { it > 0L } ?: 1L
        fun nextRand(): Float {
            s = (s * 1664525L + 1013904223L) % 4294967296L
            return s.toFloat() / 4294967296f
        }

        val lower = prompt.lowercase()
        val palette = when {
            Regex("warm|amber|gold|sun|concrete").containsMatchIn(lower) ->
                intArrayOf(0xFF1C1917.toInt(), 0xFF78350F.toInt(), 0xFFD97706.toInt(), 0xFFFDE68A.toInt())
            Regex("forest|fern|botanical|green|sage").containsMatchIn(lower) ->
                intArrayOf(0xFF064E3B.toInt(), 0xFF047857.toInt(), 0xFF34D399.toInt(), 0xFFD1FAE5.toInt())
            else ->
                intArrayOf(0xFF0F172A.toInt(), 0xFF1E293B.toInt(), 0xFF4F46E5.toInt(), 0xFFA5B4FC.toInt())
        }

        val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                intArrayOf(palette[0], palette[1], palette[2]),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), gradPaint)

        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 6) {
            val alpha = ((0.12f + nextRand() * 0.16f) * 255).roundToInt().coerceIn(0, 255)
            orbPaint.color = palette[(i % 2) + 2]
            orbPaint.alpha = alpha
            val cx = nextRand() * outW
            val cy = nextRand() * outH
            val r = (0.18f + nextRand() * 0.35f) * min(outW, outH)
            canvas.drawCircle(cx, cy, r, orbPaint)
        }

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(184, 15, 23, 42)
        }
        val barRect = RectF(24f, outH - 76f, outW - 24f, outH - 24f)
        canvas.drawRoundRect(barRect, 12f, 12f, barPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 232, 240)
            textSize = max(14f, outW * 0.018f)
            isFakeBoldText = true
        }
        canvas.drawText(
            "Local Canvas Preview · Connect ComfyUI in Workstations for GPU rendering",
            40f,
            outH - 44f,
            textPaint
        )

        val uri = saveGeneratedBitmap(context, bitmap, "txt2img")
        LocalRenderOutput(uri, outW, outH)
    }

    suspend fun runLocalUpscale(
        context: Context,
        sourceUri: String,
        factor: Int,
        sharpenStrength: Float = 0.35f
    ): LocalRenderOutput = withContext(Dispatchers.Default) {
        val src = loadBitmapFromUri(context, sourceUri)
            ?: throw IllegalStateException("Could not load source image for upscaling")
        val maxDim = 2048
        val rawW = src.width * factor
        val rawH = src.height * factor
        val scaleDown = min(1f, maxDim.toFloat() / max(rawW, rawH).toFloat())
        val targetW = max(64, (rawW * scaleDown).roundToInt())
        val targetH = max(64, (rawH * scaleDown).roundToInt())

        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        val sharpened = applyUnsharpMask(scaled, sharpenStrength)
        val uri = saveGeneratedBitmap(context, sharpened, "upscale")
        LocalRenderOutput(uri, targetW, targetH)
    }

    suspend fun runLocalImg2ImgPreview(
        context: Context,
        sourceUri: String,
        denoise: Float,
        prompt: String,
        width: Int,
        height: Int
    ): LocalRenderOutput = withContext(Dispatchers.Default) {
        val src = loadBitmapFromUri(context, sourceUri)
            ?: throw IllegalStateException("Could not load source image for Img2Img")
        val outW = min(1024, max(256, width))
        val outH = min(1024, max(256, height))

        val outBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBmp)

        val scale = max(outW.toFloat() / src.width, outH.toFloat() / src.height)
        val drawW = src.width * scale
        val drawH = src.height * scale
        val dx = (outW - drawW) / 2f
        val dy = (outH - drawH) / 2f

        val contrast = 1f + denoise * 0.18f
        val sat = 1f + denoise * 0.24f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val cm = ColorMatrix().apply { setSaturation(sat) }
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, null, RectF(dx, dy, dx + drawW, dy + drawH), paint)

        val lower = prompt.lowercase()
        val warmBias = Regex("warm|sun|amber|gold|tungsten").containsMatchIn(lower)
        val coolBias = Regex("blue|night|alpine|twilight|indigo|cold").containsMatchIn(lower)
        if (warmBias || coolBias) {
            val tintPaint = Paint().apply {
                color = if (warmBias) 0xFFD97706.toInt() else 0xFF3B82F6.toInt()
                alpha = (min(0.28f, denoise * 0.35f) * 255).roundToInt()
            }
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), tintPaint)
        }

        val sharpened = applyUnsharpMask(outBmp, 0.22f)
        val uri = saveGeneratedBitmap(context, sharpened, "img2img")
        LocalRenderOutput(uri, outW, outH)
    }

    suspend fun runLocalInpaintComposite(
        context: Context,
        sourceUri: String,
        maskPath: String,
        denoise: Float,
        prompt: String
    ): LocalRenderOutput = withContext(Dispatchers.Default) {
        val src = loadBitmapFromUri(context, sourceUri)
            ?: throw IllegalStateException("Could not load base image for Inpaint")
        val mask = loadBitmapFromUri(context, maskPath)
            ?: throw IllegalStateException("Could not load painted mask")

        val w = src.width
        val h = src.height
        val result = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        // Create softened + tinted patch masked by user brush strokes
        val downScale = max(1, (2 + denoise * 6).roundToInt())
        val tiny = Bitmap.createScaledBitmap(src, max(16, w / downScale), max(16, h / downScale), true)
        val blurred = Bitmap.createScaledBitmap(tiny, w, h, true)

        val patch = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pCanvas = Canvas(patch)
        pCanvas.drawBitmap(blurred, 0f, 0f, null)

        val lower = prompt.lowercase()
        val accentColor = when {
            Regex("gold|amber|warm|light").containsMatchIn(lower) -> Color.argb(85, 245, 158, 11)
            Regex("green|fern|forest|olive").containsMatchIn(lower) -> Color.argb(75, 16, 185, 129)
            else -> Color.argb(70, 99, 102, 241)
        }
        pCanvas.drawColor(accentColor)

        val maskScaled = if (mask.width != w || mask.height != h) {
            Bitmap.createScaledBitmap(mask, w, h, true)
        } else {
            mask
        }
        val dstInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        pCanvas.drawBitmap(maskScaled, 0f, 0f, dstInPaint)

        canvas.drawBitmap(patch, 0f, 0f, null)
        val uri = saveGeneratedBitmap(context, result, "inpaint")
        LocalRenderOutput(uri, w, h)
    }

    private fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        if (amount <= 0.01f) return source
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3) return source

        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val factor = min(1.5f, max(0.05f, amount))

        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                val idx = rowOffset + x
                val c = pixels[idx]
                val up = pixels[idx - w]
                val down = pixels[idx + w]
                val left = pixels[idx - 1]
                val right = pixels[idx + 1]

                val a = (c ushr 24) and 0xFF
                val r0 = (c ushr 16) and 0xFF
                val g0 = (c ushr 8) and 0xFF
                val b0 = c and 0xFF

                val rSharp = r0 * 5 - ((up ushr 16) and 0xFF) - ((down ushr 16) and 0xFF) -
                    ((left ushr 16) and 0xFF) - ((right ushr 16) and 0xFF)
                val gSharp = g0 * 5 - ((up ushr 8) and 0xFF) - ((down ushr 8) and 0xFF) -
                    ((left ushr 8) and 0xFF) - ((right ushr 8) and 0xFF)
                val bSharp = b0 * 5 - (up and 0xFF) - (down and 0xFF) - (left and 0xFF) - (right and 0xFF)

                val nr = (r0 * (1f - factor) + rSharp * factor).roundToInt().coerceIn(0, 255)
                val ng = (g0 * (1f - factor) + gSharp * factor).roundToInt().coerceIn(0, 255)
                val nb = (b0 * (1f - factor) + bSharp * factor).roundToInt().coerceIn(0, 255)

                out[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}

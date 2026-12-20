package com.pop.fox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

internal object ImageProcessor {
    private const val MAX_DIMENSION = 1100
    private const val MAX_OUTPUT_BYTES = 28 * 1024

    fun process(context: Context, uri: Uri, cropRatio: Float? = null): ByteArray {
        var bitmap: Bitmap? = decode(context, uri)
        try {
            var working = bitmap ?: error("تعذر فك ترميز الصورة")
            working = cropCenter(working, cropRatio)
            if (working !== bitmap) {
                bitmap?.recycle()
                bitmap = working
            }

            val longest = max(working.width, working.height)
            if (longest > MAX_DIMENSION) {
                val scale = MAX_DIMENSION.toFloat() / longest.toFloat()
                val resized = Bitmap.createScaledBitmap(
                    working,
                    (working.width * scale).toInt().coerceAtLeast(1),
                    (working.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (resized !== working) {
                    working.recycle()
                    working = resized
                    bitmap = resized
                }
            }

            var quality = 86
            while (true) {
                val output = ByteArrayOutputStream()
                val rgb = toOpaqueRgb(working)
                try {
                    check(rgb.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                        "فشل ضغط الصورة"
                    }
                } finally {
                    if (rgb !== working && !rgb.isRecycled) rgb.recycle()
                }
                val bytes = output.toByteArray()
                if (bytes.size <= MAX_OUTPUT_BYTES) return bytes

                if (quality > 48) {
                    quality -= 8
                    continue
                }

                val nextWidth = (working.width * 0.82f).toInt().coerceAtLeast(1)
                val nextHeight = (working.height * 0.82f).toInt().coerceAtLeast(1)
                if (min(nextWidth, nextHeight) < 240 ||
                    (nextWidth == working.width && nextHeight == working.height)
                ) {
                    require(bytes.size <= 48 * 1024) {
                        "حجم الصورة كبير حتى بعد الضغط. اختر صورة أصغر أو قصّها."
                    }
                    return bytes
                }
                val resized = Bitmap.createScaledBitmap(working, nextWidth, nextHeight, true)
                if (resized !== working) {
                    working.recycle()
                    working = resized
                    bitmap = resized
                }
                quality = 72
            }
        } finally {
            bitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    fun normalizeEncodedImage(encodedBytes: ByteArray): ByteArray {
        require(encodedBytes.isNotEmpty() && encodedBytes.size <= 1024 * 1024) {
            "بيانات الصورة المستوردة غير صالحة أو أكبر من 1 MB"
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(encodedBytes, 0, encodedBytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "صيغة الصورة المضمنة غير مدعومة" }

        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > MAX_DIMENSION * 2) sample *= 2
        var bitmap = BitmapFactory.decodeByteArray(
            encodedBytes,
            0,
            encodedBytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: error("تعذر فك الصورة المضمنة")

        try {
            val longest = max(bitmap.width, bitmap.height)
            if (longest > MAX_DIMENSION) {
                val scale = MAX_DIMENSION.toFloat() / longest
                val resized = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (resized !== bitmap) {
                    bitmap.recycle()
                    bitmap = resized
                }
            }

            var quality = 82
            while (true) {
                val output = ByteArrayOutputStream()
                val rgb = toOpaqueRgb(bitmap)
                try {
                    check(rgb.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                        "فشل تحويل الصورة المضمنة إلى JPEG"
                    }
                } finally {
                    if (rgb !== bitmap && !rgb.isRecycled) rgb.recycle()
                }
                val result = output.toByteArray()
                if (result.size <= MAX_OUTPUT_BYTES) return result
                if (quality > 48) {
                    quality -= 8
                    continue
                }
                val nextWidth = (bitmap.width * 0.82f).toInt().coerceAtLeast(1)
                val nextHeight = (bitmap.height * 0.82f).toInt().coerceAtLeast(1)
                if (min(nextWidth, nextHeight) < 240 ||
                    (nextWidth == bitmap.width && nextHeight == bitmap.height)
                ) {
                    require(result.size <= 48 * 1024) {
                        "الصورة المضمنة كبيرة جداً بعد الضغط"
                    }
                    return result
                }
                val resized = Bitmap.createScaledBitmap(bitmap, nextWidth, nextHeight, true)
                if (resized !== bitmap) {
                    bitmap.recycle()
                    bitmap = resized
                }
                quality = 70
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun decodePreview(bytes: ByteArray, maxDimension: Int = 900): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "بيانات صورة غير صالحة" }
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxDimension) sample *= 2
        return BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
        ) ?: error("تعذر إنشاء معاينة الصورة")
    }

    private fun decode(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
                val maxSide = max(info.size.width, info.size.height)
                if (maxSide > MAX_DIMENSION * 2) {
                    val ratio = (MAX_DIMENSION * 2f) / maxSide
                    decoder.setTargetSize(
                        (info.size.width * ratio).toInt().coerceAtLeast(1),
                        (info.size.height * ratio).toInt().coerceAtLeast(1)
                    )
                }
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        } ?: error("تعذر فتح الصورة")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "صيغة الصورة غير مدعومة" }
        var sample = 1
        while (max(bounds.outWidth / sample, bounds.outHeight / sample) > MAX_DIMENSION * 2) sample *= 2
        return context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(
                input,
                null,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        } ?: error("تعذر قراءة الصورة")
    }

    private fun cropCenter(source: Bitmap, ratio: Float?): Bitmap {
        if (ratio == null || ratio <= 0f) return source
        val sourceRatio = source.width.toFloat() / source.height.toFloat()
        val cropWidth: Int
        val cropHeight: Int
        if (sourceRatio > ratio) {
            cropHeight = source.height
            cropWidth = (cropHeight * ratio).toInt().coerceIn(1, source.width)
        } else {
            cropWidth = source.width
            cropHeight = (cropWidth / ratio).toInt().coerceIn(1, source.height)
        }
        val left = ((source.width - cropWidth) / 2).coerceAtLeast(0)
        val top = ((source.height - cropHeight) / 2).coerceAtLeast(0)
        if (cropWidth == source.width && cropHeight == source.height) return source
        return Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
    }

    private fun toOpaqueRgb(source: Bitmap): Bitmap {
        if (source.config == Bitmap.Config.RGB_565) return source
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.RGB_565)
        Canvas(output).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return output
    }
}

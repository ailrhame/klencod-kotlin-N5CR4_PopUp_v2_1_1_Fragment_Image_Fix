package com.pop.fox

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.nio.charset.StandardCharsets

internal object QrCodeGenerator {
    fun create(value: String, size: Int = 900): Bitmap {
        require(value.isNotBlank()) { "الرابط فارغ" }
        require(value.toByteArray(StandardCharsets.UTF_8).size <= 2200) {
            "الرابط الحالي أطول من سعة QR العملية. لا يمكن ترميز 47 KB في QR؛ أنشئ رابطاً قصيراً عبر خادم تخزين أولاً."
        }
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, size, size, hints)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) {
            for (x in 0 until size) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }
}

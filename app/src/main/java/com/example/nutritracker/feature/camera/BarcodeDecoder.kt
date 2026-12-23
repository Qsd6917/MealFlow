package com.example.nutritracker.feature.camera

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer

object BarcodeDecoder {
    private val FORMATS = listOf(
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_128
    )

    private fun createReader(): MultiFormatReader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to FORMATS,
                DecodeHintType.TRY_HARDER to true
            )
        )
    }

    fun normalizeProductBarcode(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val digits = raw.trim().filter { it.isDigit() }
        return digits.takeIf { it.length in 8..14 }
    }

    fun decodeYuvPlane(
        yBytes: ByteArray,
        width: Int,
        height: Int,
        rotationDegrees: Int = 0
    ): String? {
        if (width <= 0 || height <= 0 || yBytes.size < width * height) return null
        val reader = createReader()

        fun tryDecode(data: ByteArray, w: Int, h: Int): String? = runCatching {
            val source = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            normalizeProductBarcode(reader.decodeWithState(bitmap).text)
        }.getOrNull().also { reader.reset() }

        tryDecode(yBytes, width, height)?.let { return it }

        if (rotationDegrees == 90 || rotationDegrees == 270) {
            val rotated = rotateYPlane90(yBytes, width, height)
            tryDecode(rotated, height, width)?.let { return it }
        }
        return null
    }

    fun decodeBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val reader = createReader()
        return runCatching {
            val source = RGBLuminanceSource(width, height, pixels)
            val binary = BinaryBitmap(HybridBinarizer(source))
            normalizeProductBarcode(reader.decodeWithState(binary).text)
        }.getOrNull().also { reader.reset() }
    }

    private fun rotateYPlane90(src: ByteArray, width: Int, height: Int): ByteArray {
        val dst = ByteArray(width * height)
        var i = 0
        for (x in 0 until width) {
            for (y in height - 1 downTo 0) {
                dst[i++] = src[y * width + x]
            }
        }
        return dst
    }
}

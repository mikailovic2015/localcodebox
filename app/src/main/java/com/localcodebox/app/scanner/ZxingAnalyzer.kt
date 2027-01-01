package com.localcodebox.app.scanner

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.PlanarYUVLuminanceSource
import java.util.concurrent.atomic.AtomicBoolean

class ZxingAnalyzer(private val onResult: (String, String) -> Unit, private val enhanceContrast: () -> Boolean) : ImageAnalysis.Analyzer {
    private val busy = AtomicBoolean(false)
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.ITF), DecodeHintType.TRY_HARDER to true)
    override fun analyze(image: ImageProxy) {
        if (!busy.compareAndSet(false, true)) { image.close(); return }
        try {
            val plane = image.planes[0]; val bytes = ByteArray(plane.buffer.remaining()); plane.buffer.get(bytes)
            if (enhanceContrast()) for (i in bytes.indices) { val v = bytes[i].toInt() and 0xff; bytes[i] = (((v - 128) * 1.45f + 128).toInt().coerceIn(0, 255)).toByte() }
            var source: LuminanceSource = PlanarYUVLuminanceSource(bytes, plane.rowStride, image.height, 0, 0, image.width, image.height, false)
            repeat((image.imageInfo.rotationDegrees / 90) % 4) { source = source.rotateCounterClockwise() }
            val reader = MultiFormatReader().apply { setHints(hints) }
            val normal = runCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))) }.getOrNull()
            val result = normal ?: runCatching { reader.reset(); reader.decodeWithState(BinaryBitmap(HybridBinarizer(com.google.zxing.InvertedLuminanceSource(source)))) }.getOrNull()
            if (result != null) onResult(result.text, result.barcodeFormat.name)
        } finally { image.close(); busy.set(false) }
    }
}

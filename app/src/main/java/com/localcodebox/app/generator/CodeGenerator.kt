package com.localcodebox.app.generator

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.datamatrix.DataMatrixWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.common.BitMatrix

object CodeGenerator {
    fun encode(payload: String, format: BarcodeFormat, width: Int, height: Int, margin: Int = 2, errorCorrection: String = "M"): BitMatrix {
        require(payload.isNotEmpty()) { "Payload cannot be empty" }
        require(width > 0 && height > 0 && margin >= 0) { "Invalid dimensions or margin" }
        val hints = mutableMapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to margin)
        if (format == BarcodeFormat.QR_CODE) hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.valueOf(errorCorrection)
        return if (format == BarcodeFormat.DATA_MATRIX) DataMatrixWriter().encode(payload, format, width, height, hints) else MultiFormatWriter().encode(payload, format, width, height, hints)
    }
}

package com.localcodebox.app.generator

import com.google.zxing.BarcodeFormat
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeGeneratorTest {
    @Test fun generatesQrAndDataMatrixLocally() {
        assertTrue(CodeGenerator.encode("offline payload", BarcodeFormat.QR_CODE, 200, 200, 4, "H").width > 0)
        assertTrue(CodeGenerator.encode("offline payload", BarcodeFormat.DATA_MATRIX, 120, 120).height > 0)
    }
}

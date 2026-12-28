package com.langlow.app

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.*
import org.junit.Test

class SetupQrTest {
    private val host = listOf(10, 123, 45, 67).joinToString(".")
    private val direct = Setup("Lámpara 🌙", ip = host, id = "fixture", key = "x".repeat(16))

    private fun scan(setup: Setup): String {
        val matrix = SetupQr.encode(setup)
        val pixels = IntArray(matrix.width * matrix.height) {
            if (matrix[it % matrix.width, it / matrix.width]) 0xff000000.toInt() else -1
        }
        assertFalse(matrix[0, 0])
        val source = RGBLuminanceSource(matrix.width, matrix.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    }

    @Test fun directQrMatchesExportAndPreservesUnicode() {
        val text = scan(direct)
        assertEquals(direct.export(), text)
        assertEquals(direct, SetupQr.parse(text))
    }

    @Test fun bridgeQrOmitsDirectCredentials() {
        val setup = direct.copy(mode = Mode.BRIDGE, bridge = "http://$host:8765")
        val text = scan(setup)
        assertEquals(setup.export(), text)
        assertFalse(text.contains(direct.key))
        assertEquals(Setup(setup.name, Mode.BRIDGE, bridge = setup.bridge), SetupQr.parse(text))
    }

    @Test fun malformedOrUnrelatedCodesAreRejected() {
        val valid = direct.export()
        val invalid = listOf("", "https://example.org", "[]", "{}", "[$valid]", valid.dropLast(1),
            valid + "{}", valid.replace("3.5", "3.4"), valid.replace(host, "127.0.0.1"),
            valid.replace("fixture", " "), valid.replace(direct.key, "short"),
            valid.replace("direct", "unknown"), valid.replace(direct.name, ""),
            valid.replace("\"fixture\"", "123"), valid.replace("\"id\"", "\"other\""),
            valid.replaceFirst("{", "{\"id\":\"other\","), valid.replaceFirst("{", "{\"extra\":\"a\","),
            """{"mode":"bridge","name":"Bridge","bridge":"http://example.org:8765"}""", "x".repeat(4097))
        invalid.forEachIndexed { i, text -> assertNull("Failed case $i", SetupQr.parse(text)) }
    }
}

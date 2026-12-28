package com.langlow.app

import com.google.gson.JsonObject
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter

internal object SetupQr {
    fun encode(setup: Setup): BitMatrix = QRCodeWriter().encode(
        setup.export(), BarcodeFormat.QR_CODE, 768, 768,
        mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 4)
    )

    // Camera input is saved immediately. Only accept the exact typed export schema,
    // not the more permissive single-device TinyTuya JSON supported by manual import.
    fun parse(payload: String): Setup? {
        if (payload.length !in 2..4096) return null
        return runCatching {
            val fields = JsonObject()
            JsonReader(payload.reader()).use { reader ->
                reader.strictness = Strictness.STRICT
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    require(!fields.has(key) && reader.peek() == JsonToken.STRING)
                    val value = reader.nextString()
                    require(value.isNotBlank() && value.none(Char::isISOControl))
                    fields.addProperty(key, value)
                }
                reader.endObject()
                require(reader.peek() == JsonToken.END_DOCUMENT)
            }
            val expected = when (fields["mode"]?.asString) {
                "direct" -> setOf("name", "mode", "id", "key", "ip", "version")
                "bridge" -> setOf("name", "mode", "bridge")
                else -> return null
            }
            require(fields.keySet() == expected)
            Setup.parse(fields.toString())
        }.getOrNull()
    }
}

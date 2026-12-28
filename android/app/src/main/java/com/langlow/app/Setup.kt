package com.langlow.app

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI

enum class Mode(val title: String) { DIRECT("Direct"), BRIDGE("Bridge") }
enum class Theme(val title: String) {
    MIDNIGHT("Midnight Glass"), BLACK("AMOLED Black"), LIGHT("Frosted Light")
}

// Accept only numeric RFC 1918 addresses. Never resolve a name from imported setup.
fun privateIp(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4 || parts.any {
            it.length !in 1..3 || it.any { c -> c !in '0'..'9' } ||
                (it.length > 1 && it.startsWith("0")) || it.toInt() > 255
        }) return false
    return parts[0] == "10" || parts[0] == "192" && parts[1] == "168" ||
        parts[0] == "172" && parts[1].toInt() in 16..31
}

data class Setup(
    val name: String = "RGBCW Bulb",
    val mode: Mode = Mode.DIRECT,
    val ip: String = "",
    val id: String = "",
    val key: String = "",
    val bridge: String = ""
) {
    override fun toString() = "Setup($mode)"

    fun problem(): String? {
        if (name.isBlank() || name.length > 48) return "Enter a name up to 48 characters."
        if (mode == Mode.BRIDGE) {
            val uri = runCatching { URI(bridge) }.getOrNull()
            if (uri == null || !privateIp(uri.host.orEmpty()) || bridge != "http://${uri.host}:8765") {
                return "Use http:// followed by the PC’s private IPv4 address and :8765."
            }
        } else {
            if (!privateIp(ip)) return "Enter a private IPv4 address for the bulb."
            if (id.isBlank() || id.length > 64 || id.any { it.isWhitespace() }) return "Check the device ID."
            if (key.toByteArray().size != 16) return "The local key must be exactly 16 bytes."
        }
        return null
    }

    // Exports contain only the selected transport. Never share Direct secrets with a Bridge user.
    fun export(): String {
        require(problem() == null)
        return JsonObject().apply {
            addProperty("mode", mode.name.lowercase())
            addProperty("name", name)
            if (mode == Mode.DIRECT) {
                addProperty("version", "3.5")
                addProperty("ip", ip)
                addProperty("id", id)
                addProperty("key", key)
            } else addProperty("bridge", bridge)
        }.toString()
    }

    companion object {
        fun parse(text: String): Setup {
            require(text.length in 2..4096)
            val input = JsonParser.parseString(text)
            val obj = if (input.isJsonArray) {
                require(input.asJsonArray.size() == 1)
                input.asJsonArray[0].asJsonObject
            } else input.asJsonObject
            fun field(k: String) = obj.get(k)?.asString.orEmpty()
            val name = field("name").ifBlank { "RGBCW Bulb" }
            val setup = when (field("mode")) {
                "bridge" -> Setup(name, Mode.BRIDGE, bridge = field("bridge").trimEnd('/'))
                "", "direct" -> {
                    require(field("version") == "3.5")
                    Setup(name, ip = field("ip"), id = field("id"), key = field("key"))
                }
                else -> error("Unsupported control mode")
            }
            require(setup.problem() == null)
            return setup
        }
    }
}

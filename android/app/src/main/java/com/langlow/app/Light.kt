package com.langlow.app

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale
import kotlin.math.roundToInt

data class Light(
    val on: Boolean = false,
    val color: Boolean = false,
    val brightness: Int = 75,
    val temp: Int = 35,
    val hue: Int = 270,
    val saturation: Int = 90,
    val countdown: Int = 0
) {
    fun hex(): String {
        val h = (hue % 360) / 60.0
        val s = saturation / 100.0
        val x = s * (1 - kotlin.math.abs(h % 2 - 1))
        val rgb = when (h.toInt()) {
            0 -> listOf(s, x, 0.0)
            1 -> listOf(x, s, 0.0)
            2 -> listOf(0.0, s, x)
            3 -> listOf(0.0, x, s)
            4 -> listOf(x, 0.0, s)
            else -> listOf(s, 0.0, x)
        }
        return rgb.joinToString("", "#") { ((it + 1 - s) * 255).roundToInt().toString(16).padStart(2, '0') }
    }

    fun hsv(): String = String.format(Locale.ROOT, "%04x%04x%04x", hue, saturation * 10, brightness * 10)

    companion object {
        fun direct(payload: String): Light {
            val root = JsonParser.parseString(payload).asJsonObject
            val data = root.getAsJsonObject("data") ?: root
            val first = data.getAsJsonObject("dps") ?: data
            val dps = first.getAsJsonObject("dps") ?: first
            val color = dps["21"].asString == "colour"
            val hsv = dps["24"].asString
            require(hsv.length == 12)
            val value = if (color) hsv.takeLast(4).toInt(16) else dps["22"].asInt
            return Light(
                on = dps["20"].asBoolean, color = color,
                brightness = (value / 10.0).roundToInt().coerceIn(1, 100),
                temp = (dps["23"].asInt / 10.0).roundToInt().coerceIn(0, 100),
                hue = hsv.take(4).toInt(16).coerceIn(0, 360),
                saturation = (hsv.substring(4, 8).toInt(16) / 10.0).roundToInt().coerceIn(0, 100),
                countdown = dps["26"]?.asInt?.coerceIn(0, 86400) ?: 0
            )
        }

        fun bridge(o: JsonObject): Light {
            val rgb = o["hex"].asString.removePrefix("#").toInt(16)
            val r = rgb shr 16
            val g = rgb shr 8 and 255
            val b = rgb and 255
            val high = maxOf(r, g, b)
            val delta = (high - minOf(r, g, b)).toDouble()
            val angle = when {
                delta == 0.0 -> 0.0
                high == r -> (g - b) / delta
                high == g -> 2 + (b - r) / delta
                else -> 4 + (r - g) / delta
            }
            return Light(
                o["on"].asBoolean, o["mode"].asString == "color",
                o["brightness"].asInt.coerceIn(1, 100), o["temp"].asInt.coerceIn(0, 100),
                (angle * 60).roundToInt().mod(360),
                if (high == 0) 0 else (delta * 100 / high).roundToInt(),
                o["countdown_seconds"]?.asInt?.coerceIn(0, 86400) ?: 0
            )
        }
    }
}

data class Mood(val name: String, val light: Light, val bridgeSlug: String? = null)

val moods = listOf(
    Mood("Warm Chill", Light(true, brightness = 45, temp = 5), "warm-chill"),
    Mood("Daylight Focus", Light(true, brightness = 100, temp = 95), "daylight"),
    Mood("Reading", Light(true, brightness = 78, temp = 42)),
    Mood("Sunset", Light(true, true, 68, hue = 18, saturation = 92)),
    Mood("Cyberpunk", Light(true, true, 80, hue = 269, saturation = 83), "gaming-purple"),
    Mood("Nightlight", Light(true, brightness = 5, temp = 0))
)

sealed interface Action {
    data object Status : Action
    data object Toggle : Action
    data class Power(val on: Boolean) : Action
    data class Adjust(val light: Light, val slug: String? = null) : Action
    data class Timer(val minutes: Int) : Action {
        init { require(minutes in 0..1440) }
    }
}

fun Action.dps() = JsonObject().apply {
    when (val action = this@dps) {
        is Action.Power -> addProperty("20", action.on)
        is Action.Timer -> addProperty("26", action.minutes * 60)
        is Action.Adjust -> with(action.light) {
            require(brightness in 1..100 && temp in 0..100 && hue in 0..360 && saturation in 0..100)
            addProperty("20", true)
            addProperty("21", if (color) "colour" else "white")
            if (color) addProperty("24", hsv())
            else {
                addProperty("22", brightness * 10)
                addProperty("23", temp * 10)
            }
        }
        else -> error("Resolve status or toggle first")
    }
}

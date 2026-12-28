package com.langlow.app

import android.content.SharedPreferences
import kotlin.math.abs

internal class SlotStore(private val prefs: SharedPreferences) {
    fun load() = QuickSlots.decode(prefs.getString("colors", null))

    fun save(slots: QuickSlots) {
        prefs.edit().putString("colors", slots.encode()).apply()
    }
}

internal enum class QuickColor(val title: String, val light: Light, val label: String = title) {
    BLUE("Blue", rgb(220)),
    PURPLE("Deep Purple", rgb(275), "Purple"),
    RED("Red", rgb(0)),
    WARM("Warm", Light(true, brightness = 100, temp = 0)),
    CYAN("Cyan", rgb(180)),
    AMBER("Amber", rgb(38)),
    PINK("Pink", rgb(330)),
    GREEN("Green", rgb(120));

    fun matches(state: Light): Boolean {
        if (!state.on || state.color != light.color) return false
        if (!state.color) return state.temp <= 10
        val diff = abs(light.hue - state.hue)
        return state.saturation >= 95 && minOf(diff, 360 - diff) <= 2
    }
}

private fun rgb(hue: Int) = Light(on = true, color = true, hue = hue, saturation = 100, brightness = 100)

internal data class QuickSlots(val a: QuickColor = QuickColor.BLUE, val b: QuickColor = QuickColor.PURPLE) {
    fun encode() = "${a.name}:${b.name}"

    fun command(action: String): Action = when (action) {
        "toggle" -> Action.Toggle
        "white" -> Action.Adjust(Light(true, brightness = 100, temp = 95))
        "slot_a" -> Action.Adjust(a.light)
        "slot_b" -> Action.Adjust(b.light)
        else -> Action.Status
    }

    companion object {
        fun decode(value: String?): QuickSlots {
            val names = value.orEmpty().split(':')
            return QuickSlots(
                QuickColor.entries.find { it.name == names.getOrNull(0) } ?: QuickColor.BLUE,
                QuickColor.entries.find { it.name == names.getOrNull(1) } ?: QuickColor.PURPLE
            )
        }
    }
}

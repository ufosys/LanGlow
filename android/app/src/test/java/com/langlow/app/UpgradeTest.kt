package com.langlow.app

import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class UpgradeTest {
    // Exercise the production preference adapter without a device or Android services.
    private val disk = mutableMapOf<String, String>()
    private fun store(): SlotStore {
        val loader = javaClass.classLoader
        val changes = mutableMapOf<String, String>()
        val editor = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences.Editor::class.java)) { self, method, args ->
            when (method.name) {
                "putString" -> { changes[args[0] as String] = args[1] as String; self }
                "apply" -> { disk.putAll(changes); null }
                else -> error(method.name)
            }
        }
        val prefs = Proxy.newProxyInstance(loader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getString" -> disk[args[0] as String] ?: args[1]
                "edit" -> editor
                else -> error(method.name)
            }
        }
        return SlotStore(prefs as SharedPreferences)
    }

    @Test fun defaultsAndSavedChoicesSurviveReopening() {
        assertEquals(QuickSlots(QuickColor.BLUE, QuickColor.PURPLE), store().load())
        val custom = QuickSlots(QuickColor.RED, QuickColor.WARM)
        store().save(custom)
        assertEquals(custom, store().load())
        for (color in QuickColor.entries) {
            val selection = custom.copy(b = color)
            store().save(selection)
            assertEquals(selection, store().load())
        }
        assertEquals(QuickSlots(QuickColor.BLUE, QuickColor.GREEN), QuickSlots.decode("unknown:GREEN"))
        assertEquals(QuickSlots(), QuickSlots.decode(""))
    }

    @Test fun slotsUseFullBrightnessTypeBValues() {
        val expected = mapOf(
            QuickColor.BLUE to "00dc03e803e8", QuickColor.PURPLE to "011303e803e8",
            QuickColor.RED to "000003e803e8", QuickColor.CYAN to "00b403e803e8",
            QuickColor.AMBER to "002603e803e8", QuickColor.PINK to "014a03e803e8",
            QuickColor.GREEN to "007803e803e8"
        )
        for ((choice, hsv) in expected) {
            val slots = QuickSlots(choice, choice)
            for (id in listOf("slot_a", "slot_b")) {
                val command = slots.command(id)
                assertEquals("""{"20":true,"21":"colour","24":"$hsv"}""", command.dps().toString())
                assertEquals("color", bridgeRequest(command).path)
            }
            assertTrue(choice.matches(choice.light))
            assertFalse(choice.matches(choice.light.copy(on = false)))
        }
        val slots = QuickSlots(b = QuickColor.WARM)
        assertEquals("""{"20":true,"21":"white","22":1000,"23":0}""", slots.command("slot_b").dps().toString())
        assertEquals("""{"20":true,"21":"white","22":1000,"23":950}""", slots.command("white").dps().toString())
        assertEquals(Action.Toggle, slots.command("toggle"))
        assertEquals(Action.Status, slots.command("refresh"))
    }

    @Test fun fifthTapUnlocksAndCyclesInOrder() {
        for (taps in 0..4) assertNull(vibeIndex(taps))
        assertEquals(listOf(0, 1, 2, 3, 4, 0), (5..10).map(::vibeIndex))
        assertEquals(listOf(
            "May the light always be with you ✨ Good luck today — no corporate cloud needed to brighten your room.",
            "Corporate apps send your tap on a world tour to a server and back. LanGlow walks straight across your Wi-Fi like it owns the place. You've got this today!",
            "No forced accounts, no ads, no 'sign in again' at 2 AM — just instant light and good vibes. Keep building cool stuff.",
            "Packets delivered straight through your own living room air. Wishing you fast builds, clean logs, and bright ideas ahead.",
            "Built because waiting 4 seconds for a bedroom bulb felt ridiculous. Stay curious, stay grounded, and let your room match your mood."
        ), vibes)
    }
}

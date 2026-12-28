package com.langlow.app

internal val vibes = listOf(
    "May the light always be with you ✨ Good luck today — no corporate cloud needed to brighten your room.",
    "Corporate apps send your tap on a world tour to a server and back. LanGlow walks straight across your Wi-Fi like it owns the place. You've got this today!",
    "No forced accounts, no ads, no 'sign in again' at 2 AM — just instant light and good vibes. Keep building cool stuff.",
    "Packets delivered straight through your own living room air. Wishing you fast builds, clean logs, and bright ideas ahead.",
    "Built because waiting 4 seconds for a bedroom bulb felt ridiculous. Stay curious, stay grounded, and let your room match your mood."
)

internal const val UNLOCK_TAPS = 5
internal fun vibeIndex(taps: Int): Int? =
    if (taps < UNLOCK_TAPS) null else (taps - UNLOCK_TAPS) % vibes.size

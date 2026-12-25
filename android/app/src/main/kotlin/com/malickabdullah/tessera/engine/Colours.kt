package com.malickabdullah.tessera.engine

import kotlin.math.pow
import kotlin.math.roundToInt

/** The accents the app offers first. Dart shows them from the catalog. */
enum class AccentColour(val label: String, val argb: Int) {
    AMBER("Amber", 0xFFFFA62B.toInt()),
    EMBER("Ember", 0xFFFF6A3D.toInt()),
    ROSE("Rose", 0xFFFF4F7B.toInt()),
    ORCHID("Orchid", 0xFFD65CFF.toInt()),
    IRIS("Iris", 0xFF7C6BFF.toInt()),
    SKY("Sky", 0xFF3AA0FF.toInt()),
    LAGOON("Lagoon", 0xFF19C9C4.toInt()),
    LEAF("Leaf", 0xFF39CE6E.toInt()),
    CITRON("Citron", 0xFFC9DE2C.toInt()),
    MOON("Moon", 0xFFC9D2E6.toInt()),
}

fun withAlpha(color: Int, alpha: Float): Int =
    ((((color ushr 24) and 0xFF) * alpha).toInt().coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)

/** Perceived brightness, from the channels as stored: which of dark and light a colour belongs to. */
fun luminance(color: Int): Float {
    val r = (color shr 16 and 0xFF) / 255f
    val g = (color shr 8 and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

/** [a] moved towards [b] by [t], opaque. */
fun mix(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val from = a shr shift and 0xFF
        val to = b shr shift and 0xFF
        return (from + (to - from) * t).roundToInt() shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

/** WCAG relative luminance, from linearised channels: what contrast between two colours is measured with. */
fun contrastLuminance(color: Int): Float {
    fun linear(channel: Int): Float {
        val v = channel / 255f
        return if (v < 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }
    return 0.2126f * linear(color shr 16 and 0xFF) + 0.7152f * linear(color shr 8 and 0xFF) + 0.0722f * linear(color and 0xFF)
}

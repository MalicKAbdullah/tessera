package com.malickabdullah.tessera.designs.light

import android.graphics.Color
import com.malickabdullah.tessera.engine.BgKind
import com.malickabdullah.tessera.engine.Style
import kotlin.math.pow
import kotlin.math.roundToInt

/** The neutrals of one theme. Everything that is not the light is one of these. */
class LightPalette private constructor(
    val dark: Boolean,
    /** Tile, top to bottom. */
    val tileTop: Int,
    val tileBottom: Int,
    /** An opaque body lit from behind, such as an eclipse. */
    val body: Int,
    val ink: Int,
    val soft: Int,
    /** Unlit tracks and rails. */
    val line: Int,
    /** Unlit marks: ticks, empty dots, past days. */
    val mute: Int,
    /** A solid unlit disc: a moon's night side, a switch that is off. */
    val shade: Int,
) {
    companion object {
        val DARK = LightPalette(
            dark = true, tileTop = 0xFF18191E.toInt(), tileBottom = 0xFF0F1013.toInt(), body = 0xFF0A0B0D.toInt(),
            ink = 0xFFF6F7F9.toInt(), soft = 0xFFC0C4CF.toInt(), line = 0xFF383B45.toInt(), mute = 0xFF737887.toInt(),
            shade = 0xFF2A2D36.toInt(),
        )
        val LIGHT = LightPalette(
            dark = false, tileTop = 0xFFFFFFFF.toInt(), tileBottom = 0xFFF5F6F9.toInt(), body = 0xFFFFFFFF.toInt(),
            ink = 0xFF14151A.toInt(), soft = 0xFF474B55.toInt(), line = 0xFFD5D9E2.toInt(), mute = 0xFF969CAA.toInt(),
            shade = 0xFFDFE2EA.toInt(),
        )

        fun of(night: Boolean) = if (night) DARK else LIGHT
    }

    /** [style] on this theme's tile. Surface and text colour belong to the theme, so whatever [style] carries for them is replaced. */
    fun applyTo(style: Style): Style = style.copy(
        text = ink,
        bg = style.bg.copy(kind = BgKind.GRADIENT, color = tileTop, color2 = tileBottom, angle = 90f, photo = null),
    )
}

/**
 * The user's light colour as one theme shows it. On a dark tile the colour
 * itself draws lines and its near-white core draws heads. A light tile has
 * no room above it, so lines and heads take the colour darkened until it
 * reads against white, and only the glow keeps the colour as chosen.
 */
class LightTone(val glow: Int, val core: Int, val head: Int, val on: Int) {
    companion object {
        /** Relative luminance a line may have at most on a light tile: about 2.7:1 against white. */
        private const val MAX_ON_LIGHT = 0.34f

        fun of(light: Int, palette: LightPalette): LightTone {
            if (palette.dark) return LightTone(light, mix(light, Color.WHITE, 0.72f), Color.WHITE, 0xFF121317.toInt())
            var ink = light
            while (contrastLuminance(ink) > MAX_ON_LIGHT) ink = mix(ink, Color.BLACK, 0.05f)
            return LightTone(light, ink, ink, Color.WHITE)
        }
    }
}

/** The colours the picker offers first. Dart shows them from the catalog. */
enum class LightColour(val label: String, val argb: Int) {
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

/** [a] moved towards [b] by [t], opaque. */
fun mix(a: Int, b: Int, t: Float): Int {
    fun channel(shift: Int): Int {
        val from = a shr shift and 0xFF
        val to = b shr shift and 0xFF
        return (from + (to - from) * t).roundToInt() shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

/** WCAG relative luminance, from linearised channels. */
fun contrastLuminance(color: Int): Float {
    fun linear(channel: Int): Float {
        val v = channel / 255f
        return if (v < 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }
    return 0.2126f * linear(color shr 16 and 0xFF) + 0.7152f * linear(color shr 8 and 0xFF) + 0.0722f * linear(color and 0xFF)
}

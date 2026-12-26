package com.malickabdullah.tessera.designs.instrument

import com.malickabdullah.tessera.engine.BgKind
import com.malickabdullah.tessera.engine.Style

/** The warm neutrals of one theme. Everything that is not the accent is one of these. */
class InstrumentPalette private constructor(
    val dark: Boolean,
    /** The tile, top to bottom. */
    val tileTop: Int,
    val tileBottom: Int,
    /** A raised object: a dial, a paper pad, a knob. */
    val face: Int,
    /** A solid dark body: a flip card, a record. */
    val solid: Int,
    /** Print on [solid]. */
    val onSolid: Int,
    val ink: Int,
    val soft: Int,
    /** Minor ticks and unlit marks. */
    val mute: Int,
    /** A slot sunk into the tile: a rail, a switch that is off. */
    val well: Int,
    val shadow: Int,
) {
    /** [style] on this theme's tile. Surface and text colour belong to the theme. */
    fun applyTo(style: Style): Style = style.copy(
        text = ink,
        bg = style.bg.copy(kind = BgKind.GRADIENT, color = tileTop, color2 = tileBottom, angle = 90f, photo = null),
    )

    companion object {
        val LIGHT = InstrumentPalette(
            dark = false, tileTop = 0xFFEDE9E1.toInt(), tileBottom = 0xFFE3DED4.toInt(), face = 0xFFFBF9F4.toInt(),
            solid = 0xFF2B2925.toInt(), onSolid = 0xFFF7F4EC.toInt(), ink = 0xFF23211D.toInt(),
            soft = 0xFF59544C.toInt(), mute = 0xFFA39D92.toInt(), well = 0xFFCFC9BD.toInt(), shadow = 0x3D2A2418,
        )
        val DARK = InstrumentPalette(
            dark = true, tileTop = 0xFF1A1816.toInt(), tileBottom = 0xFF131210.toInt(), face = 0xFF35312C.toInt(),
            solid = 0xFF35312C.toInt(), onSolid = 0xFFF7F4EC.toInt(), ink = 0xFFF7F4EC.toInt(),
            soft = 0xFFC4BDB1.toInt(), mute = 0xFF7D766C.toInt(), well = 0xFF46413A.toInt(), shadow = 0x99000000.toInt(),
        )

        /** Water, the one colour an object keeps for itself: it says rain. */
        const val WATER = 0xFF4C8BD0.toInt()

        fun of(night: Boolean) = if (night) DARK else LIGHT
    }
}

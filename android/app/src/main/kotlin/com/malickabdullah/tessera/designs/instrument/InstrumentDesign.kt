package com.malickabdullah.tessera.designs.instrument

import com.malickabdullah.tessera.designs.light.LightColour
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetCollection
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.themeToggle

/**
 * A design of the Instrument collection: a real object, drawn with
 * [InstrumentKit]. Theme, accent, type and the editor's controls come from
 * here, so they are the same for every widget.
 */
abstract class InstrumentDesign : WidgetDesign {
    /** Options of this design alone; the theme choice is added to them. */
    open val options: List<Toggle> get() = emptyList()

    final override val collection = WidgetCollection.INSTRUMENT
    final override val defaults: Style = STYLE
    final override val toggles: List<Toggle> by lazy { listOf(themeToggle) + options }

    final override fun draw(s: Scene) = InstrumentKit(s).draw()

    protected abstract fun InstrumentKit.draw()

    private companion object {
        /** Surface and text colour are the theme's (see [InstrumentPalette.applyTo]). */
        val STYLE = Style.of(
            font = "sans", weight = 600, text = 0xFF23211D, accent = LightColour.AMBER.argb.toLong() and 0xFFFFFFFFL,
            background = 0xFFEDE9E1, background2 = 0xFFE3DED4, radius = 28f,
        )
    }
}

package com.malickabdullah.tessera.designs.light

import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetCollection
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.themeToggle

/**
 * A design of the One Light collection. It names its data and draws with
 * [LightKit]; theme, colour, type and the editor's controls come from here,
 * so they are the same for every widget.
 */
abstract class LightDesign : WidgetDesign {
    /** Options of this design alone; the theme choice is added to them. */
    open val options: List<Toggle> get() = emptyList()

    /** An analog clock face: what it draws says what it is, without a word. */
    open val wordless: Boolean get() = false

    final override val collection = WidgetCollection.LIGHT
    final override val defaults: Style = STYLE
    final override val toggles: List<Toggle> by lazy { listOf(themeToggle) + options }

    final override fun draw(s: Scene) = LightKit(s).draw()

    protected abstract fun LightKit.draw()

    private companion object {
        /** Surface and text colour are the theme's (see [LightPalette.applyTo]). */
        val STYLE = Style.of(
            font = "sans", weight = 500, text = 0xFFF6F7F9, accent = LightColour.AMBER.argb.toLong() and 0xFFFFFFFFL,
            background = 0xFF18191E, background2 = 0xFF0F1013, radius = 22f,
        )
    }
}

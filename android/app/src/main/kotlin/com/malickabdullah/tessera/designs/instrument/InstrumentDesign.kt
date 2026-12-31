package com.malickabdullah.tessera.designs.instrument

import android.graphics.Canvas
import android.graphics.RectF
import com.malickabdullah.tessera.engine.AccentColour
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetCollection
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.themeToggle
import kotlin.math.min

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

    /**
     * Draws the fullest layout in which every string is whole and clear of the
     * others. Each candidate is first laid out on a canvas without pixels.
     */
    final override fun draw(s: Scene) {
        fun lay(layout: Layout, canvas: Canvas) = s.restyled(layout.style, canvas).also { InstrumentKit(it, layout.shrink).draw() }
        val layouts = layouts(s)
        val drawn = lay(layouts.firstOrNull { fits(lay(it, Canvas())) } ?: layouts.last(), s.canvas)
        s.texts += drawn.texts
        s.taps += drawn.taps
        s.needsEditor = drawn.needsEditor
    }

    private class Layout(val style: Style, val shrink: Float = 1f)

    /**
     * What the user chose; then with secondary lines left out, as few as will
     * do and the last offered first; then the main value alone, in smaller
     * type and at last as a smaller object.
     */
    private fun layouts(s: Scene): Sequence<Layout> = sequence {
        val extras = toggles.filter { it in Extra.all && s.flag(it.key) }.asReversed()
        val subsets = (0 until (1 shl extras.size)).sortedBy(Int::countOneBits)
        fun without(subset: Int) = extras.filterIndexed { i, _ -> subset shr i and 1 == 1 }.fold(s.style) { style, extra -> style.with(extra.key, false) }
        subsets.forEach { yield(Layout(without(it))) }
        val bare = without(subsets.last())
        val close = bare.copy(tracking = min(bare.tracking, 0f))
        for (shrink in STEPS) for (type in STEPS) yield(Layout(close.copy(scale = close.scale * type), shrink))
    }

    private fun fits(s: Scene) = s.texts.withIndex().all { (i, a) ->
        (!a.cut || a.role == TextRole.NAME) &&
            a.box.left >= MARGIN && a.box.right <= s.w - MARGIN && a.box.top >= MARGIN && a.box.bottom <= s.h - MARGIN && a.bottom <= s.h &&
            (i + 1 until s.texts.size).none { RectF.intersects(a.box, s.texts[it].box) }
    }

    protected abstract fun InstrumentKit.draw()

    companion object {
        /** Tile edge to the nearest string, in dp. */
        const val MARGIN = 5f

        private val STEPS = listOf(1f, 0.85f, 0.7f, 0.55f)

        /** Surface and text colour are the theme's (see [InstrumentPalette.applyTo]). */
        private val STYLE = Style.of(
            font = "sans", weight = 600, text = 0xFF23211D, accent = AccentColour.AMBER.argb.toLong() and 0xFFFFFFFFL,
            background = 0xFFEDE9E1, background2 = 0xFFE3DED4, radius = 28f,
        )
    }
}

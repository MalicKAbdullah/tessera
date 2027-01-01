package com.malickabdullah.tessera

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.BgKind
import com.malickabdullah.tessera.engine.Control
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The editor offers a design's controls by [WidgetDesign.settled], so that is held to what really changes the picture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class ControlsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() = ScreenshotEnv.apply(context)

    private fun change(control: Control, style: Style): List<Style> = when (control) {
        Control.FONT -> listOf(style.copy(font = "serif"))
        Control.WEIGHT -> listOf(style.copy(weight = if (style.weight > 500) 300 else 900))
        Control.SIZE -> listOf(style.copy(scale = 0.8f))
        Control.SPACING -> listOf(style.copy(tracking = 0.08f))
        Control.TEXT -> listOf(style.copy(text = Color.CYAN))
        Control.ACCENT -> listOf(style.copy(accent = Color.MAGENTA))
        Control.SURFACE -> listOf(
            style.copy(bg = style.bg.copy(kind = BgKind.SOLID, color = Color.RED)),
            style.copy(bg = style.bg.copy(kind = BgKind.TRANSPARENT)),
        )
        Control.OPACITY -> listOf(style.copy(opacity = style.opacity / 2))
        Control.CORNERS -> listOf(style.copy(radius = 4f))
        Control.PADDING -> listOf(style.copy(padding = style.padding + 8f))
    }

    /** As it comes, and with every switch the other way round; in a family that has every weight. */
    private fun styles(design: WidgetDesign): List<Style> {
        val plain = design.defaults.copy(font = "sans")
        return listOf(plain, design.toggles.filterIsInstance<Toggle.Switch>().fold(plain) { style, it -> style.with(it.key, !it.default) })
    }

    private fun look(design: WidgetDesign, style: Style, state: DataState): List<Look> = design.sizes.map { size ->
        val (bitmap, scene) = Renderer.draw(
            context, design, style, size.widthDp.toFloat(), size.heightDp.toFloat(), 1f, Fixed.now,
            FixedData(context, state, ScreenshotEnv.photoDir), Long.MAX_VALUE,
        )
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        Look(pixels, scene.overlays.toString().replace(Regex("@[0-9a-f]+"), ""))
    }

    private class Look(val pixels: IntArray, val overlays: String) {
        /** The pixels someone would see change. */
        fun changed(other: Look): Int = if (overlays != other.overlays) pixels.size else pixels.indices.count { apart(pixels[it], other.pixels[it]) > 12 }

        /** Whether [control] did more than touch a smoothed edge: one of the tile's surface changes the surface. */
        fun differs(other: Look, control: Control): Boolean = changed(other) > if (control in TILE) pixels.size / 50 else 12

        private fun apart(a: Int, b: Int): Int = listOf(0, 8, 16, 24).maxOf { abs((a ushr it and 0xFF) - (b ushr it and 0xFF)) }
    }

    @Test
    fun `a design offers every control that changes it and no other`() {
        val wrong = Registry.designs.flatMap { design ->
            val offered = if (design.collection.themed) Control.entries - THEMES else Control.entries
            val alive = mutableSetOf<Control>()
            for (state in DataState.entries) for (style in styles(design)) {
                if (alive.size == offered.size) break
                val usual = look(design, style, state)
                alive += (offered - alive).filter { control ->
                    change(control, style).all { changed -> look(design, changed, state).zip(usual).any { (a, b) -> a.differs(b, control) } }
                }
            }
            val dead = offered.toSet() - alive
            (dead - design.settled).map { "${design.id} $it does nothing" } + (design.settled - dead).map { "${design.id} $it works but is left out" }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    private companion object {
        val TILE = setOf(Control.OPACITY, Control.SURFACE)

        /** What the Instrument theme settles for all of its designs. */
        val THEMES = setOf(Control.TEXT, Control.SURFACE, Control.PADDING)
    }
}

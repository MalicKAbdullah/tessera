package com.malickabdullah.tessera.visual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.designs.light.LightColour
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.LightPalette
import com.malickabdullah.tessera.designs.light.LightTone
import com.malickabdullah.tessera.designs.light.contrastLuminance
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.WidgetCollection
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.liveToggle
import com.malickabdullah.tessera.engine.themeToggle
import com.malickabdullah.tessera.visual.Shots.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.ceil

/** The rules every One Light design keeps, checked for each design in the registry. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class LightTest {
    private lateinit var context: Context
    private val designs = Registry.designs.filter { it.collection == WidgetCollection.LIGHT }

    /** Boxes a launcher may give: the nominal sizes, a shallow and a narrow resize, a tablet's cell. */
    private val boxes = SizeClass.entries.map { it.widthDp.toFloat() to it.heightDp.toFloat() } +
        listOf(110f to 110f, 170f to 80f, 350f to 80f, 140f to 230f, 260f to 200f)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ScreenshotEnv.apply(context)
    }

    private fun scene(design: WidgetDesign, style: Style, w: Float, h: Float, state: DataState, city: City? = null): Scene {
        val fixed = FixedData(context, state, ScreenshotEnv.photoDir)
        val data = if (city == null) fixed else Named(context, state, city)
        val (bitmap, scene) = Renderer.draw(context, design, style.with(liveToggle.key, state.live), w, h, 0.5f, state.now, data, Long.MAX_VALUE)
        bitmap.recycle()
        return scene
    }

    /** The full data of a state, for a city with another name. */
    private class Named(context: Context, state: DataState, city: City) : FixedData(context, state, ScreenshotEnv.photoDir) {
        override val content = super.content.copy(city = city)
    }

    @Test
    fun textNeverClipsOrCollides() {
        val cities = listOf(null, City("Thiruvananthapuram Metropolitan Region", "", 8.5, 76.9), City("القاهرة الجديدة", "", 30.0, 31.5))
        val failures = sortedSetOf<String>()
        for (design in designs) for ((w, h) in boxes) for (state in Shots.states(design.category) + DataState.LONG + DataState.LONG12) {
            for (font in Fonts.families) for (weight in listOf(font.faces.minOf { it.weight }, font.faces.maxOf { it.weight })) for (scale in listOf(0.8f, 1.3f)) {
                for (tracking in listOf(-0.05f, 0.2f)) for (hours in listOf("12", "24")) for (city in if (design.id.startsWith("weather")) cities else cities.take(1)) {
                    val style = design.defaults.copy(font = font.key, weight = weight, scale = scale, tracking = tracking).with("hours", hours)
                    val at = "${design.id} ${w.toInt()}x${h.toInt()} ${state.id} ${font.key}$weight x$scale $tracking $hours"
                    val texts = scene(design, style, w, h, state, city).texts
                    if (texts.isEmpty() && !(design as LightDesign).wordless) failures += "$at: says nothing"
                    texts.forEach { t ->
                        if (t.box.left < 5f || t.box.right > w - 5f || t.box.top < 5f || t.box.bottom > h - 5f || t.bottom > h) failures += "$at: \"${t.text}\" leaves the tile ${t.box}"
                    }
                    texts.forEachIndexed { i, a ->
                        texts.drop(i + 1).forEach { b -> if (RectF.intersects(a.box, b.box)) failures += "$at: \"${a.text}\" meets \"${b.text}\"" }
                    }
                }
            }
        }
        assertTrue("${failures.size} failures\n" + failures.take(60).joinToString("\n"), failures.isEmpty())
    }

    /** Four looks by three fonts in one picture per design and size: both themes, both ends of the text size, three lights. */
    @Test
    fun looks() {
        val options = RoborazziOptions(
            recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
            compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f),
        )
        val fonts = listOf("sans" to 300, "serif" to 400, "dot" to 700)
        val lights = listOf(LightColour.AMBER, LightColour.CITRON, LightColour.IRIS)
        for (design in designs) for (size in design.sizes) {
            val w = ceil(size.widthDp * Shots.DENSITY).toInt()
            val h = ceil(size.heightDp * Shots.DENSITY).toInt()
            val sheet = Bitmap.createBitmap(4 * (w + 24) + 24, 3 * (h + 24) + 24, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet).apply { drawColor(0xFF7C8088.toInt()) }
            fonts.forEachIndexed { row, (font, weight) ->
                listOf("dark" to 0.8f, "dark" to 1.3f, "light" to 0.8f, "light" to 1.3f).forEachIndexed { column, (theme, scale) ->
                    val style = design.defaults.copy(font = font, weight = weight, scale = scale, accent = lights[row].argb).with(themeToggle.key, theme)
                    val data = FixedData(context, DataState.FULL, ScreenshotEnv.photoDir)
                    val (bitmap, _) = Renderer.draw(
                        context, design, style, size.widthDp.toFloat(), size.heightDp.toFloat(), Shots.DENSITY, Fixed.now, data, Long.MAX_VALUE,
                    )
                    canvas.drawBitmap(bitmap, 24f + column * (w + 24f), 24f + row * (h + 24f), null)
                    bitmap.recycle()
                }
            }
            sheet.captureRoboImage("src/test/snapshots/light/${design.id}_${size.id}.png", options)
            sheet.recycle()
        }
    }

    /** Along any line through a glow each channel moves by at most a step or two a pixel, and never reverses for long. */
    @Test
    fun glowHasNoBands() {
        val side = 800
        for (light in listOf(LightColour.AMBER, LightColour.CITRON, LightColour.MOON)) for (theme in listOf("dark", "light")) {
            val style = designs.first().defaults.copy(accent = light.argb).with(themeToggle.key, theme)
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap).apply { scale(side / 170f, side / 170f) }
            val palette = LightPalette.of(theme == "dark")
            bitmap.eraseColor(palette.tileTop)
            val inputs = com.malickabdullah.tessera.engine.SceneInputs(context, designs.first(), style, FixedData(context, DataState.FULL, ScreenshotEnv.photoDir), Fixed.now)
            LightKit(Scene(inputs, canvas, 170f, 170f, side / 170f, Long.MAX_VALUE)).glow(150f, 150f, 150f)
            // Averaged over a few rows, dither turns a step between two 8-bit levels into a slope.
            fun level(x: Int) = (0 until 8).sumOf { Color.red(bitmap.getPixel(x, side / 2 - 4 + it)) + Color.green(bitmap.getPixel(x, side / 2 - 4 + it)) + Color.blue(bitmap.getPixel(x, side / 2 - 4 + it)) } / 24f
            var jump = 0f
            for (x in 1 until side) jump = maxOf(jump, abs(level(x) - level(x - 1)))
            assertTrue("${light.label} on $theme jumps by $jump levels between neighbouring pixels", jump <= 2f)
            bitmap.recycle()
        }
    }

    @Test
    fun lineColourReadsOnALightTile() = LightColour.entries.forEach {
        val tone = LightTone.of(it.argb, LightPalette.LIGHT)
        assertTrue(it.label, contrastLuminance(tone.core) <= 0.34f)
        assertEquals("The glow keeps the chosen colour", it.argb, tone.glow)
    }
}

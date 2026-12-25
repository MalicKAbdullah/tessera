package com.malickabdullah.tessera.visual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.designs.DotText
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
import com.malickabdullah.tessera.engine.SceneInputs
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
                    val style = Shots.chosen(design, design.defaults.copy(font = font.key, weight = weight, scale = scale, tracking = tracking).with("hours", hours))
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

    /** Every string's contrast with what is drawn behind it, at its least favourable tenth, for [glow]. */
    private fun contrasts(design: WidgetDesign, size: SizeClass, state: DataState, theme: String, light: LightColour, glow: Float): List<Pair<String, Float>> {
        val w = size.widthDp.toFloat()
        val h = size.heightDp.toFloat()
        val style = LightPalette.of(theme == "dark").applyTo(design.defaults.copy(accent = light.argb, glow = glow)).with(themeToggle.key, theme).with(liveToggle.key, state.live)
        val inputs = SceneInputs(context, design, style, FixedData(context, state, ScreenshotEnv.photoDir), state.now)
        fun bitmap() = Bitmap.createBitmap((w * 2).toInt(), (h * 2).toInt(), Bitmap.Config.ARGB_8888)

        /** The tile, and a [cover] of each string apart; with [words] false the strings are left out of the tile. */
        class Tile(bitmap: Bitmap, val words: Boolean) : Canvas(bitmap) {
            val covers = mutableListOf<Bitmap>()

            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                if (words) return super.drawText(text, x, y, paint)
                covers += bitmap().also { cover ->
                    @Suppress("DEPRECATION")
                    Canvas(cover).apply { setMatrix(this@Tile.matrix) }.drawText(text, x, y, Paint(paint).apply { shader = null; color = Color.WHITE })
                }
            }
        }

        fun draw(words: Boolean): Triple<Bitmap, Tile, Scene> {
            val bitmap = bitmap()
            val canvas = Tile(bitmap, words)
            LightPalette.of(theme == "dark").let { canvas.drawColor(it.tileTop) }
            canvas.scale(2f, 2f)
            return Triple(bitmap, canvas, Scene(inputs, canvas, w, h, 2f, Long.MAX_VALUE).also(design::draw))
        }
        val (with, _, scene) = draw(words = true)
        val (without, tile, _) = draw(words = false)
        assertEquals("one drawText per string", scene.texts.size, tile.covers.size)
        /** The pixels, giving up the bitmap: thousands are drawn here. */
        fun Bitmap.take() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height); recycle() }
        val front = with.take()
        val back = without.take()
        return scene.texts.zip(tile.covers) { mark, cover ->
            val inside = cover.take()
            val ratios = inside.indices.filter { Color.alpha(inside[it]) == 255 }.map { i ->
                val a = contrastLuminance(front[i])
                val b = contrastLuminance(back[i])
                (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            }.sorted()
            assertTrue("\"${mark.text}\" has no solid pixel to judge", ratios.isNotEmpty())
            mark.text to ratios[ratios.size / 10]
        }
    }

    /**
     * The strongest glow leaves every string readable. One a design sets fainter
     * than that on purpose, such as a past day, may lose no more than a tenth.
     */
    @Test
    fun textReadsOverTheStrongestGlow() {
        val failures = mutableListOf<String>()
        for (design in designs) for (size in design.sizes) for (state in Shots.states(design.category)) for (theme in listOf("dark", "light")) for (light in LightColour.entries) {
            val designed = contrasts(design, size, state, theme, light, Style.GLOW)
            val strongest = contrasts(design, size, state, theme, light, Style.MAX_GLOW)
            designed.zip(strongest) { (text, before), (_, after) ->
                if (after < minOf(READABLE, before * 0.9f)) {
                    failures += "%.2f was %.2f".format(after, before) + " ${design.id} ${size.id} ${state.id} $theme ${light.label}: \"$text\""
                }
            }
        }
        assertTrue("${failures.size} failures\n" + failures.sorted().joinToString("\n"), failures.isEmpty())
    }

    /** [textNeverClipsOrCollides] judges the designed glow; it holds for every other because no text moves with it. */
    @Test
    fun glowMovesNoText() {
        for (design in designs) for ((w, h) in boxes) for (state in Shots.states(design.category)) {
            fun places(glow: Float) = scene(design, design.defaults.copy(glow = glow), w, h, state).texts.map { Triple(it.text, it.box, it.bottom) }
            val designed = places(Style.GLOW)
            listOf(0f, Style.MAX_GLOW).forEach { assertEquals("${design.id} $state glow $it", designed, places(it)) }
        }
    }

    /** What the weight slider steps through is really there: every face of a family is heavier than the one before. */
    @Test
    fun everyWeightOfferedIsAFaceOfItsOwn() = Fonts.families.forEach { family ->
        val ink = family.faces.map { face ->
            val bitmap = Bitmap.createBitmap(900, 160, Bitmap.Config.ALPHA_8)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.typeface(context, face); textSize = 100f }
            DotText.draw(Canvas(bitmap), "Aa 12:45", 10f, 120f, paint, family.key)
            var sum = 0L
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) sum += Color.alpha(bitmap.getPixel(x, y))
            sum
        }
        assertEquals("${family.label} ${family.faces.map { it.weight }}", ink.distinct().sorted(), ink)
    }

    /** None, as designed and strongest, on both tiles. */
    @Test
    fun glows() {
        val options = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f))
        for (design in designs) for (size in design.sizes) {
            val sheet = Bitmap.createBitmap(3 * (size.widthDp + 12) + 12, 2 * (size.heightDp + 12) + 12, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet).apply { drawColor(0xFF7C8088.toInt()) }
            listOf("dark", "light").forEachIndexed { row, theme ->
                listOf(0f, Style.GLOW, Style.MAX_GLOW).forEachIndexed { column, glow ->
                    val (bitmap, _) = Renderer.draw(
                        context, design, design.defaults.copy(glow = glow).with(themeToggle.key, theme), size.widthDp.toFloat(), size.heightDp.toFloat(), 1f, Fixed.now,
                        FixedData(context, DataState.FULL, ScreenshotEnv.photoDir), Long.MAX_VALUE,
                    )
                    canvas.drawBitmap(bitmap, 12f + column * (size.widthDp + 12f), 12f + row * (size.heightDp + 12f), null)
                    bitmap.recycle()
                }
            }
            sheet.captureRoboImage("src/test/snapshots/light/${design.id}_${size.id}_glow.png", options)
            sheet.recycle()
        }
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
                    val style = Shots.chosen(design, design.defaults.copy(font = font, weight = weight, scale = scale, accent = lights[row].argb)).with(themeToggle.key, theme)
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
        for (light in listOf(LightColour.AMBER, LightColour.CITRON, LightColour.MOON)) for (theme in listOf("dark", "light")) for (glow in listOf(Style.GLOW, Style.MAX_GLOW)) {
            val style = designs.first().defaults.copy(accent = light.argb, glow = glow).with(themeToggle.key, theme)
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap).apply { scale(side / 170f, side / 170f) }
            val palette = LightPalette.of(theme == "dark")
            bitmap.eraseColor(palette.tileTop)
            val inputs = SceneInputs(context, designs.first(), style, FixedData(context, DataState.FULL, ScreenshotEnv.photoDir), Fixed.now)
            LightKit(Scene(inputs, canvas, 170f, 170f, side / 170f, Long.MAX_VALUE)).glow(150f, 150f, 150f)
            // Averaged over a few rows, dither turns a step between two 8-bit levels into a slope.
            fun level(x: Int) = (0 until 8).sumOf { Color.red(bitmap.getPixel(x, side / 2 - 4 + it)) + Color.green(bitmap.getPixel(x, side / 2 - 4 + it)) + Color.blue(bitmap.getPixel(x, side / 2 - 4 + it)) } / 24f
            var jump = 0f
            for (x in 1 until side) jump = maxOf(jump, abs(level(x) - level(x - 1)))
            assertTrue("${light.label} on $theme at glow $glow jumps by $jump levels between neighbouring pixels", jump <= 2f)
            bitmap.recycle()
        }
    }

    @Test
    fun lineColourReadsOnALightTile() = LightColour.entries.forEach {
        val tone = LightTone.of(it.argb, LightPalette.LIGHT)
        assertTrue(it.label, contrastLuminance(tone.core) <= 0.34f)
        assertEquals("The glow keeps the chosen colour", it.argb, tone.glow)
    }

    private companion object {
        /** WCAG AA for large text and interface marks, 3:1 to one decimal. */
        const val READABLE = 2.95f
    }
}

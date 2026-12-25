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
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign.Companion.MARGIN
import com.malickabdullah.tessera.designs.instrument.InstrumentPalette
import com.malickabdullah.tessera.engine.AccentColour
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.WidgetCollection
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.contrastLuminance
import com.malickabdullah.tessera.engine.liveToggle
import com.malickabdullah.tessera.engine.themeToggle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.ceil

/** The rules every Instrument design keeps, checked for each design in the registry. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class InstrumentTest {
    private lateinit var context: Context
    private val designs = Registry.designs.filter { it.collection == WidgetCollection.INSTRUMENT }

    /**
     * Boxes a launcher may give: the nominal sizes, a shallow and a narrow
     * resize, a tablet's cell. A provider for wide widgets resizes to three cells at the least.
     */
    private fun boxes(design: WidgetDesign): List<Pair<Float, Float>> {
        val narrow = if (SizeClass.SMALL in design.sizes) listOf(110f to 110f, 170f to 80f, 140f to 230f) else listOf(180f to 110f, 180f to 230f)
        return design.sizes.map { it.widthDp.toFloat() to it.heightDp.toFloat() } + narrow + listOf(260f to 200f, 350f to 80f)
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ScreenshotEnv.apply(context)
    }

    private fun bare(design: WidgetDesign, style: Style) = Shots.extras(design).fold(style) { s, extra -> s.with(extra.key, false) }

    private fun data(state: DataState, city: City?): FixedData =
        if (city == null) FixedData(context, state, ScreenshotEnv.photoDir) else Named(context, state, city)

    /** The full data of a state, for a city with another name. */
    private class Named(context: Context, state: DataState, city: City) : FixedData(context, state, ScreenshotEnv.photoDir) {
        override val content = super.content.copy(city = city)
    }

    @Test
    fun nothingClipsOrCollidesAndOnlyNamesAreCut() {
        val cities = listOf(null, City("Thiruvananthapuram Metropolitan Region", "", 8.5, 76.9), City("القاهرة الجديدة", "", 30.0, 31.5))
        val failures = sortedSetOf<String>()
        for (design in designs) for ((w, h) in boxes(design)) for (state in Shots.states(design.category) + DataState.LONG + DataState.LONG12) {
            for (font in Fonts.families) for (weight in listOf(font.faces.minOf { it.weight }, font.faces.maxOf { it.weight })) for ((scale, tracking) in listOf(0.8f to -0.05f, 1.3f to 0.2f)) {
                for (hours in listOf("12", "24")) for (extras in listOf(true, false)) {
                    for (city in if (design.id.startsWith("weather")) cities else cities.take(1)) {
                        val chosen = design.defaults.copy(font = font.key, weight = weight, scale = scale, tracking = tracking)
                            .with("hours", hours).with(liveToggle.key, state.live)
                        val style = if (extras) chosen else bare(design, chosen)
                        val at = "${design.id} ${w.toInt()}x${h.toInt()} ${state.id} ${font.key}$weight x$scale $tracking $hours${if (extras) "" else " bare"}"
                        val (bitmap, scene) = Renderer.draw(context, design, style, w, h, 0.5f, state.now, data(state, city), Long.MAX_VALUE)
                        bitmap.recycle()
                        scene.texts.forEachIndexed { i, a ->
                            if (a.box.left < MARGIN || a.box.right > w - MARGIN || a.box.top < MARGIN || a.box.bottom > h - MARGIN || a.bottom > h) {
                                failures += "$at: \"${a.text}\" leaves the tile ${a.box}"
                            }
                            if (a.cut && a.role != TextRole.NAME) failures += "$at: \"${a.text}\" is cut"
                            scene.texts.drop(i + 1).forEach { b -> if (RectF.intersects(a.box, b.box)) failures += "$at: \"${a.text}\" meets \"${b.text}\"" }
                        }
                    }
                }
            }
        }
        // The first of each design and box: one fault shows in every font and setting at once.
        val told = failures.groupBy { it.split(' ').take(2) to it.substringAfterLast("\" ").substringBefore(' ') }.map { (_, at) -> "${at.size} like ${at.first()}" }
        assertTrue("${failures.size} failures\n" + told.joinToString("\n"), failures.isEmpty())
    }

    /** Every string's contrast with what is drawn behind it, at its least favourable tenth. */
    private fun contrasts(design: WidgetDesign, size: SizeClass, state: DataState, theme: String, accent: AccentColour): List<Pair<String, Float>> {
        val w = size.widthDp.toFloat()
        val h = size.heightDp.toFloat()
        val palette = InstrumentPalette.of(theme == "dark")
        val style = palette.applyTo(design.defaults.copy(accent = accent.argb)).with(themeToggle.key, theme).with(liveToggle.key, state.live)
        val inputs = SceneInputs(context, design, style, data(state, null), state.now)
        fun bitmap() = Bitmap.createBitmap((w * 2).toInt(), (h * 2).toInt(), Bitmap.Config.ARGB_8888)

        /** The tile, and a [covers] entry for each string apart; with [words] false the strings are left out of the tile. */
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
            canvas.drawColor(palette.tileTop)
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
        return scene.texts.zip(tile.covers).filter { (mark, _) -> mark.role != TextRole.TEXTURE }.map { (mark, cover) ->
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

    @Test
    fun everyStringReadsInEveryAccent() {
        val failures = mutableListOf<String>()
        for (design in designs) for (size in design.sizes) for (state in Shots.states(design.category)) for (theme in listOf("dark", "light")) for (accent in AccentColour.entries) {
            contrasts(design, size, state, theme, accent).forEach { (text, ratio) ->
                if (ratio < READABLE) failures += "%.2f".format(ratio) + " ${design.id} ${size.id} ${state.id} $theme ${accent.label}: \"$text\""
            }
        }
        assertTrue("${failures.size} failures\n" + failures.sorted().joinToString("\n"), failures.isEmpty())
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

    /** Four looks by three fonts in one picture per design and size: both themes, both ends of the text size, three accents. */
    @Test
    fun looks() {
        val options = RoborazziOptions(
            recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
            compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f),
        )
        val fonts = listOf("sans" to 300, "serif" to 400, "dot" to 700)
        val accents = listOf(AccentColour.EMBER, AccentColour.CITRON, AccentColour.IRIS)
        for (design in designs) for (size in design.sizes) {
            val w = ceil(size.widthDp * Shots.DENSITY).toInt()
            val h = ceil(size.heightDp * Shots.DENSITY).toInt()
            val sheet = Bitmap.createBitmap(4 * (w + 24) + 24, 3 * (h + 24) + 24, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet).apply { drawColor(0xFF7C8088.toInt()) }
            fonts.forEachIndexed { row, (font, weight) ->
                listOf("dark" to 0.8f, "dark" to 1.3f, "light" to 0.8f, "light" to 1.3f).forEachIndexed { column, (theme, scale) ->
                    val style = design.defaults.copy(font = font, weight = weight, scale = scale, accent = accents[row].argb).with(themeToggle.key, theme)
                    val (bitmap, _) = Renderer.draw(
                        context, design, style, size.widthDp.toFloat(), size.heightDp.toFloat(), Shots.DENSITY, Fixed.now, data(DataState.FULL, null), Long.MAX_VALUE,
                    )
                    canvas.drawBitmap(bitmap, 24f + column * (w + 24f), 24f + row * (h + 24f), null)
                    bitmap.recycle()
                }
            }
            sheet.captureRoboImage("src/test/snapshots/instrument/${design.id}_${size.id}.png", options)
            sheet.recycle()
        }
    }

    private companion object {
        /** WCAG AA for large text and interface marks, 3:1 to one decimal. */
        const val READABLE = 2.95f
    }
}

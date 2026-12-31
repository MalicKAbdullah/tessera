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
import com.malickabdullah.tessera.data.SkyPlace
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
import com.malickabdullah.tessera.engine.TextMark
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.WidgetCollection
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.contrastLuminance
import com.malickabdullah.tessera.engine.liveToggle
import com.malickabdullah.tessera.engine.themeToggle
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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

    /** Every secondary line the design has, also those it starts without. */
    private fun all(design: WidgetDesign, style: Style) = Shots.optional(design).fold(style) { s, extra -> s.with(extra.key, true) }

    private fun data(state: DataState, city: City?): FixedData =
        if (city == null) FixedData(context, state, ScreenshotEnv.photoDir) else Named(context, state, city)

    /** The full data of a state, for a city with another name. */
    private class Named(context: Context, state: DataState, city: City) : FixedData(context, state, ScreenshotEnv.photoDir) {
        override val content = super.content.copy(city = city)
    }

    @Test
    fun nothingClipsOrCollidesAndOnlyNamesAreCut() {
        val cities = listOf(null, City("Thiruvananthapuram Metropolitan Region", "", 8.5, 76.9, "Asia/Kolkata"), City("القاهرة الجديدة", "", 30.0, 31.5, "Africa/Cairo"))
        val failures = sortedSetOf<String>()
        for (design in designs) for ((w, h) in boxes(design)) for (state in Shots.states(design.category) + DataState.LONG + DataState.LONG12) {
            for (font in Fonts.families) for (weight in listOf(font.faces.minOf { it.weight }, font.faces.maxOf { it.weight })) for ((scale, tracking) in listOf(0.8f to -0.05f, 1.3f to 0.2f)) {
                for (hours in listOf("12", "24")) for (extras in listOf(true, false)) {
                    for (city in if (design.id.startsWith("weather")) cities else cities.take(1)) {
                        val chosen = design.defaults.copy(font = font.key, weight = weight, scale = scale, tracking = tracking)
                            .with("hours", hours).with(liveToggle.key, state.live)
                        val style = if (extras) all(design, chosen) else bare(design, chosen)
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

    /** A string of a widget and its solid pixels. */
    private class Lettering(val mark: TextMark, val color: Int, val solid: List<Int>)

    /** A widget at two pixels to the dp: as drawn, as drawn without its strings, and those strings one by one. */
    private class Layers(val width: Int, val front: IntArray, val back: IntArray, val letterings: List<Lettering>)

    private fun layers(design: WidgetDesign, style: Style, w: Float, h: Float, state: DataState, dark: Boolean): Layers {
        val inputs = SceneInputs(context, design, style, data(state, null), state.now)
        fun bitmap() = Bitmap.createBitmap((w * 2).toInt(), (h * 2).toInt(), Bitmap.Config.ARGB_8888)

        /** The pixels, giving up the bitmap: thousands are drawn here. */
        fun Bitmap.take() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height); recycle() }

        /** The tile, and a [covers] entry for each string apart; with [words] false the strings are left out of the tile. */
        class Tile(bitmap: Bitmap, val words: Boolean) : Canvas(bitmap) {
            val covers = mutableListOf<Pair<Int, List<Int>>>()

            override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
                if (words) return super.drawText(text, x, y, paint)
                val cover = bitmap()
                @Suppress("DEPRECATION")
                Canvas(cover).apply { setMatrix(this@Tile.matrix) }.drawText(text, x, y, Paint(paint).apply { shader = null; color = Color.WHITE })
                val inside = cover.take()
                covers += paint.color to inside.indices.filter { Color.alpha(inside[it]) == 255 }
            }
        }

        fun draw(words: Boolean): Triple<IntArray, Tile, Scene> {
            val bitmap = bitmap()
            val canvas = Tile(bitmap, words)
            canvas.drawColor(InstrumentPalette.of(dark).tileTop)
            canvas.scale(2f, 2f)
            val scene = Scene(inputs, canvas, w, h, 2f, Long.MAX_VALUE).also(design::draw)
            return Triple(bitmap.take(), canvas, scene)
        }
        val (front, _, scene) = draw(words = true)
        val (back, tile, _) = draw(words = false)
        assertEquals("one drawText per string", scene.texts.size, tile.covers.size)
        return Layers((w * 2).toInt(), front, back, scene.texts.zip(tile.covers) { mark, (color, solid) -> Lettering(mark, color, solid) })
    }

    private fun ratio(a: Int, b: Int): Float {
        val (x, y) = contrastLuminance(a) to contrastLuminance(b)
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    /** Every string's contrast with what is drawn behind it, at its least favourable tenth. */
    private fun contrasts(design: WidgetDesign, size: SizeClass, state: DataState, theme: String, accent: AccentColour): List<Pair<String, Float>> {
        val dark = theme == "dark"
        val style = InstrumentPalette.of(dark).applyTo(design.defaults.copy(accent = accent.argb)).with(themeToggle.key, theme).with(liveToggle.key, state.live)
        val layers = layers(design, style, size.widthDp.toFloat(), size.heightDp.toFloat(), state, dark)
        return layers.letterings.filter { it.mark.role != TextRole.TEXTURE }.map { lettering ->
            val ratios = lettering.solid.map { ratio(layers.front[it], layers.back[it]) }.sorted()
            assertTrue("\"${lettering.mark.text}\" has no solid pixel to judge", ratios.isNotEmpty())
            lettering.mark.text to ratios[ratios.size / 10]
        }
    }

    /** One launcher row, the lowest tile that is not one, and the size a widget is placed at. */
    private val heights = listOf(ROW, 131f, 170f)

    /**
     * No drawing runs over or under a string, and in one row the main figure
     * is there at a size read at arm's length.
     */
    @Test
    fun noDrawingMeetsAStringAndOneRowReads() {
        val failures = sortedSetOf<String>()
        for (design in designs) for (size in design.sizes - SizeClass.LARGE) for (h in heights) for (state in Shots.states(design.category) + DataState.LONG + DataState.LONG12) {
            for (scale in listOf(1f, 1.3f)) for (extras in listOf(true, false)) {
                val chosen = InstrumentPalette.of(false).applyTo(design.defaults).copy(scale = scale).with(themeToggle.key, "light").with(liveToggle.key, state.live)
                    .with("hours", if (state == DataState.LONG12) "12" else "24")
                val style = if (extras) all(design, chosen) else bare(design, chosen)
                val at = "${design.id} ${size.id} ${h.toInt()} ${state.id} x$scale${if (extras) "" else " bare"}"
                val layers = layers(design, style, rowWidth(size), h, state, dark = false)
                val words = layers.letterings.filter { it.mark.role != TextRole.TEXTURE }
                val tallest = words.maxOfOrNull { it.mark.box.height() } ?: 0f
                if (h == ROW && tallest < FIGURE_DP && design.id !in drawn) failures += "$at: small: the largest string is $tallest dp high"
                for (lettering in words) {
                    val text = lettering.mark.text
                    val over = lettering.solid.count { ratio(layers.front[it], lettering.color) > SEEN } / lettering.solid.size.toFloat()
                    if (over > HINGE) failures += "$at: over: a drawing covers ${(over * 100).toInt()}% of \"$text\""
                    val box = lettering.mark.box
                    val behind = (0 until (box.height() * 2).toInt()).flatMap { y ->
                        val row = ((box.top * 2).toInt() + y) * layers.width
                        (0 until (box.width() * 2).toInt()).map { x -> layers.back[row + (box.left * 2).toInt() + x] }
                    }
                    val ground = behind.groupingBy { it }.eachCount().maxBy { it.value }.key
                    val met = behind.count { ratio(it, ground) > SEEN } / behind.size.toFloat()
                    if (met > HINGE) failures += "$at: under: a drawing runs through ${(met * 100).toInt()}% of the ground of \"$text\""
                }
            }
        }
        val told = failures.groupBy { it.substringBefore(' ') to it.substringAfter(": ").substringBefore(':') }.map { (_, at) -> "${at.size} like ${at.first()}" }
        assertTrue("${failures.size} failures\n" + told.joinToString("\n"), failures.isEmpty())
    }

    /** Every design with a layout of its own for one launcher row: with its secondary lines, without them, and in its last data state. */
    @Test
    fun oneRow() {
        for (design in designs.filter { it.id !in sameInARow }) for (size in design.sizes - SizeClass.LARGE) {
            val w = ceil(rowWidth(size) * Shots.DENSITY).toInt()
            val h = ceil(ROW * Shots.DENSITY).toInt()
            val sheet = Bitmap.createBitmap(w + 48, 3 * (h + 24) + 24, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet).apply { drawColor(0xFF7C8088.toInt()) }
            val full = design.defaults.with(themeToggle.key, "light")
            listOf(full to DataState.FULL, bare(design, full).with(themeToggle.key, "dark") to DataState.FULL, full to Shots.states(design.category).last()).forEachIndexed { row, (style, state) ->
                val (bitmap, _) = Renderer.draw(
                    context, design, style.with(liveToggle.key, state.live), rowWidth(size), ROW, Shots.DENSITY, state.now, data(state, null), Long.MAX_VALUE,
                )
                canvas.drawBitmap(bitmap, 24f, 24f + row * (h + 24f), null)
                bitmap.recycle()
            }
            sheet.captureRoboImage(
                "src/test/snapshots/instrument/row/${design.id}_${size.id}.png",
                RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5), compareOptions = ScreenshotEnv.compareOptions),
            )
            sheet.recycle()
        }
    }

    private fun rowWidth(size: SizeClass) = if (size == SizeClass.SMALL) 179f else 391f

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

    /** The data of a full widget for a city in [zone], one this phone does not know, or none. */
    private class Tokyo(context: Context, zone: String?) : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
        override val skyPlace = City("Tokyo", "Japan", 35.69, 139.69, zone).let { SkyPlace(it.name, it.latitude, it.longitude, it.zone, it.zoneName != null) }
    }

    private fun sunWords(id: String, zone: String?): List<String> {
        val design = designs.single { it.id == id }
        fun texts(w: Float, h: Float, style: Style): List<TextMark> {
            val (bitmap, scene) = Renderer.draw(context, design, style, w, h, 1f, Fixed.now, Tokyo(context, zone), Long.MAX_VALUE)
            bitmap.recycle()
            return scene.texts
        }
        for ((w, h) in boxes(design)) for (font in Fonts.families) {
            val cut = texts(w, h, design.defaults.copy(font = font.key, scale = 1.3f, tracking = 0.2f)).filter { it.cut }
            assertTrue("$id $zone $w x $h ${font.key}: ${cut.map { it.text }}", cut.isEmpty())
        }
        return texts(350f, 170f, design.defaults).map { it.text }
    }

    /** The phone is in Berlin at 09:41, where it is 16:41 in Tokyo and the sun sets there at 17:27. */
    @Test
    fun theSunIsToldOnTheCitysClock() {
        val tokyo = "Asia/Tokyo"
        val window = sunWords("sky.window_instrument", tokyo)
        assertTrue("$window", window.containsAll(listOf("05:35", "17:27", "Sunset in 47 min")))
        val golden = sunWords("sky.golden_instrument", tokyo)
        assertTrue("$golden", golden.any { it.startsWith("16:") || it.startsWith("17:") })
        for (id in listOf("sky.window_instrument", "sky.golden_instrument")) {
            val unzoned = sunWords(id, null)
            assertTrue("$unzoned", unzoned.any { it.startsWith("Tap to choose") } && unzoned.none { ':' in it })
            val unknown = sunWords(id, "Europe/Not_Yet_Known")
            assertTrue("$unknown", unknown.any { it.startsWith("A system update") } && unknown.none { ':' in it || "choose" in it })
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

    /** Four looks by three fonts in one picture per design and size: both themes, both ends of the text size, three accents. */
    @Test
    fun looks() {
        val options = RoborazziOptions(
            recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
            compareOptions = ScreenshotEnv.compareOptions,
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

        /** The height in dp of one row on a phone's launcher. */
        const val ROW = 95f

        /** The least capital height in dp of the largest string in one row. */
        const val FIGURE_DP = 10f

        /** A luminance ratio the eye separates; squared paper and shadows stay under it. */
        const val SEEN = 1.6f

        /** The share of a string a flip card's hinge may take. */
        const val HINGE = 0.06f

        /** Designs that draw one row as they draw every other size. */
        val sameInARow = setOf(
            "clock.dial_instrument", "clock.day_instrument", "clock.flip_instrument", "clock.ruler_instrument", "clock.station_instrument",
            "clock.words_instrument", "battery.recorder_instrument", "calendar.wall_instrument", "calendar.glass_instrument",
            "note.typewriter_instrument", "habits.switches_instrument",
        )

        /** Designs with no figure to be large: the drawing is the reading, or the words are the user's or a quotation. */
        val drawn = setOf(
            "clock.dial_instrument", "clock.day_instrument", "clock.lcd_instrument", "clock.station_instrument",
            "calendar.wall_instrument", "calendar.ruler_instrument", "habits.pegboard_instrument", "habits.switches_instrument",
            "photo.frame_instrument", "sky.porthole_instrument",
            "note.sticky_instrument", "note.typewriter_instrument", "note.clipboard_instrument",
        )
    }
}

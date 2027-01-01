package com.malickabdullah.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.dateFormatToggle
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The date order the user picks is the one drawn, whole and on the tile. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class DateFormatTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private class Line(val text: String, val left: Float, val right: Float)

    private class Recorder : Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
        val lines = mutableListOf<Line>()

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            val width = paint.measureText(text)
            val left = when (paint.textAlign) {
                Paint.Align.CENTER -> x - width / 2f
                Paint.Align.RIGHT -> x - width
                else -> x
            }
            // A design may scale the canvas to its own units; the tile is in dp.
            val ends = floatArrayOf(left, y, left + width, y)
            @Suppress("DEPRECATION")
            matrix.mapPoints(ends)
            lines += Line(text, ends[0], ends[2])
        }
    }

    private val shapes = mapOf(
        "yyyy/MM/dd" to Regex("""\d{4}/\d\d/\d\d"""),
        "MM/dd/yyyy" to Regex("""\d\d/\d\d/\d{4}"""),
        "dd/MM/yyyy" to Regex("""\d\d/\d\d/\d{4}"""),
        "dd.MM.yyyy" to Regex("""\d\d\.\d\d\.\d{4}"""),
        "yyyy-MM-dd" to Regex("""\d{4}-\d\d-\d\d"""),
    )

    private val offering = Registry.designs.filter { dateFormatToggle in it.toggles }

    @Test
    fun `every order offered is drawn whole and inside the tile`() {
        ScreenshotEnv.apply(context)
        assertEquals(shapes.keys, dateFormatToggle.options.map { it.first }.toSet() - dateFormatToggle.default)
        val failures = mutableListOf<String>()
        for (design in offering) {
            for ((pattern, shape) in shapes) {
                var shown = false
                for (size in design.sizes) for (state in listOf(DataState.FULL, DataState.LONG)) {
                    val canvas = Recorder()
                    val style = design.defaults.with(dateFormatToggle.key, pattern)
                    val data = FixedData(context, state, ScreenshotEnv.photoDir)
                    val (w, h) = size.widthDp.toFloat() to size.heightDp.toFloat()
                    design.draw(Scene(SceneInputs(context, design, style, data, Fixed.now), canvas, w, h, 1f, Long.MAX_VALUE))
                    val dates = canvas.lines.filter { shape.containsMatchIn(it.text) }
                    shown = shown || dates.isNotEmpty()
                    dates.filter { it.left < 0f || it.right > w }.forEach { failures += "${design.id} ${size.id} $state: ${it.text} from ${it.left} to ${it.right}" }
                    canvas.lines.filter { Regex("""\d[/.-]?…""").containsMatchIn(it.text) }.forEach { failures += "${design.id} ${size.id} $state: cut to ${it.text}" }
                }
                if (!shown) failures += "${design.id} never shows $pattern"
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `a widget keeps its own wording until the user picks an order`() {
        ScreenshotEnv.apply(context)
        assertTrue(offering.size >= 10)
        for (design in offering) {
            val inputs = SceneInputs(context, design, design.defaults, FixedData(context, DataState.FULL, ScreenshotEnv.photoDir), Fixed.now)
            assertEquals(design.id, "d MMM", inputs.datePattern("d MMM", "EEE "))
        }
    }
}

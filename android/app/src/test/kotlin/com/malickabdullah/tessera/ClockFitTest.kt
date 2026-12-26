package com.malickabdullah.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextClock
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.ClockText
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.engine.Overlay
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Clocks the engine draws: in the user's font, inside their tile at every time of day, and redrawn whenever they change. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class ClockFitTest {
    private lateinit var context: Context

    private val clocks = listOf("clock.matrix", "clock.stack", "clock.minimal", "clock.dual", "sky.dial").map(Registry::design)

    /** Midnight, the widest hours in proportional faces, and the longest dates. */
    private val moments = listOf(0 to 0, 10 to 8, 20 to 0, 22 to 58, 23 to 44).map { (h, m) -> Fixed.now.withHour(h).withMinute(m) } +
        Fixed.now.withMonth(9).withDayOfMonth(23) + Fixed.now.withMonth(12).withDayOfMonth(26)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ScreenshotEnv.apply(context)
    }

    private val data get() = FixedData(context, DataState.FULL, ScreenshotEnv.photoDir)

    private class Line(val text: String, val x: Float, val size: Float, val width: Float, val face: Typeface?) {
        val end get() = x + width
    }

    private class Recorder : Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
        val lines = mutableListOf<Line>()

        override fun drawText(text: String, x: Float, y: Float, paint: Paint) {
            val width = paint.measureText(text)
            val left = when (paint.textAlign) {
                Paint.Align.CENTER -> x - width / 2f
                Paint.Align.RIGHT -> x - width
                else -> x
            }
            lines += Line(text, left, paint.textSize, width, paint.typeface)
        }
    }

    private fun lines(design: WidgetDesign, style: Style, w: Float, h: Float, at: ZonedDateTime): List<Line> {
        val canvas = Recorder()
        design.draw(Scene(SceneInputs(context, design, style, data, at), canvas, w, h, 1f, Long.MAX_VALUE))
        return canvas.lines
    }

    private fun times(at: ZonedDateTime) = TIMES.map { ClockText.format(it, at, caps = false) }

    private fun dates(at: ZonedDateTime) =
        DATES.flatMap { listOf(ClockText.format(it, at, caps = false), ClockText.format(it, at, caps = true)) }

    /** The placed sizes and the boxes a widget can be resized to. */
    private fun boxes(design: WidgetDesign) =
        design.sizes.map { it.widthDp.toFloat() to it.heightDp.toFloat() } + listOf(110f to 50f, 110f to 110f, 350f to 50f, 110f to 350f, 250f to 110f)

    @Test
    fun `a clock is in the user's font and one size all day, and stays on its tile`() {
        val failures = mutableListOf<String>()
        for (design in clocks) for ((w, h) in boxes(design).filter { it.second >= 110f }) for (family in Fonts.families) for (face in family.faces) for (hours in listOf("12", "24")) for (scale in listOf(1f, 1.5f)) {
            val style = design.defaults.copy(font = family.key, weight = face.weight, scale = scale).with("hours", hours)
            val name = "${design.id} ${w.toInt()}x${h.toInt()} ${family.key}${face.weight} h$hours x$scale"
            val chosen = Fonts.typeface(context, face)
            val sizes = moments.map { at ->
                val drawn = lines(design, style, w, h, at)
                drawn.filter { it.text in times(at) + dates(at) && (it.x < -0.5f || it.end > w + 0.5f) }.forEach { failures += "$name $at: \"${it.text}\" from ${it.x} to ${it.end}" }
                val time = drawn.filter { it.text in times(at) }.maxBy { it.size }
                if (time.face != chosen) failures += "$name: \"${time.text}\" is in another font"
                time.size
            }
            if (sizes.distinct().size > 1) failures += "$name changes size: ${sizes.distinct()}"
        }
        assertTrue("${failures.size}:\n" + failures.take(40).joinToString("\n"), failures.isEmpty())
    }

    /** What the bitmap shows has to be in the live key, or the home screen keeps an old picture. */
    @Test
    fun `whatever a new minute or day changes on a widget is redrawn`() {
        val failures = mutableListOf<String>()
        for (design in clocks + listOf("clock.words", "clock.dial", "calendar.classic").map(Registry::design)) for (size in design.sizes) for ((what, later) in listOf("minute" to Fixed.now.plusMinutes(1), "day" to Fixed.now.plusDays(1))) {
            fun key(at: ZonedDateTime) = design.liveKey(SceneInputs(context, design, design.defaults, data, at))
            fun picture(at: ZonedDateTime) =
                Renderer.draw(context, design, design.defaults, size.widthDp.toFloat(), size.heightDp.toFloat(), 1f, at, data, Long.MAX_VALUE).first
            if (key(Fixed.now) != key(later)) continue
            val (before, after) = picture(Fixed.now) to picture(later)
            if (!before.sameAs(after)) failures += "${design.id} ${size.id}: a new $what"
            before.recycle()
            after.recycle()
        }
        assertTrue("${failures.size}:\n" + failures.joinToString("\n"), failures.isEmpty())
        assertEquals(emptyList<String>(), clocks.filter { it.cadence != Cadence.MINUTE }.map { it.id })
    }

    /** Android 12 lets the user take exact alarms away, and a clock that turns late is wrong. */
    @Test
    fun `without exact alarms a clock shows no time`() {
        val late = object : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
            override val exactAlarms = false
        }
        for (design in clocks + Registry.design("clock.words")) for ((w, h) in boxes(design)) {
            val canvas = Recorder()
            design.draw(Scene(SceneInputs(context, design, design.defaults, late, Fixed.now), canvas, w, h, 1f, Long.MAX_VALUE))
            assertEquals(design.id, listOf("Not allowed to keep time", "Tap to allow alarms"), canvas.lines.map { it.text })
            canvas.lines.forEach { assertTrue("${design.id} $w x $h: $it", it.x >= 0f && it.end <= w) }
        }
    }

    @Test
    fun `only ticking seconds are left to the launcher, and they fit in the system font`() {
        val hosts = listOf(context, context.createPackageContext(context.packageName, Context.CONTEXT_RESTRICTED))
        for (design in Registry.designs) {
            val ticking = design.toggles.any { it.key == "seconds" }
            val placed = design.sizes.map { it.widthDp.toFloat() to it.heightDp.toFloat() }
            for ((w, h) in if (ticking) boxes(design) else placed) for (scale in listOf(1f, 1.5f)) {
                val style = design.defaults.copy(scale = scale).let { if (ticking) it.with("seconds", true) else it }
                val views = Renderer.build(context, design, style, w, h, null, Fixed.now, data)
                for (host in hosts) {
                    val found = textClocks(views.apply(host, FrameLayout(host)), w, h)
                    assertEquals("${design.id} $w x $h", if (ticking) 1 else 0, found.size)
                    found.forEach { clock ->
                        assertEquals(Typeface.DEFAULT, clock.typeface)
                        val room = clock.width - clock.paddingLeft - clock.paddingRight
                        val widest = (0..59).maxOf { ceil(Layout.getDesiredWidth("%02d".format(it), clock.paint)).toInt() }
                        assertTrue("${design.id} $w x $h: seconds are $widest px in $room px", widest <= room)
                    }
                }
            }
        }
    }

    @Test
    fun `animation frames stay inside the card's rounded corners`() {
        val design = Registry.design("battery.numeric")
        val size = SizeClass.WIDE
        val (_, scene) = Renderer.draw(
            context, design, design.defaults, size.widthDp.toFloat(), size.heightDp.toFloat(), 3f, Fixed.now,
            FixedData(context, DataState.LONG, context.cacheDir), Long.MAX_VALUE,
        )
        val wave = scene.overlays.filterIsInstance<Overlay.Flipper>().single()
        for (frame in wave.frames) {
            assertEquals(0, Color.alpha(frame.getPixel(0, 0)))
            assertEquals(0, Color.alpha(frame.getPixel(frame.width - 1, 0)))
        }
    }

    private fun textClocks(root: View, w: Float, h: Float): List<TextClock> {
        val density = root.resources.displayMetrics.density
        val (wPx, hPx) = (w * density).roundToInt() to (h * density).roundToInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, wPx, hPx)
        fun collect(view: View): List<TextClock> = when (view) {
            is TextClock -> listOf(view)
            is ViewGroup -> (0 until view.childCount).flatMap { collect(view.getChildAt(it)) }
            else -> emptyList()
        }
        return collect(root)
    }

    private companion object {
        val DATES = listOf("EEE dd MMM", "EEE d MMM", "EEEE, d MMMM", "EEE, d MMMM", "EEEE", "d MMM")
        val TIMES = listOf("HH:mm", "h:mm", "HH", "hh", "h", "mm")
    }
}

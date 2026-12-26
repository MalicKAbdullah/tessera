package com.malickabdullah.tessera

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextClock
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.engine.Overlay
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Inflates the real RemoteViews and checks every TextClock against every
 * string it can show, both with the app's own context (the in-app preview,
 * bundled fonts) and with a restricted one (what an Android 12+ launcher
 * uses, which draws the system face).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class ClockFitTest {
    private lateinit var context: Context
    private lateinit var launcher: Context
    private val strings = HashMap<String, Set<String>>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ScreenshotEnv.apply(context)
        launcher = context.createPackageContext(context.packageName, Context.CONTEXT_RESTRICTED)
    }

    @Test
    fun `an Android 12 launcher draws live text in the system face, the app preview in the bundled one`() {
        val design = Registry.design("clock.matrix")
        assertNotEquals(Typeface.DEFAULT, clocks(context, design, SizeClass.WIDE, design.defaults).first().typeface)
        assertEquals(Typeface.DEFAULT, clocks(launcher, design, SizeClass.WIDE, design.defaults).first().typeface)
    }

    @Test
    fun `animation frames stay inside the card's rounded corners`() {
        val design = Registry.design("battery.numeric")
        val data = FixedData(context, DataState.LONG, context.cacheDir)
        val size = SizeClass.WIDE
        val (_, scene) = Renderer.draw(context, design, design.defaults, size.widthDp.toFloat(), size.heightDp.toFloat(), 3f, Fixed.now, data, Long.MAX_VALUE)
        val wave = scene.overlays.filterIsInstance<Overlay.Flipper>().single()
        for (frame in wave.frames) {
            assertEquals(0, Color.alpha(frame.getPixel(0, 0)))
            assertEquals(0, Color.alpha(frame.getPixel(frame.width - 1, 0)))
        }
    }

    @Test
    fun `the Dot Matrix preview keeps both digits of ten o'clock`() {
        val design = Registry.design("clock.matrix")
        design.sizes.forEach { size ->
            val hours = clocks(context, design, size, design.defaults).first { it.format24Hour.startsWith("H") }
            hours.text = "10"
            relayout(hours)
            assertEquals("${size.id} wraps \"10\"", 1, hours.layout.lineCount)
        }
    }

    @Test
    fun `every live clock fits its widest string on one line`() {
        val failures = mutableListOf<String>()
        Registry.designs.filter { design -> design.sizes.any { clocks(context, design, it, design.defaults).isNotEmpty() } }.forEach { design ->
            val formats = if (design.toggles.any { it.key == hourFormatToggle.key }) listOf("12", "24") else listOf(null)
            design.sizes.forEach { size ->
                Fonts.families.forEach { family ->
                    family.faces.forEach { face ->
                        formats.forEach { hours ->
                            listOf(1f, 1.5f).forEach { scale ->
                                val toggles = JSONObject(design.defaults.toggles.toString())
                                if (hours != null) toggles.put(hourFormatToggle.key, hours)
                                if (design.toggles.any { it.key == "seconds" }) toggles.put("seconds", true)
                                val style = design.defaults.copy(font = family.key, weight = face.weight, scale = scale, toggles = toggles)
                                val name = "${design.id} ${size.id} ${family.key} ${face.weight} h$hours x$scale"
                                listOf("preview" to context, "launcher" to launcher).forEach { (host, hostContext) ->
                                    clocks(hostContext, design, size, style).forEach { clock -> overflow(clock)?.let { failures += "$name $host: $it" } }
                                }
                            }
                        }
                    }
                }
            }
        }
        val designs = failures.groupingBy { it.substringBefore(" x") }.eachCount().keys.map { it.substringBefore(' ') }.distinct()
        assertTrue("${failures.size} clipped in $designs:\n" + failures.take(60).joinToString("\n"), failures.isEmpty())
    }

    /** Widgets resize freely down to the providers' minResizeWidth x minResizeHeight. */
    @Test
    fun `live clocks still fit after the widget is resized`() {
        val boxes = listOf(110f to 50f, 110f to 110f, 350f to 50f, 110f to 350f, 250f to 110f)
        val failures = Registry.designs.filter { design -> design.sizes.any { clocks(context, design, it, design.defaults).isNotEmpty() } }
            .flatMap { design ->
                boxes.flatMap { (w, h) ->
                    listOf("preview" to context, "launcher" to launcher).flatMap { (host, hostContext) ->
                        clocks(hostContext, design, w, h, design.defaults).mapNotNull { clock ->
                            overflow(clock)?.let { "${design.id} ${w.toInt()}x${h.toInt()} $host: $it" }
                        }
                    }
                }
            }
        assertTrue("${failures.size} clipped:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    /** The first string that would wrap or be cut off, or null. */
    private fun overflow(clock: TextClock): String? {
        val width = clock.width - clock.paddingLeft - clock.paddingRight
        return listOf(clock.format12Hour, clock.format24Hour).distinct().firstNotNullOfOrNull { format ->
            strings.getOrPut(format.toString()) { allStrings(format.toString()) }
                .map { clock.transformationMethod?.getTransformation(it, clock) ?: it }
                .firstOrNull { ceil(Layout.getDesiredWidth(it, clock.paint)) > width }
                ?.let { "\"$it\" is ${ceil(Layout.getDesiredWidth(it, clock.paint)).toInt()}px in ${width}px" }
        }
    }

    private fun allStrings(format: String): Set<String> {
        val date = format.any { it in "EdM" }
        val calendar = GregorianCalendar(2026, Calendar.JANUARY, 1, 0, 0, 0)
        return (0 until if (date) 7 * 366 else 24 * 60).mapTo(mutableSetOf()) {
            DateFormat.format(format, calendar).toString().also { calendar.add(if (date) Calendar.DAY_OF_MONTH else Calendar.MINUTE, 1) }
        }.also { set -> if (format == "ss") (0..59).forEach { set.add("%02d".format(it)) } }
    }

    private fun clocks(host: Context, design: WidgetDesign, size: SizeClass, style: Style) =
        clocks(host, design, size.widthDp.toFloat(), size.heightDp.toFloat(), style)

    private fun clocks(host: Context, design: WidgetDesign, w: Float, h: Float, style: Style): List<TextClock> {
        val views = Renderer.build(context, design, style, w, h, null, Fixed.now, FixedData(context, DataState.FULL, ScreenshotEnv.photoDir))
        val density = host.resources.displayMetrics.density
        val root = views.apply(host, FrameLayout(host))
        val wPx = (w * density).roundToInt()
        val hPx = (h * density).roundToInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, wPx, hPx)
        return mutableListOf<TextClock>().also { collect(root, it) }
    }

    private fun relayout(view: View) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(view.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(view.height, View.MeasureSpec.EXACTLY),
        )
        view.layout(view.left, view.top, view.right, view.bottom)
    }

    private fun collect(view: View, into: MutableList<TextClock>) {
        if (view is TextClock) into += view
        if (view is ViewGroup) (0 until view.childCount).forEach { collect(view.getChildAt(it), into) }
    }
}

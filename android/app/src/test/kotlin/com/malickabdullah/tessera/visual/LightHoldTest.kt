package com.malickabdullah.tessera.visual

import android.content.Context
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.data.CalendarState
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.visual.Shots.with
import com.malickabdullah.tessera.data.WeatherState
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SizeClass
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.util.Locale

/** Contents that stretch a layout further than the shared states do. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class LightHoldTest {
    private lateinit var context: Context

    private val boxes = SizeClass.entries.map { it.widthDp.toFloat() to it.heightDp.toFloat() } +
        listOf(110f to 110f, 170f to 80f, 350f to 80f, 140f to 230f, 260f to 200f)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ScreenshotEnv.apply(context)
    }

    private class Holding(
        context: Context,
        weather: WeatherState? = null,
        events: Int? = null,
    ) : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
        override val weather = weather ?: super.weather
        override val calendar = events?.let { CalendarState(true, Fixed.events.drop(1).take(it)) } ?: super.calendar
    }

    /** Draws [id] in every box, font and text size; returns what was said, and records what clips or collides. */
    private fun hold(id: String, data: FixedData, at: String, failures: MutableSet<String>, vararg options: Pair<String, String>): List<Scene> {
        val design = Registry.designs.first { it.id == id }
        return boxes.flatMap { (w, h) ->
            Fonts.families.flatMap { font ->
                listOf(0.8f, 1.3f).map { scale ->
                    var style = design.defaults.copy(font = font.key, scale = scale)
                    options.forEach { (key, value) -> style = style.with(key, value) }
                    val (bitmap, scene) = Renderer.draw(context, design, style, w, h, 0.5f, Fixed.now, data, Long.MAX_VALUE)
                    bitmap.recycle()
                    val where = "$id ${w.toInt()}x${h.toInt()} $at ${font.key} x$scale"
                    scene.texts.forEachIndexed { i, a ->
                        if (a.box.left < 5f || a.box.right > w - 5f || a.box.top < 5f || a.bottom > h) failures += "$where: \"${a.text}\" leaves the tile"
                        scene.texts.drop(i + 1).forEach { b -> if (RectF.intersects(a.box, b.box)) failures += "$where: \"${a.text}\" meets \"${b.text}\"" }
                    }
                    scene
                }
            }
        }
    }

    @Test
    fun theWeekHoldsInFahrenheitAndInLongLanguages() {
        val base = Fixed.weather(Duration.ofMinutes(12))
        // Three figures above zero and two below it.
        val extreme = base.copy(daily = base.daily.mapIndexed { i, day -> day.copy(high = if (i % 2 == 0) 43f else -18f, low = -29f) })
        val failures = sortedSetOf<String>()
        val before = Locale.getDefault()
        try {
            for (tag in listOf("en-US", "de-DE", "fi-FI", "el-GR", "ru-RU", "pt-BR", "vi-VN", "ta-IN", "ar-EG", "my-MM")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                hold("weather.week_light", Holding(context, weather = extreme), tag, failures, "units" to "f")
            }
        } finally {
            Locale.setDefault(before)
        }
        assertTrue("${failures.size} failures\n" + failures.take(60).joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theAgendaHoldsNoneOneAndEightEvents() {
        val failures = sortedSetOf<String>()
        for ((count, expected) in listOf(0 to "No events", 1 to "1 event", 8 to "events")) {
            val scenes = hold("calendar.agenda_light", Holding(context, events = count), "$count events", failures)
            assertTrue("$count events must be said", scenes.any { scene -> scene.texts.any { expected in it.text } })
        }
        assertTrue("${failures.size} failures\n" + failures.take(60).joinToString("\n"), failures.isEmpty())
    }
}

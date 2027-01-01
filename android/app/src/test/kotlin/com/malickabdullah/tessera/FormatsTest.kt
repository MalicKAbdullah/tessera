package com.malickabdullah.tessera

import android.content.Context
import android.graphics.RectF
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.malickabdullah.tessera.data.CalendarState
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.engine.Format
import com.malickabdullah.tessera.engine.Registry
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/** The formats: the app's choice, a widget's own, what each option reads as, and that every option fits its tile. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class FormatsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val date = LocalDate.of(2026, 12, 31)

    @Before
    fun setUp() {
        ScreenshotEnv.apply(context)
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
    }

    private fun inputs(id: String, vararg own: Pair<Format, String>): SceneInputs {
        val design = Registry.design(id)
        val style = own.fold(design.defaults) { style, (format, value) -> style.with(format.key, value) }
        return SceneInputs(context, design, style, FixedData(context, DataState.FULL, ScreenshotEnv.photoDir), Fixed.now)
    }

    @Test
    fun `the app's choice reaches a widget with none of its own`() {
        Format.TIME.set(context, "12")
        Format.DATE.set(context, "month")
        Format.WEEK.set(context, "saturday")
        Format.UNITS.set(context, "f")
        val calendar = inputs("calendar.week")
        assertFalse(calendar.use24h)
        assertEquals("Dec 31", calendar.date(date))
        assertEquals(DayOfWeek.SATURDAY, calendar.firstDayOfWeek)
        assertEquals("68°", inputs("weather.now").temperature(20f))
    }

    @Test
    fun `a widget's own choice wins over the app's`() {
        Format.TIME.set(context, "12")
        Format.DATE.set(context, "month")
        val calendar = inputs("calendar.week", Format.TIME to "24", Format.DATE to "dd.MM.yyyy", Format.WEEK to "sunday")
        assertTrue(calendar.use24h)
        assertEquals("31.12.2026", calendar.date(date))
        assertEquals(DayOfWeek.SUNDAY, calendar.firstDayOfWeek)
        // "System" on a widget is the phone's clock, whatever the app says.
        assertTrue(inputs("calendar.week", Format.TIME to "system").use24h)
        assertEquals("31 Dec", inputs("calendar.week", Format.DATE to "design").date(date))
    }

    @Test
    fun `values stored with placed widgets keep their meaning`() {
        val stored = mapOf(
            Format.TIME to listOf("system", "12", "24"),
            Format.DATE to listOf("design", "yyyy/MM/dd", "MM/dd/yyyy", "dd/MM/yyyy", "dd.MM.yyyy", "yyyy-MM-dd"),
            Format.UNITS to listOf("c", "f"),
        )
        stored.forEach { (format, values) -> assertTrue(format.name, format.toggle.options.map { it.first }.containsAll(values)) }
        assertEquals(listOf("hours", "dateFormat", "week", "units"), Format.entries.map { it.key })
        assertEquals("2026-12-31", inputs("countdown.list", Format.DATE to "yyyy-MM-dd").date(date, year = true))
        assertTrue(inputs("weather.now", Format.UNITS to "f").imperial)
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        assertFalse(inputs("weather.now", Format.TIME to "system").use24h)
    }

    @Test
    fun `untouched, the app words things as widgets always have`() {
        assertEquals(listOf("system", "design", "region", "c"), Format.entries.map { it.get(context) })
        val calendar = inputs("calendar.week")
        assertEquals("31 Dec", calendar.date(date))
        assertEquals("Thu 31 December 2026", calendar.date(date, "EEE ", month = "MMMM", year = true))
        assertEquals(DayOfWeek.MONDAY, calendar.firstDayOfWeek)
        assertEquals("16:05", calendar.time(LocalTime.of(16, 5)))
    }

    @Test
    fun `month first is composed from the parts of the date`() {
        val month = inputs("calendar.week", Format.DATE to "month")
        assertEquals("Dec 31", month.date(date))
        assertEquals("Dec 31, 2026", month.date(date, year = true))
        assertEquals("Thursday, December 31", month.date(date, "EEEE, ", month = "MMMM"))
        assertEquals("Thu 31", month.date(date, "EEE ", month = null))
    }

    @Test
    fun `units cover every measure`() {
        val imperial = inputs("weather.now", Format.UNITS to "f")
        assertEquals("-3°", inputs("weather.now").temperature(-2.6f))
        assertEquals("68.0°F", imperial.sensorTemperature(20f))
        assertEquals("31 mph", imperial.speed(50f))
        assertEquals("1.00" to "in", imperial.rain(25.4f))
        assertEquals("29.53" to "inHg", imperial.pressure(1000f))
    }

    @Test
    fun `hours on an axis and clocks with their half apart follow the choice`() {
        val twelve = inputs("calendar.week", Format.TIME to "12")
        val day = inputs("calendar.week", Format.TIME to "24")
        assertEquals("12:30" to "AM", twelve.clockParts(LocalTime.of(0, 30)))
        assertEquals("09:05" to "", day.clockParts(LocalTime.of(9, 5)))
        assertEquals("8p", twelve.hourMark(20))
    }

    @Test
    fun `a format redraws the widget that shows it`() {
        val key = { inputs("clock.matrix").redrawKey }
        val before = key()
        Format.TIME.set(context, "12")
        val twelve = key()
        assertNotEquals(before, twelve)
        Format.DATE.set(context, "month")
        assertNotEquals(twelve, key())
    }

    /** The fixtures with what makes the rarer dates show: events weeks ahead and photos with no caption of their own. */
    private class Rare(context: Context, state: DataState) : FixedData(context, state, ScreenshotEnv.photoDir) {
        private val events = super.calendar.events.map { it.copy(begin = it.begin.plus(Duration.ofDays(20)), end = it.end.plus(Duration.ofDays(20))) }
        override val calendar get() = CalendarState(true, events)
        override val photos get() = super.photos.copy(caption = "")
    }

    private fun drawn(design: WidgetDesign, style: Style, size: SizeClass, state: DataState, rare: Boolean): List<Line> {
        val canvas = Recorder()
        val data = if (rare) Rare(context, state) else FixedData(context, state, ScreenshotEnv.photoDir)
        val inputs = SceneInputs(context, design, style, data, state.now)
        design.draw(Scene(inputs, canvas, size.widthDp.toFloat(), size.heightDp.toFloat(), 1f, Long.MAX_VALUE))
        return canvas.lines
    }

    /** The strings that leave the tile or are cut short, which a longer wording must not add to, as a user's own words may be. */
    private fun faults(lines: List<Line>, size: SizeClass): List<String> {
        val tile = RectF(-0.5f, -0.5f, size.widthDp + 0.5f, size.heightDp + 0.5f)
        val out = lines.filterNot { tile.contains(it.box) }.map { "\"${it.text}\" leaves the tile ${it.box}" }
        // A line that leads with when and ends with the user's own event title gives the title up to the time.
        // So does one that ends with the user's own place.
        val cut = lines.filter { it.text.endsWith("…") && !it.text.startsWith("TODAY ") && " · " !in it.text }.map { "\"${it.text}\" is cut" }
        return out + cut
    }

    /** The strings drawn over another, which none may be outside [OVERDRAWN]. */
    private fun collisions(lines: List<Line>): List<String> = lines.indices.flatMap { i ->
        (i + 1 until lines.size).filter { RectF.intersects(lines[i].box, lines[it].box) }.map { "\"${lines[i].text}\" ${lines[i].box} meets \"${lines[it].text}\" ${lines[it].box}" }
    }

    @Test
    fun `every choice of every format fits wherever the default one does`() {
        val failures = mutableListOf<String>()
        val formatted = Registry.designs.filter { it.formats.isNotEmpty() }
        assertTrue(formatted.count { Format.DATE in it.formats } >= 25)
        for (design in formatted) {
            val shown = mutableSetOf<String>()
            for (size in design.sizes) for (state in listOf(DataState.FULL, DataState.LONG, DataState.LONG12)) for (scale in listOf(0.8f, 1f, 1.3f)) for (rare in listOf(false, true)) {
                Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, if (state == DataState.LONG12) "12" else "24")
                // The data tape dates the plan only where it has no forecast to give.
                val style = design.defaults.copy(scale = scale).let { if (rare) it.with(Extra.forecast.key, "false") else it }
                val usual = drawn(design, style, size, state, rare)
                val known = faults(usual, size).size
                for (format in design.formats) for ((value, _) in format.options) {
                    val lines = drawn(design, style.with(format.key, value), size, state, rare)
                    if (format == Format.DATE && lines.map { it.text } != usual.map { it.text }) shown += value
                    val found = faults(lines, size)
                    val met = if (design.id in OVERDRAWN) emptyList() else collisions(lines)
                    if (met.isNotEmpty()) failures += "${design.id} ${size.id} ${state.id} x$scale $value: ${met.joinToString()}"
                    if (found.size > known) failures += "${design.id} ${size.id} ${state.id} x$scale $value: ${found.joinToString()}"
                }
            }
            // Month first reads the same as the default where a design shows no month.
            val missing = Format.DATE.options.map { it.first } - Format.DATE.default - "month" - shown
            if (Format.DATE in design.formats && missing.isNotEmpty()) failures += "${design.id} never shows $missing"
        }
        assertTrue("${failures.size} failures\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private companion object {
        /** They print over themselves on purpose: words lit on their letter grid, and a figure in two colours split at the level. */
        val OVERDRAWN = setOf("clock.words", "battery.numeric")
    }
}

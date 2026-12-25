package com.malickabdullah.tessera.designs.weather

import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import com.malickabdullah.tessera.data.Astronomy
import com.malickabdullah.tessera.data.HourForecast
import com.malickabdullah.tessera.data.MoonPhase
import com.malickabdullah.tessera.data.WeatherState
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.format.DateTimeFormatter

/** The sky over the user's city: a lit sun or tonight's moon, behind whatever weather there is. */
object WeatherLight : LightDesign() {
    override val id = "weather.light"
    override val category = Category.WEATHER
    override val name = "Weather now"
    override val blurb = "The sky over your city, the temperature, and when rain starts or stops."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(WeatherKit.unitsToggle, hourFormatToggle)
    override val signals = setOf(Signal.WEATHER, Signal.CONTENT)

    /** How far ahead a change of weather is worth announcing. */
    private const val AHEAD_HOURS = 12

    override fun liveKey(scene: SceneInputs) = WeatherKit.key(scene, "${scene.use24h}")

    override fun LightKit.draw() {
        val city = s.data.content.city ?: return notice("Weather", "No city yet", "Tap to choose one")
        val weather = WeatherKit.usable(s) ?: return if (s.data.weather == null) {
            notice(city.name, "Waiting for the forecast", "Needs internet")
        } else {
            notice(city.name, "Forecast out of date", "Needs internet")
        }
        val room = picture()
        val scale = scaleIn(room, artHeight = 138f, artWidth = 170f)
        if (scale > 0.25f) sky(weather, room, scale, city.latitude < 0)
        val age = WeatherKit.ageMinutes(s, weather)
        label(city.name, if (WeatherKit.offline(s, weather)) WeatherMath.ago(age) else null)
        value(WeatherKit.deg(s, weather.temperature), note = outlook(weather))
    }

    private fun LightKit.sky(weather: WeatherState, room: RectF, scale: Float, southern: Boolean) {
        val sky = WeatherKit.sky(weather)
        val x = room.centerX()
        val y = room.centerY() - 4f * scale
        val day = WeatherKit.isDayAt(weather, weather.localTime(s.now.toInstant()))
        fun body(bx: Float, by: Float, r: Float) {
            glow(bx, by, 150f * scale)
            if (day) return disc(bx, by, r * scale)
            val phase = (Astronomy.moonPhase(s.now.toInstant()).ageDays / MoonPhase.SYNODIC).toFloat()
            // The southern hemisphere sees the same moon turned over, lit from the other side.
            moon(bx, by, r * scale, if (southern) 1f - phase else phase)
        }
        if (sky == Sky.CLEAR) return body(x, y, 46f)
        val light = PointF(x + 32f * scale, y - 20f * scale)
        when (sky) {
            Sky.CLOUDY, Sky.FOG -> glow(light.x, light.y, 150f * scale, 0.7f)
            Sky.PARTLY -> body(light.x, light.y, 38f)
            else -> body(light.x, light.y - 14f * scale, 34f)
        }
        // Weather that falls needs room under the cloud.
        val lift = if (sky == Sky.PARTLY || sky == Sky.CLOUDY) 34f else 12f
        val base = y + lift * scale
        if (sky == Sky.CLOUDY) cloud(x + 34f * scale, base - 34f * scale, 0.62f * scale, light)
        cloud(x, base, 0.98f * scale, PointF(light.x, light.y + 20f * scale))
        falling(sky, x, base + 44f * scale, scale)
    }

    /** What comes out of the cloud whose underside is at [y]. */
    private fun LightKit.falling(sky: Sky, x: Float, y: Float, scale: Float) {
        val columns = listOf(-42f, -14f, 14f, 42f)
        when (sky) {
            Sky.RAIN, Sky.DRIZZLE -> columns.forEachIndexed { i, dx ->
                val length = (if (sky == Sky.RAIN) 22f else 8f) * scale
                val top = y + (i % 2) * 7f * scale
                line(x + dx * scale, top, x + dx * scale - length * 0.3f, top + length, 3f * scale, tone.core)
            }
            Sky.SNOW -> columns.forEachIndexed { i, dx -> dot(x + dx * scale, y + (4f + (i % 2) * 14f) * scale, 4f * scale) }
            Sky.FOG -> repeat(2) { i ->
                val half = (56f - i * 18f) * scale
                line(x - half, y + i * 13f * scale, x + half, y + i * 13f * scale, 3f * scale, withAlpha(tone.core, 0.8f - i * 0.3f))
            }
            Sky.STORM -> {
                val bolt = Path().apply {
                    moveTo(x + 6f * scale, y - 14f * scale)
                    lineTo(x - 8f * scale, y + 6f * scale)
                    lineTo(x + 7f * scale, y + 6f * scale)
                    lineTo(x - 5f * scale, y + 25f * scale)
                }
                glow(x, y + 5f * scale, 60f * scale)
                stroke(bolt, 4f * scale, tone.head)
            }
            Sky.CLEAR, Sky.PARTLY, Sky.CLOUDY -> Unit
        }
    }

    /** The next change between dry and wet, or the weather there is. */
    private fun LightKit.outlook(weather: WeatherState): String {
        val hours = weather.hoursFrom(s.now.toInstant()).drop(1).take(AHEAD_HOURS)
        val wetNow = fall(weather.code) != null
        val change = hours.firstOrNull { (fall(it.code) != null) != wetNow } ?: return weather.condition
        return "${fall(change.code) ?: "Dry"} at ${hourLabel(change)}"
    }

    private fun fall(code: Int): String? = when (WeatherMath.sky(code)) {
        Sky.DRIZZLE, Sky.RAIN -> "Rain"
        Sky.SNOW -> "Snow"
        Sky.STORM -> "Storm"
        Sky.CLEAR, Sky.PARTLY, Sky.CLOUDY, Sky.FOG -> null
    }

    /** Forecast hours are whole, so a 12-hour one needs no minutes. */
    private fun LightKit.hourLabel(hour: HourForecast) = if (s.use24h) time(hour.time.toLocalTime()) else hour.time.format(DateTimeFormatter.ofPattern("h a"))
}

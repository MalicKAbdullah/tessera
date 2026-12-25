package com.malickabdullah.tessera.designs.clock

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.malickabdullah.tessera.data.Astronomy
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.common
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Three cities, each disc lit by how high its sun stands. */
object ClockWorld : LightDesign() {
    private class Place(val zone: String, val name: String, val latitude: Double, val longitude: Double)

    private val places = listOf(
        Place("America/Los_Angeles", "Los Angeles", 34.05, -118.24),
        Place("America/Chicago", "Chicago", 41.88, -87.63),
        Place("America/New_York", "New York", 40.71, -74.01),
        Place("America/Toronto", "Toronto", 43.65, -79.38),
        Place("America/Sao_Paulo", "São Paulo", -23.55, -46.63),
        Place("Europe/London", "London", 51.51, -0.13),
        Place("Europe/Paris", "Paris", 48.86, 2.35),
        Place("Europe/Berlin", "Berlin", 52.52, 13.40),
        Place("Africa/Cairo", "Cairo", 30.04, 31.24),
        Place("Europe/Istanbul", "Istanbul", 41.01, 28.98),
        Place("Asia/Riyadh", "Riyadh", 24.71, 46.68),
        Place("Asia/Dubai", "Dubai", 25.20, 55.27),
        Place("Asia/Karachi", "Karachi", 24.86, 67.01),
        Place("Asia/Kolkata", "Delhi", 28.61, 77.21),
        Place("Asia/Dhaka", "Dhaka", 23.81, 90.41),
        Place("Asia/Singapore", "Singapore", 1.35, 103.82),
        Place("Asia/Hong_Kong", "Hong Kong", 22.32, 114.17),
        Place("Asia/Tokyo", "Tokyo", 35.68, 139.69),
        Place("Australia/Sydney", "Sydney", -33.87, 151.21),
    )

    private val choices = places.map { it.zone to it.name }

    override val id = "clock.world"
    override val category = Category.CLOCK
    override val name = "World clock"
    override val blurb = "Three cities, each disc as light as its sky."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(
        hourFormatToggle,
        Toggle.Choice("first", "First city", choices, "Europe/Istanbul"),
        Toggle.Choice("second", "Second city", choices, "Europe/London"),
        Toggle.Choice("third", "Third city", choices, "Asia/Tokyo"),
    )
    override val cadence = Cadence.MINUTE

    private fun chosen(s: SceneInputs) = listOf("first", "second", "third").map { key -> places.first { it.zone == s.choice(key) } }

    override fun liveKey(scene: SceneInputs) = "${scene.now.toEpochSecond() / 60}|${scene.use24h}"

    override fun LightKit.draw() {
        val cities = chosen(s)
        label("World clock")
        val column = (w - 2 * LightKit.MARGIN) / cities.size
        val room = column - 10f
        val times = cities.map { time(s.now.withZoneSameInstant(ZoneId.of(it.zone)).toLocalTime()) }
        val size = common(times, 34f, room)
        val nameBase = baseline
        val timeBase = nameBase - capHeight(type(LightKit.SMALL), TextRole.SMALL) - 16f
        val area = picture(0f).apply { bottom = timeBase - capHeight(size) - 12f }
        val r = min(45f, min(area.height() / 2f, room / 2f))
        cities.forEachIndexed { i, city ->
            val x = LightKit.MARGIN + column * (i + 0.5f)
            val local = s.now.withZoneSameInstant(ZoneId.of(city.zone))
            if (r >= 12f) sky(city, x, area.centerY(), r, local.hour + local.minute / 60f)
            text(times[i], x, timeBase, size / s.k, room, align = Paint.Align.CENTER)
            text(city.name, x, nameBase, 18f, room, soft, align = Paint.Align.CENTER)
        }
    }

    /** The disc of one city: the light comes from where noon is up and midnight down. */
    private fun LightKit.sky(city: Place, x: Float, y: Float, r: Float, hour: Float) {
        val altitude = Astronomy.sunPosition(s.now.toInstant(), city.latitude, city.longitude).altitude
        // Dark until civil dawn, fully lit once the sun is well up.
        val day = ((altitude + 6.0) / 36.0).coerceIn(0.0, 1.0).toFloat()
        val a = (hour - 12f) / 24f * LightKit.TAU - LightKit.TAU / 4
        val k = r / 45f
        if (day > 0f) glow(x + 22f * k * cos(a), y + 22f * k * sin(a), 92f * k, 0.35f + 0.6f * day)
        dot(x, y, r, palette.shade)
        val v = 0.14f + 0.86f * day
        val shade = RadialGradient(
            x + r * cos(a), y + r * sin(a), r * 2.26f,
            intArrayOf(
                withAlpha(if (palette.dark) Color.WHITE else tone.core, v), withAlpha(tone.core, v * 0.9f),
                withAlpha(tone.glow, v * 0.25f), withAlpha(tone.glow, 0f),
            ),
            floatArrayOf(0f, 0.35f, 0.75f, 1f), Shader.TileMode.CLAMP,
        )
        fill(Path().apply { addCircle(x, y, r, Path.Direction.CW) }, shade)
    }
}

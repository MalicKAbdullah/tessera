package com.malickabdullah.tessera.designs.weather

import com.malickabdullah.tessera.data.AirHour
import com.malickabdullah.tessera.designs.light.tail
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * An air quality index with the names its publisher gives each range: [bands]
 * pairs a range's highest value with its name, and [worst] is everything above.
 */
internal enum class AirScale(val id: String, val label: String, val bands: List<Pair<Int, String>>, val worst: String) {
    US(
        "us", "US AQI",
        listOf(50 to "Good", 100 to "Moderate", 150 to "Poor for some", 200 to "Unhealthy", 300 to "Very unhealthy"),
        "Hazardous",
    ),
    EUROPEAN("eu", "EU AQI", listOf(20 to "Good", 40 to "Fair", 60 to "Moderate", 80 to "Poor", 100 to "Very poor"), "Extremely poor");

    fun of(hour: AirHour) = if (this == US) hour.us else hour.european

    fun name(value: Int) = bands.firstOrNull { value <= it.first }?.second ?: worst

    /** The share of the way to the worst range. */
    fun share(value: Int) = (value / bands.last().first.toFloat()).coerceAtMost(1f)
}

/** A cluster of motes, more of them lit the dirtier the air is. */
object AirLight : LightDesign() {
    override val id = "weather.air_light"
    override val category = Category.WEATHER
    override val name = "Air quality"
    override val blurb = "The air over your city this hour, on the US or European index."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Toggle.Choice("scale", "Index", AirScale.entries.map { it.id to it.label }, AirScale.US.id))
    override val signals = setOf(Signal.WEATHER, Signal.CONTENT, Signal.AIR)

    private const val MOTES = 60

    /** The golden angle, which packs the motes evenly. */
    private const val TURN = 2.39996f

    override fun liveKey(scene: SceneInputs): String {
        val hour = scene.data.air?.at(scene.now.toInstant())
        return "${scene.data.content.city?.key}|${hour?.time}|${hour?.us}|${hour?.european}|${scene.choice("scale")}"
    }

    override fun LightKit.draw() {
        if (s.data.content.city == null) return notice(name, "No city yet", "Tap to choose one")
        val air = s.data.air ?: return notice(name, "Waiting for the forecast", "Needs internet")
        val hour = air.at(s.now.toInstant()) ?: return notice(name, "Forecast out of date", "Needs internet")
        val scale = AirScale.entries.first { it.id == s.choice("scale") }
        val index = scale.of(hour)
        label(if (tail(name, scale.label) == null) "Air" else name, scale.label)
        value("$index", note = scale.name(index))
        val room = picture()
        val k = min(1.1f, scaleIn(room, artHeight = 132f, artWidth = 220f))
        if (k < 0.3f) return
        val x = midX
        val y = room.centerY()
        val lit = ceil(scale.share(index) * MOTES).toInt()
        if (lit > 0) glow(x, y, 120f * k, 0.8f)
        repeat(MOTES) { i ->
            val a = i * TURN
            val r = 9.8f * sqrt(i.toFloat()) * k
            val px = x + r * 1.42f * cos(a)
            val py = y + r * 0.86f * sin(a)
            if (i < lit) dot(px, py, 4.2f * k) else dot(px, py, 2f * k, palette.mute)
        }
    }
}

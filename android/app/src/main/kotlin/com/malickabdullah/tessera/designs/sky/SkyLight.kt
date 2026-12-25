package com.malickabdullah.tessera.designs.sky

import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import com.malickabdullah.tessera.data.Astronomy
import com.malickabdullah.tessera.data.SkyPlace
import com.malickabdullah.tessera.data.SunDay
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.tail
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.duration
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.min
import kotlin.math.sin

/** Designs about the sky over the weather city: without one they ask for it. */
abstract class PlacedSkyDesign : LightDesign() {
    final override val category = Category.SKY
    final override val signals = setOf(Signal.CONTENT)

    protected fun LightKit.place(): SkyPlace? {
        val place = s.data.skyPlace
        if (place == null) notice(name, "No city yet", "Tap to choose one")
        return place
    }

    protected fun LightKit.clock(t: Instant) = time(t.atZone(s.now.zone).toLocalTime())

    protected fun sunDay(s: SceneInputs, place: SkyPlace, ahead: Long = 0): SunDay =
        Astronomy.sunDay(s.now.toLocalDate().plusDays(ahead), place.latitude, place.longitude)

    protected fun key(s: SceneInputs, minutes: Int) = SkyKit.key(s, minutes) + "|${s.use24h}"

    protected fun minutesUntil(from: Instant, to: Instant): Long = (Duration.between(from, to).seconds + 59) / 60
}

/** The sun on today's path from rise to set. */
object DaylightLight : PlacedSkyDesign() {
    override val id = "sky.daylight_light"
    override val name = "Daylight"
    override val blurb = "Where the sun is on its way across today, and how much light is left."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(hourFormatToggle)

    /** How much of the day before sunrise and after sunset the picture spans, in seconds. */
    private const val MARGIN_SECONDS = 3.9 * 3600

    override fun liveKey(scene: SceneInputs) = key(scene, 5)

    override fun LightKit.draw() {
        val place = place() ?: return
        val today = sunDay(s, place)
        val rise = today.sunrise
        val set = today.sunset
        if (rise == null || set == null) {
            val message = if (today.dayLengthMinutes > 0) "The sun does not set today" else "The sun does not rise today"
            return notice(name, message, "Tap to change city")
        }
        val now = s.now.toInstant()
        val up = now >= rise && now < set
        label(name)
        when {
            up -> value(duration(minutesUntil(now, set)), note = "left")
            else -> {
                val next = if (now < rise) rise else checkNotNull(sunDay(s, place, 1).sunrise)
                value(duration(minutesUntil(now, next)), note = "to sunrise")
            }
        }
        val room = picture()
        if (room.height() < 60f) return
        val from = rise.epochSecond - MARGIN_SECONDS
        val span = set.epochSecond + MARGIN_SECONDS - from
        fun x(t: Double) = room.left + ((t - from) / span).toFloat().coerceIn(0f, 1f) * room.width()
        val labelSize = type(17f)
        val labelBase = room.bottom
        val horizon = labelBase - capHeight(labelSize, TextRole.SMALL) - 12f
        val height = min(72f, horizon - room.top - 16f)
        if (height < 15f) return
        fun y(t: Long) = horizon - height * sin((t - rise.epochSecond).toDouble() / (set.epochSecond - rise.epochSecond) * PI).toFloat()
        fun path(until: Long) = (0..40).map { rise.epochSecond + (until - rise.epochSecond) * it / 40 }.map { PointF(x(it.toDouble()), y(it)) }
        val whole = path(set.epochSecond)
        line(room.left, horizon, room.right, horizon, 1.6f, palette.mute)
        if (up) {
            val sunX = x(now.epochSecond.toDouble())
            val sunY = y(now.epochSecond)
            clip(Path().apply { addRect(0f, 0f, w, horizon, Path.Direction.CW) }) { glow(sunX, sunY, 140f, 0.95f) }
            stroke(curve(whole), color = palette.line)
            stroke(curve(path(now.epochSecond)), LightKit.LINE_WIDTH, ramp(whole.first().x, 0f, sunX, 0f, from = 0.1f))
            dot(sunX, sunY, 13f, tone.head)
        } else {
            stroke(curve(whole), color = palette.line)
            // The light waits where the sun will come up.
            head(whole.first().x, horizon)
        }
        text(clock(rise), whole.first().x, labelBase, 17f, room.width() * 0.45f, soft, align = Paint.Align.CENTER)
        text(clock(set), whole.last().x, labelBase, 17f, room.width() * 0.45f, soft, align = Paint.Align.CENTER)
    }
}

/** Tonight's moon as it looks from here. */
object MoonLight : PlacedSkyDesign() {
    override val id = "sky.moon_light"
    override val name = "Moon"
    override val blurb = "The moon as it looks from your city, its phase and how much is lit."
    override val sizes = listOf(SizeClass.SMALL)

    override fun liveKey(scene: SceneInputs) = key(scene, 180)

    override fun LightKit.draw() {
        val place = place() ?: return
        val phase = Astronomy.moonPhase(s.now.toInstant())
        label(name)
        foot(listOf(phase.name), tail(phase.name, String.format(Locale.getDefault(), "%.0f%%", phase.illumination * 100)))
        val room = picture(LightKit.SMALL)
        val r = min(62f, room.height() / 2f - 6f)
        if (r < 8f) return
        val x = midX
        val y = room.centerY()
        glow(x, y, r * 2.75f, 0.3f + 0.5f * phase.illumination.toFloat())
        // The share of a full turn that lights this much of the disc, on the side the moon is lit.
        val turn = (acos(1 - 2 * phase.illumination) / (2 * PI)).toFloat()
        val lit = if (phase.waxing) turn else 1f - turn
        // The southern hemisphere sees the same moon turned over.
        moon(x, y, r, if (place.latitude < 0) 1f - lit else lit)
        val mare = withAlpha(palette.tileTop, 0.1f)
        val k = r / 62f
        listOf(Triple(-20f, -14f, 11f), Triple(18f, 12f, 15f), Triple(-12f, 28f, 8f), Triple(26f, -24f, 6f)).forEach { (dx, dy, size) ->
            dot(x + dx * k, y + dy * k, size * k, mare)
        }
    }
}

/** The next hour of low, warm sun. */
object GoldenLight : PlacedSkyDesign() {
    override val id = "sky.golden_light"
    override val name = "Golden hour"
    override val blurb = "When the next golden hour starts and how long it lasts."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(hourFormatToggle)

    private class Window(val start: Instant, val end: Instant)

    private fun next(s: SceneInputs, place: SkyPlace): Window? {
        val now = s.now.toInstant()
        return (0L..1L).flatMap { ahead ->
            val day = sunDay(s, place, ahead)
            listOf(day.goldenMorningStart to day.goldenMorningEnd, day.goldenEveningStart to day.goldenEveningEnd)
        }.firstNotNullOfOrNull { (start, end) -> if (start != null && end != null && end > now) Window(start, end) else null }
    }

    override fun liveKey(scene: SceneInputs): String {
        val window = scene.data.skyPlace?.let { next(scene, it) }
        val now = scene.now.toInstant()
        val running = window != null && window.start <= now
        return key(scene, 180) + "|${window?.start}|${if (running) now.epochSecond / 60 else ""}"
    }

    override fun LightKit.draw() {
        val place = place() ?: return
        val window = next(s, place) ?: return notice(name, "No golden hour today or tomorrow", "Tap to change city")
        val now = s.now.toInstant()
        val running = window.start <= now
        val tomorrow = window.start.atZone(s.now.zone).toLocalDate() != s.now.toLocalDate()
        label(name, if (running) "Now" else "Tomorrow".takeIf { tomorrow })
        if (running) {
            value(duration(minutesUntil(now, window.end)), note = "left")
        } else {
            value(clock(window.start), "to ${clock(window.end)}")
        }
        val room = picture()
        if (room.height() < 40f) return
        val x = midX
        val k = min(1f, room.height() / 140f)
        val horizon = room.bottom - 44f * k
        clip(Path().apply { addRect(0f, 0f, w, horizon, Path.Direction.CW) }) {
            glow(x, horizon, 190f * k)
            disc(x, horizon, 46f * k)
        }
        repeat(4) { i ->
            val half = (78f - i * 18f) * k
            val y = horizon + (11f + i * 10f) * k
            line(x - half, y, x + half, y, 3f * k, withAlpha(tone.core, 0.75f - 0.17f * i))
        }
    }
}

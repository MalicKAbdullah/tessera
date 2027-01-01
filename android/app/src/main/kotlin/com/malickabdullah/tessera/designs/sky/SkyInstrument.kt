package com.malickabdullah.tessera.designs.sky

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.Astronomy
import com.malickabdullah.tessera.data.SkyPlace
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.InstrumentPalette
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.span
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Control
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Format
import com.malickabdullah.tessera.engine.mix
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Widgets of the sky over the weather city: without a city they ask for one. */
abstract class InstrumentSky : InstrumentDesign() {
    final override val category = Category.SKY
    final override val signals = setOf(Signal.CONTENT)

    final override fun InstrumentKit.draw() {
        val place = s.data.skyPlace ?: return notice(name, "No city yet", "Tap to choose one")
        sky(place)
    }

    protected abstract fun InstrumentKit.sky(place: SkyPlace)

    protected fun key(scene: SceneInputs, bucketMinutes: Int): String {
        val place = scene.data.skyPlace
        return "${place?.latitude},${place?.longitude}|${place?.name}|${place?.zone}|${place?.zoned}|${scene.now.toLocalDate()}|" +
            "${scene.now.toEpochSecond() / (bucketMinutes * 60)}|${scene.now.zone.id}"
    }

    /** Minutes from [from] to [to], a part of a minute counting as one. */
    protected fun minutes(from: Instant, to: Instant): Long = (Duration.between(from, to).seconds + 59) / 60
}

/**
 * Widgets of times the sun keeps over the city, told on the city's own clock.
 * Without that clock they say so, since a time on the phone's would pass for
 * the city's: a city stored without a time zone has to be chosen again, and
 * one whose zone is newer than the phone's list waits for a system update.
 */
abstract class InstrumentSun : InstrumentSky() {
    final override fun InstrumentKit.sky(place: SkyPlace) {
        val zone = place.zone ?: return if (place.zoned) {
            notice(name, "This phone does not know the city's time zone", "A system update may add it", opensEditor = false)
        } else {
            notice(name, "The city has no time zone yet", "Tap to choose it again")
        }
        sun(place, s.now.withZoneSameInstant(zone))
    }

    /** Draws for [place], whose clock reads [local]. */
    protected abstract fun InstrumentKit.sun(place: SkyPlace, local: ZonedDateTime)

    protected fun InstrumentKit.clock(at: Instant, zone: ZoneId): String = s.time(at.atZone(zone))
}

/** A window on the horizon: the sun on its arc, and when it next rises or sets. */
object DaylightInstrument : InstrumentSun() {
    override val id = "sky.window_instrument"
    override val name = "Sun window"
    override val blurb = "Where the sun is now and when it next rises or sets."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val formats = setOf(Format.TIME)
    override val options = listOf(Extra.timeLeft, Extra.times, Extra.city)

    /** The sun moves about its own width on the arc in this long. */
    private const val SUN_STEP_MINUTES = 10

    override fun liveKey(scene: SceneInputs) = key(scene, if (scene.flag(Extra.timeLeft.key)) 1 else SUN_STEP_MINUTES)

    override fun InstrumentKit.sun(place: SkyPlace, local: ZonedDateTime) {
        val now = local.toInstant()
        val zone = local.zone
        val days = (0L..1L).map { Astronomy.sunDay(local.toLocalDate().plusDays(it), place.latitude, place.longitude, local.zone) }
        val today = days.first()
        val next = days.flatMap { listOfNotNull(it.sunrise?.let { at -> "Sunrise" to at }, it.sunset?.let { at -> "Sunset" to at }) }
            .firstOrNull { it.second.isAfter(now) }
        val card = card()
        val wide = w >= h * 1.4f
        val counted = s.flag(Extra.timeLeft.key)
        val ends = s.flag(Extra.times.key)
        val named = s.flag(Extra.city.key)
        val headline = if (next == null) {
            if (today.dayLengthMinutes > 0) "Sun up all day" else "No sunrise today"
        } else {
            clock(next.second, zone)
        }
        val word = next?.let { if (counted) "${it.first} in ${span(minutes(now, it.second))}" else it.first }
        // Wide: the window stands left and the words beside it. Square: words below.
        val split = if (wide) card.left + card.width() * 0.58f else card.right
        val textLeft = if (wide) split else card.left + 14f
        val textRight = card.right - if (wide) 20f else 14f
        val centre = (textLeft + textRight) / 2f
        val room = textRight - textLeft
        val size = fit(headline, if (wide) 80f else 70f, room, step = 100)
        val tall = capHeight(size, 100)
        val wordGap = if (word == null) 0f else capHeight(type(27f)) + 14f
        val cityGap = if (named) 40f else 0f
        val valueBase = if (wide) midY + (tall + wordGap - cityGap) / 2f else card.bottom - 18f - cityGap

        val rise = today.sunrise
        val set = today.sunset
        if (!wide && oneRow) return reading(headline, word, room = card)
        val up = rise != null && set != null && now >= rise && now < set || next == null && today.dayLengthMinutes > 0
        // The printed rise and set times stand under the ends of the arc.
        val foot = if (ends && wide) 40f else 0f
        val horizon = if (wide) card.bottom - 22f - foot else valueBase - tall - wordGap - 16f
        val arcRight = if (wide) split - 10f else card.right
        val arcCentre = (card.left + arcRight) / 2f
        val half = (arcRight - card.left) / 2f - 28f
        val height = min(half, horizon - card.top - 36f)
        fun x(t: Float) = arcCentre - half * cos(PI.toFloat() * t)
        fun y(t: Float) = horizon - height * sin(PI.toFloat() * t)
        repeat(21) { dot(x(it / 20f), y(it / 20f), 2.8f, palette.mute) }
        line(card.left + 16f, horizon, arcRight - 16f, horizon, 4f, ink)
        if (up) {
            val t = if (rise != null && set != null) Duration.between(rise, now).seconds / Duration.between(rise, set).seconds.toFloat() else 0.5f
            dot(x(t), y(t), 22f, accent)
        }
        if (foot > 0f) {
            if (rise != null) text(clock(rise, zone), card.left + 16f, horizon + 34f, 26f, half, soft)
            if (set != null) text(clock(set, zone), arcRight - 16f, horizon + 34f, 26f, half, soft, align = Paint.Align.RIGHT)
        }
        if (word != null) text(word, centre, valueBase - tall - 14f, 27f, room, soft, align = Paint.Align.CENTER)
        text(headline, centre, valueBase, size / s.k, room, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
        if (named) text(place.name, centre, valueBase + 38f, 24f, room, soft, align = Paint.Align.CENTER, role = TextRole.NAME)
    }
}

/** The low sun on the water, and when the next golden hour starts. */
object GoldenInstrument : InstrumentSun() {
    override val id = "sky.golden_instrument"
    override val name = "Golden hour"
    override val blurb = "When the next golden hour starts and ends."
    override val sizes = listOf(SizeClass.SMALL)
    override val formats = setOf(Format.TIME)
    override val options = listOf(Extra.timeLeft, Extra.details)

    private class Window(val start: Instant, val end: Instant)

    private fun next(place: SkyPlace, local: ZonedDateTime): Window? {
        val now = local.toInstant()
        return (0L..1L).flatMap { ahead ->
            val day = Astronomy.sunDay(local.toLocalDate().plusDays(ahead), place.latitude, place.longitude, local.zone)
            listOf(day.goldenMorningStart to day.goldenMorningEnd, day.goldenEveningStart to day.goldenEveningEnd)
        }.firstNotNullOfOrNull { (start, end) -> if (start != null && end != null && end > now) Window(start, end) else null }
    }

    override fun liveKey(scene: SceneInputs): String {
        val window = scene.data.skyPlace?.let { place -> place.zone?.let { next(place, scene.now.withZoneSameInstant(it)) } }
        val now = scene.now.toInstant()
        val running = window != null && window.start <= now
        return key(scene, if (scene.flag(Extra.timeLeft.key)) 1 else 24 * 60) + "|${window?.start}|$running"
    }

    override fun InstrumentKit.sun(place: SkyPlace, local: ZonedDateTime) {
        val now = local.toInstant()
        val zone = local.zone
        val card = card()
        val window = next(place, local)
        if (window == null) {
            mid("No golden hour in sight", midX, midY, 30f, card.width() - 30f, soft)
            return
        }
        val running = window.start <= now
        val counted = s.flag(Extra.timeLeft.key)
        val ended = s.flag(Extra.details.key)
        val room = card.width() - 32f
        var base = card.bottom - 18f
        val endBase = base
        if (ended) base -= 38f
        val valueBase = base
        val value = clock(if (running) window.end else window.start, zone)
        val word = when {
            running -> if (counted) "Golden hour, ${span(minutes(now, window.end))} left" else "Golden hour until"
            else -> if (counted) "Golden hour in ${span(minutes(now, window.start))}" else "Golden hour from"
        }
        if (oneRow) return reading(value, word, room = card)
        val size = fit(value, 72f, room, step = 100)
        val wordBase = valueBase - capHeight(size, 100) - 14f
        val horizon = wordBase - capHeight(type(25f)) - 42f
        // Half a sun on the horizon, and its light broken on the water under it.
        val r = min(card.width() * 0.34f, horizon - card.top - 14f)
        c.save()
        c.clipRect(card.left, card.top, card.right, horizon)
        dot(midX, horizon, r, accent)
        c.restore()
        line(card.left + 20f, horizon, card.right - 20f, horizon, 4f, ink)
        line(midX - r * 0.72f, horizon + 12f, midX + r * 0.72f, horizon + 12f, 7f, accent)
        line(midX - r * 0.34f, horizon + 26f, midX + r * 0.34f, horizon + 26f, 7f, accent)
        text(word, midX, wordBase, 26f, room, soft, align = Paint.Align.CENTER)
        text(value, midX, valueBase, size / s.k, room, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
        if (ended) {
            val other = if (running) "since ${clock(window.start, zone)}" else "to ${clock(window.end, zone)}"
            text(other, midX, endBase, 26f, room, align = Paint.Align.CENTER)
        }
    }
}

/** The moon through a porthole, lit as it is tonight. */
object MoonInstrument : InstrumentSky() {
    override val id = "sky.porthole_instrument"
    override val name = "Porthole moon"
    override val blurb = "The moon as it looks from your city."
    override val settled = setOf(Control.ACCENT)
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.phaseName, Extra.litShare)

    override fun liveKey(scene: SceneInputs) = key(scene, 180)

    override fun InstrumentKit.sky(place: SkyPlace) {
        val phase = Astronomy.moonPhase(s.now.toInstant())
        val card = card()
        // A low tile is all porthole.
        val named = h >= 250f && s.flag(Extra.phaseName.key)
        val shared = h >= 250f && s.flag(Extra.litShare.key)
        var base = card.bottom - 16f
        val nameBase = base
        if (named) base -= 30f
        val shareBase = base
        if (shared) base -= 40f
        val bottom = if (named || shared) base - 6f else card.bottom - 16f
        val outer = min((bottom - card.top - 16f) / 2f, card.width() / 2f - 16f)
        val y = (card.top + 16f + bottom) / 2f
        // The porthole: a ring with its bolts, night behind the glass.
        disc(midX, y, outer, palette.solid)
        repeat(8) {
            val a = (it + 0.5f) * InstrumentKit.TAU / 8f
            dot(midX + (outer - 8f) * cos(a), y + (outer - 8f) * sin(a), 3.6f, palette.mute)
        }
        val glass = outer - 16f
        val night = 0xFF121726.toInt()
        dot(midX, y, glass, night)
        val r = glass - 10f
        val moon = InstrumentPalette.LIGHT.onSolid
        val shade = mix(night, moon, 0.12f)
        dot(midX, y, r, shade)
        // The lit part: the bright limb, closed by the ellipse the terminator makes.
        val turn = (acos(1 - 2 * phase.illumination) / (2 * PI)).toFloat()
        val lit = if (phase.waxing) turn else 1f - turn
        // The southern hemisphere sees the same moon turned over.
        val seen = if (place.latitude < 0) 1f - lit else lit
        val right = seen <= 0.5f
        val reach = r * abs(cos(2 * PI.toFloat() * seen))
        val crescent = phase.illumination < 0.5
        val bright = Path().apply {
            val disc = RectF(midX - r, y - r, midX + r, y + r)
            val terminator = RectF(midX - reach, y - r, midX + reach, y + r)
            arcTo(disc, -90f, if (right) 180f else -180f, true)
            // A crescent's terminator bulges towards the bright limb, a gibbous one away from it.
            arcTo(terminator, 90f, if (crescent == right) -180f else 180f)
            close()
        }
        path(bright, moon)
        val seas = mix(moon, night, 0.16f)
        c.save()
        c.clipPath(bright)
        listOf(Triple(-0.32f, -0.22f, 0.18f), Triple(0.3f, 0.2f, 0.24f), Triple(-0.18f, 0.45f, 0.13f), Triple(0.42f, -0.38f, 0.1f))
            .forEach { (dx, dy, size) -> dot(midX + dx * r, y + dy * r, size * r, seas) }
        c.restore()
        val room = card.width() - 28f
        if (shared) text("${(phase.illumination * 100).roundToInt()}% lit", midX, shareBase, 38f, room, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
        if (named) text(phase.name, midX, nameBase, 24f, room, soft, align = Paint.Align.CENTER)
    }
}

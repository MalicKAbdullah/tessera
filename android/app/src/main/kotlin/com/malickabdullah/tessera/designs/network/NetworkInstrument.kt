package com.malickabdullah.tessera.designs.network

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import com.malickabdullah.tessera.data.HourUsage
import com.malickabdullah.tessera.data.SpeedState
import com.malickabdullah.tessera.data.Transport
import com.malickabdullah.tessera.designs.device.DeviceKit
import com.malickabdullah.tessera.designs.figure
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.joined
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.resting
import com.malickabdullah.tessera.designs.shows
import com.malickabdullah.tessera.designs.title
import com.malickabdullah.tessera.designs.wheels
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.liveToggle
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A meter for the speed while it is being measured (see
 * [com.malickabdullah.tessera.engine.LiveService]). Whenever it is not, a
 * counter shows the data used today: a speed read once and left standing
 * would be untrue.
 */
object SpeedMeterInstrument : InstrumentDesign() {
    override val id = "network.speed_instrument"
    override val category = Category.NETWORK
    override val name = "Speed meter"
    override val blurb = "Data used today on a counter, or your speed on a needle once you switch Live on."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(liveToggle, Extra.label, Extra.upload, hourFormatToggle)
    override val signals = setOf(Signal.NETWORK)

    /** The scale is logarithmic, in decades from 100 kb/s to 1 Gb/s. */
    private val MARKS = listOf("0.1", "1", "10", "100", "1G")
    private const val FIRST_DECADE = 5

    private fun live(s: SceneInputs): SpeedState? = if (s.wantsLive) s.data.speed else null

    override fun liveKey(scene: SceneInputs): String {
        // While live, the service redraws and the ticker has nothing to add.
        if (live(scene) != null) return "live"
        val usage = scene.data.dataUsage ?: return "none"
        return "${scene.now.toLocalDate()}|${DeviceKit.bytes(usage.on(scene.now.toLocalDate()).sumOf { it.bytes })}"
    }

    override fun InstrumentKit.draw() {
        val speeds = live(s)
        if (speeds != null) return meter(speeds)
        val usage = s.data.dataUsage ?: return resting("No data count here") { wheels("000", RectF(it.left, it.centerY() - 50f, it.right, it.centerY() + 50f)) }
        val day = s.now.toLocalDate()
        val zone = s.now.zone
        // A count that began partway through the day says so.
        val name = if (usage.covers(day, zone)) "Data today" else "Since ${time(usage.since.atZone(zone).toLocalTime())}"
        val (number, unit) = DeviceKit.bytesParts(usage.on(day).sumOf { it.bytes })
        if (oneRow) return reading(number, name, unit)
        val card = card()
        val top = title(card, name, Paint.Align.CENTER)
        val base = card.bottom - 20f
        text(unit, card.centerX(), base, 44f, card.width() - 36f, ink, step = 100, align = Paint.Align.CENTER)
        val floor = base - capHeight(type(44f), 100) - 18f
        val height = min(floor - top - 6f, 140f)
        val middle = (top + floor) / 2f
        wheels(number, RectF(card.left + 14f, middle - height / 2f, card.right - 14f, middle + height / 2f))
    }

    private fun InstrumentKit.meter(speeds: SpeedState) {
        val now = speeds.now
        val label = if (shows(Extra.label)) s.data.network.transport.label else null
        val upload = if (now != null && shows(Extra.upload)) rate(now.up).let { (up, unit) -> "$up $unit up" } else null
        if (oneRow) {
            if (now == null) return reading("Measuring", label, color = soft)
            val (number, unit) = rate(now.down)
            return reading(number, joined(label, upload), unit)
        }
        val card = card()
        val top = title(card, label, Paint.Align.CENTER)
        var base = card.bottom - 16f
        if (upload != null) {
            text(upload, card.centerX(), base, 24f, card.width() - 40f, soft, align = Paint.Align.CENTER)
            base -= capHeight(type(24f)) + 10f
        }
        if (now == null) {
            text("Measuring", card.centerX(), base, 40f, card.width() - 40f, soft, align = Paint.Align.CENTER)
        } else {
            val (number, unit) = rate(now.down)
            figure(number, unit, card.centerX(), base, 48f, card.width() - 36f)
        }

        // The dial is a half circle filling what the figures leave.
        val floor = base - capHeight(type(48f), 100) - 22f
        val x = card.centerX()
        val r = min(card.width() / 2f - 20f, floor - top - 12f)
        val y = (top + floor + r) / 2f + 4f
        val start = InstrumentKit.TAU / 2f
        val sweep = InstrumentKit.TAU / 2f
        scale(x, y, r, start, sweep, 20, 5)
        val position = now?.let { ((log10(max(1L, it.down).toDouble()) - FIRST_DECADE) / (MARKS.size - 1)).toFloat().coerceIn(0f, 1f) } ?: 0f
        // A small dial has room for the ends and the middle only, a smaller one for none.
        MARKS.forEachIndexed { i, mark ->
            // A number the needle would run through is left out; the needle points at its mark.
            if (now != null && abs(position * (MARKS.size - 1) - i) < 0.3f) return@forEachIndexed
            if (r < 76f || (r < 130f && i % 2 == 1)) return@forEachIndexed
            val angle = start + sweep * i / (MARKS.size - 1)
            // The end figures stand above the dial's foot, clear of it.
            val lift = if (i == 0 || i == MARKS.size - 1) 8f else 0f
            text(mark, x + (r - 40f) * cos(angle), y + (r - 40f) * sin(angle) + 8f - lift, 21f, 52f, soft, align = Paint.Align.CENTER)
        }
        if (now != null) {
            if (position > 0f) arc(x, y, r + 10f, start, sweep * position, 9f, accent)
            needle(x, y, start + sweep * position, r - 8f)
        }
        pivot(x, y)
    }

    /** Number and unit, in the units speeds are sold in. */
    private fun rate(bits: Long): Pair<String, String> = when {
        bits >= 1_000_000_000 -> "%.1f".format(bits / 1e9) to "Gb/s"
        bits >= 10_000_000 -> "%.0f".format(bits / 1e6) to "Mb/s"
        bits >= 1_000_000 -> "%.1f".format(bits / 1e6) to "Mb/s"
        else -> "%.0f".format(bits / 1e3) to "kb/s"
    }
}

/** Data used today on a level display, one column an hour. */
object DataTodayInstrument : InstrumentDesign() {
    override val id = "network.today_instrument"
    override val category = Category.NETWORK
    override val name = "Data display"
    override val blurb = "Data used hour by hour today, with no permission to grant."
    override val sizes = listOf(SizeClass.SMALL)
    private val countToggle = Toggle.Choice("count", "Count", listOf("mobile" to "Mobile data", "all" to "All data"), "mobile")
    override val options = listOf(countToggle, Extra.label, hourFormatToggle)
    override val signals = setOf(Signal.NETWORK)

    private fun bytes(s: SceneInputs, hour: HourUsage) = if (s.choice(countToggle.key) == "all") hour.bytes else hour.mobileBytes

    override fun liveKey(scene: SceneInputs): String {
        val today = scene.data.dataUsage?.on(scene.now.toLocalDate()) ?: return "none"
        return "${scene.now.toLocalDate()}|${scene.now.hour}|${DeviceKit.bytes(today.sumOf { bytes(scene, it) })}"
    }

    override fun InstrumentKit.draw() {
        val usage = s.data.dataUsage ?: return resting("No data count here") { level(it, emptyMap()) }
        val day = s.now.toLocalDate()
        val hours = usage.on(day)
        val (number, unit) = DeviceKit.bytesParts(hours.sumOf { bytes(s, it) })
        val label = if (shows(Extra.label)) (if (s.choice(countToggle.key) == "all") "All data" else "Mobile data") else null
        // A count that began partway through the day says so.
        val since = if (usage.covers(day, s.now.zone)) null else "since ${time(usage.since.atZone(s.now.zone).toLocalTime())}"
        if (oneRow) return reading(number, listOfNotNull(label, since).joinToString(" ").ifEmpty { null }, unit)
        val card = card()
        val top = title(card, label)
        val left = card.left + 22f
        var base = card.bottom - 22f
        if (since != null) {
            text(since, left, base, 25f, card.width() - 44f, soft)
            base -= capHeight(type(25f)) + 16f
        }
        figure(number, unit, left, base, 62f, card.width() - 40f, centred = false)
        val screen = RectF(card.left + 16f, top + 2f, card.right - 16f, base - capHeight(type(62f), 100) - 20f)
        level(screen, hours.associate { it.start.hour to bytes(s, it) })
    }

    private fun InstrumentKit.level(screen: RectF, byHour: Map<Int, Long>) {
        flat(screen, if (palette.dark) palette.tileBottom else palette.solid, 14f)
        val most = byHour.values.maxOrNull()?.takeIf { it > 0 }?.toFloat()
        val step = (screen.width() - 20f) / 24f
        val floor = screen.bottom - 12f
        for (hour in 0 until 24) {
            val x = screen.left + 10f + step * (hour + 0.5f)
            val share = if (most == null) 0f else (byHour[hour] ?: 0L) / most
            val height = max(step * 0.62f, share * (screen.height() - 24f))
            val color = when {
                share > 0f -> accent
                hour > s.now.hour -> 0x26FFFFFF
                else -> 0x66FFFFFF
            }
            flat(RectF(x - step * 0.31f, floor - height, x + step * 0.31f, floor), color)
        }
    }
}

/** The plan month's mobile data on a measuring tape, with the user's limit and where this pace ends. */
object DataTapeInstrument : InstrumentDesign() {
    override val id = "network.month_instrument"
    override val category = Category.NETWORK
    override val name = "Data tape"
    override val blurb = "Mobile data since your plan renewed, measured against your limit."
    override val sizes = listOf(SizeClass.WIDE)
    private val startToggle = Toggle.Choice("start", "Plan renews on day", (1..28).map { "$it" to "$it" }, "1")
    private val limitToggle = Toggle.Choice(
        "limit", "Plan limit",
        listOf("none" to "None") + listOf(1, 2, 3, 5, 8, 10, 15, 20, 25, 30, 40, 50, 75, 100, 150, 200).map { "$it" to "$it GB" },
        "none",
    )
    override val options = listOf(startToggle, limitToggle, Extra.label, Extra.daysLeft, Extra.forecast)
    override val access = Access.USAGE

    /** Steps between the tape's numbers, in gigabytes. */
    private val STEPS = listOf(0.2, 0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0)

    private fun month(s: SceneInputs) = s.data.monthData(s.choice(startToggle.key).toInt())

    override fun liveKey(scene: SceneInputs) = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) null else {
        "${scene.now.toLocalDate()}|${month(scene)?.let { DeviceKit.bytes(it.bytes) }}"
    }

    override fun InstrumentKit.draw() {
        // Before Android 10 the system counts mobile data only per SIM, which takes a phone permission to name.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return resting("Needs Android 10") { tape(it) }
        val month = month(s) ?: return resting("Allow usage access") { tape(it) }
        val card = card()
        val left = card.left + 24f
        val right = card.right - 24f
        val top = title(card, if (shows(Extra.label) && !oneRow) "Mobile data" else null)
        val days = ChronoUnit.DAYS.between(s.now.toLocalDate(), month.end).toInt()
        val remaining = if (shows(Extra.daysLeft)) (if (days == 1) "1 day left" else "$days days left") else null
        if (remaining != null && !oneRow) {
            text(remaining, right, card.top + 44f, 27f, card.width() * 0.45f, soft, align = Paint.Align.RIGHT)
        }
        val limit = s.choice(limitToggle.key).toIntOrNull()?.toDouble()
        val used = month.bytes / 1e9
        val length = ChronoUnit.DAYS.between(month.start, month.end).toInt()
        // Elapsed days include the part of today that has passed.
        val elapsed = month.days.size - 1 + s.now.toLocalTime().toSecondOfDay() / 86_400f
        val projected = if (shows(Extra.forecast) && !oneRow && elapsed >= 1f) used / elapsed * length else null

        val tapeTop = card.bottom - if (oneRow) 78f else 100f
        val (number, unit) = DeviceKit.bytesParts(month.bytes)
        val from = if (oneRow) card.top + 4f else if (shows(Extra.label) || remaining != null) card.top + 58f else top
        val base = (from + tapeTop - 14f + capHeight(type(70f), 100)) / 2f
        figure(number, "$unit used", left, base, 70f, card.width() * 0.6f, centred = false, maxCap = tapeTop - from - 24f)
        val notes = if (oneRow) listOfNotNull(remaining?.let { it to soft }) else listOfNotNull(
            limit?.let { (if (used > it) "Over ${it.toInt()} GB" else "Limit ${it.toInt()} GB") to ink },
            (projected?.let { "On pace for ${DeviceKit.bytes((it * 1e9).toLong())}" } ?: "Since ${month.start.format(DateTimeFormatter.ofPattern("d MMM"))}") to soft,
        )
        notes.forEachIndexed { i, (note, color) ->
            text(note, right, base - (notes.size - 1 - i) * (capHeight(type(25f)) + 16f), 25f, card.width() * 0.38f, color, align = Paint.Align.RIGHT)
        }

        val reach = max(used, max(limit ?: 0.0, projected ?: 0.0))
        val step = STEPS.first { reach <= it * 5 }
        val end = max(1, ceil(reach / step).toInt()) * step
        val tape = RectF(left - 6f, tapeTop, right + 6f, card.bottom - if (oneRow) 14f else 20f)
        flat(tape, palette.well, 10f)
        fun x(gigabytes: Double) = left + (right - left) * (gigabytes / end).toFloat()
        val filled = RectF(tape.left, tape.top, x(used), tape.bottom)
        flat(filled, accent, 10f)
        val marks = (end / step).toInt() * 5
        for (i in 0..marks) {
            val at = x(end * i / marks)
            val on = at <= filled.right
            line(at, tape.top, at, tape.top + if (i % 5 == 0) 24f else 12f, if (i % 5 == 0) 3f else 1.8f, if (on) onAccent else ink)
        }
        for (i in 0..(end / step).toInt()) {
            val value = step * i
            val text = if (value == Math.floor(value)) "${value.toInt()}" else "$value"
            val align = when (i) {
                0 -> Paint.Align.LEFT
                (end / step).toInt() -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            text(text, x(value), tape.bottom - 12f, 24f, 90f, if (x(value) <= filled.right) onAccent else ink, align = align)
        }
        limit?.let { line(x(it), tape.top - 12f, x(it), tape.bottom, 6f, ink) }
        // The pace mark stands over the tape, where the lines above leave it room.
        projected?.takeIf { it > used && base <= tape.top - 18f }?.let {
            val at = x(it)
            path(Path().apply { moveTo(at - 11f, tape.top - 16f); lineTo(at + 11f, tape.top - 16f); lineTo(at, tape.top + 2f); close() }, accent)
        }
    }
}

/** The tape before there is anything to measure. */
private fun InstrumentKit.tape(area: RectF) {
    val tape = RectF(area.left, area.centerY() - 34f, area.right, area.centerY() + 34f)
    flat(tape, palette.well, 10f)
    for (i in 0..30) {
        val x = tape.left + 14f + (tape.width() - 28f) * i / 30f
        line(x, tape.top, x, tape.top + if (i % 5 == 0) 26f else 13f, if (i % 5 == 0) 3f else 1.8f, ink)
    }
}

/** A fan of raised arcs lit as far as the Wi-Fi reaches. The network's name is not shown: reading it takes location access. */
object WifiFanInstrument : InstrumentDesign() {
    override val id = "network.wifi_instrument"
    override val category = Category.NETWORK
    override val name = "Wi-Fi fan"
    override val blurb = "How strong your Wi-Fi is, without asking where you are."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label, Extra.linkSpeed)
    override val signals = setOf(Signal.NETWORK)

    private val WORDS = listOf("Very weak", "Weak", "Fair", "Good", "Excellent")

    override fun liveKey(scene: SceneInputs) = scene.data.network.let {
        "${it.transport}|${it.wifiBars}|${if (scene.flag(Extra.linkSpeed.key)) "${it.wifiMbps}" else ""}"
    }

    override fun InstrumentKit.draw() {
        val network = s.data.network
        val bars = network.wifiBars
        val label = if (shows(Extra.label)) "Wi-Fi" else null
        val speed = network.wifiMbps?.takeIf { bars != null && shows(Extra.linkSpeed) }?.let { "$it Mbps" }
        val word = when {
            bars != null -> WORDS[bars]
            network.transport == Transport.NONE -> "Offline"
            network.transport == Transport.WIFI -> "Connected"
            else -> "Not on Wi-Fi"
        }
        if (oneRow) return reading(word, joined(label, speed))
        val card = card()
        val top = title(card, label, Paint.Align.CENTER)
        var base = card.bottom - 16f
        if (speed != null) {
            text(speed, card.centerX(), base, 24f, card.width() - 40f, soft, align = Paint.Align.CENTER)
            base -= capHeight(type(24f)) + 11f
        }
        text(word, card.centerX(), base, 40f, card.width() - 36f, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
        val floor = base - capHeight(type(40f), 100) - 12f

        // Four parts for four bars: the dot and three arcs.
        val x = card.centerX()
        val reach = min(floor - top - 6f, (card.width() / 2f - 14f) / 0.77f)
        val y = (top + floor + reach * 0.9f) / 2f
        for (i in 3 downTo 1) {
            val r = reach * i / 3.15f
            val lit = bars != null && bars >= i + 1
            arc(x, y, r, InstrumentKit.TAU * 0.61f, InstrumentKit.TAU * 0.28f, reach * 0.19f, if (lit) accent else palette.well)
        }
        disc(x, y, reach * 0.13f, if (bars != null && bars >= 1) accent else palette.mute)
    }
}

/** Four pegs that rise with the mobile signal. */
object SignalPegsInstrument : InstrumentDesign() {
    override val id = "network.signal_instrument"
    override val category = Category.NETWORK
    override val name = "Signal pegs"
    override val blurb = "How strong your mobile signal is."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label, Extra.carrier)
    override val signals = setOf(Signal.NETWORK)

    private val WORDS = listOf("No signal", "Weak", "Fair", "Good", "Great")

    override fun liveKey(scene: SceneInputs) = "${scene.data.mobileSignal}"

    override fun InstrumentKit.draw() {
        val signal = s.data.mobileSignal ?: return resting(
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) "Needs Android 9" else "No mobile radio",
        ) { pegs(it, null) }
        val level = signal.level
        val word = when {
            !signal.hasSim -> "No SIM"
            level == null -> "No signal"
            else -> WORDS[level]
        }
        val label = if (shows(Extra.label)) "Mobile signal" else null
        val carrier = signal.carrier?.takeIf { shows(Extra.carrier) }
        if (oneRow) return reading(word, joined(label, carrier), role = if (carrier == null) TextRole.WORDS else TextRole.NAME)
        val card = card()
        val top = title(card, label, Paint.Align.CENTER)
        var base = card.bottom - 22f
        if (carrier != null) {
            text(carrier, card.centerX(), base, 27f, card.width() - 40f, soft, align = Paint.Align.CENTER, keep = 0.9f, role = TextRole.NAME)
            base -= capHeight(type(27f)) + 16f
        }
        text(word, card.centerX(), base, 40f, card.width() - 36f, step = 100, align = Paint.Align.CENTER, role = TextRole.FIGURE)
        val floor = base - capHeight(type(40f), 100) - 16f
        pegs(RectF(card.left + 20f, top + 2f, card.right - 20f, floor), level)
    }

    private fun InstrumentKit.pegs(area: RectF, level: Int?) {
        val gap = 14f
        val width = (area.width() - 3 * gap) / 4f
        for (i in 1..4) {
            val x = area.left + (i - 1) * (width + gap)
            val peg = RectF(x, area.bottom - area.height() * (0.25f + 0.25f * (i - 1)), x + width, area.bottom)
            if (level != null && level >= i) face(peg, accent, 12f) else flat(peg, palette.well, 12f)
        }
    }
}

package com.malickabdullah.tessera.designs.battery

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.BatterySample
import com.malickabdullah.tessera.designs.figure
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.shows
import com.malickabdullah.tessera.designs.title
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.mix
import java.time.Instant
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val DAY_MINUTES = 24 * 60

/** "until 23:10", or when charging "full by 14:20"; null while there is no estimate. */
private fun InstrumentKit.outlook(): String? {
    val battery = s.data.battery
    if (battery.full) return "Full"
    val end = BatteryKit.end(s) ?: return if (battery.charging) "Charging" else null
    return "${if (battery.charging) "full by" else "until"} ${time(end.toLocalTime())}"
}

/** One battery lying across the tile, filled as far as the charge reaches. */
object BatteryCellInstrument : InstrumentDesign() {
    override val id = "battery.cell_instrument"
    override val category = Category.BATTERY
    override val name = "Battery cell"
    override val blurb = "A battery that fills with your charge."
    override val sizes = listOf(SizeClass.SMALL)
    override val signals = setOf(Signal.BATTERY)

    override fun liveKey(scene: SceneInputs) = scene.data.battery.let { "${it.level}|${it.charging}|${it.full}" }

    override fun InstrumentKit.draw() {
        val battery = s.data.battery
        val state = when {
            battery.full -> "Battery full"
            battery.charging -> "Charging"
            else -> "Battery"
        }
        if (oneRow) return reading("${battery.level}%", state)
        val card = card()
        val top = title(card, state, Paint.Align.CENTER)
        val value = card.bottom - 18f
        figure("${battery.level}%", null, card.centerX(), value, 62f, card.width() - 36f)
        val body = RectF(card.left + 16f, top + 4f, card.right - 32f, value - capHeight(type(62f), 100) - 16f)
        val contact = body.height() * 0.4f
        flat(RectF(body.right - 4f, body.centerY() - contact / 2f, body.right + 16f, body.centerY() + contact / 2f), palette.mute, 7f)
        flat(body, palette.mute, 22f)
        val hollow = RectF(body).apply { inset(7f, 7f) }
        flat(hollow, palette.well, 16f)
        val charge = RectF(hollow).apply { inset(6f, 6f) }
        if (battery.level > 0) {
            charge.right = charge.left + charge.width() * battery.level / 100f
            val round = min(12f, charge.width() / 2f)
            flat(charge, accent, round)
            flat(RectF(charge.left, charge.top + 8f, charge.right, charge.top + 18f), mix(accent, -1, 0.3f), min(5f, round))
        }
    }
}

/** A panel meter: the needle over a scale whose low end is marked, the figure beside it. */
object BatteryMeterInstrument : InstrumentDesign() {
    override val id = "battery.meter_instrument"
    override val category = Category.BATTERY
    override val name = "Battery meter"
    override val blurb = "A panel meter, with how long the charge will last."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.label, Extra.until, hourFormatToggle)
    override val signals = setOf(Signal.BATTERY)

    override fun liveKey(scene: SceneInputs) = scene.data.battery.let { battery ->
        val end = if (scene.flag(Extra.until.key)) BatteryKit.end(scene)?.toEpochSecond() else null
        "${battery.level}|${battery.charging}|${battery.full}|$end"
    }

    override fun InstrumentKit.draw() {
        val battery = s.data.battery
        val edge = InstrumentKit.EDGE
        val panel = RectF(edge, edge, w * 0.62f, h - edge)
        face(panel)
        val x = panel.centerX()
        val y = panel.bottom - 36f
        // The figures stand outside the scale, where the needle cannot reach them.
        // One row has no height for them.
        val numbered = !oneRow
        val r = min(y - panel.top - if (numbered) 58f else 20f, panel.width() * 0.52f - 48f)
        val start = InstrumentKit.TAU * (210f / 360f)
        val sweep = InstrumentKit.TAU / 3f
        fun angle(level: Float) = start + sweep * level / 100f
        arc(x, y, r - 30f, start, sweep * 0.2f, 9f, accent)
        scale(x, y, r, start, sweep, 20, 5)
        for (level in if (numbered) listOf(0, 50, 100) else emptyList()) {
            numeral("$level", x + (r + 26f) * cos(angle(level.toFloat())), y + (r + 26f) * sin(angle(level.toFloat())), soft)
        }
        needle(x, y, angle(battery.level.toFloat()), r - 2f, color = ink)
        disc(x, y, 26f, if (palette.dark) palette.tileBottom else palette.solid)
        dot(x, y, 8f, accent)

        val left = panel.right + 12f
        val room = w - edge - left
        val middle = left + room / 2f
        val until = if (shows(Extra.until)) outlook() else null
        val title = shows(Extra.label)
        val cap = capHeight(type(78f), 100)
        var base = h / 2f + cap / 2f
        if (title) base += 20f
        if (until != null) base -= 20f
        if (title) text("Battery", middle, base - cap - 20f, 28f, room, soft, align = Paint.Align.CENTER)
        figure("${battery.level}%", null, middle, base, 78f, room)
        if (until != null) text(until, middle, base + 46f, 28f, room, soft, align = Paint.Align.CENTER)
    }
}

/** A chart recorder: a pen at today's level trails the last day across the paper. */
object BatteryRecorderInstrument : InstrumentDesign() {
    override val id = "battery.recorder_instrument"
    override val category = Category.BATTERY
    override val name = "Battery recorder"
    override val blurb = "A pen draws your last day of charge."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.label, Extra.until, hourFormatToggle)
    override val signals = setOf(Signal.BATTERY)

    override fun liveKey(scene: SceneInputs) =
        "${BatteryKit.key(scene)}|${scene.now.toEpochSecond() / 900}|${BatteryKit.end(scene)?.toEpochSecond()}"

    override fun InstrumentKit.draw() {
        val battery = s.data.battery
        val now = s.now.toEpochSecond() / 60
        val samples = s.data.batteryHistory.filter { now - it.epochMinute in 0..DAY_MINUTES }
        val edge = InstrumentKit.EDGE
        val paper = RectF(edge, edge, w - edge - 56f, h - edge - 68f)
        face(paper, radius = 16f)
        val top = paper.top + 18f
        val bottom = paper.bottom - 18f
        val nib = paper.right - 14f
        fun x(minute: Long) = nib - (now - minute) / DAY_MINUTES.toFloat() * (nib - paper.left - 16f)
        fun y(level: Int) = bottom - level / 100f * (bottom - top)
        for (quarter in 0..4) line(paper.left + 16f, y(quarter * 25), nib, y(quarter * 25), 1.6f, palette.well)
        for (hour in 0..24 step 3) line(x(now - hour * 60), top, x(now - hour * 60), bottom, 1.6f, palette.well)
        trace(samples + BatterySample(now, battery.level, battery.charging), ::x, ::y)

        // The pen rides a rail beside the paper, at the level it is writing.
        val rail = w - edge - 20f
        flat(RectF(rail - 6f, paper.top, rail + 6f, paper.bottom), palette.well)
        val pen = y(battery.level)
        path(Path().apply { moveTo(rail - 16f, pen - 10f); lineTo(nib, pen); lineTo(rail - 16f, pen + 10f); close() }, ink)
        face(RectF(rail - 22f, pen - 16f, rail + 20f, pen + 16f), if (palette.dark) palette.onSolid else palette.solid, 8f)

        val base = h - edge - 4f
        val until = if (shows(Extra.until)) outlook() else null
        val span = if (!shows(Extra.label)) {
            null
        } else {
            val first = samples.firstOrNull()?.epochMinute
            // Half an hour short of a day still reads as a whole one.
            when {
                first == null || now - first < 1 -> "Recording from now"
                now - first >= DAY_MINUTES - 30 -> "Last 24 hours"
                else -> "Since ${time(LocalTime.from(Instant.ofEpochSecond(first * 60).atZone(s.now.zone)))}"
            }
        }
        if (span == null && until == null) return figure("${battery.level}%", null, midX, base, 60f, w / 2f)
        figure("${battery.level}%", null, edge + 4f, base, 60f, w * 0.3f, centred = false)
        val from = edge + 4f + width("100%", type(60f), 100) + 18f
        val right = w - edge - 4f
        val half = (right - from) / 2f - 8f
        if (span != null) text(span, from, base, 27f, half, soft)
        if (until != null) text(until, right, base, 27f, half, ink, align = Paint.Align.RIGHT)
    }

    private fun InstrumentKit.trace(samples: List<BatterySample>, x: (Long) -> Float, y: (Int) -> Float) =
        samples.zipWithNext().forEach { (a, b) -> line(x(a.epochMinute), y(a.level), x(b.epochMinute), y(b.level), 7f, accent) }
}

/** A cell for the phone and one for each connected accessory Android reports a charge for. */
object BatteryCellsInstrument : InstrumentDesign() {
    override val id = "battery.cells_instrument"
    override val category = Category.BATTERY
    override val name = "Connected batteries"
    override val blurb = "The phone beside your earbuds, watch and other accessories that report a charge."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.label)
    override val signals = setOf(Signal.BATTERY, Signal.LINKS)
    override val access = Access.BLUETOOTH

    private const val COLUMNS = 4

    override fun liveKey(scene: SceneInputs) =
        "${scene.data.battery.level}|" + scene.data.linkedBatteries.joinToString { "${it.name}:${it.level}" }

    override fun InstrumentKit.draw() {
        val card = card()
        val cells = listOf("Phone" to s.data.battery.level) + s.data.linkedBatteries.map { it.name to it.level }
        val shown = cells.take(min(COLUMNS, (card.width() / 130f).toInt()))
        if (oneRow) {
            // Too low for the cells: the figures stand alone over their names.
            val width = card.width() / if (cells.size == 1) 2 else shown.size
            fun column(i: Int) = RectF(card.left + i * width, card.top, card.left + (i + 1) * width, card.bottom)
            shown.forEachIndexed { i, (name, level) -> reading("$level%", name, room = column(i), size = 80f, role = TextRole.NAME) }
            if (cells.size == 1) {
                if (Access.BLUETOOTH.granted(s.context)) reading("Nothing else", "reports a battery", room = column(1), size = 40f)
                else {
                    s.needsEditor = true
                    reading("Accessories", "Tap to allow", room = column(1), size = 40f)
                }
            }
            return
        }
        val top = title(card, if (shows(Extra.label)) "Batteries" else null) + 6f
        if (shows(Extra.label) && cells.size > shown.size) {
            text("${cells.size - shown.size} more", card.right - 22f, card.top + 44f, 24f, 140f, soft, align = Paint.Align.RIGHT)
        }
        val alone = cells.size == 1
        val width = (card.width() - 24f) / if (alone) COLUMNS else shown.size
        val nameBase = card.bottom - 16f
        val levelBase = nameBase - capHeight(type(24f)) - 14f
        val bottom = levelBase - capHeight(type(40f), 100) - 14f
        shown.forEachIndexed { i, (name, level) ->
            val x = card.left + 12f + width * (i + 0.5f)
            cell(x, top, bottom, min(78f, width - 34f), level)
            figure("$level%", null, x, levelBase, 40f, width - 10f)
            text(name, x, nameBase, 24f, width - 10f, soft, align = Paint.Align.CENTER, keep = 0.9f, role = TextRole.NAME)
        }
        if (alone) {
            val x = card.left + 12f + width + width * (COLUMNS - 1) / 2f
            val allowed = Access.BLUETOOTH.granted(s.context)
            if (!allowed) s.needsEditor = true
            val room = width * (COLUMNS - 1) - 24f
            text(if (allowed) "No accessory" else "Accessories", x, card.centerY(), 36f, room, step = 100, align = Paint.Align.CENTER)
            text(if (allowed) "reports a battery" else "Tap to allow", x, card.centerY() + 40f, 27f, room, soft, align = Paint.Align.CENTER)
        }
    }

    /** An upright cell with its contact on top, filled to [level]. */
    private fun InstrumentKit.cell(x: Float, top: Float, bottom: Float, width: Float, level: Int) {
        val contact = 9f
        flat(RectF(x - width * 0.2f, top, x + width * 0.2f, top + contact + 4f), palette.mute, 4f)
        val body = RectF(x - width / 2f, top + contact, x + width / 2f, bottom)
        flat(body, palette.well, 16f)
        val inner = RectF(body).apply { inset(7f, 7f) }
        if (level > 0) {
            inner.top = inner.bottom - inner.height() * level / 100f
            flat(inner, accent, min(10f, inner.height() / 2f))
            flat(RectF(inner.left + 6f, inner.top, inner.left + 14f, inner.bottom), mix(accent, -1, 0.28f), 4f)
        }
    }
}

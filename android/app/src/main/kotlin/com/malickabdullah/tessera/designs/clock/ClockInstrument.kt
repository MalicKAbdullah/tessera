package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.dateFormatToggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A clock redrawn as each minute turns. */
abstract class InstrumentClock : InstrumentDesign() {
    final override val category = Category.CLOCK
    final override val cadence = Cadence.MINUTE
    final override val access = Access.EXACT_ALARM

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${scene.now.hour}:${scene.now.minute}|${scene.data.exactAlarms}"

    final override fun InstrumentKit.draw() {
        // A late redraw would leave a wrong time on the home screen.
        if (!s.data.exactAlarms) return notice(name, "Not allowed to keep time", "Tap to allow alarms")
        clock()
    }

    protected abstract fun InstrumentKit.clock()
}

/** Two split-flap cards, with the date and the next alarm under them. */
object ClockFlipInstrument : InstrumentClock() {
    override val id = "clock.flip_instrument"
    override val name = "Flip clock"
    override val blurb = "Split-flap cards, the date and your next alarm."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.date, dateFormatToggle, Extra.nextAlarm, hourFormatToggle)

    private const val MAX_STRETCH = 1.45f

    /** The shadow between the two flaps, dark on either theme. */
    private val SPLIT = 0xFF12110F.toInt()

    override fun liveKey(scene: SceneInputs): String {
        val alarm = if (scene.flag(Extra.nextAlarm.key)) "|${scene.data.nextAlarm?.at}" else ""
        return "${super.liveKey(scene)}|${scene.use24h}$alarm"
    }

    override fun InstrumentKit.clock() {
        val edge = InstrumentKit.EDGE
        val dated = s.flag(Extra.date.key)
        val alarm = if (s.flag(Extra.nextAlarm.key)) s.data.nextAlarm?.let { time(it.at.atZone(s.now.zone).toLocalTime()) } else null
        // AM or PM belongs to the time itself and stays with it.
        val half = if (s.use24h) null else s.now.format(DateTimeFormatter.ofPattern("a"))
        val narrow = w < 420f
        val aside = listOfNotNull(half, alarm?.let { if (narrow) it else "Alarm $it" }).joinToString("   ")
        // With nothing to say under them the cards take the whole tile.
        val footed = h >= 200f && (dated || aside.isNotEmpty())
        val bottom = if (footed) h - 76f else h - edge
        val gap = 22f
        val width = (w - 2 * edge - gap) / 2f
        val digits = listOf(if (s.use24h) "HH" else "hh", "mm").map { s.now.format(DateTimeFormatter.ofPattern(it)) }
        val tall = (bottom - edge) * 0.68f
        val size = fit("00", 300f, width - 30f, step = 100, maxCap = tall)
        // A taller card takes taller figures, as flip cards are cut; past this they would look pulled.
        val stretch = min(MAX_STRETCH, tall / capHeight(size, 100))
        digits.forEachIndexed { i, value ->
            val card = RectF(edge + i * (width + gap), edge, edge + i * (width + gap) + width, bottom)
            face(card, palette.solid)
            c.save()
            c.scale(1f, stretch, card.centerX(), card.centerY())
            mid(value, card.centerX(), card.centerY(), size / s.k, width, palette.onSolid, step = 100, role = TextRole.FIGURE)
            c.restore()
            // The split between the two flaps and the pins they turn on.
            line(card.left, card.centerY(), card.right, card.centerY(), 4f, SPLIT, Paint.Cap.BUTT)
            for (x in listOf(card.left, card.right)) {
                flat(RectF(x - 5f, card.centerY() - 17f, x + 5f, card.centerY() + 17f), accent)
            }
        }
        if (!footed) return
        val base = h - 26f
        var room = w - 2 * edge - 16f
        if (aside.isNotEmpty()) {
            val alone = !dated
            val used = text(
                aside, if (alone) midX else w - edge - 8f, base, 30f, if (alone) room else room * 0.45f, soft,
                align = if (alone) Paint.Align.CENTER else Paint.Align.RIGHT,
            )
            room -= used + 24f
        }
        if (dated) {
            val date = s.now.format(DateTimeFormatter.ofPattern(if (narrow) s.datePattern("EEE d") else s.datePattern("EEEE d MMMM", "EEE ")))
            val alone = aside.isEmpty()
            text(date, if (alone) midX else edge + 8f, base, 34f, room, step = 100, align = if (alone) Paint.Align.CENTER else Paint.Align.LEFT)
        }
    }
}

/** A printed dial with an accent minute hand. */
object ClockDialInstrument : InstrumentClock() {
    override val id = "clock.dial_instrument"
    override val name = "Dial clock"
    override val blurb = "A printed dial, the minute hand in your colour."
    override val sizes = listOf(SizeClass.SMALL)

    /** Rim to numerals. The hands end short of them, so no figure is ever half covered. */
    private const val NUMERALS = 30f

    override fun InstrumentKit.clock() {
        val r = min(w, h) / 2f - InstrumentKit.EDGE
        disc(midX, midY, r)
        fun angle(turn: Float) = turn * InstrumentKit.TAU - InstrumentKit.TAU / 4
        // Ticks on the rim, figures inside them, hands inside the figures: nothing crosses anything.
        repeat(60) {
            val a = angle(it / 60f)
            val five = it % 5 == 0
            val from = r - if (five) 14f else 11f
            line(
                midX + from * cos(a), midY + from * sin(a), midX + (r - 5f) * cos(a), midY + (r - 5f) * sin(a),
                if (five) 3.6f else 1.8f, if (five) ink else palette.mute,
            )
        }
        // A small dial keeps the quarters, and the smallest only its ticks.
        for (hour in 1..12) {
            if (r < 70f || (r < 105f && hour % 3 != 0)) continue
            val a = angle(hour / 12f)
            mid("$hour", midX + (r - NUMERALS) * cos(a), midY + (r - NUMERALS) * sin(a), 26f, 40f, step = 100, maxCap = r * 0.15f)
        }
        needle(midX, midY, angle((s.now.hour % 12 + s.now.minute / 60f) / 12f), r * 0.42f, 17f, ink)
        needle(midX, midY, angle(s.now.minute / 60f), r * 0.63f, 12f)
        pivot(midX, midY)
    }
}

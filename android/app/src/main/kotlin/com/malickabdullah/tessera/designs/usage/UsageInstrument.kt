package com.malickabdullah.tessera.designs.usage

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.ScreenUse
import com.malickabdullah.tessera.designs.figure
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.joined
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.radiusIn
import com.malickabdullah.tessera.designs.resting
import com.malickabdullah.tessera.designs.screenUse
import com.malickabdullah.tessera.designs.shows
import com.malickabdullah.tessera.designs.spent
import com.malickabdullah.tessera.designs.title
import com.malickabdullah.tessera.designs.wheel
import com.malickabdullah.tessera.designs.wheelSize
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.mix
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Screen time round a 24-hour dial: each quarter hour a mark as long as the time it took. */
object ScreenDialInstrument : InstrumentDesign() {
    override val id = "usage.screen_instrument"
    override val category = Category.USAGE
    override val name = "Screen dial"
    override val blurb = "Time on screen today, and when, round a 24-hour dial."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val options = listOf(Extra.label, Extra.yesterday)
    override val access = Access.USAGE

    override fun liveKey(scene: SceneInputs) = UsageKit.key(scene)

    override fun InstrumentKit.draw() = screenUse({ dial(it.centerX(), it.centerY(), radiusIn(it), null) }) { use ->
        val card = card()
        // Yesterday up to the same time, so a morning is compared with a morning.
        val before = if (shows(Extra.yesterday)) {
            use.on(use.today.date.minusDays(1))?.minutesBy(UsageKit.minuteOfDay(s))
        } else {
            null
        }
        if (w >= h * 1.4f) {
            val r = card.height() / 2f - 16f
            dial(card.left + r + 20f, card.centerY(), r, use)
            val left = card.left + 2 * r + 44f
            val room = card.right - left - 20f
            if (oneRow) {
                val line = before?.let { "${spent(it)} by now yesterday" } ?: if (shows(Extra.label)) "Screen time" else null
                return@screenUse reading(spent(use.today.minutes), line, room = RectF(left - 8f, card.top, card.right - 8f, card.bottom))
            }
            val cap = capHeight(type(72f), 100)
            val base = card.centerY() + when {
                shows(Extra.label) -> if (before == null) 52f else 24f
                before == null -> cap / 2f
                else -> (cap - 50f) / 2f
            }
            if (shows(Extra.label)) text("Screen time", left, base - cap - 26f, 29f, room, soft)
            figure(spent(use.today.minutes), null, left, base, 72f, room, centred = false)
            before?.let { text("${spent(it)} by now yesterday", left, base + 50f, 27f, room, soft) }
        } else {
            // The label keeps a band of its own, clear of the ring's topmost marks.
            val top = if (shows(Extra.label)) title(card, "Screen time", Paint.Align.CENTER) + 4f else card.top + 10f
            var floor = card.bottom - 12f
            before?.let {
                val base = card.bottom - 14f
                text("${spent(it)} yesterday", card.centerX(), base, 24f, card.width() - 36f, soft, align = Paint.Align.CENTER)
                floor = base - capHeight(type(24f)) - 10f
            }
            val r = min(card.width() / 2f - 6f, (floor - top) / 2f)
            val y = (top + floor) / 2f
            dial(card.centerX(), y, r, use)
            val inside = r * 1.12f
            if (use.today.minutes < 60) {
                figure("${use.today.minutes}", "min", card.centerX(), y + capHeight(type(44f), 100) / 2f, 44f, inside)
            } else {
                // Hours over minutes: the two lines stay large inside the ring.
                val hours = "${use.today.minutes / 60}h"
                val minutes = "${"%02d".format(use.today.minutes % 60)}m"
                mid(hours, card.centerX(), y - r * 0.17f, 46f, inside, step = 100, maxCap = r * 0.27f, role = TextRole.FIGURE)
                mid(minutes, card.centerX(), y + r * 0.22f, 32f, inside, soft, maxCap = r * 0.2f)
            }
        }
    }

    /** A ring of 96 quarter hours from midnight at the top, each filled as far as the screen was on in it. */
    private fun InstrumentKit.dial(x: Float, y: Float, r: Float, use: ScreenUse?) {
        val inner = r * 0.66f
        val width = max(3.4f, r * 0.045f)
        (use?.today?.quarters ?: List(96) { 0 }).forEachIndexed { i, seconds ->
            val angle = i / 96f * InstrumentKit.TAU - InstrumentKit.TAU / 4f
            fun spoke(to: Float, color: Int) =
                line(x + inner * cos(angle), y + inner * sin(angle), x + to * cos(angle), y + to * sin(angle), width, color)
            spoke(r, palette.well)
            if (seconds > 0) spoke(inner + max(width, min(1f, seconds / 900f) * (r - inner)), accent)
        }
        // The four quarters of the day, so that the top reads as midnight.
        listOf("0", "6", "12", "18").forEachIndexed { quarter, hour ->
            val angle = quarter / 4f * InstrumentKit.TAU - InstrumentKit.TAU / 4f
            // A large ring has room to number them; a small one holds the total inside.
            if (inner >= 70f && w >= h * 1.4f) {
                numeral(hour, x + (inner - 20f) * cos(angle), y + (inner - 20f) * sin(angle), soft)
            } else {
                dot(x + (inner - 9f) * cos(angle), y + (inner - 9f) * sin(angle), 3.4f, ink)
            }
        }
    }
}

/** Today's apps as rails: each as long as its share of the longest. */
object TopAppsInstrument : InstrumentDesign() {
    override val id = "usage.apps_instrument"
    override val category = Category.USAGE
    override val name = "App rails"
    override val blurb = "The apps that took the most time today."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.label, Extra.times)
    override val access = Access.USAGE

    private const val ROWS = 4

    override fun liveKey(scene: SceneInputs) =
        "${UsageKit.key(scene)}|${scene.data.screenUse?.apps?.joinToString { it.name }}"

    override fun InstrumentKit.draw() = screenUse({ rails(it) }) { use ->
        if (use.apps.isEmpty()) return@screenUse resting("No apps yet today") { rails(it) }
        val card = card()
        // One row has the height of two legible apps and no title.
        val rows = if (oneRow) 2 else ROWS
        val top = title(card, if (shows(Extra.label) && !oneRow) "Top apps today" else null) + 6f
        val left = card.left + 24f
        val right = card.right - 24f
        val apps = use.apps.take(rows)
        val row = (card.bottom - 8f - top) / rows
        val longest = apps.first().minutes.coerceAtLeast(1).toFloat()
        // Fewer apps than rows stand in the middle of the card, not at its head.
        val start = top + (rows - apps.size) * row / 2f
        apps.forEachIndexed { i, app ->
            val y = start + i * row
            val rail = y + row - 10f
            val size = min(29f, row * 0.5f)
            val used = if (shows(Extra.times)) {
                text(spent(app.minutes), right, rail - 12f, size, 180f, soft, align = Paint.Align.RIGHT, maxCap = row - 24f)
            } else {
                0f
            }
            text(app.name, left, rail - 12f, size, right - left - used - 20f, maxCap = row - 24f, role = TextRole.NAME)
            flat(RectF(left, rail - 5f, right, rail + 5f), palette.well)
            val end = left + (right - left) * app.minutes / longest
            flat(RectF(left, rail - 5f, max(end, left + 10f), rail + 5f), accent)
        }
    }

    private fun InstrumentKit.rails(area: RectF) = repeat(ROWS) {
        val y = area.top + area.height() * (it + 0.5f) / ROWS
        flat(RectF(area.left + 8f, y - 6f, area.right - 8f, y + 6f), palette.mute)
    }
}

/** A hand-held tally counter, one click for every unlock. */
object UnlockTallyInstrument : InstrumentDesign() {
    override val id = "usage.unlocks_instrument"
    override val category = Category.USAGE
    override val name = "Unlock counter"
    override val blurb = "How often you have unlocked your phone today."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.yesterday)
    override val access = Access.USAGE

    override fun liveKey(scene: SceneInputs) = UsageKit.key(scene)

    override fun InstrumentKit.draw() = screenUse({ counter(it, "000") }) { use ->
        val before = if (shows(Extra.yesterday)) {
            use.on(use.today.date.minusDays(1))?.unlocksBy(UsageKit.minuteOfDay(s))
        } else {
            null
        }
        val count = use.today.unlocks.size
        if (oneRow) return@screenUse reading("$count", before?.let { "$it by now yesterday" } ?: "today", if (count == 1) "unlock" else "unlocks")
        val card = card()
        val top = title(card, "Unlocks today", Paint.Align.CENTER)
        var base = card.bottom - 14f
        before?.let {
            text("$it by now yesterday", card.centerX(), base, 24f, card.width() - 32f, soft, align = Paint.Align.CENTER)
            base -= capHeight(type(24f)) + 12f
        }
        counter(RectF(card.left + 10f, top, card.right - 10f, base), "%03d".format(count))
    }

    /** The clicker: thumb button on top, finger ring at its shoulder, the wheels across its body. */
    private fun InstrumentKit.counter(area: RectF, digits: String) {
        val x = area.centerX()
        val metal = if (palette.dark) palette.mute else palette.solid
        val body = RectF(area.left, area.top + 24f, area.right, area.bottom)
        flat(RectF(x - 16f, area.top + 4f, x + 16f, body.top + 8f), metal, 6f)
        flat(RectF(x - 32f, area.top, x + 32f, area.top + 18f), accent, 8f)
        arc(body.right - 30f, body.top - 2f, 17f, 0f, InstrumentKit.TAU, 9f, metal)
        face(body, metal, min(body.height() / 2f, 64f))
        val gap = 5f
        val width = min(62f, (body.width() - 40f) / digits.length - gap)
        val height = min(body.height() - 30f, 96f)
        val size = wheelSize(width, height)
        digits.forEachIndexed { i, digit ->
            val at = x + (i - (digits.length - 1) / 2f) * (width + gap)
            wheel(RectF(at - width / 2f, body.centerY() - height / 2f, at + width / 2f, body.centerY() + height / 2f), digit.toString(), size)
        }
    }
}

/** A desk bell that counts the day's notifications. */
object NotificationBellInstrument : InstrumentDesign() {
    override val id = "usage.notifications_instrument"
    override val category = Category.USAGE
    override val name = "Desk bell"
    override val blurb = "How many notifications today, and how many still wait."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label, Extra.waiting, hourFormatToggle)
    override val signals = setOf(Signal.NOTIFICATIONS)
    override val access = Access.NOTIFICATION_ACCESS

    override fun liveKey(scene: SceneInputs) = scene.data.notifications?.let { "${scene.now.toLocalDate()}|${it.count}|${it.waiting}" } ?: "none"

    override fun InstrumentKit.draw() {
        val day = s.data.notifications ?: return resting("Allow notification access") { bell(it) }
        // A count that began partway through the day says so, in the title's place.
        val since = day.since.atZone(s.now.zone)
        val partial = since > s.now.toLocalDate().atStartOfDay(s.now.zone)
        val name = if (partial) "Since ${time(since.toLocalTime())}" else if (shows(Extra.label)) "Notifications" else null
        val waiting = if (shows(Extra.waiting)) "${day.waiting} waiting" else null
        if (oneRow) return reading("${day.count}", joined(name, waiting))
        val card = card()
        val top = title(card, name, Paint.Align.CENTER)
        var base = card.bottom - 18f
        if (waiting != null) {
            text(waiting, card.centerX(), base, 25f, card.width() - 36f, soft, align = Paint.Align.CENTER)
            base -= capHeight(type(25f)) + 13f
        }
        figure("${day.count}", null, card.centerX(), base, 62f, card.width() - 36f)
        bell(RectF(card.left + 10f, top, card.right - 10f, base - capHeight(type(62f), 100) - 14f))
    }

    /** A dome as large as [area] allows, on its foot, with the button on top. */
    private fun InstrumentKit.bell(area: RectF) {
        val x = area.centerX()
        val metal = if (palette.dark) palette.mute else palette.solid
        val rx = min(area.width() / 2f - 14f, (area.height() - 40f) * 1.5f)
        val ry = min(area.height() - 40f, rx)
        val foot = area.centerY() + (ry + 40f) / 2f
        val rim = foot - 16f
        flat(RectF(x - rx - 14f, rim, x + rx + 14f, foot), metal, 8f)
        val dome = RectF(x - rx, rim - ry, x + rx, rim + ry)
        path(Path().apply { moveTo(x - rx, rim); arcTo(dome, 180f, 180f); close() }, accent)
        c.drawArc(
            RectF(dome).apply { inset(rx * 0.24f, ry * 0.24f) }, 202f, 50f, false,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 9f
                strokeCap = android.graphics.Paint.Cap.ROUND
                color = mix(accent, -1, 0.45f)
            },
        )
        flat(RectF(x - 7f, rim - ry - 14f, x + 7f, rim - ry + 4f), metal, 3f)
        disc(x, rim - ry - 15f, 13f, knobColor)
    }
}

/** This week's screen time as stacks of blocks, a block an hour. */
object ScreenBlocksInstrument : InstrumentDesign() {
    override val id = "usage.week_instrument"
    override val category = Category.USAGE
    override val name = "Week blocks"
    override val blurb = "This week's screen time day by day, a block for each hour."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.average, Extra.times)
    override val access = Access.USAGE

    override fun liveKey(scene: SceneInputs) = UsageKit.key(scene)

    override fun InstrumentKit.draw() = screenUse({ blocks(it) }) { use ->
        val today = use.today.date
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = (0L..6L).map { monday.plusDays(it) }
        val minutes = week.map { use.on(it)?.minutes }
        val card = card()
        val barred = !oneRow || card.width() >= 520f
        if (!oneRow) title(card, "Screen time this week")
        // Averages are of finished days only; today is still being spent.
        val finished = week.filter { it < today }.mapNotNull { use.on(it)?.minutes }
        val average = if (finished.isEmpty() || !shows(Extra.average)) null else finished.average().roundToInt()
        if (!oneRow) average?.let { text("Average ${UsageKit.clock(it)}", card.right - 22f, card.top + 44f, 26f, card.width() * 0.4f, ink, align = Paint.Align.RIGHT) }

        if (oneRow) {
            // Today's time stands beside the week's bars, in the title's place.
            val beside = if (barred) card.left + card.width() * 0.42f else card.right
            val line = average?.let { "Average ${UsageKit.clock(it)}" } ?: "Screen time today"
            reading(spent(use.today.minutes), line, room = RectF(card.left, card.top, beside, card.bottom), size = 80f)
            if (!barred) return@screenUse
        }
        val left = card.left + if (oneRow) card.width() * 0.42f + 8f else 16f
        val step = (card.right - 16f - left) / 7f
        var dayBase = card.bottom - 14f
        val times = shows(Extra.times) && !oneRow
        val timeBase = dayBase
        if (times) dayBase -= capHeight(type(22f)) + 12f
        val floor = dayBase - capHeight(type(25f)) - 12f
        val top = card.top + if (oneRow) 16f else 64f
        val hours = max(1, ceil(minutes.maxOf { it ?: 0 } / 60f).toInt())
        // A light day must not swell one block to the whole height.
        val block = min(34f, (floor - top) / hours)
        val half = min(30f, step * 0.34f)
        week.forEachIndexed { i, day ->
            val x = left + step * (i + 0.5f)
            val value = minutes[i]
            val color = if (day == today) accent else palette.mute
            if (value != null && value > 0) {
                for (hour in 0 until ceil(value / 60f).toInt()) {
                    val part = min(1f, value / 60f - hour)
                    val foot = floor - hour * block
                    val gap = min(4f, block * 0.18f)
                    flat(RectF(x - half, foot - max(3f, block * part - gap), x + half, foot), color, min(6f, block * part / 3f))
                }
            } else {
                flat(RectF(x - half, floor - 4f, x + half, floor), palette.well)
            }
            val label = day.dayOfWeek.getDisplayName(if (step < 70f) TextStyle.NARROW else TextStyle.SHORT, Locale.getDefault())
            text(label, x, dayBase, 25f, step - 4f, if (day == today) ink else soft, step = if (day == today) 200 else 0, align = Paint.Align.CENTER)
            if (times && value != null) text(UsageKit.clock(value), x, timeBase, 22f, step - 4f, soft, align = Paint.Align.CENTER)
        }
    }

    private fun InstrumentKit.blocks(area: RectF) {
        val step = area.width() / 7f
        for (day in 0 until 7) {
            val x = area.left + step * (day + 0.5f)
            for (i in 0 until 3) {
                val foot = area.bottom - i * area.height() / 3.2f
                flat(RectF(x - step * 0.3f, foot - area.height() / 4f, x + step * 0.3f, foot), palette.mute, 6f)
            }
        }
    }
}

package com.malickabdullah.tessera.designs.countdown

import android.graphics.Paint
import android.graphics.Path
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.entry
import com.malickabdullah.tessera.designs.light.shortDate
import com.malickabdullah.tessera.designs.light.width
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.withAlpha
import kotlin.math.abs
import kotlin.math.min

/** A disc that waxes from the day the date was chosen until the day itself. */
object CountdownLight : LightDesign() {
    override val id = "countdown.light"
    override val category = Category.COUNTDOWN
    override val name = "Countdown"
    override val blurb = "Days to your date, with a light that fills as it nears."
    override val sizes = listOf(SizeClass.SMALL)
    override val signals = setOf(Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) =
        "${scene.now.toLocalDate()}|${scene.data.content.countdownTitle}|${scene.data.content.countdownDate}|${scene.data.content.countdownStart}"

    override fun LightKit.draw() {
        val content = s.data.content
        val target = content.countdownDate ?: return notice(name, "No date yet", "Tap to pick one")
        val today = s.now.toLocalDate()
        val days = CountdownMath.days(today, target)
        label(content.countdownTitle.ifBlank { name })
        when {
            days == 0L -> value("Today", note = shortDate(target, today))
            else -> value("${abs(days)}", unit(days), shortDate(target, today))
        }
        val room = picture()
        val r = min(62f, room.height() / 2f - 4f)
        if (r < 10f) return
        val x = midX
        val y = room.centerY()
        // Without the day the date was chosen there is no span to show a part of.
        val start = content.countdownStart
        val q = when {
            days <= 0 -> 1f
            start == null || !start.isBefore(target) -> null
            else -> (CountdownMath.days(start, today) / CountdownMath.days(start, target).toFloat()).coerceIn(0f, 1f)
        }
        glow(x + 18f, y, r * 2.4f, 0.85f)
        val disc = Path().apply { addCircle(x, y, r, Path.Direction.CW) }
        if (q != null) {
            disc(x, y, r)
            // The night side slides off the disc to the left as the day nears.
            clip(disc) { if (q < 1f) dot(x - 2f * r * q, y, r * 1.02f, palette.shade) }
        } else {
            dot(x, y, r, palette.shade)
        }
        stroke(disc, 1.4f, withAlpha(tone.core, 0.35f))
    }

    private fun unit(days: Long) = when {
        days == 1L -> "day"
        days > 0 -> "days"
        days == -1L -> "day ago"
        else -> "days ago"
    }
}

/** Every date being counted to, soonest first. */
object CountdownListLight : LightDesign() {
    override val id = "countdown.list_light"
    override val category = Category.COUNTDOWN
    override val name = "Countdowns"
    override val blurb = "All your dates in order, with the days to each."
    override val sizes = listOf(SizeClass.WIDE)
    override val signals = setOf(Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${items(scene)}"

    private fun items(s: SceneInputs): List<CountdownMath.Item> {
        val content = s.data.content
        val own = content.countdownDate?.let { CountdownMath.Item(content.countdownTitle.ifBlank { "Countdown" }, it) }
        return listOfNotNull(own) + content.events.map { CountdownMath.Item(it.title, it.date) }
    }

    override fun LightKit.draw() {
        val today = s.now.toLocalDate()
        val all = items(s)
        if (all.isEmpty()) return notice(name, "No dates yet", "Tap to add one")
        label(name, "${all.size}".takeIf { all.size > 1 })
        val room = picture(0f)
        room.bottom += 8f
        val rows = CountdownMath.upcoming(all, today, (room.height() / 52f).toInt().coerceIn(1, 5))
        val step = min(68f, room.height() / rows.size)
        val dates = rows.map { shortDate(it.date, today) }
        val left = rows.map {
            val days = CountdownMath.days(today, it.date)
            when {
                days == 0L -> "Today"
                days == 1L -> "1 day"
                days > 0 -> "$days days"
                days == -1L -> "1 day ago"
                else -> "${-days} days ago"
            }
        }
        val rail = LightKit.MARGIN + 6f
        val dateX = LightKit.MARGIN + 34f
        val dateWidth = min(dates.maxOf { width(it, type(20f), TextRole.SMALL) }, (right - LightKit.MARGIN) * 0.3f)
        val titleX = dateX + dateWidth + 22f
        fun y(i: Int) = room.top + step * (i + 0.5f)
        if (rows.size > 1) line(rail, y(0), rail, y(rows.lastIndex), 2f)
        rows.forEachIndexed { i, item ->
            val lit = i == 0
            if (lit) head(rail, y(i), 7f, 90f) else dot(rail, y(i), 6f, palette.mute)
            val tail = min(width(left[i], type(27f)), (right - titleX) * 0.45f)
            text(dates[i], dateX, y(i) + 7f, 20f, dateWidth, if (lit) ink else soft, TextRole.SMALL)
            entry(item.title, titleX, y(i) + 9f, 27f, right - titleX - tail - 16f)
            text(left[i], right, y(i) + 9f, 27f, tail, if (lit) ink else soft, align = Paint.Align.RIGHT)
        }
    }
}

package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import com.malickabdullah.tessera.designs.DotText
import com.malickabdullah.tessera.designs.Kit
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.ClockText
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.dateFormatToggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.temporal.IsoFields
import kotlin.math.min

object ClockMatrix : DrawnClock() {
    override val id = "clock.matrix"
    override val category = Category.CLOCK
    override val name = "Dot Matrix"
    override val blurb = "LED-grid time over a lattice of unlit dots, with a 24-dot track of the day."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE, SizeClass.LARGE)
    override val defaults = Style.of("dot", 700, text = 0xFFF2F3F5, accent = 0xFFD4FF3A, background = 0xFF0C0C0D)
    override val toggles = listOf(
        hourFormatToggle,
        dateFormatToggle,
        Toggle.Switch("pulse", "Pulsing LED", true),
        Toggle.Switch("track", "Day track", true),
        Extra.nextAlarmOff,
    )
    override val motion = "The LED beside the date pulses once a second."

    override fun clock(s: Scene) {
        val b = s.box
        s.dotGrid(RectF(0f, 0f, s.w, s.h), 6.5f, 0.85f, s.ink(0.07f))

        val headerH = 14f * s.k
        s.clock(
            RectF(b.left, b.top, b.right - 14f, b.top + headerH),
            s.datePattern("EEE dd MMM", "EEE "),
            10.5f * s.k,
            s.ink(0.72f),
            font = "mono",
            weight = 500,
            gravity = Gravity.START or Gravity.CENTER_VERTICAL,
            caps = true,
        )
        val led = RectF(b.right - 8f, b.top + headerH / 2f - 4f, b.right, b.top + headerH / 2f + 4f)
        s.canvas.drawCircle(led.centerX(), led.centerY(), 3.2f, s.fill(s.ink(0.12f, s.accent)))
        if (s.flag("pulse")) {
            s.flipper(led, 1000, 2) { i -> drawCircle(led.centerX(), led.centerY(), 3.2f, s.fill(if (i == 0) s.accent else s.ink(0.25f, s.accent))) }
        } else {
            s.canvas.drawCircle(led.centerX(), led.centerY(), 3.2f, s.fill(s.accent))
        }

        val track = s.flag("track") && s.h >= 120f
        val tall = s.h >= 300f
        val alarmH = alarmHeight(s)
        val footerH = (if (track) 16f else 0f) + (if (tall) 16f else 0f) + alarmH
        val area = RectF(b.left, b.top + headerH + 6f, b.right, b.bottom - footerH)
        // Square boxes stack hours over minutes, so the digits use the height instead of one thin row.
        val stacked = s.h >= s.w * 0.8f
        if (stacked) {
            // Hours over minutes, sized by cap height so the digits fill the tile. Two grid rows apart,
            // and as far from the date above and whatever is below, so nothing crowds the time.
            val above = b.top + 11f * s.k
            val below = when {
                alarmH > 0f -> b.bottom - footerH + alarmH - ALARM_LINE * s.k
                tall -> b.bottom - 18f - 7f * s.k
                track -> b.bottom - 8f
                else -> b.bottom
            }
            val gaps = if (footerH > 0f) 3 else 2
            val hours = s.timePattern("hh", "HH")
            val size = s.clockSize(
                listOf(hours, "mm"),
                area.width(),
                s.h,
                s.fitCaps(Kit.widest(s, "88"), area.width(), (below - above) / (2f + gaps * 2f / 7f)) * s.hero,
            )
            val cap = s.capHeight(s.paint(size))
            val gap = cap * 2f / 7f
            // The tile's own margin is the space below when nothing else is there.
            val room = below - above - (if (footerH > 0f) 0f else gap)
            val top = below - room / 2f - cap - gap / 2f
            val center = Paint.Align.CENTER
            digits(s, hours, area.centerX(), top + cap, s.paint(size, align = center))
            digits(s, "mm", area.centerX(), top + cap * 2f + gap, s.paint(size, s.accent, align = center))
        } else {
            // Hours and minutes sit either side of a colon cell in the middle, so the colon stays put.
            val hours = s.timePattern("h", "HH")
            // Two halves, each with room for the wider one, and the colon's cell between them.
            val sample = s.paint(100f)
            val half = maxOf(ClockText.widest(hours, false, sample), ClockText.widest("mm", false, sample))
            val room = area.width() / (2f * half + sample.measureText("8")) * 100f
            val size = min(room, s.fitCaps(Kit.widest(s, "88:88"), area.width(), area.height() * 0.8f) * s.hero)
            val p = s.paint(size)
            val cell = p.measureText("8")
            val colon = area.centerX() - cell / 2f
            val baseline = area.centerY() + s.capHeight(p) / 2f
            digits(s, hours, colon, baseline, s.paint(size, align = Paint.Align.RIGHT))
            DotText.draw(s.canvas, ":", colon, baseline, p, s.style.font)
            digits(s, "mm", colon + cell, baseline, p)
        }

        if (alarmH > 0f) alarmLine(s, b.left, b.bottom - footerH + alarmH, b.width())
        if (track) drawDayTrack(s, RectF(b.left, b.bottom - 8f, b.right, b.bottom))
        if (tall) {
            val week = s.now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
            val label = "WK %02d · DAY %03d".format(week, s.now.dayOfYear)
            val p = s.paint(9.5f * s.k, s.ink(0.5f), font = "mono", weight = 500, align = Paint.Align.RIGHT, tracking = 0.12f)
            s.canvas.drawText(label, b.right, b.bottom - 18f, p)
        }
    }

    private fun digits(s: Scene, pattern: String, x: Float, baseline: Float, p: Paint) =
        s.canvas.drawText(ClockText.format(pattern, s.now, caps = false), x, baseline, p)

    private fun drawDayTrack(s: Scene, r: RectF) {
        val step = r.width() / 23f
        val cy = r.centerY()
        for (i in 0 until 24) {
            val x = r.left + i * step
            val color = when {
                i < s.now.hour -> s.ink(0.55f)
                i == s.now.hour -> s.accent
                else -> s.ink(0.14f)
            }
            s.canvas.drawCircle(x, cy, if (i == s.now.hour) 2.6f else if (i % 6 == 0) 2f else 1.5f, s.fill(color))
        }
    }
}

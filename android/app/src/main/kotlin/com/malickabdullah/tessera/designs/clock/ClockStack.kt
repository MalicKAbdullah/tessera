package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import com.malickabdullah.tessera.designs.Kit
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.Format

object ClockStack : DrawnClock() {
    override val id = "clock.stack"
    override val category = Category.CLOCK
    override val name = "Bold Stack"
    override val blurb = "Hours over minutes, set big and heavy, with a ruler of the day along the edge."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.LARGE)
    override val formats = setOf(Format.TIME, Format.DATE)
    override val defaults = Style.of("grotesk", 700, text = 0xFF141414, accent = 0xFF2F6BFF, background = 0xFFEEF0F3, tracking = -0.02f)
    override val toggles = listOf(Toggle.Switch("ruler", "Hour ruler", true), Extra.nextAlarmOff)

    override fun clock(s: Scene) {
        val b = s.box
        // Too low to stack: the time on one line.
        if (b.height() < 60f) {
            s.clock(b, s.timePattern("h:mm", "HH:mm"), b.height(), gravity = Gravity.START or Gravity.CENTER_VERTICAL)
            return
        }
        val ruler = s.flag("ruler")
        val rulerW = if (ruler) 18f else 0f
        val metaH = 14f * s.k
        // The weekday is whole only where the longest one clears the longest date.
        val meta = s.paint(10.5f * s.k, font = "mono", weight = 500)
        val whole = s.clockWidth("EEEE", meta) + s.clockWidth(s.datePattern(), meta) + 6f <= b.width() - rulerW - 4f
        s.clock(
            RectF(b.left, b.top, b.right - rulerW, b.top + metaH),
            if (whole) "EEEE" else "EEE",
            10.5f * s.k,
            s.ink(0.6f),
            font = "mono",
            weight = 500,
            gravity = Gravity.START or Gravity.CENTER_VERTICAL,
            caps = true,
        )
        s.clock(
            RectF(b.left, b.top, b.right - rulerW - 4f, b.top + metaH),
            s.datePattern(),
            10.5f * s.k,
            s.accent,
            font = "mono",
            weight = 500,
            gravity = Gravity.END or Gravity.CENTER_VERTICAL,
            caps = true,
        )

        val alarmH = alarmHeight(s)
        val area = RectF(b.left - 2f, b.top + metaH + 2f, b.right - rulerW - 4f, b.bottom - alarmH)
        val rowH = area.height() / 2f
        val hours = s.timePattern("hh", "HH")
        val size = s.clockSize(listOf(hours, "mm"), area.width(), rowH, s.fit(Kit.widest(s, "88"), area.width(), rowH) * s.hero)
        s.clock(RectF(area.left, area.top, area.right, area.top + rowH), hours, size, gravity = Gravity.START or Gravity.CENTER_VERTICAL)
        s.clock(RectF(area.left, area.top + rowH, area.right, area.bottom), "mm", size, s.accent, gravity = Gravity.START or Gravity.CENTER_VERTICAL)
        s.canvas.drawLine(b.left, area.top + rowH, area.right, area.top + rowH, s.stroke(s.ink(0.1f), 1f))

        if (alarmH > 0f) alarmLine(s, b.left, b.bottom, b.width() - rulerW - 4f)
        if (ruler) drawRuler(s, RectF(b.right - 10f, b.top + 2f, b.right, b.bottom - 2f))
    }

    private fun drawRuler(s: Scene, r: RectF) {
        val step = r.height() / 24f
        val tick = s.stroke(s.ink(0.3f), 1f)
        val major = s.stroke(s.ink(0.7f), 1.4f)
        for (i in 0..24) {
            val y = r.top + i * step
            val long = i % 6 == 0
            s.canvas.drawLine(r.right - if (long) 9f else 5f, y, r.right, y, if (long) major else tick)
        }
        val y = r.top + (s.now.hour + s.now.minute / 60f) * step
        val marker = Path().apply {
            moveTo(r.right - 10f, y)
            lineTo(r.right - 16f, y - 3.5f)
            lineTo(r.right - 16f, y + 3.5f)
            close()
        }
        s.canvas.drawPath(marker, s.fill(s.accent))
        s.canvas.drawLine(r.right - 10f, y, r.right, y, s.stroke(s.accent, 2f))
        val label = s.paint(7f * s.k, s.ink(0.45f), font = "mono", weight = 500, align = Paint.Align.RIGHT)
        for (i in listOf(6, 12, 18)) s.canvas.drawText("%02d".format(i), r.right - 11f, r.top + i * step + 2.5f, label)
    }
}

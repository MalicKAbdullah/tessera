package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import com.malickabdullah.tessera.designs.DotText
import com.malickabdullah.tessera.designs.Kit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.ClockText
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.temporal.IsoFields

object ClockMatrix : WidgetDesign {
    override val id = "clock.matrix"
    override val category = Category.CLOCK
    override val name = "Dot Matrix"
    override val blurb = "LED-grid time over a lattice of unlit dots, with a 24-dot track of the day."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE, SizeClass.LARGE)
    override val defaults = Style.of("dot", 700, text = 0xFFF2F3F5, accent = 0xFFD4FF3A, background = 0xFF0C0C0D)
    override val toggles = listOf(
        hourFormatToggle,
        Toggle.Switch("pulse", "Pulsing LED", true),
        Toggle.Switch("track", "Day track", true),
    )
    override val motion = "The LED beside the date pulses once a second."

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}|${scene.now.hour}"

    override fun draw(s: Scene) {
        val b = s.box
        s.dotGrid(RectF(0f, 0f, s.w, s.h), 6.5f, 0.85f, s.ink(0.07f))

        val headerH = 14f * s.k
        s.textClock(
            RectF(b.left, b.top, b.right - 14f, b.top + headerH),
            "EEE dd MMM" to "EEE dd MMM",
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
        val footerH = (if (track) 16f else 0f) + (if (tall) 16f else 0f)
        val area = RectF(b.left, b.top + headerH + 6f, b.right, b.bottom - footerH)
        // Square boxes stack hours over minutes, so the digits use the height instead of one thin row.
        val stacked = s.h >= s.w * 0.8f
        if (stacked) {
            // Hours over minutes, sized by cap height so the digits fill the tile, two grid rows apart.
            val hours = s.timeFormats("hh", "HH")
            val size = s.clockSize(
                hours.toList() + "mm",
                area.width(),
                s.h,
                s.fitCaps(Kit.widest(s, "88"), area.width(), area.height() / (2f + 2f / 7f)) * s.hero,
            )
            val cap = s.capHeight(s.paint(size))
            val gap = cap * 2f / 7f
            val top = area.centerY() - cap - gap / 2f
            val center = Gravity.CENTER_HORIZONTAL
            clockLine(s, area.left, area.right, top + cap, size, hours, s.text, center)
            clockLine(s, area.left, area.right, top + cap * 2f + gap, size, "mm" to "mm", s.accent, center)
        } else {
            // Hours and minutes are separate clocks so the colon can be drawn as two round dots:
            // Doto's own colon reads as a dagger. They sit either side of a colon cell in the middle.
            val hours = s.timeFormats("h", "HH")
            val text = ClockText(s.context, Fonts.face(s.style.font, s.style.weight))
            val size = ClockText.largest(s.fitCaps(Kit.widest(s, "88:88"), area.width(), area.height() * 0.8f) * s.hero) {
                val side = (area.width() - s.paint(it).measureText("8")) / 2f
                text.lineHeightDp(it) <= s.h && text.fitsWidth(hours.toList() + "mm", false, it, side)
            }
            val p = s.paint(size)
            val cell = p.measureText("8")
            val colon = area.centerX() - cell / 2f
            val baseline = area.centerY() + s.capHeight(p) / 2f
            clockLine(s, area.left, colon, baseline, size, hours, s.text, Gravity.END)
            DotText.draw(s.canvas, ":", colon, baseline, p, s.style.font)
            clockLine(s, colon + cell, area.right, baseline, size, "mm" to "mm", s.text, Gravity.START)
        }

        if (track) drawDayTrack(s, RectF(b.left, b.bottom - 8f, b.right, b.bottom))
        if (tall) {
            val week = s.now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
            val label = "WK %02d · DAY %03d".format(week, s.now.dayOfYear)
            val p = s.paint(9.5f * s.k, s.ink(0.5f), font = "mono", weight = 500, align = Paint.Align.RIGHT, tracking = 0.12f)
            s.canvas.drawText(label, b.right, b.bottom - 18f, p)
        }
    }

    /** A live clock whose text sits on [baseline] between [left] and [right], in a box one line tall. */
    private fun clockLine(s: Scene, left: Float, right: Float, baseline: Float, size: Float, formats: Pair<String, String>, color: Int, gravity: Int) {
        val top = baseline + s.paint(size).fontMetrics.ascent
        val height = ClockText(s.context, Fonts.face(s.style.font, s.style.weight)).lineHeightDp(size)
        s.textClock(RectF(left, top, right, top + height), formats, size, color, gravity = gravity or Gravity.TOP)
    }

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

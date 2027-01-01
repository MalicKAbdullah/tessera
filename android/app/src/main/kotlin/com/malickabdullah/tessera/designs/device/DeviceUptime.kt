package com.malickabdullah.tessera.designs.device

import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.WidgetDesign
import java.time.ZonedDateTime
import com.malickabdullah.tessera.engine.Format

object DeviceUptime : WidgetDesign {
    override val id = "device.uptime"
    override val category = Category.DEVICE
    override val name = "Uptime"
    override val blurb = "How long since the phone last restarted, with the boot time and a 30-day strip."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val formats = setOf(Format.TIME, Format.DATE)
    override val defaults = Style.of("condensed", 500, text = 0xFFF2F3F5, accent = 0xFF9BE15D, background = 0xFF161816)

    override fun liveKey(scene: SceneInputs) = DeviceKit.uptime(scene.data.uptimeMs)

    override fun draw(s: Scene) {
        val up = s.data.uptimeMs
        val b = s.box
        val boot = s.now.minusNanos(up * 1_000_000)
        s.canvas.drawText("UPTIME", b.left, b.top + 9f, DeviceKit.label(s, 9.5f, s.accent))
        val text = DeviceKit.uptime(up)
        val wide = s.w >= s.h * 1.4f
        val heroW = if (wide) b.width() * 0.55f else b.width()
        val size = s.fit(text, heroW, b.height() * 0.5f) * s.hero
        val baseline = b.top + 20f + size * 0.8f
        s.canvas.drawText(text, b.left - 1f, baseline, s.paint(size, s.text))
        if (wide) {
            // The boot moment beside the hero, so the 4×2 has no empty middle.
            val x = b.left + b.width() * 0.62f
            val value = s.paint(15f * s.k, s.text, font = "mono", weight = 500)
            val rows = listOf(
                "BOOTED" to s.date(boot, "EEE ").uppercase(),
                "AT" to bootTime(s, boot),
            )
            val rowH = (b.bottom - 30f - (b.top + 18f)) / rows.size
            rows.forEachIndexed { i, (label, v) ->
                val top = b.top + 18f + rowH * i
                s.canvas.drawText(label, x, top + 9f, DeviceKit.label(s, 8f))
                s.canvas.drawText(v, x, top + 9f + 17f * s.k, value)
            }
        } else {
            // Boot day and time as two labelled columns between the hero and the day strip.
            val top = baseline + (b.bottom - 14f - baseline) / 2f - 13f * s.k
            val value = s.paint(12.5f * s.k, s.text, font = "mono", weight = 500)
            val day = s.date(boot, "EEE ").uppercase()
            val time = bootTime(s, boot)
            value.textSize *= min(1f, (b.width() - 8f) / (value.measureText(day) + value.measureText(time)))
            s.canvas.drawText("BOOTED", b.left, top + 8f, DeviceKit.label(s, 8f))
            s.canvas.drawText(day, b.left, top + 8f + 16f * s.k, value)
            // The time takes its column, or as much further left as it needs to stay on the tile.
            val x = min(b.left + b.width() * 0.68f, b.right - value.measureText(time))
            s.canvas.drawText("AT", x, top + 8f, DeviceKit.label(s, 8f))
            s.canvas.drawText(time, x, top + 8f + 16f * s.k, value)
        }
        // One cell per day for 30 days: days elapsed since boot lit, today's cell half-lit.
        val days = (up / 86_400_000L).toInt()
        val strip = RectF(b.left, b.bottom - 10f, b.right, b.bottom)
        val cells = if (wide) 30 else 15
        val gap = 2.5f
        val w = (strip.width() - gap * (cells - 1)) / cells
        for (i in 0 until cells) {
            val x = strip.left + i * (w + gap)
            val c = when {
                i < days -> s.accent
                i == days -> s.ink(0.45f, s.accent)
                else -> s.ink(0.1f)
            }
            s.canvas.drawRoundRect(RectF(x, strip.top, x + w, strip.bottom), 2f, 2f, s.fill(c))
        }
        if (days >= cells) {
            s.canvas.drawText("$days DAYS", b.right, strip.top - 6f, DeviceKit.label(s, 8.5f, s.ink(0.7f), Paint.Align.RIGHT))
        }
    }

    /** A boot time reads 24-hour until the user asks for 12-hour, whatever the phone's clock does. */
    private fun bootTime(s: Scene, at: ZonedDateTime): String = s.name(at, if (s.chosen(Format.TIME) == "12") "h:mm a" else "HH:mm")
}

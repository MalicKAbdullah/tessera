package com.malickabdullah.tessera.designs.battery

import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import com.malickabdullah.tessera.data.BatterySample
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.Instant
import java.time.LocalTime

/** The battery over the last day, as far back as Tessera has been recording it. */
object BatteryDay : LightDesign() {
    override val id = "battery.day_light"
    override val category = Category.BATTERY
    override val name = "Battery history"
    override val blurb = "The last 24 hours of your battery, when it was full and how long it will last."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(hourFormatToggle)
    override val signals = setOf(Signal.BATTERY)

    private const val DAY_MINUTES = 24 * 60

    override fun liveKey(scene: SceneInputs) =
        "${BatteryKit.key(scene)}|${scene.now.toEpochSecond() / 900}|${BatteryKit.end(scene)?.toEpochSecond()}"

    override fun LightKit.draw() {
        val now = s.now.toEpochSecond() / 60
        val samples = s.data.batteryHistory.filter { now - it.epochMinute in 0..DAY_MINUTES }
        if (samples.size < 2) return notice("Battery history", "Counting from now", "The line grows as the day goes")
        val first = samples.first().epochMinute
        // Half an hour short of a day still reads as a whole one.
        val span = if (now - first >= DAY_MINUTES - 30) arrayOf("Last 24 hours", "24 h") else arrayOf("Since ${clock(first)}")
        label("Battery", aside("Battery", *span))
        value("${s.data.battery.level}", "%", with(BatteryLight) { outlook() }?.let(::spelledOut))
        val room = picture()
        if (room.height() > 40f) chart(samples, now, room)
    }

    private fun spelledOut(outlook: String) = if (outlook.startsWith("until ")) "Lasts $outlook" else outlook

    private fun LightKit.clock(epochMinute: Long): String =
        time(LocalTime.from(Instant.ofEpochSecond(epochMinute * 60).atZone(s.now.zone)))

    private fun LightKit.chart(samples: List<BatterySample>, now: Long, room: RectF) {
        val notes = room.height() > 100f
        val top = if (notes) room.top + capHeight(type(LightKit.SMALL)) + 12f else room.top + 6f
        val bottom = room.bottom + 8f
        fun x(minute: Long) = room.right - 8f - (now - minute) / DAY_MINUTES.toFloat() * (room.width() - 8f)
        fun y(level: Int) = bottom - level / 100f * (bottom - top)
        val points = samples.map { PointF(x(it.epochMinute), y(it.level)) }

        // The note on the last full charge goes above its moment, clear of the line.
        val full = samples.zipWithNext().lastOrNull { (a, b) -> a.level < 100 && b.level >= 100 }?.second
        if (notes && full != null) {
            val text = "Full at ${clock(full.epochMinute)}"
            val half = room.width() / 4f
            text(text, x(full.epochMinute).coerceIn(room.left + half, room.right - half), room.top + capHeight(type(LightKit.SMALL)), 18f, 2 * half, soft, align = Paint.Align.CENTER)
        }
        val low = samples.minBy { it.level }
        if (notes && low.level < 55 && low != samples.last()) {
            val half = 40f
            val at = y(low.level) - 18f
            text("${low.level}%", x(low.epochMinute).coerceIn(room.left + half, room.right - half), at, 18f, 2 * half, soft, align = Paint.Align.CENTER)
        }
        aroundText {
            fill(under(points, bottom), ramp(0f, bottom, 0f, top, from = 0f, to = 0.42f, color = tone.glow))
            line(room.left, y(20), room.right, y(20), 1.4f)
            stroke(curve(points), LightKit.LINE_WIDTH, ramp(points.first().x, 0f, points.last().x, 0f, from = 0.3f))
        }
        points.last().let { head(it.x, it.y) }
    }
}

package com.malickabdullah.tessera.designs.network

import android.graphics.PointF
import android.graphics.RectF
import com.malickabdullah.tessera.data.Speed
import com.malickabdullah.tessera.data.SpeedMeter
import com.malickabdullah.tessera.data.SpeedState
import com.malickabdullah.tessera.data.UsageHistory
import com.malickabdullah.tessera.designs.device.DeviceKit
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.liveToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.pow

/**
 * Speed while it is being measured (see
 * [com.malickabdullah.tessera.engine.LiveService]), and the data used today
 * whenever it is not: a speed read once and left standing would be untrue.
 */
object NetworkSpeed : LightDesign() {
    override val id = "network.speed"
    override val category = Category.NETWORK
    override val name = "Network speed"
    override val blurb = "Data used today, or your speed as it happens once you switch Live on."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(liveToggle, hourFormatToggle)
    override val signals = setOf(Signal.NETWORK)

    /** Bits per second at which a wave reaches full height when nothing in view is faster: background chatter should look like it. */
    private const val CALM = 1_000_000f

    override fun liveKey(scene: SceneInputs): String {
        val transport = scene.data.network.transport
        // While live, the service redraws and the ticker has nothing to add.
        if (live(scene) != null) return "live"
        val usage = scene.data.dataUsage ?: return "none|$transport"
        val today = usage.on(scene.now.toLocalDate())
        return "${scene.now.toLocalDate()}|${scene.now.hour}|${DeviceKit.bytes(today.sumOf { it.bytes })}|$transport"
    }

    private fun live(s: SceneInputs): SpeedState? = if (s.wantsLive) s.data.speed else null

    override fun LightKit.draw() {
        val speeds = live(s)
        val usage = s.data.dataUsage
        when {
            speeds != null -> speed(speeds)
            usage != null -> today(usage)
            else -> notice("Network", "This phone does not count its data", "Nothing to show")
        }
    }

    private fun LightKit.speed(speeds: SpeedState) {
        val room = picture()
        val now = speeds.now
        if (room.height() > 40f) waves(speeds.history, room)
        label("Network", s.data.network.transport.label)
        if (now == null) return foot("Measuring")
        val (down, unit) = rate(now.down)
        val (up, upUnit) = rate(now.up)
        value(down, unit, if (upUnit == unit) "$up up" else "$up $upUnit up")
    }

    /** Down above the line and up below it, on one scale, newest at the right edge. */
    private fun LightKit.waves(history: List<Speed>, room: RectF) {
        val full = max(CALM, history.maxOfOrNull { max(it.down, it.up) }?.toFloat() ?: 0f)
        // A square root keeps a slow upload visible beside a fast download.
        fun height(bits: Long) = (bits / full).pow(0.5f)
        val rise = room.height() * 0.56f
        val base = room.top + rise + 2f
        fun side(up: Boolean, reach: Float, width: Float, strength: Float) {
            val missing = SpeedMeter.WINDOW - history.size
            val points = (-1..SpeedMeter.WINDOW).map { i ->
                // The window slides in from the right; before the first reading the line lies flat.
                val at = (i.coerceIn(0, SpeedMeter.WINDOW - 1) - missing)
                val bits = if (at < 0) 0L else history[at].let { if (up) it.up else it.down }
                PointF(w * i / (SpeedMeter.WINDOW - 1), base + (if (up) 1 else -1) * reach * height(bits))
            }
            val top = base + (if (up) reach else -reach)
            fill(under(points, base), ramp(0f, base, 0f, top, from = 0.04f, to = 0.7f * strength, color = tone.glow))
            stroke(curve(points), width, withAlpha(tone.core, strength))
        }
        side(up = false, reach = rise, width = LightKit.LINE_WIDTH, strength = 1f)
        side(up = true, reach = room.height() - rise - 2f, width = 2.4f, strength = 0.55f)
    }

    private fun LightKit.today(usage: UsageHistory) {
        val day = s.now.toLocalDate()
        val hours = usage.on(day)
        val room = picture()
        if (room.height() > 40f) {
            val most = hours.maxOfOrNull { it.bytes }?.toFloat() ?: 1f
            val byHour = hours.associate { it.start.hour to it.bytes / most }
            bars((0..23).map { byHour[it] ?: 0f }, room.left, room.bottom, room.width(), room.height()) { hour ->
                if (hour == s.now.hour) LightKit.Bar.NOW else LightKit.Bar.LIT
            }
        }
        label("Network", s.data.network.transport.label)
        val (number, unit) = DeviceKit.bytesParts(hours.sumOf { it.bytes })
        value(number, unit, if (usage.covers(day, s.now.zone)) "today" else "since ${time(began(usage, s.now).toLocalTime())}")
    }

    private fun began(usage: UsageHistory, now: ZonedDateTime) = usage.since.atZone(now.zone)

    /** Number and unit, in the units speeds are sold in. */
    private fun rate(bits: Long): Pair<String, String> = when {
        bits >= 1_000_000_000 -> "%.1f".format(bits / 1e9) to "Gb/s"
        bits >= 10_000_000 -> "%.0f".format(bits / 1e6) to "Mb/s"
        bits >= 1_000_000 -> "%.1f".format(bits / 1e6) to "Mb/s"
        else -> "%.0f".format(bits / 1e3) to "kb/s"
    }
}

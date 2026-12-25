package com.malickabdullah.tessera.designs.device

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import java.time.Duration
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The restart arrow, with how long ago that was inside it. */
object UptimeLight : LightDesign() {
    override val id = "device.uptime_light"
    override val category = Category.DEVICE
    override val name = "Uptime"
    override val blurb = "How long since this phone last restarted, and when that was."
    override val sizes = listOf(SizeClass.SMALL)

    /** The arrow's circle opens at the top: it starts right of it and ends, with its head, left of it. */
    private const val START = -60f
    private const val SWEEP = 300f

    override fun liveKey(scene: SceneInputs) = "${scene.data.uptimeMs / 60_000 / if (scene.data.uptimeMs < 3_600_000) 1 else 60}"

    override fun LightKit.draw() {
        val up = Duration.ofMillis(s.data.uptimeMs)
        val (number, unit) = when {
            up.toDays() > 0 -> up.toDays() to "day"
            up.toHours() > 0 -> up.toHours() to "hour"
            else -> up.toMinutes() to "minute"
        }
        val restarted = s.now.minus(up)
        label("Since restart")
        foot(
            if (restarted.toLocalDate() == s.now.toLocalDate()) listOf("Restarted today", "Today")
            else restarted.format(DateTimeFormatter.ofPattern("d MMM")).let { listOf("Restarted $it", it) },
        )

        val room = picture(LightKit.SMALL)
        val radius = min(min(room.width() / 2f, room.height() / 2f), 96f) - 9f
        if (radius < 24f) return
        val x = room.centerX()
        val y = room.centerY() + 3f
        val scale = radius / 80f
        val end = Math.toRadians((START + SWEEP).toDouble())
        val tipX = x + radius * cos(end).toFloat()
        val tipY = y + radius * sin(end).toFloat()
        glow(tipX, tipY, 90f * scale, 0.8f)
        stroke(
            Path().apply { addArc(RectF(x - radius, y - radius, x + radius, y + radius), START, SWEEP) },
            10f * scale, ramp(x + radius, y, tipX, tipY, from = 0.25f),
        )
        // The arrowhead points on along the circle.
        val along = end + Math.PI / 2
        fun point(forward: Float, out: Float) = Pair(
            tipX + forward * cos(along).toFloat() + out * cos(end).toFloat(),
            tipY + forward * sin(along).toFloat() + out * sin(end).toFloat(),
        )
        val (ax, ay) = point(22f * scale, 0f)
        val (bx, by) = point(-4f * scale, 17f * scale)
        val (cx, cy) = point(-4f * scale, -17f * scale)
        val arrow = Path().apply { moveTo(ax, ay); lineTo(bx, by); lineTo(cx, cy); close() }
        c.drawPath(arrow, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone.head })

        val inner = radius * 1.4f
        val units = if (number == 1L) unit else "${unit}s"
        // The unit goes under the number only where the two have room to stand apart.
        if (30f * scale >= capHeight(type(18f)) + 4f) {
            text("$number", x, y + 8f * scale, 62f * scale, inner, align = Paint.Align.CENTER)
            text(units, x, y + 38f * scale, 18f, inner, soft, align = Paint.Align.CENTER)
        } else {
            text("$number $units", x, y + capHeight(type(18f)) / 2f, 18f, inner, align = Paint.Align.CENTER)
        }
    }
}

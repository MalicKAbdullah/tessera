package com.malickabdullah.tessera.designs.network

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PointF
import android.os.Build
import android.graphics.RectF
import com.malickabdullah.tessera.data.MonthData
import com.malickabdullah.tessera.designs.device.DeviceKit
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.max

/** Mobile data over the plan month, against the user's own limit if they set one. */
object DataMonth : LightDesign() {
    override val id = "network.month_light"
    override val category = Category.NETWORK
    override val name = "Data this month"
    override val blurb = "Mobile data since your plan renewed, and where this pace ends."
    override val sizes = listOf(SizeClass.WIDE)
    private val startToggle = Toggle.Choice("start", "Plan renews on day", (1..28).map { "$it" to "$it" }, "1")
    private val limitToggle = Toggle.Choice(
        "limit", "Plan limit",
        listOf("none" to "None") + listOf(1, 2, 3, 5, 8, 10, 15, 20, 25, 30, 40, 50, 75, 100, 150, 200).map { "$it" to "$it GB" },
        "none",
    )
    override val options = listOf(startToggle, limitToggle)
    override val access = Access.USAGE

    private fun month(s: SceneInputs) = s.data.monthData(s.choice(startToggle.key).toInt())

    override fun liveKey(scene: SceneInputs) = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) null else "${scene.now.toLocalDate()}|${month(scene)?.let { DeviceKit.bytes(it.bytes) }}"

    override fun LightKit.draw() {
        // Before Android 10 the system counts mobile data only per SIM, which takes a phone permission to name.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return notice("Data this month", "Needs Android 10", "Nothing to show")
        val month = month(s) ?: return notice("Data this month", "Usage access is off", "Tap to allow it")
        val left = ChronoUnit.DAYS.between(s.now.toLocalDate(), month.end).toInt()
        label("Mobile data", if (left == 1) "1 day left" else "$left days left")
        val limit = s.choice(limitToggle.key).toIntOrNull()?.let { it * 1_000_000_000L }
        val length = ChronoUnit.DAYS.between(month.start, month.end).toInt()
        // Elapsed days include the part of today that has passed.
        val elapsed = month.days.size - 1 + s.now.toLocalTime().toSecondOfDay() / LocalTime.MAX.toSecondOfDay().toFloat()
        val projected = (month.bytes / max(elapsed, 1f) * length).toLong()
        val room = picture()
        if (room.height() > 40f) chart(month, length, limit, projected, room)
        val (number, unit) = DeviceKit.bytesParts(month.bytes)
        val note = when {
            limit == null -> "since ${month.start.format(DateTimeFormatter.ofPattern("d MMM"))}"
            month.bytes > limit -> "Over the limit"
            projected > limit -> "Over at this pace"
            else -> "On track"
        }
        value(number, "$unit used", note)
    }

    private fun LightKit.chart(month: MonthData, length: Int, limit: Long?, projected: Long, room: RectF) {
        val bottom = room.bottom + 10f
        val most = max(limit ?: 0L, max(projected, month.bytes)).coerceAtLeast(1L)
        val notes = room.height() > 80f && limit != null
        val top = if (notes) room.top + capHeight(type(17f)) + 14f else room.top + 6f
        fun x(day: Int) = room.left + day / length.toFloat() * room.width()
        fun y(bytes: Long) = bottom - bytes / most.toFloat() * (bottom - top)
        var total = 0L
        val points = listOf(PointF(x(0), y(0))) + month.days.mapIndexed { i, used ->
            total += used
            PointF(x(i + 1), y(total))
        }
        if (limit != null) {
            if (notes) text("${limit / 1_000_000_000} GB limit", room.left, y(limit) - 10f, 17f, room.width() / 2f, soft)
            line(room.left, y(limit), room.right, y(limit), 1.6f, palette.mute)
        }
        val end = points.last()
        aroundText {
            fill(under(points, bottom), ramp(0f, bottom, 0f, top, from = 0f, to = 0.4f, color = tone.glow))
            stroke(curve(points), LightKit.LINE_WIDTH, ramp(room.left, 0f, end.x, 0f, from = 0.2f))
        }
        if (month.days.size < length) {
            val dashes = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.mute
                style = Paint.Style.STROKE
                strokeWidth = 3f
                strokeCap = Paint.Cap.ROUND
                pathEffect = DashPathEffect(floatArrayOf(2f, 9f), 0f)
            }
            c.drawLine(end.x, end.y, x(length), y(projected), dashes)
        }
        head(end.x, end.y)
    }
}

package com.malickabdullah.tessera.designs.usage

import android.graphics.Paint
import com.malickabdullah.tessera.data.ScreenUse
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.clipped
import com.malickabdullah.tessera.designs.light.art
import com.malickabdullah.tessera.designs.usage.UsageKit.screenUse
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.withAlpha
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Time on screen today: a 24-hour dial on a small tile, the day's bars and top apps on a wide one. */
object ScreenTime : LightDesign() {
    override val id = "usage.screen_light"
    override val category = Category.USAGE
    override val name = "Screen time"
    override val blurb = "Time on screen today, hour by hour, against your own goal if you set one."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    private val goalToggle = Toggle.Choice("goal", "Daily goal", listOf("none" to "None") + (1..8).map { "$it" to "$it h" }, "none")
    override val options = listOf(goalToggle)
    override val access = Access.USAGE

    /** Units the total and three apps need side by side. */
    private const val BARS_WIDTH = 450f

    override fun liveKey(scene: SceneInputs) = UsageKit.key(scene)

    override fun LightKit.draw() = screenUse("Screen time") { use -> if (wide && w >= BARS_WIDTH) dayBars(use) else dial(use) }

    private fun hours(use: ScreenUse) = use.today.quarters.chunked(4).map { it.sum() / 3600f }

    private fun LightKit.dial(use: ScreenUse) {
        val goal = s.choice(goalToggle.key).toIntOrNull()
        val minutes = use.today.minutes
        label("Screen time")
        value(UsageKit.duration(minutes), null, goal?.let { "of $it h" } ?: "today")
        art(picture(), 140f, 248f) {
            ring(0f, 0f, 62f, if (goal == null) 0f else min(1f, minutes / (goal * 60f)))
            val most = hours(use)
            for (hour in 0 until 24) {
                val angle = hour / 24f * LightKit.TAU - LightKit.TAU / 4
                val share = most[hour]
                val length = 3f + share * 22f
                val color = if (share > 0f) withAlpha(tone.core, 0.45f + 0.55f * min(1f, share)) else palette.mute
                line(48 * cos(angle), 48 * sin(angle), (48 - length) * cos(angle), (48 - length) * sin(angle), 3.4f, color)
            }
        }
    }

    private fun LightKit.dayBars(use: ScreenUse) {
        val minute = UsageKit.minuteOfDay(s)
        // Yesterday up to the same time, so a morning is compared with a morning.
        val before = use.on(use.today.date.minusDays(1))?.minutesBy(minute)
        val change = before?.let { use.today.minutes - it }
        label(
            "Screen time",
            change?.let {
                if (it == 0) aside("Screen time", "Same as yesterday") else {
                    val by = "${UsageKit.duration(abs(it))} ${if (it < 0) "less" else "more"}"
                    aside("Screen time", "$by than yesterday", by)
                }
            },
        )
        val head = picture(0f)
        val total = UsageKit.duration(use.today.minutes)
        val size = min(62f, head.height() * 0.4f)
        if (size < 20f) return value(total)
        val totalAt = head.top + capHeight(type(size)) + 12f
        val apps = use.apps.take(3)
        val column = 108f
        val appsLeft = right - apps.size * column
        text(total, LightKit.MARGIN, totalAt, size, if (apps.isEmpty()) head.width() else appsLeft - LightKit.MARGIN - 16f)
        apps.forEachIndexed { i, app ->
            val x = right - (apps.size - 1 - i) * column
            val timeAt = totalAt
            val nameAt = timeAt - capHeight(type(19f)) - 12f
            text(clipped(app.name, 18f, column - 14f, TextRole.SMALL), x, nameAt, 18f, column - 14f, soft, align = Paint.Align.RIGHT)
            text(UsageKit.duration(app.minutes), x, timeAt, LightKit.SMALL, column - 14f, align = Paint.Align.RIGHT)
        }
        val axisAt = baseline
        val barsBase = axisAt - capHeight(type(18f)) - 14f
        val top = totalAt + 20f
        val values = hours(use)
        if (barsBase - top > 14f) {
            bars(values.map { min(1f, it) }, LightKit.MARGIN, barsBase, right - LightKit.MARGIN, barsBase - top) { hour ->
                when {
                    hour > s.now.hour -> LightKit.Bar.UNLIT
                    hour == s.now.hour -> LightKit.Bar.NOW
                    else -> LightKit.Bar.LIT
                }
            }
        }
        for (hour in listOf(0, 6, 12, 18)) {
            val x = LightKit.MARGIN + hour / 24f * (right - LightKit.MARGIN) + 4f
            text("%02d".format(hour), x, axisAt, 18f, (right - LightKit.MARGIN) / 5f, soft)
        }
    }
}

package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.dateText
import com.malickabdullah.tessera.designs.light.duration
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.Duration
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The next alarm, on a half dial that is one day long and fills as the alarm nears. */
object ClockAlarm : LightDesign() {
    override val id = "clock.alarm"
    override val category = Category.CLOCK
    override val name = "Alarm"
    override val blurb = "Your next alarm and how long is left until it rings."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(hourFormatToggle)
    override val signals = setOf(Signal.ALARM)
    override val cadence = Cadence.MINUTE

    private const val DAY_MINUTES = 24 * 60f

    private fun minutesLeft(s: SceneInputs): Long? =
        s.data.nextAlarm?.let { (Duration.between(s.now.toInstant(), it.at).seconds + 59) / 60 }?.takeIf { it >= 0 }

    override fun liveKey(scene: SceneInputs) = "${scene.data.nextAlarm?.at}|${minutesLeft(scene)}|${scene.use24h}"

    override fun LightKit.draw() {
        val left = minutesLeft(s) ?: return notice(name, "No alarm set", "Set one in Clock")
        val at = checkNotNull(s.data.nextAlarm).at.atZone(s.now.zone)
        label(name)
        value(time(at.toLocalTime()), note = dateText(at, "EEE"))
        val room = picture()
        val r = min(108f, min(room.width() / 2f - 16f, room.height() - 14f))
        if (r < 30f) return
        val x = midX
        val y = (room.centerY() + r / 2f).coerceAtMost(room.bottom - 8f)
        val oval = RectF(x - r, y - r, x + r, y + r)
        stroke(Path().apply { addArc(oval, 180f, 180f) }, color = palette.line)
        repeat(13) {
            val a = LightKit.TAU / 2 + it / 12f * LightKit.TAU / 2
            line(x + (r - 13f) * cos(a), y + (r - 13f) * sin(a), x + (r - 9f) * cos(a), y + (r - 9f) * sin(a), 2f, palette.mute)
        }
        val q = (1f - left / DAY_MINUTES).coerceIn(0f, 1f)
        if (q > 0f) {
            stroke(Path().apply { addArc(oval, 180f, 180f * q) }, LightKit.LINE_WIDTH, ramp(x - r, y, x, y, from = 0.15f))
        }
        val end = LightKit.TAU / 2 * (1f + q)
        head(x + r * cos(end), y + r * sin(end))
        // The end of the dial is the alarm itself.
        dot(x + r, y, 7f, ink)
        val inside = r * 1.5f
        if (r >= 70f) {
            text(duration(left), x, y - 26f, 40f, inside, align = Paint.Align.CENTER)
            text("to go", x, y, 18f, inside, soft, TextRole.SMALL, Paint.Align.CENTER)
        }
    }
}

package com.malickabdullah.tessera.designs.clock

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.text.format.DateFormat
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.mix
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min

/**
 * The time, lit from behind. The digits are part of the bitmap, because a
 * launcher shows a TextClock in the system font whatever font the user
 * picked; [Cadence.MINUTE] has them redrawn as each minute turns.
 */
object ClockLight : LightDesign() {
    override val id = "clock.light"
    override val category = Category.CLOCK
    override val name = "Clock"
    override val blurb = "The time lit from behind; the wide size adds the date and your next alarm."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val options = listOf(hourFormatToggle)
    override val cadence = Cadence.MINUTE
    override val access = Access.EXACT_ALARM

    override fun liveKey(scene: SceneInputs) =
        "${scene.now.toLocalDate()}|${scene.now.hour}:${scene.now.minute}|${scene.data.nextAlarm?.at}|${scene.use24h}|${scene.data.exactAlarms}"

    override fun LightKit.draw() {
        // A late redraw would leave a wrong time on the home screen.
        if (!s.data.exactAlarms) return notice("Clock", "Not allowed to keep time", "Tap to allow alarms")
        if (wide) oneLine() else stacked()
    }

    private fun LightKit.oneLine() {
        val room = picture(LightKit.SMALL, label = false)
        val hasFoot = room.height() >= 90f
        if (!hasFoot) room.bottom = h - room.top
        val time = "${hour(s)}:${minute(s)}"
        val size = min(sizeForCaps(type(196f), room.height()), fit(time, type(196f), room.width()))
        val x = midX - w * 0.12f
        glow(x, room.centerY(), min(270f, room.height() * 1.4f), 0.85f, 1.3f, 0.85f)
        text(time, midX, room.centerY() + capHeight(size) / 2f, size / s.k, room.width(), align = Paint.Align.CENTER, shader = backlight(x, room.centerY(), w * 0.6f, 0.35f))
        if (hasFoot) foot(dates(s), s.data.nextAlarm?.let { alarm(it.at.atZone(s.now.zone)) })
    }

    private fun LightKit.stacked() {
        // The user's text size moves the digits toward the margins, which they never pass.
        val room = min((h - 2 * 45f) * s.k, h - 2 * LightKit.MARGIN)
        val gap = room * 0.095f
        val caps = (room - gap) / 2f
        val width = right - LightKit.MARGIN
        val widest = listOf(hour(s), minute(s))
        val size = widest.minOf { fit(it, sizeForCaps(type(130f), caps), width) }
        val cap = capHeight(size)
        val lit = midX to h * 0.375f
        glow(lit.first, lit.second, min(190f, h * 0.63f), 0.85f)
        val shader = backlight(lit.first, lit.second, 210f, 0f)
        val top = h / 2f - gap / 2f
        text(widest[0], midX, top, size / s.k, width, align = Paint.Align.CENTER, shader = shader)
        text(widest[1], midX, top + gap + cap, size / s.k, width, align = Paint.Align.CENTER, shader = shader)
    }

    /** The digits' own light: brightest in front of the glow, falling to the theme's ink. */
    private fun LightKit.backlight(x: Float, y: Float, r: Float, hold: Float): Shader {
        val near = if (palette.dark) Color.WHITE else mix(tone.core, Color.BLACK, 0.35f)
        val far = if (palette.dark) mix(tone.glow, if (hold > 0f) 0xFF9DA1AD.toInt() else Color.WHITE, if (hold > 0f) 0.55f else 0.42f) else ink
        if (hold == 0f) return RadialGradient(x, y, r, near, far, Shader.TileMode.CLAMP)
        val middle = if (palette.dark) tone.core else mix(tone.core, Color.BLACK, 0.6f)
        return RadialGradient(x, y, r, intArrayOf(near, middle, far), floatArrayOf(0f, hold, 1f), Shader.TileMode.CLAMP)
    }

    private fun LightKit.sizeForCaps(size: Float, height: Float) = min(size, size * height / capHeight(size))

    /** As on Android's own clocks, a 12-hour time carries no AM or PM. */
    private fun hour(s: Scene) = s.now.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH" else "h"))

    private fun minute(s: Scene) = s.now.format(DateTimeFormatter.ofPattern("mm"))

    /** The date from longest to shortest, in the order the user's language puts it. */
    private fun dates(s: Scene) = listOf("EEEEdMMMM", "EEEdMMMM", "EEEdMMM", "dMMM").map { skeleton ->
        s.now.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)))
    }

    private fun LightKit.alarm(at: java.time.ZonedDateTime): String {
        val time = time(at.toLocalTime())
        val soon = Duration.between(s.now, at) < Duration.ofDays(1)
        return if (soon) "Alarm $time" else "Alarm ${at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} $time"
    }
}

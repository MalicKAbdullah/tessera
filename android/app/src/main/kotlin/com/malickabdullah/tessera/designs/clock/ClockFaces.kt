package com.malickabdullah.tessera.designs.clock

import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.SweepGradient
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** A dial that needs no name, redrawn as each minute turns. */
abstract class ClockFace : LightDesign() {
    final override val category = Category.CLOCK
    final override val sizes = listOf(SizeClass.SMALL)
    final override val cadence = Cadence.MINUTE
    final override val access = Access.EXACT_ALARM
    final override val wordless = true

    override fun liveKey(scene: SceneInputs) = "${scene.now.hour}:${scene.now.minute}|${scene.data.exactAlarms}"

    final override fun LightKit.draw() {
        // A late redraw would leave a wrong time on the home screen.
        if (!s.data.exactAlarms) return notice(name, "Not allowed to keep time", "Tap to allow alarms")
        val hour = (s.now.hour % 12 + s.now.minute / 60f) / 12f
        dial(midX, h / 2f, min(w, h) / 300f, hour * LightKit.TAU - LightKit.TAU / 4, s.now.minute / 60f * LightKit.TAU - LightKit.TAU / 4)
    }

    /** Draws the face about (x, y), [u] units to one of the artwork's; [hour] and [minute] are hand angles in radians. */
    protected abstract fun LightKit.dial(x: Float, y: Float, u: Float, hour: Float, minute: Float)
}

/** The hour is where the light breaks round a dark disc. */
object ClockEclipse : ClockFace() {
    override val id = "clock.eclipse"
    override val name = "Eclipse"
    override val blurb = "A dark disc with the light breaking out where the hour is; one hand for the minutes."

    override val options = listOf(Toggle.Switch("digits", "Time in digits", true), hourFormatToggle)

    override fun liveKey(scene: SceneInputs) = "${super.liveKey(scene)}|${scene.flag("digits")}|${scene.use24h}"

    override fun LightKit.dial(x: Float, y: Float, u: Float, hour: Float, minute: Float) {
        val r = 86f * u
        glow(x, y, 150f * u, 0.3f)
        glow(x + r * 0.96f * cos(hour), y + r * 0.96f * sin(hour), 118f * u)
        dot(x, y, r, palette.body)
        clip(Path().apply { addCircle(x, y, r, Path.Direction.CW) }) { glow(x + r * 1.04f * cos(hour), y + r * 1.04f * sin(hour), 52f * u, 0.7f) }
        val clear = withAlpha(tone.core, 0f)
        val rim = SweepGradient(
            x, y,
            intArrayOf(clear, clear, withAlpha(tone.core, 0.35f), tone.core, withAlpha(tone.core, 0.35f), clear, clear),
            floatArrayOf(0f, 0.3f, 0.42f, 0.5f, 0.58f, 0.7f, 1f),
        )
        // The gradient's middle stop is its brightest, so it starts half a turn behind the hour.
        rim.setLocalMatrix(Matrix().apply { setRotate(Math.toDegrees(hour.toDouble()).toFloat() - 180f, x, y) })
        stroke(Path().apply { addCircle(x, y, r, Path.Direction.CW) }, 3f * u, rim, Paint.Cap.BUTT)
        repeat(12) {
            val a = it / 12f * LightKit.TAU
            val quarter = it % 3 == 0
            dot(x + 118f * u * cos(a), y + 118f * u * sin(a), (if (quarter) 3f else 1.6f) * u, if (quarter) soft else palette.mute)
        }
        val digits = s.flag("digits")
        // The minute hand keeps clear of the digits.
        val from = (if (digits) 60f else 40f) * u
        val to = (if (digits) 78f else 70f) * u
        line(x + from * cos(minute), y + from * sin(minute), x + to * cos(minute), y + to * sin(minute), 4f * u, ink)
        if (digits) {
            val time = s.now.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm" else "h:mm"))
            val width = 102f * u
            val size = fit(time, type(42f), width)
            text(time, x, y + capHeight(size) / 2f, size / s.k, width, align = Paint.Align.CENTER)
        }
    }
}

/** Hands on a ring of minutes; the light is the tip of the minute hand. */
object ClockHands : ClockFace() {
    override val id = "clock.hands"
    override val name = "Hands"
    override val blurb = "An analog face with the light at the minute."

    override fun LightKit.dial(x: Float, y: Float, u: Float, hour: Float, minute: Float) {
        repeat(60) {
            val a = it / 60f * LightKit.TAU
            val five = it % 5 == 0
            val from = (if (five) 108f else 113f) * u
            line(
                x + from * cos(a), y + from * sin(a), x + 118f * u * cos(a), y + 118f * u * sin(a),
                (if (five) 3f else 1.4f) * u, if (five) soft else palette.mute,
            )
        }
        line(x, y, x + 56f * u * cos(hour), y + 56f * u * sin(hour), 8f * u, ink)
        line(x, y, x + 100f * u * cos(minute), y + 100f * u * sin(minute), 4f * u, ink)
        head(x + 100f * u * cos(minute), y + 100f * u * sin(minute), 6f * u, 70f * u)
        dot(x, y, 7f * u, ink)
    }
}

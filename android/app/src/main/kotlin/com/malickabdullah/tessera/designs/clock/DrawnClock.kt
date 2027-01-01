package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import com.malickabdullah.tessera.designs.Kit
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.WidgetDesign
import java.time.format.DateTimeFormatter

/** A Classic design that shows the time, redrawn as each minute turns. */
abstract class DrawnClock : WidgetDesign {
    final override val cadence = Cadence.MINUTE
    final override val access = Access.EXACT_ALARM

    override fun liveKey(scene: SceneInputs) =
        "${scene.dayKey}|${scene.now.hour}:${scene.now.minute}|${scene.use24h}|${scene.data.exactAlarms}${alarmKey(scene)}"

    private val offersAlarm get() = Extra.nextAlarmOff in toggles

    /** What the [alarmLine] shows, for a live key. */
    protected fun alarmKey(scene: SceneInputs) =
        if (offersAlarm && scene.flag(Extra.nextAlarmOff.key)) "|${scene.data.nextAlarm?.at}|${scene.use24h}" else ""

    /** The height to keep free for the [alarmLine], or zero where it is off or the box is too low for it. */
    protected fun alarmHeight(s: Scene) =
        if (offersAlarm && s.flag(Extra.nextAlarmOff.key) && s.box.height() >= ALARM_FROM) (ALARM_GAP + ALARM_LINE) * s.k else 0f

    /**
     * A bell and when the next alarm rings, at the foot of the [alarmHeight]
     * that ends at [bottom], at most [width] wide, from [x] or about it.
     */
    protected fun alarmLine(s: Scene, x: Float, bottom: Float, width: Float, centred: Boolean = false) {
        val cy = bottom - ALARM_LINE / 2f * s.k
        val next = s.data.nextAlarm
        val text = next?.at?.atZone(s.now.zone)?.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm EEE" else "h:mm a EEE"))
            ?: "No alarm set"
        val size = 10.5f * s.k
        val bell = size * 1.35f
        val wanted = s.paint(size, s.ink(if (next == null) 0.45f else 0.8f), font = "mono", weight = 500, tracking = 0f)
        wanted.textSize = minOf(size, size * (width - bell) / wanted.measureText(text))
        val left = if (centred) x - (bell + wanted.measureText(text)) / 2f else x
        Kit.bell(s.canvas, left + size * 0.45f, cy, size * 0.85f, s.fill(s.accent))
        s.textMid(text, left + bell, cy, wanted)
    }

    final override fun draw(s: Scene) {
        // A late redraw would leave a wrong time on the home screen.
        if (s.data.exactAlarms) clock(s) else notice(s)
    }

    protected abstract fun clock(s: Scene)

    private fun notice(s: Scene) {
        s.needsEditor = true
        val b = s.box
        fun line(text: String, max: Float, color: Int): Paint {
            val width = s.paint(100f, tracking = 0f).measureText(text) / 100f
            return s.paint(minOf(max * s.k, b.height() * 0.4f, b.width() / width), color, align = Paint.Align.CENTER, tracking = 0f)
        }
        val message = "Not allowed to keep time"
        val action = "Tap to allow alarms"
        val apart = minOf(12f * s.k, b.height() * 0.22f)
        s.textMid(message, b.centerX(), b.centerY() - apart, line(message, 15f, s.text))
        s.textMid(action, b.centerX(), b.centerY() + apart, line(action, 12f, s.accent))
    }

    protected companion object {
        private const val ALARM_FROM = 100f

        /** The alarm's own line, and the clear space that sets it off from the time above it. */
        const val ALARM_LINE = 14f
        private const val ALARM_GAP = 7f
    }
}

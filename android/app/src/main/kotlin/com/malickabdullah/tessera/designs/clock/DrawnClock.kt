package com.malickabdullah.tessera.designs.clock

import android.graphics.Paint
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Cadence
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.WidgetDesign

/** A Classic design that shows the time, redrawn as each minute turns. */
abstract class DrawnClock : WidgetDesign {
    final override val cadence = Cadence.MINUTE
    final override val access = Access.EXACT_ALARM

    override fun liveKey(scene: SceneInputs) =
        "${scene.dayKey}|${scene.now.hour}:${scene.now.minute}|${scene.use24h}|${scene.data.exactAlarms}"

    final override fun draw(s: Scene) {
        // A late redraw would leave a wrong time on the home screen.
        if (s.data.exactAlarms) clock(s) else notice(s)
    }

    protected abstract fun clock(s: Scene)

    private fun notice(s: Scene) {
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
}

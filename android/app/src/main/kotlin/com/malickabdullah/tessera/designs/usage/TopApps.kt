package com.malickabdullah.tessera.designs.usage

import android.graphics.Paint
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.clipped
import com.malickabdullah.tessera.designs.usage.UsageKit.screenUse
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.withAlpha
import kotlin.math.max

/** The apps that have had the most of today, each with its share of the longest. */
object TopApps : LightDesign() {
    override val id = "usage.apps_light"
    override val category = Category.USAGE
    override val name = "Top apps"
    override val blurb = "Where today went, app by app."
    override val sizes = listOf(SizeClass.SMALL)
    override val access = Access.USAGE

    override fun liveKey(scene: SceneInputs) = scene.data.screenUse?.apps?.toString() ?: "none"

    override fun LightKit.draw() = screenUse("Top apps") { use ->
        if (use.apps.isEmpty()) return@screenUse notice("Top apps", "Nothing used yet today", "Apps appear as you use them")
        label("Top apps", "Today")
        val room = picture(0f)
        val text = capHeight(type(LightKit.SMALL))
        // A row is the name, a gap and its line; only rows with room for that are shown.
        val least = text + 24f
        val rows = ((room.height() + 6f) / least).toInt().coerceIn(1, use.apps.size)
        val pitch = max(least, minOf(52f, (room.height() + 6f) / rows))
        val longest = use.apps.first().minutes.toFloat()
        use.apps.take(rows).forEachIndexed { i, app ->
            val at = room.top + text + 6f + i * pitch
            val time = UsageKit.duration(app.minutes)
            val timeWidth = text(time, right, at, LightKit.SMALL, room.width() * 0.4f, align = Paint.Align.RIGHT)
            val space = room.width() - timeWidth - 14f
            text(clipped(app.name, LightKit.SMALL, space, TextRole.SMALL), LightKit.MARGIN, at, LightKit.SMALL, space, if (i == 0) ink else soft)
            val y = at + 17f
            if (y > h - 12f) return@forEachIndexed
            val end = LightKit.MARGIN + room.width() * app.minutes / longest
            line(LightKit.MARGIN, y, right, y)
            line(LightKit.MARGIN, y, end, y, LightKit.LINE_WIDTH, withAlpha(tone.core, 1f - i * 0.18f))
            if (i == 0) glow(end, y, 60f, 0.8f)
        }
    }
}

package com.malickabdullah.tessera.designs.usage

import android.os.Build
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.usage.UsageKit.screenUse
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.withAlpha
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A lamp for every time the phone was unlocked today. */
object Unlocks : LightDesign() {
    override val id = "usage.unlocks_light"
    override val category = Category.USAGE
    override val name = "Unlocks"
    override val blurb = "Every unlock today, and how that compares with yesterday."
    override val sizes = listOf(SizeClass.SMALL)
    override val access = Access.USAGE

    private const val COLUMNS = 12

    override fun liveKey(scene: SceneInputs) = UsageKit.key(scene)

    override fun LightKit.draw() {
        // The system logs unlocks from Android 9.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return notice("Unlocks", "Needs Android 9", "Nothing to show")
        screenUse("Unlocks") { use ->
            val count = use.today.unlocks.size
            val yesterday = use.on(use.today.date.minusDays(1))?.unlocks?.size
            label("Unlocks")
            val before = yesterday?.let { "$it yesterday" }
            value("$count", "today", before, brief = yesterday?.let { "was $it" })
            val room = picture()
            if (room.height() < 30f) return@screenUse
            // Room for four dozen; a busier day packs them closer.
            var columns = COLUMNS
            while (ceil(max(count, 48) / columns.toFloat()) * (room.width() / columns) > room.height() + 8f && columns < 40) columns += 2
            val pitch = room.width() / columns
            val rows = ceil(max(count, 48) / columns.toFloat()).toInt()
            val down = min(36f, room.height() / rows)
            val radius = min(5.6f, min(pitch, down) * 0.32f)
            val top = room.centerY() - rows * down / 2f
            for (i in 0 until rows * columns) {
                val x = room.left + (i % columns + 0.5f) * pitch
                val y = top + (i / columns + 0.5f) * down
                when {
                    i == count - 1 -> head(x, y, radius * 1.35f, 70f)
                    i < count -> dot(x, y, radius, withAlpha(tone.core, 0.35f + 0.5f * i / count))
                    else -> dot(x, y, radius * 0.36f, palette.mute)
                }
            }
        }
    }
}

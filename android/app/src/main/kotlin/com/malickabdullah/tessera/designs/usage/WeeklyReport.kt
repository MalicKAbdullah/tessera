package com.malickabdullah.tessera.designs.usage

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.rounded
import com.malickabdullah.tessera.designs.usage.UsageKit.screenUse
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.withAlpha
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Screen time for each day of this week, with today lit and the week's average across it. */
object WeeklyReport : LightDesign() {
    override val id = "usage.week_light"
    override val category = Category.USAGE
    override val name = "Screen time week"
    override val blurb = "This week's screen time day by day, against last week."
    override val sizes = listOf(SizeClass.WIDE)
    override val access = Access.USAGE

    private const val NAME_COLUMN = 104f
    private const val DAY_COLUMN = 44f

    override fun liveKey(scene: SceneInputs) = UsageKit.key(scene)

    override fun LightKit.draw() = screenUse("Screen time") { use ->
        val today = use.today.date
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = (0L..6L).map { monday.plusDays(it) }
        val minutes = week.map { use.on(it)?.minutes }
        // Averages are of finished days only; today is still being spent.
        fun average(from: List<Int>) = if (from.isEmpty()) null else from.average().roundToInt()
        val soFar = average(week.filter { it < today }.mapNotNull { use.on(it)?.minutes })
        val last = average(week.mapNotNull { use.on(it.minusDays(7))?.minutes })
        val change = if (soFar != null && last != null) soFar - last else null
        // Against last week's average, where there is room to say so.
        val compared = change?.let {
            if (it == 0) "this week, same as last" else "this week, ${UsageKit.duration(abs(it))} ${if (it < 0) "less" else "more"} than last"
        }
        label("Screen time", aside("Screen time", *listOfNotNull(compared, "this week").toTypedArray()))
        val room = picture(0f)
        val timeAt = baseline
        val dayAt = timeAt - capHeight(type(18f)) - 12f
        val base = dayAt - capHeight(type(18f), TextRole.STRONG) - 14f
        val top = room.top + 6f
        // The line's name stands at its end, in a column the bars stay out of.
        val tall = base - top
        val bars = tall > 20f
        // The average's line is drawn only where its name has room: two lines beside seven days.
        val half = capHeight(type(18f)) + 8f
        val named = if (soFar != null && tall >= 2 * half && room.width() >= NAME_COLUMN + 7 * DAY_COLUMN) NAME_COLUMN else 0f
        val width = (room.width() - named) / 7f
        val most = minutes.maxOf { it ?: 0 }.coerceAtLeast(1)
        if (soFar != null && named > 0f) {
            val y = base - tall * min(1f, soFar / most.toFloat())
            line(room.left, y, room.right - named, y, 1.4f, palette.mute)
            val at = y.coerceIn(top + half, base - half)
            text("Average", room.right, at - 8f, 18f, NAME_COLUMN - 8f, soft, align = Paint.Align.RIGHT)
            text(UsageKit.clock(soFar), room.right, at + half, 18f, NAME_COLUMN - 8f, align = Paint.Align.RIGHT)
        }
        week.forEachIndexed { i, day ->
            val x = room.left + width * (i + 0.5f)
            val value = minutes[i]
            val now = day == today
            if (bars) {
                val half = min(21f, width * 0.3f)
                if (value != null && value > 0) {
                    val height = (tall * value / most).coerceAtLeast(4f)
                    if (now) glow(x, base - height, 90f, 0.85f)
                    val bar = rounded(RectF(x - half, base - height, x + half, base), min(10f, height / 2f))
                    fill(bar, LinearGradient(0f, base - height, 0f, base, withAlpha(tone.core, if (now) 1f else 0.62f), withAlpha(tone.core, 0.14f), Shader.TileMode.CLAMP))
                } else {
                    fill(rounded(RectF(x - half, base - 4f, x + half, base), 2f), LinearGradient(0f, 0f, 1f, 0f, palette.line, palette.line, Shader.TileMode.CLAMP))
                }
            }
            val color = if (now) ink else soft
            val role = if (now) TextRole.STRONG else TextRole.SMALL
            text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), x, dayAt, 18f, width - 6f, color, role, Paint.Align.CENTER)
            if (value != null) text(UsageKit.clock(value), x, timeAt, 18f, width - 6f, color, align = Paint.Align.CENTER)
        }
    }
}

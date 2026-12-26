package com.malickabdullah.tessera.designs.calendar

import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.joined
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import java.time.format.DateTimeFormatter

/** Today as the top sheet of a tear-off pad. */
object CalendarTearInstrument : InstrumentDesign() {
    override val id = "calendar.tear_instrument"
    override val category = Category.CALENDAR
    override val name = "Tear-off date"
    override val blurb = "Today on the top sheet of a desk pad."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.month, Extra.weekday)

    override fun liveKey(scene: SceneInputs) = "${scene.now.toLocalDate()}"

    override fun InstrumentKit.draw() {
        val edge = InstrumentKit.EDGE
        val pad = RectF(edge + 6f, edge + 10f, w - edge - 6f, h - edge - 14f)
        val month = if (s.flag(Extra.month.key)) s.now.format(DateTimeFormatter.ofPattern("MMMM")) else null
        val weekday = if (s.flag(Extra.weekday.key)) s.now.format(DateTimeFormatter.ofPattern("EEEE")) else null
        if (oneRow) return reading("${s.now.dayOfMonth}", joined(weekday, month))
        // The sheets still to be torn off.
        face(RectF(pad.left + 16f, pad.bottom - 40f, pad.right - 16f, pad.bottom + 16f))
        face(RectF(pad.left + 8f, pad.bottom - 40f, pad.right - 8f, pad.bottom + 8f))
        face(pad)
        // Without the month the band is only the binding strip.
        val header = pad.top + pad.height() * if (month != null) 0.27f else 0.13f
        c.save()
        c.clipPath(Path().apply { addRoundRect(pad, InstrumentKit.CORNER, InstrumentKit.CORNER, Path.Direction.CW) })
        flat(RectF(pad.left, pad.top, pad.right, header), accent, 0f)
        c.restore()
        for (x in listOf(pad.left + 46f, pad.right - 46f)) face(RectF(x - 9f, pad.top - 16f, x + 9f, pad.top + 20f), palette.solid)
        if (month != null) mid(month, midX, (pad.top + header) / 2f + 3f, 34f, pad.width() - 130f, onAccent, step = 100)
        val weekdayBase = pad.bottom - 24f
        val top = header + 18f
        val bottom = if (weekday != null) weekdayBase - capHeight(type(30f)) - 16f else pad.bottom - 18f
        mid("${s.now.dayOfMonth}", midX, (top + bottom) / 2f, 220f, pad.width() - 30f, step = 100, maxCap = bottom - top, role = TextRole.FIGURE)
        if (weekday != null) {
            text(weekday, midX, weekdayBase, 30f, pad.width() - 30f, soft, align = android.graphics.Paint.Align.CENTER)
        }
    }
}

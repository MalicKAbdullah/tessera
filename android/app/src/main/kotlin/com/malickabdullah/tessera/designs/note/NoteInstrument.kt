package com.malickabdullah.tessera.designs.note

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.ContentField
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import kotlin.math.max
import kotlin.math.min

/** A clipboard of tasks: what is still to do on top, ticked boxes below. */
object ClipboardInstrument : InstrumentDesign() {
    override val id = "note.clipboard_instrument"
    override val category = Category.NOTE
    override val name = "Clipboard"
    override val blurb = "Your checklist with what is left to do."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val asks = listOf(ContentField.CHECKLIST)
    override val options = listOf(Extra.leftToDo)
    override val signals = setOf(Signal.CONTENT)

    private const val ROW = 42f

    override fun liveKey(scene: SceneInputs) = "${scene.data.content.checklist}"

    override fun InstrumentKit.draw() {
        val tasks = s.data.content.checklist
        if (tasks.isEmpty()) return notice(name, "No tasks yet", "Tap to add one")
        val card = card()
        val clip = RectF(midX - 46f, card.top - 8f, midX + 46f, card.top + 18f)
        face(clip, palette.solid, 9f)
        var top = card.top + 30f
        val open = tasks.count { !it.done }
        val counted = s.flag(Extra.leftToDo.key)
        if (counted) {
            val count = if (open == 0) "All done" else "$open left"
            text(count, card.left + 22f, top + 28f, 36f, card.width() - 44f, step = 200)
            top += 40f
        }
        val ordered = tasks.sortedBy { it.done }
        // One row needs a wide tile for two tasks that can be read side by side.
        val columns = if (ordered.size > 1 && if (oneRow) w >= 560f else w >= h * 1.4f) 2 else 1
        val height = card.bottom - 10f - top
        val rows = max(1, (height / ROW).toInt())
        val places = rows * columns
        // The last place says how many more there are; a single row leaves that to the count over it.
        val whole = ordered.size <= places || oneRow && counted
        val shown = if (whole) min(ordered.size, places) else places - 1
        val used = min(rows, (min(ordered.size, places) + columns - 1) / columns)
        val step = min(ROW * 1.3f, height / used)
        val column = (card.width() - 20f) / columns
        fun x(i: Int) = card.left + 20f + column * (i / used)
        fun y(i: Int) = top + step * (i % used + 0.5f)
        ordered.take(shown).forEachIndexed { i, task ->
            val box = RectF(x(i), y(i) - 13f, x(i) + 26f, y(i) + 13f)
            if (task.done) {
                flat(box, accent, 13f)
                line(box.left + 6f, y(i) + 1f, box.left + 11f, y(i) + 6f, 3.6f, onAccent)
                line(box.left + 11f, y(i) + 6f, box.right - 5f, y(i) - 6f, 3.6f, onAccent)
            } else {
                ring(box, palette.mute)
            }
            text(task.text, box.right + 14f, y(i) + capHeight(type(29f)) / 2f, 29f, column - 54f, if (task.done) soft else ink, keep = 0.8f, role = TextRole.NAME)
        }
        if (!whole) {
            mid("+${ordered.size - shown} more", x(shown) + 40f, y(shown), 26f, column - 50f, soft, align = Paint.Align.LEFT)
        }
    }
}

/** A note on a square of coloured paper, pinned, with a corner curled. */
object StickyNoteInstrument : InstrumentDesign() {
    override val id = "note.sticky_instrument"
    override val category = Category.NOTE
    override val name = "Pinned note"
    override val blurb = "Your note on a pinned sheet of paper."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val options = listOf(Extra.author)
    override val signals = setOf(Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) = "${scene.data.content.note}|${scene.data.content.noteAuthor}"

    override fun InstrumentKit.draw() {
        val content = s.data.content
        if (content.note.isBlank()) return notice(name, "Nothing written yet", "Tap to write")
        val sheet = RectF(InstrumentKit.EDGE, InstrumentKit.EDGE, w - InstrumentKit.EDGE, h - InstrumentKit.EDGE)
        val fold = 34f
        face(sheet, accent, 10f)
        val corner = Path().apply {
            moveTo(sheet.right - fold, sheet.bottom)
            lineTo(sheet.right, sheet.bottom - fold)
            lineTo(sheet.right - fold, sheet.bottom - fold)
            close()
        }
        val cut = Path().apply {
            moveTo(sheet.right - fold, sheet.bottom + 2f)
            lineTo(sheet.right + 2f, sheet.bottom - fold)
            lineTo(sheet.right + 2f, sheet.bottom + 2f)
            close()
        }
        path(cut, palette.tileBottom)
        path(corner, SHADE)
        // One row gives the pin's height to the words.
        if (!oneRow) {
            dot(midX, sheet.top + 24f, 13f, palette.solid)
            dot(midX - 4f, sheet.top + 20f, 4f, palette.mute)
        }
        val author = content.noteAuthor.takeIf { it.isNotBlank() && s.flag(Extra.author.key) }
        // Without an author the words stop above the curled corner.
        var bottom = sheet.bottom - fold
        if (author != null) {
            text(author, sheet.left + 22f, sheet.bottom - 20f, 25f, sheet.width() - fold - 44f, onAccent, role = TextRole.NAME)
            bottom = sheet.bottom - 60f
        }
        paragraph(content.note, RectF(sheet.left + 22f, sheet.top + if (oneRow) 14f else 48f, sheet.right - 22f, bottom), 52f, onAccent, step = 100, align = Paint.Align.CENTER, role = TextRole.NAME)
    }

    private const val SHADE = 0x33000000
}

/** A sheet fresh from a typewriter with the day's quotation on it. */
object TypewriterInstrument : InstrumentDesign() {
    override val id = "note.typewriter_instrument"
    override val category = Category.NOTE
    override val name = "Typewriter"
    override val blurb = "A new quotation every day, typed on a fresh sheet."
    override val sizes = listOf(SizeClass.WIDE)
    override val asks = listOf(ContentField.QUOTES)
    override val options = listOf(Extra.author)
    override val signals = setOf(Signal.CONTENT)

    override fun liveKey(scene: SceneInputs): String {
        val today = scene.now.toLocalDate()
        return "$today|${Quotes.shown(scene.data.content, today)}"
    }

    override fun InstrumentKit.draw() {
        val quote = Quotes.shown(s.data.content, s.now.toLocalDate()) ?: return notice(name, "No quotes yet", "Tap to add one")
        val sheet = RectF(InstrumentKit.EDGE + 26f, InstrumentKit.EDGE, w - InstrumentKit.EDGE - 26f, h - 44f)
        face(sheet, palette.face, 8f)
        // The roller the sheet comes out of, with a knob at each end.
        val roller = RectF(InstrumentKit.EDGE + 8f, h - 56f, w - InstrumentKit.EDGE - 8f, h - InstrumentKit.EDGE)
        face(roller, palette.solid, 19f)
        for (x in listOf(roller.left + 4f, roller.right - 4f)) dot(x, roller.centerY(), 13f, accent)
        line(sheet.left + 20f, roller.top + 7f, sheet.right - 20f, roller.top + 7f, 2f, palette.mute)
        var bottom = sheet.bottom - 22f
        val author = quote.author.takeIf { s.flag(Extra.author.key) }
        if (author != null) {
            text(author, sheet.right - 22f, sheet.bottom - 24f, 24f, sheet.width() - 44f, soft, align = Paint.Align.RIGHT, role = TextRole.NAME)
            bottom -= 34f
        }
        paragraph(quote.text, RectF(sheet.left + 24f, sheet.top + 16f, sheet.right - 24f, bottom), 46f, role = TextRole.NAME)
    }
}

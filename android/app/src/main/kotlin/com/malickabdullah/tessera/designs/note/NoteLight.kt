package com.malickabdullah.tessera.designs.note

import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.ChecklistItem
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.entry
import com.malickabdullah.tessera.designs.light.paragraph
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import kotlin.math.min

/** The user's note, set large. */
object NoteLight : LightDesign() {
    override val id = "note.light"
    override val category = Category.NOTE
    override val name = "Note"
    override val blurb = "Your note, set large."
    override val sizes = listOf(SizeClass.SMALL)
    override val signals = setOf(Signal.CONTENT)

    override fun liveKey(scene: SceneInputs) = "${scene.data.content.note}|${scene.data.content.noteAuthor}"

    override fun LightKit.draw() {
        val content = s.data.content
        if (content.note.isBlank()) return notice(name, "Nothing written yet", "Tap to write")
        label(name)
        val author = content.noteAuthor
        glow(LightKit.MARGIN + 20f, h - 54f, 170f, 0.55f)
        val room = picture(if (author.isBlank()) 0f else LightKit.SMALL)
        room.top += 8f
        room.left -= 1f
        paragraph(content.note, room.left, room, 36f, 22f)
        if (author.isNotBlank()) foot(author)
    }
}

/** A different public-domain quotation each day. */
object QuoteLight : LightDesign() {
    override val id = "note.quote_light"
    override val category = Category.NOTE
    override val name = "Quote"
    override val blurb = "A new quotation every day, with its author."
    override val sizes = listOf(SizeClass.WIDE)

    override fun liveKey(scene: SceneInputs) = scene.now.toLocalDate().toString()

    override fun LightKit.draw() {
        val quote = Quotes.of(s.now.toLocalDate())
        glow(120f, 80f, 240f, 0.55f, 1.4f, 0.8f)
        val room = picture(LightKit.SMALL, label = false)
        val footed = room.height() > 60f
        if (!footed) room.bottom = h - room.top
        room.left -= 2f
        paragraph(quote.text, room.left, room, 58f, 24f)
        if (footed) foot(quote.author)
    }
}

/** The checklist: what is done is lit, the latest of it most. */
object TasksLight : LightDesign() {
    override val id = "note.tasks_light"
    override val category = Category.NOTE
    override val name = "Tasks"
    override val blurb = "Your checklist and how far through it you are."
    override val sizes = listOf(SizeClass.SMALL)
    override val signals = setOf(Signal.CONTENT)

    private const val MOST_STEP = 50f
    private const val LEAST_STEP = 36f

    override fun liveKey(scene: SceneInputs) = "${scene.data.content.checklist}"

    /** The items that fit [rows] lines, in the user's order; finished ones make way for open ones. */
    private fun shown(items: List<ChecklistItem>, rows: Int): List<ChecklistItem> {
        val kept = items.indices.sortedBy { items[it].done }.take(rows).toSet()
        return items.filterIndexed { i, _ -> i in kept }
    }

    override fun LightKit.draw() {
        val items = s.data.content.checklist
        if (items.isEmpty()) return notice(name, "Nothing on the list", "Tap to add")
        label(name, "${items.count { it.done }} of ${items.size}")
        val room = picture(0f)
        room.bottom += 10f
        val step = min(MOST_STEP, room.height() / min(items.size, (room.height() / LEAST_STEP).toInt().coerceAtLeast(1)))
        val rows = shown(items, (room.height() / step + 0.01f).toInt().coerceAtLeast(1))
        val lit = rows.indexOfLast { it.done }
        val x = LightKit.MARGIN + 11f
        val r = min(11f, step * 0.3f)
        rows.forEachIndexed { i, item ->
            val y = room.top + step * (i + 0.5f)
            if (item.done) {
                if (i == lit) glow(x, y, 52f, 0.7f)
                dot(x, y, r, tone.head)
                val tick = Path().apply {
                    moveTo(x - r * 0.45f, y + r * 0.05f)
                    lineTo(x - r * 0.12f, y + r * 0.4f)
                    lineTo(x + r * 0.49f, y - r * 0.35f)
                }
                stroke(tick, r * 0.24f, tone.on)
            } else {
                stroke(Path().apply { addCircle(x, y, r - 1f, Path.Direction.CW) }, 2f, palette.mute)
            }
            val textX = LightKit.MARGIN + 36f
            entry(item.text, textX, y + 7.5f, 22f, right - textX, if (item.done) soft else ink)
        }
    }
}

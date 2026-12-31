package com.malickabdullah.tessera.designs.note

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.data.ContentField
import com.malickabdullah.tessera.designs.TextFit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.WidgetDesign
import java.time.format.DateTimeFormatter
import java.util.Locale

object NoteDaily : WidgetDesign {
    override val id = "note.daily"
    override val category = Category.NOTE
    override val name = "Daily Quote"
    override val blurb = "A new quotation every day, from the built-in set or your own."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE, SizeClass.LARGE)
    override val asks = listOf(ContentField.QUOTES)
    override val signals = setOf(Signal.CONTENT)
    override val defaults = Style.of("serif", 400, text = 0xFFE6EEE9, accent = 0xFFA8E6C8, background = 0xFF14231D, padding = 18f)
    override val motion = null

    override fun liveKey(scene: SceneInputs): String {
        val today = scene.now.toLocalDate()
        return "$today|${Quotes.shown(scene.data.content, today)}"
    }

    override fun draw(s: Scene) {
        val today = s.now.toLocalDate()
        val quote = Quotes.shown(s.data.content, today)
        val b = s.box
        val tag = { size: Float, color: Int, align: Paint.Align -> s.paint(size * s.k, color, font = "mono", weight = 500, align = align, tracking = 0.14f) }

        val date = today.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())).uppercase()
        s.canvas.drawText(if (s.w < 240f) date else "QUOTE OF THE DAY", b.left, b.top + 9f * s.k, tag(9.5f, s.accent, Paint.Align.LEFT))
        s.canvas.drawText(if (s.w < 240f) "" else date, b.right, b.top + 9f * s.k, tag(9.5f, s.ink(0.5f), Paint.Align.RIGHT))
        s.canvas.drawLine(b.left, b.top + 16f * s.k, b.right, b.top + 16f * s.k, s.stroke(s.ink(0.14f), 1f))

        if (quote == null) {
            s.needsEditor = true
            val message = s.fitText("No quotes yet. Tap to add one", b.width(), b.height() - 24f * s.k, 1.14f, 11f, 20f)
            val p = s.paint(message.size, s.ink(0.7f))
            message.lines.forEachIndexed { i, line -> s.canvas.drawText(line, b.left, b.top + 24f * s.k + message.size * (1f + 1.14f * i), p) }
            return
        }

        val source = quote.source?.takeIf { s.h >= 150f }
        val footer = when {
            source != null -> 34f
            quote.author != null -> 18f
            else -> 0f
        } * s.k
        val text = RectF(b.left, b.top + 24f * s.k, b.right, b.bottom - footer)
        val fit = s.fitText(quote.text, text.width(), text.height(), 1.14f, 11f, 40f)
        val p = s.paint(fit.size, s.text)
        val lh = fit.size * 1.14f
        val y0 = text.top + (text.height() - fit.lines.size * lh) / 2f + fit.size * 0.84f
        fit.lines.forEachIndexed { i, line -> s.canvas.drawText(line, text.left, y0 + i * lh, p) }

        val author = s.paint(12f * s.k, s.accent, font = "grotesk", weight = 500, tracking = 0.02f)
        val measure = { str: String -> author.measureText(str) }
        quote.author?.let {
            s.canvas.drawText(TextFit.ellipsize(it, b.width(), measure), b.left, b.bottom - if (source != null) 14f * s.k else 2f, author)
        }
        source?.let {
            val src = s.paint(10.5f * s.k, s.ink(0.5f), font = "grotesk", weight = 300)
            s.canvas.drawText(TextFit.ellipsize(it, b.width()) { line -> src.measureText(line) }, b.left, b.bottom, src)
        }
    }
}

package com.malickabdullah.tessera.designs.instrument

import android.app.PendingIntent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.malickabdullah.tessera.designs.DotText
import com.malickabdullah.tessera.designs.TextFit
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.TapZone
import com.malickabdullah.tessera.engine.TextMark
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.contrastLuminance
import com.malickabdullah.tessera.engine.mix
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The one material every Instrument widget is made of. A design draws in units
 * on [c]: a 2×2 tile is 300 units high, whatever its size in dp. Raised objects
 * share one corner radius and shadow, scales one pair of ticks, and every
 * needle one shape, pivot and accent. [shrink] draws all of it smaller, for a
 * tile it does not fit at its own size.
 */
class InstrumentKit(val s: Scene, shrink: Float = 1f) {
    private val unit = (min(s.w, s.h) / TILE).coerceIn(MIN_UNIT, MAX_UNIT) * shrink
    val c: Canvas = s.canvas.apply { scale(unit, unit) }
    val w = s.w / unit
    val h = s.h / unit
    val midX = w / 2f
    val midY = h / 2f

    /** One launcher row: too low for an object with its figure over or under it. See [reading]. */
    val oneRow = s.h < ONE_ROW_DP

    val palette = InstrumentPalette.of(s.night)
    val ink get() = palette.ink
    val soft get() = palette.soft

    /** The user's colour. A light face has no room above it, so a pale colour is darkened until it reads there. */
    val accent: Int = if (palette.dark) {
        s.accent or (0xFF shl 24)
    } else {
        var color = s.accent or (0xFF shl 24)
        while (contrastLuminance(color) > MAX_ON_LIGHT) color = mix(color, Color.BLACK, 0.04f)
        color
    }

    /** Lettering in the user's colour on a [face], which must be darker than a mark to be read. */
    val accentPrint: Int = if (palette.dark) {
        accent
    } else {
        var color = accent
        while (contrastLuminance(color) > MAX_PRINT_ON_LIGHT) color = mix(color, Color.BLACK, 0.04f)
        color
    }

    /** Print on [accent]. */
    val onAccent: Int = if (contrastLuminance(accent) > 0.25f) InstrumentPalette.LIGHT.ink else Color.WHITE

    // ---- Material --------------------------------------------------------

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { this.color = color }

    private fun raised(color: Int) = fill(color).apply { setShadowLayer(SHADOW_BLUR, 0f, SHADOW_DROP, palette.shadow) }

    /**
     * The highlight along the top of an object of [color] from [top] to
     * [bottom]: the object's own colour lifted a step, which on a dark or
     * coloured body keeps it from reading as a bright line.
     */
    private fun rim(color: Int, top: Float, bottom: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = RIM
        val edge = mix(color, Color.WHITE, if (contrastLuminance(color) > 0.6f) 1f else RIM_LIFT)
        shader = LinearGradient(0f, top, 0f, top + (bottom - top) * 0.45f, edge, edge and 0xFFFFFF, Shader.TileMode.CLAMP)
    }

    fun face(r: RectF, color: Int = palette.face, radius: Float = CORNER) {
        val round = min(radius, min(r.width(), r.height()) / 2f)
        c.drawRoundRect(r, round, round, raised(color))
        val inner = RectF(r).apply { inset(RIM / 2f, RIM / 2f) }
        c.drawRoundRect(inner, round, round, rim(color, r.top, r.bottom))
    }

    fun disc(x: Float, y: Float, r: Float, color: Int = palette.face) {
        c.drawCircle(x, y, r, raised(color))
        c.drawCircle(x, y, r - RIM / 2f, rim(color, y - r, y + r))
    }

    /** A flat mark: no shadow, no highlight. */
    fun flat(r: RectF, color: Int, radius: Float = min(r.width(), r.height()) / 2f) = c.drawRoundRect(r, radius, radius, fill(color))

    /** An outline round the slot [r]. */
    fun ring(r: RectF, color: Int) {
        val round = min(r.width(), r.height()) / 2f
        c.drawRoundRect(r, round, round, fill(color).apply { style = Paint.Style.STROKE; strokeWidth = 5f })
    }

    fun dot(x: Float, y: Float, r: Float, color: Int) = c.drawCircle(x, y, r, fill(color))

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, color: Int, cap: Paint.Cap = Paint.Cap.ROUND) =
        c.drawLine(x0, y0, x1, y1, fill(color).apply { style = Paint.Style.STROKE; strokeWidth = width; strokeCap = cap })

    fun arc(x: Float, y: Float, r: Float, from: Float, sweep: Float, width: Float, color: Int) = c.drawArc(
        RectF(x - r, y - r, x + r, y + r), degrees(from), degrees(sweep), false,
        fill(color).apply { style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND },
    )

    fun path(path: Path, color: Int) = c.drawPath(path, fill(color))

    /** A scale mark pointing at (x, y), its outer end [r] away at [angle]. */
    fun tick(x: Float, y: Float, r: Float, angle: Float, major: Boolean) {
        val inner = r - if (major) TICK_MAJOR else TICK_MINOR
        line(
            x + inner * cos(angle), y + inner * sin(angle), x + r * cos(angle), y + r * sin(angle),
            if (major) STROKE_MAJOR else STROKE_MINOR, if (major) ink else palette.mute,
        )
    }

    /** The pointer: tapered, with a short tail, in the accent unless it is a second hand of another kind. */
    fun needle(x: Float, y: Float, angle: Float, length: Float, width: Float = NEEDLE, color: Int = accent) {
        fun px(along: Float, across: Float) = x + along * cos(angle) - across * sin(angle)
        fun py(along: Float, across: Float) = y + along * sin(angle) + across * cos(angle)
        val tail = -min(length * 0.18f, 24f)
        val shape = Path().apply {
            moveTo(px(tail, width * 0.6f), py(tail, width * 0.6f))
            lineTo(px(length, width * 0.22f), py(length, width * 0.22f))
            lineTo(px(length, -width * 0.22f), py(length, -width * 0.22f))
            lineTo(px(tail, -width * 0.6f), py(tail, -width * 0.6f))
            close()
        }
        c.drawPath(shape, fill(color).apply { setShadowLayer(5f, 0f, 3f, palette.shadow) })
    }

    fun pivot(x: Float, y: Float) {
        disc(x, y, PIVOT, accent)
        dot(x, y, PIVOT * 0.34f, palette.face)
    }

    /** The panel a widget's object sits on where the object is not itself the whole face. */
    fun card(): RectF = RectF(EDGE, EDGE, w - EDGE, h - EDGE).also { face(it) }

    /** Something the hand moves, such as a slider cap or a switch button, cream on both themes. */
    val knobColor: Int get() = if (palette.dark) palette.onSolid else palette.face

    /**
     * The marks of a round scale from [start] over [sweep] radians: [steps]
     * spaces with every [major]th mark long. A full turn has no last mark, which
     * would be the first one again.
     */
    fun scale(x: Float, y: Float, r: Float, start: Float, sweep: Float, steps: Int, major: Int) {
        val marks = if (sweep >= TAU) steps else steps + 1
        repeat(marks) { tick(x, y, r, start + sweep * it / steps, it % major == 0) }
    }

    /** A drop of water [height] high, centred on [x] with its top at [top]. */
    fun drop(x: Float, top: Float, height: Float, color: Int = InstrumentPalette.WATER) {
        val half = height * 0.34f
        val low = top + height - half
        path(
            Path().apply {
                moveTo(x, top)
                lineTo(x + half * 0.9f, low - half * 0.45f)
                arcTo(RectF(x - half, low - half, x + half, low + half), -25f, 230f)
                close()
            },
            color,
        )
    }

    // ---- Type ------------------------------------------------------------

    fun paint(size: Float, color: Int = ink, step: Int = 0, align: Paint.Align = Paint.Align.LEFT): Paint {
        val tight = if (size >= 90f) -0.04f else if (size >= 40f) -0.02f else 0f
        return s.paint(size, color, weight = s.style.weight + step, align = align, tracking = s.style.tracking + tight)
    }

    /** [size] at the user's text size. */
    fun type(size: Float) = size * s.k

    private fun measure(text: String, p: Paint) = DotText.measure(text, p, s.style.font)

    fun capHeight(size: Float, step: Int = 0) = s.capHeight(paint(size, step = step))

    fun width(text: String, size: Float, step: Int = 0) = measure(text, paint(size, step = step))

    /** The largest size up to [size] at which [text] is at most [maxWidth] wide and, in capitals, [maxCap] high. */
    fun fit(text: String, size: Float, maxWidth: Float, step: Int = 0, maxCap: Float = Float.MAX_VALUE): Float {
        var fitted = min(size, size * maxCap / capHeight(size, step))
        var width = width(text, fitted, step)
        while (width > maxWidth && fitted > 1f) {
            fitted *= min(maxWidth / width, 0.99f)
            width = width(text, fitted, step)
        }
        return fitted
    }

    /**
     * The size of a main figure whose room would hold it at [full]: a share of
     * that, so that it stands clear of the object round it. One already no
     * larger than [SMALL_FIGURE_DP] at the usual text size stays, to be read
     * before the lines beside it.
     */
    fun figureType(full: Float) = max(full * FIGURE_SHARE, min(full, type(SMALL_FIGURE_DP / unit)))

    /** How far a main figure is raised to stand in the middle of the room it would fill at [full]. */
    fun figureLift(full: Float, step: Int = 0) = (capHeight(full, step) - capHeight(figureType(full), step)) / 2f

    /** Draws a main figure built of shapes, [height] high about ([x], [y]), at the share of its room that type of that height gets. */
    fun figureShapes(x: Float, y: Float, height: Float, shapes: InstrumentKit.() -> Unit) {
        val full = height / capHeight(1f)
        val share = figureType(full) / full
        c.save()
        c.scale(share, share, x, y)
        shapes()
        c.restore()
    }

    private val turn = Matrix()

    /** Draws [lettering] about (0, 0), moved to ([x], [y]) and turned by [angle]. */
    fun turned(x: Float, y: Float, angle: Float, lettering: InstrumentKit.() -> Unit) {
        turn.setRotate(degrees(angle))
        turn.postTranslate(x, y)
        c.save()
        c.concat(turn)
        lettering()
        c.restore()
        turn.reset()
    }

    /**
     * One line on baseline [y]. [size] is at the artwork's text size: the
     * user's size is applied, and the text shrinks to [keep] of that, or to
     * the smallest legible size, before it ends in an ellipsis. Only a [TextRole.NAME]
     * may do that: anything else cut makes [InstrumentDesign] lay the widget out with less.
     * A [TextRole.FIGURE] is fitted the same way and then set at [figureType], in the middle of that room.
     */
    fun text(
        text: String, x: Float, y: Float, size: Float, maxWidth: Float,
        color: Int = ink, step: Int = 0, align: Paint.Align = Paint.Align.LEFT, maxCap: Float = Float.MAX_VALUE, keep: Float = 0f,
        role: TextRole = TextRole.WORDS,
    ): Float {
        val wanted = type(size)
        val least = max(min(MIN_TEXT_DP / unit, wanted), wanted * keep)
        val full = max(least, fit(text, wanted, maxWidth, step, maxCap))
        if (role == TextRole.FIGURE) return line(text, x, y - figureLift(full, step), maxWidth, paint(figureType(full), color, step, align), role)
        return line(text, x, y, maxWidth, paint(full, color, step, align), role)
    }

    private fun line(text: String, x: Float, y: Float, maxWidth: Float, p: Paint, role: TextRole): Float {
        val shown = TextFit.ellipsize(text, maxWidth) { measure(it, p) }
        val width = measure(shown, p)
        val left = when (p.textAlign) {
            Paint.Align.LEFT -> x
            Paint.Align.CENTER -> x - width / 2f
            Paint.Align.RIGHT -> x - width
        }
        val box = Rect().also { p.getTextBounds(shown, 0, shown.length, it) }
        fun mark(bottom: Float) = RectF(left, y - s.capHeight(p), left + width, bottom).also(turn::mapRect).apply { set(this.left * unit, top * unit, right * unit, this.bottom * unit) }
        s.texts += TextMark(shown, mark(y), mark(y + box.bottom).bottom, role, cut = shown != text)
        DotText.draw(c, shown, x, y, p, s.style.font)
        return width
    }

    /** [text] with its capitals centred on [cy]. */
    fun mid(
        text: String, x: Float, cy: Float, size: Float, maxWidth: Float,
        color: Int = ink, step: Int = 0, align: Paint.Align = Paint.Align.CENTER, maxCap: Float = Float.MAX_VALUE, role: TextRole = TextRole.WORDS,
    ): Float {
        val fitted = fit(text, type(size), maxWidth, step, maxCap)
        return text(text, x, cy + capHeight(fitted, step) / 2f, size, maxWidth, color, step, align, maxCap, role = role)
    }

    /** A number printed on a scale. */
    fun numeral(text: String, x: Float, y: Float, color: Int = ink) = mid(text, x, y, NUMERAL, 64f, color)

    /** [t] on the user's clock. */
    fun time(t: LocalTime): String = t.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm" else "h:mm a"))

    /**
     * [text] wrapped and set as large as [room] allows, up to [size], centred
     * in it from top to bottom; what still does not fit ends in an ellipsis.
     * [room] is in units, [size] at the artwork's text size.
     */
    fun paragraph(text: String, room: RectF, size: Float, color: Int = ink, step: Int = 0, align: Paint.Align = Paint.Align.LEFT, role: TextRole = TextRole.WORDS) {
        val largest = type(size)
        val least = min(PARAGRAPH_DP / unit, largest)
        val fitted = TextFit.fitSize(text, room.width(), room.height(), LINE, least, largest) { t, at -> width(t, at, step) }
        val p = paint(fitted, color, step)
        val lines = TextFit.clamp(
            TextFit.wrap(text, room.width()) { measure(it, p) }, max(1, (room.height() / (fitted * LINE)).toInt()), room.width(),
        ) { measure(it, p) }
        val x = when (align) {
            Paint.Align.LEFT -> room.left
            Paint.Align.CENTER -> room.centerX()
            Paint.Align.RIGHT -> room.right
        }
        val cap = s.capHeight(p)
        val top = room.centerY() - ((lines.size - 1) * fitted * LINE + cap) / 2f
        lines.forEachIndexed { i, line ->
            text(line, x, top + cap + i * fitted * LINE, fitted / s.k, room.width(), color, step, align, role = role)
        }
        if (lines.last().endsWith('…') && !text.endsWith('…')) s.texts += s.texts.removeAt(s.texts.lastIndex).shortened()
    }

    /**
     * What a widget shows when it has nothing true to draw: its name, what is
     * missing, and what to do about it. [opensEditor] is false where the editor
     * has nothing to do about it, which leaves the tap to the user's choice.
     */
    fun notice(name: String, message: String, action: String, opensEditor: Boolean = true) {
        if (opensEditor) s.needsEditor = true
        if (oneRow) return message(message, action)
        val card = RectF(EDGE, EDGE, w - EDGE, h - EDGE)
        face(card)
        val room = card.width() - 40f
        text(name, card.left + 20f, card.top + 44f, 24f, room, soft)
        paragraph(message, RectF(card.left + 20f, card.top + 62f, card.right - 20f, card.bottom - 58f), 34f)
        text(action, card.left + 20f, card.bottom - 22f, 24f, room, ink)
    }

    /** Makes [rect], in units, do [action] when tapped. */
    fun tap(rect: RectF, action: PendingIntent, label: String) {
        s.taps += TapZone(RectF(rect.left * unit, rect.top * unit, rect.right * unit, rect.bottom * unit), action, label)
    }

    private fun degrees(radians: Float) = Math.toDegrees(radians.toDouble()).toFloat()

    companion object {
        const val TAU = (2 * PI).toFloat()
        private const val TILE = 300f
        private const val ONE_ROW_DP = 130f
        private const val MIN_UNIT = 0.5f
        private const val MAX_UNIT = 0.72f
        private const val MIN_TEXT_DP = 9f
        private const val PARAGRAPH_DP = 11f
        private const val LINE = 1.22f
        private const val FIGURE_SHARE = 0.88f
        private const val SMALL_FIGURE_DP = 28f

        /** Tile edge to the object. */
        const val EDGE = 18f
        const val CORNER = 30f
        private const val RIM = 2.4f
        private const val RIM_LIFT = 0.16f
        private const val SHADOW_BLUR = 14f
        private const val SHADOW_DROP = 7f
        const val TICK_MAJOR = 16f
        const val TICK_MINOR = 8f
        private const val STROKE_MAJOR = 3.6f
        private const val STROKE_MINOR = 1.8f
        const val NEEDLE = 12f
        const val PIVOT = 13f
        const val NUMERAL = 24f

        private const val MAX_ON_LIGHT = 0.42f
        private const val MAX_PRINT_ON_LIGHT = 0.26f
    }
}

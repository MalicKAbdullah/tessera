package com.malickabdullah.tessera.designs.light

import android.app.PendingIntent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import com.malickabdullah.tessera.designs.DotText
import com.malickabdullah.tessera.designs.TextFit
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.TapZone
import com.malickabdullah.tessera.engine.TextMark
import com.malickabdullah.tessera.engine.withAlpha
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** How heavy a string is set, relative to the weight the user chose. */
enum class TextRole(val step: Int) {
    /** Numbers and headlines: the user's weight. */
    HERO(0),

    /** Labels and notes: a step heavier, so small text holds up beside a thin headline. */
    SMALL(200),

    /** The one emphasised label in a row, such as today. */
    STRONG(400),
}

/**
 * The One Light drawing system. A design draws in design units on [c]: a 2×2
 * tile is about 300 units high, whatever its size in dp, so the numbers in a
 * design are the numbers of the approved artwork. [w] and [h] are the tile
 * in units; a resized widget has more or fewer of them, never larger margins.
 *
 * The page is always the same three bands: a label line at the top, one
 * picture, and a value or a foot line at the bottom. The bands are measured
 * from the user's font and text size, and [picture] is what they leave.
 */
class LightKit(val s: Scene) {
    /** dp per design unit. */
    private val unit = (min(s.w, s.h) / TILE).coerceIn(MIN_UNIT, MAX_UNIT)
    val c: Canvas = s.canvas.apply { scale(unit, unit) }
    val w = s.w / unit
    val h = s.h / unit

    val palette = LightPalette.of(s.night)
    val tone = LightTone.of(s.accent, palette)
    val ink get() = palette.ink
    val soft get() = palette.soft

    /** At least twice as wide as it is high: the layout of a 4×2 rather than a 2×2. */
    val wide = w > h * 1.4f
    val right = w - MARGIN
    val midX = w / 2f

    // ---- Type ------------------------------------------------------------

    /** The smallest a label may shrink to before it is shortened instead. */
    private val floor = MIN_LABEL_DP / unit

    /** [size] at the user's text size. */
    fun type(size: Float) = size * s.k

    /**
     * Paint for [size] units of text. Large sizes are set tighter, as in the
     * artwork; the user's letter spacing is added to that.
     */
    fun paint(size: Float, color: Int = ink, role: TextRole = TextRole.HERO, align: Paint.Align = Paint.Align.LEFT): Paint {
        val tight = if (role != TextRole.HERO) 0f else if (size >= 100f) -0.046f else if (size >= 27f) -0.03f else 0f
        return s.paint(size, color, weight = s.style.weight + role.step, align = align, tracking = s.style.tracking + tight)
    }

    private fun measure(text: String, p: Paint) = DotText.measure(text, p, s.style.font)

    /** Height of a capital or a figure at [size]. */
    fun capHeight(size: Float, role: TextRole = TextRole.HERO) = s.capHeight(paint(size, role = role))

    /** The largest size up to [size] at which [text] is at most [maxWidth] wide. */
    fun fit(text: String, size: Float, maxWidth: Float, role: TextRole = TextRole.HERO): Float {
        var fitted = size
        var width = measure(text, paint(fitted, role = role))
        // Advances are not proportional to the size (hinting, tracking steps), so one scaling can still overshoot.
        while (width > maxWidth && fitted > 1f) {
            fitted *= min(maxWidth / width, 0.99f)
            width = measure(text, paint(fitted, role = role))
        }
        return fitted
    }

    private fun put(text: String, x: Float, y: Float, p: Paint): Float {
        val width = measure(text, p)
        val left = when (p.textAlign) {
            Paint.Align.LEFT -> x
            Paint.Align.CENTER -> x - width / 2f
            Paint.Align.RIGHT -> x - width
        }
        val ink = Rect().also { p.getTextBounds(text, 0, text.length, it) }
        s.texts += TextMark(text, RectF(left * unit, (y - s.capHeight(p)) * unit, (left + width) * unit, y * unit), (y + ink.bottom) * unit)
        DotText.draw(c, text, x, y, p, s.style.font)
        return width
    }

    /**
     * One line of text on baseline [y], at the user's size but never wider
     * than [maxWidth]: it shrinks to the smallest legible size, then ends in an
     * ellipsis. Returns its width. A [shader] paints it instead of [color].
     */
    fun text(
        text: String,
        x: Float,
        y: Float,
        size: Float,
        maxWidth: Float,
        color: Int = ink,
        role: TextRole = if (size < 27f) TextRole.SMALL else TextRole.HERO,
        align: Paint.Align = Paint.Align.LEFT,
        shader: Shader? = null,
    ): Float {
        val p = paint(max(min(floor, type(size)), fit(text, type(size), maxWidth, role)), color, role, align).apply { this.shader = shader }
        return put(TextFit.ellipsize(text, maxWidth) { measure(it, p) }, x, y, p)
    }

    /** A run of text in a line laid out by [line]. */
    private class Run(var text: String, var size: Float, val color: Int, val role: TextRole)

    /**
     * Sets [lead] from the left margin and [tail] against the right one on
     * baseline [y]. When they do not fit side by side, everything shrinks
     * together to four fifths; then a headline that is not itself [cut]
     * shrinks to three fifths, the text at [cut] is shortened (a note against
     * the right margin is left out instead), and at last
     * the headline takes what room there is.
     */
    private fun line(y: Float, lead: List<Run>, tail: Run?, cut: Run?, brief: String? = null) {
        val runs = lead + listOfNotNull(tail)
        fun width(r: Run) = measure(r.text, paint(r.size, role = r.role))
        val room = right - MARGIN - GAP * (lead.size - 1) - if (tail == null) 0f else 2 * GAP
        fun total() = runs.sumOf { width(it).toDouble() }.toFloat()
        val wanted = total()
        if (wanted > room) {
            val factor = max(MAX_SHRINK, room / wanted)
            runs.forEach { it.size = max(min(it.size, floor), it.size * factor) }
        }
        val hero = lead.firstOrNull { it.role == TextRole.HERO } ?: lead.first()
        fun yieldHero(least: Float) {
            val over = total() - room
            if (over > 0f) hero.size = max(least, hero.size * (width(hero) - over) / width(hero))
        }
        if (cut !== hero) yieldHero(hero.size * HERO_YIELD)
        // A note that has a brief form is worth more than the headline's size.
        if (cut != null && brief != null && total() > room) {
            cut.text = brief
            yieldHero(hero.size * HERO_YIELD)
        }
        if (cut != null && total() > room) {
            val left = room - (total() - width(cut))
            val shortened = TextFit.ellipsize(cut.text, left) { measure(it, paint(cut.size, role = cut.role)) }
            // An ellipsis alone says nothing, and a cut note can misstate its number.
            cut.text = if (shortened == TextFit.ELLIPSIS || (cut === tail && shortened != cut.text)) "" else shortened
        }
        yieldHero(0f)
        var x = MARGIN
        lead.filter { it.text.isNotEmpty() }.forEach { x += put(it.text, x, y, paint(it.size, it.color, it.role)) + GAP }
        tail?.takeIf { it.text.isNotEmpty() }?.let { put(it.text, right, y, paint(it.size, it.color, it.role, Paint.Align.RIGHT)) }
    }

    /** The widget's name, top left, and an optional state, top right. A long name gives way to the state. */
    fun label(name: String, state: String? = null) {
        val lead = Run(name, type(SMALL), soft, TextRole.SMALL)
        line(labelBase, listOf(lead), state?.let { Run(it, type(SMALL), soft, TextRole.SMALL) }, cut = lead)
    }

    /** The one number the widget is about, the word [before] it, its [unit], and a [note] against the right margin. [brief] replaces a note with no room. */
    fun value(number: String, unit: String? = null, note: String? = null, size: Float = VALUE, before: String? = null, brief: String? = null) {
        val tail = note?.let { Run(it, type(SMALL), soft, TextRole.SMALL) }
        fun small(word: String) = Run(word, type(SMALL), soft, TextRole.SMALL)
        val lead = listOfNotNull(before?.let(::small), Run(number, type(size), ink, TextRole.HERO), unit?.let(::small))
        line(baseline, lead, tail, cut = tail, brief = brief)
    }

    /**
     * A bottom line of plain text for widgets whose picture is the value.
     * [lead] lists the same words from longest to shortest; the first that
     * fits at full size is used.
     */
    fun foot(lead: List<String>, tail: String? = null) {
        val p = paint(type(SMALL), role = TextRole.SMALL)
        val room = right - MARGIN - if (tail == null) 0f else measure(tail, p) + 2 * GAP
        val run = Run(lead.firstOrNull { measure(it, p) <= room } ?: lead.last(), type(SMALL), ink, TextRole.SMALL)
        line(baseline, listOf(run), tail?.let { Run(it, type(SMALL), soft, TextRole.SMALL) }, cut = run)
    }

    fun foot(lead: String, tail: String? = null) = foot(listOf(lead), tail)

    /** What a widget shows when it has nothing true to draw: its name, what is missing, and what a tap does about it. */
    fun notice(name: String, message: String, action: String) {
        label(name)
        val room = picture(SMALL).apply { bottom += PICTURE_GAP }
        val top = type(34f)
        val size = TextFit.fitSize(message, right - MARGIN, room.height(), LINE, min(floor, top), top) { t, size -> measure(t, paint(size)) }
        val p = paint(size)
        val lines = TextFit.clamp(
            TextFit.wrap(message, right - MARGIN) { measure(it, p) }, max(1, (room.height() / (size * LINE)).toInt()), right - MARGIN,
        ) { measure(it, p) }
        lines.forEachIndexed { i, text -> put(text, MARGIN, room.top + s.capHeight(p) + i * size * LINE, p) }
        foot(action)
    }

    /** [t] on the user's clock. */
    fun time(t: LocalTime): String = t.format(DateTimeFormatter.ofPattern(if (s.use24h) "HH:mm" else "h:mm a"))

    /** Makes [rect], in units, do [action] when tapped. */
    fun tap(rect: RectF, action: PendingIntent, label: String) {
        s.taps += TapZone(RectF(rect.left * unit, rect.top * unit, rect.right * unit, rect.bottom * unit), action, label)
    }

    // ---- Bands -----------------------------------------------------------

    /** Baseline of the label line: its capitals start [TOP] below the edge at any text size. */
    private val labelBase = TOP + capHeight(type(SMALL), TextRole.SMALL)

    /** Baseline of the value or foot line. */
    val baseline = h - BOTTOM

    /**
     * The room between the label and a bottom line set at [bottomSize]
     * (0 for none). [label] is false for a widget without a label line.
     * In a very low widget it can be empty; see [RectF.isEmpty].
     */
    fun picture(bottomSize: Float = VALUE, label: Boolean = true): RectF {
        val top = if (label) labelBase + type(SMALL) else TOP
        val bottom = when (bottomSize) {
            0f -> h - TOP
            else -> baseline - capHeight(type(bottomSize), if (bottomSize < 27f) TextRole.SMALL else TextRole.HERO) - PICTURE_GAP
        }
        return RectF(MARGIN, top, right, bottom)
    }

    /** How much larger or smaller than in the artwork a picture [artHeight] units high is drawn in [room]. */
    fun scaleIn(room: RectF, artHeight: Float = 140f, artWidth: Float = 248f) =
        max(0f, min(room.height() / artHeight, room.width() / artWidth))

    // ---- Light -----------------------------------------------------------

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Dithered, so a dark falloff spread over many pixels shows no steps. */
    private fun shaded(shader: Shader) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { this.shader = shader }

    private fun outline(width: Float, cap: Paint.Cap) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = cap
        strokeJoin = Paint.Join.ROUND
    }

    /** How far the user's glow carries, 1 as designed or for any weaker one. What the glow lights up reaches as far. */
    val reach = max(1f, s.style.glow)

    /**
     * The light falling off around (x, y) over [r]; [a] is its strength, [sx]
     * and [sy] stretch it. Below the designed glow the user's setting dims it,
     * down to nothing; above, the light reaches further and gives up a
     * little at its centre, so text in front of it reads as well as before.
     */
    fun glow(x: Float, y: Float, r: Float = 110f, a: Float = 1f, sx: Float = 1f, sy: Float = 1f) {
        if (r <= 0f || a <= 0f || s.style.glow <= 0f) return
        val strength = a * min(1f, s.style.glow) * (1f - REACH_COST * (reach - 1f)) * if (palette.dark) 0.92f else 0.62f
        val fall = GLOW_FALL / reach
        val stops = FloatArray(GLOW_STOPS + 1) { it / GLOW_STOPS.toFloat() }
        val colors = IntArray(stops.size) { i -> withAlpha(tone.glow, strength * exp(-stops[i] * stops[i] * fall) * (1f - stops[i])) }
        val shader = RadialGradient(0f, 0f, r, colors, stops, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(Matrix().apply { setScale(sx, sy); postTranslate(x, y) })
        c.drawRect(x - r * sx, y - r * sy, x + r * sx, y + r * sy, shaded(shader))
    }

    fun dot(x: Float, y: Float, r: Float, color: Int = tone.core) = c.drawCircle(x, y, r, fill(color))

    /** The lit point: now, the value, the one thing to look at. */
    fun head(x: Float, y: Float, r: Float = HEAD, glow: Float = 78f) {
        glow(x, y, glow)
        dot(x, y, r, tone.head)
    }

    /** A solid lit body: a sun, a play button, a switch that is on. */
    fun disc(x: Float, y: Float, r: Float) {
        val lit = if (palette.dark) Color.WHITE else mix(tone.core, Color.WHITE, 0.35f)
        // The highlight sits up and to the left, inside the disc.
        val shader = RadialGradient(x - r * 0.18f, y - r * 0.21f, r * 1.22f, lit, tone.core, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, shaded(shader))
    }

    /** A moon at [phase] (0 new, 0.5 full, 1 new again), lit on the right while waxing. */
    fun moon(x: Float, y: Float, r: Float, phase: Float) {
        dot(x, y, r, palette.shade)
        val waxing = phase < 0.5f
        val k = cos(phase * 2 * PI).toFloat()
        val terminator = RectF(x - abs(k) * r, y - r, x + abs(k) * r, y + r)
        val lit = Path().apply {
            // Down the lit limb from the top, then back up the terminator.
            arcTo(RectF(x - r, y - r, x + r, y + r), -90f, if (waxing) 180f else -180f, true)
            val bulgesRight = if (waxing) k > 0f else k < 0f
            arcTo(terminator, 90f, if (bulgesRight) -180f else 180f, false)
            close()
        }
        val from = if (palette.dark) Color.WHITE else mix(tone.core, Color.WHITE, 0.3f)
        c.drawPath(lit, shaded(LinearGradient(x - r, y - r, x + r, y + r, from, tone.core, Shader.TileMode.CLAMP)))
    }

    // ---- Lines -----------------------------------------------------------

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float = LINE_WIDTH, color: Int = palette.line, cap: Paint.Cap = Paint.Cap.ROUND) =
        c.drawLine(x0, y0, x1, y1, outline(width, cap).apply { this.color = color })

    fun stroke(path: Path, width: Float = LINE_WIDTH, color: Int = tone.core, cap: Paint.Cap = Paint.Cap.ROUND) =
        c.drawPath(path, outline(width, cap).apply { this.color = color })

    fun stroke(path: Path, width: Float = LINE_WIDTH, shader: Shader, cap: Paint.Cap = Paint.Cap.ROUND) =
        c.drawPath(path, outline(width, cap).apply { this.shader = shader })

    fun fill(path: Path, shader: Shader) = c.drawPath(path, shaded(shader))

    /** The light growing from [from] alpha at x0,y0 to full at x1,y1. */
    fun ramp(x0: Float, y0: Float, x1: Float, y1: Float, from: Float = 0.12f, to: Float = 1f, color: Int = tone.core): Shader =
        LinearGradient(x0, y0, x1, y1, withAlpha(color, from), withAlpha(color, to), Shader.TileMode.CLAMP)

    /** A smooth line through every one of [points] (Catmull-Rom). */
    fun curve(points: List<PointF>): Path = Path().apply {
        moveTo(points.first().x, points.first().y)
        for (i in 0 until points.lastIndex) {
            val before = points[max(0, i - 1)]
            val a = points[i]
            val b = points[i + 1]
            val after = points[min(points.lastIndex, i + 2)]
            cubicTo(
                a.x + (b.x - before.x) / 6f, a.y + (b.y - before.y) / 6f,
                b.x - (after.x - a.x) / 6f, b.y - (after.y - a.y) / 6f,
                b.x, b.y,
            )
        }
    }

    /** [curve] closed down to [base], for filling under it. */
    fun under(points: List<PointF>, base: Float): Path = curve(points).apply {
        lineTo(points.last().x, base)
        lineTo(points.first().x, base)
        close()
    }

    /**
     * A round gauge filled to [q] (0 to 1), brightest at its head. [start]
     * and [sweep] are radians, clockwise, from three o'clock.
     */
    fun ring(x: Float, y: Float, r: Float, q: Float, width: Float = LINE_WIDTH, start: Float = -TAU / 4, sweep: Float = TAU, head: Float = HEAD, glow: Float = 78f) {
        val oval = RectF(x - r, y - r, x + r, y + r)
        fun arc(turn: Float, p: Paint) = c.drawArc(oval, start.degrees, turn.degrees, false, p)
        arc(sweep, outline(width, Paint.Cap.ROUND).apply { color = palette.line })
        if (q <= 0f) return
        val end = start + sweep * q
        // The gradient starts behind the round cap, which would otherwise wrap to the bright end.
        val behind = width / 2f / r + 0.01f
        val lit = min(1f, (sweep * q + behind) / TAU)
        val shader = SweepGradient(
            x, y,
            intArrayOf(withAlpha(tone.core, 0.12f), tone.core, tone.core, withAlpha(tone.core, 0.12f)),
            floatArrayOf(0f, min(0.98f, lit), min(0.99f, lit + 0.02f).coerceAtLeast(min(0.98f, lit)), 1f),
        )
        shader.setLocalMatrix(Matrix().apply { setRotate((start - behind).degrees, x, y) })
        arc(sweep * q, outline(width, Paint.Cap.ROUND).apply { this.shader = shader })
        if (head > 0f) head(x + r * cos(end), y + r * sin(end), head, glow)
    }

    /** A straight gauge from [x0] to [x1], filled to [q]. */
    fun track(x0: Float, x1: Float, y: Float, q: Float, width: Float = LINE_WIDTH, head: Float = HEAD, glow: Float = 78f) {
        line(x0, y, x1, y, width)
        if (q <= 0f) return
        val end = x0 + (x1 - x0) * q
        c.drawLine(x0, y, end, y, outline(width, Paint.Cap.ROUND).apply { shader = ramp(x0, y, end, y) })
        if (head > 0f) head(end, y, head, glow)
    }

    enum class Bar { UNLIT, LIT, NOW }

    /** One bar per value (0 to 1) standing on [base], at most [height] high; an empty one is a dot. */
    fun bars(values: List<Float>, x: Float, base: Float, width: Float, height: Float, state: (Int) -> Bar) {
        val step = width / values.size
        val bar = max(4f, step - 5f)
        val radius = min(bar / 2f, 5f)
        values.forEachIndexed { i, q ->
            val left = x + i * step + (step - bar) / 2f
            val tall = max(4f, q * height)
            val lit = state(i)
            val rect = RectF(left, base - tall, left + bar, base)
            if (lit == Bar.UNLIT || q <= 0.02f) {
                c.drawRoundRect(rect, radius, radius, fill(palette.line))
            } else {
                if (lit == Bar.NOW) glow(rect.centerX(), rect.top, 60f, 0.9f)
                c.drawRoundRect(rect, radius, radius, shaded(ramp(0f, base, 0f, rect.top, from = 0.28f)))
            }
        }
    }

    /** A cloud about 146 × [size] units wide around (x, y), glazed over what is behind it and lit from [light] if given. */
    fun cloud(x: Float, y: Float, size: Float, light: PointF? = null) {
        val path = Path().apply {
            fun lobe(cx: Float, cy: Float, r: Float, from: Double, to: Double) {
                val centre = PointF(x + cx * size, y + cy * size)
                val rr = r * size
                arcTo(
                    RectF(centre.x - rr, centre.y - rr, centre.x + rr, centre.y + rr),
                    (from * 180).toFloat(), ((to - from) * 180).toFloat(),
                )
            }
            moveTo(x - 38 * size, y + 28 * size)
            lobe(-38f, 0f, 28f, 0.5, 1.42)
            lobe(-8f, -26f, 34f, 1.1, 1.84)
            lobe(42f, -6f, 34f, 1.46, 2.5)
            close()
        }
        c.save()
        c.clipPath(path)
        c.drawPath(path, fill(withAlpha(if (palette.dark) 0xFF16171D.toInt() else Color.WHITE, 0.74f)))
        if (light != null) glow(light.x, light.y, 100 * size, 0.8f)
        c.restore()
        stroke(path, 1.6f, withAlpha(tone.core, if (palette.dark) 0.62f else 0.7f))
    }

    /** Runs [draw] clipped to [path], or to outside it with [inside] false. */
    inline fun clip(path: Path, inside: Boolean = true, draw: () -> Unit) {
        c.save()
        if (inside) c.clipPath(path) else c.clipOutPath(path)
        draw()
        c.restore()
    }

    /** Runs [draw] so that it leaves the text already set clear: a line that crosses a number breaks around it. */
    fun aroundText(draw: () -> Unit) {
        c.save()
        s.texts.forEach { mark ->
            val r = mark.box
            c.clipOutRect(r.left / unit - TEXT_CLEAR, r.top / unit - TEXT_CLEAR, r.right / unit + TEXT_CLEAR, r.bottom / unit + TEXT_CLEAR)
        }
        draw()
        c.restore()
    }

    private val Float.degrees get() = Math.toDegrees(toDouble()).toFloat()

    companion object {
        const val TAU = (2 * PI).toFloat()

        /** Height of a 2×2 tile in design units. */
        private const val TILE = 300f

        /** dp per unit are held in this range: below it labels could not be read, above it a large widget would only be a small one enlarged. */
        private const val MIN_UNIT = 0.5f
        private const val MAX_UNIT = 0.72f

        const val MARGIN = 26f

        /** Edge to the top of the label's capitals, and to the baseline of the bottom line. */
        const val TOP = 33.2f
        const val BOTTOM = 28f

        /** Type sizes. */
        const val SMALL = 19f
        const val VALUE = 62f

        const val LINE_WIDTH = 4f
        const val HEAD = 7f

        private const val GLOW_STOPS = 24

        /** How fast the designed glow falls off with the square of the distance. */
        private const val GLOW_FALL = 4.2f

        /** Share of its centre a glow of twice the reach gives up. */
        private const val REACH_COST = 0.06f
        private const val PICTURE_GAP = 21f
        private const val GAP = 7f
        private const val LINE = 1.22f
        private const val TEXT_CLEAR = 7f
        private const val MAX_SHRINK = 0.8f
        private const val HERO_YIELD = 0.75f
        private const val MIN_LABEL_DP = 9f
    }
}

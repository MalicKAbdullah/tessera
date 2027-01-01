package com.malickabdullah.tessera.engine

import android.app.PendingIntent
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.designs.DotText
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.min

/** Everything a design reads, without a canvas, so [WidgetDesign.liveKey] can run cheaply. */
open class SceneInputs(
    override val context: Context,
    val design: WidgetDesign,
    val style: Style,
    val data: Data,
    val now: ZonedDateTime,
    /** The phone's theme this tile is drawn for. */
    val phoneNight: Boolean = context.night,
) : Formatting {
    /** Whether the tile is dark: the user's [themeToggle] choice, or the phone's theme. */
    val night: Boolean get() = if (themeToggle !in design.toggles || followsTheme) phoneNight else choice(themeToggle.key) == "dark"

    fun flag(key: String): Boolean = when {
        style.toggles.has(key) -> style.toggles.getBoolean(key)
        else -> (design.toggles.first { it.key == key } as Toggle.Switch).default
    }

    fun choice(key: String): String = when {
        style.toggles.has(key) -> style.toggles.getString(key)
        else -> (design.toggles.first { it.key == key } as Toggle.Choice).default
    }

    /** Whether the user switched on [liveToggle] for this widget. */
    val wantsLive: Boolean get() = liveToggle in design.toggles && flag(liveToggle.key)

    /** Whether the tile follows the phone's theme. */
    val followsTheme: Boolean get() = themeToggle in design.toggles && choice(themeToggle.key) == "system"

    override fun chosen(format: Format): String {
        check(format in design.formats) { "${design.id} does not declare $format" }
        val own = if (style.toggles.has(format.key)) style.toggles.getString(format.key) else Format.SAME_AS_APP
        return if (own == Format.SAME_AS_APP) data.formats.getValue(format) else own
    }

    /** [WidgetDesign.liveKey] and the formats the tile is worded in; null while the bitmap never goes stale. */
    val redrawKey: String?
        get() = design.liveKey(this)?.let { key -> design.formats.fold(key) { all, format -> "$all|${inEffect(format)}" } }

    /** What a date in the bitmap depends on. */
    val dayKey: String get() = "${now.toLocalDate()}|${now.zone.id}"
}

/**
 * A design draws in dp: [canvas] is pre-scaled so (0,0)-([w],[h]) is the
 * widget in dp regardless of the bitmap's pixel density. Live parts that the
 * bitmap cannot keep current are declared as overlays.
 */
class Scene(
    inputs: SceneInputs,
    val canvas: Canvas,
    val w: Float,
    val h: Float,
    /** Bitmap pixels per dp. */
    val bitmapScale: Float,
    /** Bitmap bytes this widget's RemoteViews may carry in all: the main bitmap plus every overlay frame. */
    val bitmapBudget: Long,
) : SceneInputs(inputs.context, inputs.design, inputs.style, inputs.data, inputs.now, inputs.phoneNight) {
    /** This scene in another style, on [canvas]. */
    fun restyled(style: Style, canvas: Canvas) =
        Scene(SceneInputs(context, design, style, data, now, phoneNight), canvas, w, h, bitmapScale, bitmapBudget)

    val overlays = mutableListOf<Overlay>()

    /** Parts of the widget with their own tap, over the tap on the rest of it. */
    val taps = mutableListOf<TapZone>()

    /** Set by a design that shows something only the widget's editor settles, so a tap goes there whatever the user chose. */
    var needsEditor = false

    /** Every string a [com.malickabdullah.tessera.designs.instrument.InstrumentKit] design set, in dp, in drawing order. */
    val texts = mutableListOf<TextMark>()

    val text: Int get() = style.text
    val accent: Int get() = style.accent
    val k: Float get() = style.scale

    /** Hero text fills its region; the size slider can shrink it but not overflow it. */
    val hero: Float get() = min(1f, style.scale)
    val pad: Float get() = style.padding
    val box: RectF get() = RectF(pad, pad, w - pad, h - pad)
    val minSide: Float get() = min(w, h)

    /** The rounded rectangle nothing on the card, bitmap or overlay, may draw outside. */
    val card: Path get() = Path().apply {
        val radius = min(style.radius, minSide / 2f)
        addRoundRect(RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW)
    }

    fun ink(alpha: Float, color: Int = text): Int = withAlpha(color, alpha)

    fun paint(
        size: Float,
        color: Int = text,
        font: String = style.font,
        weight: Int = style.weight,
        align: Paint.Align = Paint.Align.LEFT,
        tracking: Float = style.tracking,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Fonts.typeface(context, font, weight)
        textSize = size
        this.color = color
        textAlign = align
        letterSpacing = tracking
    }

    /** Small monospaced lettering: never so small or so faint that it stops being readable on a home screen. */
    fun label(size: Float, color: Int, align: Paint.Align = Paint.Align.LEFT, weight: Int = 500, tracking: Float = 0.14f): Paint {
        val seen = maxOf(Color.alpha(color), (LABEL_INK * 255).toInt())
        return paint(maxOf(size, LABEL_SIZE) * k, color, font = "mono", weight = weight, align = align, tracking = tracking).apply { alpha = seen }
    }

    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    fun stroke(color: Int, width: Float, round: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        if (round) strokeCap = Paint.Cap.ROUND
    }

    /** Largest text size at which [sample] fits in maxW x maxH (height measured as the line box). */
    fun fit(sample: String, maxW: Float, maxH: Float, font: String = style.font, weight: Int = style.weight): Float {
        val p = paint(100f, font = font, weight = weight)
        val fm = p.fontMetrics
        return min(maxW / p.measureText(sample) * 100f, maxH / (fm.descent - fm.ascent) * 100f)
    }

    /** Largest size at which [sample]'s cap height is at most maxH and width at most maxW. */
    fun fitCaps(sample: String, maxW: Float, maxH: Float, font: String = style.font, weight: Int = style.weight): Float {
        val p = paint(100f, font = font, weight = weight)
        return min(maxW / p.measureText(sample) * 100f, maxH / capHeight(p) * 100f)
    }

    fun capHeight(p: Paint): Float {
        val r = Rect()
        p.getTextBounds("H", 0, 1, r)
        return r.height().toFloat()
    }

    /** Draws [s] with its cap height centred on [cy]. */
    fun textMid(s: String, x: Float, cy: Float, p: Paint) = canvas.drawText(s, x, cy + capHeight(p) / 2f, p)

    /** Draws [left] and [right] at the two ends of one line; where both do not fit, they shrink together. */
    fun ends(left: String, leftPaint: Paint, right: String, rightPaint: Paint, x0: Float, x1: Float, y: Float) {
        val share = (x1 - x0 - ENDS_GAP) / (leftPaint.measureText(left) + rightPaint.measureText(right))
        if (share < 1f) listOf(leftPaint, rightPaint).forEach { it.textSize *= share }
        canvas.drawText(left, x0, y, leftPaint)
        canvas.drawText(right, x1, y, rightPaint)
    }

    fun dotGrid(rect: RectF, pitch: Float, radius: Float, color: Int) {
        val p = fill(color)
        val cols = ((rect.width()) / pitch).toInt()
        val rows = ((rect.height()) / pitch).toInt()
        val ox = rect.left + (rect.width() - (cols - 1) * pitch) / 2f
        val oy = rect.top + (rect.height() - (rows - 1) * pitch) / 2f
        for (r in 0 until rows) for (c in 0 until cols) canvas.drawCircle(ox + c * pitch, oy + r * pitch, radius, p)
    }

    /**
     * The largest size up to [max] at which every string of every one of
     * [patterns] fits a [width] x [height] dp box. Clocks that must share a
     * size pass all their patterns at once.
     */
    fun clockSize(
        patterns: Collection<String>,
        width: Float,
        height: Float,
        max: Float,
        font: String = style.font,
        weight: Int = style.weight,
        caps: Boolean = false,
    ): Float = fitting(paint(CLOCK_SAMPLE, font = font, weight = weight), patterns, caps, width, height, max)

    /** The widest string of [pattern] in capitals as [p] sets it. */
    fun clockWidth(pattern: String, p: Paint): Float = ClockText.widest(pattern, true, p)

    /** [p] is set at [CLOCK_SAMPLE]. */
    private fun fitting(p: Paint, patterns: Collection<String>, caps: Boolean, width: Float, height: Float, max: Float): Float {
        val fm = p.fontMetrics
        val widest = patterns.distinct().maxOf { ClockText.widest(it, caps, p) }
        return minOf(max, width / widest * CLOCK_SAMPLE, height / (fm.descent - fm.ascent) * CLOCK_SAMPLE)
    }

    /**
     * Draws the time or date [at] as [pattern] sets it, placed in [rect] by
     * [gravity]. It is set at [size], or smaller where its widest string needs
     * it; returns the size used. The engine draws clocks itself because a
     * launcher shows a TextClock in the system font (see [Overlay.Seconds]).
     */
    fun clock(
        rect: RectF,
        pattern: String,
        size: Float,
        color: Int = text,
        font: String = style.font,
        weight: Int = style.weight,
        gravity: Int,
        caps: Boolean = false,
        at: ZonedDateTime = now,
    ): Float {
        val fitted = clockSize(listOf(pattern), rect.width(), rect.height(), size, font, weight, caps)
        val (align, x) = when (gravity and Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) {
            Gravity.START -> Paint.Align.LEFT to rect.left
            Gravity.CENTER_HORIZONTAL -> Paint.Align.CENTER to rect.centerX()
            Gravity.END -> Paint.Align.RIGHT to rect.right
            else -> error("A clock needs START, CENTER_HORIZONTAL or END")
        }
        val p = paint(fitted, color, font, weight, align)
        val fm = p.fontMetrics
        val baseline = when (gravity and Gravity.VERTICAL_GRAVITY_MASK) {
            Gravity.TOP -> rect.top - fm.ascent
            Gravity.CENTER_VERTICAL -> rect.centerY() - (fm.ascent + fm.descent) / 2f
            Gravity.BOTTOM -> rect.bottom - fm.descent
            else -> error("A clock needs TOP, CENTER_VERTICAL or BOTTOM")
        }
        DotText.draw(canvas, ClockText.format(pattern, at, caps), x, baseline, p, font)
        return fitted
    }

    /** Ticking seconds in the bottom end corner of [rect], at [size] or smaller where they would not fit. */
    fun seconds(rect: RectF, size: Float, color: Int) {
        val density = context.resources.displayMetrics.density
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.system(context)
            textSize = CLOCK_SAMPLE
        }
        // A TextView rounds each glyph's advance to whole pixels, so its text can be wider than its outlines.
        val fitted = fitting(p, listOf("ss"), false, rect.width() - 3f / density, rect.height() - 2f / density, size)
        overlays += Overlay.Seconds(RectF(rect), fitted, color)
    }

    /** Live analog hands (platform AnalogClock) centred in [rect]; the dial is drawn in the bitmap. */
    fun analogHands(rect: RectF, hour: Int, minute: Int) {
        overlays += Overlay.Analog(RectF(rect), hour, minute)
    }

    /**
     * A looping ViewFlipper of [count] frames over [rect]; each frame draws in
     * widget dp. [pxPerDp] is the frames' pixels per dp; large flippers pass a
     * lower one to stay inside the RemoteViews bitmap budget.
     */
    fun flipper(rect: RectF, intervalMs: Int, count: Int, pxPerDp: Float = bitmapScale, drawFrame: Canvas.(Int) -> Unit) {
        val frames = (0 until count).map { i ->
            val bmp = Bitmap.createBitmap(
                ceil(rect.width() * pxPerDp).toInt().coerceAtLeast(1),
                ceil(rect.height() * pxPerDp).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            Canvas(bmp).apply {
                scale(pxPerDp, pxPerDp)
                translate(-rect.left, -rect.top)
                clipPath(card)
                drawFrame(i)
            }
            bmp
        }
        overlays += Overlay.Flipper(RectF(rect), intervalMs, frames)
    }

    private companion object {
        /** Clock text is measured large, where hinting cannot move an advance, and scaled down. */
        const val CLOCK_SAMPLE = 1000f

        /** What keeps the two strings of [ends] apart, in dp. */
        const val ENDS_GAP = 10f

        /** The least size in dp, and the least strength, of a [label]. */
        const val LABEL_SIZE = 9f
        const val LABEL_INK = 0.55f
    }
}

/** [rect] in widget dp; [label] is read out by screen readers. */
class TapZone(val rect: RectF, val action: PendingIntent, val label: String)

/** What a string on the bitmap is to its reader. */
enum class TextRole {
    /** A figure or the widget's own words; part of one is wrong or useless. */
    WORDS,

    /** The value the widget exists for, read first and set larger than anything else on it. */
    FIGURE,

    /** A name or sentence from outside the app, of any length: an event, a track, a note. It may end in an ellipsis. */
    NAME,

    /** Lettering that is part of the object and not there to be read. */
    TEXTURE,
}

/** A string on the bitmap: [box] spans its width from cap height to baseline, and descenders reach [bottom]. */
class TextMark(val text: String, val box: RectF, val bottom: Float, val role: TextRole, val cut: Boolean) {
    /** The last line of a text whose rest did not fit. */
    fun shortened() = TextMark(text, box, bottom, role, cut = true)
}

/** Whether the phone is in its dark theme. */
val Context.night: Boolean
    get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

sealed class Overlay(val rect: RectF) {
    /**
     * The launcher's own ticking seconds, which cost the phone no wakeups. From
     * Android 12 a launcher inflates widgets in a restricted context that
     * loads no font resources, so they are in the system font everywhere, the
     * editor's preview included.
     */
    class Seconds(rect: RectF, val size: Float, val color: Int) : Overlay(rect)

    class Analog(rect: RectF, val hour: Int, val minute: Int) : Overlay(rect)

    class Flipper(rect: RectF, val intervalMs: Int, val frames: List<Bitmap>) : Overlay(rect)
}

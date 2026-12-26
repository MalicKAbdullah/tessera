package com.malickabdullah.tessera.designs.instrument

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.designs.figure
import com.malickabdullah.tessera.designs.figureSize
import com.malickabdullah.tessera.engine.TextRole

/** Below this height in units an area holds the figure alone. */
private const val LINED = 110f

/**
 * The layout of a tile one launcher row high, for a design whose object does
 * not fit there: the main [figure] as large as [room] allows and at most one
 * short [line] under it. Without a [room] it stands on the usual card.
 */
internal fun InstrumentKit.reading(
    figure: String, line: String? = null, unit: String? = null, color: Int = ink, room: RectF = card(),
    size: Float = 120f, role: TextRole = TextRole.WORDS,
) {
    val lined = line != null && room.height() >= LINED
    val width = room.width() - 24f
    val maxCap = room.height() * if (lined) 0.42f else 0.5f
    val middle = room.top + room.height() * if (lined) 0.39f else 0.5f
    val cap = capHeight(figureSize(figure, unit, size, width, maxCap), 100)
    figure(figure, unit, room.centerX(), middle + cap / 2f, size, width, color, maxCap = maxCap)
    if (lined) text(checkNotNull(line), room.centerX(), room.bottom - 18f, 28f, room.width() - 40f, soft, align = Paint.Align.CENTER, role = role)
}

/** A one-row tile with nothing true to show: what is missing, over one [line] beside it. */
internal fun InstrumentKit.message(message: String, line: String) {
    val card = card()
    paragraph(message, RectF(card.left + 16f, card.top + 12f, card.right - 16f, card.bottom - 50f), 46f, step = 100, align = Paint.Align.CENTER)
    text(line, card.centerX(), card.bottom - 20f, 26f, card.width() - 32f, soft, align = Paint.Align.CENTER)
}

/** The secondary lines the user keeps, as one line; null when there are none. */
internal fun joined(vararg parts: String?): String? = parts.filterNotNull().joinToString(", ").ifEmpty { null }

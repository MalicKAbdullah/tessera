package com.malickabdullah.tessera.designs.music

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.Track
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.WidgetAction
import com.malickabdullah.tessera.engine.liveToggle
import kotlin.math.min

/**
 * A record player: the arm is on the record while music plays and lifted off
 * it while paused. The position is shown only when it stays true: while
 * paused, or with Live on.
 */
object MusicRecordInstrument : InstrumentDesign() {
    override val id = "music.record_instrument"
    override val category = Category.MUSIC
    override val name = "Record player"
    override val blurb = "The track that is playing, with play, pause and skip."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.artist, Extra.progress, liveToggle)
    override val signals = setOf(Signal.MEDIA)
    override val access = Access.NOTIFICATION_ACCESS

    /** Live redraws come from the running service; without it a moving position would stand still. */
    private fun measuring(s: SceneInputs) = s.wantsLive && s.data.speed != null

    override fun liveKey(scene: SceneInputs): String {
        val track = scene.data.media?.track ?: return "none"
        if (track.playing && measuring(scene)) return "live"
        return "${track.title}|${track.artist}|${track.playing}|${if (track.playing) 0 else track.positionMs / 1000}"
    }

    private fun clockOf(ms: Long) = "${ms / 60_000}:%02d".format(ms / 1000 % 60)

    override fun InstrumentKit.draw() {
        val media = s.data.media ?: return notice("Music", "Notification access is off", "Tap to allow it")
        val track = media.track ?: return notice("Music", "Nothing is playing", "Start something and it appears", opensEditor = false)
        if (oneRow) return strip(track)
        val edge = InstrumentKit.EDGE
        // The record needs a tile wider than it is high; a squarer one keeps the track and its buttons.
        val spinning = w >= h * 1.4f
        val r = min(h / 2f - edge, w * 0.22f)
        if (spinning) record(edge + r, midY, r, track.playing)

        val left = if (spinning) edge + 2 * r + 44f else edge + 6f
        val right = w - edge - 6f
        val room = right - left
        val buttons = h - edge - 46f
        val duration = track.durationMs
        val shown = s.flag(Extra.progress.key) && duration != null && (!track.playing || measuring(s)) && h >= 260f
        // Without a position line the title and artist take its room.
        // Alone, the title takes the middle of the room above the buttons.
        val titleBase = edge + (if (shown) 46f else 76f) + if (s.flag(Extra.artist.key)) 0f else 22f
        text(track.title, left, titleBase, 40f, room, step = 100, keep = 0.75f, role = TextRole.NAME)
        if (s.flag(Extra.artist.key)) track.artist?.let { text(it, left, titleBase + 44f, 28f, room, soft, keep = 0.8f, role = TextRole.NAME) }

        if (shown) {
            val y = buttons - 76f
            flat(RectF(left, y - 5f, right, y + 5f), palette.well)
            val at = left + room * (track.positionMs / duration!!.toFloat())
            flat(RectF(left, y - 5f, at, y + 5f), accent)
            disc(at, y, 11f, knobColor)
            text(clockOf(track.positionMs), left, y - 18f, 22f, room / 3f, soft)
            text(clockOf(duration!!), right, y - 18f, 22f, room / 3f, soft, align = Paint.Align.RIGHT)
        }
        val middle = left + room / 2f
        val gap = min(100f, room / 2f - 34f)
        // Skip buttons only where they stand clear of the play button.
        val skips = gap >= 84f
        if (skips) button(middle - gap, buttons, 34f, WidgetAction.Kind.PREVIOUS, "Previous track", palette.face) { bx, by -> skip(bx, by, -1) }
        play(middle, buttons, track.playing)
        if (skips) button(middle + gap, buttons, 34f, WidgetAction.Kind.NEXT, "Next track", palette.face) { bx, by -> skip(bx, by, 1) }
    }

    private fun InstrumentKit.play(x: Float, y: Float, playing: Boolean) =
        button(x, y, 46f, WidgetAction.Kind.PLAY_PAUSE, if (playing) "Pause" else "Play", accent) { bx, by ->
            if (playing) {
                for (dx in listOf(-9f, 9f)) line(bx + dx, by - 14f, bx + dx, by + 14f, 9f, onAccent)
            } else {
                triangle(bx + 3f, by, 1, 1.5f, onAccent)
            }
        }

    /** One row: the track at the left and its buttons beside it, the skips only on a wide tile. */
    private fun InstrumentKit.strip(track: Track) {
        val card = card()
        val gap = 92f
        val skips = w >= 560f
        val x = card.right - 20f - if (skips) gap + 34f else 46f
        if (skips) button(x - gap, midY, 34f, WidgetAction.Kind.PREVIOUS, "Previous track", palette.face) { bx, by -> skip(bx, by, -1) }
        play(x, midY, track.playing)
        if (skips) button(x + gap, midY, 34f, WidgetAction.Kind.NEXT, "Next track", palette.face) { bx, by -> skip(bx, by, 1) }
        val left = card.left + 22f
        val room = x - (if (skips) gap + 34f else 46f) - 20f - left
        val artist = track.artist?.takeIf { s.flag(Extra.artist.key) }
        val middle = if (artist == null) midY else midY - 20f
        text(track.title, left, middle + capHeight(type(42f), 100) / 2f, 42f, room, step = 100, keep = 0.75f, role = TextRole.NAME)
        if (artist != null) text(artist, left, midY + 42f, 28f, room, soft, keep = 0.8f, role = TextRole.NAME)
    }

    private fun InstrumentKit.record(x: Float, y: Float, r: Float, playing: Boolean) {
        // On a dark tile the vinyl is lifted a step so that it stands off it.
        disc(x, y, r, if (palette.dark) 0xFF2B2824.toInt() else 0xFF171614.toInt())
        val groove = if (palette.dark) 0xFF4A453E.toInt() else 0xFF3A3731.toInt()
        var at = r - 12f
        while (at > r * 0.46f) {
            arc(x, y, at, 0f, InstrumentKit.TAU, 1.6f, groove)
            at -= 11f
        }
        dot(x, y, r * 0.38f, accent)
        dot(x, y, 7f, palette.face)

        // The arm swings from its post onto the record to play.
        val postX = x + r - 4f
        val postY = y - r + 22f
        val endX = if (playing) x + r * 0.5f else x + r + 14f
        val endY = if (playing) y + r * 0.36f else y + r * 0.42f
        val elbowX = if (playing) postX - 4f else postX + 14f
        val elbowY = y - r * 0.12f
        val metal = if (palette.dark) palette.onSolid else 0xFFD9D4C9.toInt()
        line(postX, postY, elbowX, elbowY, 9f, metal)
        line(elbowX, elbowY, endX, endY, 9f, metal)
        line(endX, endY, endX - (if (playing) 14f else 2f), endY + (if (playing) 14f else 20f), 20f, metal)
        disc(postX, postY, 18f, palette.face)
        dot(postX, postY, 6f, palette.mute)
    }

    private fun InstrumentKit.button(
        x: Float, y: Float, r: Float, kind: WidgetAction.Kind, label: String, colour: Int,
        glyph: InstrumentKit.(Float, Float) -> Unit,
    ) {
        disc(x, y, r, colour)
        glyph(x, y)
        tap(RectF(x - r - 4f, y - r - 4f, x + r + 4f, y + r + 4f), WidgetAction.intent(s.context, kind), label)
    }

    private fun InstrumentKit.triangle(x: Float, y: Float, direction: Int, size: Float, colour: Int) {
        path(
            Path().apply {
                moveTo(x - 8 * direction * size, y - 10 * size)
                lineTo(x + 7 * direction * size, y)
                lineTo(x - 8 * direction * size, y + 10 * size)
                close()
            },
            colour,
        )
    }

    private fun InstrumentKit.skip(x: Float, y: Float, direction: Int) {
        triangle(x - 2f * direction, y, direction, 1f, ink)
        line(x + 9f * direction, y - 9f, x + 9f * direction, y + 9f, 4f, ink)
    }
}

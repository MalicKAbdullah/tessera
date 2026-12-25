package com.malickabdullah.tessera.designs.music

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.malickabdullah.tessera.data.Track
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.clipped
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.WidgetAction
import com.malickabdullah.tessera.engine.liveToggle
import com.malickabdullah.tessera.engine.withAlpha
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * What is playing, with the button to pause it inside a burst. The position is
 * shown only when it stays true: while paused, or with Live on.
 */
object MusicLight : LightDesign() {
    override val id = "music.light"
    override val category = Category.MUSIC
    override val name = "Now playing"
    override val blurb = "The track that is playing, with play, pause and skip on the widget."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE)
    override val options = listOf(liveToggle)
    override val signals = setOf(Signal.MEDIA)
    override val access = Access.NOTIFICATION_ACCESS

    /** Units of height below which only one line fits under the label. */
    private const val ONE_ROW = 190f

    override fun liveKey(scene: SceneInputs): String {
        val track = scene.data.media?.track ?: return "none"
        if (track.playing && measuring(scene)) return "live"
        return "${track.title}|${track.artist}|${track.playing}|${if (track.playing) 0 else track.positionMs / 1000}"
    }

    override fun LightKit.draw() {
        val media = s.data.media ?: return notice("Music", "Notification access is off", "Tap to allow it")
        val track = media.track ?: return notice("Music", "Nothing is playing", "Start something and it appears")
        label("Music", if (track.playing) null else aside("Music", "Paused"))
        when {
            h < ONE_ROW -> row(track)
            wide -> across(track)
            else -> stacked(track)
        }
    }

    /** A tile of one row has room for the track's name alone; tapping it plays or pauses. */
    private fun LightKit.row(track: Track) {
        val width = right - LightKit.MARGIN
        text(clipped(track.title, 27f, width), LightKit.MARGIN, baseline, 27f, width)
        tap(RectF(0f, h / 2f, w, h), WidgetAction.intent(s.context, WidgetAction.Kind.PLAY_PAUSE), if (track.playing) "Pause" else "Play")
    }

    /** Live redraws come from the running service; without it a moving position would stand still. */
    private fun measuring(s: SceneInputs) = s.wantsLive && s.data.speed != null

    private fun positionShown(s: SceneInputs, track: Track) = track.durationMs != null && (!track.playing || measuring(s))

    private fun clock(ms: Long) = "${ms / 60_000}:%02d".format(ms / 1000 % 60)

    private fun LightKit.stacked(track: Track) {
        val artistAt = baseline
        val titleAt = artistAt - capHeight(type(LightKit.SMALL)) - 14f
        val room = picture(0f).apply { bottom = titleAt - capHeight(type(27f)) - 10f }
        player(track, midX, room.centerY(), min(1f, room.height() / 148f))
        val width = right - LightKit.MARGIN
        text(clipped(track.title, 27f, width), midX, titleAt, 27f, width, align = Paint.Align.CENTER)
        track.artist?.let { text(clipped(it, LightKit.SMALL, width, TextRole.SMALL), midX, artistAt, LightKit.SMALL, width, soft, align = Paint.Align.CENTER) }
    }

    private fun LightKit.across(track: Track) {
        val room = picture(0f)
        val scale = min(1f, (h - room.top - 12f) / 164f)
        val x = LightKit.MARGIN + 84f * scale
        val y = room.top + (h - room.top - 12f) / 2f
        player(track, x, y, scale)

        val left = x + 110f * scale
        val width = right - left
        val duration = track.durationMs
        val shown = positionShown(s, track)
        val timeAt = baseline
        val trackAt = timeAt - 40f
        // Without a position line the title and artist sit down where it would be.
        val artistAt = if (shown) trackAt - 34f else timeAt - 58f
        val titleAt = artistAt - capHeight(type(LightKit.SMALL)) - 14f
        fun title(size: Float, at: Float) = text(clipped(track.title, size, width), left, at, size, width)
        if (titleAt - capHeight(type(40f)) > room.top - 8f) {
            title(40f, titleAt)
            track.artist?.let { text(clipped(it, 20f, width, TextRole.SMALL), left, artistAt, 20f, width, soft) }
        } else {
            title(34f, artistAt)
        }
        val skipAt = timeAt - 6f
        // Beside the times when there are two, else under the start of the title.
        val middle = if (shown) (left + right) / 2f else left + 40f
        if (shown) {
            track(left + 3f, right, trackAt, track.positionMs / duration!!.toFloat(), head = 6f, glow = 56f)
            text(clock(track.positionMs), left, timeAt, LightKit.SMALL, width / 4f)
        }
        if (duration != null) text(clock(duration), right, timeAt, LightKit.SMALL, width / 4f, soft, align = Paint.Align.RIGHT)
        for (direction in listOf(-1, 1)) {
            val at = middle + direction * 30f
            skip(at, skipAt, direction)
            val kind = if (direction < 0) WidgetAction.Kind.PREVIOUS else WidgetAction.Kind.NEXT
            tap(RectF(at - 30f, skipAt - 30f, at + 30f, skipAt + 30f), WidgetAction.intent(s.context, kind), if (direction < 0) "Previous track" else "Next track")
        }
    }

    /** The play button, its light and the burst around it; tapping it plays or pauses. */
    private fun LightKit.player(track: Track, x: Float, y: Float, scale: Float) {
        if (scale < 0.3f) return
        c.save()
        c.translate(x, y)
        c.scale(scale, scale)
        if (track.playing) glow(0f, 0f, 160f, 0.8f)
        val spikes = 60
        for (i in 0 until spikes) {
            val angle = i / spikes.toFloat() * LightKit.TAU
            // A still burst while playing; short ticks while paused.
            val length = if (track.playing) 6f + 22f * abs(sin(i * 0.7f + 1.3f) * sin(i * 0.23f - 0.8f)) else 4f
            val color = if (track.playing) withAlpha(tone.core, 0.45f + 0.55f * length / 28f) else palette.mute
            line(52f * cos(angle), 52f * sin(angle), (52f + length) * cos(angle), (52f + length) * sin(angle), 2.6f, color)
        }
        disc(0f, 0f, 44f)
        if (track.playing) {
            line(-6.75f, -9f, -6.75f, 9f, 6.5f, tone.on)
            line(6.75f, -9f, 6.75f, 9f, 6.5f, tone.on)
        } else {
            triangle(2f, 0f, 1, tone.on, 1.25f)
        }
        c.restore()
        val reach = 60f * scale
        tap(RectF(x - reach, y - reach, x + reach, y + reach), WidgetAction.intent(s.context, WidgetAction.Kind.PLAY_PAUSE), if (track.playing) "Pause" else "Play")
    }

    private fun LightKit.triangle(x: Float, y: Float, direction: Int, color: Int, size: Float = 1f) {
        val path = Path().apply {
            moveTo(x - 8 * direction * size, y - 10 * size)
            lineTo(x + 6 * direction * size, y)
            lineTo(x - 8 * direction * size, y + 10 * size)
            close()
        }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun LightKit.skip(x: Float, y: Float, direction: Int) {
        triangle(x, y, direction, ink)
        line(x + 9f * direction, y - 9f, x + 9f * direction, y + 9f, 3f, ink)
    }
}

package com.malickabdullah.tessera.data

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.NotificationWatch

/** The track in the phone's foremost media session. [durationMs] is null for a stream. */
data class Track(val title: String, val artist: String?, val playing: Boolean, val positionMs: Long, val durationMs: Long?)

/** [track] is null when no app is playing or paused on anything with a name. */
data class MediaState(val track: Track?)

/** Reading other apps' media sessions needs notification access; no audio is ever read. */
object MediaSource {
    /** Null without notification access. */
    fun read(context: Context): MediaState? {
        if (!Access.NOTIFICATION_ACCESS.granted(context)) return null
        return MediaState(controller(context)?.let(::track))
    }

    /** The session the system lists first among those with a named track. */
    fun controller(context: Context): MediaController? = context.getSystemService(MediaSessionManager::class.java)
        .getActiveSessions(ComponentName(context, NotificationWatch::class.java))
        .firstOrNull { track(it) != null }

    private fun track(controller: MediaController): Track? {
        val metadata = controller.metadata ?: return null
        val state = controller.playbackState ?: return null
        if (state.state == PlaybackState.STATE_NONE || state.state == PlaybackState.STATE_STOPPED) return null
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { metadata.getString(it)?.takeIf(String::isNotBlank) }
        val title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0 }
        val playing = state.state == PlaybackState.STATE_PLAYING
        val since = if (playing) ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L
        val position = (state.position + since).coerceAtLeast(0)
        return Track(
            title, text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            playing, if (duration == null) position else position.coerceAtMost(duration), duration,
        )
    }
}

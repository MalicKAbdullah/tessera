package com.malickabdullah.tessera.engine

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.malickabdullah.tessera.data.NotificationLog
import java.time.ZonedDateTime

/**
 * Bound by the system while the user has notification access on. It counts
 * arrivals for the notifications widget and redraws the music widgets when a
 * session, its track or its play state changes, and does neither unless such
 * a widget is placed.
 */
class NotificationWatch : NotificationListenerService() {
    private var sessions: List<Pair<MediaController, MediaController.Callback>> = emptyList()
    private val main = Handler(Looper.getMainLooper())

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    override fun onListenerConnected() {
        connected = this
        update()
    }

    override fun onListenerDisconnected() = release()

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    /** Takes up or drops each job to match the widgets placed now. */
    private fun update() {
        val manager = getSystemService(MediaSessionManager::class.java)
        manager.removeOnActiveSessionsChangedListener(sessionsChanged)
        if (Engine.shows(this, Signal.MEDIA)) {
            val component = ComponentName(this, NotificationWatch::class.java)
            manager.addOnActiveSessionsChangedListener(sessionsChanged, component, main)
            follow(manager.getActiveSessions(component))
        } else {
            follow(emptyList())
        }
        if (Engine.shows(this, Signal.NOTIFICATIONS)) {
            NotificationLog.begin(this, activeNotifications.filter(::counts).map { it.key }.toSet(), ZonedDateTime.now())
            Engine.refresh(this, Signal.NOTIFICATIONS)
        }
    }

    private fun release() {
        if (connected !== this) return
        connected = null
        // A count with a hole in it would claim more than it knows.
        if (!Access.NOTIFICATION_ACCESS.granted(this)) NotificationLog.forget(this)
        getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsChanged)
        follow(emptyList())
    }

    private fun follow(controllers: List<MediaController>) {
        sessions.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        sessions = controllers.map { controller ->
            val callback = object : MediaController.Callback() {
                private var playing: Int? = controller.playbackState?.state

                override fun onMetadataChanged(metadata: MediaMetadata?) = redrawMusic()

                // Players report their position many times a minute; only a change of state redraws.
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    if (state?.state == playing) return
                    playing = state?.state
                    redrawMusic()
                }
            }
            controller.registerCallback(callback, main)
            controller to callback
        }
        if (controllers.isNotEmpty() || Engine.shows(this, Signal.MEDIA)) redrawMusic()
    }

    private fun redrawMusic() {
        Engine.refresh(this, Signal.MEDIA)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!Engine.shows(this, Signal.NOTIFICATIONS) || !counts(sbn)) return
        if (NotificationLog.posted(this, sbn.key, ZonedDateTime.now())) Engine.refresh(this, Signal.NOTIFICATIONS)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (!Engine.shows(this, Signal.NOTIFICATIONS)) return
        if (NotificationLog.removed(this, sbn.key)) Engine.refresh(this, Signal.NOTIFICATIONS)
    }

    /** Group summaries stand for others, and ongoing ones are running apps rather than news. */
    private fun counts(sbn: StatusBarNotification) = sbn.packageName != packageName && !sbn.isOngoing &&
        sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0

    companion object {
        @Volatile
        private var connected: NotificationWatch? = null

        /** Widgets were placed or removed. */
        fun sync(context: Context) {
            connected?.let { service -> service.main.post { if (connected === service) service.update() } }
        }
    }
}

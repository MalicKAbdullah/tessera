package com.malickabdullah.tessera.engine

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.malickabdullah.tessera.MainActivity
import com.malickabdullah.tessera.R
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.SpeedMeter
import com.malickabdullah.tessera.data.SpeedSource
import com.malickabdullah.tessera.data.SpeedState
import org.json.JSONObject
import java.time.ZonedDateTime

/**
 * Redraws widgets whose user switched on [liveToggle] every [INTERVAL_MS].
 *
 * It exists as a foreground service because only a running process can hear
 * the screen turn on and off, and only a foreground one keeps running. It
 * runs exactly while such a widget is placed, and it does nothing at all
 * while the screen is off or locked: no timer is pending and it never holds
 * a wake lock.
 */
class LiveService : Service() {
    /** A placed widget to redraw, as it was bound when last [reload]ed. */
    private class Target(val id: Int, val slot: Slot, val binding: Binding)

    private val thread = HandlerThread("tessera-live", Process.THREAD_PRIORITY_BACKGROUND)
    private lateinit var handler: Handler
    private lateinit var meter: SpeedMeter

    // Everything below is touched on [thread] alone.
    private var targets = emptyList<Target>()
    private var ticking = false

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = if (homeCanShow()) resume() else pause()
    }

    private val tick = object : Runnable {
        override fun run() {
            show(meter.measure())
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        thread.start()
        handler = Handler(thread.looper)
        meter = SpeedMeter(this)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION, notification())
            }
        } catch (e: IllegalStateException) {
            // The system restarted the service at a moment it may not run in the foreground.
            Log.i(TAG, "Live updates wait until they may start", e)
            stopSelf()
            return
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screen, filter, null, handler)
        running = this
        handler.post(::reload)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) handler.post(::turnOff)
        return START_STICKY
    }

    override fun onDestroy() {
        if (running === this) {
            running = null
            unregisterReceiver(screen)
        }
        handler.post {
            handler.removeCallbacks(tick)
            SpeedSource.state = null
            // Behind any tick in flight, so the last thing drawn is the figure that needs no service.
            Engine.refresh(this, Signal.NETWORK)
            Engine.refresh(this, Signal.MEDIA)
        }
        thread.quitSafely()
        super.onDestroy()
    }

    /** Rotation and the phone's theme change what the one live bitmap must look like. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handler.post { if (ticking) push() }
    }

    private fun reload() {
        val before = targets
        targets = targets(this)
        when {
            targets.isEmpty() -> stopSelf()
            homeCanShow() -> resume()
            else -> pause()
        }
        // A widget that went back to its non-live figure may have been drawn over by the last tick.
        if (before.any { old -> targets.none { it.id == old.id } }) {
            Engine.refresh(this, Signal.NETWORK)
            Engine.refresh(this, Signal.MEDIA)
        }
    }

    private fun homeCanShow() = getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun resume() {
        // SCREEN_ON and USER_PRESENT can both arrive for one unlock.
        if (ticking) return
        ticking = true
        show(meter.measure())
        handler.postDelayed(tick, FIRST_MS)
    }

    /** Leaves no speed on the widget: it would be hours old when the screen comes back on. */
    private fun pause() {
        handler.removeCallbacks(tick)
        ticking = false
        show(meter.reset())
    }

    private fun show(state: SpeedState) {
        // A playing track moves on although the speed has not changed.
        val moving = targets.any { Signal.MEDIA in Registry.design(it.binding.designId).signalsFor(it.binding.style) } &&
            Data(this).media?.track?.playing == true
        if (state == SpeedSource.state && !moving) return
        SpeedSource.state = state
        push()
    }

    private fun push() {
        val data = Data(this)
        val now = ZonedDateTime.now()
        targets.forEach { Engine.pushLive(this, it.id, it.binding, it.slot, data, now) }
    }

    private fun turnOff() {
        targets.forEach { t ->
            val toggles = JSONObject(t.binding.style.toggles.toString()).put(liveToggle.key, false)
            Instances.put(this, t.id, t.binding.copy(style = t.binding.style.copy(toggles = toggles)))
        }
        reload()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Live widgets", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while a widget updates every two seconds"
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val off = PendingIntent.getService(
            this, 0, Intent(this, LiveService::class.java).setAction(ACTION_TURN_OFF), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_live)
            .setContentTitle("Live widgets are on")
            .setContentText("They update while the screen is on and rest while it is off.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Turn off", off).build())
            .build()
    }

    companion object {
        const val INTERVAL_MS = 2_000L

        /** A first speed needs two counter readings; the second follows sooner than the usual interval. */
        private const val FIRST_MS = 1_000L

        private const val TAG = "TesseraLive"
        private const val CHANNEL = "live"
        private const val NOTIFICATION = 1
        private const val ACTION_TURN_OFF = "com.malickabdullah.tessera.LIVE_OFF"

        @Volatile
        private var running: LiveService? = null

        /** Whether the user has opened the app since this process started. */
        @Volatile
        private var opened = false

        fun onAppOpened() {
            opened = true
        }

        private fun targets(context: Context): List<Target> {
            val data = Data(context)
            val now = ZonedDateTime.now()
            return Slots.placed(context).mapNotNull { (id, slot) ->
                val binding = Engine.resolve(context, id, slot)
                val live = SceneInputs(context, Registry.design(binding.designId), binding.style, data, now).wantsLive
                if (live) Target(id, slot, binding) else null
            }
        }

        /** Starts, updates or ends the service to match the widgets placed now. */
        fun sync(context: Context) {
            running?.let { service ->
                service.handler.post(service::reload)
                return
            }
            if (targets(context).isEmpty() || (!opened && stoppedByUser(context))) return
            try {
                context.startForegroundService(Intent(context, LiveService::class.java))
            } catch (e: IllegalStateException) {
                // Not allowed from the background just now. The widget shows its non-live figure; the next tick or visit to the app tries again.
                Log.i(TAG, "Live updates wait until they may start", e)
            }
        }

        /**
         * Whether the user ended Tessera from the system's list of active apps.
         * The ticker's alarm brings the process back within a minute, and must
         * not bring back what they stopped; opening the app or a restart does.
         */
        private fun stoppedByUser(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
            val last = context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return false
            val booted = System.currentTimeMillis() - SystemClock.elapsedRealtime()
            // An update also ends the process this way, just before it is recorded as the last one.
            val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            return last.reason == ApplicationExitInfo.REASON_USER_REQUESTED && last.timestamp > maxOf(booted, updated)
        }
    }
}

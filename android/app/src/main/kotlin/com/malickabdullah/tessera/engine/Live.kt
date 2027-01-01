package com.malickabdullah.tessera.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.malickabdullah.tessera.data.CalendarSource
import com.malickabdullah.tessera.data.AirFetch
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.ContentOwner
import com.malickabdullah.tessera.data.ContentStore
import com.malickabdullah.tessera.data.WeatherFetch
import com.malickabdullah.tessera.data.WidgetContent
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * A non-wakeup (RTC) alarm at most a minute out. It never wakes the device:
 * while the screen is off it waits, and it fires as soon as the device wakes,
 * so live widgets (battery level, word clock) are current moments after the
 * screen turns on — the manifest-free substitute for ACTION_SCREEN_ON.
 */
object LiveTicker {
    private const val MINUTE_MS = 60_000L

    private fun intent(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, TickReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** [onTheMinute] fires as the minute turns, for bitmaps that show the time; otherwise the system may batch it. */
    fun schedule(context: Context, onTheMinute: Boolean) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        if (onTheMinute && Access.EXACT_ALARM.granted(context)) {
            alarms.setExact(AlarmManager.RTC, now - now % MINUTE_MS + MINUTE_MS, intent(context))
        } else {
            alarms.set(AlarmManager.RTC, now + MINUTE_MS, intent(context))
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(intent(context))
    }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Work.fetchWeatherIfStale(context)
        Engine.tick(context)
    }
}

/**
 * Boot and app update clear the ticker alarm and leave every bitmap as it
 * was; time, zone and locale changes make drawn dates and labels stale. All
 * of them restore the engine without the app being opened. An alarm set,
 * changed or rung redraws the widgets that show the next one. Drawing every
 * widget (photos included) can outlast a receiver's main-thread window, so it
 * runs on a worker thread while the broadcast is held open.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        thread(name = "tessera-restore") {
            try {
                if (intent.action == AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) Engine.refresh(app, Signal.ALARM) else Engine.restore(app)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Binds a widget placed through requestPinAppWidget to the design, style and content chosen in the app. */
class PinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        check(id != AppWidgetManager.INVALID_APPWIDGET_ID) { "Pin callback without a widget id" }
        Instances.put(
            context,
            id,
            Binding(
                checkNotNull(intent.getStringExtra(EXTRA_DESIGN)),
                Style.parse(JSONObject(checkNotNull(intent.getStringExtra(EXTRA_STYLE)))),
                tap = intent.getStringExtra(EXTRA_TAP)?.let { TapChoice.parse(JSONObject(it)) },
            ),
        )
        val slot = Slots.forWidget(AppWidgetManager.getInstance(context), id)
        ContentKind.of(slot.category)?.let { kind ->
            val waiting = ContentOwner.pin(checkNotNull(intent.getStringExtra(EXTRA_CONTENT)).toInt())
            ContentStore.write(context, ContentOwner.widget(id), ContentStore.waiting(context, waiting))
            ContentStore.remove(context, waiting)
            // The next widget of the kind asks for its own.
            ContentStore.remove(context, ContentOwner.draft(kind))
        }
        Engine.render(context, id, slot = slot)
        Engine.onPlacementChanged(context)
        Engine.onDataChanged?.invoke()
    }

    companion object {
        const val EXTRA_DESIGN = "tessera.design"
        const val EXTRA_STYLE = "tessera.style"
        const val EXTRA_CONTENT = "tessera.content"
        const val EXTRA_TAP = "tessera.tap"
    }
}

object Work {
    /** Unique name of the v0.1 Flutter workmanager job, whose worker class no longer exists. */
    private const val LEGACY_REFRESH = "tessera.refresh"
    private const val LIVE = "tessera.live"
    private const val WEATHER = "tessera.weather"
    private const val WEATHER_NOW = "tessera.weather.now"
    private const val CHARGING = "tessera.charging"
    private const val CALENDAR = "tessera.calendar"

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun ensureScheduled(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(LEGACY_REFRESH)
        wm.enqueueUniquePeriodicWork(
            LIVE,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).build(),
        )
        syncWeather(context)
        armCalendarTrigger(context, ExistingWorkPolicy.KEEP)
    }

    /** The hourly forecast job exists exactly while some placed widget shows the forecast. */
    fun syncWeather(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (Engine.shows(context, Signal.WEATHER)) {
            wm.enqueueUniquePeriodicWork(
                WEATHER,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WeatherWorker>(60, TimeUnit.MINUTES).setConstraints(online).build(),
            )
        } else {
            wm.cancelUniqueWork(WEATHER)
        }
    }

    /**
     * A job with a content-URI trigger on the calendar provider runs when any
     * event changes, even with the app closed. Triggers are one-shot, so
     * [CalendarWorker] re-arms after each run (APPEND_OR_REPLACE queues the
     * next trigger behind the running one). Only armed with READ_CALENDAR.
     */
    fun armCalendarTrigger(context: Context, policy: ExistingWorkPolicy) {
        if (!CalendarSource.granted(context)) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            CALENDAR,
            policy,
            OneTimeWorkRequestBuilder<CalendarWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                        .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
                        .build(),
                )
                .build(),
        )
    }

    /**
     * The hourly job can be deferred for hours by Doze and app standby; the
     * live ticker (screen on) and the 15-minute refresh also request a fetch
     * once a city's cache is older than [WeatherFetch.isStale] allows. KEEP means
     * a fetch already waiting for the network is not restarted.
     */
    fun fetchWeatherIfStale(context: Context) {
        if (!WeatherWorker.isDue(context)) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            WEATHER_NOW,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<WeatherWorker>().setConstraints(online).build(),
        )
    }

    /** Fetches [city] whatever the age of its forecast, along with any other that is due. */
    fun fetchWeatherNow(context: Context, city: City) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            WEATHER_NOW,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WeatherWorker>()
                .setConstraints(online)
                .setInputData(workDataOf(WeatherWorker.CITY to city.toJson().toString()))
                .build(),
        )
    }

    /**
     * POWER_CONNECTED is not delivered to manifest receivers since Android 8,
     * but a job constrained on charging starts as soon as power arrives, so
     * battery widgets flip to their charging look without waiting for a tick.
     */
    fun armChargingTrigger(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            CHARGING,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
                .build(),
        )
    }
}

class RefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Work.fetchWeatherIfStale(applicationContext)
        Engine.tick(applicationContext)
        return Result.success()
    }
}

class CalendarWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Engine.refresh(applicationContext, Signal.CALENDAR)
        Work.armCalendarTrigger(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

class WeatherWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    /** One of Open-Meteo's forecasts, fetched per city while a placed widget shows it. */
    private enum class Feed(val signal: Signal, val isStale: (Context, City) -> Boolean, val fetch: (Context, City) -> Unit) {
        WEATHER(Signal.WEATHER, WeatherFetch::isStale, WeatherFetch::fetch),
        AIR(Signal.AIR, AirFetch::isStale, AirFetch::fetch),
    }

    override fun doWork(): Result {
        val context = applicationContext
        val asked = inputData.getString(CITY)?.let { Feed.WEATHER to City.parse(JSONObject(it)) }
        val wanted = (listOfNotNull(asked) + due(context)).distinctBy { (feed, city) -> feed to city.key }
        // One city failing must not keep the others from their forecast.
        val (fetched, failed) = wanted.partition { (feed, city) ->
            try {
                feed.fetch(context, city)
                true
            } catch (e: IOException) {
                Log.i("TesseraWeather", "$feed could not be fetched", e)
                false
            }
        }
        fetched.map { (feed, _) -> feed.signal }.distinct().forEach { Engine.refresh(context, it) }
        PickerPreviews.sync(context)
        return if (failed.isEmpty()) Result.success() else Result.retry()
    }

    companion object {
        const val CITY = "city"

        fun isDue(context: Context) = due(context).isNotEmpty()

        private fun due(context: Context): List<Pair<Feed, City>> = Feed.entries.filter { Engine.shows(context, it.signal) }.flatMap { feed ->
            Engine.cities(context, feed.signal).filter { feed.isStale(context, it) }.map { feed to it }
        }
    }
}

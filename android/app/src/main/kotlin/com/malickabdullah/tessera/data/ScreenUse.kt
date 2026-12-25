package com.malickabdullah.tessera.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.security.Vault
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZonedDateTime

/** One day of phone use: seconds with an app on screen in each quarter hour, and the minute of the day of each unlock. */
data class DayUse(val date: LocalDate, val quarters: List<Int>, val unlocks: List<Int>) {
    val minutes: Int get() = quarters.sum() / 60

    /** Minutes on screen before the quarter hour that holds [minuteOfDay] ends. */
    fun minutesBy(minuteOfDay: Int) = quarters.take(minuteOfDay / 15 + 1).sum() / 60

    fun unlocksBy(minuteOfDay: Int) = unlocks.count { it <= minuteOfDay }
}

data class AppUse(val name: String, val minutes: Int)

/** Today, the finished days the phone still knew about when they were read, and today's apps, longest first. */
data class ScreenUse(val today: DayUse, val past: List<DayUse>, val apps: List<AppUse>) {
    fun on(date: LocalDate): DayUse? = if (date == today.date) today else past.find { it.date == date }
}

/** One entry of the system's usage log. */
data class UseEvent(val type: Int, val at: Long, val app: String = "", val activity: String = "")

/**
 * Screen time and unlocks from the system's usage events, which need usage
 * access. Android keeps events for a few days only, so each finished day is
 * summed once and sealed in the [Vault].
 */
object ScreenUseSource {
    private const val DOC = "screen"
    private const val KEEP_DAYS = 14L

    /** Null without usage access, or before the first unlock after a restart, when the log is closed. */
    fun read(context: Context, now: ZonedDateTime): ScreenUse? {
        if (!Access.USAGE.granted(context) || !context.getSystemService(UserManager::class.java).isUserUnlocked) return null
        val date = now.toLocalDate()
        val stored = load(context).filter { it.date < date && it.date >= date.minusDays(KEEP_DAYS) }
        val newest = stored.maxOfOrNull { it.date }
        val from = if (newest != null && newest >= date.minusDays(1)) date.minusDays(1) else date.minusDays(KEEP_DAYS)
        val events = events(context, from.atStartOfDay(now.zone).toInstant().toEpochMilli(), now.toInstant().toEpochMilli())
        val excluded = homes(context)
        val first = events.firstOrNull()?.at
        // A day is whole only if the log reaches back past its start.
        val finished = generateSequence(from) { it.plusDays(1) }.takeWhile { it < date }
            .filter { day -> stored.none { it.date == day } && first != null && first < day.atStartOfDay(now.zone).toInstant().toEpochMilli() }
            .map { day -> summarize(events, day.atStartOfDay(now.zone), day.plusDays(1).atStartOfDay(now.zone), excluded).first }
            .toList()
        val past = (stored + finished).sortedBy { it.date }
        if (finished.isNotEmpty()) save(context, past)
        val (today, perApp) = summarize(events, date.atStartOfDay(now.zone), now, excluded)
        val apps = perApp.entries.sortedByDescending { it.value }.filter { it.value >= 60_000 }.take(4)
            .map { AppUse(label(context.packageManager, it.key), (it.value / 60_000).toInt()) }
        return ScreenUse(today, past, apps)
    }

    /** The day from [start] up to [end], and milliseconds on screen per app, leaving out [excluded] apps. */
    fun summarize(events: List<UseEvent>, start: ZonedDateTime, end: ZonedDateTime, excluded: Set<String>): Pair<DayUse, Map<String, Long>> {
        val from = start.toInstant().toEpochMilli()
        val to = end.toInstant().toEpochMilli()
        val quarterMs = LongArray(96)
        val apps = HashMap<String, Long>()
        val unlocks = mutableListOf<Int>()
        // Resumed activities of each app; an app is on screen while it has one.
        val open = HashMap<String, MutableSet<String>>()
        val since = HashMap<String, Long>()
        var anySince = 0L
        fun minuteOfDay(at: Long) = start.toInstant().let { java.time.Instant.ofEpochMilli(at).atZone(start.zone) }
            .let { it.hour * 60 + it.minute }
        fun addQuarters(a: Long, b: Long) {
            var t = maxOf(a, from)
            val stop = minOf(b, to)
            while (t < stop) {
                val minute = minuteOfDay(t)
                val next = java.time.Instant.ofEpochMilli(t).atZone(start.zone)
                    .withSecond(0).withNano(0).plusMinutes(15L - minute % 15).toInstant().toEpochMilli()
                val slice = minOf(stop, next) - t
                quarterMs[minute / 15] += slice
                t += slice
            }
        }
        fun close(app: String, at: Long) {
            if (open.remove(app) == null) return
            val began = since.remove(app)!!
            val time = minOf(at, to) - maxOf(began, from)
            if (time > 0) apps.merge(app, time, Long::plus)
            if (open.isEmpty()) addQuarters(anySince, at)
        }
        for (e in events) {
            if (e.at >= to) break
            when (e.type) {
                UsageEvents.Event.ACTIVITY_RESUMED -> if (e.app !in excluded) {
                    if (open.isEmpty()) anySince = e.at
                    since.getOrPut(e.app) { e.at }
                    open.getOrPut(e.app) { mutableSetOf() }.add(e.activity)
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED ->
                    open[e.app]?.let { activities ->
                        if (activities.remove(e.activity) && activities.isEmpty()) close(e.app, e.at)
                    }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN ->
                    open.keys.toList().forEach { close(it, e.at) }
                UsageEvents.Event.KEYGUARD_HIDDEN -> if (e.at >= from) unlocks += minuteOfDay(e.at)
            }
        }
        open.keys.toList().forEach { close(it, to) }
        return DayUse(start.toLocalDate(), quarterMs.map { (it / 1000).toInt() }, unlocks) to apps
    }

    private fun events(context: Context, from: Long, to: Long): List<UseEvent> {
        val log = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, to) ?: return emptyList()
        val event = UsageEvents.Event()
        val out = mutableListOf<UseEvent>()
        while (log.getNextEvent(event)) {
            out += UseEvent(event.eventType, event.timeStamp, event.packageName.orEmpty(), event.className.orEmpty())
        }
        return out
    }

    /** Home screens: time on them is not time in an app. */
    private fun homes(context: Context): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun label(manager: PackageManager, app: String): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getApplicationInfo(app, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            manager.getApplicationInfo(app, 0)
        }
        manager.getApplicationLabel(info).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        // Uninstalled, or an app with no launcher entry that Tessera may not look up: its package is what is known.
        app
    }

    private fun load(context: Context): List<DayUse> {
        val array = JSONArray(Vault.readText(context, DOC) ?: return emptyList())
        return (0 until array.length()).map { i ->
            val day = array.getJSONObject(i)
            fun ints(key: String) = day.getJSONArray(key).let { a -> (0 until a.length()).map(a::getInt) }
            DayUse(LocalDate.parse(day.getString("date")), ints("quarters"), ints("unlocks"))
        }
    }

    private fun save(context: Context, days: List<DayUse>) = Vault.writeText(
        context, DOC,
        JSONArray(days.map { JSONObject().put("date", it.date.toString()).put("quarters", JSONArray(it.quarters)).put("unlocks", JSONArray(it.unlocks)) })
            .toString(),
    )
}

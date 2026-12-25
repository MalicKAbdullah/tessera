package com.malickabdullah.tessera.data

import android.content.Context
import android.net.TrafficStats
import android.provider.Settings
import com.malickabdullah.tessera.security.Vault
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Bytes received and sent in the clock hour starting at [start], over any network and over mobile data alone. */
data class HourUsage(val start: LocalDateTime, val bytes: Long, val mobileBytes: Long)

/** [hours] in order, those without traffic left out. Nothing is known from before [since]. */
data class UsageHistory(val since: Instant, val hours: List<HourUsage>) {
    fun on(day: LocalDate) = hours.filter { it.start.toLocalDate() == day }

    /** Whether counting began before [day] did, so that a total for it is complete. */
    fun covers(day: LocalDate, zone: ZoneId) = since < day.atStartOfDay(zone).toInstant()
}

/** The phone's own byte counters, which start at zero with every boot [boot]. */
data class TrafficCounters(val boot: Int, val bytes: Long, val mobileBytes: Long)

/**
 * Data used per hour, from the phone's byte counters. Android's own history
 * needs the usage-access permission; the difference between two readings of
 * the counters needs none, but knows nothing from before the first.
 */
object DataUsage : DataSource<UsageHistory?> {
    const val DOC = "traffic"

    /** Today, and a yesterday that is still whole in any time zone the phone moves to. */
    private const val KEEP_DAYS = 2L

    /** Half of the least a widget shows. A smaller difference stays uncounted until it has grown, which saves a write a minute. */
    private const val WORTH_WRITING = 500_000L

    /** Null on a phone that keeps no counters. Before the first reading, a history that begins now. */
    override fun read(context: Context): UsageHistory? =
        load(context)?.history ?: if (counted() < 0) null else UsageHistory(Instant.now(), emptyList())

    fun record(context: Context, now: ZonedDateTime) {
        val bytes = counted()
        if (bytes < 0) return
        val counters = TrafficCounters(
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT),
            bytes,
            TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes(),
        )
        synchronized(this) {
            val before = load(context)
            val after = advance(before, counters, now)
            if (after != before) Vault.writeText(context, DOC, after.toJson().toString())
        }
    }

    /** Counting stops with the last widget that shows it; whatever is used until the next one is placed must not count as that day's. */
    fun forget(context: Context) = synchronized(this) { Vault.delete(context, DOC) }

    /** Everything received and sent since boot; negative when the phone does not count. */
    private fun counted() = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()

    /** What is stored: the history, and the counters it is complete up to. */
    internal data class Ledger(val counters: TrafficCounters, val history: UsageHistory) {
        fun toJson(): JSONObject = JSONObject()
            .put("boot", counters.boot).put("bytes", counters.bytes).put("mobile", counters.mobileBytes)
            .put("since", history.since.toEpochMilli())
            .put(
                "hours",
                JSONArray(history.hours.map { JSONArray().put(it.start.toString()).put(it.bytes).put(it.mobileBytes) }),
            )
    }

    /** [before] with the traffic up to [counters] added to the hour of [now]. */
    internal fun advance(before: Ledger?, counters: TrafficCounters, now: ZonedDateTime): Ledger {
        if (before == null) return Ledger(counters, UsageHistory(now.toInstant(), emptyList()))
        val last = before.counters
        // After a restart the counters themselves are what has been used since.
        val base = if (last.boot == counters.boot && last.bytes <= counters.bytes) last else TrafficCounters(counters.boot, 0, 0)
        val bytes = counters.bytes - base.bytes
        val mobile = counters.mobileBytes - base.mobileBytes
        if (base === last && bytes < WORTH_WRITING) return before
        val hour = now.toLocalDateTime().withMinute(0).withSecond(0).withNano(0)
        val kept = before.history.hours.filter { it.start.toLocalDate() >= now.toLocalDate().minusDays(KEEP_DAYS) }
        val current = kept.find { it.start == hour } ?: HourUsage(hour, 0, 0)
        val updated = kept - current + HourUsage(hour, current.bytes + bytes, current.mobileBytes + mobile)
        return Ledger(counters, before.history.copy(hours = updated.sortedBy { it.start }))
    }

    private fun load(context: Context): Ledger? = Vault.readText(context, DOC)?.let(::JSONObject)?.let { json ->
        val hours = json.getJSONArray("hours")
        Ledger(
            TrafficCounters(json.getInt("boot"), json.getLong("bytes"), json.getLong("mobile")),
            UsageHistory(
                Instant.ofEpochMilli(json.getLong("since")),
                (0 until hours.length()).map { i ->
                    hours.getJSONArray(i).let { HourUsage(LocalDateTime.parse(it.getString(0)), it.getLong(1), it.getLong(2)) }
                },
            ),
        )
    }
}

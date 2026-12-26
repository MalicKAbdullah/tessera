package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.security.Vault
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/** Notifications that arrived today since [since], and how many are still in the shade. */
data class NotificationDay(val count: Int, val waiting: Int, val since: Instant)

/**
 * The count Tessera keeps while notification access is on and a widget shows
 * it: Android has no history of notifications to ask for. Only the number and
 * the system's opaque keys of those still showing are kept, never a word of
 * what they say.
 */
object NotificationLog {
    private const val DOC = "notifications"

    private class Ledger(val date: LocalDate, val count: Int, val since: Instant, val showing: Set<String>)

    /** Null without notification access or before counting began. */
    fun read(context: Context, now: ZonedDateTime): NotificationDay? {
        if (!Access.NOTIFICATION_ACCESS.granted(context)) return null
        val ledger = load(context) ?: return null
        val today = now.toLocalDate()
        val midnight = today.atStartOfDay(now.zone).toInstant()
        return NotificationDay(if (ledger.date == today) ledger.count else 0, ledger.showing.size, maxOf(ledger.since, midnight))
    }

    /** Starts counting, or takes stock of what is showing; what is already there has not just arrived. */
    @Synchronized
    fun begin(context: Context, showing: Set<String>, now: ZonedDateTime) {
        val before = load(context)
        val today = now.toLocalDate()
        val count = if (before?.date == today) before.count else 0
        save(context, Ledger(today, count, before?.since ?: now.toInstant(), showing))
    }

    /** A notification with [key] was posted; a repeat of one still showing is an update, not an arrival. */
    @Synchronized
    fun posted(context: Context, key: String, now: ZonedDateTime): Boolean {
        val before = load(context)
        if (before == null) {
            begin(context, setOf(key), now)
            return true
        }
        if (key in before.showing) return false
        val today = now.toLocalDate()
        save(context, Ledger(today, (if (before.date == today) before.count else 0) + 1, before.since, before.showing + key))
        return true
    }

    @Synchronized
    fun removed(context: Context, key: String): Boolean {
        val before = load(context) ?: return false
        if (key !in before.showing) return false
        save(context, Ledger(before.date, before.count, before.since, before.showing - key))
        return true
    }

    @Synchronized
    fun forget(context: Context) = Vault.delete(context, DOC)

    private fun load(context: Context): Ledger? = Vault.readText(context, DOC)?.let(::JSONObject)?.let { json ->
        val keys = json.getJSONArray("showing")
        Ledger(
            LocalDate.parse(json.getString("date")), json.getInt("count"), Instant.ofEpochMilli(json.getLong("since")),
            (0 until keys.length()).map(keys::getString).toSet(),
        )
    }

    private fun save(context: Context, ledger: Ledger) = Vault.writeText(
        context, DOC,
        JSONObject().put("date", ledger.date.toString()).put("count", ledger.count)
            .put("since", ledger.since.toEpochMilli()).put("showing", JSONArray(ledger.showing.toList())).toString(),
    )
}

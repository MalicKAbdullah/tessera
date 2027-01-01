package com.malickabdullah.tessera.data

import android.app.AlarmManager
import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.zone.ZoneRulesException
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

data class City(
    val name: String,
    val region: String,
    val latitude: Double,
    val longitude: Double,
    /** The name of the city's time zone. Null in content saved before cities carried one, and where the city search knows none. */
    val zoneName: String?,
    /** Whether the coordinates are the phone's own, so that the app's place can move with it. */
    val fromPhone: Boolean = false,
) {
    /**
     * The city's clock, or null where this phone's list of time zones is older
     * than the name. The name is kept as it came, so a system update brings the clock.
     */
    val zone: ZoneId?
        get() = zoneName?.let {
            try {
                ZoneId.of(it)
            } catch (_: ZoneRulesException) {
                null
            }
        }

    /** Identifies the place a cached forecast belongs to. */
    val key: String get() = "$latitude,$longitude"

    fun toJson(): JSONObject = JSONObject().put("name", name).put("region", region).put("latitude", latitude).put("longitude", longitude)
        .put("zone", zoneName ?: JSONObject.NULL).put("fromPhone", fromPhone)

    companion object {
        fun parse(json: JSONObject) =
            City(
                json.getString("name"), json.getString("region"), json.getDouble("latitude"), json.getDouble("longitude"),
                if (json.isNull("zone")) null else json.getString("zone"),
                // Content saved before the phone's location could be used has no such field.
                json.optBoolean("fromPhone"),
            )

        /** The phone's own place, on the phone's clock. */
        fun ofPhone(name: String, latitude: Double, longitude: Double) =
            City(name, "", rounded(latitude), rounded(longitude), ZoneId.systemDefault().id, fromPhone = true)

        /**
         * Two decimals, about a kilometre: a forecast does not tell closer places
         * apart, and a home cannot be picked out of it. Nothing finer is stored or sent.
         */
        private fun rounded(degrees: Double) = (degrees * 100).roundToInt() / 100.0
    }
}

data class CountdownEvent(val title: String, val date: LocalDate)

data class ChecklistItem(val text: String, val done: Boolean)

data class OwnQuote(val text: String, val author: String?)

/** What the user typed or picked for one widget; the Dart model is `WidgetContent`. */
data class Content(
    val note: String,
    val noteAuthor: String,
    val countdownTitle: String,
    /** Null until the user picks a date; designs then count to next New Year. */
    val countdownDate: LocalDate?,
    /** The day the target was chosen: where a progress ring starts. Null until a date is picked. */
    val countdownStart: LocalDate?,
    /** Further events for the multi-countdown list. */
    val events: List<CountdownEvent>,
    val checklist: List<ChecklistItem>,
    val city: City?,
    /** Whether the daily quotation is drawn from [quotes] rather than the built-in set. */
    val ownQuotes: Boolean,
    val quotes: List<OwnQuote>,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("note", note)
        .put("noteAuthor", noteAuthor)
        .put("countdownTitle", countdownTitle)
        .put("countdownDate", countdownDate?.toString() ?: JSONObject.NULL)
        .put("countdownStart", countdownStart?.toString() ?: JSONObject.NULL)
        .put("events", JSONArray(events.map { JSONObject().put("title", it.title).put("date", it.date.toString()) }))
        .put("checklist", JSONArray(checklist.map { JSONObject().put("text", it.text).put("done", it.done) }))
        .put("city", city?.toJson() ?: JSONObject.NULL)
        .put("ownQuotes", ownQuotes)
        .put("quotes", JSONArray(quotes.map { JSONObject().put("text", it.text).put("author", it.author ?: JSONObject.NULL) }))

    companion object {
        /** A widget the user has not filled in. */
        val EMPTY = Content("", "", "", null, null, emptyList(), emptyList(), null, false, emptyList())

        fun parse(json: JSONObject) = Content(
            note = json.getString("note"),
            noteAuthor = json.getString("noteAuthor"),
            countdownTitle = json.getString("countdownTitle"),
            countdownDate = json.date("countdownDate"),
            // Content saved before these fields existed simply has none.
            countdownStart = json.date("countdownStart"),
            events = json.objects("events").map { CountdownEvent(it.getString("title"), checkNotNull(it.date("date"))) },
            checklist = json.objects("checklist").map { ChecklistItem(it.getString("text"), it.getBoolean("done")) },
            city = json.optJSONObject("city")?.let(City::parse),
            ownQuotes = json.optBoolean("ownQuotes"),
            quotes = json.objects("quotes").map { OwnQuote(it.getString("text"), if (it.isNull("author")) null else it.getString("author")) },
        )

        /** Dart writes a date with a time of day; only the day counts. */
        private fun JSONObject.date(name: String): LocalDate? =
            if (isNull(name)) null else LocalDate.parse(getString(name).substring(0, 10))

        private fun JSONObject.objects(name: String): List<JSONObject> =
            optJSONArray(name)?.let { list -> (0 until list.length()).map(list::getJSONObject) }.orEmpty()
    }
}

data class NextAlarm(val at: Instant)

object AlarmSource : DataSource<NextAlarm?> {
    override fun read(context: Context): NextAlarm? =
        context.getSystemService(AlarmManager::class.java).nextAlarmClock?.let { NextAlarm(Instant.ofEpochMilli(it.triggerTime)) }
}

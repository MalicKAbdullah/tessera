package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.security.Vault
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** The air quality forecast for one city-local hour, on the US and the European index. */
data class AirHour(val time: LocalDateTime, val us: Int, val european: Int)

data class AirState(val hours: List<AirHour>, val utcOffsetSeconds: Int) {
    /** The hour [at] falls in, or null once the cached forecast no longer covers it. */
    fun at(at: Instant): AirHour? {
        val hour = LocalDateTime.ofInstant(at, ZoneOffset.ofTotalSeconds(utcOffsetSeconds)).withMinute(0).withSecond(0).withNano(0)
        return hours.firstOrNull { it.time == hour }
    }
}

/** Reads the forecast cached by [AirFetch]; null until the first fetch for a city succeeds. */
object AirSource : DataSource<AirState?> {
    /** It is for the user's city, so it is kept in the [Vault] like the city itself. */
    const val DOC = "air"

    override fun read(context: Context): AirState? {
        val cache = cache(context) ?: return null
        val city = ContentSource.read(context).city ?: return null
        if (cache.getString("city") != city.key) return null
        return parse(cache.getJSONObject("forecast"))
    }

    internal fun cache(context: Context): JSONObject? = Vault.readText(context, DOC)?.let(::JSONObject)

    internal fun parse(json: JSONObject): AirState {
        val hourly = json.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val us = hourly.getJSONArray("us_aqi")
        val european = hourly.getJSONArray("european_aqi")
        // The model has no value for some hours; those are left out rather than read as zero.
        val hours = (0 until times.length()).filterNot { us.isNull(it) || european.isNull(it) }
            .map { AirHour(LocalDateTime.parse(times.getString(it)), us.getInt(it), european.getInt(it)) }
        return AirState(hours, json.getInt("utc_offset_seconds"))
    }
}

/** Open-Meteo's air quality API, asked only while a placed widget shows the air. */
object AirFetch {
    private const val STALE_AFTER_MS = 60 * 60 * 1000L

    fun isStale(context: Context): Boolean {
        val city = ContentSource.read(context).city ?: return false
        val cache = AirSource.cache(context) ?: return true
        return cache.getString("city") != city.key || System.currentTimeMillis() - cache.getLong("fetchedAt") > STALE_AFTER_MS
    }

    /** Blocking; call from a worker. Throws [IOException] as [WeatherFetch.fetch] does, keeping the last forecast. */
    fun fetch(context: Context): Boolean {
        val city = ContentSource.read(context).city ?: return false
        val url = URL(
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${city.latitude}&longitude=${city.longitude}" +
                "&hourly=us_aqi,european_aqi&timezone=auto&forecast_hours=48",
        )
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        try {
            if (connection.responseCode != 200) throw IOException("Open-Meteo returned ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val forecast = try {
                JSONObject(body).also { AirSource.parse(it) }
            } catch (e: JSONException) {
                throw IOException("Open-Meteo returned an unreadable air quality forecast", e)
            }
            val cache = JSONObject().put("forecast", forecast).put("city", city.key).put("fetchedAt", System.currentTimeMillis())
            Vault.writeText(context, AirSource.DOC, cache.toString())
        } finally {
            connection.disconnect()
        }
        return true
    }
}

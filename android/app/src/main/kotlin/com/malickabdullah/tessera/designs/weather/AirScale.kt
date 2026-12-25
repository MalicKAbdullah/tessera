package com.malickabdullah.tessera.designs.weather

import com.malickabdullah.tessera.data.AirHour

/**
 * An air quality index with the names its publisher gives each range: [bands]
 * pairs a range's highest value with its name, and [worst] is everything above.
 */
internal enum class AirScale(val id: String, val label: String, val bands: List<Pair<Int, String>>, val worst: String) {
    US(
        "us", "US AQI",
        listOf(50 to "Good", 100 to "Moderate", 150 to "Poor for some", 200 to "Unhealthy", 300 to "Very unhealthy"),
        "Hazardous",
    ),
    EUROPEAN("eu", "EU AQI", listOf(20 to "Good", 40 to "Fair", 60 to "Moderate", 80 to "Poor", 100 to "Very poor"), "Extremely poor");

    fun of(hour: AirHour) = if (this == US) hour.us else hour.european

    fun name(value: Int) = bands.firstOrNull { value <= it.first }?.second ?: worst

    /** The share of the way to the worst range. */
    fun share(value: Int) = (value / bands.last().first.toFloat()).coerceAtMost(1f)
}

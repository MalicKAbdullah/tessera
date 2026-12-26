package com.malickabdullah.tessera.data

import java.time.ZoneId

/**
 * Where the sky is computed for: the city the user gave the widget. Without
 * one, sky designs draw a "set a place" state. Tessera never uses device location.
 */
data class SkyPlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** Null for a city stored without one; see [City.zone]. */
    val zone: ZoneId?,
)

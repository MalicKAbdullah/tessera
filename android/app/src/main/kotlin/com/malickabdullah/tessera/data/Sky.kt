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
    /** See [City.zone]. */
    val zone: ZoneId?,
    /** Whether the city has a time zone, known to this phone or not. */
    val zoned: Boolean,
)

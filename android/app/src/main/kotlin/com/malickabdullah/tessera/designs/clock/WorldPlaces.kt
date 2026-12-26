package com.malickabdullah.tessera.designs.clock

/** A city a world clock can show, with what its sky needs. */
internal class WorldPlace(val zone: String, val name: String, val latitude: Double, val longitude: Double)

internal val worldPlaces = listOf(
    WorldPlace("America/Los_Angeles", "Los Angeles", 34.05, -118.24),
    WorldPlace("America/Chicago", "Chicago", 41.88, -87.63),
    WorldPlace("America/New_York", "New York", 40.71, -74.01),
    WorldPlace("America/Toronto", "Toronto", 43.65, -79.38),
    WorldPlace("America/Sao_Paulo", "São Paulo", -23.55, -46.63),
    WorldPlace("Europe/London", "London", 51.51, -0.13),
    WorldPlace("Europe/Paris", "Paris", 48.86, 2.35),
    WorldPlace("Europe/Berlin", "Berlin", 52.52, 13.40),
    WorldPlace("Africa/Cairo", "Cairo", 30.04, 31.24),
    WorldPlace("Europe/Istanbul", "Istanbul", 41.01, 28.98),
    WorldPlace("Asia/Riyadh", "Riyadh", 24.71, 46.68),
    WorldPlace("Asia/Dubai", "Dubai", 25.20, 55.27),
    WorldPlace("Asia/Karachi", "Karachi", 24.86, 67.01),
    WorldPlace("Asia/Kolkata", "Delhi", 28.61, 77.21),
    WorldPlace("Asia/Dhaka", "Dhaka", 23.81, 90.41),
    WorldPlace("Asia/Singapore", "Singapore", 1.35, 103.82),
    WorldPlace("Asia/Hong_Kong", "Hong Kong", 22.32, 114.17),
    WorldPlace("Asia/Tokyo", "Tokyo", 35.68, 139.69),
    WorldPlace("Australia/Sydney", "Sydney", -33.87, 151.21),
)

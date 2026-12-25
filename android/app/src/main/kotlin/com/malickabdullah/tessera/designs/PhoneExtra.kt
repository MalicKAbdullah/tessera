package com.malickabdullah.tessera.designs

import com.malickabdullah.tessera.engine.Toggle

/**
 * The secondary lines of the phone, habit and photo Instrument widgets that
 * have no name of their own in
 * [com.malickabdullah.tessera.designs.instrument.Extra]; the same rules hold.
 */
object PhoneExtra {
    private fun switch(key: String, label: String) = Toggle.Switch(key, label, default = true)

    val total = switch("total", "Total")
    val restarted = switch("restarted", "Restart date")
    val state = switch("state", "State")
    val upload = switch("upload", "Upload")
    val forecast = switch("forecast", "Forecast")
    val speed = switch("speed", "Link speed")
    val carrier = switch("carrier", "Carrier")
    val yesterday = switch("yesterday", "Yesterday")
    val waiting = switch("waiting", "Waiting")
    val average = switch("average", "Average")
    val goal = switch("goal_line", "Goal")
    val count = switch("count", "Count")
    val caption = switch("caption_line", "Caption")

    val all get() = listOf(total, restarted, state, upload, forecast, speed, carrier, yesterday, waiting, average, goal, count, caption)
}

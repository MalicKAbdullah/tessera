package com.malickabdullah.tessera.designs.instrument

import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.Toggle

/**
 * The secondary lines of Instrument widgets. Each is the user's to switch off,
 * on by default unless its name says otherwise, with one name and key wherever
 * it appears. A widget's main
 * value has no switch. A design lists the ones it shows in its options, lays
 * out without the ones that are off, and leaves them out of its live key.
 */
object Extra {
    private fun switch(key: String, label: String, signal: Signal? = null, default: Boolean = true) =
        Toggle.Switch(key, label, default = default, signal = signal)

    val date = switch("date", "Date")
    val weekday = switch("weekday", "Weekday")
    val month = switch("month", "Month")
    val nextAlarm = switch("alarm", "Next alarm", Signal.ALARM)

    /** [nextAlarm] for a design that shipped without the line: widgets already placed stay as they are. */
    val nextAlarmOff = switch("alarm", "Next alarm", Signal.ALARM, default = false)
    val city = switch("city", "City")
    val highLow = switch("highLow", "High and low")
    val rainChance = switch("rainChance", "Rain mark")

    /** The widget's title, where the object explains itself without it. */
    val label = switch("label", "Label")
    val weekTotal = switch("weekTotal", "Week total")
    val artist = switch("artist", "Artist")
    val progress = switch("progress", "Progress")

    val place = switch("place", "Place")
    val timeLeft = switch("timeLeft", "Time left")
    val daysLeft = switch("daysLeft", "Days left")
    val nextEvent = switch("nextEvent", "Next event")
    val daylight = switch("daylight", "Daylight", Signal.CONTENT)
    val figures = switch("figures", "Time in figures")
    val difference = switch("difference", "Time difference")
    val rainTimes = switch("rainTimes", "Start and stop")
    val gusts = switch("gusts", "Gusts")
    val until = switch("until", "Until when")
    val feelsLike = switch("feelsLike", "Feels like")
    val dialWords = switch("dialWords", "Dial words")
    val times = switch("times", "Times")
    val author = switch("author", "Author")
    val phaseName = switch("phaseName", "Phase name")
    val litShare = switch("litShare", "Percent lit")
    val leftToDo = switch("leftToDo", "Left to do")
    val eventNames = switch("eventNames", "Event names")

    val total = switch("total", "Total")
    val restarted = switch("restarted", "Restart date")
    val state = switch("state", "State")
    val upload = switch("upload", "Upload")
    val forecast = switch("forecast", "Forecast")
    val linkSpeed = switch("linkSpeed", "Link speed")
    val carrier = switch("carrier", "Carrier")
    val yesterday = switch("yesterday", "Yesterday")
    val waiting = switch("waiting", "Waiting")
    val average = switch("average", "Average")

    /** Whether the goal is shown; which one it is is an option of the design with the key "goal". */
    val goal = switch("goalLine", "Goal")
    val count = switch("count", "Count")

    /** Whether the caption is shown; its words are the photo widget's content. */
    val caption = switch("captionLine", "Caption")

    /** Lines of detail a design has of its own: the second time of a range, a foot note. */
    val details = switch("details", "Details")

    val all get() = listOf(
        date, weekday, month, nextAlarm, nextAlarmOff, city, highLow, rainChance, label, weekTotal, artist, progress, details,
        place, timeLeft, daysLeft, nextEvent, daylight, figures, difference, rainTimes, gusts, until, feelsLike,
        dialWords, times, author, phaseName, litShare, leftToDo, eventNames,
        total, restarted, state, upload, forecast, linkSpeed, carrier, yesterday, waiting, average, goal, count, caption,
    )
}

package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.security.Vault
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** What the user ticked off on widgets: the days each habit was done, and glasses of water by day. */
data class Marks(val habits: Map<String, Set<LocalDate>>, val water: Map<LocalDate, Int>)

object MarkStore {
    private const val DOC = "marks"

    fun read(context: Context): Marks {
        val json = json(context)
        val habits = json.getJSONObject("habits")
        val water = json.getJSONObject("water")
        return Marks(
            habits.keys().asSequence().associateWith { key ->
                habits.getJSONArray(key).let { a -> (0 until a.length()).map { LocalDate.parse(a.getString(it)) }.toSet() }
            },
            water.keys().asSequence().associate { LocalDate.parse(it) to water.getInt(it) },
        )
    }

    /** Ticks [habit] for [day], or takes the tick back. */
    @Synchronized
    fun toggle(context: Context, habit: String, day: LocalDate) {
        val marks = read(context)
        val days = marks.habits[habit].orEmpty()
        write(context, marks.copy(habits = marks.habits + (habit to if (day in days) days - day else days + day)))
    }

    /** Adds [change] glasses to [day]'s count, which never goes below none. */
    @Synchronized
    fun drink(context: Context, day: LocalDate, change: Int) {
        val marks = read(context)
        val count = ((marks.water[day] ?: 0) + change).coerceAtLeast(0)
        write(context, marks.copy(water = marks.water + (day to count)))
    }

    private fun json(context: Context) = Vault.readText(context, DOC)?.let(::JSONObject)
        ?: JSONObject().put("habits", JSONObject()).put("water", JSONObject())

    private fun write(context: Context, marks: Marks) {
        val habits = JSONObject()
        marks.habits.forEach { (key, days) -> habits.put(key, JSONArray(days.sorted().map { it.toString() })) }
        val water = JSONObject()
        marks.water.forEach { (day, count) -> water.put(day.toString(), count) }
        Vault.writeText(context, DOC, JSONObject().put("habits", habits).put("water", water).toString())
    }
}

package com.malickabdullah.tessera

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A design that words a time, date or week itself would ignore the user's choice, so none may. */
class SharedFormattingTest {
    /** Saturday and Sunday are not listed as weekdays that start a week: designs name them to dim the weekend, which no format moves. */
    private val bypasses = listOf("DateTimeFormatter.ofPattern", "ofLocalized", "WeekFields", "DayOfWeek.MONDAY", "DateFormat", "SimpleDateFormat")
    private val startsSunday = Regex("""previousOrSame\(DayOfWeek\.SUNDAY\)""")

    @Test
    fun `designs format only through the shared code`() {
        val sources = File("src/main/kotlin/com/malickabdullah/tessera/designs").walk().filter { it.extension == "kt" }.toList()
        assertTrue(sources.size > 50)
        val found = sources.flatMap { file ->
            val code = file.readText()
            (bypasses.filter { it in code } + startsSunday.findAll(code).map { it.value }).map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), found)
    }
}

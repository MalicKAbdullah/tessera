package com.malickabdullah.tessera.designs.clock

/**
 * The letters of the word clock and which of them spell a time. The words
 * step by five minutes; the dots beside them count the minutes since.
 */
internal object WordGrid {
    val rows = listOf(
        "ITLISAHALFM",
        "QUARTERDTEN",
        "TWENTYFIVEB",
        "PASTKTONINE",
        "ONESIXTHREE",
        "FOURFIVETWO",
        "EIGHTELEVEN",
        "SEVENTWELVE",
        "TENSEOCLOCK",
    )

    /** [length] letters of a row, from [column]. */
    class Word(val row: Int, val column: Int, val length: Int) {
        val text get() = rows[row].substring(column, column + length)
    }

    private val itWord = Word(0, 0, 2)
    private val isWord = Word(0, 3, 2)
    private val half = Word(0, 6, 4)
    private val quarter = Word(1, 0, 7)
    private val ten = Word(1, 8, 3)
    private val twenty = Word(2, 0, 6)
    private val five = Word(2, 6, 4)
    private val past = Word(3, 0, 4)
    private val to = Word(3, 5, 2)
    private val oclock = Word(8, 5, 6)

    /** Twelve first, so a name's place is its hour. */
    private val hours = listOf(
        Word(7, 5, 6), Word(4, 0, 3), Word(5, 8, 3), Word(4, 6, 5), Word(5, 0, 4), Word(5, 4, 4),
        Word(4, 3, 3), Word(7, 0, 5), Word(6, 0, 5), Word(3, 7, 4), Word(8, 0, 3), Word(6, 5, 6),
    )

    /** The words lit at [hour]:[minute], in reading order. */
    fun words(hour: Int, minute: Int): List<Word> {
        val step = minute / 5 * 5
        // Past the half hour the words count down to the next one.
        val toward = step > 30
        val named = hours[(if (toward) hour + 1 else hour) % 12]
        val minutes = when (if (toward) 60 - step else step) {
            5 -> listOf(five)
            10 -> listOf(ten)
            15 -> listOf(quarter)
            20 -> listOf(twenty)
            25 -> listOf(twenty, five)
            30 -> listOf(half)
            else -> emptyList()
        }
        return listOf(itWord, isWord) + if (step == 0) listOf(named, oclock) else minutes + (if (toward) to else past) + named
    }
}

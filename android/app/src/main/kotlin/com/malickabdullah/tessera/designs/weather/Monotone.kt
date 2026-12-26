package com.malickabdullah.tessera.designs.weather

import kotlin.math.sqrt

/**
 * Slopes for a smooth curve through evenly spaced readings that never rises
 * above or dips below two neighbouring ones between them (Fritsch and
 * Carlson, 1980). The slope is per one reading to the next.
 */
internal fun monotoneSlopes(values: List<Float>): FloatArray {
    val n = values.size
    val slopes = FloatArray(n)
    if (n < 2) return slopes
    val steps = FloatArray(n - 1) { values[it + 1] - values[it] }
    slopes[0] = steps.first()
    slopes[n - 1] = steps.last()
    for (i in 1 until n - 1) slopes[i] = if (steps[i - 1] * steps[i] <= 0f) 0f else (steps[i - 1] + steps[i]) / 2f
    for (i in 0 until n - 1) {
        if (steps[i] == 0f) {
            slopes[i] = 0f
            slopes[i + 1] = 0f
            continue
        }
        val a = slopes[i] / steps[i]
        val b = slopes[i + 1] / steps[i]
        val length = sqrt(a * a + b * b)
        if (length > 3f) {
            slopes[i] = 3f * a / length * steps[i]
            slopes[i + 1] = 3f * b / length * steps[i]
        }
    }
    return slopes
}

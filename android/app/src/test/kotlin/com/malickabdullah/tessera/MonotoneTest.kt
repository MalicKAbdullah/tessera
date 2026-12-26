package com.malickabdullah.tessera

import com.malickabdullah.tessera.designs.weather.monotoneSlopes
import org.junit.Assert.assertTrue
import org.junit.Test

class MonotoneTest {
    /** The cubic between readings [i] and [i] + 1, at [t] from 0 to 1. */
    private fun at(values: List<Float>, slopes: FloatArray, i: Int, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return (2 * t3 - 3 * t2 + 1) * values[i] + (t3 - 2 * t2 + t) * slopes[i] +
            (-2 * t3 + 3 * t2) * values[i + 1] + (t3 - t2) * slopes[i + 1]
    }

    @Test
    fun `stays between neighbouring readings`() {
        // The data set of Fritsch and Carlson's paper, on which an ordinary cubic spline overshoots.
        val paper = listOf(0f, 2.76429e-5f, 4.37498e-2f, 0.169183f, 0.469428f, 0.94374f, 0.998636f, 0.999919f, 0.999994f)
        val day = listOf(16f, 19f, 19f, 13f, 12f, 6f, 6f, 7f, 12f, 11f, 30f)
        for (values in listOf(paper, day)) {
            val slopes = monotoneSlopes(values)
            for (i in 0 until values.lastIndex) {
                val low = minOf(values[i], values[i + 1]) - 1e-4f
                val high = maxOf(values[i], values[i + 1]) + 1e-4f
                for (step in 0..20) {
                    val value = at(values, slopes, i, step / 20f)
                    assertTrue("reading $i at $step is $value", value in low..high)
                }
            }
        }
    }
}

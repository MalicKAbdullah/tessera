package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.data.Astronomy
import com.malickabdullah.tessera.data.SkyPlace
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Scene
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/** Sun times of a place that is not where the phone is. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class SunPlaceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `sunrise, noon and sunset fall on the asked day of the place's clock across the date line`() {
        val places = listOf(
            Triple(1.87 to -157.4, "Pacific/Kiritimati", "Kiritimati"),
            Triple(-13.83 to -171.77, "Pacific/Apia", "Apia"),
            Triple(51.88 to -176.66, "America/Adak", "Adak"),
            Triple(-18.14 to 178.44, "Pacific/Fiji", "Suva"),
            Triple(38.72 to -9.14, "Europe/Lisbon", "Lisbon"),
        )
        val date = LocalDate.of(2027, 1, 1)
        for ((at, zoneName, name) in places) {
            val zone = ZoneId.of(zoneName)
            val day = Astronomy.sunDay(date, at.first, at.second, zone)
            for (t in listOf(day.sunrise!!, day.noon, day.sunset!!)) assertEquals(name, date, t.atZone(zone).toLocalDate())
        }
    }

    @Test
    fun `a classic sky widget tells a far city's sunrise on that city's clock`() {
        ScreenshotEnv.apply(context)
        val tokyo = object : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
            override val skyPlace = SkyPlace("Tokyo", 35.68, 139.69, ZoneId.of("Asia/Tokyo"), zoned = true)
        }
        val design = Registry.design("sky.arc")
        val canvas = Recorder()
        val inputs = SceneInputs(context, design, design.defaults, tokyo, Fixed.now)
        design.draw(Scene(inputs, canvas, SizeClass.WIDE.widthDp.toFloat(), SizeClass.WIDE.heightDp.toFloat(), 1f, Long.MAX_VALUE))
        val texts = canvas.lines.map { it.text }
        assertTrue("$texts", texts.any { it.startsWith("05:3") })
    }
}

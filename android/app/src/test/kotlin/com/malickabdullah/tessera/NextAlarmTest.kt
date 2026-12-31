package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.data.NextAlarm
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The clocks that gained the next alarm line after they shipped. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class NextAlarmTest {
    @Test
    fun itIsOffUntilSwitchedOnAndThenInTheLiveKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ScreenshotEnv.apply(context)
        fun ringing(hours: Long) = object : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
            override val nextAlarm = NextAlarm(Fixed.now.plusHours(hours).toInstant())
        }
        for (design in listOf("clock.lcd_instrument", "clock.matrix", "clock.stack", "clock.words").map(Registry::design)) {
            val off = design.defaults
            val on = off.with("alarm", true)
            fun key(style: com.malickabdullah.tessera.engine.Style, hours: Long) =
                design.liveKey(SceneInputs(context, design, style, ringing(hours), Fixed.now))
            assertFalse(design.id, SceneInputs(context, design, off, ringing(1), Fixed.now).flag("alarm"))
            assertFalse(design.id, Signal.ALARM in design.signalsFor(off))
            assertEquals(design.id, key(off, 1), key(off, 2))
            assertTrue(design.id, Signal.ALARM in design.signalsFor(on))
            assertNotEquals(design.id, key(on, 1), key(on, 2))
        }
    }
}

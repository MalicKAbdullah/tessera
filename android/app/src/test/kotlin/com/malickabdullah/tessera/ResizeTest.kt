package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A design that throws leaves its widget on the picture it had before the resize. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class ResizeTest {
    /** From the least a provider allows (`minResizeWidth`, `minResizeHeight`), one row of two columns, to most of a screen. */
    private val boxes = listOf(110f to 50f, 180f to 50f, 350f to 50f, 170f to 80f, 350f to 80f, 110f to 110f, 110f to 350f, 350f to 110f, 350f to 600f)

    @Test
    fun `every design draws in every box a launcher can resize it to`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ScreenshotEnv.apply(context)
        val failures = mutableListOf<String>()
        for (design in Registry.designs) for (state in DataState.entries) for ((w, h) in boxes) for (scale in listOf(1f, 1.5f)) {
            val data = FixedData(context, state, ScreenshotEnv.photoDir)
            try {
                Renderer.draw(context, design, design.defaults.copy(scale = scale), w, h, 1f, Fixed.now, data, Long.MAX_VALUE).first.recycle()
            } catch (e: RuntimeException) {
                failures += "${design.id} ${w.toInt()}x${h.toInt()} ${state.id} x$scale: $e at ${e.stackTrace.first { "tessera.designs" in it.className }}"
            }
        }
        assertTrue("${failures.size}:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}

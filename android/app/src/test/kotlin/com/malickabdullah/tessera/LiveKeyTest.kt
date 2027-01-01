package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Toggle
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

/** Placing and refreshing a widget asks its design for a redraw key: one that throws stops both. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // The test photos it may be first to make are shared with the picture tests.
@Config(sdk = [35])
class LiveKeyTest {
    @Test
    fun `every design has a redraw key in every state and with every option`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ScreenshotEnv.apply(context)
        val failures = mutableListOf<String>()
        for (state in DataState.entries) {
            val data = FixedData(context, state, ScreenshotEnv.photoDir)
            for (design in Registry.designs) {
                val changed = (design.toggles + design.formats.map { it.toggle }).flatMap { toggle ->
                    when (toggle) {
                        is Toggle.Switch -> listOf(true, false).map { design.defaults.with(toggle.key, it) }
                        is Toggle.Choice -> toggle.options.map { (option, _) -> design.defaults.with(toggle.key, option) }
                        else -> emptyList()
                    }
                }
                for (style in changed + design.defaults) {
                    runCatching { SceneInputs(context, design, style, data, Fixed.now).redrawKey }
                        .onFailure { failures += "${design.id} ${state.id}: $it" }
                }
            }
        }
        assertTrue(failures.distinct().joinToString("\n"), failures.isEmpty())
    }
}

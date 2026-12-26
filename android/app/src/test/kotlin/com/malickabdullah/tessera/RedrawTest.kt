package com.malickabdullah.tessera

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ViewFlipper
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A launcher reapplies each update onto the views it already shows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class RedrawTest {
    @Test
    fun `a redraw keeps a running animation on its current frame`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ScreenshotEnv.apply(context)
        val design = Registry.design("battery.numeric")
        val size = SizeClass.WIDE
        fun update() = Renderer.build(
            context, design, design.defaults, size.widthDp.toFloat(), size.heightDp.toFloat(), null, Fixed.now,
            FixedData(context, DataState.CHARGING, ScreenshotEnv.photoDir),
        )
        val root = update().apply(context, FrameLayout(context))
        val running = flippers(root).single()
        running.displayedChild = 2

        update().reapply(context, root)

        assertSame(running, flippers(root).single())
        assertEquals(2, running.displayedChild)
        assertEquals(3, running.childCount)
    }

    private fun flippers(view: View): List<ViewFlipper> = when (view) {
        is ViewFlipper -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { flippers(view.getChildAt(it)) }
        else -> emptyList()
    }
}

package com.malickabdullah.tessera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.malickabdullah.tessera.engine.Format
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import com.malickabdullah.tessera.visual.Shots
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.ceil

/** Every date format side by side, on the tiles with the least room for the long ones, with long names and large text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class FormatPicturesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `date formats where room is shortest`() {
        ScreenshotEnv.apply(context)
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, "12")
        val options = RoborazziOptions(
            recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
            compareOptions = ScreenshotEnv.compareOptions,
        )
        val tiles = listOf(
            "countdown.list" to SizeClass.SMALL,
            "countdown.ring" to SizeClass.LARGE,
            "sky.moon" to SizeClass.WIDE,
            "clock.minimal" to SizeClass.WIDE,
        )
        for ((id, size) in tiles) {
            val design = Registry.design(id)
            val w = ceil(size.widthDp * Shots.DENSITY).toInt()
            val h = ceil(size.heightDp * Shots.DENSITY).toInt()
            val columns = 4
            val rows = (Format.DATE.options.size + columns - 1) / columns
            val sheet = Bitmap.createBitmap(columns * (w + 24) + 24, rows * (h + 24) + 24, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet).apply { drawColor(0xFF7C8088.toInt()) }
            Format.DATE.options.forEachIndexed { i, (value, _) ->
                val style = design.defaults.copy(scale = 1.3f).with(Format.DATE.key, value)
                val data = FixedData(context, DataState.LONG12, ScreenshotEnv.photoDir)
                val (bitmap, _) = Renderer.draw(
                    context, design, style, size.widthDp.toFloat(), size.heightDp.toFloat(), Shots.DENSITY, DataState.LONG12.now, data, Long.MAX_VALUE,
                )
                canvas.drawBitmap(bitmap, 24f + i % columns * (w + 24f), 24f + i / columns * (h + 24f), null)
                bitmap.recycle()
            }
            sheet.captureRoboImage("src/test/snapshots/formats/${id}_${size.id}.png", options)
            sheet.recycle()
        }
    }
}

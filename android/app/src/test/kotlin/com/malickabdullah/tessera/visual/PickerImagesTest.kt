package com.malickabdullah.tessera.visual

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Slot
import com.malickabdullah.tessera.engine.Slots
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The still pictures Android 14 and older show in the launcher's widget
 * picker: each slot's default design with sample data. Redraw them with
 * `./gradlew :app:testDebugUnitTest --tests '*PickerImagesTest' -Ptessera.previews`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class PickerImagesTest {
    private val res = File("src/main/res")
    private val Slot.key get() = "${category.id}_${size.id}"
    private val Slot.image get() = File(res, "drawable-xhdpi/preview_$key.webp")
    private val Slot.info get() = File(res, "xml/widget_$key.xml")
    private val Slot.attribute get() = "android:previewImage=\"@drawable/preview_$key\""

    private fun draw() {
        (Slots.all - Slots.filled.toSet()).forEach { slot ->
            slot.image.delete()
            slot.info.writeText(slot.info.readText().replace("${slot.attribute}\n    ", ""))
        }
        val context: Context = ApplicationProvider.getApplicationContext()
        ScreenshotEnv.apply(context)
        Slots.filled.forEach { slot ->
            val shot = Shot(Registry.defaultFor(slot), slot.size, Theme.DARK, DataState.FULL)
            // The density of drawable-xhdpi, so the picture measures the widget's own size in dp.
            val bitmap = Shots.render(context, shot, ScreenshotEnv.photoDir, pxPerDp = 2f)
            slot.image.parentFile!!.mkdirs()
            slot.image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
            bitmap.recycle()
            val info = slot.info.readText()
            if (slot.attribute !in info) slot.info.writeText(info.replace("android:resizeMode=", "${slot.attribute}\n    android:resizeMode="))
        }
    }

    @Test
    fun everySlotInThePickerAndNoOtherHasItsPicture() {
        if (System.getProperty("tessera.previews").toBoolean()) draw()
        val pictured = Slots.all.filter { it.image.exists() || it.attribute in it.info.readText() }
        assertEquals("Redraw the pictures, see the class comment", Slots.filled.map { it.key }, pictured.map { it.key })
        assertEquals("Each has both the picture and its attribute", emptyList<String>(), pictured.filterNot { it.image.exists() && it.attribute in it.info.readText() }.map { it.key })
    }
}

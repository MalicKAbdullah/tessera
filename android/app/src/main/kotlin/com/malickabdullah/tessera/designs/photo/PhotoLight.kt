package com.malickabdullah.tessera.designs.photo

import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import java.time.format.DateTimeFormatter

/** The photo itself, edge to edge, with its caption or date. */
object PhotoLight : LightDesign() {
    override val id = "photo.light"
    override val category = Category.PHOTO
    override val name = "Photo"
    override val blurb = "One of your photos across the whole tile, changing as often as you like."
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE, SizeClass.LARGE)
    override val options = listOf(PhotoKit.showToggle, PhotoKit.captionToggle("text"))

    override fun liveKey(scene: SceneInputs) = PhotoKit.key(scene, scene.choice(PhotoKit.showToggle.key))

    override fun LightKit.draw() {
        val photo = PhotoKit.pick(s, s.choice(PhotoKit.showToggle.key))
            ?: return notice("Photo", "No photos yet", "Tap to choose")
        val tile = RectF(0f, 0f, w, h)
        val perUnit = s.w / w * s.bitmapScale
        PhotoKit.decode(s.data, photo, w * perUnit, h * perUnit) { PhotoKit.drawCover(c, it, tile) }
        val date = photo.date.format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
        val caption = when (s.choice("caption")) {
            "text" -> s.data.photos.caption.ifBlank { date }
            "date" -> date
            else -> return
        }
        // White on a shade of black reads on any photo, in either theme.
        val shade = Path().apply { addRect(0f, h - 96f, w, h, Path.Direction.CW) }
        fill(shade, LinearGradient(0f, h - 96f, 0f, h, 0x00000000, 0xA6000000.toInt(), Shader.TileMode.CLAMP))
        text(caption, LightKit.MARGIN, baseline, LightKit.SMALL, right - LightKit.MARGIN, 0xFFFFFFFF.toInt())
    }
}

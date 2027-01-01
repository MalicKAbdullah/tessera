package com.malickabdullah.tessera.designs.photo

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.resting
import com.malickabdullah.tessera.designs.shows
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Control
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.TextRole
import com.malickabdullah.tessera.engine.Format

/** A photo behind a mount in a dark frame, its caption written on the mount. */
object PhotoFrameInstrument : InstrumentDesign() {
    override val id = "photo.frame_instrument"
    override val category = Category.PHOTO
    override val name = "Framed photo"
    override val blurb = "One of your photos in a frame, changing as often as you like."
    override val settled = setOf(Control.ACCENT)
    override val sizes = listOf(SizeClass.SMALL, SizeClass.WIDE, SizeClass.LARGE)
    override val formats = setOf(Format.DATE)
    override val options = listOf(PhotoKit.showToggle, Extra.caption)

    private const val MOUNT = 14f

    override fun liveKey(scene: SceneInputs) = PhotoKit.key(scene, scene.choice(PhotoKit.showToggle.key))

    override fun InstrumentKit.draw() {
        val photo = PhotoKit.pick(s, s.choice(PhotoKit.showToggle.key))
            ?: return resting("Tap to add photos") { area ->
                s.needsEditor = true
                face(area, if (palette.dark) palette.face else palette.solid, 24f)
                flat(RectF(area).apply { inset(22f, 22f) }, palette.well, 12f)
            }
        val edge = InstrumentKit.EDGE
        val frame = RectF(edge, edge - 3f, w - edge, h - edge - 3f)
        face(frame, if (palette.dark) palette.face else palette.solid, 24f)
        val mount = RectF(frame).apply { inset(12f, 12f) }
        flat(mount, palette.onSolid, 12f)
        val window = RectF(mount).apply { inset(MOUNT, MOUNT) }
        val caption = shows(Extra.caption)
        if (caption) window.bottom = mount.bottom - 46f
        val unit = s.w / w
        val perUnit = unit * s.bitmapScale
        PhotoKit.decode(s.data, photo, window.width() * perUnit, window.height() * perUnit) {
            c.save()
            c.clipRect(window)
            PhotoKit.drawCover(c, it, window)
            c.restore()
        }
        if (caption) {
            val text = s.data.photos.caption.ifBlank { s.date(photo.date, month = "MMMM", year = true) }
            text(text, mount.centerX(), mount.bottom - 14f, 25f, window.width(), 0xFF23211D.toInt(), align = Paint.Align.CENTER, maxCap = 24f, role = TextRole.NAME)
        }
    }
}

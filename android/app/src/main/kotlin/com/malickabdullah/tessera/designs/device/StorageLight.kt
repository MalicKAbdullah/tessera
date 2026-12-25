package com.malickabdullah.tessera.designs.device

import android.graphics.Paint
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import kotlin.math.min

/** Used space as an arc; with usage access, what takes most of it. */
object StorageLight : LightDesign() {
    override val id = "device.storage_light"
    override val category = Category.DEVICE
    override val name = "Storage"
    override val blurb = "How full this phone is, and what takes the most space."
    override val sizes = listOf(SizeClass.SMALL)
    private val shares = Toggle.Switch("shares", "Biggest use", default = false, access = Access.USAGE)
    override val options = listOf(shares)

    private const val START = 135f
    private const val SWEEP = 270f

    override fun liveKey(scene: SceneInputs) = DeviceKit.storageKey(scene)

    override fun LightKit.draw() {
        val storage = s.data.storage
        val parts = if (s.flag(shares.key)) {
            s.data.storageShares?.let {
                listOf("Apps" to it.apps, "Photos" to it.photos, "Videos" to it.videos, "Audio" to it.audio)
                    .filter { part -> part.second > 0 }.sortedByDescending { part -> part.second }
            }
        } else {
            null
        }
        label("Storage")
        val free = "${DeviceKit.bytes(storage.freeBytes)} free"
        val biggest = parts?.firstOrNull()
        when {
            biggest != null -> foot(free, aside(free, "${biggest.first} ${DeviceKit.bytes(biggest.second)}"))
            else -> foot(free, aside(free, "of ${DeviceKit.bytes(storage.totalBytes)}"))
        }

        val room = picture(LightKit.SMALL)
        val radius = min(min(room.width() / 2f, room.height() * 0.56f), 84f) - 8f
        if (radius < 30f) return
        val x = room.centerX()
        // The arc is open below, so its centre sits below the middle of the room.
        val y = room.centerY() + radius * 0.1f
        val scale = radius / 74f
        val (number, unit) = DeviceKit.bytesParts(storage.usedBytes)
        val inner = radius * 1.5f
        text(number, x, y + 12f * scale, 46f * scale, inner, align = Paint.Align.CENTER)
        // The unit goes under the number only where the two have room to stand apart.
        if (22f * scale >= capHeight(type(16f)) + 4f) text("$unit used", x, y + 34f * scale, 16f, inner, soft, align = Paint.Align.CENTER)

        ring(
            x, y, radius, storage.usedFraction, width = 12f * scale,
            start = Math.toRadians(START.toDouble()).toFloat(), sweep = Math.toRadians(SWEEP.toDouble()).toFloat(),
            head = 7f * scale, glow = 90f * scale,
        )
    }
}

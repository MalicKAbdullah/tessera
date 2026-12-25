package com.malickabdullah.tessera.designs.device

import android.graphics.RectF
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.rounded
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.withAlpha
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.roundToInt

/** Memory in use as a stack of slats, lit from the bottom. */
object MemoryLight : LightDesign() {
    override val id = "device.memory_light"
    override val category = Category.DEVICE
    override val name = "Memory"
    override val blurb = "How much memory is free right now."
    override val sizes = listOf(SizeClass.SMALL)

    private const val SLATS = 8

    override fun liveKey(scene: SceneInputs) = DeviceKit.memoryKey(scene)

    override fun LightKit.draw() {
        val memory = s.data.memory
        label("Memory", if (memory.lowMemory) "Low" else null)
        val (number, unit) = DeviceKit.bytesParts(memory.availableBytes)
        val total = DeviceKit.bytes(memory.totalBytes)
        value(number, "$unit free", "of $total", brief = total)
        val room = picture().apply { top += 8f }
        if (room.height() < 40f) return
        val used = (memory.usedFraction * SLATS).roundToInt().coerceIn(1, SLATS)
        val pitch = room.height() / SLATS
        for (i in 0 until SLATS) {
            val top = room.top + i * pitch
            val slat = rounded(RectF(room.left, top, room.right, top + pitch * 0.6f), 3f)
            // Counted from the bottom; the highest lit slat is the level.
            val step = i - (SLATS - used)
            if (step == 0) glow(room.centerX(), top + pitch * 0.3f, 120f, 0.7f, 1.4f, 0.5f)
            if (step < 0) {
                fill(slat, LinearGradient(0f, 0f, 1f, 0f, palette.line, palette.line, Shader.TileMode.CLAMP))
            } else {
                val color = withAlpha(tone.core, (1f - 0.11f * step).coerceAtLeast(0.3f))
                fill(slat, LinearGradient(0f, 0f, 1f, 0f, color, color, Shader.TileMode.CLAMP))
            }
        }
    }
}

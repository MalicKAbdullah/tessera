package com.malickabdullah.tessera.designs.battery

import android.graphics.Paint
import com.malickabdullah.tessera.data.DeviceKind
import com.malickabdullah.tessera.designs.light.Icon
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.TextRole
import com.malickabdullah.tessera.designs.light.clipped
import com.malickabdullah.tessera.designs.light.icon
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import kotlin.math.min

/** A ring for the phone and for each connected accessory Android gives a battery level for. */
object BatteryAll : LightDesign() {
    override val id = "battery.all_light"
    override val category = Category.BATTERY
    override val name = "All batteries"
    override val blurb = "The phone beside your keyboard, pen, controller and any accessory that reports its battery."
    override val sizes = listOf(SizeClass.WIDE)
    override val signals = setOf(Signal.BATTERY, Signal.LINKS)
    override val access = Access.BLUETOOTH

    /** Width one ring needs, in units. */
    private const val COLUMN = 190f

    override fun liveKey(scene: SceneInputs) =
        "${scene.data.battery.level}|" + scene.data.linkedBatteries.joinToString { "${it.name}:${it.level}" }

    private class Cell(val icon: Icon, val name: String, val level: Int, val charging: Boolean = false)

    override fun LightKit.draw() {
        val cells = listOf(Cell(Icon.PHONE, "Phone", s.data.battery.level, s.data.battery.charging)) +
            s.data.linkedBatteries.map { Cell(icon(it.kind), it.name, it.level) }
        val columns = (w / COLUMN).toInt().coerceIn(1, 4)
        val shown = cells.take(columns)
        // The one light marks what needs a charger first.
        val first = shown.filterNot { it.charging }.minByOrNull { it.level }
        label("Batteries", if (cells.size > shown.size) "${cells.size - shown.size} more" else null)

        val width = (right - LightKit.MARGIN) / columns
        fun centre(i: Int) = LightKit.MARGIN + width * (i + 0.5f)
        val nameAt = baseline
        val levelAt = nameAt - capHeight(type(18f)) - 16f
        val room = picture(0f).apply { bottom = levelAt - capHeight(type(34f)) - 14f }
        val radius = min(47f, min(room.height() / 2f - 4f, width / 2f - 20f))
        shown.forEachIndexed { i, cell ->
            val x = centre(i)
            if (radius > 18f) {
                val y = room.centerY()
                ring(x, y, radius, cell.level / 100f, head = if (cell === first) 5.5f else 0f, glow = 52f)
                val scale = min(1f, radius / 40f)
                c.save()
                c.scale(scale, scale, x, y)
                icon(cell.icon, x, y)
                c.restore()
            }
            text("${cell.level}%", x, levelAt, 34f, width - 12f, align = Paint.Align.CENTER)
            text(clipped(cell.name, 18f, width - 12f, TextRole.SMALL), x, nameAt, 18f, width - 12f, soft, align = Paint.Align.CENTER)
        }
        // The columns no accessory fills say why, once.
        val free = columns - shown.size
        if (free > 0 && cells.size == 1) {
            val x = LightKit.MARGIN + width + width * free / 2f
            val allowed = Access.BLUETOOTH.granted(s.context)
            val room2 = width * free - 24f
            text(if (allowed) "No accessory" else "Accessories", x, room.centerY(), 27f, room2, align = Paint.Align.CENTER)
            text(if (allowed) "reports a battery" else "Tap to allow", x, room.centerY() + type(27f) + 6f, 18f, room2, soft, align = Paint.Align.CENTER)
        }
    }

    private fun icon(kind: DeviceKind) = when (kind) {
        DeviceKind.EARBUDS -> Icon.EARBUDS
        DeviceKind.WATCH -> Icon.WATCH
        DeviceKind.KEYBOARD -> Icon.KEYBOARD
        DeviceKind.PEN -> Icon.PEN
        DeviceKind.GAMEPAD -> Icon.GAMEPAD
        DeviceKind.MOUSE -> Icon.MOUSE
        DeviceKind.OTHER -> Icon.OTHER
    }
}

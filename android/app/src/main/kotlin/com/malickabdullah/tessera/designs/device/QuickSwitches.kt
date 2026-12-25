package com.malickabdullah.tessera.designs.device

import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import com.malickabdullah.tessera.data.Ringer
import com.malickabdullah.tessera.designs.light.Icon
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.icon
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.WidgetAction
import kotlin.math.min

/**
 * The phone's switches and how they stand. An app may flip only the torch
 * itself; the others open the system's own control.
 */
object QuickSwitches : LightDesign() {
    override val id = "device.switches_light"
    override val category = Category.DEVICE
    override val name = "Quick switches"
    override val blurb = "Torch on a tap, and Wi-Fi, Bluetooth and sound one tap from their controls."
    override val sizes = listOf(SizeClass.WIDE)

    override fun liveKey(scene: SceneInputs) = scene.data.switches.toString()

    private class Switch(val icon: Icon, val name: String, val state: String, val on: Boolean, val action: android.app.PendingIntent)

    override fun LightKit.draw() {
        val now = s.data.switches
        val context = s.context
        val switches = listOfNotNull(
            Switch(Icon.WIFI, "Wi-Fi", onOff(now.wifi), now.wifi, WidgetAction.open(context, WidgetAction.WIFI_PAGE)),
            now.bluetooth?.let { Switch(Icon.BLUETOOTH, "Bluetooth", onOff(it), it, WidgetAction.open(context, Settings.ACTION_BLUETOOTH_SETTINGS)) },
            now.torch?.let { Switch(Icon.TORCH, "Torch", onOff(it), it, WidgetAction.intent(context, WidgetAction.Kind.TORCH)) },
            Switch(Icon.BELL, "Silent", now.ringer.label, now.ringer != Ringer.RING, WidgetAction.open(context, WidgetAction.SOUND_PAGE)),
        )
        label("Switches")
        val width = (right - LightKit.MARGIN) / switches.size
        val stateAt = baseline
        val nameAt = stateAt - capHeight(type(18f)) - 12f
        val room = picture(0f).apply { bottom = nameAt - capHeight(type(LightKit.SMALL)) - 14f }
        val radius = min(46f, min(room.height() / 2f, width / 2f - 10f))
        switches.forEachIndexed { i, switch ->
            val x = LightKit.MARGIN + width * (i + 0.5f)
            val y = room.centerY()
            if (radius > 14f) {
                if (switch.on) {
                    glow(x, y, radius * 2.25f, 0.8f)
                    disc(x, y, radius)
                } else {
                    dot(x, y, radius, palette.shade)
                }
                val scale = min(1f, radius / 34f)
                c.save()
                c.scale(scale, scale, x, y)
                icon(switch.icon, x, y, if (switch.on) tone.on else soft)
                c.restore()
            }
            text(switch.name, x, nameAt, LightKit.SMALL, width - 8f, if (switch.on) ink else soft, align = Paint.Align.CENTER)
            text(switch.state, x, stateAt, 18f, width - 8f, soft, align = Paint.Align.CENTER)
            tap(RectF(x - width / 2f, room.top, x + width / 2f, h), switch.action, "${switch.name}, ${switch.state}")
        }
    }

    private fun onOff(on: Boolean) = if (on) "On" else "Off"
}

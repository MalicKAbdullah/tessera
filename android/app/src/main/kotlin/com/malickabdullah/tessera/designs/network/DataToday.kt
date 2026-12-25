package com.malickabdullah.tessera.designs.network

import com.malickabdullah.tessera.data.HourUsage
import com.malickabdullah.tessera.designs.device.DeviceKit
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.hourFormatToggle

/** Data used today, hour by hour, counted by Tessera from the phone's byte counters. */
object DataToday : LightDesign() {
    override val id = "network.today_light"
    override val category = Category.NETWORK
    override val name = "Data today"
    override val blurb = "Data used hour by hour today, with no permission to grant."
    override val sizes = listOf(SizeClass.SMALL)
    private val countToggle = Toggle.Choice("count", "Count", listOf("mobile" to "Mobile data", "all" to "All data"), "mobile")
    override val options = listOf(countToggle, hourFormatToggle)
    override val signals = setOf(Signal.NETWORK)

    private fun bytes(s: SceneInputs, hour: HourUsage) = if (s.choice(countToggle.key) == "all") hour.bytes else hour.mobileBytes

    override fun liveKey(scene: SceneInputs): String {
        val today = scene.data.dataUsage?.on(scene.now.toLocalDate()) ?: return "none"
        return "${scene.now.toLocalDate()}|${scene.now.hour}|${DeviceKit.bytes(today.sumOf { bytes(scene, it) })}"
    }

    override fun LightKit.draw() {
        val usage = s.data.dataUsage ?: return notice("Data today", "This phone does not count its data", "Nothing to show")
        val day = s.now.toLocalDate()
        val hours = usage.on(day)
        label("Data today")
        val room = picture()
        if (room.height() > 40f) {
            val byHour = hours.associate { it.start.hour to bytes(s, it) }
            val most = byHour.values.maxOrNull()?.takeIf { it > 0 }?.toFloat()
            bars((0..23).map { if (most == null) 0f else (byHour[it] ?: 0L) / most }, room.left, room.bottom, room.width(), room.height()) { hour ->
                when {
                    hour > s.now.hour -> LightKit.Bar.UNLIT
                    hour == s.now.hour -> LightKit.Bar.NOW
                    else -> LightKit.Bar.LIT
                }
            }
        }
        val (number, unit) = DeviceKit.bytesParts(hours.sumOf { bytes(s, it) })
        val since = if (usage.covers(day, s.now.zone)) null else "since ${time(usage.since.atZone(s.now.zone).toLocalTime())}"
        value(number, unit, since ?: if (s.choice(countToggle.key) == "all") "in all" else "mobile")
    }
}

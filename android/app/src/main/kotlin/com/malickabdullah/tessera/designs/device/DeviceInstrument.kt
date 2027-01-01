package com.malickabdullah.tessera.designs.device

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.provider.Settings
import com.malickabdullah.tessera.data.Ringer
import com.malickabdullah.tessera.designs.figure
import com.malickabdullah.tessera.designs.instrument.Extra
import com.malickabdullah.tessera.designs.instrument.InstrumentDesign
import com.malickabdullah.tessera.designs.instrument.InstrumentKit
import com.malickabdullah.tessera.designs.instrument.reading
import com.malickabdullah.tessera.designs.resting
import com.malickabdullah.tessera.designs.shows
import com.malickabdullah.tessera.designs.spent
import com.malickabdullah.tessera.designs.title
import com.malickabdullah.tessera.designs.wheel
import com.malickabdullah.tessera.designs.wheelSize
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Control
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Toggle
import com.malickabdullah.tessera.engine.WidgetAction
import com.malickabdullah.tessera.engine.mix
import java.time.Duration
import com.malickabdullah.tessera.engine.Format
import kotlin.math.min

/** [text] at the end of the title line, where the tile is wide enough for it beside [title]. */
private fun InstrumentKit.total(text: String, card: RectF, title: String) {
    val room = card.width() - 56f - width(title, type(27f))
    if (width(text, type(20f)) <= room) text(text, card.right - 22f, card.top + 36f, 23f, room, soft, align = Paint.Align.RIGHT)
}

/** The storage as one ruled bar of used and free; with usage access, used split by what takes it. */
object StorageBarInstrument : InstrumentDesign() {
    override val id = "device.storage_instrument"
    override val category = Category.DEVICE
    override val name = "Storage rule"
    override val blurb = "What is free, and what takes the rest."
    override val sizes = listOf(SizeClass.SMALL)
    private val breakdown = Toggle.Switch("breakdown", "Breakdown", default = true, access = Access.USAGE)
    override val options = listOf(breakdown, Extra.total)

    override fun liveKey(scene: SceneInputs) = DeviceKit.storageKey(scene)

    override fun InstrumentKit.draw() {
        val storage = s.data.storage
        val (number, unit) = DeviceKit.bytesParts(storage.freeBytes)
        if (oneRow) return reading(number, if (shows(Extra.total)) "Storage of ${DeviceKit.bytes(storage.totalBytes)}" else "Storage", "$unit free")
        val card = card()
        val parts = if (!shows(breakdown)) {
            emptyList()
        } else {
            s.data.storageShares?.let {
                listOf("Apps" to it.apps, "Photos" to it.photos, "Videos" to it.videos, "Audio" to it.audio)
                    .filter { part -> part.second > 0 }.sortedByDescending { part -> part.second }.take(2)
            }.orEmpty()
        }
        val top = title(card, "Storage")
        val left = card.left + 22f
        val right = card.right - 22f
        val base = card.bottom - 20f
        if (shows(Extra.total)) {
            total("of ${DeviceKit.bytes(storage.totalBytes)}", card, "Storage")
        }
        val size = if (parts.isEmpty()) 66f else 56f
        figure(number, "$unit free", left, base, size, right - left, centred = false)
        var floor = base - capHeight(type(size), 100) - 16f

        val shades = listOf(accent, mix(accent, ink, 0.5f))
        parts.reversed().forEachIndexed { i, (name, bytes) ->
            val shade = shades[parts.lastIndex - i]
            dot(left + 8f, floor - capHeight(type(24f)) / 2f, 8f, shade)
            val used = text(DeviceKit.bytes(bytes), right, floor, 24f, 120f, align = Paint.Align.RIGHT)
            text(name, left + 26f, floor, 24f, right - left - used - 40f, soft)
            floor -= capHeight(type(24f)) + 12f
        }

        // The bar takes the height the lines leave, up to a slab.
        val height = min(84f, floor - top - 20f)
        val bar = RectF(left, top, right, top + height)
        flat(bar, palette.well, 12f)
        c.save()
        c.clipPath(Path().apply { addRoundRect(bar, 12f, 12f, Path.Direction.CW) })
        val total = storage.totalBytes.toFloat()
        var x = bar.left
        fun fill(bytes: Long, color: Int) {
            val end = x + bar.width() * bytes / total
            flat(RectF(x, bar.top, end, bar.bottom), color, 0f)
            x = end
        }
        parts.forEachIndexed { i, (_, bytes) -> fill(bytes, shades[i]) }
        // Whatever no named part accounts for, the system's own files among it.
        fill((storage.usedBytes - parts.sumOf { it.second }).coerceAtLeast(0), if (parts.isEmpty()) accent else palette.mute)
        c.restore()
        for (i in 0..16) {
            val at = bar.left + bar.width() * i / 16f
            line(at, bar.bottom + 7f, at, bar.bottom + if (i % 4 == 0) 18f else 12f, 2f, if (i % 4 == 0) ink else palette.mute)
        }
    }
}

/** A memory module: of its eight chips, those in use are filled. */
object MemoryModuleInstrument : InstrumentDesign() {
    override val id = "device.memory_instrument"
    override val category = Category.DEVICE
    override val name = "Memory module"
    override val blurb = "How much of the phone's memory is in use."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.total)

    override fun liveKey(scene: SceneInputs) = DeviceKit.memoryKey(scene)

    override fun InstrumentKit.draw() {
        val memory = s.data.memory
        val (number, unit) = DeviceKit.bytesParts(memory.availableBytes)
        val title = if (memory.lowMemory) "Memory is low" else "Memory"
        if (oneRow) {
            return reading(number, if (shows(Extra.total) && !memory.lowMemory) "Memory of ${DeviceKit.bytes(memory.totalBytes)}" else title, "$unit free")
        }
        val card = card()
        val top = title(card, title)
        val left = card.left + 22f
        val right = card.right - 22f
        val base = card.bottom - 22f
        if (shows(Extra.total)) {
            total("of ${DeviceKit.bytes(memory.totalBytes)}", card, "Memory")
        }
        figure(number, "$unit free", left, base, 66f, right - left, centred = false)

        val board = RectF(card.left + 16f, top + 2f, card.right - 16f, base - capHeight(type(66f), 100) - 24f)
        val solid = if (palette.dark) palette.tileBottom else palette.solid
        flat(board, solid, 12f)
        // Gold-finger contacts with the key notch that fits a module one way round.
        val contacts = board.bottom - 4f
        var x = board.left + 14f
        while (x < board.right - 16f) {
            if (x !in board.centerX() - 34f..board.centerX() - 14f) flat(RectF(x, contacts - 8f, x + 7f, contacts + 8f), palette.mute, 2f)
            x += 14f
        }
        val used = (1f - memory.availableBytes / memory.totalBytes.toFloat()) * 8f
        val gap = 10f
        val chipW = (board.width() - 24f - 3 * gap) / 4f
        val chipH = (board.height() - 34f - gap) / 2f
        for (i in 0 until 8) {
            val chip = RectF(0f, 0f, chipW, chipH).apply {
                offset(board.left + 12f + (i % 4) * (chipW + gap), board.top + 12f + (i / 4) * (chipH + gap))
            }
            flat(chip, mix(solid, -1, 0.18f), 7f)
            val share = (used - i).coerceIn(0f, 1f)
            if (share > 0f) {
                c.save()
                c.clipRect(chip.left, chip.bottom - chip.height() * share, chip.right, chip.bottom)
                flat(chip, accent, 7f)
                c.restore()
            }
        }
    }
}

/** An hour counter's drums: how long the phone has been running since it restarted. */
object UptimeCounterInstrument : InstrumentDesign() {
    override val id = "device.uptime_instrument"
    override val category = Category.DEVICE
    override val name = "Running counter"
    override val blurb = "How long since this phone last restarted."
    override val settled = setOf(Control.ACCENT)
    override val sizes = listOf(SizeClass.SMALL)
    override val formats = setOf(Format.DATE)
    override val options = listOf(Extra.restarted)

    override fun liveKey(scene: SceneInputs) = "${scene.data.uptimeMs / 60_000 / if (scene.data.uptimeMs < 3_600_000 * 24) 1 else 60}"

    override fun InstrumentKit.draw() {
        val up = Duration.ofMillis(s.data.uptimeMs)
        val days = up.toDays() > 0
        val since = if (shows(Extra.restarted)) {
            val at = s.now.minus(up)
            "Restarted " + if (at.toLocalDate() == s.now.toLocalDate()) "today" else s.date(at)
        } else {
            null
        }
        if (oneRow) return reading(if (days) "${up.toDays()}d ${up.toHours() % 24}h" else spent(up.toMinutes().toInt()), since ?: "Since restart")
        val card = card()
        val top = title(card, "Since restart", Paint.Align.CENTER)
        val values = if (days) up.toDays() to up.toHours() % 24 else up.toHours() to up.toMinutes() % 60
        val names = if (days) "days" to "hours" else "hours" to "minutes"
        var base = card.bottom - 20f
        if (since != null) {
            text(since, card.centerX(), base, 25f, card.width() - 40f, soft, align = Paint.Align.CENTER)
            base -= capHeight(type(25f)) + 20f
        }
        val labelBase = base
        val bottom = labelBase - capHeight(type(27f)) - 14f
        val height = min(150f, bottom - top - 6f)
        val drumTop = (top + bottom - height) / 2f
        val width = 54f
        listOf(Triple(values.first, names.first, card.centerX() - width - 14f), Triple(values.second, names.second, card.centerX() + width + 14f))
            .forEach { (value, unit, centre) ->
                val digits = "%02d".format(value)
                val step = min(width, (card.width() / 2f - 24f) / digits.length)
                val size = wheelSize(step, height)
                digits.forEachIndexed { i, digit ->
                    val x = centre + (i - (digits.length - 1) / 2f) * (step + 4f)
                    wheel(RectF(x - step / 2f, drumTop, x + step / 2f, drumTop + height), digit.toString(), size)
                }
                text(unit, centre, labelBase, 27f, card.width() / 2f - 20f, soft, align = Paint.Align.CENTER)
            }
    }
}

/**
 * Four keys that show how the phone's switches stand; a lit key is on. An app
 * may flip only the torch itself; the others open the system's own control.
 */
object SwitchKeysInstrument : InstrumentDesign() {
    override val id = "device.keys_instrument"
    override val category = Category.DEVICE
    override val name = "Switch keys"
    override val blurb = "Torch on a tap; Wi-Fi, Bluetooth and sound one tap from their controls."
    override val sizes = listOf(SizeClass.WIDE)
    override val options = listOf(Extra.label, Extra.state)

    override fun liveKey(scene: SceneInputs) = scene.data.switches.toString()

    private class Key(val glyph: String, val name: String, val state: String, val on: Boolean, val action: android.app.PendingIntent)

    override fun InstrumentKit.draw() {
        val now = s.data.switches
        val context = s.context
        fun onOff(on: Boolean) = if (on) "On" else "Off"
        val keys = listOfNotNull(
            Key("wifi", "Wi-Fi", onOff(now.wifi), now.wifi, WidgetAction.open(context, WidgetAction.WIFI_PAGE)),
            now.bluetooth?.let { Key("bluetooth", "Bluetooth", onOff(it), it, WidgetAction.open(context, Settings.ACTION_BLUETOOTH_SETTINGS)) },
            now.torch?.let { Key("torch", "Torch", onOff(it), it, WidgetAction.intent(context, WidgetAction.Kind.TORCH)) },
            Key("bell", "Silent", now.ringer.label, now.ringer != Ringer.RING, WidgetAction.open(context, WidgetAction.SOUND_PAGE)),
        )
        val edge = InstrumentKit.EDGE
        val area = RectF(edge, edge, w - edge, h - edge)
        // One row gives the keys the height of the title and the states; a lit key says it is on.
        val named = shows(Extra.label) && !oneRow
        val top = if (named) title(area, "Switches") else area.top
        val state = shows(Extra.state) && !oneRow
        val gap = 16f
        val width = (area.width() - gap * (keys.size - 1)) / keys.size
        val nameRise = capHeight(type(28f)) + 16f
        val stateRise = if (state) capHeight(type(24f)) + 12f else 0f
        val height = min(width * 1.2f, area.bottom - top - nameRise - stateRise - 8f)
        // Keys, names and states stand as one block in the room below the title.
        val keyTop = (top + area.bottom - height - nameRise - stateRise) / 2f
        keys.forEachIndexed { i, key ->
            val x = area.left + i * (width + gap) + width / 2f
            val cap = RectF(x - width / 2f, keyTop, x + width / 2f, keyTop + height)
            face(cap, if (key.on) accent else palette.face)
            glyph(key.glyph, x, cap.centerY(), min(1.9f, min(height, width) / 96f), if (key.on) onAccent else ink)
            text(key.name, x, cap.bottom + nameRise, 28f, width, ink, align = Paint.Align.CENTER)
            if (state) text(key.state, x, cap.bottom + nameRise + stateRise, 24f, width, soft, align = Paint.Align.CENTER)
            tap(RectF(cap.left, cap.top, cap.right, h), key.action, "${key.name}, ${key.state}")
        }
    }

    private fun InstrumentKit.glyph(kind: String, x: Float, y: Float, scale: Float, color: Int) {
        c.save()
        c.scale(scale, scale, x, y)
        when (kind) {
            "wifi" -> {
                for (r in listOf(18f, 34f)) arc(x, y + 20f, r, InstrumentKit.TAU * 0.625f, InstrumentKit.TAU * 0.25f, 9f, color)
                dot(x, y + 20f, 7f, color)
            }
            "bluetooth" -> {
                val points = listOf(-18f to -18f, 18f to 16f, 0f to 34f, 0f to -34f, 18f to -16f, -18f to 18f)
                points.zipWithNext().forEach { (a, b) -> line(x + a.first, y + a.second, x + b.first, y + b.second, 8f, color) }
            }
            "torch" -> {
                path(
                    Path().apply {
                        moveTo(x - 19f, y - 30f); lineTo(x + 19f, y - 30f); lineTo(x + 11f, y - 8f)
                        lineTo(x + 11f, y + 32f); lineTo(x - 11f, y + 32f); lineTo(x - 11f, y - 8f); close()
                    },
                    color,
                )
            }
            else -> {
                path(
                    Path().apply {
                        moveTo(x - 30f, y + 16f); quadTo(x - 20f, y + 8f, x - 20f, y - 6f)
                        arcTo(RectF(x - 20f, y - 28f, x + 20f, y + 12f), 180f, 180f)
                        quadTo(x + 20f, y + 8f, x + 30f, y + 16f); close()
                    },
                    color,
                )
                dot(x, y - 30f, 5f, color)
                dot(x, y + 26f, 8f, color)
            }
        }
        c.restore()
    }
}

/** A torch that throws its beam while the flashlight is on; a tap flips it. */
object FlashlightInstrument : InstrumentDesign() {
    override val id = "device.torch_instrument"
    override val takesEveryTap = true
    override val category = Category.DEVICE
    override val name = "Flashlight"
    override val blurb = "Tap the torch to light the phone's flash, tap again to put it out."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(Extra.label)

    override fun liveKey(scene: SceneInputs) = "${scene.data.switches.torch}"

    override fun InstrumentKit.draw() {
        val on = s.data.switches.torch ?: return resting("No flashlight") { area -> torch(area.centerX(), area.top, area.bottom, false) }
        tap(RectF(0f, 0f, w, h), WidgetAction.intent(s.context, WidgetAction.Kind.TORCH), if (on) "Flashlight off" else "Flashlight on")
        val title = if (shows(Extra.label)) "Flashlight" else null
        if (oneRow) return reading(if (on) "On" else "Off", title, color = if (on) accentPrint else ink)
        val card = card()
        val top = title(card, title, Paint.Align.CENTER)
        val base = card.bottom - 20f
        figure(if (on) "On" else "Off", null, card.centerX(), base, 52f, card.width() - 40f)
        val bottom = base - capHeight(type(52f), 100) - 14f
        val x = card.centerX()
        torch(x, top, bottom, on)
    }

    private fun InstrumentKit.torch(x: Float, top: Float, bottom: Float, on: Boolean) {
        // The torch takes the whole height when there is no beam to make room for.
        val head = if (on) top + (bottom - top) * 0.28f else top + 10f
        val neck = head + 44f
        if (on) {
            path(
                Path().apply { moveTo(x - 58f, head); lineTo(x - 112f, top); lineTo(x + 112f, top); lineTo(x + 58f, head); close() },
                accent and 0xFFFFFF or (0x66 shl 24),
            )
        }
        val body = if (palette.dark) palette.mute else palette.solid
        path(Path().apply { moveTo(x - 66f, head); lineTo(x + 66f, head); lineTo(x + 38f, neck); lineTo(x - 38f, neck); close() }, body)
        flat(RectF(x - 38f, neck - 4f, x + 38f, bottom), body, 14f)
        flat(RectF(x - 66f, head - 10f, x + 66f, head + 7f), if (on) accent else palette.well, 7f)
        val slot = RectF(x - 14f, neck + 6f, x + 14f, bottom - 10f)
        flat(slot, palette.well)
        val knob = min(18f, slot.height() / 3f)
        disc(x, if (on) slot.top + knob else slot.bottom - knob, knob, if (on) accent else knobColor)
    }
}

package com.malickabdullah.tessera.designs.usage

import android.graphics.LinearGradient
import android.graphics.RectF
import android.graphics.Shader
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.designs.light.art
import com.malickabdullah.tessera.designs.light.mix
import com.malickabdullah.tessera.designs.light.rounded
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.hourFormatToggle
import com.malickabdullah.tessera.engine.withAlpha

/** How many notifications arrived today and how many still wait, as a small stack of cards. */
object NotificationsLight : LightDesign() {
    override val id = "usage.notifications_light"
    override val category = Category.USAGE
    override val name = "Notifications"
    override val blurb = "How many arrived today and how many wait, never what they say."
    override val sizes = listOf(SizeClass.SMALL)
    override val options = listOf(hourFormatToggle)
    override val signals = setOf(Signal.NOTIFICATIONS)
    override val access = Access.NOTIFICATION_ACCESS

    override fun liveKey(scene: SceneInputs) =
        scene.data.notifications?.let { "${scene.now.toLocalDate()}|${it.count}|${it.waiting}" } ?: "none"

    override fun LightKit.draw() {
        val day = s.data.notifications ?: return if (Access.NOTIFICATION_ACCESS.granted(s.context)) {
            notice("Notifications", "Nothing counted yet", "Counting runs while this is placed")
        } else {
            notice("Notifications", "Notification access is off", "Tap to allow it")
        }
        val since = day.since.atZone(s.now.zone)
        val whole = since.toLocalTime().toSecondOfDay() < 60
        val from = time(since.toLocalTime())
        label("Notifications", if (whole) null else aside("Notifications", "since $from", from))
        value("${day.count}", "today", "${day.waiting} waiting")
        art(picture(), 130f, 220f) {
            // Back to front; only as many cards as there are waiting, up to three.
            val cards = day.waiting.coerceIn(1, 3)
            for (i in cards - 1 downTo 0) {
                val strength = if (day.waiting == 0) 0.3f else 1f - i * 0.32f
                val width = 208f - i * 30f
                val top = -5f - i * 22f + (cards - 1) * 11f - 16f
                val card = rounded(RectF(-width / 2, top, width / 2, top + 54), 14f)
                if (i == 0 && day.waiting > 0) glow(0f, top + 20, 150f, 0.75f, 1.2f, 0.7f)
                val face = mix(palette.tileTop, tone.glow, (if (palette.dark) 0.12f else 0.08f) + 0.1f * strength)
                fill(card, LinearGradient(0f, top, 0f, top + 54, face, face, Shader.TileMode.CLAMP))
                stroke(card, 1.4f, withAlpha(tone.core, 0.7f * strength))
                if (i == 0) {
                    dot(-78f, top + 27, 8f, if (day.waiting > 0) tone.head else palette.mute)
                    line(-58f, top + 20, 20f, top + 20, 4f, withAlpha(ink, 0.8f))
                    line(-58f, top + 35, 56f, top + 35, 4f, withAlpha(ink, 0.3f))
                }
            }
        }
    }
}

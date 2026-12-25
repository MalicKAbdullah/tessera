package com.malickabdullah.tessera.designs.network

import android.graphics.Paint
import android.graphics.RectF
import com.malickabdullah.tessera.data.NetworkState
import com.malickabdullah.tessera.data.Transport
import com.malickabdullah.tessera.designs.light.LightDesign
import com.malickabdullah.tessera.designs.light.LightKit
import com.malickabdullah.tessera.designs.light.art
import com.malickabdullah.tessera.designs.light.aside
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.SceneInputs
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.withAlpha
import android.graphics.Path

/** The Wi-Fi fan, lit as far as the signal reaches. The network's name is not shown: reading it takes location access. */
object WifiSignal : LightDesign() {
    override val id = "network.wifi_light"
    override val category = Category.NETWORK
    override val name = "Wi-Fi signal"
    override val blurb = "How strong your Wi-Fi is, without asking where you are."
    override val sizes = listOf(SizeClass.SMALL)
    override val signals = setOf(Signal.NETWORK)

    private val WORDS = listOf("Very weak", "Weak", "Fair", "Good", "Excellent")

    override fun liveKey(scene: SceneInputs) = scene.data.network.let { "${it.transport}|${it.wifiBars}|${it.wifiMbps}|${it.wifiMhz}" }

    /** The band and link speed, or as much of them as fits beside [word]. */
    private fun LightKit.detail(word: String, network: NetworkState): String? {
        val speed = network.wifiMbps?.let { "$it Mbps" }
        val band = network.wifiMhz?.let(::band)
        val both = if (band != null && speed != null) "$band, $speed" else null
        return aside(word, *listOfNotNull(both, speed, band).toTypedArray())
    }

    /** The name of the radio band a channel's frequency lies in. */
    private fun band(mhz: Int) = when (mhz) {
        in 2400..2500 -> "2.4 GHz"
        in 4900..5924 -> "5 GHz"
        in 5925..7125 -> "6 GHz"
        in 57_000..71_000 -> "60 GHz"
        else -> null
    }

    override fun LightKit.draw() {
        val network = s.data.network
        val bars = network.wifiBars
        label("Wi-Fi")
        val room = picture(LightKit.SMALL)
        art(room, 116f, 200f) {
            val base = 52f
            if (bars != null) glow(0f, base, 150f, 0.7f)
            listOf(34f, 64f, 94f).forEachIndexed { i, r ->
                val arc = Path().apply { addArc(RectF(-r, base - r, r, base + r), -136.8f, 93.6f) }
                // Two bars light the first arc, four light all three.
                val lit = bars != null && bars >= i + 2
                stroke(arc, 9f, if (lit) withAlpha(tone.core, 1f - 0.14f * i) else palette.line)
            }
            dot(0f, base, 9f, if (bars != null) tone.head else palette.mute)
        }
        when {
            bars != null -> foot(WORDS[bars], detail(WORDS[bars], network))
            network.transport == Transport.NONE -> foot("Offline")
            network.transport == Transport.WIFI -> foot("Connected")
            else -> foot(listOf("Not on Wi-Fi"), network.transport.label)
        }
    }
}

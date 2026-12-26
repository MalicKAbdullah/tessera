package com.malickabdullah.tessera.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.TrafficStats
import android.os.Build
import android.os.SystemClock

/** Traffic in bits per second. */
data class Speed(val down: Long, val up: Long)

/** The last [SpeedMeter.WINDOW] readings, oldest first; empty until two counter readings can be compared. */
data class SpeedState(val history: List<Speed>) {
    val now: Speed? get() = history.lastOrNull()
}

/** The running [SpeedMeter]'s readings, or null while nothing measures: a speed is only shown while it is being measured. */
object SpeedSource : DataSource<SpeedState?> {
    @Volatile
    var state: SpeedState? = null

    override fun read(context: Context): SpeedState? = state
}

/** Turns the phone's byte counters into speeds. Reading them takes no permission and causes no traffic. */
class SpeedMeter(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var last: Reading? = null
    private var history = emptyList<Speed>()

    private class Reading(val source: String?, val rx: Long, val tx: Long, val atMs: Long)

    fun measure(): SpeedState {
        val reading = read()
        val before = last
        last = reading
        // Counters of two different networks cannot be compared.
        if (before != null && before.source == reading.source && reading.atMs > before.atMs) {
            val ms = reading.atMs - before.atMs
            val speed = Speed((reading.rx - before.rx) * 8000 / ms, (reading.tx - before.tx) * 8000 / ms)
            history = (history + speed).takeLast(WINDOW)
        }
        return SpeedState(history)
    }

    /** Forgets every reading, so that the next speed does not average over the time between. */
    fun reset(): SpeedState {
        last = null
        history = emptyList()
        return SpeedState(history)
    }

    /**
     * From Android 12 the counters of the network in use alone, so that a
     * VPN's traffic is not counted again on the network that carries it.
     */
    private fun read(): Reading {
        val at = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val name = connectivity.getLinkProperties(connectivity.activeNetwork)?.interfaceName ?: return Reading(null, 0, 0, at)
            return Reading(name, TrafficStats.getRxBytes(name), TrafficStats.getTxBytes(name), at)
        }
        return Reading("all", TrafficStats.getTotalRxBytes(), TrafficStats.getTotalTxBytes(), at)
    }

    companion object {
        const val WINDOW = 15
    }
}

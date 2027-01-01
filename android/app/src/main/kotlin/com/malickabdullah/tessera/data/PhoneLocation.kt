package com.malickabdullah.tessera.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import com.malickabdullah.tessera.engine.Engine

/**
 * Where the phone is, from the platform alone and only coarsely. Read when the
 * user asks, and when the app is opened while its place is the phone's; never
 * by a worker or a widget.
 */
object PhoneLocation {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

    private const val TIMEOUT_MS = 30_000L

    /** A forecast does not change over the way travelled in this time. */
    private const val RECENT_NS = 10 * 60 * 1_000_000_000L

    fun granted(context: Context) = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager(context).isLocationEnabled
    } else {
        @Suppress("DEPRECATION")
        (Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF) != Settings.Secure.LOCATION_MODE_OFF)
    }

    private fun manager(context: Context) = context.getSystemService(LocationManager::class.java)

    /**
     * The sources that may answer, GPS among them only when [searching]: it is
     * the one that works without a location service on the phone, and the one
     * that costs battery.
     */
    private fun providers(context: Context, searching: Boolean): List<String> {
        val on = manager(context).getProviders(true)
        // Before Android 12 the GPS provider needs the precise permission, which Tessera does not ask for.
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return buildList {
            if (modern) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (modern && searching) add(LocationManager.GPS_PROVIDER)
        }.filter { it in on }
    }

    /** Where the phone last was by any source, if that is recent enough to be where it is. */
    @SuppressLint("MissingPermission")
    private fun known(context: Context): Location? = providers(context, searching = true)
        .mapNotNull { manager(context).getLastKnownLocation(it) }
        .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < RECENT_NS }
        .maxByOrNull { it.elapsedRealtimeNanos }

    /**
     * Where the phone is, on the main thread: what it knows already, or the
     * first answer of every source asked at once. Null when none came in time.
     * Only with [granted] access.
     */
    fun read(context: Context, searching: Boolean, done: (Location?) -> Unit) {
        known(context)?.let { return done(it) }
        val providers = providers(context, searching)
        if (providers.isEmpty()) return done(null)
        val main = Handler(Looper.getMainLooper())
        val cancels = mutableListOf<() -> Unit>()
        var waiting = providers.size
        var answered = false
        val finish = { location: Location? ->
            if (!answered) {
                answered = true
                main.removeCallbacksAndMessages(null)
                cancels.forEach { it() }
                done(location)
            }
        }
        main.postDelayed({ finish(null) }, TIMEOUT_MS)
        // Posted, so that every source has been asked before any answer counts.
        providers.forEach { provider ->
            cancels += ask(context, provider) { location -> main.post { if (location != null || --waiting == 0) finish(location) } }
        }
    }

    /** One fix from [provider], null if it gives up; returns how to stop asking. */
    @SuppressLint("MissingPermission")
    private fun ask(context: Context, provider: String, answer: (Location?) -> Unit): () -> Unit {
        val manager = manager(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            manager.getCurrentLocation(provider, signal, context.mainExecutor) { answer(it) }
            return signal::cancel
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = answer(location)

            // Abstract before Android 11, and called by it.
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = answer(null)
        }
        @Suppress("DEPRECATION")
        manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        return { manager.removeUpdates(listener) }
    }

    /** With the app opened: its place moves with the phone, if it is the phone's and access is still there. */
    fun follow(context: Context) {
        val app = context.applicationContext
        Engine.inBackground {
            if (AppPlace.get(app)?.fromPhone != true || !granted(app) || !enabled(app)) return@inBackground
            Handler(Looper.getMainLooper()).post {
                read(app, searching = false) { fix -> if (fix != null) Engine.inBackground { AppPlace.follow(app, fix.latitude, fix.longitude) } }
            }
        }
    }
}

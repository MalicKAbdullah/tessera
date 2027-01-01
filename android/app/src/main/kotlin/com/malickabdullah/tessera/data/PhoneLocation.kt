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
import android.provider.Settings
import com.malickabdullah.tessera.engine.Engine

/**
 * Where the phone is, from the platform alone and only coarsely. Read when the
 * user asks, and when the app is opened while its place is the phone's; never
 * by a worker or a widget.
 */
object PhoneLocation {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

    private const val TIMEOUT_MS = 20_000L

    fun granted(context: Context) = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager(context).isLocationEnabled
    } else {
        @Suppress("DEPRECATION")
        (Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF) != Settings.Secure.LOCATION_MODE_OFF)
    }

    private fun manager(context: Context) = context.getSystemService(LocationManager::class.java)

    private fun provider(context: Context): String? {
        val on = manager(context).getProviders(true)
        // Before Android 12 the GPS provider needs the precise permission, which Tessera does not ask for.
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return when {
            modern && LocationManager.FUSED_PROVIDER in on -> LocationManager.FUSED_PROVIDER
            LocationManager.NETWORK_PROVIDER in on -> LocationManager.NETWORK_PROVIDER
            modern && LocationManager.GPS_PROVIDER in on -> LocationManager.GPS_PROVIDER
            else -> null
        }
    }

    /** One fix, on the main thread; null when none came in time. Only with [granted] access. */
    @SuppressLint("MissingPermission")
    fun read(context: Context, done: (Location?) -> Unit) {
        val provider = provider(context) ?: return done(null)
        val manager = manager(context)
        val main = Handler(Looper.getMainLooper())
        var answered = false
        var cancel = {}
        val answer = { location: Location? ->
            if (!answered) {
                answered = true
                main.removeCallbacksAndMessages(null)
                cancel()
                done(location)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val signal = CancellationSignal()
            cancel = { signal.cancel() }
            manager.getCurrentLocation(provider, signal, context.mainExecutor) { answer(it) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = answer(location)

                // Abstract before Android 11, and called by it.
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

                override fun onProviderEnabled(provider: String) = Unit

                override fun onProviderDisabled(provider: String) = answer(null)
            }
            cancel = { manager.removeUpdates(listener) }
            @Suppress("DEPRECATION")
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }
        main.postDelayed({ answer(null) }, TIMEOUT_MS)
    }

    /** With the app opened: its place moves with the phone, if it is the phone's and access is still there. */
    fun follow(context: Context) {
        val app = context.applicationContext
        Engine.inBackground {
            if (AppPlace.get(app)?.fromPhone != true || !granted(app) || !enabled(app)) return@inBackground
            Handler(Looper.getMainLooper()).post {
                read(app) { fix -> if (fix != null) Engine.inBackground { AppPlace.follow(app, fix.latitude, fix.longitude) } }
            }
        }
    }
}

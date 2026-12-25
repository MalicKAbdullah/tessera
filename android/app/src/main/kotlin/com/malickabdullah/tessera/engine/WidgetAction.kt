package com.malickabdullah.tessera.engine

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import com.malickabdullah.tessera.data.MarkStore
import com.malickabdullah.tessera.data.MediaSource
import com.malickabdullah.tessera.data.SwitchSource
import java.time.LocalDate

/** What a tap on part of a widget does without opening the app. */
class WidgetAction : BroadcastReceiver() {
    enum class Kind { TORCH, PLAY_PAUSE, NEXT, PREVIOUS, HABIT, DRINK, UNDRINK }

    override fun onReceive(context: Context, intent: Intent) {
        val data = checkNotNull(intent.data)
        when (Kind.valueOf(data.authority!!)) {
            Kind.TORCH -> torch(context)
            Kind.PLAY_PAUSE -> MediaSource.controller(context)?.let {
                val controls = it.transportControls
                if (MediaSource.read(context)?.track?.playing == true) controls.pause() else controls.play()
            }
            Kind.NEXT -> MediaSource.controller(context)?.transportControls?.skipToNext()
            Kind.PREVIOUS -> MediaSource.controller(context)?.transportControls?.skipToPrevious()
            Kind.HABIT -> marked(context) { MarkStore.toggle(context, data.lastPathSegment!!, LocalDate.now()) }
            Kind.DRINK -> marked(context) { MarkStore.drink(context, LocalDate.now(), 1) }
            Kind.UNDRINK -> marked(context) { MarkStore.drink(context, LocalDate.now(), -1) }
        }
    }

    private fun marked(context: Context, change: () -> Unit) {
        change()
        Engine.refresh(context, Signal.MARKS)
    }

    private fun torch(context: Context) {
        val camera = SwitchSource.torchCamera(context) ?: return
        val on = SwitchSource.read(context).torch == true
        try {
            context.getSystemService(CameraManager::class.java).setTorchMode(camera, !on)
        } catch (e: CameraAccessException) {
            // Another app holds the camera; the switch stays as it is.
            Log.w("TesseraTorch", "Torch is not available", e)
        }
        Engine.renderAll(context)
    }

    companion object {
        fun intent(context: Context, kind: Kind, argument: String = ""): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, WidgetAction::class.java).setData(Uri.parse("tessera-action://${kind.name}/$argument")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** A system settings page or panel, for a switch an app may not flip itself. */
        fun open(context: Context, action: String): PendingIntent = PendingIntent.getActivity(
            context, action.hashCode(), Intent(action), PendingIntent.FLAG_IMMUTABLE,
        )

        val WIFI_PAGE: String
            get() = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
        val SOUND_PAGE: String
            get() = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
    }
}

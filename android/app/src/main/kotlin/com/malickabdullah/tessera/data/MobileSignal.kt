package com.malickabdullah.tessera.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager

/** The mobile signal as the status bar counts it, 0 to 4, and the network's name; neither needs a permission. */
data class MobileSignal(val hasSim: Boolean, val level: Int?, val carrier: String?)

object MobileSignalSource : DataSource<MobileSignal?> {
    /** Null on a device without a mobile radio, and before Android 9, which reports no level on request. */
    override fun read(context: Context): MobileSignal? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return null
        val phone = context.getSystemService(TelephonyManager::class.java)
        if (phone.simState != TelephonyManager.SIM_STATE_READY) return MobileSignal(false, null, null)
        // The system holds no reading while the radio is off, as in flight mode.
        return MobileSignal(true, phone.signalStrength?.level, phone.networkOperatorName.takeIf { it.isNotBlank() })
    }
}

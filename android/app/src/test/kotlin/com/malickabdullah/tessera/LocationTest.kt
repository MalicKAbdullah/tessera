package com.malickabdullah.tessera

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.PhoneLocation
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

/** "Use my location", from the permission question to the answer the app gets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val locations get() = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val activity = Robolectric.buildActivity(MainActivity::class.java).get()
    private lateinit var channel: EngineChannel
    private var answer: Map<*, *>? = null

    private val messenger = object : BinaryMessenger {
        override fun send(channel: String, message: ByteBuffer?) = Unit

        override fun send(channel: String, message: ByteBuffer?, callback: BinaryMessenger.BinaryReply?) = Unit

        override fun setMessageHandler(channel: String, handler: BinaryMessenger.BinaryMessageHandler?) = Unit
    }

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
        shadowOf(locations).setLocationEnabled(true)
        shadowOf(locations).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        channel = EngineChannel(activity, messenger)
    }

    private fun ask() {
        answer = null
        channel.onMethodCall(
            MethodCall("locate", mapOf("name" to "Home")),
            object : MethodChannel.Result {
                override fun success(result: Any?) {
                    answer = result as Map<*, *>
                }

                override fun error(code: String, message: String?, details: Any?) = throw AssertionError(message)

                override fun notImplemented() = throw AssertionError("locate is not answered")
            },
        )
    }

    private fun allow() = shadowOf(context).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun refuse(willAskAgain: Boolean) {
        ask()
        assertNull("the system asks first", answer)
        shadowOf(context.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION, willAskAgain)
        channel.onLocationAnswered()
    }

    @Test
    fun `a refusal the system will ask about again is denied`() {
        refuse(willAskAgain = true)
        assertEquals("denied", answer!!["status"])
    }

    @Test
    fun `a refusal for good is blocked`() {
        refuse(willAskAgain = false)
        assertEquals("blocked", answer!!["status"])
    }

    @Test
    fun `location switched off is said so`() {
        allow()
        shadowOf(locations).setLocationEnabled(false)
        ask()
        assertEquals("off", answer!!["status"])
    }

    @Test
    fun `no fix in time gives up`() {
        allow()
        ask()
        assertNull(answer)
        shadowOf(Looper.getMainLooper()).idleFor(31, TimeUnit.SECONDS)
        assertEquals("noFix", answer!!["status"])
    }

    private fun fix(provider: String, latitude: Double, ageMinutes: Long = 0) = Location(provider).apply {
        this.latitude = latitude
        longitude = 74.34
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - TimeUnit.MINUTES.toNanos(ageMinutes)
    }

    private fun found() = City.parse(JSONObject(answer!!["city"] as String)).latitude

    @Test
    fun `a phone without a location service answers by GPS`() {
        allow()
        shadowOf(locations).setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        shadowOf(locations).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        ask()
        shadowOf(locations).simulateLocation(fix(LocationManager.GPS_PROVIDER, 31.55))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(31.55, found(), 0.0)
    }

    @Test
    fun `where the phone was a moment ago needs no search`() {
        allow()
        shadowOf(locations).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix(LocationManager.NETWORK_PROVIDER, 31.55, ageMinutes = 5))
        ask()
        assertEquals(31.55, found(), 0.0)
    }

    @Test
    fun `where the phone was an hour ago is not where it is`() {
        allow()
        SystemClock.setCurrentTimeMillis(TimeUnit.HOURS.toMillis(5))
        shadowOf(locations).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix(LocationManager.NETWORK_PROVIDER, 31.55, ageMinutes = 60))
        ask()
        assertNull(answer)
    }

    @Test
    fun `opening the app never starts GPS`() {
        allow()
        shadowOf(locations).setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)
        shadowOf(locations).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        var answers = 0
        PhoneLocation.read(context, searching = false) { assertNull(it); answers++ }
        assertEquals("answered at once, with nothing asked", 1, answers)
    }

    @Test
    fun `a fix comes back rounded, named and marked as the phone's`() {
        allow()
        ask()
        shadowOf(locations).simulateLocation(
            Location(LocationManager.NETWORK_PROVIDER).apply {
                latitude = 31.54972
                longitude = 74.34361
                time = System.currentTimeMillis()
            },
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("found", answer!!["status"])
        val city = City.parse(JSONObject(answer!!["city"] as String))
        assertEquals(City.ofPhone("Home", 31.55, 74.34), city)
    }
}

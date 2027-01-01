package com.malickabdullah.tessera

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.malickabdullah.tessera.data.AirSource
import com.malickabdullah.tessera.data.AppPlace
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.ContentOwner
import com.malickabdullah.tessera.data.ContentStore
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.WeatherSource
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.security.Vault
import com.malickabdullah.tessera.widgets.WeatherSmallWidget
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app's place: where it comes from after an update, who follows it, and how it moves with the phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class PlaceTest {
    private val context: Context = ApplicationProvider.getApplicationContext<Application>()
    private val manager get() = AppWidgetManager.getInstance(context)
    private var nextId = 1

    private val lahore = City("Lahore", "Punjab, Pakistan", 31.558, 74.35071, "Asia/Karachi")
    private val porto = City("Porto", "Porto, Portugal", 41.14961, -8.61099, "Europe/Lisbon")

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
    }

    private fun place(provider: Class<out AppWidgetProvider> = WeatherSmallWidget::class.java): Int {
        val id = nextId++
        shadowOf(manager).putWidgetInfo(id, AppWidgetProviderInfo().apply { this.provider = ComponentName(context, provider) })
        return id
    }

    /** A content document as v0.9.0 wrote it: a city with no word of the phone. */
    private fun stored(doc: String, city: City?) {
        val written = city?.let { """{"name":"${it.name}","region":"${it.region}","latitude":${it.latitude},"longitude":${it.longitude},"zone":"${it.zoneName}"}""" }
        Vault.writeText(
            context,
            doc,
            """{"note":"","noteAuthor":"","countdownTitle":"","countdownDate":null,"countdownStart":null,"events":[],"checklist":[],""" +
                """"city":$written,"ownQuotes":false,"quotes":[],"album":{"photos":[],"caption":""}}""",
        )
    }

    private fun widget(city: City?): Int = place().also { stored("contents/$it", city) }

    private fun own(id: Int) = ContentStore.read(context, ContentOwner.widget(id)).content.city

    private fun shown(id: Int) = Data(context).of(ContentStore.read(context, ContentOwner.widget(id))).content.city

    private val draft get() = ContentStore.read(context, ContentOwner.draft(ContentKind.CITY)).content.city

    @Test
    fun `the city kept for the next widget becomes the app's place and no widget moves`() {
        val same = widget(lahore)
        val other = widget(porto)
        val none = widget(null)
        stored("contents/draft.city", lahore)

        assertEquals(lahore, AppPlace.get(context))

        assertNull(own(same))
        assertEquals(porto, own(other))
        assertNull(own(none))
        assertEquals(listOf(lahore, porto, lahore), listOf(same, other, none).map(::shown))
        assertNull(draft)
    }

    @Test
    fun `an interrupted hand-over finishes the next time`() {
        val same = widget(lahore)
        val other = widget(porto)
        stored("contents/draft.city", lahore)
        // Stopped right after the place was written.
        Vault.writeText(context, AppPlace.DOC, lahore.toJson().toString())

        assertEquals(lahore, AppPlace.get(context))
        assertNull(own(same))
        assertEquals(porto, own(other))
        assertNull(draft)
    }

    @Test
    fun `it runs once`() {
        stored("contents/draft.city", lahore)
        AppPlace.get(context)
        val later = widget(lahore)
        assertEquals(lahore, AppPlace.get(context))
        assertEquals("a city chosen afterwards is the widget's own", lahore, own(later))
    }

    @Test
    fun `with no city kept there is no app place and widgets keep theirs`() {
        val id = widget(porto)
        assertNull(AppPlace.get(context))
        assertEquals(porto, own(id))
    }

    @Test
    fun `a city still with the app is taken when it arrives`() {
        val prefs = context.getSharedPreferences(Instances.PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("widgets.settled", true).putBoolean("content.awaits.typed", true).commit()
        assertTrue(Instances.awaitsTyped(context))
        assertNull(AppPlace.get(context))

        stored("contents/draft.city", lahore)
        prefs.edit().remove("content.awaits.typed").commit()

        assertEquals(lahore, AppPlace.get(context))
    }

    @Test
    fun `its forecasts are kept, and fetched while a widget follows it`() {
        AppPlace.set(context, lahore)
        listOf(WeatherSource.doc(lahore), AirSource.doc(lahore), WeatherSource.doc(porto)).forEach { Vault.writeText(context, it, "{}") }

        ContentStore.sweep(context)

        assertEquals("{}", Vault.readText(context, WeatherSource.doc(lahore)))
        assertEquals("{}", Vault.readText(context, AirSource.doc(lahore)))
        assertNull(Vault.readText(context, WeatherSource.doc(porto)))

        assertEquals(emptyList<City>(), Engine.cities(context, Signal.WEATHER))
        widget(null)
        assertEquals(listOf(lahore), Engine.cities(context, Signal.WEATHER))
    }

    @Test
    fun `the phone's place is rounded to about a kilometre`() {
        val here = City.ofPhone("My location", 31.54972, -74.34361)
        assertEquals(31.55 to -74.34, here.latitude to here.longitude)
        assertTrue(here.fromPhone)
        assertEquals(-33.87, City.ofPhone("", -33.8688, 0.0).latitude, 0.0)
        assertEquals(here, City.parse(JSONObject(here.toJson().toString())))
    }

    @Test
    fun `a city saved by an earlier version reads as picked`() {
        stored("contents/draft.city", lahore)
        assertEquals(false, draft!!.fromPhone)
    }

    private fun documents() = File(context.filesDir, "vault").walk().filter { it.isFile }.associate { it.path to it.readBytes().toList() }

    @Test
    fun `a read that did not move writes nothing`() {
        AppPlace.set(context, City.ofPhone("Home", 31.55, 74.34))
        val before = documents()

        AppPlace.follow(context, 31.5512, 74.3388)
        assertEquals(before, documents())

        AppPlace.follow(context, 31.62, 74.34)
        assertEquals(City.ofPhone("Home", 31.62, 74.34), AppPlace.get(context))
    }

    @Test
    fun `a picked place never moves with the phone`() {
        AppPlace.set(context, porto)
        AppPlace.follow(context, 31.55, 74.34)
        assertEquals(porto, AppPlace.get(context))
    }
}

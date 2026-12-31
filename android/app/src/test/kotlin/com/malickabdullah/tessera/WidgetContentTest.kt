package com.malickabdullah.tessera

import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.Content
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.ContentOwner
import com.malickabdullah.tessera.data.ContentStore
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.Photo
import com.malickabdullah.tessera.data.PhotoAlbum
import com.malickabdullah.tessera.data.PhotoStore
import com.malickabdullah.tessera.data.SharedContent
import com.malickabdullah.tessera.data.WeatherFetch
import com.malickabdullah.tessera.data.WeatherSource
import com.malickabdullah.tessera.data.WidgetContent
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.PinReceiver
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.engine.TapChoice
import com.malickabdullah.tessera.engine.TickReceiver
import com.malickabdullah.tessera.security.Vault
import com.malickabdullah.tessera.widgets.CountdownSmallWidget
import com.malickabdullah.tessera.widgets.NoteSmallWidget
import com.malickabdullah.tessera.widgets.PhotoSmallWidget
import com.malickabdullah.tessera.widgets.SkySmallWidget
import com.malickabdullah.tessera.widgets.WeatherSmallWidget
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.crypto.AEADBadTagException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Content belongs to the widget it was given to, also after an update from a version that shared it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class WidgetContentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager get() = AppWidgetManager.getInstance(context)
    private var nextId = 1
    private val berlin = City("Berlin", "Germany", 52.52, 13.405, "Europe/Berlin")
    private val lahore = City("Lahore", "Pakistan", 31.558, 74.351, "Asia/Karachi")

    /** What v0.5.0 stored in its one shared document. */
    private val typed = Content.EMPTY.copy(
        note = "Buy milk", noteAuthor = "Me", countdownTitle = "Lisbon",
        countdownDate = LocalDate.of(2027, 1, 20), countdownStart = LocalDate.of(2026, 11, 14), city = berlin,
    )
    private val album = PhotoAlbum(listOf(Photo("p1", 3, 4, LocalDate.of(2026, 8, 1))), "Summer")

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
    }

    private fun place(provider: Class<out AppWidgetProvider>): Int {
        val id = nextId++
        shadowOf(manager).putWidgetInfo(id, AppWidgetProviderInfo().apply { this.provider = ComponentName(context, provider) })
        return id
    }

    private fun installedAt(first: Long, last: Long) {
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).apply {
            firstInstallTime = first
            lastUpdateTime = last
        }
    }

    private fun seedV050() {
        installedAt(1_000, 2_000)
        Vault.writeText(context, SharedContent.CONTENT, typed.toJson().toString().replace("2027-01-20", "2027-01-20T00:00:00.000"))
        Vault.writeText(context, SharedContent.ALBUM, album.toJson().toString())
        Vault.write(context, PhotoStore.photoName("p1"), byteArrayOf(1, 2, 3))
        Vault.writeText(
            context, SharedContent.WEATHER,
            JSONObject().put("city", berlin.key).put("version", WeatherSource.CACHE_VERSION).put("fetchedAt", System.currentTimeMillis()).toString(),
        )
    }

    private fun of(id: Int) = ContentStore.read(context, ContentOwner.widget(id))

    private fun give(id: Int, content: Content) = ContentStore.write(context, ContentOwner.widget(id), WidgetContent.EMPTY.copy(content = content))

    @Test
    fun afterAnUpdateEveryPlacedWidgetHasACopyOfWhatItShowed() {
        val notes = listOf(place(NoteSmallWidget::class.java), place(NoteSmallWidget::class.java))
        val weather = place(WeatherSmallWidget::class.java)
        val countdown = place(CountdownSmallWidget::class.java)
        val photo = place(PhotoSmallWidget::class.java)
        seedV050()

        Instances.settleExisting(context)
        ContentStore.sweep(context)

        notes.forEach {
            assertEquals("Buy milk" to "Me", of(it).content.note to of(it).content.noteAuthor)
            assertEquals("classic design kept", "note", Instances.get(context, it)!!.designId.substringBefore('.'))
        }
        assertEquals(berlin, Data(context).of(of(weather)).content.city)
        assertFalse("its forecast came along", WeatherFetch.isStale(context, berlin))
        assertEquals(typed.countdownDate, of(countdown).content.countdownDate)
        assertEquals(typed.countdownStart, of(countdown).content.countdownStart)
        assertEquals("Lisbon", of(countdown).content.countdownTitle)
        assertEquals(album, of(photo).photos)
        assertTrue(Vault.exists(context, PhotoStore.photoName("p1")))
        SharedContent.DOCS.forEach { assertFalse(it, Vault.exists(context, it)) }

        give(notes[0], typed.copy(note = "Eggs"))
        assertEquals("Buy milk", of(notes[1]).content.note)
    }

    @Test
    fun contentNoWidgetShowedWaitsForTheNextOne() {
        val note = place(NoteSmallWidget::class.java)
        seedV050()
        Instances.settleExisting(context)
        assertEquals(album, ContentStore.read(context, ContentOwner.draft(ContentKind.PHOTOS)).photos)
        assertEquals(berlin, ContentStore.read(context, ContentOwner.draft(ContentKind.CITY)).content.city)
        assertEquals(WidgetContent.EMPTY, ContentStore.read(context, ContentOwner.draft(ContentKind.NOTE)))
        assertEquals("a widget holds only its own kind", null, of(note).content.city)
    }

    @Test
    fun aWidgetNobodyFilledInKeepsTheWordsItShowed() {
        val note = place(NoteSmallWidget::class.java)
        installedAt(1_000, 2_000)
        Instances.settleExisting(context)
        assertEquals("Less, but better.", of(note).content.note)

        // v0.1 content, which only the app itself knew.
        Instances.settleTyped(context, typed)
        assertEquals("Buy milk", of(note).content.note)
        Instances.settleTyped(context, typed.copy(note = "Again"))
        assertEquals("handed over once", "Buy milk", of(note).content.note)
    }

    @Test
    fun aFreshInstallStartsWithNothingFilledIn() {
        installedAt(1_000, 1_000)
        val note = place(NoteSmallWidget::class.java)
        Instances.settleExisting(context)
        assertEquals(WidgetContent.EMPTY, of(note))
    }

    @Test
    fun twoWeatherWidgetsFollowTwoCities() {
        installedAt(1_000, 1_000)
        val first = place(WeatherSmallWidget::class.java)
        val second = place(WeatherSmallWidget::class.java)
        give(first, Content.EMPTY.copy(city = berlin))
        give(second, Content.EMPTY.copy(city = lahore))
        assertEquals(listOf(berlin, lahore), Engine.cities(context, Signal.WEATHER))

        Engine.renderAll(context)
        assertTrue(Instances.lastKey(context, first) != Instances.lastKey(context, second))
    }

    @Test
    fun aPhotoIsDeletedWithTheLastWidgetThatShowsIt() {
        val photos = listOf(place(PhotoSmallWidget::class.java), place(PhotoSmallWidget::class.java))
        seedV050()
        Instances.settleExisting(context)
        Instances.remove(context, photos[0])
        assertTrue(Vault.exists(context, PhotoStore.photoName("p1")))
        Instances.remove(context, photos[1])
        assertFalse(Vault.exists(context, PhotoStore.photoName("p1")))
    }

    @Test
    fun aPinnedWidgetTakesItsContentAndTheNextStartsEmpty() {
        installedAt(1_000, 1_000)
        val draft = ContentOwner.draft(ContentKind.NOTE)
        val mine = WidgetContent.EMPTY.copy(content = Content.EMPTY.copy(note = "Rent"))
        ContentStore.write(context, draft, mine)
        val waiting = ContentOwner.pin(7)
        ContentStore.write(context, waiting, mine)
        val id = place(NoteSmallWidget::class.java)
        val design = Registry.design("note.classic")
        PinReceiver().onReceive(
            context as Application,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(PinReceiver.EXTRA_DESIGN, design.id)
                .putExtra(PinReceiver.EXTRA_STYLE, design.defaults.toJson().toString())
                .putExtra(PinReceiver.EXTRA_CONTENT, "7")
                .putExtra(PinReceiver.EXTRA_TAP, TapChoice.Page("battery").toJson().toString()),
        )
        assertEquals("Rent", of(id).content.note)
        assertEquals(TapChoice.Page("battery"), Instances.get(context, id)!!.tap)
        assertEquals(WidgetContent.EMPTY, ContentStore.read(context, draft))
        assertFalse(Vault.exists(context, waiting.doc))
    }

    @Test
    fun whatAPinNeverPlacedKeptIsSwept() {
        val waiting = ContentOwner.pin(8)
        ContentStore.write(context, waiting, WidgetContent.SAMPLE)
        ContentStore.sweep(context)
        assertFalse(Vault.exists(context, waiting.doc))
    }

    private fun damage(doc: String, bytes: ByteArray) =
        File(context.filesDir, "vault/engine/$doc").apply { parentFile!!.mkdirs() }.writeBytes(bytes)

    private fun fetches() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("tessera.weather.now").get()

    @Test
    fun aDamagedForecastIsForgottenAndAskedForAgain() {
        val weather = place(WeatherSmallWidget::class.java)
        give(weather, WidgetContent.SAMPLE.content.copy(city = berlin))
        // As two writers of one file leave it: other bytes, or none.
        for (damaged in listOf(ByteArray(4_310) { it.toByte() }, ByteArray(0))) {
            WorkManager.getInstance(context).cancelUniqueWork("tessera.weather.now")
            damage(WeatherSource.doc(berlin), damaged)

            TickReceiver().onReceive(context, Intent())

            assertFalse(Vault.exists(context, WeatherSource.doc(berlin)))
            assertTrue("a new one is asked for", fetches().any { !it.state.isFinished })
            assertEquals("the widget keeps its city", berlin, of(weather).content.city)
        }
    }

    @Test
    fun aForecastDamagedBeforeTheUpdateDoesNotStopIt() {
        val note = place(NoteSmallWidget::class.java)
        val weather = place(WeatherSmallWidget::class.java)
        seedV050()
        damage(SharedContent.WEATHER, ByteArray(4_310) { it.toByte() })

        Instances.settleExisting(context)

        assertEquals("Buy milk", of(note).content.note)
        assertEquals(berlin, of(weather).content.city)
        assertTrue(WeatherFetch.isStale(context, berlin))
    }

    @Test
    fun aDamagedNoteIsNeverDeleted() {
        val note = place(NoteSmallWidget::class.java)
        val doc = ContentOwner.widget(note).doc
        damage(doc, ByteArray(200) { it.toByte() })
        assertThrows(AEADBadTagException::class.java) { of(note) }
        Engine.renderAll(context)
        assertTrue(Vault.exists(context, doc))
    }

    @Test
    fun aCityKeepsItsTimeZoneAndOneSavedWithoutItStillLoads() {
        assertEquals(berlin, City.parse(JSONObject(berlin.toJson().toString())))
        val old = JSONObject("""{"name":"Berlin","region":"Germany","latitude":52.52,"longitude":13.405}""")
        assertEquals(berlin.copy(zoneName = null), City.parse(old))
    }

    @Test
    fun aTimeZoneThisPhoneDoesNotKnowIsKeptAndStopsNothing() {
        val sun = place(SkySmallWidget::class.java)
        val content = WidgetContent.SAMPLE.content.copy(city = berlin.copy(zoneName = "Europe/Not_Yet_Known"))
        give(sun, content)

        assertEquals(content.city, of(sun).content.city)
        assertEquals(null, of(sun).content.city!!.zone)
        TickReceiver().onReceive(context, Intent())
        val design = Registry.design("sky.window_instrument")
        val (bitmap, scene) = Renderer.draw(context, design, design.defaults, 170f, 170f, 1f, ZonedDateTime.now(), Data(context).of(of(sun)), Long.MAX_VALUE)
        bitmap.recycle()
        assertTrue("${scene.texts.map { it.text }}", scene.texts.any { it.text == "A system update may add it" })

        ContentStore.write(context, ContentOwner.widget(sun), of(sun))
        assertEquals("Europe/Not_Yet_Known", of(sun).content.city!!.zoneName)
        assertEquals("Europe/Not_Yet_Known", content.toJson().getJSONObject("city").getString("zone"))
    }
}

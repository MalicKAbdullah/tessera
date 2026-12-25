package com.malickabdullah.tessera

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.malickabdullah.tessera.data.DataUsage
import com.malickabdullah.tessera.engine.Binding
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.LightChoice
import com.malickabdullah.tessera.engine.LiveService
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.Slots
import com.malickabdullah.tessera.engine.liveToggle
import com.malickabdullah.tessera.security.Vault
import com.malickabdullah.tessera.visual.Shots.with
import com.malickabdullah.tessera.widgets.BatterySmallWidget
import com.malickabdullah.tessera.widgets.ClockSmallWidget
import com.malickabdullah.tessera.widgets.NetworkSmallWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager

/** What a placed widget is bound to, across updates and changes of the collection's light. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class PlacedWidgetsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager get() = AppWidgetManager.getInstance(context)
    private var nextId = 1

    @Before
    fun setUp() {
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 64))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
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

    private fun shows(id: Int) = Engine.resolve(context, id, Slots.forWidget(manager, id))

    @Test
    fun aWidgetPlacedBeforeTheUpdateKeepsItsClassicDesign() {
        installedAt(1_000, 2_000)
        val before = place(BatterySmallWidget::class.java)
        Engine.restore(context)
        assertEquals("battery.cell", shows(before).designId)
        assertFalse("nobody chose it", shows(before).chosen)

        val after = place(BatterySmallWidget::class.java)
        assertEquals("battery.light", shows(after).designId)
        assertEquals("battery.cell", shows(before).designId)
    }

    @Test
    fun aFreshInstallStartsWithOneLightEvenAfterALaterUpdate() {
        installedAt(1_000, 1_000)
        Engine.restore(context)
        installedAt(1_000, 2_000)
        assertEquals("clock.light", shows(place(ClockSmallWidget::class.java)).designId)
    }

    @Test
    fun aNewGlowChangesOnlyWidgetsThatWoreTheLastOne() {
        installedAt(first = 1_000, last = 1_000)
        val follows = place(BatterySmallWidget::class.java)
        val own = place(BatterySmallWidget::class.java)
        val light = Registry.design("battery.light")
        Instances.put(context, own, Binding(light.id, light.defaults.copy(glow = 0.4f)))

        LightChoice.setGlow(context, 0f)

        assertEquals(0f, shows(follows).style.glow)
        assertEquals(0.4f, shows(own).style.glow)
        assertEquals("a new widget starts with it", 0f, shows(place(ClockSmallWidget::class.java)).style.glow)
    }

    @Test
    fun aStyleStoredBeforeTheGlowSettingKeepsTheDesignedGlow() {
        val stored = Registry.design("battery.light").defaults.toJson().apply { remove("glow") }
        assertEquals(Style.GLOW, Style.parse(stored).glow)
    }

    @Test
    fun aNewLightRecoloursOnlyWidgetsThatWoreTheLastOne() {
        installedAt(1_000, 1_000)
        val follows = place(ClockSmallWidget::class.java)
        val own = place(BatterySmallWidget::class.java)
        val classic = place(BatterySmallWidget::class.java)
        val light = Registry.design("battery.light")
        val old = Registry.design("battery.cell")
        Instances.put(context, own, Binding(light.id, light.defaults.copy(accent = 0xFF112233.toInt())))
        Instances.put(context, classic, Binding(old.id, old.defaults.copy(accent = LightChoice.get(context))))
        Engine.renderAll(context)

        LightChoice.set(context, 0xFF3AA0FF.toInt())

        assertEquals(0xFF3AA0FF.toInt(), shows(follows).style.accent)
        assertEquals(0xFF112233.toInt(), shows(own).style.accent)
        assertEquals(light.defaults.accent, shows(classic).style.accent)
        assertEquals("a new widget starts in the light", 0xFF3AA0FF.toInt(), shows(place(ClockSmallWidget::class.java)).style.accent)
    }

    @Test
    fun aClockIsRedrawnAsTheMinuteTurnsWithoutWakingThePhone() {
        installedAt(1_000, 1_000)
        place(ClockSmallWidget::class.java)
        Engine.renderAll(context)
        val alarm = shadowOf(context.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()!!
        assertEquals(0, alarm.triggerAtMs % 60_000)
        assertEquals("exact", 0L, alarm.windowLengthMs)
        assertEquals(AlarmManager.RTC, alarm.type)
    }

    @Test
    fun theLiveServiceStartsOnlyForAWidgetSwitchedToLive() {
        installedAt(1_000, 1_000)
        LiveService.onAppOpened()
        val app = shadowOf(context as Application)
        val id = place(NetworkSmallWidget::class.java)
        Engine.renderAll(context)
        assertNull(app.peekNextStartedService())

        val speed = Registry.design("network.speed")
        Instances.put(context, id, Binding(speed.id, speed.defaults.with(liveToggle.key, true)))
        Engine.onPlacementChanged(context)
        assertEquals(LiveService::class.java.name, app.peekNextStartedService().component!!.className)
    }

    @Test
    fun removingTheLastNetworkWidgetEndsItsCount() {
        installedAt(1_000, 1_000)
        // Robolectric's phone counts no traffic, so the count to end is written here.
        Vault.writeText(context, DataUsage.DOC, "{}")
        val id = place(NetworkSmallWidget::class.java)
        val speed = Registry.design("network.speed")
        Instances.put(context, id, Binding(speed.id, speed.defaults))
        assertTrue(Vault.exists(context, DataUsage.DOC))
        Engine.onPlacementChanged(context)
        assertTrue(Vault.exists(context, DataUsage.DOC))
        Instances.put(context, id, Binding("clock.light", Registry.design("clock.light").defaults))
        Engine.onPlacementChanged(context)
        assertFalse(Vault.exists(context, DataUsage.DOC))
    }

    @Test
    fun everyDesignNamesARealSlotAndEveryCategoryIdIsAsStored() {
        assertEquals(
            listOf("clock", "battery", "calendar", "weather", "countdown", "note", "photo", "sky", "device", "network", "usage", "music", "habits"),
            Category.entries.map { it.id },
        )
        assertTrue(Slots.all.size == 3 * Category.entries.size)
    }
}

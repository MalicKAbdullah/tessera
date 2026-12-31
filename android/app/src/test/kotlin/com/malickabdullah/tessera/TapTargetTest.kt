package com.malickabdullah.tessera

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.provider.AlarmClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.TapChoice
import com.malickabdullah.tessera.engine.TapTargets
import com.malickabdullah.tessera.engine.WidgetAction
import com.malickabdullah.tessera.engine.WidgetTap
import com.malickabdullah.tessera.security.Vault
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.Fixed
import com.malickabdullah.tessera.visual.FixedData
import com.malickabdullah.tessera.visual.ScreenshotEnv
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a tap on a placed widget opens, beyond its own tap zones. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class TapTargetTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val packages get() = shadowOf(context.packageManager)

    @Before
    fun setUp() = ScreenshotEnv.apply(context)

    private fun install(name: String, action: String, category: String, permission: String? = null): ComponentName {
        val component = ComponentName(name, "$name.Main")
        packages.addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = component.packageName
                this.name = component.className
                exported = true
                this.permission = permission
            },
        )
        packages.addIntentFilterForActivity(component, IntentFilter(action).apply { addCategory(category) })
        return component
    }

    private fun page(action: String, permission: String? = null) = install("system.${action.substringAfterLast('.')}", action, Intent.CATEGORY_DEFAULT, permission)

    private fun app(name: String) = install(name, Intent.ACTION_MAIN, Intent.CATEGORY_LAUNCHER)

    private fun tap(id: Int, choice: TapChoice?) = shadowOf(TapTargets.pendingIntent(context, id, choice, Fixed.now))

    private fun assertOpensEditor(id: Int, choice: TapChoice?) {
        val intent = tap(id, choice).savedIntent
        assertEquals(MainActivity::class.java.name, intent.component!!.className)
        assertEquals(id, WidgetTap.widgetId(intent))
    }

    @Test
    fun aWidgetOfAnyCategoryOpensItsEditorUnlessAskedOtherwise() {
        Category.entries.forEachIndexed { i, category ->
            val id = i + 1
            val design = Registry.designs.first { it.category == category }
            Instances.put(context, id, Instances.default(context, design))
            val tap = Instances.get(context, id)!!.tap
            assertNull(tap)
            assertOpensEditor(id, tap)
        }
    }

    @Test
    fun theBatteryPageIsOfferedAndOpened() {
        page(Intent.ACTION_POWER_USAGE_SUMMARY)
        assertEquals(listOf("battery"), TapTargets.offered(context, Category.BATTERY).map { it.id })

        val tap = tap(5, TapChoice.Page("battery"))
        assertTrue(tap.isActivityIntent)
        assertEquals(5, tap.requestCode)
        assertTrue(tap.flags and PendingIntent.FLAG_IMMUTABLE != 0)
        assertEquals(Intent.ACTION_POWER_USAGE_SUMMARY, tap.savedIntent.action)
        assertTrue(tap.savedIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun aPageNothingAnswersIsNeitherOfferedNorOpened() {
        assertEquals(emptyList<String>(), TapTargets.offered(context, Category.DEVICE).map { it.id })
        assertOpensEditor(5, TapChoice.Page("settings"))
        page(Settings.ACTION_SETTINGS)
        assertEquals(listOf("settings"), TapTargets.offered(context, Category.DEVICE).map { it.id })
    }

    @Test
    fun aPageGuardedByAPermissionTesseraLacksIsNotOffered() {
        page(AlarmClock.ACTION_SHOW_ALARMS, permission = "com.android.alarm.permission.SET_ALARM")
        assertEquals(emptyList<String>(), TapTargets.offered(context, Category.CLOCK).map { it.id })
        assertOpensEditor(5, TapChoice.Page("alarms"))
    }

    @Test
    fun twoWidgetsOpenTwoApps() {
        val maps = app("maps")
        val notes = app("notes")
        val first = tap(1, TapChoice.App(maps))
        val second = tap(2, TapChoice.App(notes))
        assertEquals(maps, first.savedIntent.component)
        assertEquals(notes, second.savedIntent.component)
        assertNotEquals(first.requestCode, second.requestCode)
        assertTrue(first.flags and PendingIntent.FLAG_IMMUTABLE != 0)
    }

    @Test
    fun anUninstalledAppLeavesTheTapOnTheEditor() {
        val maps = app("maps")
        assertEquals(maps, tap(1, TapChoice.App(maps)).savedIntent.component)
        packages.removeActivity(maps)
        assertOpensEditor(1, TapChoice.App(maps))
    }

    @Test
    fun theChoiceIsKeptAcrossDesignsAndStylesAndAnOldBindingHasNone() {
        val dial = Registry.design("clock.dial_instrument")
        val choice = TapChoice.App(ComponentName("maps", "maps.Main"))
        Instances.put(context, 1, Instances.default(context, dial).copy(tap = choice))
        val minimal = Registry.design("clock.minimal")
        Instances.rebind(context, 1, minimal.id, minimal.defaults)
        assertEquals(choice, Instances.get(context, 1)!!.tap)
        assertEquals(minimal.id, Instances.get(context, 1)!!.designId)

        val old = JSONObject().put("design", dial.id).put("style", dial.defaults.toJson())
        Vault.writeText(context, Instances.DOC, JSONObject().put("2", old).toString())
        assertNull(Instances.get(context, 2)!!.tap)
    }

    private fun views(view: View): List<View> = listOf(view) + ((view as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { views(g.getChildAt(it)) } } ?: emptyList())

    @Test
    fun aDesignsOwnTapZonesWinOverTheWidgetsTap() {
        val keys = Registry.design("device.keys_instrument")
        val click = TapTargets.pendingIntent(context, 1, TapChoice.App(app("maps")), Fixed.now)
        val root = Renderer.build(
            context, keys, keys.defaults, 350f, 170f, click, Fixed.now, FixedData(context, DataState.FULL, ScreenshotEnv.photoDir),
        ).apply(context, FrameLayout(context))
        val app = shadowOf(context as Application)

        root.performClick()
        assertEquals("maps", app.nextStartedActivity.component!!.packageName)

        val torch = views(root).single { it.hasOnClickListeners() && it.contentDescription?.startsWith("Torch") == true }
        torch.performClick()
        assertNull(app.nextStartedActivity)
        assertEquals(WidgetAction::class.java.name, app.broadcastIntents.last().component!!.className)
    }

    @Test
    fun aWidgetAskingToBeFilledInOpensItsEditorWhateverTheChoice() {
        val note = Registry.design("note.sticky_instrument")
        val editor = WidgetTap.pendingIntent(context, 1)
        val root = Renderer.build(
            context, note, note.defaults, 170f, 170f, TapTargets.pendingIntent(context, 1, TapChoice.App(app("maps")), Fixed.now), Fixed.now,
            FixedData(context, DataState.EMPTY, ScreenshotEnv.photoDir), editor = editor,
        ).apply(context, FrameLayout(context))
        root.performClick()
        assertEquals(1, WidgetTap.widgetId(shadowOf(context as Application).nextStartedActivity))
    }

    @Test
    fun aNoticeTheEditorCannotSettleKeepsTheUsersTap() {
        val player = Registry.design("music.record_instrument")
        val data = object : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
            override val media = checkNotNull(super.media).copy(track = null)
        }
        val (bitmap, scene) = Renderer.draw(context, player, player.defaults, 350f, 170f, 1f, Fixed.now, data, Long.MAX_VALUE)
        bitmap.recycle()
        assertTrue(scene.texts.any { it.text == "Nothing is playing" })
        assertFalse(scene.needsEditor)
    }

    /** A design says it takes every tap exactly when no point of it is left outside its zones. */
    @Test
    fun onlyTheDesignsThatSaySoTakeEveryTap() {
        val data = FixedData(context, DataState.FULL, ScreenshotEnv.photoDir)
        val wrong = Registry.designs.filter { design ->
            val boxes = design.sizes.map { it.widthDp.toFloat() to it.heightDp.toFloat() } + (179f to 95f) + (391f to 95f)
            val covered = boxes.all { (w, h) ->
                val (bitmap, scene) = Renderer.draw(context, design, design.defaults, w, h, 0.5f, Fixed.now, data, Long.MAX_VALUE)
                bitmap.recycle()
                (1..19).all { x -> (1..19).all { y -> scene.taps.any { it.rect.contains(w * x / 20f, h * y / 20f) } } }
            }
            covered != design.takesEveryTap
        }
        assertEquals(emptyList<String>(), wrong.map { it.id })
    }
}

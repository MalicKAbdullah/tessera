package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.data.Content
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.OwnQuote
import com.malickabdullah.tessera.data.WidgetContent
import com.malickabdullah.tessera.designs.note.Quote
import com.malickabdullah.tessera.designs.note.Quotes
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.SceneInputs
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class OwnQuotesTest {
    private val day = Fixed.today
    private val mine = Content.EMPTY.copy(ownQuotes = true, quotes = listOf(OwnQuote("First", "Ada"), OwnQuote("Second", null), OwnQuote("Third", null)))
    private val designs = listOf("note.daily", "note.typewriter_instrument").map(Registry::design)

    @Test
    fun oneOwnQuoteADayCyclingThroughTheList() {
        val shown = (0L..5L).map { Quotes.shown(mine, day.plusDays(it))!!.text }
        assertEquals(shown.take(3), shown.drop(3))
        assertEquals(setOf("First", "Second", "Third"), shown.toSet())
        assertEquals(Quote("First", "Ada", null), (0L..2L).map { Quotes.shown(mine, day.plusDays(it))!! }.single { it.text == "First" })
    }

    @Test
    fun builtInUnlessChosenAndNothingWhenOwnIsEmpty() {
        assertEquals(Quotes.of(day), Quotes.shown(mine.copy(ownQuotes = false), day))
        assertNull(Quotes.shown(mine.copy(quotes = emptyList()), day))
    }

    @Test
    fun quotesAreStoredAndContentSavedWithoutThemStillLoads() {
        assertEquals(mine, Content.parse(JSONObject(mine.toJson().toString())))
        val old = Content.EMPTY.toJson().apply {
            remove("ownQuotes")
            remove("quotes")
        }
        assertEquals(Content.EMPTY, Content.parse(old))
        val kept = WidgetContent.EMPTY.copy(content = mine).only(ContentKind.NOTE).content
        assertEquals(mine, kept)
    }

    @Test
    fun theShownQuoteIsInTheLiveKeyAndOnTheWidget() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ScreenshotEnv.apply(context)
        fun data(content: Content) = object : FixedData(context, DataState.FULL, ScreenshotEnv.photoDir) {
            override val content = content
        }
        val today = Quotes.shown(mine, day)!!
        val edited = mine.copy(quotes = mine.quotes.map { it.copy(text = "${it.text} again") })
        for (design in designs) {
            fun key(content: Content) = design.liveKey(SceneInputs(context, design, design.defaults, data(content), Fixed.now))
            assertNotEquals(key(mine), key(edited))
            val (bitmap, scene) = Renderer.draw(context, design, design.defaults, 350f, 170f, 1f, Fixed.now, data(mine), Long.MAX_VALUE)
            bitmap.recycle()
            if (scene.texts.isNotEmpty()) assertTrue(scene.texts.any { today.text in it.text })
            assertFalse(scene.needsEditor)
            val (empty, waiting) = Renderer.draw(context, design, design.defaults, 350f, 170f, 1f, Fixed.now, data(mine.copy(quotes = emptyList())), Long.MAX_VALUE)
            empty.recycle()
            assertTrue(design.id, waiting.needsEditor)
        }
    }
}

package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.visual.DataState
import com.malickabdullah.tessera.visual.FixedData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@Config(sdk = [35])
class PhotoFixtureTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `a test that cannot paint fails and leaves no blank photo for the others`() {
        val data = FixedData(ApplicationProvider.getApplicationContext<Context>(), DataState.FULL, folder.root)
        assertThrows(IllegalStateException::class.java) { data.photos }
        assertEquals(emptyList<String>(), folder.root.list()!!.toList())
    }
}

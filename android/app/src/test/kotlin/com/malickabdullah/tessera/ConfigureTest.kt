package com.malickabdullah.tessera

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.engine.Binding
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.WidgetTap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where the launcher's "Edit" on a widget leads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConfigureTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val design = Registry.design("clock.matrix")

    @Test
    fun `a widget being placed gets the gallery`() {
        assertNull(ConfigureActivity.editorOf(context, 5))
        Instances.put(context, 5, Binding(design.id, design.defaults, chosen = false))
        assertNull(ConfigureActivity.editorOf(context, 5))
    }

    @Test
    fun `a widget with a chosen design gets its own editor`() {
        Instances.put(context, 6, Binding(design.id, design.defaults, chosen = true))
        assertEquals(6, WidgetTap.widgetId(ConfigureActivity.editorOf(context, 6)!!))
    }
}

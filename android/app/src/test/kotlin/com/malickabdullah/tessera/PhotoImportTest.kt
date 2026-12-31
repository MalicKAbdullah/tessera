package com.malickabdullah.tessera

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.malickabdullah.tessera.data.PhotoStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoImportTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `no more photos are taken than the album has room for`() {
        val picked = (1..3).map { n ->
            val file = folder.newFile("$n.png")
            file.outputStream().use {
                Bitmap.createBitmap(4 * n, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            Uri.fromFile(file)
        }

        val imported = PhotoStore.import(context, picked, max = 2)

        assertEquals(listOf(4, 8), imported.map { it.width })
    }
}

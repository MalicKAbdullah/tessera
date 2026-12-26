package com.malickabdullah.tessera.engine

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** One static font file: its weight and the font resource. */
data class FontFace(val weight: Int, val font: Int)

data class FontFamilyInfo(val key: String, val label: String, val faces: List<FontFace>)

/**
 * Bundled families. Every family ships static
 * files per weight, so a requested weight snaps to the nearest face — the
 * same rule the Dart weight slider uses, so the editor never shows a weight
 * the widget cannot draw.
 */
object Fonts {
    val families: List<FontFamilyInfo> = fontTable

    private val typefaces = HashMap<Int, Typeface>()

    fun family(key: String): FontFamilyInfo = families.first { it.key == key }

    fun face(key: String, weight: Int): FontFace = family(key).faces.minBy { abs(it.weight - weight) }

    fun typeface(context: Context, key: String, weight: Int): Typeface = typeface(context, face(key, weight))

    fun typeface(context: Context, face: FontFace): Typeface {
        val res = face.font
        return synchronized(typefaces) { typefaces.getOrPut(res) { context.resources.getFont(res) } }
    }

    /** The face a launcher draws a widget's own text views in, including the "bold text" accessibility setting. */
    fun system(context: Context): Typeface {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Typeface.DEFAULT
        val adjustment = context.resources.configuration.fontWeightAdjustment
        if (adjustment == Configuration.FONT_WEIGHT_ADJUSTMENT_UNDEFINED || adjustment == 0) return Typeface.DEFAULT
        return Typeface.create(Typeface.DEFAULT, (Typeface.DEFAULT.weight + adjustment).coerceIn(1, 1000), false)
    }

    fun catalog(): JSONArray = JSONArray(
        families.map { f ->
            JSONObject().put("key", f.key).put("label", f.label).put("weights", JSONArray(f.faces.map { it.weight }))
        },
    )
}

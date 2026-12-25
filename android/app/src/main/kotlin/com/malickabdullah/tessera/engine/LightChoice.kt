package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.designs.light.LightColour
import com.malickabdullah.tessera.security.Vault

/**
 * The one light colour the user picked for the collection. New One Light
 * widgets start in it, and picking another recolours every placed one that
 * still wears it; a widget given its own colour in the editor keeps that.
 */
object LightChoice {
    const val DOC = "light"

    fun get(context: Context): Int = Vault.readText(context, DOC)?.toInt() ?: LightColour.AMBER.argb

    fun set(context: Context, color: Int) {
        val previous = get(context)
        Vault.writeText(context, DOC, "$color")
        Slots.placed(context).forEach { (id, slot) ->
            val binding = Engine.resolve(context, id, slot)
            if (Registry.design(binding.designId).collection == WidgetCollection.LIGHT && binding.style.accent == previous) {
                Instances.put(context, id, binding.copy(style = binding.style.copy(accent = color)))
            }
        }
        Engine.renderAll(context)
        PickerPreviews.sync(context)
    }
}

package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.security.Vault

/**
 * The one colour the user picked for the Instrument collection. New widgets
 * start with it, and picking another recolours every placed one that still
 * wears the last; a widget given its own in the editor keeps that.
 */
object AccentChoice {
    const val DOC = "accent"

    fun get(context: Context): Int = Vault.readText(context, DOC)?.toInt() ?: AccentColour.AMBER.argb

    fun set(context: Context, color: Int) {
        val previous = get(context)
        Vault.writeText(context, DOC, "$color")
        Slots.placed(context).forEach { (id, slot) ->
            val binding = Engine.resolve(context, id, slot)
            if (Registry.design(binding.designId).collection.themed && binding.style.accent == previous) {
                Instances.put(context, id, binding.copy(style = binding.style.copy(accent = color)))
            }
        }
        Engine.renderAll(context)
        PickerPreviews.sync(context)
    }
}

package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.designs.light.LightColour
import com.malickabdullah.tessera.security.Vault

/**
 * The one light colour and glow the user picked for the collection. New One
 * Light widgets start with them, and picking another restyles every placed one
 * that still wears the last; a widget given its own in the editor keeps that.
 */
object LightChoice {
    const val DOC = "light"
    const val GLOW_DOC = "light.glow"

    fun get(context: Context): Int = Vault.readText(context, DOC)?.toInt() ?: LightColour.AMBER.argb

    fun glow(context: Context): Float = Vault.readText(context, GLOW_DOC)?.toFloat() ?: Style.GLOW

    fun set(context: Context, color: Int) {
        val previous = get(context)
        Vault.writeText(context, DOC, "$color")
        restyle(context, { it.accent == previous }) { it.copy(accent = color) }
    }

    fun setGlow(context: Context, glow: Float) {
        val previous = glow(context)
        Vault.writeText(context, GLOW_DOC, "$glow")
        restyle(context, { it.glow == previous }) { it.copy(glow = glow) }
    }

    /** [style] in the collection's light. */
    fun applyTo(context: Context, style: Style): Style = style.copy(accent = get(context), glow = glow(context))

    private fun restyle(context: Context, wears: (Style) -> Boolean, change: (Style) -> Style) {
        Slots.placed(context).forEach { (id, slot) ->
            val binding = Engine.resolve(context, id, slot)
            if (Registry.design(binding.designId).collection == WidgetCollection.LIGHT && wears(binding.style)) {
                Instances.put(context, id, binding.copy(style = change(binding.style)))
            }
        }
        Engine.renderAll(context)
        PickerPreviews.sync(context)
    }
}

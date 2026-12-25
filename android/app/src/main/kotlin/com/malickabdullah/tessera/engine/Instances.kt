package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject

/**
 * The design and style one placed widget (appWidgetId) is bound to.
 * [chosen] is false while that is only the default its slot had when the
 * widget was placed.
 */
data class Binding(val designId: String, val style: Style, val chosen: Boolean = true)

/**
 * Per-appWidgetId bindings. The pin callback, the configure screen and the
 * editor bind a widget to what the user chose; one placed without choosing is
 * bound to its slot's default at its first draw (see [Engine.resolve]), so
 * designs added to the app later never change a widget already placed.
 *
 * Bindings carry what the user chose (photo surfaces included), so they live
 * in the [Vault]. The live keys only record what a render depended on (dates,
 * levels, counts) and stay in plain preferences.
 */
object Instances {
    const val DOC = "instances"
    const val PREFS = "tessera.instances"

    private const val SETTLED = "defaults.settled"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun all(context: Context): JSONObject = Vault.readText(context, DOC)?.let(::JSONObject) ?: JSONObject()

    fun get(context: Context, id: Int): Binding? {
        val json = all(context).optJSONObject("$id") ?: return null
        return Binding(json.getString("design"), Style.parse(json.getJSONObject("style")), chosen = !json.has("default"))
    }

    /** Synchronized: the pin callback, configure screen and editor may bind at once, and each rewrites the whole document. */
    @Synchronized
    fun put(context: Context, id: Int, binding: Binding) {
        Registry.design(binding.designId)
        val json = JSONObject().put("design", binding.designId).put("style", binding.style.toJson())
        if (!binding.chosen) json.put("default", true)
        val all = all(context).put("$id", json)
        Vault.writeText(context, DOC, all.toString())
        prefs(context).edit().remove("k.$id").apply()
    }

    @Synchronized
    fun remove(context: Context, id: Int) {
        val all = all(context)
        if (all.remove("$id") != null) Vault.writeText(context, DOC, all.toString())
        prefs(context).edit().remove("k.$id").apply()
    }

    /** What placed widget [id] shows, binding it to its slot's default if nothing has bound it yet. */
    @Synchronized
    fun settle(context: Context, id: Int, slot: Slot): Binding {
        settleExisting(context)
        return get(context, id) ?: default(context, Registry.defaultFor(slot)).also { put(context, id, it) }
    }

    /**
     * A version without the One Light collection drew an unbound widget as its
     * slot's classic default without storing that. The first run of this one
     * over such an install stores it for every widget already placed.
     */
    @Synchronized
    fun settleExisting(context: Context) {
        if (prefs(context).contains(SETTLED)) return
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (info.firstInstallTime != info.lastUpdateTime) {
            Slots.placed(context).filter { (id, _) -> get(context, id) == null }.forEach { (id, slot) ->
                put(context, id, default(context, Registry.classicDefaultFor(slot)))
            }
        }
        prefs(context).edit().putBoolean(SETTLED, true).apply()
    }

    /** An unchosen binding: [design] as it comes, in the user's light if it is a One Light one. */
    fun default(context: Context, design: WidgetDesign): Binding {
        val style = design.defaults
        val lit = if (design.collection == WidgetCollection.LIGHT) style.copy(accent = LightChoice.get(context)) else style
        return Binding(design.id, lit, chosen = false)
    }

    /** The [WidgetDesign.liveKey] the instance was last drawn with. */
    fun lastKey(context: Context, id: Int): String? = prefs(context).getString("k.$id", null)

    fun setLastKey(context: Context, id: Int, key: String?) {
        prefs(context).edit().putString("k.$id", key).apply()
    }
}

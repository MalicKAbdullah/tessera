package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.data.Content
import com.malickabdullah.tessera.data.ContentOwner
import com.malickabdullah.tessera.data.ContentStore
import com.malickabdullah.tessera.data.SharedContent
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject

/**
 * The design and style one placed widget (appWidgetId) is bound to.
 * [chosen] is false while that is only the default its slot had when the
 * widget was placed. [tap] is null while a tap opens the widget's editor.
 */
data class Binding(val designId: String, val style: Style, val chosen: Boolean = true, val tap: TapChoice? = null)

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

    private const val SETTLED = "widgets.settled"
    private const val AWAITS_TYPED = "content.awaits.typed"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun all(context: Context): JSONObject = Vault.readText(context, DOC)?.let(::JSONObject) ?: JSONObject()

    fun get(context: Context, id: Int): Binding? {
        val json = all(context).optJSONObject("$id") ?: return null
        return Binding(
            json.getString("design"),
            Style.parse(json.getJSONObject("style")),
            chosen = !json.has("default"),
            tap = json.optJSONObject("tap")?.let(TapChoice::parse),
        )
    }

    /** Synchronized: the pin callback, configure screen and editor may bind at once, and each rewrites the whole document. */
    @Synchronized
    fun put(context: Context, id: Int, binding: Binding) {
        Registry.design(binding.designId)
        val json = JSONObject().put("design", binding.designId).put("style", binding.style.toJson())
        if (!binding.chosen) json.put("default", true)
        binding.tap?.let { json.put("tap", it.toJson()) }
        val all = all(context).put("$id", json)
        Vault.writeText(context, DOC, all.toString())
        prefs(context).edit().remove("k.$id").apply()
    }

    /** Binds [id] to another design or style; what its tap opens is its own setting and stays. */
    @Synchronized
    fun rebind(context: Context, id: Int, designId: String, style: Style) = put(context, id, Binding(designId, style, tap = get(context, id)?.tap))

    @Synchronized
    fun remove(context: Context, id: Int) {
        val all = all(context)
        if (all.remove("$id") != null) Vault.writeText(context, DOC, all.toString())
        prefs(context).edit().remove("k.$id").apply()
        ContentStore.remove(context, ContentOwner.widget(id))
    }

    /** What placed widget [id] shows, binding it to its slot's default if nothing has bound it yet. */
    @Synchronized
    fun settle(context: Context, id: Int, slot: Slot): Binding {
        settleExisting(context)
        return get(context, id) ?: default(context, Registry.defaultFor(slot)).also { put(context, id, it) }
    }

    /**
     * A version without the Instrument collection drew an unbound widget as its
     * slot's classic default without storing that. The first run of this one
     * over such an install stores it for every widget already placed, and
     * gives each its own copy of the content they shared.
     */
    @Synchronized
    fun settleExisting(context: Context) {
        if (prefs(context).contains(SETTLED)) return
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val settled = prefs(context).edit().putBoolean(SETTLED, true)
        if (info.firstInstallTime != info.lastUpdateTime) {
            val placed = Slots.placed(context)
            if (!SharedContent.handOut(context, placed)) settled.putBoolean(AWAITS_TYPED, true)
            placed.filter { (id, _) -> get(context, id) == null }.forEach { (id, slot) ->
                put(context, id, default(context, Registry.classicDefaultFor(slot)))
            }
        }
        check(settled.commit()) { "Could not record that placed widgets are settled" }
    }

    /** Whether content typed into v0.1 has still to be handed over by the app. */
    fun awaitsTyped(context: Context): Boolean = prefs(context).getBoolean(AWAITS_TYPED, false)

    /** Takes content the app kept to itself, unless the engine already had it when the widgets were settled. */
    @Synchronized
    fun settleTyped(context: Context, typed: Content) {
        settleExisting(context)
        if (!awaitsTyped(context)) return
        SharedContent.handOutTyped(context, typed, Slots.placed(context))
        prefs(context).edit().remove(AWAITS_TYPED).apply()
    }

    /** An unchosen binding: [design] as it comes, in the user's accent if its collection has one. */
    fun default(context: Context, design: WidgetDesign): Binding {
        val style = design.defaults
        val own = if (design.collection.themed) style.copy(accent = AccentChoice.get(context)) else style
        return Binding(design.id, own, chosen = false)
    }

    /** The [WidgetDesign.liveKey] the instance was last drawn with. */
    fun lastKey(context: Context, id: Int): String? = prefs(context).getString("k.$id", null)

    fun setLastKey(context: Context, id: Int, key: String?) {
        prefs(context).edit().putString("k.$id", key).apply()
    }
}

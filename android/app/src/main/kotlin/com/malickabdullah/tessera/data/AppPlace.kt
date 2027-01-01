package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.PickerPreviews
import com.malickabdullah.tessera.engine.Slots
import com.malickabdullah.tessera.engine.Work
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject

/** The place every widget without one of its own shows. */
object AppPlace {
    const val DOC = "place"
    private const val SETTLED = "place.settled"

    /** Null until the user sets one. */
    fun get(context: Context): City? {
        settle(context)
        return read(context)
    }

    private fun read(context: Context): City? = Vault.readText(context, DOC)?.let { City.parse(JSONObject(it)) }

    @Synchronized
    private fun write(context: Context, city: City) = Vault.writeText(context, DOC, city.toJson().toString())

    /** Redraws what follows it. Only the write holds this object's lock: drawing reads the place under the engine's. */
    fun set(context: Context, city: City) {
        val moved = get(context)?.key != city.key
        write(context, city)
        if (moved) Work.fetchWeatherNow(context, city)
        Work.syncWeather(context)
        Engine.renderAll(context)
        PickerPreviews.sync(context)
    }

    /** Moves the app's place to where the phone is now, if it is the phone's and the phone has moved; the user's name for it stays. */
    fun follow(context: Context, latitude: Double, longitude: Double) {
        val place = get(context)?.takeIf { it.fromPhone } ?: return
        val here = City.ofPhone(place.name, latitude, longitude)
        if (here.key != place.key) set(context, here)
    }

    /**
     * Versions without an app-wide place kept the city picked for the next
     * weather or sky widget as that kind's draft: it becomes the app's, and the
     * widgets that show the very same city follow it from now on, so none shows
     * another place than before. Every step can be repeated after an
     * interruption; the draft goes last.
     */
    private fun settle(context: Context) {
        val prefs = context.getSharedPreferences(Instances.PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(SETTLED, false)) return
        synchronized(this) {
            Instances.settleExisting(context)
            val draft = ContentOwner.draft(ContentKind.CITY)
            val drafted = ContentStore.read(context, draft).content.city
            val place = read(context) ?: drafted
            if (place != null && place == drafted) {
                write(context, place)
                Slots.placed(context)
                    .filter { (_, slot) -> ContentKind.of(slot.category) == ContentKind.CITY }
                    .forEach { (id, _) ->
                        val owner = ContentOwner.widget(id)
                        val shown = ContentStore.read(context, owner)
                        if (shown.content.city == place) ContentStore.write(context, owner, shown.copy(content = shown.content.copy(city = null)))
                    }
                ContentStore.remove(context, draft)
            }
            // A city typed into v0.1 is still with the app, and arrives as a draft when it is next opened.
            if (!Instances.awaitsTyped(context)) check(prefs.edit().putBoolean(SETTLED, true).commit()) { "Could not record the app's place" }
        }
    }
}

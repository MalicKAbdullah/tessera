package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.data.AppPlace
import com.malickabdullah.tessera.designs.battery.batteryDesigns
import com.malickabdullah.tessera.designs.calendar.calendarDesigns
import com.malickabdullah.tessera.designs.clock.clockDesigns
import com.malickabdullah.tessera.designs.countdown.countdownDesigns
import com.malickabdullah.tessera.designs.device.deviceDesigns
import com.malickabdullah.tessera.designs.habits.habitsDesigns
import com.malickabdullah.tessera.designs.music.musicDesigns
import com.malickabdullah.tessera.designs.network.networkDesigns
import com.malickabdullah.tessera.designs.note.noteDesigns
import com.malickabdullah.tessera.designs.photo.photoDesigns
import com.malickabdullah.tessera.designs.sky.skyDesigns
import com.malickabdullah.tessera.designs.usage.usageDesigns
import com.malickabdullah.tessera.designs.weather.weatherDesigns
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every design Tessera ships, in gallery order. Each category owns its list
 * in `designs/<category>/<Category>Designs.kt`; this is the only place they meet.
 */
object Registry {
    val designs: List<WidgetDesign> =
        clockDesigns + batteryDesigns + calendarDesigns + weatherDesigns + countdownDesigns + noteDesigns +
            photoDesigns + skyDesigns + deviceDesigns + networkDesigns + usageDesigns + musicDesigns +
            habitsDesigns

    init {
        check(designs.map { it.id }.toSet().size == designs.size) { "Duplicate design id" }
        designs.forEach { d ->
            check(d.id.startsWith("${d.category.id}.")) { "${d.id} must be prefixed with its category id" }
            d.sizes.forEach { size ->
                check(Slots.all.any { it.category == d.category && it.size == size }) {
                    "${d.id} supports ${size.id} but no ${d.category.id} provider is registered at that size"
                }
            }
        }
    }

    fun design(id: String): WidgetDesign = designs.first { it.id == id }

    private fun fitting(slot: Slot) = designs.filter { it.category == slot.category && slot.size in it.sizes }

    /** What a new widget shows until the user picks: the first design of the first collection that fills the slot. */
    fun defaultFor(slot: Slot): WidgetDesign = fitting(slot).minBy { it.collection.ordinal }

    /** What a widget placed before the Instrument collection shows while the user has not picked a design for it. */
    fun classicDefaultFor(slot: Slot): WidgetDesign = fitting(slot).first { it.collection == WidgetCollection.CLASSIC }

    fun catalog(context: Context): JSONObject = JSONObject()
        .put("fonts", Fonts.catalog())
        .put("accent", AccentChoice.get(context).toLong() and 0xFFFFFFFFL)
        .put("place", AppPlace.get(context)?.toJson() ?: JSONObject.NULL)
        .put(
            "formats",
            JSONArray(Format.entries.map { Toggle.Choice(it.key, it.label, it.options, it.get(context)).toJson() }),
        )
        .put(
            "accents",
            JSONArray(AccentColour.entries.map { JSONObject().put("label", it.label).put("color", it.argb.toLong() and 0xFFFFFFFFL) }),
        )
        .put("collections", JSONArray(WidgetCollection.entries.map { JSONObject().put("id", it.id).put("label", it.label) }))
        .put(
            "categories",
            JSONArray(
                Category.entries.filter { c -> designs.any { it.category == c } }.map { c ->
                    JSONObject().put("id", c.id).put("label", c.label)
                        .put("pages", JSONArray(TapTargets.offered(context, c).map { JSONObject().put("id", it.id).put("label", it.label) }))
                },
            ),
        )
        .put(
            "designs",
            JSONArray(
                designs.map { d ->
                    JSONObject()
                        .put("id", d.id)
                        .put("category", d.category.id)
                        .put("collection", d.collection.id)
                        .put("access", d.access?.toJson() ?: JSONObject.NULL)
                        .put("asks", JSONArray(d.asks.map { it.id }))
                        .put("name", d.name)
                        .put("blurb", d.blurb)
                        .put("motion", d.motion ?: JSONObject.NULL)
                        .put("takesEveryTap", d.takesEveryTap)
                        .put("settled", JSONArray(d.settled.sorted().map { it.name.lowercase() }))
                        .put(
                            "sizes",
                            JSONArray(
                                d.sizes.map {
                                    JSONObject().put("id", it.id).put("cols", it.cols).put("rows", it.rows)
                                        .put("widthDp", it.widthDp).put("heightDp", it.heightDp)
                                },
                            ),
                        )
                        .put("defaults", d.defaults.toJson())
                        .put("toggles", JSONArray(d.toggles.map { it.toJson() }))
                        .put("formats", JSONArray(d.formats.sorted().map { it.key }))
                },
            ),
        )
}

package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.engine.Slot
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject

/**
 * Up to v0.5.0 one note, countdown, city and album were shared by every
 * widget. Each placed widget gets its own copy, so it goes on showing what it
 * did; what no widget showed waits as the draft for the next one.
 */
object SharedContent {
    const val CONTENT = "content"
    const val ALBUM = "album"
    const val WEATHER = "weather"

    /** Deleted by [ContentStore.sweep], once handing out is known to have finished. */
    internal val DOCS = listOf(CONTENT, ALBUM, WEATHER)

    /** Repeatable: an interrupted run writes the same again. Returns false when the engine had no content of the user's to hand out. */
    fun handOut(context: Context, placed: List<Pair<Int, Slot>>): Boolean {
        val typed = Vault.readText(context, CONTENT)?.let { Content.parse(JSONObject(it)) }
        val album = Vault.readText(context, ALBUM)?.let { PhotoAlbum.parse(JSONObject(it)) } ?: WidgetContent.EMPTY.photos
        handOut(context, WidgetContent(typed ?: WidgetContent.SAMPLE.content, album), placed)
        Vault.read(context, WEATHER)?.let { cache ->
            Vault.write(context, "${WeatherSource.DIR}/${JSONObject(cache.toString(Charsets.UTF_8)).getString("city")}", cache)
        }
        return typed != null
    }

    /** v0.1 kept what the user typed in the app alone, which hands it over when it is first opened. */
    fun handOutTyped(context: Context, typed: Content, placed: List<Pair<Int, Slot>>) =
        handOut(context, WidgetContent(typed, WidgetContent.EMPTY.photos), placed)

    private fun handOut(context: Context, shared: WidgetContent, placed: List<Pair<Int, Slot>>) {
        val byKind = placed.groupBy { (_, slot) -> ContentKind.of(slot.category) }
        ContentKind.entries.forEach { kind ->
            val part = shared.only(kind)
            val owners = byKind[kind].orEmpty().map { (id, _) -> ContentOwner.widget(id) }
            when {
                owners.isNotEmpty() -> owners.forEach { ContentStore.write(context, it, part) }
                part != WidgetContent.SAMPLE.only(kind) && part != WidgetContent.EMPTY -> ContentStore.write(context, ContentOwner.draft(kind), part)
            }
        }
    }
}

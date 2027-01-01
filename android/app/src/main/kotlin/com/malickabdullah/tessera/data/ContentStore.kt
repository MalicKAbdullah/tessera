package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.engine.Category
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject

/** One thing the editor asks the user for. */
enum class ContentField(val id: String) {
    CITY("city"),
    NOTE("note"),
    QUOTES("quotes"),
    CHECKLIST("checklist"),
    DATE("date"),
    EVENTS("events"),
    PHOTOS("photos"),
}

/** What a category's widgets keep of the user's own; most of its designs show only [usual]. */
enum class ContentKind(val id: String, val usual: ContentField, private vararg val categories: Category) {
    CITY("city", ContentField.CITY, Category.WEATHER, Category.SKY),
    NOTE("note", ContentField.NOTE, Category.NOTE),
    COUNTDOWN("countdown", ContentField.DATE, Category.COUNTDOWN),
    PHOTOS("photos", ContentField.PHOTOS, Category.PHOTO),
    ;

    companion object {
        /** Null for a category that shows nothing of the user's own. */
        fun of(category: Category): ContentKind? = entries.firstOrNull { category in it.categories }
    }
}

/** Everything one widget shows that the user gave it. */
data class WidgetContent(val content: Content, val photos: PhotoAlbum) {
    fun toJson(): JSONObject = content.toJson().put("album", photos.toJson())

    /** The part [kind] asks for, and nothing of the rest. */
    fun only(kind: ContentKind): WidgetContent {
        val none = Content.EMPTY
        return when (kind) {
            ContentKind.CITY -> EMPTY.copy(content = none.copy(city = content.city))
            ContentKind.NOTE -> EMPTY.copy(
                content = none.copy(
                    note = content.note,
                    noteAuthor = content.noteAuthor,
                    checklist = content.checklist,
                    ownQuotes = content.ownQuotes,
                    quotes = content.quotes,
                ),
            )
            ContentKind.COUNTDOWN -> EMPTY.copy(
                content = none.copy(
                    countdownTitle = content.countdownTitle,
                    countdownDate = content.countdownDate,
                    countdownStart = content.countdownStart,
                    events = content.events,
                ),
            )
            ContentKind.PHOTOS -> EMPTY.copy(photos = photos)
        }
    }

    companion object {
        val EMPTY = WidgetContent(Content.EMPTY, PhotoAlbum(emptyList(), ""))

        /** For previews before the user has given a widget anything, and what widgets showed then up to v0.5.0. */
        val SAMPLE = EMPTY.copy(
            content = Content.EMPTY.copy(note = "Less, but better.", noteAuthor = "Dieter Rams", countdownTitle = "New Year"),
        )

        fun parse(json: JSONObject) = WidgetContent(Content.parse(json), PhotoAlbum.parse(json.getJSONObject("album")))
    }
}

/** Whose content: a placed widget's, or that of the next widget of a kind, filled in before it is placed. */
class ContentOwner private constructor(internal val doc: String) {
    companion object {
        internal const val DIR = "contents"

        fun widget(id: Int) = ContentOwner("$DIR/$id")

        fun draft(kind: ContentKind) = ContentOwner("$DIR/draft.${kind.id}")

        internal const val PIN = "$DIR/pin."

        /** A widget the launcher has been asked to pin and has not placed yet. */
        fun pin(token: Int) = ContentOwner("$PIN$token")
    }
}

/** One document per [ContentOwner]. A photo's file lives as long as some document lists it. */
object ContentStore {
    fun read(context: Context, owner: ContentOwner): WidgetContent = parse(context, owner.doc) ?: WidgetContent.EMPTY

    /** What was stored for a pin request: its absence is a fault, not an empty widget. */
    fun waiting(context: Context, owner: ContentOwner): WidgetContent = checkNotNull(parse(context, owner.doc)) { "No content waits in ${owner.doc}" }

    @Synchronized
    fun write(context: Context, owner: ContentOwner, content: WidgetContent) {
        val before = read(context, owner)
        Vault.writeText(context, owner.doc, content.toJson().toString())
        deleteUnlisted(context, before.photos)
    }

    @Synchronized
    fun remove(context: Context, owner: ContentOwner) {
        val before = read(context, owner)
        Vault.delete(context, owner.doc)
        deleteUnlisted(context, before.photos)
    }

    /**
     * Deletes what was kept for pin requests the launcher never placed, photos
     * imported for a widget that was never placed, forecasts
     * for cities no widget shows, and what [SharedContent] has handed out.
     * Only safe before an editor is open: photos just picked are not listed yet.
     */
    fun sweep(context: Context) {
        // Read before this object's lock is taken: settling the app's place writes content.
        val place = AppPlace.get(context)
        sweep(context, place)
    }

    @Synchronized
    private fun sweep(context: Context, place: City?) {
        Vault.list(context, ContentOwner.DIR).filter { it.startsWith(ContentOwner.PIN) }.forEach { Vault.delete(context, it) }
        val all = all(context)
        val photos = all.flatMap { it.photos.photos }.map { PhotoStore.photoName(it.id) }.toSet()
        (Vault.list(context, PhotoStore.PHOTOS) - photos).forEach { Vault.delete(context, it) }
        val cities = all.mapNotNull { it.content.city } + listOfNotNull(place)
        (Vault.list(context, WeatherSource.DIR) - cities.map(WeatherSource::doc).toSet()).forEach { Vault.delete(context, it) }
        (Vault.list(context, AirSource.DIR) - cities.map(AirSource::doc).toSet()).forEach { Vault.delete(context, it) }
        SharedContent.DOCS.forEach { Vault.delete(context, it) }
    }

    private fun all(context: Context) = Vault.list(context, ContentOwner.DIR).mapNotNull { parse(context, it) }

    private fun parse(context: Context, doc: String) = Vault.readText(context, doc)?.let { WidgetContent.parse(JSONObject(it)) }

    private fun deleteUnlisted(context: Context, album: PhotoAlbum) {
        if (album.photos.isEmpty()) return
        val listed = all(context).flatMap { it.photos.photos }.map { it.id }.toSet()
        album.photos.filter { it.id !in listed }.forEach { Vault.delete(context, PhotoStore.photoName(it.id)) }
    }
}

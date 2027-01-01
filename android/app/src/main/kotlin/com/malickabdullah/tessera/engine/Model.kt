package com.malickabdullah.tessera.engine

import com.malickabdullah.tessera.data.ContentField
import com.malickabdullah.tessera.data.ContentKind
import org.json.JSONArray
import org.json.JSONObject

/** Ids are shared with the Dart catalog and stored per placed widget, so they never change. */
enum class Category(val id: String, val label: String) {
    CLOCK("clock", "Clock"),
    BATTERY("battery", "Battery"),
    CALENDAR("calendar", "Calendar"),
    WEATHER("weather", "Weather"),
    COUNTDOWN("countdown", "Countdown"),
    NOTE("note", "Note"),
    PHOTO("photo", "Photo"),
    SKY("sky", "Sun & Moon"),
    DEVICE("device", "Device"),
    NETWORK("network", "Network"),
    USAGE("usage", "Phone use"),
    MUSIC("music", "Music"),
    HABITS("habits", "Habits and health"),
}

/** A family of designs that share one look; the gallery shows one at a time. */
enum class WidgetCollection(val id: String, val label: String) {
    /** Real objects in warm neutrals and the user's accent (designs/instrument). The default for new widgets. */
    INSTRUMENT("instrument", "Instrument"),
    CLASSIC("classic", "Classic"),
    ;

    /** Its surface and colour belong to the collection: the theme's tile and the one accent the user picked. */
    val themed: Boolean get() = this != CLASSIC
}

/** Launcher footprint a provider is registered at; designs adapt to any resize from there. */
enum class SizeClass(val id: String, val cols: Int, val rows: Int, val widthDp: Int, val heightDp: Int) {
    SMALL("small", 2, 2, 170, 170),
    WIDE("wide", 4, 2, 350, 170),
    LARGE("large", 4, 4, 350, 350),
}

/** Data changes that make a design redraw. */
enum class Signal { BATTERY, WEATHER, CONTENT, ALARM, CALENDAR, NETWORK, AIR, LINKS, NOTIFICATIONS, MEDIA, STEPS, MARKS }

/** How closely a design's bitmap must follow the clock. */
enum class Cadence {
    /** Checked about once a minute; a redraw may come a little late. */
    RELAXED,

    /** Shows the time in the bitmap, so it is redrawn as each minute turns. */
    MINUTE,
}

sealed class Toggle(val key: String, val label: String) {
    abstract fun toJson(): JSONObject

    /**
     * [note] explains the cost of switching it on; [access] is asked for when
     * the user does. [signal] is what the widget has to be redrawn on only
     * while this is on.
     */
    class Switch(
        key: String,
        label: String,
        val default: Boolean,
        val note: String? = null,
        val access: Access? = null,
        val signal: Signal? = null,
    ) : Toggle(key, label) {
        override fun toJson(): JSONObject = JSONObject()
            .put("key", key).put("label", label).put("type", "switch").put("default", default)
            .put("note", note ?: JSONObject.NULL).put("access", access?.toJson() ?: JSONObject.NULL)
    }

    class Choice(key: String, label: String, val options: List<Pair<String, String>>, val default: String) :
        Toggle(key, label) {
        override fun toJson(): JSONObject = JSONObject()
            .put("key", key).put("label", label).put("type", "choice").put("default", default)
            .put(
                "options",
                JSONArray(options.map { (value, text) -> JSONObject().put("value", value).put("label", text) }),
            )
    }
}

/** Shared toggle: follow the system's 12/24-hour setting or force one. */
val hourFormatToggle = Toggle.Choice(
    "hours",
    "Hour format",
    listOf("system" to "System", "12" to "12-hour", "24" to "24-hour"),
    "system",
)

/** Shared toggle: dates as the design words them, or in figures in the user's order. The values are clock patterns. */
val dateFormatToggle = Toggle.Choice(
    "dateFormat",
    "Date format",
    listOf(
        "design" to "In words",
        "yyyy/MM/dd" to "2026/12/31",
        "MM/dd/yyyy" to "12/31/2026",
        "dd/MM/yyyy" to "31/12/2026",
        "dd.MM.yyyy" to "31.12.2026",
        "yyyy-MM-dd" to "2026-12-31",
    ),
    "design",
)

/** Shared toggle: the tile follows the phone's dark theme or keeps one. */
val themeToggle = Toggle.Choice(
    "theme",
    "Theme",
    listOf("system" to "System", "dark" to "Dark", "light" to "Light"),
    "system",
)

/**
 * Shared toggle: a design that has it may be redrawn every
 * [LiveService.INTERVAL_MS] while the screen is on. Off until the user asks
 * for it, because Android then keeps a notification up.
 */
val liveToggle = Toggle.Switch(
    "live",
    "Live",
    default = false,
    note = "Updates every two seconds while the screen is on and unlocked. Android shows a silent notification while it is on.",
    access = Access.NOTIFICATIONS,
)

/**
 * One widget design. Register it in [Registry] and it appears in the gallery,
 * the pin flow and the configure screen with no other wiring.
 */
interface WidgetDesign {
    val id: String
    val category: Category
    val name: String
    val blurb: String
    val sizes: List<SizeClass>
    val defaults: Style
    val toggles: List<Toggle> get() = emptyList()
    val signals: Set<Signal> get() = emptySet()
    val collection: WidgetCollection get() = WidgetCollection.CLASSIC
    val cadence: Cadence get() = Cadence.RELAXED

    /** What the design cannot show its data without; the editor offers to grant it. */
    val access: Access? get() = null

    /** What the design shows of the user's own, in the editor's order: the editor asks for this and nothing else. */
    val asks: List<ContentField> get() = listOfNotNull(ContentKind.of(category)?.usual)

    /** Whether the design's own tap zones cover all of it, which leaves no tap for the user to choose. */
    val takesEveryTap: Boolean get() = false

    /** Human-readable description of any motion, shown in the gallery. */
    val motion: String? get() = null

    /**
     * Identifies what the bitmap currently shows for time-varying parts that
     * no overlay covers (e.g. "09:41", "battery 83 charging"). The live
     * ticker redraws an instance only when this changes; null means the
     * bitmap never goes stale on its own.
     */
    fun liveKey(scene: SceneInputs): String? = null

    fun draw(s: Scene)

    /** What a widget of this design drawn in [style] depends on: its own [signals] and those of the switches that are on. */
    fun signalsFor(style: Style): Set<Signal> = signals + toggles.filterIsInstance<Toggle.Switch>()
        .filter { it.signal != null && if (style.toggles.has(it.key)) style.toggles.getBoolean(it.key) else it.default }
        .map { checkNotNull(it.signal) }
}

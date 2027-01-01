package com.malickabdullah.tessera.engine

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import com.malickabdullah.tessera.data.AppPlace
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.ContentOwner
import com.malickabdullah.tessera.data.ContentStore
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.DataUsage
import com.malickabdullah.tessera.data.NotificationLog
import com.malickabdullah.tessera.data.WidgetContent
import java.time.ZonedDateTime
import java.util.concurrent.Executors

/** Resolves what each placed widget shows and pushes fresh RemoteViews to the launcher. */
object Engine {
    private const val TAG = "TesseraEngine"

    private val background = Executors.newSingleThreadExecutor { Thread(it, "tessera-engine") }

    /**
     * Runs [work] after the work given before it, off the main thread: Flutter
     * draws the app's screen on that one, so a widget drawn there while the
     * app is open shows as a stutter.
     */
    fun inBackground(work: () -> Unit) = background.execute(work)

    /**
     * The app window that redraws its previews when live data changes. The
     * launcher's configure screen is a second activity with its own Flutter
     * engine, so each window claims the hook when it comes to the front and
     * releases only its own.
     */
    @Volatile
    var onDataChanged: (() -> Unit)? = null
        private set

    fun claimDataChanged(listener: () -> Unit) {
        onDataChanged = listener
    }

    fun releaseDataChanged(listener: () -> Unit) {
        if (onDataChanged === listener) onDataChanged = null
    }

    /** [data] with the content of widget [id], if its category has any. */
    private fun own(context: Context, id: Int, slot: Slot, data: Data): Data =
        if (ContentKind.of(slot.category) == null) data else data.of(ContentStore.read(context, ContentOwner.widget(id)))

    fun resolve(context: Context, id: Int, slot: Slot): Binding = Instances.get(context, id) ?: Instances.settle(context, id, slot)

    /**
     * Draws widget [id] once per size the launcher may show it at (see
     * [WidgetSizes]), so the bitmap and the overlays positioned over it are
     * laid out for the box they actually fill in every orientation.
     */
    fun render(
        context: Context,
        id: Int,
        data: Data = Data(context),
        now: ZonedDateTime = ZonedDateTime.now(),
        slot: Slot = Slots.forWidget(AppWidgetManager.getInstance(context), id),
    ) {
        Recorders.record(context, signals(resolve(context, id, slot)), data, now)
        push(context, id, slot, data, now)
    }

    /**
     * Draws and sends one widget; what its design records has been recorded.
     * The app, receivers and workers draw at the same moment: each takes its
     * turn and reads the binding in it, so the last one sent is never an older one.
     */
    @Synchronized
    private fun push(context: Context, id: Int, slot: Slot, data: Data, now: ZonedDateTime) {
        val binding = resolve(context, id, slot)
        val manager = AppWidgetManager.getInstance(context)
        val design = Registry.design(binding.designId)
        val sizes = WidgetSizes.of(manager.getAppWidgetOptions(id), slot.size, context.landscape)
        val own = own(context, id, slot, data)
        val click = TapTargets.pendingIntent(context, id, binding.tap, now)
        manager.updateAppWidget(id, views(context, design, binding.style, sizes, click, now, own, WidgetTap.pendingIntent(context, id)))
        Instances.setLastKey(context, id, key(SceneInputs(context, design, binding.style, own, now)))
        if (Signal.BATTERY in design.signalsFor(binding.style) && !data.battery.charging) Work.armChargingTrigger(context)
    }

    /**
     * The cheap redraw behind [LiveService]: one bitmap, for the orientation
     * and theme on screen now, since the next one follows in seconds.
     */
    fun pushLive(context: Context, id: Int, binding: Binding, slot: Slot, data: Data, now: ZonedDateTime) {
        val manager = AppWidgetManager.getInstance(context)
        val size = WidgetSizes.current(manager.getAppWidgetOptions(id), slot.size, context.landscape)
        val design = Registry.design(binding.designId)
        manager.updateAppWidget(
            id,
            Renderer.build(
                context, design, binding.style, size.width, size.height, TapTargets.pendingIntent(context, id, binding.tap, now), now,
                own(context, id, slot, data), bothThemes = false, editor = WidgetTap.pendingIntent(context, id),
            ),
        )
    }

    /**
     * What decides whether a widget must be redrawn. Before Android 12 a
     * launcher cannot hold a bitmap per theme, so there the theme is part of it.
     */
    private fun key(s: SceneInputs): String? {
        val key = s.redrawKey
        return if (s.followsTheme && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) "$key|${s.night}" else key
    }

    private val Context.landscape get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /**
     * One RemoteViews per size, sharing the host's bitmap budget equally;
     * the launcher picks the one matching the box it lays the widget out in.
     */
    fun views(
        context: Context,
        design: WidgetDesign,
        style: Style,
        sizes: List<SizeF>,
        click: PendingIntent?,
        now: ZonedDateTime,
        data: Data,
        editor: PendingIntent? = click,
    ): RemoteViews {
        val budget = Renderer.budget(context) / sizes.size
        val one = { size: SizeF -> Renderer.build(context, design, style, size.width, size.height, click, now, data, budget, editor = editor) }
        return when {
            sizes.size == 1 -> one(sizes.single())
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> RemoteViews(sizes.associateWith(one))
            else -> error("WidgetSizes reported ${sizes.size} sizes before Android 12")
        }
    }

    /** Everything a reboot or app update loses or leaves stale: enabled slots, jobs, the ticker and every bitmap. */
    fun restore(context: Context) {
        Instances.settleExisting(context)
        Slots.syncEnabled(context)
        Work.ensureScheduled(context)
        PickerPreviews.sync(context)
        renderAll(context)
    }

    fun renderAll(context: Context) {
        Instances.settleExisting(context)
        val data = Data(context)
        val now = ZonedDateTime.now()
        try {
            recordPlaced(context, data, now)
            eachPlaced(context) { id, slot -> push(context, id, slot, data, now) }
        } finally {
            onInstancesChanged(context)
            onDataChanged?.invoke()
        }
    }

    /** Redraws the widgets whose design depends on [signal]. */
    fun refresh(context: Context, signal: Signal) {
        val data = Data(context)
        val now = ZonedDateTime.now()
        eachPlaced(context) { id, slot ->
            if (signal in signals(resolve(context, id, slot))) render(context, id, data, now, slot)
        }
        onDataChanged?.invoke()
    }

    /** Redraws only the widgets whose live key moved since their last render. */
    fun tick(context: Context) {
        val data = Data(context)
        val now = ZonedDateTime.now()
        try {
            recordPlaced(context, data, now)
            eachPlaced(context) { id, slot ->
                val binding = resolve(context, id, slot)
                val design = Registry.design(binding.designId)
                val key = key(SceneInputs(context, design, binding.style, own(context, id, slot, data), now))
                if (key != null && key != Instances.lastKey(context, id)) push(context, id, slot, data, now)
            }
        } finally {
            // The ticker is one-shot: it must be re-armed even when a pass fails.
            onInstancesChanged(context)
            onDataChanged?.invoke()
        }
    }

    /** Keeps the ticker running exactly while some placed widget has a live key, and [LiveService] while one asks for it. */
    fun onInstancesChanged(context: Context) {
        val ticking = Slots.placed(context).filter { (id, _) -> Instances.lastKey(context, id) != null }
        if (ticking.isEmpty()) {
            LiveTicker.cancel(context)
        } else {
            LiveTicker.schedule(context, ticking.any { (id, slot) -> design(context, id, slot).cadence == Cadence.MINUTE })
        }
        LiveService.sync(context)
    }

    private fun signals(binding: Binding) = Registry.design(binding.designId).signalsFor(binding.style)

    private fun design(context: Context, id: Int, slot: Slot) = Registry.design(resolve(context, id, slot).designId)

    /** Adds this moment to the history of every signal some placed widget shows, before any of them is drawn. */
    private fun recordPlaced(context: Context, data: Data, now: ZonedDateTime) {
        isolated("History") { Recorders.record(context, placedSignals(context), data, now) }
    }

    private fun placedSignals(context: Context): Set<Signal> =
        Slots.placed(context).flatMap { (id, slot) -> signals(resolve(context, id, slot)) }.toSet()

    /** A widget was placed, removed or rebound: re-arm the ticker, and keep the weather job and the data count only while they are needed. */
    fun onPlacementChanged(context: Context) {
        onInstancesChanged(context)
        Work.syncWeather(context)
        val shown = placedSignals(context)
        if (Signal.NETWORK !in shown) DataUsage.forget(context)
        if (Signal.NOTIFICATIONS !in shown) NotificationLog.forget(context)
        NotificationWatch.sync(context)
    }

    /** Whether some placed widget shows [signal]. */
    fun shows(context: Context, signal: Signal): Boolean = signal in placedSignals(context)

    /** The cities of the placed widgets that show [signal], and of one being set up. */
    fun cities(context: Context, signal: Signal): List<City> {
        val placed = Slots.placed(context).filter { (id, slot) -> signal in signals(resolve(context, id, slot)) }
        val place = AppPlace.get(context)
        val shown = placed.mapNotNull { (id, _) -> ContentStore.read(context, ContentOwner.widget(id)).content.city ?: place }
        val drafted = ContentStore.read(context, ContentOwner.draft(ContentKind.CITY)).content.city
        return (shown + listOfNotNull(drafted)).distinctBy { it.key }
    }

    /** What a preview of a design in [category] shows when it is of no particular widget: the user's latest content, or a sample. */
    fun showcase(context: Context, category: Category): WidgetContent {
        val kind = ContentKind.of(category) ?: return WidgetContent.EMPTY
        // A preview of no particular widget shows the app's place, which content without a city follows.
        if (kind == ContentKind.CITY && AppPlace.get(context) != null) return WidgetContent.EMPTY
        val latest = Slots.placed(context).filter { (_, slot) -> ContentKind.of(slot.category) == kind }.maxOfOrNull { (id, _) -> id }
        val owners = listOfNotNull(latest?.let(ContentOwner::widget), ContentOwner.draft(kind))
        return owners.map { ContentStore.read(context, it) }.firstOrNull { it != WidgetContent.EMPTY } ?: WidgetContent.SAMPLE.only(kind)
    }

    /**
     * Runs [block] for every placed widget. A widget that fails to draw keeps
     * its last bitmap; the others in the same pass must still be drawn.
     */
    private fun eachPlaced(context: Context, block: (Int, Slot) -> Unit) {
        Slots.placed(context).forEach { (id, slot) -> isolated("Widget $id") { block(id, slot) } }
    }

    /** Draws the widgets a launcher update names, each on its own like [eachPlaced]. */
    fun render(context: Context, ids: IntArray) {
        val data = Data(context)
        val now = ZonedDateTime.now()
        ids.forEach { id -> isolated("Widget $id") { render(context, id, data, now) } }
    }

    private inline fun isolated(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.e(TAG, "$what failed", e)
        }
    }
}

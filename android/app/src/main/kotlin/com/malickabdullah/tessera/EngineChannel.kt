package com.malickabdullah.tessera

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.lifecycle.Lifecycle
import com.malickabdullah.tessera.data.AppPlace
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.Content
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.ContentOwner
import com.malickabdullah.tessera.data.ContentStore
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.PhoneLocation
import com.malickabdullah.tessera.data.PhotoStore
import com.malickabdullah.tessera.data.WidgetContent
import com.malickabdullah.tessera.engine.AccentChoice
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Binding
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Fonts
import com.malickabdullah.tessera.engine.Format
import com.malickabdullah.tessera.engine.Instances
import com.malickabdullah.tessera.engine.PinReceiver
import com.malickabdullah.tessera.engine.Registry
import com.malickabdullah.tessera.engine.Renderer
import com.malickabdullah.tessera.engine.SizeClass
import com.malickabdullah.tessera.engine.Slots
import com.malickabdullah.tessera.engine.Style
import com.malickabdullah.tessera.engine.TapChoice
import com.malickabdullah.tessera.engine.TapTargets
import com.malickabdullah.tessera.engine.WidgetDesign
import com.malickabdullah.tessera.engine.Work
import com.malickabdullah.tessera.security.Vault
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream
import java.text.Collator
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** The app's only bridge to the widget engine (Dart side: lib/src/features/widgets/services/engine.dart). */
class EngineChannel(private val activity: MainActivity, messenger: BinaryMessenger) : MethodChannel.MethodCallHandler {
    companion object {
        const val ACCESS_REQUEST = 41
        const val LOCATION_REQUEST = 42
        private const val ICON_DP = 40
        private const val PERMISSIONS = "tessera.permissions"

        private var swept = false

        /** With the first window of the process, before any editor can hold photos it has not saved. */
        private fun sweepOnce(context: Context) {
            if (swept) return
            swept = true
            Instances.settleExisting(context)
            ContentStore.sweep(context)
        }
    }

    private val channel = MethodChannel(messenger, "tessera/engine")
    private val main = Handler(Looper.getMainLooper())
    /** Draws and encodes previews: the gallery asks for several at once, before its own first frame is up. */
    private val painter = Executors.newFixedThreadPool(2)
    /** Dart's first question, answered while Flutter is still starting: nothing can be shown before it. */
    private val catalog = painter.submit<String> { Registry.catalog(activity).toString() }
    private val photoImport = Executors.newSingleThreadExecutor()

    /**
     * Set once Dart has asked for its launch target, which it does before it
     * builds the router. A launch intent that arrives earlier (a new intent
     * delivered while the process restarts) is read by that first request, so
     * it is not pushed: nothing is listening yet, and pushing would consume it.
     */
    private var launchTargetRequested = false

    private val dataChanged: () -> Unit = { main.post { channel.invokeMethod("dataChanged", null) } }

    init {
        channel.setMethodCallHandler(this)
        claimDataChanged()
        sweepOnce(activity)
    }

    /** Routes live-data changes to this window's previews; called whenever its activity resumes. */
    fun claimDataChanged() = Engine.claimDataChanged(dataChanged)

    fun dispose() {
        channel.setMethodCallHandler(null)
        Engine.releaseDataChanged(dataChanged)
        painter.shutdown()
        photoImport.shutdown()
    }

    fun pushLaunchTarget() {
        if (launchTargetRequested) channel.invokeMethod("launchTarget", activity.launchTarget())
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "catalog" -> painter.execute {
                val json = catalog.get()
                main.post { result.success(json) }
            }
            "render" -> renderPreview(call, result)
            "specimen" -> engine(result, painter) { specimen(call) }
            "placed" -> engine(result) { placed().toString() }
            "bind" -> engine(result) { bind(call) }
            "setTap" -> engine(result) { setTap(call) }
            "apps" -> painter.execute {
                val apps = apps().toString()
                main.post { result.success(apps) }
            }
            "appIcon" -> appIcon(call.argument<String>("component")!!, result)
            "pickText" -> pickText(result)
            "canPin" -> result.success(AppWidgetManager.getInstance(activity).isRequestPinAppWidgetSupported)
            "pin" -> result.success(pin(call))
            "showHome" -> {
                showHome()
                result.success(null)
            }
            "content" -> engine(result) { ContentStore.read(activity, owner(call)).toJson().toString() }
            "setContent" -> engine(result) {
                setContent(call)
                null
            }
            "settleContent" -> engine(result) {
                Instances.settleTyped(activity, Content.parse(JSONObject(call.argument<String>("json")!!)))
                null
            }
            "refreshWeather" -> {
                Work.fetchWeatherNow(activity, City.parse(JSONObject(call.argument<String>("city")!!)))
                result.success(null)
            }
            "vault" -> result.success(mapOf("dir" to Vault.appDir(activity).path, "key" to Vault.key(activity)))
            "photoBytes" -> engine(result) { PhotoStore.bytes(activity, call.argument<String>("id")!!) }
            "pickPhotos" -> pickPhotos(call.argument<Int>("max")!!, result)
            "pickBackground" -> pickBackground(result)
            "access" -> result.success(state(access(call)))
            "requestAccess" -> requestAccess(access(call), result)
            "openAccessSettings" -> {
                activity.startActivity(access(call).settings(activity))
                result.success(null)
            }
            "setAccent" -> engine(result) {
                AccentChoice.set(activity, call.argument<Number>("color")!!.toInt())
                null
            }
            "setFormat" -> engine(result) {
                Format.of(call.argument<String>("key")!!).set(activity, call.argument<String>("value")!!)
                null
            }
            "place" -> engine(result) { AppPlace.get(activity)?.toJson()?.toString() }
            "setPlace" -> engine(result) {
                AppPlace.set(activity, City.parse(JSONObject(call.argument<String>("city")!!)))
                null
            }
            "locate" -> locate(call.argument<String>("name")!!, result)
            "openLocationSettings" -> {
                activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                result.success(null)
            }
            "openAppSettings" -> {
                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
                result.success(null)
            }
            "launchTarget" -> {
                launchTargetRequested = true
                result.success(activity.launchTarget())
            }
            "finishConfigure" -> {
                val configure = activity as ConfigureActivity
                configure.complete(call.argument<String>("design")!!, style(call), content(call), tap(call))
                result.success(null)
            }
            else -> result.notImplemented()
        }
    }

    /** Answers with what [work] returns, in the order Dart asked, without holding up the screen. */
    private fun engine(result: MethodChannel.Result, on: Executor = Executor { Engine.inBackground(it::run) }, work: () -> Any?) = on.execute {
        try {
            val answer = work()
            main.post { result.success(answer) }
        } catch (e: RuntimeException) {
            Log.e("TesseraEngine", "The app's request failed", e)
            main.post { result.error("engine", e.toString(), null) }
        }
    }

    /**
     * Opens the system photo picker for up to [max] photos, then imports the
     * picks off the main thread. Replies with them as JSON, none when the
     * pick was cancelled; they last once a widget's content lists them.
     */
    private fun pickPhotos(max: Int, result: MethodChannel.Result) {
        activity.pickPhotos(max) { uris ->
            photoImport.execute {
                try {
                    val photos = JSONArray(PhotoStore.import(activity, uris, max).map { it.toJson() })
                    main.post { result.success(photos.toString()) }
                } catch (e: Exception) {
                    main.post { result.error("import", e.message, null) }
                }
            }
        }
    }

    /** Opens the photo picker for one image and stores it as a surface; replies with its id, or null when cancelled. */
    private fun pickBackground(result: MethodChannel.Result) {
        activity.pickPhotos(1) { uris ->
            val uri = uris.firstOrNull()
            if (uri == null) {
                result.success(null)
                return@pickPhotos
            }
            photoImport.execute {
                try {
                    val id = PhotoStore.importBackground(activity, uri)
                    main.post { result.success(id) }
                } catch (e: Exception) {
                    main.post { result.error("import", e.message, null) }
                }
            }
        }
    }

    /** "granted", "ask" (the system dialog will show) or "blocked" (only a settings page can grant it). */
    private fun state(access: Access): String {
        val permission = access.permission
        return when {
            access.granted(activity) -> "granted"
            permission == null -> "blocked"
            !activity.getSharedPreferences(PERMISSIONS, Context.MODE_PRIVATE).getBoolean("asked.${access.id}", false) -> "ask"
            activity.shouldShowRequestPermissionRationale(permission) -> "ask"
            else -> "blocked"
        }
    }

    private var pendingAccess: Pair<Access, MethodChannel.Result>? = null

    private fun requestAccess(access: Access, result: MethodChannel.Result) {
        check(pendingAccess == null) { "A permission is already being requested" }
        pendingAccess = access to result
        activity.getSharedPreferences(PERMISSIONS, Context.MODE_PRIVATE).edit().putBoolean("asked.${access.id}", true).apply()
        check(access.permissions.isNotEmpty()) { "${access.id} is granted in settings" }
        activity.requestPermissions(access.permissions.toTypedArray(), ACCESS_REQUEST)
    }

    fun onAccessAnswered() {
        // A process recreated while the dialog was open has no caller left to answer.
        val (access, result) = pendingAccess ?: return
        pendingAccess = null
        if (access.granted(activity)) access.onGranted(activity)
        result.success(state(access))
    }

    private var pendingLocation: Pair<String, MethodChannel.Result>? = null

    /** Answers with where the phone is, called [name], or with why that cannot be told. */
    private fun locate(name: String, result: MethodChannel.Result) {
        if (PhoneLocation.granted(activity)) return read(name, result)
        check(pendingLocation == null) { "The location is already being asked for" }
        pendingLocation = name to result
        activity.requestPermissions(arrayOf(PhoneLocation.PERMISSION), LOCATION_REQUEST)
    }

    fun onLocationAnswered() {
        // As in onAccessAnswered, a recreated process has no caller left.
        val (name, result) = pendingLocation ?: return
        pendingLocation = null
        when {
            PhoneLocation.granted(activity) -> read(name, result)
            // The system gives a reason to explain only while it will still ask.
            activity.shouldShowRequestPermissionRationale(PhoneLocation.PERMISSION) -> result.success(located("denied"))
            else -> result.success(located("blocked"))
        }
    }

    private fun read(name: String, result: MethodChannel.Result) {
        if (!PhoneLocation.enabled(activity)) return result.success(located("off"))
        PhoneLocation.read(activity, searching = true) { fix ->
            result.success(if (fix == null) located("noFix") else located("found", City.ofPhone(name, fix.latitude, fix.longitude)))
        }
    }

    private fun located(status: String, city: City? = null) = mapOf("status" to status, "city" to city?.toJson()?.toString())

    /**
     * Rebinds a placed widget; false when it is no longer on the home screen
     * (removed while its editor was open), in which case nothing is stored.
     */
    private fun bind(call: MethodCall): Boolean {
        val id = call.argument<Int>("id")!!
        val slot = Slots.placed(activity).firstOrNull { it.first == id }?.second ?: return false
        Instances.rebind(activity, id, call.argument<String>("design")!!, style(call))
        Engine.render(activity, id, slot = slot)
        Engine.onPlacementChanged(activity)
        return true
    }

    /** Changes what a tap on a placed widget opens; false when it is no longer on the home screen. */
    private fun setTap(call: MethodCall): Boolean {
        val id = call.argument<Int>("id")!!
        val slot = Slots.placed(activity).firstOrNull { it.first == id }?.second ?: return false
        Instances.put(activity, id, Engine.resolve(activity, id, slot).copy(tap = tap(call)))
        Engine.render(activity, id, slot = slot)
        return true
    }

    private fun tap(call: MethodCall): TapChoice? = call.argument<String>("tap")?.let { TapChoice.parse(JSONObject(it)) }

    /** The apps a widget's tap may open, by name. */
    private fun apps(): JSONArray {
        val byName = Collator.getInstance()
        return JSONArray(
            TapTargets.apps(activity)
                .map { it.loadLabel(activity.packageManager).toString() to ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
                .sortedWith { a, b -> byName.compare(a.first, b.first) }
                .map { (label, component) -> JSONObject().put("label", label).put("component", component.flattenToString()) },
        )
    }

    /** The icon of a launcher activity, or null when it was uninstalled since it was listed. */
    private fun appIcon(component: String, result: MethodChannel.Result) {
        val side = (ICON_DP * activity.resources.displayMetrics.density).roundToInt()
        painter.execute {
            val icon = try {
                activity.packageManager.getActivityIcon(checkNotNull(ComponentName.unflattenFromString(component)))
            } catch (_: PackageManager.NameNotFoundException) {
                main.post { result.success(null) }
                return@execute
            }
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            icon.setBounds(0, 0, side, side)
            icon.draw(Canvas(bitmap))
            engine(result, painter) { png(bitmap) }
        }
    }

    /** The bytes of a file the user picks, or null when the pick was cancelled. */
    private fun pickText(result: MethodChannel.Result) {
        activity.pickText { uri ->
            if (uri == null) {
                result.success(null)
                return@pickText
            }
            photoImport.execute {
                try {
                    val bytes = checkNotNull(activity.contentResolver.openInputStream(uri)) { "The file cannot be opened" }.use { it.readBytes() }
                    main.post { result.success(bytes) }
                } catch (e: Exception) {
                    main.post { result.error("read", e.message, null) }
                }
            }
        }
    }

    /** The placed widget named by `id`, or the next widget of the kind `design` shows. */
    private fun owner(call: MethodCall): ContentOwner = call.argument<Int>("id")?.let(ContentOwner::widget)
        ?: ContentOwner.draft(checkNotNull(ContentKind.of(Registry.design(call.argument<String>("design")!!).category)))

    private fun content(call: MethodCall): WidgetContent? = call.argument<String>("content")?.let { WidgetContent.parse(JSONObject(it)) }

    /** Stores what the user gave a widget and shows it; ignored once the widget has left the home screen. */
    private fun setContent(call: MethodCall) {
        val id = call.argument<Int>("id")
        val slot = Slots.placed(activity).firstOrNull { it.first == id }?.second
        if (id != null && slot == null) return
        ContentStore.write(activity, owner(call), content(call)!!)
        if (id != null) Engine.render(activity, id, slot = slot!!)
        dataChanged()
    }

    private fun access(call: MethodCall) = Access.of(call.argument<String>("id")!!)

    private fun style(call: MethodCall) = Style.parse(JSONObject(call.argument<String>("style")!!))

    private fun placed(): JSONArray = JSONArray(
        Slots.placed(activity).map { (id, slot) ->
            val binding = Engine.resolve(activity, id, slot)
            JSONObject()
                .put("id", id)
                .put("category", slot.category.id)
                .put("size", slot.size.id)
                .put("bound", binding.chosen)
                .put("design", binding.designId)
                .put("style", binding.style.toJson())
                .put("tap", binding.tap?.toJson() ?: JSONObject.NULL)
        },
    )

    private fun pin(call: MethodCall): Boolean {
        val manager = AppWidgetManager.getInstance(activity)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val design = Registry.design(call.argument<String>("design")!!)
        val size = SizeClass.entries.first { it.id == call.argument<String>("size")!! }
        val style = style(call)
        val content = content(call)
        val tap = tap(call)
        val slot = Slots.of(design.category, size)
        // The launcher appends EXTRA_APPWIDGET_ID to this intent, so it must be mutable.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        // The content waits in the vault: it can be larger than an intent may carry.
        val token = System.currentTimeMillis().toInt()
        val waiting = content?.let { ContentOwner.pin(token).also { owner -> ContentStore.write(activity, owner, content) } }
        val callback = PendingIntent.getBroadcast(
            activity,
            token,
            Intent(activity, PinReceiver::class.java)
                .putExtra(PinReceiver.EXTRA_DESIGN, design.id)
                .putExtra(PinReceiver.EXTRA_STYLE, style.toJson().toString())
                .putExtra(PinReceiver.EXTRA_TAP, tap?.toJson()?.toString())
                .putExtra(PinReceiver.EXTRA_CONTENT, token.takeIf { waiting != null }?.toString()),
            mutable or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val preview = Renderer.build(activity, design, style, size.widthDp.toFloat(), size.heightDp.toFloat(), null, data = previewData(design, content))
        val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
        val accepted = manager.requestPinAppWidget(slot.component(activity), extras, callback)
        if (!accepted) waiting?.let { ContentStore.remove(activity, it) }
        return accepted
    }

    /** Only from a window the user still sees: they may have gone on to another app by the time it is asked for. */
    private fun showHome() {
        if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        activity.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun previewData(design: WidgetDesign, content: WidgetContent?) =
        Data(activity).of(content ?: Engine.showcase(activity, design.category))

    /**
     * Draws the exact RemoteViews the launcher would get and flattens the
     * real view tree, so its overlays in the preview are the home-screen
     * pixels. The tree is attached off-screen because TextClock and
     * AnalogClock only read the time once attached.
     */
    private fun renderPreview(call: MethodCall, result: MethodChannel.Result) {
        val design = Registry.design(call.argument<String>("design")!!)
        val wDp = call.argument<Double>("widthDp")!!.toFloat()
        val hDp = call.argument<Double>("heightDp")!!.toFloat()
        val style = style(call)
        painter.execute {
            try {
                val content = content(call) ?: call.argument<Int>("id")?.let { ContentStore.read(activity, ContentOwner.widget(it)) }
                val views = Renderer.build(activity, design, style, wDp, hDp, null, data = previewData(design, content), bothThemes = false)
                main.post { flatten(views, wDp, hDp, result) }
            } catch (e: RuntimeException) {
                Log.e("TesseraPreview", "${design.id} could not be drawn", e)
                main.post { result.error("render", "${design.id}: $e", null) }
            }
        }
    }

    /** What [views] looks like once a launcher has inflated it, sent as a PNG. */
    private fun flatten(views: RemoteViews, wDp: Float, hDp: Float, result: MethodChannel.Result) {
        val density = activity.resources.displayMetrics.density
        val wPx = (wDp * density).roundToInt()
        val hPx = (hDp * density).roundToInt()
        val host = FrameLayout(activity).apply {
            translationX = -4f * (wPx + activity.resources.displayMetrics.widthPixels)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        val decor = activity.window.decorView as ViewGroup
        decor.addView(host, FrameLayout.LayoutParams(wPx, hPx))
        val view = views.apply(activity, host)
        host.addView(view, FrameLayout.LayoutParams(wPx, hPx))
        view.measure(View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, wPx, hPx)
        val bitmap = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        decor.removeView(host)
        engine(result, painter) { png(bitmap) }
    }

    private fun specimen(call: MethodCall): ByteArray {
        val density = activity.resources.displayMetrics.density
        val size = call.argument<Double>("size")!!.toFloat()
        val text = call.argument<String>("text")!!
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.typeface(activity, call.argument<String>("font")!!, call.argument<Int>("weight")!!)
            textSize = size * density
            color = call.argument<Number>("color")!!.toLong().toInt()
        }
        val fm = paint.fontMetrics
        val bitmap = Bitmap.createBitmap(
            paint.measureText(text).roundToInt().coerceAtLeast(1) + 2,
            (fm.descent - fm.ascent).roundToInt() + 2,
            Bitmap.Config.ARGB_8888,
        )
        Canvas(bitmap).drawText(text, 1f, 1f - fm.ascent, paint)
        return png(bitmap)
    }

    private fun png(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}

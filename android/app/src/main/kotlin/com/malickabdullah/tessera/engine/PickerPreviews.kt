package com.malickabdullah.tessera.engine

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.malickabdullah.tessera.data.AppPlace
import com.malickabdullah.tessera.R
import com.malickabdullah.tessera.data.ContentKind
import com.malickabdullah.tessera.data.Data
import java.time.ZonedDateTime

/**
 * What the launcher's widget picker shows for each slot: the widget a user
 * would get there, drawn by the same renderer in the chosen accent. Android
 * keeps the pictures, so each is sent once per [edition], and again when
 * Android no longer has it.
 * Launchers can show generated previews from Android 15;
 * before that they show the `previewImage` of the provider.
 */
object PickerPreviews {
    private const val PREFS = "tessera.previews"
    private const val WORK = "tessera.previews"

    fun sync(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PreviewWorker>().build())
    }

    /** The slots whose picture is missing or of another edition, each with the edition it needs. */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun outdated(context: Context, data: Data): Map<Slot, String> {
        val sent = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Android drops a provider's pictures when it reads the provider again, as it does while an update settles.
        val held = AppWidgetManager.getInstance(context).getInstalledProvidersForPackage(context.packageName, null)
            .filter { it.generatedPreviewCategories and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
            .map { it.provider.className }
            .toSet()
        val app = "${context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode}|${AccentChoice.get(context)}|${Format.all(context).values.joinToString()}|${AppPlace.get(context)}"
        return Slots.filled.associateWith { edition(app, it, data.of(Engine.showcase(context, it.category))) }
            .filter { (slot, edition) -> slot.provider.name !in held || sent.getString(slot.provider.name, null) != edition }
    }

    /** What a slot's picture depends on: [app], and whether a city's widget has its forecast to show yet. */
    private fun edition(app: String, slot: Slot, data: Data): String =
        if (ContentKind.of(slot.category) == ContentKind.CITY) "$app|${data.content.city?.key}|${data.weather != null}" else app

    class PreviewWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result {
            check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)
            val context = applicationContext
            val manager = AppWidgetManager.getInstance(context)
            val sent = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val data = Data(context)
            val now = ZonedDateTime.now()
            for ((slot, edition) in outdated(context, data)) {
                if (isStopped) return Result.success()
                val binding = Instances.default(context, Registry.defaultFor(slot))
                val views = Renderer.build(
                    context, Registry.design(binding.designId), binding.style,
                    slot.size.widthDp.toFloat(), slot.size.heightDp.toFloat(), click = null, now,
                    data.of(Engine.showcase(context, slot.category)), frame = R.layout.widget_preview,
                )
                // Refused once an app has sent too many in an hour; the work's backoff tries the rest again.
                if (!manager.setWidgetPreview(slot.component(context), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, views)) {
                    return Result.retry()
                }
                sent.edit().putString(slot.provider.name, edition).apply()
            }
            return Result.success()
        }
    }
}

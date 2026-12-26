package com.malickabdullah.tessera.engine

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.malickabdullah.tessera.R
import com.malickabdullah.tessera.data.Data
import java.time.ZonedDateTime

/**
 * What the launcher's widget picker shows for each slot: the widget a user
 * would get there, drawn by the same renderer in the chosen accent. Android
 * keeps the pictures, so each is sent once per app version and accent.
 * Launchers can show generated previews from Android 15;
 * before that they show the `previewImage` of the provider.
 */
object PickerPreviews {
    private const val PREFS = "tessera.previews"
    private const val WORK = "tessera.previews"

    fun sync(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || outdated(context).isEmpty()) return
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PreviewWorker>().build())
    }

    private fun outdated(context: Context): List<Slot> {
        val edition = edition(context)
        val sent = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Slots.filled.filter { sent.getString(it.provider.name, null) != edition }
    }

    private fun edition(context: Context) =
        "${context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode}|${AccentChoice.get(context)}"

    class PreviewWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result {
            check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM)
            val context = applicationContext
            val manager = AppWidgetManager.getInstance(context)
            val sent = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val data = Data(context)
            val now = ZonedDateTime.now()
            val edition = edition(context)
            for (slot in outdated(context)) {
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

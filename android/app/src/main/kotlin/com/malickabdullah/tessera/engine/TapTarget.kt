package com.malickabdullah.tessera.engine

import android.app.PendingIntent
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import java.time.ZonedDateTime
import org.json.JSONObject

/** What the user chose a tap on a placed widget to open. A widget without a choice opens its editor. */
sealed interface TapChoice {
    fun toJson(): JSONObject

    data class Page(val id: String) : TapChoice {
        override fun toJson(): JSONObject = JSONObject().put("page", id)
    }

    /** An installed app, by its launcher activity. */
    data class App(val component: ComponentName) : TapChoice {
        override fun toJson(): JSONObject = JSONObject().put("app", component.flattenToString())
    }

    companion object {
        fun parse(json: JSONObject): TapChoice = if (json.has("page")) {
            Page(json.getString("page"))
        } else {
            App(checkNotNull(ComponentName.unflattenFromString(json.getString("app"))))
        }
    }
}

/**
 * A page of the phone that widgets of [category] may open. The [id] is stored
 * with widgets, so it never changes.
 */
class PhonePage(val id: String, val category: Category, val label: String, val intent: (ZonedDateTime) -> Intent)

object TapTargets {
    /** The app the phone uses for [category], such as its music app. */
    private fun appFor(category: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category)

    /** Each of these needs its match in the manifest's queries. */
    val pages = listOf(
        PhonePage("alarms", Category.CLOCK, "Alarms") { Intent(AlarmClock.ACTION_SHOW_ALARMS) },
        PhonePage("battery", Category.BATTERY, "Battery settings") { Intent(Intent.ACTION_POWER_USAGE_SUMMARY) },
        PhonePage("calendar", Category.CALENDAR, "Calendar") { now ->
            // Noon of the day drawn: the calendar opens on that day, and the intent changes only with it.
            val noon = now.toLocalDate().atTime(12, 0).atZone(now.zone).toInstant().toEpochMilli()
            val time = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
            Intent(Intent.ACTION_VIEW, ContentUris.appendId(time, noon).build())
        },
        PhonePage("weather", Category.WEATHER, "Weather app") { appFor(Intent.CATEGORY_APP_WEATHER) },
        PhonePage("gallery", Category.PHOTO, "Gallery") { appFor(Intent.CATEGORY_APP_GALLERY) },
        PhonePage("wifi", Category.NETWORK, "Wi-Fi settings") { Intent(Settings.ACTION_WIFI_SETTINGS) },
        PhonePage("data", Category.NETWORK, "Data usage") { Intent(Settings.ACTION_DATA_USAGE_SETTINGS) },
        PhonePage("settings", Category.DEVICE, "Phone settings") { Intent(Settings.ACTION_SETTINGS) },
        PhonePage("music", Category.MUSIC, "Music app") { appFor(Intent.CATEGORY_APP_MUSIC) },
        PhonePage("fitness", Category.HABITS, "Fitness app") { appFor(Intent.CATEGORY_APP_FITNESS) },
    )

    /** The pages of [category] this phone can open. */
    fun offered(context: Context, category: Category): List<PhonePage> =
        pages.filter { it.category == category && opens(context, it.intent(ZonedDateTime.now())) }

    /**
     * Whether a widget's tap may start [intent]: something answers it, and asks
     * no permission Tessera lacks. Some clock apps guard their alarm list so.
     */
    private fun opens(context: Context, intent: Intent): Boolean {
        val activity = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo ?: return false
        val permission = activity.permission
        return activity.exported && (permission == null || context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED)
    }

    private fun launcher() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    /** Every launcher activity of every other app. */
    fun apps(context: Context): List<ResolveInfo> =
        context.packageManager.queryIntentActivities(launcher(), 0).filter { it.activityInfo.packageName != context.packageName }

    private fun installed(context: Context, component: ComponentName): Boolean =
        context.packageManager.queryIntentActivities(launcher().setPackage(component.packageName), 0)
            .any { it.activityInfo.name == component.className }

    /** What [choice] starts, or null when this phone no longer has it. */
    private fun intent(context: Context, choice: TapChoice, now: ZonedDateTime): Intent? = when (choice) {
        is TapChoice.Page -> pages.first { it.id == choice.id }.intent(now).takeIf { opens(context, it) }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // As a launcher starts it, so a running app comes forward as it was left.
        is TapChoice.App -> launcher().setComponent(choice.component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            .takeIf { installed(context, choice.component) }
    }

    /**
     * What a tap on widget [id] does: the user's [choice], and the widget's
     * editor without one or once its page or app is gone. The widget id is the
     * request code, so no two widgets share a PendingIntent.
     */
    fun pendingIntent(context: Context, id: Int, choice: TapChoice?, now: ZonedDateTime): PendingIntent {
        val chosen = choice?.let { intent(context, it, now) } ?: return WidgetTap.pendingIntent(context, id)
        return PendingIntent.getActivity(context, id, chosen, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

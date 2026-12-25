package com.malickabdullah.tessera.engine

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.work.ExistingWorkPolicy
import com.malickabdullah.tessera.data.CalendarSource
import org.json.JSONArray
import org.json.JSONObject

/**
 * Something the user must allow before a widget can show its data. A design
 * names it in [WidgetDesign.access], or an option in [Toggle.Switch.access],
 * and the editor then explains it and asks: nothing is asked for until a
 * widget needs it.
 */
enum class Access(
    val id: String,
    val title: String,
    /** Shown while access is on; null where there is nothing to say then. */
    private val on: String?,
    private val off: String,
    private val blocked: String,
    /** Headline and points of the sheet shown before the system asks. */
    private val pitch: String,
    private val points: List<String>,
    /** The runtime permission behind it; null when only a system settings page can grant it. */
    val permission: String?,
) {
    CALENDAR(
        "calendar", "Calendar",
        on = "Connected. Events from the calendars on this phone appear on the widget.",
        off = "Showing the date only. Connect your calendar to see events.",
        blocked = "Calendar access is off. Turn it on in settings to see events.",
        pitch = "Show your events on widgets",
        points = listOf(
            "Tessera reads the title, time, place and colour of your next two weeks of events to draw them.",
            "Everything stays on this phone. Nothing is uploaded or synced.",
            "Read-only: Tessera cannot add, change or delete events.",
            "You can turn access off at any time in system settings.",
        ),
        permission = Manifest.permission.READ_CALENDAR,
    ) {
        override fun granted(context: Context) = CalendarSource.granted(context)

        override fun onGranted(context: Context) {
            Work.armCalendarTrigger(context, ExistingWorkPolicy.KEEP)
            Engine.refresh(context, Signal.CALENDAR)
        }
    },

    /** Granted at install except on Android 12, where the user can take it away. */
    EXACT_ALARM(
        "exact_alarm", "Keeping time",
        on = null,
        off = "Allow alarms in settings so the clock can change as each minute turns.",
        blocked = "Allow alarms in settings so the clock can change as each minute turns.",
        pitch = "Keep the clock on time",
        points = listOf("Tessera redraws the clock once a minute, and never wakes the phone to do it."),
        permission = null,
    ) {
        override fun granted(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

        override fun onGranted(context: Context) = Engine.renderAll(context)

        override fun settings(context: Context): Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context))
        } else {
            error("Exact alarms need no access before Android 12")
        }
    },

    /** Without it the live service still runs, but its notification and Turn off button stay hidden. */
    NOTIFICATIONS(
        "notifications", "Notifications",
        on = null,
        off = "Allow notifications to see when live speed is running and turn it off from there.",
        blocked = "Notifications are off, so live speed runs without showing its notification.",
        pitch = "Show when live speed is running",
        points = listOf(
            "Android asks for a notification while an app keeps working in the background. This one is silent and has a Turn off button.",
            "Live speed works without it. You can then turn it off here.",
        ),
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null,
    ) {
        override fun granted(context: Context) = permission == null ||
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

        /** A notification posted while access was off is not shown until it is posted again. */
        override fun onGranted(context: Context) = LiveService.sync(context)
    },

    /** A special access, granted on its own settings page. */
    USAGE(
        "usage", "Usage access",
        on = "Connected. Figures are read from this phone and stay on it.",
        off = "Allow usage access in settings so this widget has something true to show.",
        blocked = "Allow Tessera under usage access in settings. It reads how long apps are on screen and how much data and space they take, on this phone only.",
        pitch = "Show how the phone is used",
        points = listOf("Android's own figures, read on this phone and never uploaded.", "You can turn access off at any time."),
        permission = null,
    ) {
        override fun granted(context: Context): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        override fun onGranted(context: Context) = Engine.renderAll(context)

        override fun settings(context: Context) = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    },

    /** Lets Tessera count notifications and see what is playing. */
    NOTIFICATION_ACCESS(
        "notification_access", "Notification access",
        on = "Connected. Nothing a notification says is kept or leaves this phone.",
        off = "Allow notification access in settings so this widget has something true to show.",
        blocked = "Allow Tessera under notification access in settings. It counts notifications and reads the name of what is playing, and keeps none of their words. " +
            "If Android says the setting is restricted, first allow restricted settings from Tessera's app info.",
        pitch = "Count notifications and show what is playing",
        points = listOf("Android gives this through notification access.", "Tessera never stores or sends what a notification says."),
        permission = null,
    ) {
        override fun granted(context: Context): Boolean {
            val component = ComponentName(context, NotificationWatch::class.java)
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == component }
        }

        override fun onGranted(context: Context) = Engine.renderAll(context)

        override fun settings(context: Context): Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(context, NotificationWatch::class.java).flattenToString(),
            )
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    },

    /** Health Connect. Background reading, which a widget needs, exists from Android 15. */
    STEPS(
        "steps", "Steps",
        on = "Connected. Steps come from Health Connect on this phone.",
        off = "Allow Tessera to read steps from Health Connect.",
        blocked = "Steps need Android 15 or later, with Tessera allowed to read steps, in the background too, in Health Connect.",
        pitch = "Show your steps",
        points = listOf(
            "Tessera reads today's step count from Health Connect, also while the app is closed, to keep the widget current.",
            "Read-only, and nothing leaves this phone.",
        ),
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) "android.permission.health.READ_STEPS" else null,
    ) {
        override val permissions: List<String>
            get() = listOfNotNull(permission) +
                if (permission == null) emptyList() else listOf("android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND")

        override fun granted(context: Context) = permission != null &&
            permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

        override fun onGranted(context: Context) = Engine.renderAll(context)
    },

    /** Nearby devices, for the battery of connected accessories. Granted at install before Android 12. */
    BLUETOOTH(
        "bluetooth", "Nearby devices",
        on = "Connected. Accessories that report a battery are listed.",
        off = "Allow nearby devices to list the batteries of connected accessories.",
        blocked = "Nearby devices is off. Turn it on in settings to list connected accessories.",
        pitch = "Show the batteries of your accessories",
        points = listOf(
            "Tessera asks connected Bluetooth devices for their battery level. It does not scan for devices or read your location.",
            "Only devices that offer the standard battery service answer; Android gives apps no level for the others.",
        ),
        permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_CONNECT else null,
    ) {
        override fun granted(context: Context) = permission == null ||
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

        override fun onGranted(context: Context) = Engine.refresh(context, Signal.LINKS)
    },
    ;

    /** Every runtime permission the system dialog asks for. */
    open val permissions: List<String> get() = listOfNotNull(permission)

    abstract fun granted(context: Context): Boolean

    /** Catches widgets up right after the user allowed it. */
    abstract fun onGranted(context: Context)

    /** The system page where it can be turned on once the system no longer asks. */
    open fun settings(context: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))

    protected fun packageUri(context: Context): Uri = Uri.fromParts("package", context.packageName, null)

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("on", on ?: JSONObject.NULL).put("off", off).put("blocked", blocked)
        .put("pitch", pitch).put("points", JSONArray(points))

    companion object {
        fun of(id: String) = entries.first { it.id == id }
    }
}

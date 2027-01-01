package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Format
import java.time.ZonedDateTime
import kotlin.properties.PropertyDelegateProvider

/**
 * A source of live data a design can draw. Sources read at render time so a
 * bitmap is never older than the render that produced it; sources that need
 * the network (weather) read a cache that a worker keeps fresh.
 */
interface DataSource<T> {
    fun read(context: Context): T
}

/**
 * What one widget can draw: its [own] content, and every source of the phone.
 * Each source is read at most once, and only if a design asks. A pass over
 * several widgets makes one with [of] for each, and they share the readings.
 * Open so the screenshot tests can substitute fixed data for every source.
 */
open class Data private constructor(
    private val context: Context,
    private val own: WidgetContent,
    private val readings: MutableMap<String, Lazy<*>>,
) {
    constructor(context: Context) : this(context, WidgetContent.EMPTY, HashMap())

    /** The same readings for a widget with this content. */
    fun of(own: WidgetContent) = Data(context, own, readings)

    /** A reading that is the same for every widget; one that depends on [content] is `by lazy`. */
    private fun <T> shared(read: () -> T) = PropertyDelegateProvider<Data, Lazy<T>> { _, property ->
        @Suppress("UNCHECKED_CAST")
        readings.getOrPut(property.name) { lazy(read) } as Lazy<T>
    }

    /** The app's formats, which a widget without its own follows. */
    open val formats: Map<Format, String> by shared { Format.all(context) }
    /** The app's place, which content without its own follows. */
    private val place: City? by shared { AppPlace.get(context) }
    open val content: Content get() = if (own.content.city != null) own.content else own.content.copy(city = place)
    open val photos: PhotoAlbum get() = own.photos
    open val battery: BatteryState by shared { BatterySource.read(context) }
    open val batteryHistory: List<BatterySample> by shared { BatteryHistory.read(context) }
    open val weather: WeatherState? by lazy { content.city?.let { WeatherSource.read(context, it) } }
    open val air: AirState? by lazy { content.city?.let { AirSource.read(context, it) } }
    open val nextAlarm: NextAlarm? by shared { AlarmSource.read(context) }
    open val calendar: CalendarState by shared { CalendarSource.read(context) }
    open val skyPlace: SkyPlace? by lazy { content.city?.let { SkyPlace(it.name, it.latitude, it.longitude, it.zone, zoned = it.zoneName != null) } }
    open val storage: StorageState by shared { StorageSource.read(context) }
    open val memory: MemoryState by shared { MemorySource.read(context) }
    open val network: NetworkState by shared { NetworkSource.read(context) }
    open val mobileSignal: MobileSignal? by shared { MobileSignalSource.read(context) }
    open val dataUsage: UsageHistory? by shared { DataUsage.read(context) }
    open val speed: SpeedState? by shared { SpeedSource.read(context) }
    open val exactAlarms: Boolean by shared { Access.EXACT_ALARM.granted(context) }
    open val uptimeMs: Long by shared { UptimeSource.read(context) }

    /** A photo's JPEG, read when a design draws it rather than with the album. */
    open fun photo(photo: Photo): ByteArray = PhotoStore.bytes(context, photo.id)

    /** The JPEG of the photo surface with id [id]. */
    open fun background(id: String): ByteArray = PhotoStore.background(context, id)

    // Phone, phone use, music and habits.
    open val screenUse: ScreenUse? by shared { ScreenUseSource.read(context, ZonedDateTime.now()) }
    open val notifications: NotificationDay? by shared { NotificationLog.read(context, ZonedDateTime.now()) }
    open val media: MediaState? by shared { MediaSource.read(context) }
    open val steps: StepsDay? by shared { StepsSource.read(context, ZonedDateTime.now()) }
    open val linkedBatteries: List<LinkedBattery> by shared { LinkedBatteries.read(context) }
    open val switches: SwitchState by shared { SwitchSource.read(context) }
    open val marks: Marks by shared { MarkStore.read(context) }
    open val storageShares: StorageShares? by shared { StorageSharesSource.read(context) }

    private val months: HashMap<Int, MonthData?> by shared { HashMap() }

    /** Mobile data of the plan month that renews on [startDay]. */
    open fun monthData(startDay: Int): MonthData? =
        months.getOrPut(startDay) { MonthDataSource.read(context, startDay, ZonedDateTime.now()) }
}

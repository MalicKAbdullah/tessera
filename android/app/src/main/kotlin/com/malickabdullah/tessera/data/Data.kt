package com.malickabdullah.tessera.data

import android.content.Context
import com.malickabdullah.tessera.engine.Access
import java.time.ZonedDateTime

/**
 * A source of live data a design can draw. Sources read at render time so a
 * bitmap is never older than the render that produced it; sources that need
 * the network (weather) read a cache that a worker keeps fresh.
 */
interface DataSource<T> {
    fun read(context: Context): T
}

/**
 * Per-render view of every source, each read at most once and only if a design asks.
 * Open so the screenshot tests can substitute fixed data for every source.
 */
open class Data(private val context: Context) {
    open val battery: BatteryState by lazy { BatterySource.read(context) }
    open val batteryHistory: List<BatterySample> by lazy { BatteryHistory.read(context) }
    open val weather: WeatherState? by lazy { WeatherSource.read(context) }
    open val nextAlarm: NextAlarm? by lazy { AlarmSource.read(context) }
    open val content: Content by lazy { ContentSource.read(context) }
    open val photos: PhotoAlbum by lazy { PhotoStore.read(context) }
    open val calendar: CalendarState by lazy { CalendarSource.read(context) }
    open val skyPlace: SkyPlace? by lazy { SkyPlaceSource.read(context) }
    open val storage: StorageState by lazy { StorageSource.read(context) }
    open val memory: MemoryState by lazy { MemorySource.read(context) }
    open val network: NetworkState by lazy { NetworkSource.read(context) }
    open val dataUsage: UsageHistory? by lazy { DataUsage.read(context) }
    open val speed: SpeedState? by lazy { SpeedSource.read(context) }
    open val exactAlarms: Boolean by lazy { Access.EXACT_ALARM.granted(context) }
    open val uptimeMs: Long by lazy { UptimeSource.read(context) }

    /** A photo's JPEG, read when a design draws it rather than with the album. */
    open fun photo(photo: Photo): ByteArray = PhotoStore.bytes(context, photo.id)

    /** The JPEG of the photo surface with id [id]. */
    open fun background(id: String): ByteArray = PhotoStore.background(context, id)

    // Phone, phone use, music and habits.
    open val screenUse: ScreenUse? by lazy { ScreenUseSource.read(context, ZonedDateTime.now()) }
    open val notifications: NotificationDay? by lazy { NotificationLog.read(context, ZonedDateTime.now()) }
    open val media: MediaState? by lazy { MediaSource.read(context) }
    open val steps: StepsDay? by lazy { StepsSource.read(context, ZonedDateTime.now()) }
    open val linkedBatteries: List<LinkedBattery> by lazy { LinkedBatteries.read(context) }
    open val switches: SwitchState by lazy { SwitchSource.read(context) }
    open val marks: Marks by lazy { MarkStore.read(context) }
    open val mobileSignal: MobileSignal? by lazy { MobileSignalSource.read(context) }
    open val storageShares: StorageShares? by lazy { StorageSharesSource.read(context) }

    private val months = HashMap<Int, MonthData?>()

    /** Mobile data of the plan month that renews on [startDay]. */
    open fun monthData(startDay: Int): MonthData? =
        months.getOrPut(startDay) { MonthDataSource.read(context, startDay, ZonedDateTime.now()) }
}

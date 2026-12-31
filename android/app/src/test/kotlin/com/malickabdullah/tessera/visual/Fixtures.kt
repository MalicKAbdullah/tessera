package com.malickabdullah.tessera.visual

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.malickabdullah.tessera.data.AirHour
import com.malickabdullah.tessera.data.AirState
import com.malickabdullah.tessera.data.AppUse
import com.malickabdullah.tessera.data.BatterySample
import com.malickabdullah.tessera.data.BatteryState
import com.malickabdullah.tessera.data.CalendarEvent
import com.malickabdullah.tessera.data.CalendarState
import com.malickabdullah.tessera.data.ChecklistItem
import com.malickabdullah.tessera.data.City
import com.malickabdullah.tessera.data.Content
import com.malickabdullah.tessera.data.CountdownEvent
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.DayForecast
import com.malickabdullah.tessera.data.DayUse
import com.malickabdullah.tessera.data.DeviceKind
import com.malickabdullah.tessera.data.HourForecast
import com.malickabdullah.tessera.data.HourUsage
import com.malickabdullah.tessera.data.LinkedBattery
import com.malickabdullah.tessera.data.Marks
import com.malickabdullah.tessera.data.MediaState
import com.malickabdullah.tessera.data.MemoryState
import com.malickabdullah.tessera.data.MobileSignal
import com.malickabdullah.tessera.data.MonthData
import com.malickabdullah.tessera.data.NetworkState
import com.malickabdullah.tessera.data.NextAlarm
import com.malickabdullah.tessera.data.NotificationDay
import com.malickabdullah.tessera.data.Photo
import com.malickabdullah.tessera.data.PhotoAlbum
import com.malickabdullah.tessera.data.PlugType
import com.malickabdullah.tessera.data.Ringer
import com.malickabdullah.tessera.data.ScreenUse
import com.malickabdullah.tessera.data.SkyPlace
import com.malickabdullah.tessera.data.Speed
import com.malickabdullah.tessera.data.SpeedMeter
import com.malickabdullah.tessera.data.SpeedState
import com.malickabdullah.tessera.data.StepsDay
import com.malickabdullah.tessera.data.StorageShares
import com.malickabdullah.tessera.data.StorageState
import com.malickabdullah.tessera.data.SwitchState
import com.malickabdullah.tessera.data.Track
import com.malickabdullah.tessera.data.Transport
import com.malickabdullah.tessera.data.UsageHistory
import com.malickabdullah.tessera.data.WeatherState
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** The data a screenshot shows. Categories list the states that change what they draw. */
enum class DataState(val id: String) {
    FULL("full"),
    EMPTY("empty"),
    /** Calendar permission denied; weather city set but no forecast fetched yet. */
    DENIED("denied"),
    /** Weather fetched hours ago (offline); device network offline. */
    STALE("stale"),
    CHARGING("charging"),
    /** Live updates on, with half a minute of speeds measured. */
    LIVE("live"),
    /** Live updates on, before the first speed. */
    MEASURING("measuring"),
    /** The longest content each category can meet, late on a Wednesday in September. */
    LONG("long"),
    /** [LONG] on a 12-hour clock. */
    LONG12("long12"),
    ;

    val long: Boolean get() = this == LONG || this == LONG12
    val live: Boolean get() = this == LIVE || this == MEASURING
    val now: ZonedDateTime
        get() = when (this) {
            LONG -> Fixed.now.withHour(23).withMinute(58)
            LONG12 -> Fixed.now.withHour(22).withMinute(8)
            else -> Fixed.now
        }
}

/** Every screenshot is taken at this instant: a Wednesday morning in Berlin. */
object Fixed {
    val zone: ZoneId = ZoneId.of("Europe/Berlin")
    val now: ZonedDateTime = ZonedDateTime.of(2026, 9, 30, 9, 41, 0, 0, zone)
    val today: LocalDate = now.toLocalDate()
    val berlin = City("Berlin", "Germany", 52.52, 13.405, "Europe/Berlin")

    private fun at(day: Long, h: Int, m: Int) = today.plusDays(day).atTime(h, m).atZone(zone).toInstant()

    private fun event(title: String, day: Long, h: Int, m: Int, minutes: Long, color: Long, location: String = "") =
        CalendarEvent(title, at(day, h, m), at(day, h, m).plus(Duration.ofMinutes(minutes)), false, color.toInt(), location)

    private fun allDay(title: String, day: Long, color: Long) =
        CalendarEvent(title, at(day, 0, 0), at(day + 1, 0, 0), true, color.toInt(), "")

    val events = listOf(
        event("Standup", 0, 9, 0, 15, 0xFF4F7BFF),
        event("Design review", 0, 10, 30, 45, 0xFF8F7BFF, "Studio 4"),
        event("Lunch with Maya", 0, 12, 30, 60, 0xFF3DBE8B, "Café Kōya"),
        event("Ship v0.2", 0, 15, 0, 90, 0xFF4F7BFF),
        event("Climbing", 0, 18, 30, 90, 0xFFE0A63A, "Boulderklub"),
        allDay("Offsite", 1, 0xFF8F7BFF),
        event("1:1 with Sam", 1, 14, 0, 30, 0xFF4F7BFF),
        event("Flight to Lisbon", 2, 7, 10, 150, 0xFF3DBE8B, "BER T1"),
        event("Dinner at Tasca", 2, 20, 0, 120, 0xFFE0A63A, "Alfama"),
        event("Dentist", 5, 8, 30, 45, 0xFF4F7BFF),
        event("Quarterly planning", 7, 10, 0, 120, 0xFF8F7BFF),
        event("Half marathon", 11, 9, 0, 180, 0xFF3DBE8B),
    )

    fun weather(age: Duration): WeatherState {
        val offset = zone.rules.getOffset(now.toInstant()).totalSeconds
        val start = today.atStartOfDay()
        val codes = listOf(1, 1, 2, 2, 3, 3, 61, 61, 3, 2, 1, 0)
        val hourly = (0 until 48).map { i ->
            val t = start.plusHours(i.toLong())
            val temp = 13f + 6f * sin(((i % 24) - 9) / 24.0 * 2 * PI).toFloat() - (i / 24) * 1.2f
            val rain = listOf(0, 0, 5, 10, 20, 35, 70, 60, 25, 10, 5, 0)[(i / 2) % 12]
            HourForecast(t, temp, codes[(i / 2) % 12], rain, listOf(0f, 0f, 0f, 0f, 0f, 0.2f, 1.4f, 3.1f, 4.2f, 2.3f, 0.9f, 0f)[i % 12], max(0f, 5f - abs(i % 24 - 13)))
        }
        val dayCodes = listOf(2, 61, 3, 0, 1, 80, 71)
        val daily = (0 until 7).map { d ->
            val date = today.plusDays(d.toLong())
            DayForecast(
                date, dayCodes[d], 19f - d * 0.8f + (d % 3), 9f - d * 0.5f,
                date.atTime(LocalTime.of(7, 12 + d)), date.atTime(LocalTime.of(18, 58 - 2 * d)),
                4.5f - d * 0.3f, listOf(10, 70, 40, 0, 5, 60, 30)[d],
            )
        }
        return WeatherState(
            city = berlin.name, fetchedAt = now.toInstant().minus(age), temperature = 16.4f, feelsLike = 15.1f,
            humidity = 62, windKmh = 14f, windDirection = 240, gustsKmh = 31f, pressureHpa = 1016f, code = 2,
            isDay = true, uv = 3.2f, hourly = hourly, daily = daily, utcOffsetSeconds = offset,
        )
    }

    val fullContent = Content(
        note = "Good design is as little design as possible.",
        noteAuthor = "Dieter Rams",
        countdownTitle = "Lisbon",
        countdownDate = LocalDate.of(2026, 11, 14),
        countdownStart = LocalDate.of(2026, 8, 1),
        events = listOf(
            CountdownEvent("Maya's birthday", LocalDate.of(2026, 10, 12)),
            CountdownEvent("Half marathon", LocalDate.of(2026, 10, 11)),
            CountdownEvent("New Year", LocalDate.of(2027, 1, 1)),
        ),
        checklist = listOf(
            ChecklistItem("Book flights", true),
            ChecklistItem("Renew passport", true),
            ChecklistItem("Pack the camera", false),
            ChecklistItem("Water the plants", false),
            ChecklistItem("Call Mum", false),
        ),
        city = berlin,
        ownQuotes = false,
        quotes = emptyList(),
    )

    val emptyContent = Content.EMPTY

    private const val LONG_CITY = "Llanfairpwllgwyngyll"
    private const val LONG_TITLE = "Grandmother Wilhelmina's ninetieth birthday weekend"

    val longContent = Content(
        note = "Wednesday: collect the dry cleaning, water the tomatoes, and ring Wilhelmina about the ninetieth birthday arrangements.",
        noteAuthor = "Wolfgang Amadeus Mozart",
        countdownTitle = LONG_TITLE,
        countdownDate = LocalDate.of(2029, 9, 30),
        countdownStart = LocalDate.of(2026, 8, 1),
        events = listOf(
            CountdownEvent(LONG_TITLE, LocalDate.of(2029, 9, 30)),
            CountdownEvent("International Mathematics Symposium", LocalDate.of(2028, 12, 28)),
            CountdownEvent("Wednesday pottery workshop", LocalDate.of(2027, 9, 30)),
        ),
        checklist = listOf(
            ChecklistItem("Collect the dry cleaning on Wednesday", false),
            ChecklistItem("Water the tomatoes and the strawberries", false),
            ChecklistItem("Ring Wilhelmina about the arrangements", true),
            ChecklistItem("Renew the international driving permit", false),
            ChecklistItem("Book the accommodation for September", false),
        ),
        city = City(LONG_CITY, "United Kingdom", 53.22, -4.2, "Europe/London"),
        ownQuotes = false,
        quotes = emptyList(),
    )

    val longEvents = events.map { it.copy(title = "Quarterly ${it.title} with the Wednesday working group", location = "Conference Room Wolfgang") }

    /** A day of hourly readings from midnight; [DataState.LONG] is past the top of both scales' last bounds. */
    fun air(state: DataState): AirState {
        val worst = state.long
        val hours = (0 until 48).map { AirHour(today.atStartOfDay().plusHours(it.toLong()), if (worst) 412 else 42, if (worst) 134 else 31) }
        return AirState(hours, zone.rules.getOffset(now.toInstant()).totalSeconds)
    }

    fun freezingWeather(at: ZonedDateTime): WeatherState {
        val base = weather(Duration.ofMinutes(12))
        return base.copy(
            city = LONG_CITY, fetchedAt = at.toInstant().minus(Duration.ofMinutes(12)), temperature = -28.4f, feelsLike = -38.2f,
            humidity = 100, windKmh = 118f, gustsKmh = 188f, pressureHpa = 1084f, uv = 11.4f,
            hourly = base.hourly.map { it.copy(temperature = -28f, precipitationChance = 100) },
            daily = base.daily.map { it.copy(high = -18f, low = -28f, precipitationChance = 100) },
        )
    }

    /** Traffic in every hour of today up to [last], at most [peak] bytes in one. */
    fun traffic(last: Int, peak: Long): List<HourUsage> = (0..last).map { hour ->
        val share = 0.08 + 0.92 * abs(sin(hour * 0.9 + 0.4))
        HourUsage(today.atTime(hour, 0), (peak * share).toLong(), (peak * share * 0.2).toLong())
    }

    /** Half a minute of a large download with a steady upload. */
    const val LONG_TRACK = "Symphony number forty in G minor, the Wednesday rehearsal recording"

    /** A morning with a busy half hour, a week of earlier days, and four apps. */
    fun screenUse(today: LocalDate, long: Boolean): ScreenUse {
        val hourly = listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.12, 0.5, 0.92, 0.4)
        fun day(date: LocalDate, share: Double, unlocks: Int) = DayUse(
            date,
            List(96) { (900 * (hourly.getOrElse(it / 4) { if (date == today) 0.0 else 0.3 }) * share).toInt().coerceAtMost(900) },
            List(unlocks) { 360 + it * 220 / unlocks.coerceAtLeast(1) },
        )
        val past = (1L..13L).map { day(today.minusDays(it), 0.7 + 0.5 * abs(sin(it * 1.3)), 43) }
        val now = if (long) DayUse(today, List(96) { 900 }, List(188) { it * 7 }) else day(today, 0.9, 34)
        val names = if (long) listOf("Wolfgang's Wednesday Planner", "Grandmother's Recipe Book", "International Messenger", "Navigation") else
            listOf("Chrome", "WhatsApp", "YouTube", "Maps")
        val minutes = if (long) listOf(888, 488, 188, 88) else listOf(41, 28, 22, 9)
        return ScreenUse(now, past, names.zip(minutes).map { AppUse(it.first, it.second) })
    }

    val speeds: List<Speed> = (0 until SpeedMeter.WINDOW).map { i ->
        Speed((82e6 * (0.25 + 0.75 * abs(sin(i * 0.52 + 0.3)))).toLong(), (14e6 * (0.4 + 0.6 * abs(sin(i * 0.7)))).toLong())
    }.dropLast(1) + Speed(82_400_000, 14_200_000)

    /** A day of samples every 15 minutes: charged overnight, draining since 7:00. */
    val history: List<BatterySample> = run {
        val end = now.toEpochSecond() / 60
        (0..96).map { i ->
            val minute = end - (96 - i) * 15L
            val t = ZonedDateTime.ofInstant(java.time.Instant.ofEpochSecond(minute * 60), zone)
            val h = t.hour + t.minute / 60f + if (t.toLocalDate().isBefore(today)) -24f else 0f
            when {
                h < 0.5f -> BatterySample(minute, (58 - (h + 14.5f) * 2.2f).toInt().coerceIn(20, 100), false)
                h < 6.5f -> BatterySample(minute, (26 + (h - 0.5f) * 14f).toInt().coerceAtMost(100), true)
                h < 7f -> BatterySample(minute, 100, true)
                else -> BatterySample(minute, (100 - (h - 7f) * 13.5f).toInt(), false)
            }
        }
    }
}

/** Data with every source fixed; nothing reads the device. */
open class FixedData(context: Context, state: DataState, private val photoDir: File) : Data(context) {
    private val empty = state == DataState.EMPTY

    override fun photo(photo: Photo): ByteArray = File(photoDir, "${photo.id}.jpg").readBytes()

    override val battery = when (state) {
        DataState.CHARGING -> BatteryState(82, true, false, PlugType.AC, 33.4f, 4210, "Good", 38L * 60_000)
        DataState.LONG, DataState.LONG12 -> BatteryState(100, true, false, PlugType.WIRELESS, 48.8f, 4488, "Overheating", 888L * 60_000)
        DataState.EMPTY -> BatteryState(9, false, false, PlugType.NONE, 29.0f, 3610, "Good", null)
        else -> BatteryState(64, false, false, PlugType.NONE, 31.5f, 3920, "Good", null)
    }
    override val batteryHistory = if (empty) emptyList() else Fixed.history
    override val content = when {
        empty -> Fixed.emptyContent
        state.long -> Fixed.longContent
        else -> Fixed.fullContent
    }
    override val weather: WeatherState? = when (state) {
        DataState.FULL -> Fixed.weather(Duration.ofMinutes(12))
        DataState.STALE -> Fixed.weather(Duration.ofHours(5))
        DataState.LONG, DataState.LONG12 -> Fixed.freezingWeather(state.now)
        else -> null
    }
    override val air = if (state == DataState.FULL || state.long) Fixed.air(state) else null
    override val nextAlarm = if (empty) null else NextAlarm(Fixed.today.plusDays(1).atTime(7, 0).atZone(Fixed.zone).toInstant())
    override val photos: PhotoAlbum by lazy { if (empty) PhotoAlbum(emptyList(), "") else TestPhotos.album(photoDir) }
    override val calendar = when (state) {
        DataState.DENIED -> CalendarState(false, emptyList())
        DataState.EMPTY -> CalendarState(true, emptyList())
        DataState.LONG, DataState.LONG12 -> CalendarState(true, Fixed.longEvents)
        else -> CalendarState(true, Fixed.events)
    }
    override val skyPlace = if (empty) null else SkyPlace(Fixed.berlin.name, Fixed.berlin.latitude, Fixed.berlin.longitude, Fixed.berlin.zone, zoned = true)
    override val storage = StorageState(256_000_000_000, 81_400_000_000)
    override val memory = MemoryState(12_000_000_000, 4_600_000_000, false, 900_000_000)
    override val network = if (state == DataState.STALE) {
        NetworkState(Transport.NONE, null, null, null, false, false, 0, 0)
    } else {
        NetworkState(Transport.WIFI, -58, 433, 5180, true, false, 180_000, 42_000)
    }
    override val exactAlarms = true
    override val dataUsage = when {
        empty -> UsageHistory(state.now.minusMinutes(2).toInstant(), emptyList())
        state.long -> UsageHistory(state.now.withHour(1).withMinute(8).toInstant(), Fixed.traffic(23, 9_300_000_000))
        else -> UsageHistory(state.now.minusDays(3).toInstant(), Fixed.traffic(9, 110_000_000))
    }
    override val speed = when (state) {
        DataState.LIVE -> SpeedState(Fixed.speeds)
        DataState.MEASURING -> SpeedState(emptyList())
        else -> null
    }
    override val uptimeMs = Duration.ofDays(3).plusHours(7).plusMinutes(12).toMillis()

    // Phone, phone use, music and habits.
    private val denied = state == DataState.DENIED
    private val long = state.long
    private val today = state.now.toLocalDate()

    override val screenUse: ScreenUse? = when {
        denied -> null
        empty -> ScreenUse(DayUse(today, List(96) { 0 }, emptyList()), emptyList(), emptyList())
        else -> Fixed.screenUse(today, long)
    }
    override val notifications: NotificationDay? = when {
        denied -> null
        empty -> NotificationDay(0, 0, state.now.minusMinutes(2).toInstant())
        long -> NotificationDay(1488, 188, state.now.withHour(1).withMinute(8).toInstant())
        else -> NotificationDay(27, 6, today.atStartOfDay(Fixed.zone).toInstant())
    }
    override val media: MediaState? = when {
        denied -> null
        empty -> MediaState(null)
        long -> MediaState(Track(Fixed.LONG_TRACK, "Wolfgang Amadeus Mozart and the Wednesday Orchestra", true, 5_888_000, 7_199_000))
        else -> MediaState(Track("Clair de lune", "Debussy", state != DataState.STALE, 124_000, 301_000))
    }
    override val steps: StepsDay? = when {
        denied -> null
        empty -> StepsDay(today, null)
        long -> StepsDay(today, 88_888)
        else -> StepsDay(today, 6_240)
    }
    override val linkedBatteries = when {
        empty -> emptyList()
        long -> listOf(
            LinkedBattery("Wolfgang's noise cancelling earbuds", DeviceKind.EARBUDS, 100),
            LinkedBattery("Wednesday mechanical keyboard", DeviceKind.KEYBOARD, 100),
            LinkedBattery("Grandmother's stylus", DeviceKind.PEN, 100),
            LinkedBattery("Controller", DeviceKind.GAMEPAD, 100),
        )
        else -> listOf(LinkedBattery("Buds", DeviceKind.EARBUDS, 85), LinkedBattery("Watch", DeviceKind.WATCH, 34))
    }
    override val switches = SwitchState(wifi = !empty, bluetooth = !empty, torch = long, ringer = if (long) Ringer.VIBRATE else Ringer.RING)
    override val mobileSignal = when {
        empty -> MobileSignal(false, null, null)
        long -> MobileSignal(true, 4, "Vodafone Wednesday Business Network")
        else -> MobileSignal(true, 3, "Vodafone")
    }
    override val marks: Marks = when {
        empty -> Marks(emptyMap(), emptyMap())
        else -> Marks(
            mapOf("read" to (0L..27L).filter { it !in setOf(9L, 11L, 17L, 18L) && it < (if (long) 28 else 21) }.map { today.minusDays(it) }.toSet()),
            mapOf(today to if (long) 12 else 5),
        )
    }
    override val storageShares: StorageShares? =
        if (denied) null else StorageShares(62_000_000_000, 71_000_000_000, 22_000_000_000, 9_000_000_000)

    override fun monthData(startDay: Int): MonthData? {
        if (denied || empty) return null
        val start = today.withDayOfMonth(startDay).let { if (it > today) it.minusMonths(1) else it }
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt() + 1
        val scale = if (long) 40 else 1
        return MonthData(start, List(days) { scale * (250_000_000L + (330_000_000 * abs(sin(it * 1.7))).toLong()) })
    }
}

/**
 * Three procedurally painted photos (dusk ridge, sea, city at night), written
 * once as JPEGs so photo designs decode real files the way they do on a phone.
 */
object TestPhotos {
    private var cached: PhotoAlbum? = null

    /** Robolectric clears the temporary folder between test classes, so the files are checked, not only the album. */
    fun album(dir: File): PhotoAlbum = cached?.takeIf { album -> album.photos.all { File(dir, "${it.id}.jpg").exists() } } ?: run {
        dir.mkdirs()
        val photos = listOf(
            write(dir, "ridge", 1200, 1600, LocalDate.of(2026, 8, 14), ::ridge),
            write(dir, "sea", 1600, 1200, LocalDate.of(2026, 7, 2), ::sea),
            write(dir, "city", 1200, 1500, LocalDate.of(2026, 9, 21), ::city),
        )
        PhotoAlbum(photos, "Summer, mostly outside").also { cached = it }
    }

    private fun write(dir: File, id: String, w: Int, h: Int, date: LocalDate, paint: (Canvas, Float, Float) -> Unit): Photo {
        val file = File(dir, "$id.jpg")
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        paint(Canvas(bmp), w.toFloat(), h.toFloat())
        // Every test class reads the same files, so a blank one would break classes that did nothing wrong.
        check(bmp.getPixel(w / 2, h / 2) != 0) { "Photos can only be painted with @GraphicsMode(NATIVE)" }
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return Photo(id, w, h, date)
    }

    private fun gradient(c: Canvas, w: Float, h: Float, vararg stops: Long) {
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, stops.map { it.toInt() }.toIntArray(), null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, p)
    }

    private fun ridgeLine(c: Canvas, w: Float, h: Float, base: Float, amp: Float, seed: Int, color: Long) {
        val rng = Random(seed)
        val path = Path().apply { moveTo(0f, h) }
        var x = 0f
        var y = base
        while (x <= w) {
            y = (y + (rng.nextFloat() - 0.5f) * amp).coerceIn(base - amp * 3, base + amp * 2)
            path.lineTo(x, y)
            x += w / 60f
        }
        path.lineTo(w, h)
        path.close()
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() })
    }

    private fun ridge(c: Canvas, w: Float, h: Float) {
        gradient(c, w, h, 0xFF1B2440, 0xFF5B5E8C, 0xFFE3A58A, 0xFFF6D6A8)
        c.drawCircle(w * 0.62f, h * 0.52f, w * 0.09f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF1D6.toInt() })
        ridgeLine(c, w, h, h * 0.58f, h * 0.03f, 3, 0xFF4A4468)
        ridgeLine(c, w, h, h * 0.68f, h * 0.025f, 5, 0xFF2C2A45)
        ridgeLine(c, w, h, h * 0.8f, h * 0.02f, 9, 0xFF15141F)
    }

    private fun sea(c: Canvas, w: Float, h: Float) {
        gradient(c, w, h * 0.55f, 0xFF7FB6E6, 0xFFCFE6F5)
        val sea = Paint().apply {
            shader = LinearGradient(0f, h * 0.55f, 0f, h, 0xFF2D6E9E.toInt(), 0xFF0E2E4A.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, h * 0.55f, w, h, sea)
        val rng = Random(11)
        val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
        repeat(260) {
            val y = h * 0.56f + rng.nextFloat() * h * 0.44f
            val x = rng.nextFloat() * w
            c.drawRect(x, y, x + 10f + rng.nextFloat() * 50f, y + 2f, glint)
        }
        ridgeLine(c, w * 0.45f, h * 0.555f, h * 0.5f, h * 0.012f, 4, 0xFF3B5B6E)
    }

    private fun city(c: Canvas, w: Float, h: Float) {
        gradient(c, w, h, 0xFF05060A, 0xFF141A33, 0xFF30304F)
        c.drawCircle(w * 0.25f, h * 0.18f, w * 0.05f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8ECF5.toInt() })
        val rng = Random(21)
        var x = 0f
        val lit = Paint().apply { color = 0xFFFFD27A.toInt() }
        val cool = Paint().apply { color = 0xFFBFD8FF.toInt() }
        while (x < w) {
            val bw = 60f + rng.nextFloat() * 120f
            val bh = h * (0.25f + rng.nextFloat() * 0.4f)
            c.drawRect(x, h - bh, x + bw, h, Paint().apply { color = 0xFF0B0D16.toInt() })
            var wy = h - bh + 14f
            while (wy < h - 10f) {
                var wx = x + 8f
                while (wx < x + bw - 12f) {
                    if (rng.nextFloat() < 0.32f) c.drawRect(wx, wy, wx + 7f, wy + 10f, if (rng.nextBoolean()) lit else cool)
                    wx += 14f
                }
                wy += 20f
            }
            x += bw + 4f
        }
        val glow = Paint().apply {
            shader = RadialGradient(w / 2f, h, max(w, h) * 0.6f, 0x33FF9F5A, 0x00000000, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, glow)
    }
}


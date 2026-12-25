package com.malickabdullah.tessera.data

import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process
import android.os.storage.StorageManager
import com.malickabdullah.tessera.engine.Access
import java.time.LocalDate
import java.time.ZonedDateTime

/** Mobile data used on each day of a plan month, from [start] up to today. */
data class MonthData(val start: LocalDate, val days: List<Long>) {
    /** The first day of the next plan month. */
    val end: LocalDate get() = start.plusMonths(1)
    val bytes: Long get() = days.sum()
}

/** The system's own count, which needs usage access. */
object MonthDataSource {
    /** [startDay] is the day of the month the plan renews, 1 to 28. */
    fun read(context: Context, startDay: Int, now: ZonedDateTime): MonthData? {
        if (!Access.USAGE.granted(context)) return null
        val today = now.toLocalDate()
        val start = today.withDayOfMonth(startDay).let { if (it > today) it.minusMonths(1) else it }
        val stats = context.getSystemService(NetworkStatsManager::class.java)
        val days = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= today }.map { day ->
            val from = day.atStartOfDay(now.zone).toInstant().toEpochMilli()
            val to = minOf(day.plusDays(1).atStartOfDay(now.zone).toInstant(), now.toInstant()).toEpochMilli()
            // A null subscriber counts every SIM.
            @Suppress("DEPRECATION")
            val bucket = stats.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, from, to)
            bucket.rxBytes + bucket.txBytes
        }.toList()
        return MonthData(start, days)
    }
}

/** What takes the space; everything else in use is the system and other files. */
data class StorageShares(val apps: Long, val photos: Long, val videos: Long, val audio: Long)

object StorageSharesSource {
    /** Null without usage access. */
    fun read(context: Context): StorageShares? {
        if (!Access.USAGE.granted(context)) return null
        val stats = context.getSystemService(StorageStatsManager::class.java)
        val user = Process.myUserHandle()
        val apps = stats.queryStatsForUser(StorageManager.UUID_DEFAULT, user)
        val files = stats.queryExternalStatsForUser(StorageManager.UUID_DEFAULT, user)
        return StorageShares(apps.appBytes + apps.dataBytes, files.imageBytes, files.videoBytes, files.audioBytes)
    }
}

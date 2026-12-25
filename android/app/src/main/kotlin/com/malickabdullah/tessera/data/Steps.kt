package com.malickabdullah.tessera.data

import android.content.Context
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.StepsRecord
import android.os.Build
import android.os.OutcomeReceiver
import android.util.Log
import androidx.annotation.RequiresApi
import com.malickabdullah.tessera.engine.Access
import com.malickabdullah.tessera.engine.Engine
import com.malickabdullah.tessera.engine.Signal
import com.malickabdullah.tessera.security.Vault
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/** Steps recorded on [date] as Health Connect last reported them; null when it holds none. */
data class StepsDay(val date: LocalDate, val steps: Long?)

/**
 * Today's steps from Health Connect. It answers asynchronously, so a draw
 * reads the last answer and [refresh] redraws when a new one differs.
 */
object StepsSource {
    private const val DOC = "steps"
    private const val MAX_AGE_MS = 60_000L

    /** Null without access, or before today's first answer. */
    fun read(context: Context, now: ZonedDateTime): StepsDay? {
        if (!Access.STEPS.granted(context)) return null
        val json = JSONObject(Vault.readText(context, DOC) ?: return null)
        val date = LocalDate.parse(json.getString("date"))
        if (date != now.toLocalDate()) return null
        return StepsDay(date, if (json.isNull("steps")) null else json.getLong("steps"))
    }

    fun refresh(context: Context, now: ZonedDateTime) {
        // Access.STEPS is only ever granted from Android 15, which can read in the background.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM || !Access.STEPS.granted(context)) return
        val stored = Vault.readText(context, DOC)?.let(::JSONObject)
        val date = now.toLocalDate()
        if (stored?.getString("date") == date.toString() && now.toInstant().toEpochMilli() - stored.getLong("at") < MAX_AGE_MS) return
        query(context.applicationContext, date.atStartOfDay(now.zone).toInstant(), now.toInstant(), date, stored)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun query(context: Context, from: Instant, to: Instant, date: LocalDate, before: JSONObject?) {
        val request = AggregateRecordsRequest.Builder<Long>(
            TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(to).build(),
        ).addAggregationType(StepsRecord.STEPS_COUNT_TOTAL).build()
        context.getSystemService(HealthConnectManager::class.java).aggregate(
            request, context.mainExecutor,
            object : OutcomeReceiver<AggregateRecordsResponse<Long>, HealthConnectException> {
                override fun onResult(result: AggregateRecordsResponse<Long>) {
                    val steps = result.get(StepsRecord.STEPS_COUNT_TOTAL)
                    val json = JSONObject().put("date", date.toString()).put("at", to.toEpochMilli()).put("steps", steps ?: JSONObject.NULL)
                    Vault.writeText(context, DOC, json.toString())
                    val changed = before == null || before.getString("date") != date.toString() || before.opt("steps") != json.opt("steps")
                    if (changed) Engine.refresh(context, Signal.STEPS)
                }

                override fun onError(error: HealthConnectException) {
                    Log.w("TesseraSteps", "Health Connect did not answer", error)
                }
            },
        )
    }
}

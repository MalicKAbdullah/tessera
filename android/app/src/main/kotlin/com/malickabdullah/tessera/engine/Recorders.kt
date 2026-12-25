package com.malickabdullah.tessera.engine

import android.content.Context
import com.malickabdullah.tessera.data.BatteryHistory
import com.malickabdullah.tessera.data.Data
import com.malickabdullah.tessera.data.DataUsage
import com.malickabdullah.tessera.data.LinkedBatteries
import com.malickabdullah.tessera.data.StepsSource
import java.time.ZonedDateTime

/**
 * Histories Tessera keeps itself because Android offers none without a
 * special permission. Each is recorded whenever the engine draws or ticks,
 * and only while some placed widget shows its signal.
 */
object Recorders {
    private val bySignal: Map<Signal, (Context, Data, ZonedDateTime) -> Unit> = mapOf(
        Signal.BATTERY to { context, data, now -> BatteryHistory.record(context, data.battery, now.toEpochSecond() / 60) },
        Signal.NETWORK to { context, _, now -> DataUsage.record(context, now) },
        // These answer asynchronously and redraw when the answer differs.
        Signal.LINKS to { context, _, now -> LinkedBatteries.refresh(context, now.toInstant().toEpochMilli()) },
        Signal.STEPS to { context, _, now -> StepsSource.refresh(context, now) },
    )

    /** Before a draw, so that it already includes this moment. */
    fun record(context: Context, signals: Set<Signal>, data: Data, now: ZonedDateTime) =
        signals.forEach { bySignal[it]?.invoke(context, data, now) }
}

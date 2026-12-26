package com.malickabdullah.tessera

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** What Health Connect opens when the user asks why Tessera wants their steps. */
class StepsRationaleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Tessera and your steps"
        val pad = (24 * resources.displayMetrics.density).toInt()
        setContentView(
            TextView(this).apply {
                text = "Tessera reads today's step count from Health Connect to show it on the Steps widget, " +
                    "also while the app is closed. It writes nothing, keeps only today's figure in its encrypted storage, " +
                    "and sends nothing anywhere."
                textSize = 16f
                setPadding(pad, pad, pad, pad)
            },
        )
    }
}

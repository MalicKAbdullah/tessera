package com.malickabdullah.tessera.designs

/** A stretch of time to the minute, as "49 min" or "9 h 06". */
internal fun span(minutes: Long) = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"

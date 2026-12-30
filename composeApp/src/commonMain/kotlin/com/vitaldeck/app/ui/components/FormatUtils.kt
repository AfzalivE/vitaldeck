package com.vitaldeck.app.ui.components

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure Kotlin Multiplatform formatting helpers (no java.lang.String.format dependency).
 */
object FormatUtils {

    fun formatIntWithCommas(value: Int): String {
        val negative = value < 0
        val digits = abs(value).toString()
        val sb = StringBuilder()
        digits.forEachIndexed { idx, ch ->
            if (idx > 0 && (digits.length - idx) % 3 == 0) {
                sb.append(',')
            }
            sb.append(ch)
        }
        return if (negative) "-$sb" else sb.toString()
    }

    fun formatOneDecimal(value: Double): String {
        val scaled = (value * 10.0).roundToInt()
        val whole = scaled / 10
        val frac = abs(scaled % 10)
        return "$whole.$frac"
    }

    fun formatDurationMinutes(totalMinutes: Int): String {
        if (totalMinutes <= 0) return "--"
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    }

    fun formatRelativeTime(timestampMillis: Long?, nowMillis: Long): String {
        if (timestampMillis == null || timestampMillis <= 0L) return "Never"
        val diffSeconds = ((nowMillis - timestampMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSeconds < 15 -> "Just now"
            diffSeconds < 60 -> "${diffSeconds}s ago"
            diffSeconds < 3600 -> "${diffSeconds / 60}m ago"
            diffSeconds < 86_400 -> "${diffSeconds / 3600}h ago"
            else -> "${diffSeconds / 86_400}d ago"
        }
    }
}

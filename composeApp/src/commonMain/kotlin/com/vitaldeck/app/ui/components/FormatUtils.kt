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

    data class DigestibleTakeaway(
        val tag: String?,
        val body: String
    )

    /**
     * Breaks dense AI prose or pipe/bullet-delimited coaching text into 1–3 crisp,
     * mobile-scannable takeaways with optional bold lead-in tags (e.g. "Train" -> "Controlled Zone 2...").
     */
    fun splitDigestibleTakeaways(raw: String, maxItems: Int = 3): List<DigestibleTakeaway> {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return emptyList()

        val rawSegments: List<String> = when {
            cleaned.contains("|") -> cleaned.split("|")
            cleaned.contains("\n") -> cleaned.lines()
            cleaned.contains("• ") -> cleaned.split("• ")
            else -> {
                // Split prose on sentence boundaries (". ") without breaking decimals like "12.1"
                cleaned.split(Regex("(?<=[^0-9])\\.\\s+"))
            }
        }

        return rawSegments
            .map { seg ->
                seg.trim()
                    .trimStart('•', '-', '*')
                    .trim()
                    .removeSuffix(".")
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .take(maxItems)
            .map { seg ->
                val colonIdx = seg.indexOf(':')
                if (colonIdx in 2..18) {
                    val candidateTag = seg.substring(0, colonIdx).trim().trim('*')
                    val remainder = seg.substring(colonIdx + 1).trim()
                    val validTag = candidateTag.none { it.isDigit() } &&
                        candidateTag.split(' ').size <= 3 &&
                        remainder.isNotEmpty()
                    if (validTag) {
                        DigestibleTakeaway(tag = candidateTag, body = remainder)
                    } else {
                        DigestibleTakeaway(tag = null, body = seg)
                    }
                } else {
                    DigestibleTakeaway(tag = null, body = seg)
                }
            }
    }
}

@file:Suppress("MagicNumber") // calendar math: every literal is a named constant of the civil-date algorithm
package com.kuyermqi.quotawidget.mistral

/**
 * Parses the subset of ISO-8601 that Mistral's `reset_at` uses:
 * `yyyy-MM-ddTHH:mm:ss` with optional fractional seconds and a `Z` or `±HH:MM` offset.
 * Returns epoch milliseconds, or null when [text] does not match.
 *
 * Implemented with the civil-from-days algorithm so it works in commonMain without java.time.
 */
internal fun parseIso8601EpochMs(text: String?): Long? {
    val match = text?.trim()?.let(ISO_8601::matchEntire) ?: return null
    return match.toEpochMillisOrNull()
}

private val ISO_8601 = Regex(
    """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,9}))?(Z|[+-]\d{2}:?\d{2})?$""",
)

private fun MatchResult.toEpochMillisOrNull(): Long? {
    val g = groupValues
    val offsetSeconds = parseOffsetSeconds(g[8])
    val valid = isValidDate(g) && isValidTime(g) && offsetSeconds != null
    if (!valid) return null
    val fractionMillis = g[7].padEnd(3, '0').take(3).toLong()
    val epochSeconds = daysFromCivil(g[1].toLong(), g[2].toLong(), g[3].toLong()) * SECONDS_PER_DAY +
        g[4].toLong() * 3_600L + g[5].toLong() * 60L + g[6].toLong() - offsetSeconds
    return epochSeconds * 1_000L + fractionMillis
}

private fun isValidDate(g: List<String>): Boolean =
    g[2].toLong() in 1..12 && g[3].toLong() in 1..31

private fun isValidTime(g: List<String>): Boolean =
    g[4].toLong() <= 23 && g[5].toLong() <= 59 && g[6].toLong() <= 60

private fun parseOffsetSeconds(offset: String): Long? = when {
    offset.isEmpty() || offset == "Z" -> 0L
    else -> {
        val sign = if (offset[0] == '-') -1L else 1L
        val digits = offset.substring(1).replace(":", "")
        val hours = digits.take(2).toLong()
        val minutes = digits.drop(2).toLong()
        if (hours > 23 || minutes > 59) {
            null
        } else {
            sign * (hours * 3_600L + minutes * 60L)
        }
    }
}

private const val SECONDS_PER_DAY = 86_400L

/** Days since 1970-01-01 for a proleptic Gregorian date (Howard Hinnant's days_from_civil). */
internal fun daysFromCivil(year: Long, month: Long, day: Long): Long {
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val mp = if (month > 2) month - 3 else month + 9
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
}

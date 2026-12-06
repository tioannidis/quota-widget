package com.kuyermqi.quotawidget.mistral

/**
 * Parses the subset of ISO-8601 that Mistral's `reset_at` uses:
 * `yyyy-MM-ddTHH:mm:ss` with optional fractional seconds and a `Z` or `±HH:MM` offset.
 * Returns epoch milliseconds, or null when [text] does not match.
 *
 * Implemented with the civil-from-days algorithm so it works in commonMain without java.time.
 */
internal fun parseIso8601EpochMs(text: String?): Long? {
    if (text.isNullOrBlank()) return null
    val match = ISO_8601.matchEntire(text.trim()) ?: return null
    val groups = match.groupValues
    val y = groups[1].toLong()
    val mo = groups[2].toLong()
    val d = groups[3].toLong()
    val hour = groups[4]
    val minute = groups[5]
    val second = groups[6]
    val fraction = groups[7]
    val offset = groups[8]
    if (mo !in 1..12 || d !in 1..31 ||
        hour.toLong() > 23 || minute.toLong() > 59 || second.toLong() > 60
    ) {
        return null
    }
    val fractionMillis = fraction.padEnd(3, '0').take(3).toLong()
    val offsetSeconds = when {
        offset.isEmpty() || offset == "Z" -> 0L
        else -> {
            val sign = if (offset[0] == '-') -1L else 1L
            val digits = offset.substring(1).replace(":", "")
            val oh = digits.take(2).toLong()
            val om = digits.drop(2).toLong()
            if (oh > 23 || om > 59) return null
            sign * (oh * 3_600L + om * 60L)
        }
    }
    val epochSeconds = daysFromCivil(y, mo, d) * SECONDS_PER_DAY +
        hour.toLong() * 3_600L + minute.toLong() * 60L + second.toLong() - offsetSeconds
    return epochSeconds * 1_000L + fractionMillis
}

private val ISO_8601 = Regex(
    """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,9}))?(Z|[+-]\d{2}:?\d{2})?$""",
)

private const val SECONDS_PER_DAY = 86_400L

/** Days since 1970-01-01 for a proleptic Gregorian date (Howard Hinnant's days_from_civil). */
internal fun daysFromCivil(year: Long, month: Long, day: Long): Long {
    val y = if (month <= 2) year - 1 else year
    val era = if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val mp = if (month > 2) month - 3 else month + 9
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097 + doe - 719_468
}

package pl.accessos

import java.time.Instant
import java.time.ZoneId

internal enum class NoticeWindow101(private val label: String) {
    TODAY("od dziś o północy"),
    LAST_HOUR("z ostatniej godziny"),
    LAST_DAY("z ostatnich 24 godzin");

    fun range(now: Long, zone: ZoneId): NoticeRange101 {
        val first = when (this) {
            TODAY -> Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
            LAST_HOUR -> now - 60L * 60 * 1_000
            LAST_DAY -> now - 24L * 60 * 60 * 1_000
        }
        return NoticeRange101(first, now, label)
    }
}

internal class NoticeRange101(private val first: Long, private val last: Long, private val label: String) {
    fun includes(postedAt: Long) = postedAt > 0 && postedAt in first..last

    fun explain() = "Zakres $label."
}

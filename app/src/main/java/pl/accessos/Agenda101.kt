package pl.accessos

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.json.JSONObject

internal class Agenda101Request private constructor(
    val mode: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val startTime: LocalTime?,
    val endTime: LocalTime?
) {
    fun window(zone: ZoneId) = Agenda101Window(this, zone)

    companion object {
        private val isoDate = Regex("20[0-9]{2}-[0-9]{2}-[0-9]{2}")
        private val isoTime = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
        private val fields = setOf("mode", "startDate", "endDate", "startTime", "endTime")

        fun decode(value: JSONObject): Agenda101Request {
            require(value.keys().asSequence().all { it in fields })
            fun required(key: String) = value.opt(key) as? String ?: throw IllegalArgumentException(key)
            fun optional(key: String) = if (value.has(key)) required(key) else null
            return parse(required("mode"), required("startDate"), required("endDate"),
                optional("startTime"), optional("endTime"))
        }

        fun parse(mode: String, startDate: String, endDate: String,
                  startTime: String? = null, endTime: String? = null): Agenda101Request {
            require(mode in setOf("list", "free", "conflict"))
            require(isoDate.matches(startDate) && isoDate.matches(endDate))
            val first = parseDate(startDate)
            val last = parseDate(endDate)
            require(ChronoUnit.DAYS.between(first, last) in 0..6)
            val hasClocks = startTime != null || endTime != null
            val clocks = if (hasClocks) {
                require(mode != "list" && startTime != null && endTime != null &&
                    isoTime.matches(startTime) && isoTime.matches(endTime))
                (LocalTime.parse(startTime) to LocalTime.parse(endTime)).also { require(it.first < it.second) }
            } else null
            require(mode != "conflict" || (first == last && clocks != null))
            return Agenda101Request(mode, first, last, clocks?.first, clocks?.second)
        }

        fun forEvent(start: LocalDateTime, end: LocalDateTime): Agenda101Request {
            require(end > start && ChronoUnit.DAYS.between(start.toLocalDate(),end.toLocalDate()) in 0..1)
            return Agenda101Request("conflict",start.toLocalDate(),end.toLocalDate(),start.toLocalTime(),end.toLocalTime())
        }

        private fun parseDate(value: String) = try {
            LocalDate.parse(value)
        } catch (_: DateTimeException) {
            throw IllegalArgumentException("Invalid calendar date")
        }
    }
}

internal data class Agenda101Span(val start: Long, val end: Long) {
    fun intersects(other: Agenda101Span) =
        start < end && other.start < other.end && start < other.end && end > other.start
}

internal data class Agenda101Item(
    val span: Agenda101Span,
    val allDay: Boolean,
    val busy: Boolean,
    val title: String?
)

internal data class Agenda101Availability(val conflicts: Int, val complete: Boolean, val visible: Boolean = true) {
    fun speech(): String = when {
        !visible -> "Telefon nie udostępnia widocznych kalendarzy do sprawdzenia."
        conflicts > 0 && !complete -> "Widzę kolizję. Odczyt widocznych kalendarzy jest niepełny."
        conflicts > 0 -> "Widzę kolizję w widocznych kalendarzach na telefonie."
        complete -> "Nie widzę kolizji w widocznych kalendarzach na telefonie."
        else -> "Odczyt jest niepełny. Nie mogę wykluczyć kolizji."
    }
}

internal class Agenda101Window(private val request: Agenda101Request, val zone: ZoneId) {
    private val first = request.startDate
    private val afterLast = request.endDate.plusDays(1)
    private val local = Agenda101Span(midnight(first, zone), midnight(afterLast, zone))
    private val utc = Agenda101Span(midnight(first, ZoneOffset.UTC), midnight(afterLast, ZoneOffset.UTC))
    val queryStart = minOf(local.start, utc.start)
    val queryEnd = maxOf(local.end, utc.end)
    private val windows = when(request.mode) {
        "list" -> emptyList()
        "conflict" -> listOf(Agenda101Span(exact(first, checkNotNull(request.startTime)),
            exact(request.endDate, checkNotNull(request.endTime))).also { require(it.start < it.end) })
        else -> {
            val start = request.startTime ?: LocalTime.of(9, 0)
            val end = request.endTime ?: LocalTime.of(18, 0)
            generateSequence(first) { it.plusDays(1).takeIf { next -> next < afterLast } }
                .map { day -> Agenda101Span(exact(day, start), exact(day, end)).also { require(it.start < it.end) } }
                .toList()
        }
    }

    fun conflictSpan() = windows.single().also { require(request.mode == "conflict") }

    fun availability(events: List<Agenda101Item>, complete: Boolean): Agenda101Availability {
        val slot = conflictSpan()
        return Agenda101Availability(events.count { it.busy && it.span.intersects(slot) }, complete)
    }

    fun item(start: Long, end: Long, allDay: Boolean, busy: Boolean, title: String?): Agenda101Item? {
        require(start <= end)
        val stored = Agenda101Span(start, end)
        val scope = if (allDay) utc else local
        if (!stored.intersects(scope) && (start != end || start !in scope.start until scope.end)) return null
        val span = if (allDay) {
            val from = Instant.ofEpochMilli(start).atZone(ZoneOffset.UTC)
            val until = Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC)
            require(from.toLocalTime() == LocalTime.MIDNIGHT && until.toLocalTime() == LocalTime.MIDNIGHT && start < end)
            Agenda101Span(midnight(from.toLocalDate(), zone), midnight(until.toLocalDate(), zone))
        } else stored
        return Agenda101Item(span, allDay, busy, title)
    }

    fun explain(events: List<Agenda101Item>, complete: Boolean): String {
        val dates = if (first == request.endDate) PhoneSpeech.date(first)
            else "Od ${PhoneSpeech.date(first)} do ${PhoneSpeech.date(request.endDate)}"
        val coverage = if (complete) "" else " Odczyt jest niepełny."
        val report = when (request.mode) {
            "list" -> listing(events)
            "free" -> if (complete) freeWindows(events) else "Nie mogę wskazać wolnych okien. Wybierz krótszy zakres."
            else -> conflict(events, complete)
        }
        return "$dates. Widoczne kalendarze na telefonie. Strefa telefonu, ${zone.id}.$coverage $report"
    }

    private fun listing(events: List<Agenda101Item>): String {
        if (events.isEmpty()) return "Brak wydarzeń w odczytanych danych."
        return events.sortedBy { it.span.start }.take(SPOKEN_LIMIT).joinToString(" ") { event ->
            val start = event.span.start
            val date = localDate(start.coerceAtLeast(local.start))
            val whenStarts = when {
                event.allDay -> "Cały dzień"
                start < local.start -> "Z poprzedniego dnia"
                else -> clock(start)
            }
            val dayTag = if (first == request.endDate) "" else "${PhoneSpeech.date(date)}, "
            val last = if (event.allDay) localDate(event.span.end - 1) else localDate(event.span.end)
            val ends = when {
                event.span.end > local.end -> ", trwa po końcu zakresu"
                last > date -> if (event.allDay) ", trwa do ${PhoneSpeech.date(last)} włącznie"
                    else ", do ${PhoneSpeech.date(last)}, ${clock(event.span.end)}"
                !event.allDay && event.span.start < event.span.end -> ", do ${clock(event.span.end)}"
                else -> ""
            }
            "$dayTag$whenStarts$ends, ${day48Public(true, event.title) ?: "wydarzenie bez odczytu tytułu"}."
        } + if (events.size > SPOKEN_LIMIT) " Są też kolejne wydarzenia. Wybierz krótszy zakres." else ""
    }

    private fun conflict(events: List<Agenda101Item>, complete: Boolean): String {
        val slot = windows.single()
        val time = "Od ${clock(slot.start)} do ${clock(slot.end)}."
        val outcome = when {
            events.any { it.busy && it.span.intersects(slot) } -> "Widzę kolizję w odczytanych danych."
            complete -> "Nie widzę kolizji w widocznych kalendarzach na telefonie."
            else -> "Nie mogę wykluczyć kolizji. Wybierz krótszy zakres lub sprawdź kalendarz."
        }
        return "$time $outcome"
    }

    private fun freeWindows(events: List<Agenda101Item>): String {
        val occupied = events.filter { it.busy }.map { it.span }.sortedBy { it.start }
        val gaps = windows.flatMap { slot ->
            val available = mutableListOf<Agenda101Span>()
            var from = slot.start
            for (busy in occupied) {
                if (!busy.intersects(slot)) continue
                if (busy.start > from) available += Agenda101Span(from, busy.start)
                from = maxOf(from, busy.end)
            }
            if (from < slot.end) available += Agenda101Span(from, slot.end)
            available
        }.mapNotNull { gap ->
            val start = Instant.ofEpochMilli(gap.start).truncatedTo(ChronoUnit.MINUTES).toEpochMilli()
            val end = Instant.ofEpochMilli(gap.end).truncatedTo(ChronoUnit.MINUTES).toEpochMilli()
            val firstFullMinute = if (start == gap.start) start else start + 60_000
            Agenda101Span(firstFullMinute, end).takeIf { it.start < it.end }
        }
        val hours = "Sprawdzam godziny od ${clock(windows.first().start)} do ${clock(windows.first().end)}."
        if (gaps.isEmpty()) return "$hours Nie widzę wolnych okien obejmujących pełną minutę w tym zakresie."
        val lines = gaps.take(SPOKEN_LIMIT).joinToString(" ") { gap ->
            val day = if (first == request.endDate) "" else "${PhoneSpeech.date(localDate(gap.start))}, "
            "${day}od ${clock(gap.start)} do ${clock(gap.end)}."
        }
        return "$hours Wolne okna. $lines" +
            if (gaps.size > SPOKEN_LIMIT) " Są też kolejne okna. Wybierz krótszy zakres." else ""
    }

    private fun midnight(day: LocalDate, zone: ZoneId) = day.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun localDate(time: Long) = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    private fun clock(time: Long): String {
        val at = Instant.ofEpochMilli(time).atZone(zone)
        val text = at.format(clockFormat)
        return if (zone.rules.getValidOffsets(at.toLocalDateTime()).size > 1) "$text, przesunięcie ${at.offset}" else text
    }

    private fun exact(day: LocalDate, time: LocalTime): Long {
        val local = day.atTime(time)
        val offset = requireNotNull(zone.rules.getValidOffsets(local).singleOrNull())
        return local.toInstant(offset).toEpochMilli()
    }

    private companion object {
        val clockFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        const val SPOKEN_LIMIT = 12
    }
}

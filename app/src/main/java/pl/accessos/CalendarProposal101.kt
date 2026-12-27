package pl.accessos

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

internal class CalendarDraft101 private constructor(private val task: DailyTask, private val duration: Int?) {
    fun resolve(now: Instant, zone: ZoneId): CalendarSlot101 {
        val localNow = LocalDateTime.ofInstant(now, zone)
        val start = if (task.mode.startsWith("in:")) {
            val exact = now.plusSeconds(task.mode.substringAfter(':').toLong() * 60)
            val minute = exact.truncatedTo(ChronoUnit.MINUTES)
            if (minute == exact) minute else minute.plusSeconds(60)
        } else Instant.ofEpochMilli(day48Start(task.value, task.at(localNow), zone))
        val end = duration?.let { start.plusSeconds(it.toLong() * 60) }
        require(start > now)
        for (point in listOfNotNull(start, end)) {
            val local = LocalDateTime.ofInstant(point, zone)
            require(local.year in 2000..2099 && day48Start(task.value, local, zone) == point.toEpochMilli())
        }
        return CalendarSlot101(task.value, start, end, zone, duration)
    }

    companion object {
        private val keys = setOf("kind", "when", "title", "durationMinutes")
        private val unsafe = Regex("""[|\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]""")

        fun decode(obj: JSONObject): CalendarDraft101 {
            require(obj.keys().asSequence().all { it in keys })
            fun value(key: String) = requireNotNull(obj.opt(key) as? String)
            val duration = if (obj.has("durationMinutes")) requireNotNull(obj.opt("durationMinutes") as? Int) else null
            return create(value("kind"), value("when"), value("title"), duration)
        }

        fun create(kind: String, time: String, title: String, duration: Int? = null): CalendarDraft101 {
            require(kind == "event" || kind == "reminder")
            require(duration == null || kind == "event" && duration in 1..480)
            require(title.length <= 90 && !unsafe.containsMatchIn(title))
            val task = DailyTask.parse("$kind|$time|${title.trim()}")
            return CalendarDraft101(task, if (kind == "event") duration ?: 60 else null)
        }
    }
}

internal data class CalendarSlot101(
    val title: String,
    val start: Instant,
    val end: Instant?,
    val zone: ZoneId,
    val duration: Int?
) {
    fun check() = Agenda101Request.forEvent(LocalDateTime.ofInstant(start,zone),
        LocalDateTime.ofInstant(checkNotNull(end),zone))

    fun speech(availability: Agenda101Availability?): String {
        fun point(instant: Instant): String {
            val local = instant.atZone(zone)
            return PhoneSpeech.date(local.toLocalDate()) + ", godzina " + local.format(clock)
        }
        val startText = "Tytuł. $title. Początek. ${point(start)}. Strefa telefonu, ${zone.id}."
        return if (end == null) "Przypomnienie na tym telefonie. $startText Powiadomienie może się opóźnić. " +
            "Po ponownym uruchomieniu telefonu trzeba je ustawić ponownie. Potwierdź przypomnienie albo anuluj."
        else "Wydarzenie w lokalnym kalendarzu Mili. $startText Koniec. ${point(end)}. Czas trwania, $duration minut. " +
            "${checkNotNull(availability).speech()} Aplikacje z dostępem do kalendarza Androida mogą widzieć ten wpis. " +
            "Potwierdź zapis albo anuluj."
    }

    private companion object {
        val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}

internal data class CalendarReview101(val slot: CalendarSlot101, val availability: Agenda101Availability?) {
    val speech get() = slot.speech(availability)
}

internal class CalendarConfirmation101(review: CalendarReview101, issued: Long) {
    private val gate = Readback100(review,issued)
    fun played(ok: Boolean) = gate.played(ok)
    fun confirm(current: CalendarReview101, now: Long): CalendarWrite101? =
        if (gate.consume(current,now)) CalendarWrite101() else null
}

internal fun playCalendarReview101(voice: Voice, review: CalendarReview101, current: () -> Boolean,
                                    done: (Boolean) -> Unit) {
    val parts = privateChunks(review.speech)
    fun play(index: Int) {
        if (!current()) return
        if (index == parts.size) return done(parts.isNotEmpty())
        var started = false
        var finished = false
        fun end(ok: Boolean) {
            if (finished || !current()) return
            finished = true
            if (started && ok) play(index+1) else done(false)
        }
        try {
            voice.say(parts[index],1f,{ if (current()) started = true },::end)
        } catch (_: RuntimeException) {
            end(false)
        }
    }
    play(0)
}

/** Once dispatch wins, STOP suppresses late replies. It does not retry or undo an unknown external effect. */
internal class CalendarWrite101 {
    private enum class State { READY, DISPATCHED, CANCELLED }
    private val state = AtomicReference(State.READY)
    val pending get() = state.get() == State.READY
    fun cancel() { state.compareAndSet(State.READY, State.CANCELLED) }
    fun dispatch(current: () -> Boolean) = pending && current() && state.compareAndSet(State.READY, State.DISPATCHED)
}

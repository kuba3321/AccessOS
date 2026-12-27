package pl.accessos

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/** OCR offers a citation. Only a fresh readback and matching manual entry can
 * prepare a calendar request. The calendar's own readback and decision follow. */
internal class PdfTerm102(
    private val candidate: MailDate101,
    private val zone: ZoneId,
    now: Long,
    private val current: () -> Boolean
) {
    private val gate = Readback100(candidate, now)
    val notice = candidate.quote + " Rozpoznawanie skanu może przekręcić datę i godziny. " +
        if (candidate.interval != null) {
            "Sprawdź pełną datę i obie godziny w oryginale lub w niezależnym źródle. Potem wpisz sprawdzone wartości."
        } else {
            "Sprawdź pełną datę w oryginale lub w niezależnym źródle. Potem wpisz sprawdzoną datę i własne godziny."
        }

    fun played(ok: Boolean) = gate.played(ok && current())

    fun verify(date: String, from: String, to: String, zoneNow: ZoneId, now: Long, allowed: Boolean): MailCalendar101? {
        if (!gate.consume(candidate, now) || !allowed || zoneNow != zone || !current()) return null
        val day = runCatching { LocalDate.parse(date, format) }.getOrNull() ?: return null
        if (day != candidate.day) return null
        val interval = candidate.interval
        if (interval != null && (interval.from != from || interval.to != to)) return null
        val request = runCatching {
            Agenda101Request.parse(if (interval == null) "free" else "conflict", day.toString(), day.toString(), from, to)
                .also { it.window(zone) }
        }.getOrNull() ?: return null
        return MailCalendar101(request, zone, now, current, verifiedScan = true)
    }

    private companion object {
        val format: DateTimeFormatter = DateTimeFormatter.ofPattern("d.M.uuuu", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT)
    }
}

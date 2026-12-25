package pl.accessos

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class Day48Notice(
    val app: String, val label: String, val high: Boolean, val missed: Boolean, val text: String? = null
)

// Never extract digits or a prefix from a rejected notification.
private val sensitive = Regex(
    "bank|finans|płat|blik|przelew|saldo|karta|paypal|revolut|wallet|payme|auth|otp|kod|code|pin\\b|" +
        "token|logow|zalog|login|hasł|password|passkey|dostęp|weryfik|verif|reset|sekret|tajne|secret|" +
        "medycz|zdrow|recept|lekar|przychod|szpital|wyniki|pacjen|pesel|mobywatel|adres|poufne|prywat",
    RegexOption.IGNORE_CASE
)
private val plain = Regex("""[a-zA-ZĄąĆćĘęŁłŃńÓóŚśŹźŻż ,.!?–-]+""")
private val capitals = Regex("""\b[A-Z]{4,}\b""")

internal fun day48Public(public: Boolean, text: String?, heading: String? = null): String? {
    if (heading != null && day48Public(public, heading) == null) return null
    if (!public || text == null || text.length !in 1..96 || !plain.matches(text)) return null
    if (sensitive.containsMatchIn(text) || capitals.containsMatchIn(text)) return null
    return text.trim().takeIf { it.any(Char::isLetter) }
}

internal fun day48Summary(entries: List<Day48Notice>, mode: String): String {
    val safe = entries.filter {
        !sensitive.containsMatchIn(it.app) && it.label.length in 1..40 &&
            plain.matches(it.label) && !sensitive.containsMatchIn(it.label)
    }
    if (mode == "read") {
        val lines = safe.mapNotNull { item ->
            day48Public(true, item.text)?.let { "${item.label}. $it" }
        }
        if (lines.isEmpty()) return "Nie ma krótkich publicznych powiadomień do odczytania."
        return "Publiczne powiadomienia. " + lines.take(3).joinToString(". ") +
            if (lines.size > 3) ". Są też kolejne." else "."
    }
    val selected = when (mode) {
        "calls" -> safe.filter { it.missed }
        "important" -> safe.filter { it.missed || it.high }
        "all" -> safe
        else -> return "Nie rozpoznaję rodzaju powiadomień."
    }
    val kind = when (mode) {
        "calls" -> "aktywnych powiadomień o nieodebranych połączeniach"
        "important" -> "ważnych powiadomień"
        else -> "aktywnych powiadomień"
    }
    if (selected.isEmpty()) return "Nie widzę $kind do odczytania."
    val groups = selected.groupBy { it.app }.values
    val details = groups.take(5).joinToString(". ") {
        val label=if(it.first().app=="com.android.systemui") "System Android" else it.first().label
        "$label, ${it.size}"
    }
    val calls = selected.count { it.missed }
    val count = selected.size
    val important = mode=="important"
    val intro = when {
        count==1 -> if(important) "Masz jedno ważne powiadomienie" else "Masz jedno powiadomienie"
        count%10 in 2..4 && count%100 !in 12..14 ->
            if(important) "Masz $count ważne powiadomienia" else "Masz $count powiadomienia"
        else -> if(important) "Masz $count ważnych powiadomień" else "Masz $count powiadomień"
    }
    val suffix = when {
        mode=="calls" -> ""
        calls==1 -> " Jedno dotyczy nieodebranego połączenia."
        calls>1 -> " Powiadomienia o nieodebranych połączeniach, $calls."
        else -> ""
    }
    val topic = if(mode=="calls") " o nieodebranych połączeniach" else ""
    return "$intro$topic. $details." + (if (groups.size > 5) " Są też inne aplikacje." else "") + suffix
}

internal class Day48Window(date: LocalDate, private val zone: ZoneId) {
    val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    private val utc = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val queryStart = minOf(start, utc)
    val queryEnd = maxOf(end, utc + 86_400_000L)

    fun includes(begin: Long, finish: Long, allDay: Boolean): Boolean {
        val from = if (allDay) utc else start
        val until = if (allDay) utc + 86_400_000L else end
        return begin < until && (finish > from || (begin == finish && begin >= from))
    }

    fun line(begin: Long, allDay: Boolean, title: String?, hidden: Boolean): String {
        val time = when {
            allDay -> "Cały dzień"
            begin < start -> "Z poprzedniego dnia"
            else -> Instant.ofEpochMilli(begin).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
        }
        val name = if (hidden) null else day48Public(true, title)
        return "$time, ${name ?: "wydarzenie bez odczytu tytułu"}."
    }
}

internal fun day48Start(title: String, at: LocalDateTime, zone: ZoneId): Long {
    require(title.isNotBlank() && title.length <= 120 && title.none {
        it.isISOControl() || it.category == CharCategory.FORMAT ||
            it.category == CharCategory.LINE_SEPARATOR || it.category == CharCategory.PARAGRAPH_SEPARATOR
    })
    require(at.year in 1..9999)
    val offset = requireNotNull(zone.rules.getValidOffsets(at).singleOrNull())
    return at.toInstant(offset).toEpochMilli()
}

internal fun day48ReminderStart(title: String, at: LocalDateTime, zone: ZoneId, now: Long) =
    day48Start(title, at, zone).also { require(it > now) }

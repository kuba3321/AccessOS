package pl.accessos

import java.text.Normalizer
import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class ScreenProblem(val speech: String) {
    SOURCE("Nie mogę potwierdzić wyniku w podanej aplikacji."),
    REQUEST("Nie wiem, co dokładnie sprawdzić. Zapytaj o jedną rzecz."),
    NO_DATE("Nie widzę daty przy pliku. Sama godzina nie wystarczy."),
    MULTIPLE("Widzę kilka plików. O który plik chodzi?"),
    EMPTY("W tym widoku Pobranych nie ma pliku do sprawdzenia."),
    FOLDER("Nie mogę potwierdzić, że to folder Pobrane."),
    FIELD("Nie widzę na tym ekranie wiarygodnej odpowiedzi."),
    UNAVAILABLE("Nie mam dostępu do tego widoku. Wróć do aplikacji i spróbuj ponownie."),
    CHANGED("Ekran się zmienił. Przerwałam odczyt."),
    TIMEOUT("Sprawdzanie trwało za długo. Spróbuj ponownie."),
    UNPAIRED("Brakuje połączenia z komputerem."),
    FAILED("Nie udało mi się dokończyć sprawdzania. Spróbuj ponownie.");

    fun speechFor(scope: String?) =
        if (this == UNAVAILABLE && scope == "calendar_date")
            "Nie mogę sprawdzić daty w Kalendarzu. Możesz osobno zapytać o datę z telefonu."
        else speech
}

internal class ScreenReading private constructor(val text: String?, val problem: ScreenProblem?) {
    companion object {
        fun read(text: String) = ScreenReading(text, null)
        fun refuse(problem: ScreenProblem) = ScreenReading(null, problem)
    }
}

// Keep the original cells of each visible row. A separator inside a single label
// cannot create a title/value pair. Include duplicate and extra visible rows
// even when they don't fit in the planner menu.
internal data class ScreenEvidence(val pkg: String, val rows: List<List<String>>, val complete: Boolean = true) {
    companion object {
        const val FILES = "com.google.android.documentsui"
        const val CONTACTS = "com.google.android.contacts"
        const val CALENDAR = "com.google.android.calendar"
        const val HOME = "com.google.android.apps.nexuslauncher"
        const val SETTINGS = "com.android.settings"
        private val polish = Locale.forLanguageTag("pl-PL")
        private val accents = Regex("""\p{M}+""")
        private val size = Regex("""(\d{1,8}(?:[.,]\d{1,2})?)\s*(B|[KMGT]B|kB)""")
        private val fileName = Regex("""[\p{L}\p{N}][\p{L}\p{N} _().-]{0,68}\.[\p{L}\p{N}]{1,10}""")
        private val namedFile = Regex("""[\p{L}\p{N}_-]+\.[\p{L}\p{N}]{1,10}\b""")
        private val version = Regex("""[1-9]\d?(?:\.\d{1,2}){0,2}""")
        private val model = Regex("""[A-Za-z0-9][A-Za-z0-9 _.-]{1,49}""")
        private val inputDay = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
        private val spokenDay = DateTimeFormatter.ofPattern("EEEE, d MMMM", polish)
        private val fileDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        private val fileFullDate = DateTimeFormatter.ofPattern("MMM d, uuuu", Locale.US)
            .withResolverStyle(java.time.format.ResolverStyle.STRICT)

        fun source(scope: String?) = when (scope) {
            "file_name", "file_size", "file_date", "file_empty" -> FILES
            "contacts_empty" -> CONTACTS
            "calendar_date" -> CALENDAR
            "home_date" -> HOME
            "settings_model", "settings_android" -> SETTINGS
            else -> null
        }

        // A veto, never an action selector. A missing or contradictory model
        // scope cannot be repaired by guessing from the current screen.
        fun agrees(question: String, scope: String?): Boolean {
            val source = source(scope) ?: return false
            val q = Normalizer.normalize(question.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(accents, "").replace('ł', 'l')
            fun has(words: String) = Regex("""\b(?:$words)""").containsMatchIn(q)
            if (has("usun|kasuj|skasuj|wyczysc|zmien|przenies|wyslij|udostepnij|zapisz|dodaj|utworz|edytuj|zaloguj") ||
                has("kosz|ostatnich|recent|gmail|hasl|urodzin|rocznic|kontaktow z konta")) return false
            val files = has("plik|dokument|pobran|downloads")
            val contacts = has("kontakt")
            val calendar = has("kalendarz|calendar")
            val home = has("pulpit|ekran glown")
            val settings = has("ustawien|model|android|wersj")
            if (files && source != FILES || contacts && source != CONTACTS ||
                calendar && source != CALENDAR || home && source != HOME || settings && source != SETTINGS) return false
            val date = has("dat[aeoy]|dzien|dnia|dzis|kiedy|ktorego")
            val name = has("nazw|nazywa|zwie|tytul")
            val bytes = has("rozmiar|wielk|wag|wazy|duz|zajm|bajt|kilobajt|megabajt")
            val empty = has("pust|cos\\b|cokolwiek|jakis|jakies|sa\\b|zawiera|znajduj")
            return when (source) {
                FILES -> files && has("pobran|downloads") && !namedFile.containsMatchIn(q) && when (scope) {
                    "file_name" -> !date && !bytes && (name || has("(?:jaki|ktory|co to za) (?:plik|dokument)"))
                    "file_size" -> bytes && !name && !date
                    "file_date" -> date && !name && !bytes && !has("utworz|powstal|pobral")
                    else -> !name && !bytes && !date && (empty || has("czy"))
                }
                CONTACTS -> contacts && !name && !date && !bytes && !has("numer|adres|nazwisk")
                HOME, CALENDAR -> date && !name && !bytes && !has("jutr|wczoraj|godzin|wydarzen|spotkan")
                else -> !date && !bytes && if (scope == "settings_model") has("model") && !has("wersj")
                    else has("android|wersj.*system") && has("wersj|jakiego android|ktory android") && !has("model")
            }
        }
    }

    fun resolve(question: String, scope: String?, selected: String?, today: LocalDate = LocalDate.now()): ScreenReading {
        if (!agrees(question, scope)) return ScreenReading.refuse(ScreenProblem.REQUEST)
        if (pkg != source(scope)) return ScreenReading.refuse(ScreenProblem.SOURCE)
        if (!complete) return ScreenReading.refuse(ScreenProblem.FIELD)
        val row = rows.singleOrNull { it.joinToString(" • ") == selected }
        if (pkg == FILES) return file(scope, row)
        if (row == null) return ScreenReading.refuse(ScreenProblem.FIELD)
        val value = when (scope) {
            "contacts_empty" -> if (row == listOf("No contacts yet"))
                "W tym widoku nie widzę kontaktów. Nie znam liczby wszystkich zapisanych kontaktów." else null
            "home_date", "calendar_date" -> if (row == listOf(today.format(inputDay)))
                today.format(spokenDay) else null
            "settings_android" -> if (row.size == 2 && row.first() == "Android version" && version.matches(row.last()))
                "Wersja Androida to ${row.last()}." else null
            "settings_model" -> if (row.size == 2 && row.first() in setOf("Model", "Model & hardware") &&
                model.matches(row.last()) && row.last().any(Char::isLetter) && row.last() != row.first())
                "Model telefonu to ${row.last()}." else null
            else -> null
        }
        return value?.let(ScreenReading::read) ?: ScreenReading.refuse(ScreenProblem.FIELD)
    }

    private fun file(scope: String?, row: List<String>?): ScreenReading {
        if (rows.none { "Downloads" in it } || rows.any { "Recent" in it })
            return ScreenReading.refuse(ScreenProblem.FOLDER)
        val candidates = rows.filter {
            it.isNotEmpty() && (fileName.matches(it.first()) || it.drop(1).any(size::matches))
        }
        val empty = listOf("No items")
        if (empty in rows) {
            if (candidates.isNotEmpty()) return ScreenReading.refuse(ScreenProblem.FIELD)
            if (scope != "file_empty") return ScreenReading.refuse(ScreenProblem.EMPTY)
            if (row == empty) return ScreenReading.read("Ten widok Pobranych jest pusty.")
        }
        if (candidates.size > 1 && scope != "file_empty") return ScreenReading.refuse(ScreenProblem.MULTIPLE)
        if (scope == "file_date" && candidates.size == 1 && date(candidates.single()) == null)
            return ScreenReading.refuse(ScreenProblem.NO_DATE)
        if (row == null || row !in candidates || row.size !in 2..3 || !fileName.matches(row.first()))
            return ScreenReading.refuse(ScreenProblem.FIELD)
        val amount = row.drop(1).mapNotNull(size::matchEntire).singleOrNull() ?: return ScreenReading.refuse(ScreenProblem.FIELD)
        val value = when (scope) {
            "file_name" -> row.first()
            "file_empty" -> "W tym widoku Pobranych widzę plik."
            "file_date" -> date(row) ?: return ScreenReading.refuse(ScreenProblem.NO_DATE)
            else -> {
                val count = amount.groupValues[1].replace('.', ',')
                val unit = when (amount.groupValues[2]) {
                    "B" -> "bajt"
                    "KB", "kB" -> "kilobajt"
                    "MB" -> "megabajt"
                    "GB" -> "gigabajt"
                    else -> "terabajt"
                }
                val suffix = when {
                    ',' in count -> "a"
                    count == "1" -> ""
                    count.last() in '2'..'4' && count.takeLast(2).toInt() !in 12..14 -> "y"
                    else -> "ów"
                }
                "$count $unit$suffix"
            }
        }
        return ScreenReading.read(value)
    }

    private fun date(row: List<String>): String? {
        val raw = row.drop(1).singleOrNull { !size.matches(it) } ?: return null
        return runCatching {
            if (',' in raw) LocalDate.parse(raw, fileFullDate).format(DateTimeFormatter.ofPattern("d MMMM uuuu", polish))
            else MonthDay.parse(raw, fileDay).format(DateTimeFormatter.ofPattern("d MMMM", polish))
        }.getOrNull()
    }
}

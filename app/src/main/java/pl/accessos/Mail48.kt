package pl.accessos

import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONException

internal interface Mail48Source {
    fun list(query: String): List<String>
    fun get(id: String, full: Boolean): Mail48Message
    fun thread(threadId: String): List<Mail48Message>
    fun cancel()
}

internal class Mail48Message(
    val id: String, val from: String, val subject: String, val text: String,
    val threadId: String, val labels: Set<String> = emptySet()
) {
    val title get() = "${from.ifBlank { "Nieznany nadawca" }.clip(64)}. ${subject.ifBlank { "Bez tematu" }.clip(90)}."
    private val sentences get() = text.split(Regex("""(?<=[.!?])\s+|\n+""")).filter(String::isNotBlank)

    fun checkScope() {
        if (!mail48Id.matches(id) || !mail48Id.matches(threadId)) throw Mail48Failure.invalidResponse()
        if (!mail48Subject(subject)) throw Mail48Failure(
            "Temat wiadomości nie spełnia warunku testu. Wyszukaj list ze słowem AccessOS w temacie."
        )
        if (labels.any { it == "TRASH" || it == "SPAM" || it == "DRAFT" }) throw Mail48Failure(
            "Pomijam szkice, spam i kosz. Wyszukaj inną wiadomość testową."
        )
    }

    fun find(phrase: String): String {
        if (text.isBlank()) return unavailable
        val quotes = sentences.asSequence().mapNotNull { sentence ->
            val start = sentence.indexOf(phrase, ignoreCase = true)
            if (start < 0) null else {
                val offset = (start - 60).coerceAtLeast(0)
                (if (offset > 0) "… " else "") + sentence.drop(offset).clip(270)
            }
        }.take(3).toList()
        return if (quotes.isEmpty()) "Nie znalazłam tej frazy w dostępnej treści. Spróbuj krótszej frazy."
        else quotes.joinToString(" ", "Cytuję pasujące fragmenty. ")
    }

    fun read(): String {
        if (text.isBlank()) return unavailable
        return if (text.length > 2500) "Czytam tylko pierwsze 2500 znaków. " + text.clip(2500) else text
    }

    companion object {
        const val unavailable = "Brak dostępnej treści tekstowej. Otwórz wiadomość w Gmailu."
    }
}

private fun String.clip(size: Int) = if (length <= size) this else take(size).dropLastWhile(Char::isHighSurrogate) + "… fragment."

internal val mail48Id = Regex("[a-zA-Z0-9_-]{1,128}")
private val searchWord = Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N}._@+-]*""")
private val operators = setOf("OR", "AND", "NOT", "AROUND")
private val marker = Regex("""(?:^|[^\p{L}\p{M}\p{N}_])accessos(?:$|[^\p{L}\p{M}\p{N}_])""")

internal fun mail48Query(input: String): String? {
    if (input.length > 160) return null
    val phrase = input.trim(' ')
    if (phrase.isEmpty()) return "subject:AccessOS in:inbox"
    if (phrase.split(' ').any { it.isNotEmpty() && (!searchWord.matches(it) || it.uppercase() in operators) }) return null
    return "subject:AccessOS \"$phrase\""
}

internal fun mail48Subject(subject: String) = marker.containsMatchIn(subject.lowercase())

internal class Mail48(private val source: Mail48Source) {
    constructor(token: String) : this(Mail48Http(token))

    private class State(val rows: List<Mail48Message>? = null, val selected: Mail48Message? = null)
    private val state = AtomicReference<State?>(State())
    private val stopped = "Odczyt poczty zatrzymany."

    // The worker serializes questions. STOP must never wait for the worker.
    fun cancel() {
        state.set(null)
        source.cancel()
    }

    @Synchronized fun ask(action: String, query: String, index: Int): String {
        val old = state.get() ?: return stopped
        if (action == "search" && (index !in 0..5 || mail48Query(query) == null)) {
            if (!state.compareAndSet(old, State(emptyList()))) return stopped
            return "Podaj zwykłą frazę bez operatorów wyszukiwania lub zostaw puste pole."
        }
        if (action !in setOf("search","find","read","thread","deadline","summary","compare","draft") ||
            index !in 0..5 || query.length > 160 || Regex("""[|\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""").containsMatchIn(query) ||
            action == "find" && query.isBlank() || query.isNotEmpty() && action !in setOf("search","find","draft")) {
            return "Nie obsługuję tej prośby. Spróbuj wyszukać wiadomość."
        }
        when (action) {
            "thread" -> if (old.rows.isNullOrEmpty()) return "Najpierw wyszukaj wiadomość i wybierz jej numer."
            "summary", "deadline", "compare" ->
                return "Analiza poczty jest wyłączona. Mogę przeczytać wiadomość lub znaleźć dokładną frazę."
            "draft" -> {
                if (query.isBlank()) return "Mogę tylko odczytać Twój tekst. Wpisz go w polu odpowiedzi."
                return if (state.get() == null) stopped
                else "Odczytuję Twój tekst. Niczego nie wysłałam ani nie zapisałam. ${query.trim()}"
            }
        }
        val fresh = action == "search" || old.rows == null
        return try {
            val rows = if (fresh) {
                val filter = if (action == "search") query.trim() else ""
                source.list(filter).take(5).map { fetch(it, false) }
            } else old.rows.orEmpty()
            val previous = if (fresh) null else old.selected
            var selected = previous
            val position = if (index > 0) index - 1 else rows.indexOfFirst { it.id == previous?.id }.coerceAtLeast(0)
            val answer = when {
                rows.isEmpty() -> "Brak wyników. Spróbuj innego wyszukiwania."
                action == "search" -> rows.mapIndexed { i, m -> "${i+1}. ${m.title}" }
                    .joinToString(" ", "Wyniki z Gmaila. ", " Podaj numer wiadomości.")
                position !in rows.indices -> "Brak takiego numeru. Na liście jest ${rows.size}."
                else -> {
                    val anchor = rows[position]
                    val window = if (action == "thread") threadWindow(anchor, position) else null
                    val headers = window?.messages ?: listOf(anchor)
                    headers.mapIndexed { i, header ->
                        val mail = previous?.takeIf { it.id == header.id } ?: fetch(header.id, true)
                        if (mail.threadId != header.threadId || mail.subject != header.subject) {
                            throw Mail48Failure.invalidResponse()
                        }
                        if (mail.id == anchor.id) selected = mail
                        val number = if (window == null) "${position + 1}" else "${window.start + i + 1} z ${window.size}"
                        val title = "Wiadomość $number. ${mail.title}"
                        if (action == "find") "$title ${mail.find(query.trim())}"
                        else "$title Treść. ${mail.read()}"
                    }.joinToString(" ", prefix = window?.intro.orEmpty())
                }
            }
            if (state.compareAndSet(old, State(rows, selected))) answer else stopped
        } catch (e: Exception) {
            if (!state.compareAndSet(old, State(emptyList()))) stopped
            else when (e) {
                is Mail48Failure -> e.hint
                is IOException -> "Nie udało się dokończyć połączenia z Gmailem. Sprawdź sieć i wyszukaj ponownie."
                is JSONException -> Mail48Failure.invalidResponse().hint
                else -> "Odczyt Gmaila nie powiódł się. Spróbuj ponownie wyszukać wiadomość."
            }
        }
    }

    private class ThreadWindow(
        val messages: List<Mail48Message>, val start: Int, val size: Int, val intro: String
    )

    private fun threadWindow(anchor: Mail48Message, position: Int): ThreadWindow {
        check(state.get() != null)
        val entries = source.thread(anchor.threadId)
        val ids = mutableSetOf<String>()
        // Check every header, including the ones beyond the reading window, before fetching any body.
        for (entry in entries) {
            entry.checkScope()
            if (entry.threadId != anchor.threadId || !ids.add(entry.id)) throw Mail48Failure.invalidResponse()
        }
        val index = entries.indexOfFirst { it.id == anchor.id && it.subject == anchor.subject }
        if (index < 0) throw Mail48Failure("Nie odnajduję wybranej wiadomości w wątku. Wyszukaj ją ponownie.")
        val size = entries.size
        val start = minOf(index, (size - 5).coerceAtLeast(0))
        val end = minOf(start + 5, size)
        val limit = if (size > 5) "Czytam tylko wiadomości od ${start + 1} do $end z $size. " else ""
        return ThreadWindow(entries.subList(start, end), start, size, "Wątek z pozycji ${position + 1}. $limit")
    }

    private fun fetch(id: String, full: Boolean): Mail48Message {
        check(state.get() != null)
        val message = source.get(id, full)
        message.checkScope()
        if (message.id != id) throw Mail48Failure.invalidResponse()
        return message
    }
}

internal class Mail48Failure(val hint: String) : Exception() {
    companion object {
        fun invalidResponse() = Mail48Failure(
            "Odpowiedź Gmaila jest niepełna lub niespójna. Wyszukaj wiadomość ponownie."
        )
    }
}

package pl.accessos

import java.util.concurrent.atomic.AtomicReference

internal interface Mail48Source {
    fun list(query: String): List<String>
    fun get(id: String, full: Boolean): Mail48Message
    fun cancel()
}

internal class Mail48Message(val id: String, val from: String, val subject: String, val text: String) {
    val title get() = "${from.ifBlank { "Nieznany nadawca" }.clip(64)}. ${subject.ifBlank { "Bez tematu" }.clip(90)}."
    private val sentences get() = text.split(Regex("""(?<=[.!?])\s+|\n+""")).filter(String::isNotBlank)

    fun summary(): String {
        if (text.isBlank()) return unavailable
        val parts = sentences
        val key = parts.drop(1).firstOrNull { date.containsMatchIn(it) || it.contains("proszę", true) }
        return listOfNotNull(parts.first(), key ?: parts.getOrNull(1)).joinToString(" ").clip(360)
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

    fun deadline(): String {
        if (text.isBlank()) return unavailable
        val candidates = sentences.filter { date.containsMatchIn(it) }.take(3)
        return if (candidates.isEmpty()) "Nie rozpoznaję terminu w tym tekście. Sprawdź całą wiadomość."
        else "Możliwe terminy. Cytuję. ${candidates.joinToString(" ").clip(540)} Sprawdź je u nadawcy."
    }

    companion object {
        const val unavailable = "Brak dostępnej treści tekstowej. Otwórz wiadomość w Gmailu."
        private val date = Regex(
            """\b(?:termin\w*|najpóźniej|jutro|dzisiaj|do końca|\d{1,2}[./-]\d{1,2}(?:[./-]\d{2,4})?|\d{4}-\d\d-\d\d|\d{1,2} (?:stycznia|lutego|marca|kwietnia|maja|czerwca|lipca|sierpnia|września|października|listopada|grudnia)|do (?:poniedziałku|wtorku|środy|czwartku|piątku|soboty|niedzieli))\b""",
            RegexOption.IGNORE_CASE
        )
    }
}

private fun String.clip(size: Int) = if (length <= size) this else take(size).dropLastWhile(Char::isHighSurrogate) + "… fragment."

internal class Mail48(private val source: Mail48Source) {
    constructor(token: String) : this(Mail48Http(token))

    private class State(val rows: List<Mail48Message>? = null, val selected: Mail48Message? = null)
    private val state = AtomicReference<State?>(State())
    private val stopped = "Odczyt poczty zatrzymany."

    // Only the worker serializes questions. STOP must never wait for the worker.
    fun cancel() {
        state.set(null)
        source.cancel()
    }

    @Synchronized fun ask(action: String, query: String, index: Int): String {
        val old = state.get() ?: return stopped
        if (action !in setOf("search","find","read","deadline","summary","compare","draft") ||
            index !in 0..5 || query.length > 160 || Regex("""[|\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""").containsMatchIn(query) ||
            action == "find" && query.isBlank() || query.isNotEmpty() && action !in setOf("search","find","draft")) {
            return "Nie obsługuję tej prośby. Spróbuj wyszukać wiadomość."
        }
        val fresh = action == "search" || old.rows == null
        return try {
            val rows = if (fresh) {
                val filter = if (action == "search") query.trim() else ""
                source.list(filter.ifEmpty { "in:inbox" }).take(5).map { source.get(it, false) }
            } else old.rows.orEmpty()
            val previous = if (fresh) null else old.selected
            var selected = previous
            val position = if (index > 0) index - 1 else rows.indexOfFirst { it.id == previous?.id }.coerceAtLeast(0)
            fun load(n: Int): Mail48Message {
                val id = rows[n].id
                return previous?.takeIf { it.id == id && it.text.isNotBlank() } ?: source.get(id, true)
            }
            val answer = when {
                rows.isEmpty() -> "Brak wyników. Spróbuj innego wyszukiwania."
                action == "search" -> rows.mapIndexed { i, m -> "${i+1}. ${m.title}" }
                    .joinToString(" ", "Wyniki z Gmaila. ", " Podaj numer wiadomości.")
                position !in rows.indices -> "Brak takiego numeru. Na liście jest ${rows.size}."
                action == "compare" && rows.size < 2 -> "Do porównania potrzebuję dwóch wiadomości."
                else -> {
                    val mail = if (action == "draft") rows[position] else load(position)
                    selected = mail
                    val title = "Wiadomość ${position + 1}. ${mail.title}"
                    when (action) {
                        "find" -> "$title ${mail.find(query.trim())}"
                        "deadline" -> "$title ${mail.deadline()}"
                        "summary" -> "$title Wybrane fragmenty. ${mail.summary()}"
                        "draft" -> {
                            val reply = query.trim().ifEmpty { "Dzień dobry, dziękuję za wiadomość. Proszę o potwierdzenie szczegółów." }
                            "$title Propozycja odpowiedzi. Niczego nie wysłano ani nie zapisano. $reply"
                        }
                        "compare" -> {
                            val other = rows.indexOfFirst { it.id == previous?.id && it.id != mail.id }
                                .takeIf { it >= 0 } ?: if (position == 0) 1 else 0
                            val second = load(other)
                            val by = if (mail.from.isNotBlank() && mail.from == second.from) "Ten sam nagłówek nadawcy." else ""
                            "Porównuję fragmenty. $by $title ${mail.summary()} Wiadomość ${other+1}. ${second.title} ${second.summary()}"
                        }
                        else -> "$title Treść. ${mail.read()}"
                    }
                }
            }
            if (state.compareAndSet(old, State(rows, selected))) answer else stopped
        } catch (e: Exception) {
            if (!state.compareAndSet(old, State(emptyList()))) stopped
            else if (e is Mail48Failure) e.hint
            else "Odczyt Gmaila nie powiódł się. Spróbuj ponownie wyszukać wiadomość."
        }
    }
}

internal class Mail48Failure(val hint: String) : Exception()
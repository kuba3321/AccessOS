package pl.accessos

import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONException

internal interface Mail48Source {
    fun list(query: String): List<String>
    val hasMore: Boolean get() = false
    val singleResult: Boolean get() = false
    fun more(): List<String> = emptyList()
    fun get(id: String, full: Boolean): Mail48Message
    fun thread(threadId: String): List<Mail48Message>
    fun cancel()
}

internal class Mail48Message(
    val id: String, val from: String, val subject: String, val text: String,
    val threadId: String, val labels: Set<String> = emptySet(),
    val date: java.time.Instant? = null, val attachments: String = ""
) {
    fun sameHeader(other:Mail48Message) = id == other.id && threadId == other.threadId &&
        subject == other.subject && from == other.from && date == other.date
    val timestamp: String get() = date?.let {
        java.time.format.DateTimeFormatter.ofPattern("d MMMM uuuu, HH:mm",java.util.Locale.forLanguageTag("pl"))
            .withZone(java.time.ZoneId.systemDefault()).format(it) + ". "
    }.orEmpty()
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

    fun read(longForm:Boolean=false): String {
        if (text.isBlank()) return unavailable
        val limit = if (longForm) 12000 else 2500
        return if (text.length > limit) "Czytam tylko pierwsze $limit znaków. " + text.clip(limit) else text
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

internal class Mail48(private val source: Mail48Source, private val refresh:Boolean=false) {

    private class State(val rows: List<Mail48Message>? = null, val selected: Mail48Message? = null,
        val place: MailPlace101? = null, val pageStart:Int = 0)
    private val state = AtomicReference<State?>(State())
    val canContinue get() = state.get()?.place != null
    val canListMore get() = refresh && (state.get()?.rows?.size ?: 0) in 1..20 && source.hasMore
    fun pageIndices(): IntRange = state.get()?.let { (it.pageStart+1)..(it.rows?.size ?: 0) } ?: IntRange.EMPTY
    private val stopped = "Odczyt poczty zatrzymany."
    // The local panel alone receives a bounded excerpt. Neither the mailbox nor
    // the voice session keeps its text after this synchronous worker operation.
    private var capture: ((String,String,Int,Boolean) -> Unit)? = null
    @Synchronized fun withFragment(block:()->String): Pair<String,MailFragment101?> {
        check(capture == null)
        var current:State? = null
        var part:MailFragment101? = null
        capture = { source,body,offset,atEnd ->
            part = MailFragment101(source,body,offset,atEnd=atEnd) { current!=null && state.get()===current }
        }
        return try {
            val result = block()
            current = state.get()
            result to part?.takeIf { it.current() }
        } finally { capture=null }
    }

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
        val navigation = action == "more" || action == "next"
        if ((!navigation && action !in setOf("search","find","read","thread","deadline","summary","compare","draft")) ||
            navigation && (!refresh || index != 0) || index !in 0..(if(refresh) 20 else 5) ||
            query.length > 160 || Regex("""[|\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""").containsMatchIn(query) ||
            action == "find" && query.isBlank() || query.isNotEmpty() && action !in setOf("search","find","draft")) {
            return "Nie obsługuję tej prośby. Spróbuj wyszukać wiadomość."
        }
        when (action) {
            "more" -> if (!canListMore) return "Nie ma kolejnej strony w tym zakresie. Wyszukaj ponownie."
            "next" -> if (old.place == null) return "Nie ma dalszej części. Wybierz wiadomość lub wątek."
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
            val rollover=action=="more" && old.rows?.size==20
            val pageStart = if(fresh || rollover) 0 else if(action=="more") old.rows.orEmpty().size else old.pageStart
            val rows = if (fresh) {
                val filter = if (action == "search") query.trim() else ""
                source.list(filter).take(if (refresh)20 else 5).map { fetch(it, false) }
            } else if (action=="more") {
                (if(rollover)emptyList() else old.rows.orEmpty()) + source.more().map { fetch(it,false) }
            } else old.rows.orEmpty()
            val previous = if (fresh || rollover) null else old.selected
            val only = refresh && fresh && rows.size==1 && !source.hasMore && source.singleResult
            var selected = if(only) rows.single() else previous
            var place = if (!rollover && (action=="more" || action=="find")) old.place else null
            val position = if (index > 0) index - 1 else rows.indexOfFirst { it.id == previous?.id }.coerceAtLeast(0)
            val answer = when {
                rows.isEmpty() -> "Brak wyników. Spróbuj innego wyszukiwania."
                action=="search" && only -> {
                    val hit = rows.single()
                    "Jeden wątek. Ostatnia wiadomość. "+hit.timestamp+hit.title+
                        " Możesz poprosić o odczyt wiadomości lub wątku bez numeru."
                }
                action == "search" || action=="more" -> {
                    val intro = if(rollover) "Nowa lista. Numeruję od 1. " else if(refresh) "Gmail. Ostatnie wiadomości z dostępnych wątków. " else "Wyniki z Gmaila. "
                    val tail = when {
                        refresh && rows.size==1 && !source.hasMore -> "Nie potwierdziłam kompletności listy."
                        !source.hasMore -> "To koniec dostępnych wyników."
                        rows.size >= 20 -> "Limit tej listy to 20 wątków. Dalsze wyniki zastąpią tę listę."
                        else -> "Są dalsze wyniki."
                    }
                    rows.drop(pageStart).mapIndexed { i, m -> (pageStart+i+1).toString()+". "+m.timestamp+m.title }
                        .joinToString(" ", intro, " $tail Podaj numer wiadomości.")
                }
                refresh && index==0 && selected==null ->
                    "Nie mam jednoznacznego wyboru. Wybierz numer z bieżącej listy."
                position !in rows.indices -> "Brak takiego numeru. Na liście jest ${rows.size}."
                refresh && action in setOf("read","thread","next") -> {
                    val resume = old.place.takeIf { action == "next" }
                    val anchorIndex = resume?.position ?: position
                    val anchor = rows[anchorIndex]
                    val thread = resume?.thread ?: (action == "thread")
                    val entries = if (thread) checkedThread(anchor) else listOf(anchor)
                    val result = MailPlace101.read(entries, anchorIndex, thread, resume, capture) { fetch(it,true) }
                    selected = anchor
                    place = result.second
                    result.first
                }
                else -> {
                    val anchor = rows[position]
                    val window = if (action == "thread") threadWindow(anchor, position) else null
                    val headers = window?.messages ?: listOf(anchor)
                    headers.mapIndexed { i, header ->
                        val mail = previous?.takeIf { !refresh && it.id == header.id } ?: fetch(header.id, true)
                        if (mail.threadId != header.threadId || mail.subject != header.subject) {
                            throw Mail48Failure.invalidResponse()
                        }
                        if (mail.id == anchor.id) selected = if(refresh)anchor else mail
                        val number = if (window == null) "${position + 1}" else "${window.start + i + 1} z ${window.size}"
                        val title = "Wiadomość $number. ${mail.title}"
                        if (action == "find") "$title ${mail.find(query.trim())}"
                        else "$title Treść. ${mail.read(longForm=refresh && action=="read")}"
                    }.joinToString(" ", prefix = window?.intro.orEmpty())
                }
            }
            if (state.compareAndSet(old, State(rows, selected, place, pageStart))) answer else stopped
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

    private fun checkedThread(anchor: Mail48Message): List<Mail48Message> {
        check(state.get() != null)
        val entries = source.thread(anchor.threadId)
        val ids = mutableSetOf<String>()
        // Check every header, including the ones beyond the reading window, before fetching any body.
        for (entry in entries) {
            entry.checkScope()
            if (entry.threadId != anchor.threadId || !ids.add(entry.id)) throw Mail48Failure.invalidResponse()
        }
        if (entries.none { it.sameHeader(anchor) }) throw Mail48Failure("Nie odnajduję wybranej wiadomości w wątku. Wyszukaj ją ponownie.")
        return entries
    }

    private fun threadWindow(anchor: Mail48Message, position: Int): ThreadWindow {
        val entries = checkedThread(anchor)
        val index = entries.indexOfFirst { it.id == anchor.id }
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

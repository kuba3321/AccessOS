package pl.accessos

import java.time.LocalTime
import java.time.format.DateTimeFormatter

class Conversation(
    val sentences: List<String> = ExampleMail.sentences,
    private val tools: DemoTools = DemoTools(),
    private val clock: () -> LocalTime = LocalTime::now
) {
    // JVM signature used by the 0.2.0 playback probe.
    constructor(sentences: List<String>, clock: () -> LocalTime) : this(sentences, DemoTools(), clock)

    init { require(sentences.isNotEmpty() && sentences.none { it.isBlank() }) }

    private data class Pending(val answer: Answer, val subject: Inquiry?)

    private var source = tools.stamp()
    private var pending: Pending? = null
    private var last: Answer? = null
    private var topic: Inquiry? = null
    var bookmark: Bookmark? = null
        private set

    fun snapshot(): TaskState {
        val now = tools.stamp()
        if (now != source) {
            clear()
            source = now
        }
        return TaskState(bookmark, topic, source)
    }

    fun valid(state: TaskState): Boolean = state.source == tools.stamp()

    private fun prepare(answer: Answer, subject: Inquiry? = null): Answer {
        pending = Pending(answer, subject)
        return answer
    }

    // Only the active playback can commit its exact answer, including its provenance.
    fun delivered(answer: Answer) {
        val candidate = pending ?: return
        if (candidate.answer !== answer) return
        discardPending()
        if (source != tools.stamp()) return clear()
        last = answer
        topic = candidate.subject
    }

    fun discardPending() {
        pending = null
    }

    fun answer(decision: Decision): Reply {
        discardPending()
        val state = snapshot()
        val mark = state.bookmark
        return when (decision) {
            Command.CLOCK -> {
                val now = clock()
                prepare(Answer(now.format(DateTimeFormatter.ofPattern("HH:mm")), listOf(spokenTime(now))))
            }
            Command.REPEAT ->
                last ?: if (mark != null) replay(mark) else guidance("Brak odpowiedzi", "Nie mam jeszcze odpowiedzi. Zapytaj o godzinę.")
            Command.OPEN -> {
                clear()
                if (tools.permits(state.source)) move(Bookmark(sentences.size))
                else guidance("Zmiana źródła", "Ten przykład jest niedostępny. Wróć do właściwej wiadomości.")
            }
            Command.RESTART ->
                if (mark == null) noMail() else move(mark.copy(next = 0, lastStarted = null))
            Command.RESUME ->
                when {
                    mark == null -> noMail()
                    mark.finished -> guidance("Koniec wiadomości", "To już koniec wiadomości. Możesz powiedzieć „czytaj od początku”.")
                    else -> move(mark)
                }
            Command.PREVIOUS ->
                when {
                    mark == null -> noMail()
                    mark.current == 0 -> move(mark.copy(next = 0), "To pierwsze zdanie.")
                    else -> move(mark.copy(next = mark.current - 1))
                }
            Command.REPLAY ->
                if (mark == null) noMail() else replay(mark)
            Command.SLOW -> changePace(Pace.SLOW)
            Command.FAST -> changePace(Pace.FAST)
            Command.NORMAL -> changePace(Pace.NORMAL)
            Command.CLOSE -> {
                clear()
                Answer("Zakończono", listOf("Zakończono. Miejsce czytania zostało usunięte."))
            }
            Command.PAUSE -> Answer(if (mark == null) "Czekam." else "Pauza. Miejsce w liście jest zapisane.")
            Command.CLARIFY_POSITION -> guidance("Od którego miejsca?",
                "Powiedz „czytaj dalej”, żeby wrócić do przerwanego zdania, albo „od początku”.")
            Command.CLARIFY -> if (mark != null)
                guidance("Doprecyzuj", "Chcesz czytać dalej czy powtórzyć ostatnie zdanie?")
            else guidance("Doprecyzuj", "O co dokładnie chodzi? Naciśnij i powiedz to inaczej.")
            Command.HELP -> Answer("Pomoc", if (mark == null) listOf(
                "Poproś o przeczytanie przykładowego listu, godzinę albo temperaturę w salonie lub gabinecie.",
                "Żeby przerwać, wybierz Stop. Naciśnij ponownie, żeby mówić."
            ) else listOf(
                "Możesz zapytać o godzinę i miejsce spotkania albo skąd to wiem.",
                "Poproś o dalsze czytanie, powtórzenie zdania, cofnięcie, zmianę tempa lub zamknięcie listu."
            ))
            is Inquiry -> lookup(decision, state)
            is Explanation -> prepare(Answer("Odpowiedź", listOf(decision.text)))
            Command.UNAVAILABLE -> guidance("Brak połączenia", "Nie mogę teraz połączyć się z modelem. Spróbuj ponownie.")
            Command.UNKNOWN -> guidance("Nie rozumiem", "Nie rozumiem. Naciśnij przycisk i powiedz „pomoc”.")
        }
    }

    private fun lookup(query: Inquiry, state: TaskState): Reply {
        when (query.topic) {
            Topic.TEMPERATURE, Topic.SETPOINT -> if (query.room == null)
                return prepare(Answer("Który pokój?", listOf("Chodzi o salon czy gabinet?")), query)
            Topic.SOURCE -> if (state.topic == null || state.topic.needsRoom())
                return guidance("Brak źródła", "Nie mam poprzedniej odpowiedzi o liście ani o temperaturze.")
            else -> if (state.bookmark == null) return noMail()
        }
        val finding = tools.lookup(query, state, sentences)
        if (!valid(state)) {
            clear()
            return guidance("Źródło się zmieniło", "Dane się zmieniły. Wybierz źródło ponownie.")
        }
        if (finding == null || finding.source != state.source) {
            if (state.topic?.needsRoom() == true) {
                topic = null
                last = null
            }
            return guidance("Brak danych", "Nie mogę potwierdzić tej informacji. Spróbuj ponownie.")
        }
        val subject = if (query.topic == Topic.SOURCE) state.topic else finding.subject
        return prepare(finding.answer, subject)
    }

    private fun Inquiry.needsRoom() = room == null && (topic == Topic.TEMPERATURE || topic == Topic.SETPOINT)

    private fun guidance(title: String, hint: String) = Answer(title, listOf(hint), true)

    private fun noMail() = guidance("Brak wiadomości", "Nie ma otwartej wiadomości. Powiedz „przeczytaj wiadomość”.")

    private fun move(mark: Bookmark, cue: String? = null): Read {
        bookmark = mark
        return Read(mark.next, cue = cue)
    }

    private fun replay(mark: Bookmark): Reply {
        val index = mark.lastStarted
            ?: return guidance("Początek", "Jeszcze nic nie przeczytałam. Powiedz „czytaj dalej”.")
        return Read(index, once = true)
    }

    private fun changePace(pace: Pace): Reply {
        val mark = bookmark ?: return noMail()
        if (mark.finished) return guidance("Koniec wiadomości", "To już koniec. Powiedz „czytaj od początku”.")
        val cue = when (pace) {
            Pace.SLOW -> "Czytam wolniej."
            Pace.NORMAL -> "Wracam do zwykłego tempa."
            Pace.FAST -> "Czytam szybciej."
        }
        return move(mark.copy(pace = pace), cue)
    }

    fun started(index: Int) {
        last = null
        bookmark = bookmark?.copy(lastStarted = index)
    }

    fun completed(index: Int) {
        val mark = checkNotNull(bookmark)
        check(mark.next == index)
        bookmark = mark.copy(next = index + 1)
    }

    fun clear() {
        discardPending()
        topic = null
        last = null
        bookmark = null
    }

    companion object {

        private val hours = ("północ|pierwsza|druga|trzecia|czwarta|piąta|szósta|siódma|ósma|dziewiąta|" +
            "dziesiąta|jedenasta|dwunasta|trzynasta|czternasta|piętnasta|szesnasta|siedemnasta|" +
            "osiemnasta|dziewiętnasta|dwudziesta|dwudziesta pierwsza|dwudziesta druga|dwudziesta trzecia").split('|')
        private val small = ("zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście " +
            "dwanaście trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście").split(' ')
        private val tens = listOf("", "", "dwadzieścia", "trzydzieści", "czterdzieści", "pięćdziesiąt")

        fun spokenTime(time: LocalTime): String = "Jest "+clockValue(time)+"."

        internal fun clockValue(time: LocalTime): String {
            val m = time.minute
            val h = if (time.hour == 0 && m != 0) "zero" else hours[time.hour]
            val minutes = when {
                m == 0 -> ""
                m < 10 -> " zero ${small[m]}"
                m < 20 -> " ${small[m]}"
                m % 10 == 0 -> " ${tens[m / 10]}"
                else -> " ${tens[m / 10]} ${small[m % 10]}"
            }
            return h+minutes
        }
    }
}

package pl.accessos

import java.time.LocalTime
import java.time.format.DateTimeFormatter

class Conversation(
    val sentences: List<String> = ExampleMail.sentences,
    private val clock: () -> LocalTime = LocalTime::now
) {
    init { require(sentences.isNotEmpty() && sentences.none { it.isBlank() }) }

    private var last: Answer? = null
    var bookmark: Bookmark? = null
        private set

    fun answer(decision: Decision): Reply {
        val mark = bookmark
        return when (decision) {
            Command.CLOCK -> {
                val now = clock()
                Answer(now.format(DateTimeFormatter.ofPattern("HH:mm")), listOf(spokenTime(now))).also { last = it }
            }
            Command.REPEAT ->
                last ?: if (mark != null) replay(mark) else guidance("Brak odpowiedzi", "Nie mam jeszcze odpowiedzi. Zapytaj o godzinę.")
            Command.OPEN ->
                move(Bookmark(sentences.size))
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
                    mark.current == 0 -> move(mark, "To pierwsze zdanie.")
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
            Command.HELP -> Answer("Pomoc", if (mark == null) listOf(
                "Powiedz „przeczytaj wiadomość” albo zapytaj o godzinę.",
                "Dotknij środka ekranu, żeby przerwać. Naciśnij ponownie, żeby wydać polecenie."
            ) else listOf(
                "Możesz powiedzieć „czytaj dalej”, „wróć o jedno zdanie” albo „powtórz ostatnie zdanie”.",
                "Żeby zmienić tempo, powiedz „zwolnij”, „czytaj szybciej” albo „normalne tempo”.",
                "Powiedz „zakończ”, żeby zamknąć wiadomość."
            ))
            is Explanation -> Answer("Odpowiedź", listOf(decision.text)).also { last = it }
            Command.UNAVAILABLE -> guidance("Brak połączenia", "Nie mogę teraz połączyć się z modelem. Spróbuj ponownie.")
            Command.UNKNOWN -> guidance("Nie rozumiem", "Nie rozumiem. Naciśnij przycisk i powiedz „pomoc”.")
        }
    }

    private fun guidance(title: String, hint: String) = Answer(title, listOf(hint), true)

    private fun noMail() = guidance("Brak wiadomości", "Nie ma otwartej wiadomości. Powiedz „przeczytaj wiadomość”.")

    private fun move(mark: Bookmark, cue: String? = null): Read {
        bookmark = mark
        last = null
        return Read(mark.next, cue = cue)
    }

    private fun replay(mark: Bookmark): Reply {
        val index = mark.lastStarted
            ?: return guidance("Początek", "Jeszcze nic nie przeczytałam. Powiedz „czytaj dalej”.")
        last = null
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
        bookmark = bookmark?.copy(lastStarted = index)
    }

    fun completed(index: Int) {
        val mark = checkNotNull(bookmark)
        check(mark.next == index)
        bookmark = mark.copy(next = index + 1)
    }

    fun clear() {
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

        fun spokenTime(time: LocalTime): String {
            val m = time.minute
            val h = if (time.hour == 0 && m != 0) "zero" else hours[time.hour]
            val minutes = when {
                m == 0 -> ""
                m < 10 -> " zero ${small[m]}"
                m < 20 -> " ${small[m]}"
                m % 10 == 0 -> " ${tens[m / 10]}"
                else -> " ${tens[m / 10]} ${small[m % 10]}"
            }
            return "Jest $h$minutes."
        }
    }
}

package pl.accessos

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Answer(val display: String, val speech: List<String> = listOf(display), val guidance: Boolean = false)

class Conversation(private val clock: () -> LocalTime = LocalTime::now) {
    private var last: Answer? = null

    fun answer(input: String): Answer {
        val phrase = input.lowercase(Locale.forLanguageTag("pl"))
            .replace(Regex("[^a-ząćęłńóśźż]+"), " ").trim()
            .removePrefix("proszę ").removeSuffix(" proszę")
        val response = when (phrase) {
            "która jest godzina", "która godzina", "która jest", "godzina", "podaj godzinę",
            "podaj mi godzinę", "którą mamy godzinę", "jaka jest godzina", "powiedz która jest godzina",
            "powiedz mi która jest godzina", "która teraz jest godzina", "która jest teraz godzina" -> {
                val now = clock()
                Answer(now.format(DateTimeFormatter.ofPattern("HH:mm")), listOf(spokenTime(now)))
            }
            "powtórz", "powtórz to", "jeszcze raz", "powiedz jeszcze raz", "powtórz ostatnią odpowiedź" ->
                return last ?: Answer("Brak odpowiedzi", listOf("Nie mam jeszcze odpowiedzi. Zapytaj o godzinę."), true)
            "czytaj", "czytaj tekst", "przeczytaj tekst", "czytaj przykład", "przeczytaj przykład",
            "przeczytaj przykładowy tekst", "czytaj długi tekst", "przeczytaj długi tekst",
            "czytaj wiadomość", "przeczytaj wiadomość" -> sample
            else -> return Answer("Nie rozumiem", listOf("Nie rozumiem. Naciśnij przycisk i zapytaj o godzinę."), true)
        }
        last = response
        return response
    }

    fun clear() { last = null }

    companion object {
        val sample = Answer("Czytam przykład", listOf(
            "To jest przykładowa wiadomość. Możesz ją zatrzymać w każdej chwili.",
            "Dzień dobry, w sobotę spotykamy się przy głównym wejściu do ogrodu botanicznego.",
            "Po krótkim spacerze po szklarni przewodnik pokaże nam rośliny, które kwitną tylko nocą.",
            "Jeśli będzie padało, zamiast spaceru zapraszam na pokaz zdjęć w sali obok kawiarni.",
            "Proszę zabrać wygodne buty i coś do picia. Do zobaczenia w sobotę.",
            "Koniec przykładowej wiadomości."
        ))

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

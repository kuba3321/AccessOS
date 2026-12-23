package pl.accessos

// The fixture is already split at editorial sentence boundaries. Never pass its text
// back into the command parser, even when a sentence sounds like an instruction.
object ExampleMail {
    val sentences = listOf(
        "To przykładowa wiadomość o wieczornym zwiedzaniu ogrodu botanicznego.",
        "Dzień dobry, piszę w sprawie sobotniego spaceru po ogrodzie i wizyty w szklarni.",
        "Spotkamy się przy bocznej bramie od strony parku, tuż obok drewnianego mostku.",
        "W poprzedniej wiadomości podałam godzinę siedemnastą, ale musieliśmy zmienić plan.",
        "Zaczynamy o osiemnastej trzydzieści, czyli półtorej godziny później.",
        "Proszę przyjść dziesięć minut wcześniej.",
        "Na miejscu będzie czekać przewodnik, który pomoże każdemu znaleźć swoją grupę.",
        "Najpierw przejdziemy aleją lipową do niewielkiego stawu za oranżerią.",
        "Zatrzymamy się tam na chwilę, żeby posłuchać ptaków przed zachodem słońca.",
        "Potem odwiedzimy szklarnię, w której nocą otwierają się kwiaty egzotycznych kaktusów.",
        "Na stołach będą też liście mięty, melisy i szałwii, które poznamy po zapachu.",
        "Po drodze zrobimy krótką przerwę na herbatę i odpoczynek w pawilonie.",
        "W razie deszczu cała pierwsza część spotkania odbędzie się pod dachem.",
        "Proszę zabrać wygodne buty i lekką kurtkę, bo wieczorem nad wodą bywa chłodno.",
        "W załączniku przesyłam opis dojścia z przystanku do bocznej bramy.",
        "Jeśli ktoś potrzebuje pomocy w drodze z przystanku, proszę napisać do mnie do czwartku.",
        "Proszę przyjść dziesięć minut wcześniej.",
        "Po zakończeniu spaceru wrócimy razem na przystanek przy parku.",
        "Będę wdzięczna za potwierdzenie obecności do piątku w południe.",
        "Pozdrawiam serdecznie i do zobaczenia w sobotę."
    )
}

enum class Pace(val speed: Float, val label: String) {
    SLOW(0.8f, "Wolniej"), NORMAL(1f, "Zwykłe tempo"), FAST(1.2f, "Szybciej")
}

// next advances only after successful playback. lastStarted can differ from next
// while synthesizing the next sentence or after a one-sentence replay.
data class Bookmark(
    val size: Int,
    val next: Int = 0,
    val lastStarted: Int? = null,
    val pace: Pace = Pace.NORMAL
) {
    val finished get() = next == size
    val current get() = next.coerceAtMost(size - 1)
}

sealed interface Reply

data class Answer(
    val display: String,
    val speech: List<String> = listOf(display),
    val guidance: Boolean = false
) : Reply

data class Read(val from: Int, val once: Boolean = false, val cue: String? = null) : Reply

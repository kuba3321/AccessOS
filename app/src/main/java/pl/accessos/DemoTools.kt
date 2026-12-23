package pl.accessos

// A closed, read-only fixture. Neither text nor a value supplied by an interpreter
// can select a document, quote an arbitrary passage, or change a setting.
class DemoTools(
    private val source: () -> SourceStamp = { SourceStamp() },
    private val readRoom: (Room) -> Reading? = { rooms[it] }
) {
    data class Reading(
        val room: Room,
        val measuredTenths: Int?,
        val targetTenths: Int?,
        val source: SourceStamp = SourceStamp()
    )

    fun stamp(): SourceStamp = source()

    fun permits(source: SourceStamp): Boolean = source == fixture && stamp() == source

    fun lookup(query: Inquiry, state: TaskState, sentences: List<String>): Finding? {
        if (!permits(state.source)) return null
        val explain = query.topic == Topic.SOURCE
        val subject = if (explain) {
            if (query.room != null) return null
            state.topic ?: return null
        } else query

        val answer = when (subject.topic) {
            Topic.SOURCE -> null
            Topic.TEMPERATURE, Topic.SETPOINT -> temperature(subject, explain)
            else -> {
                val mark = state.bookmark ?: return null
                if (subject.room != null || sentences !== ExampleMail.sentences || sentences != original ||
                    mark.size != original.size || mark.next !in 0..mark.size ||
                    (mark.lastStarted != null && mark.lastStarted !in original.indices)) return null
                mail(subject.topic, explain)
            }
        } ?: return null
        if (!permits(state.source)) return null
        return Finding(answer, subject, state.source)
    }

    private fun mail(topic: Topic, explain: Boolean): Answer? {
        // One-based sentence numbers in the spoken evidence refer to the open fixture.
        fun fact(title: String, speech: String, evidence: String) =
            if (explain) Answer("Źródło odpowiedzi", listOf(evidence)) else Answer(title, listOf(speech))
        return when (topic) {
            Topic.START -> fact("Start o 18:30",
                "Spacer zaczyna się w sobotę o osiemnastej trzydzieści.",
                "W piątym zdaniu start jest o osiemnastej trzydzieści. Siedemnasta z czwartego zdania jest już nieaktualna.")
            Topic.ARRIVAL -> fact("Przyjdź o 18:20",
                "Przyjdź w sobotę o osiemnastej dwadzieścia, dziesięć minut przed spacerem.",
                "W piątym zdaniu start jest o osiemnastej trzydzieści. W szóstym autorka prosi o przyjście dziesięć minut wcześniej.")
            Topic.MEETING_POINT -> fact("Boczna brama", original[2],
                "W trzecim zdaniu autorka wskazuje boczną bramę od strony parku, przy drewnianym mostku.")
            Topic.CONFIRMATION -> fact("Piątek w południe",
                "Potwierdź obecność do piątku w południe.",
                "W dziewiętnastym zdaniu autorka prosi o potwierdzenie obecności do piątku w południe.")
            Topic.ATTACHMENT -> fact("Plik niedostępny",
                "Autorka wspomina o opisie dojścia z przystanku. Nie mam dostępu do pliku.",
                "Załącznik jest wspomniany w piętnastym zdaniu. Dostępny jest tylko tekst listu.")
            Topic.HELP_BY -> fact("Do czwartku",
                "O pomoc w drodze z przystanku poproś autorkę do czwartku.",
                "W szesnastym zdaniu autorka prosi o wiadomość do czwartku, jeśli potrzebujesz pomocy w drodze.")
            else -> null
        }
    }

    private fun temperature(subject: Inquiry, explain: Boolean): Answer? {
        val room = subject.room ?: return null
        val reading = try {
            readRoom(room)
        } catch (_: Exception) {
            // A failed observation is not a measurement. Keep adapter details out of speech.
            null
        } ?: return null
        if (reading.room != room || reading.source != fixture) return null
        val expected = rooms.getValue(room)
        val living = room == Room.LIVING
        val where = if (living) "w salonie" else "w gabinecie"
        // The two approved demo cards are fixed. A missing measurement must never
        // be replaced with a target or with a value from a different card.
        if (subject.topic == Topic.TEMPERATURE) {
            if (reading.measuredTenths != expected.measuredTenths) return null
            if (explain) return Answer("Źródło odpowiedzi",
                listOf("To przykładowy pomiar z czujnika $where. Nastawa jest podana osobno."))
            return if (living) Answer("Salon • 21,5 °C",
                listOf("W przykładzie w salonie jest dwadzieścia jeden i pół stopnia."))
            else Answer("Gabinet • 19,5 °C",
                listOf("W przykładzie w gabinecie jest dziewiętnaście i pół stopnia."))
        }
        if (reading.targetTenths != expected.targetTenths) return null
        if (explain) return Answer("Źródło odpowiedzi",
            listOf("To temperatura zadana $where na przykładowym termostacie."))
        val degrees = if (living) "dwadzieścia trzy" else "dwadzieścia dwa"
        return Answer(if (living) "Nastawa • 23 °C" else "Nastawa • 22 °C",
            listOf("W przykładzie $where ustawiono $degrees stopnie."))
    }

    private companion object {
        val fixture = SourceStamp()
        val original = ExampleMail.sentences.toList()
        val rooms = mapOf(
            Room.LIVING to Reading(Room.LIVING, measuredTenths = 215, targetTenths = 230),
            Room.OFFICE to Reading(Room.OFFICE, measuredTenths = 195, targetTenths = 220)
        )
    }
}

package pl.accessos

import java.text.Normalizer
import java.util.Locale

/**
 * Bounded, synchronous grammar for the local pilot. It sees only a final user
 * turn. Resolving a fact or changing playback is always the caller's job.
 */
object LocalPlanner : ModelGateway {
    override fun cancel() = Unit

    override fun propose(turn: Turn, result: (Decision) -> Unit) {
        result(plan(turn.text, turn.context))
    }

    private val marks = Regex("\\p{M}+")
    private fun fold(text: String) = Normalizer.normalize(text.replace('ł', 'l'), Normalizer.Form.NFD)
        .replace(marks, "")

    private fun grammar(pattern: String) = Regex(fold(pattern))
    private val separators = Regex("""[\s,.!?…]+""")
    private val email = Regex("""\be-mail(a)?\b""")
    private val utterance = Regex("[a-z]+(?: [a-z]+){0,49}")
    private val opening = grammar(
        "^(?:wiesz co |słuchaj |(?:no |a )?(?:dobra |dobrze |to )?)" +
            "(?:proszę cię |proszę )?(?:czy )?(?:(?:możesz|mógłbyś|mogłabyś|spróbuj) (?:mi )?)?"
    )
    private val interruption = grammar("(?:nie )?(?:poczekaj|zaczekaj|czekaj|chwileczkę|chwila|chwilę)(?: (.+))?")
    private val repair = grammar("^(?:to nie tak|pomyłka|pomyliłem się|pomyliłam się|przepraszam) ")
    private val correction = grammar(
        "(.+?) (?:(?:nie |a )?(?:jednak|właściwie|raczej)|poprawka|to znaczy)(?: tylko)? (.+)"
    )
    private val abandoned = grammar("przejdź do|z początku|wróć do|czytaj od|na którą|o której")

    private fun plan(raw: String, state: TaskState): Decision {
        if (raw.length > 1024) return Command.UNKNOWN
        val words = fold(raw.lowercase(Locale.ROOT)).replace(email, "mail").replace(separators, " ").trim()
        // Reject unparsed numbers, quotes, addresses and surrounding text.
        if (!utterance.matches(words)) return Command.UNKNOWN
        val text = request(words)
        // Punctuation lost by ASR can invert "nie, od początku" and "nie od początku".
        if (state.bookmark != null && text.startsWith("nie od poczatku"))
            return Command.CLARIFY_POSITION
        val pause = interruption.matchEntire(text)
        val clause = if (pause == null) text else request(pause.groupValues[1].replaceFirst(repair, ""))
        val change = correction.matchEntire(clause)
        val first = change?.groupValues?.get(1) ?: clause
        val initial = interpretClause(first, state)
        // Replacing an unrecognized first command could hide a mixed instruction.
        val decision = when {
            change == null -> initial
            initial == Command.UNKNOWN && !abandoned.matches(first) -> Command.UNKNOWN
            else -> interpretClause(request(change.groupValues[2]), state)
        }
        if (pause == null && initial != Command.PAUSE) return decision
        // A pause survives a correction. Only a question or a single sentence
        // can follow it, never a new reading, a resume or a close.
        return when (decision) {
            is Inquiry, Command.CLOCK, Command.HELP, Command.REPLAY -> decision
            Command.UNKNOWN, Command.PAUSE -> Command.PAUSE
            else -> Command.CLARIFY
        }
    }

    private fun request(text: String) = text.removeSuffix(" prosze").replaceFirst(opening, "")

    private const val READ = "(?:czytaj|czytać|przeczytaj|przeczytać|odczytaj|odczytać|puść)"
    private const val MESSAGE = "(?:(?:ten|tego|tej|tę|tą|przykładowy|przykładową|przykładowego|długi|długiego) )?" +
        "(?:list|listu|wiadomość|wiadomości|(?:e )?maila?|mejla?|tekst|przykład)"
    private const val TELL = "(?:(?:podaj|podać|powiedz|powiedzieć|powiesz|przypomnij|przypomnieć|sprawdź|sprawdzić|zerknij)(?: mi)? )?"
    private const val AGAIN = "(?:powtórz|powtórzę|powtórzyć|jeszcze raz|ponownie)"
    private const val MISSED = "(?:nie (?:dosłyszałem|słyszałem|usłyszałem)(?: odpowiedzi)?)"
    private const val PACE = "(?:(?:to $READ|$READ|mów|mówić|powiedz|zrób to)(?: mi)?(?: to)? )?" +
        "(?:(?:trochę|troszkę|nieco|odrobinę) )?"
    private const val WHEN = "(?:o której(?: godzinie)?|na którą|kiedy)(?: (?:więc|w końcu|teraz))?"
    private const val EVENT = "(?:spotkanie|spacer|wycieczka|zwiedzanie|zbiórka)"
    private const val EVENT_OF = "(?:spotkania|spaceru|wycieczki|zwiedzania|zbiórki)"
    private const val ARRIVE = "(?:być|przyjść|dotrzeć|się pojawić)"
    private const val MEET = "(?:się spotykamy|spotykamy się|mam (?:przyjść|być)|jest zbiórka|czeka przewodnik)"

    // Each pattern consumes the entire remaining request. Suffixes are part of
    // the same operation (e.g. replay once), never a second executable command.
    private val controls = listOf(
        Command.CLOCK to grammar(TELL + "(?:która(?: to)?(?: już)?(?: teraz)? " +
            "(?:godzina|będzie godzina|jest(?: teraz)?(?: godzina)?|mamy godzinę)|jaka (?:jest )?(?:teraz )?godzina|" +
            "(?:aktualną )?godzin[ęa]|ile(?: już)? (?:jest|mamy) na zegar(?:ku|ze))"),
        Command.RESTART to grammar("(?:(?:$READ|zacznij|wróć)(?: mi)?(?: to| wszystko| $MESSAGE)? )?" +
            "(?:od|na) (?:samego |sam )?pocz(?:ątku|ątek)(?: $MESSAGE)?"),
        Command.PREVIOUS to grammar("(?:poprzednie zdanie|(?:cofnij|cof nij|wróć|puść|przejdź)(?: się)? " +
            "(?:tylko )?(?:od|o|do) (?:jedno |poprzedniego )?zdani[ae](?: wcześniej| wstecz| do tyłu)?)" +
            "(?: (?:potem|i) (?:czytaj|leć|kontynuuj)(?: dalej)?)?"),
        Command.REPLAY to grammar("(?:(?:$AGAIN|$READ)(?: mi)?(?: jeszcze raz)? (?:tylko )?" +
            "(?:to )?(?:ostatnie |poprzednie )?|(?:tylko )?(?:to |ostatnie ))" +
            "zdanie(?: jeszcze raz| i zrób pauzę| bo $MISSED)?"),
        Command.REPEAT to grammar("(?:(?:$MISSED|jak to było) )?(?:(?:powiedz|powiesz)(?: mi)? (?:to )?)?" +
            "$AGAIN(?: mi)?(?: to| (?:ostatnią )?odpowiedź)?"),
        Command.RESUME to grammar("(?:$READ )?(?:dalej|od tego miejsca)(?: $MESSAGE)?" +
            "(?: od miejsca gdzie (?:przerwałem|przerwaliśmy|skończyliśmy))?|" +
            "(?:wznów|kontynuuj)(?: czytanie| lekturę| $MESSAGE)?|" +
            "(?:wróć|wracamy) (?:do (?:czytania|lektury|listu|maila|tego co czytałeś)|tam gdzie " +
            "(?:skończyliśmy|przerwaliśmy))"),
        Command.OPEN to grammar("$READ(?: mi)?(?: $MESSAGE)?"),
        Command.SLOW to grammar("zwolnij(?: tempo)?|$PACE(?:wolniej|za szybko(?: mi)?(?: to)? (?:czytasz|mówisz|idzie))"),
        Command.FAST to grammar("przy(?:ś|s)piesz(?:a)?(?: tempo)?|$PACE(?:szybciej|żwawiej)"),
        Command.NORMAL to grammar("(?:normalne|normalny|zwykłe) tempo|$PACE(?:znowu )?(?:normalnie|jak zwykle|tak jak zwykle)" +
            "|wróć do (?:zwykłego|normalnego) tempa"),
        Command.CLOSE to grammar("(?:już wystarczy )?(?:zakończ|zakończę|zamknij|zamykamy)(?: już)?" +
            "(?: czytanie| lekturę| $MESSAGE)?(?: i zapomnij(?: gdzie byliśmy)?)?"),
        Command.HELP to grammar("pomoc|pomóż(?: mi)?|co (?:ja )?mogę (?:teraz )?powiedzieć|jak to działa"),
        Command.PAUSE to grammar("stop|pauza|wstrzymaj(?: czytanie)?|zatrzymaj(?: się| czytanie)?"),
        Command.CLARIFY to grammar("która|jaka jest|znów|to samo|zrób to samo|jak wcześniej")
    )

    private val questions = listOf(
        Topic.SOURCE to grammar("skąd (?:to )?(?:wiesz|wiadomo|masz|wzięłaś)|" +
            "(?:jakie jest |podaj )?źródło(?: odpowiedzi)?|gdzie (?:to )?jest napisane"),
        Topic.START to grammar("$WHEN (?:zaczynamy|(?:zaczyna się|rozpoczyna się|jest|będzie) (?:$EVENT|start)" +
            "|$EVENT się zaczyna|się zaczyna $EVENT)(?: po zmianie)?|" +
            "(?:jaki jest |na kiedy |na którą )?(?:nowy |aktualny )?termin(?: $EVENT_OF)?" +
            "|na którą (?:przełożyli|przeniesiono) $EVENT"),
        Topic.ARRIVAL to grammar("$WHEN (?:(?:tam )?(?:mam|powinienem|trzeba|muszę) )?" +
            "(?:tam )?$ARRIVE(?: tam| na spotkanie| na spacer| na miejscu)?|" +
            "(?:mam|powinienem|muszę) $ARRIVE (?:tam |na miejscu )?" +
            "(?:(?:ile|pięć|dziesięć|piętnaście|dwadzieścia) minut |kwadrans )?" +
            "(?:wcześniej|przed (?:startem|rozpoczęciem)(?: $EVENT_OF)?)"),
        Topic.MEETING_POINT to grammar("gdzie (?:jest (?:$EVENT|miejsce $EVENT_OF)|$MEET)|" +
            "(?:przy (?:której|jakiej) bramie|w którym miejscu) $MEET|(?:jakie jest )?miejsce $EVENT_OF"),
        Topic.CONFIRMATION to grammar("(?:do kiedy|kiedy|do której) " +
            "(?:(?:mam|trzeba|muszę|należy) )?potwierdzić(?: obecność| przyjście| udział)?|" +
            "(?:(?:jaki jest )?termin potwierdzenia|ile (?:mam|mamy|zostało) (?:jeszcze )?czasu na potwierdzenie)" +
            "(?: obecności| przyjścia| udziału)?"),
        Topic.ATTACHMENT to grammar("(?:co (?:jest |było )?w załączniku|(?:jest |czy jest )?załącznik|co z załącznikiem)"),
        Topic.HELP_BY to grammar("(?:do kiedy|kiedy) (?:(?:mam|trzeba|muszę) )?" +
            "(?:poprosić o pomoc|zgłosić (?:potrzebę )?pomocy|napisać (?:w sprawie pomocy|o pomoc))" +
            "(?: w drodze| z przystanku)?")
    )

    private val tell = grammar("^$TELL")
    private val currentTime = grammar("o której|na którą|kiedy")
    // Remove at most one complete location phrase. The rest must match a
    // complete measurement or setpoint request. A second location rejects it.
    private val location = grammar("(?:^| )(?:(salon|w salonie)|(gabinet|w gabinecie)|tam)(?= |$)")
    private const val WHICH = "(?:jaka (?:jest |mamy )?)?"
    private const val TEMP = "temperatur[ęa]"
    private const val MEASURED = "(?:aktualna|obecna|zmierzona|rzeczywista)"
    private const val TARGET = "(?:zadana|ustawiona|docelowa)"
    private val measurement = grammar("$WHICH(?:$MEASURED $TEMP|$TEMP(?: $MEASURED)?)" +
        "|ile (?:jest |mamy )?stopni|jak (?:jest )?ciepło|(?:aktualny )?pomiar(?: temperatury)?")
    private val target = grammar("$WHICH(?:nastaw[ęa]|$TARGET $TEMP|$TEMP $TARGET)" +
        "|na ile (?:ustawiono|jest ustawione) ogrzewanie")

    private fun interpretClause(text: String, state: TaskState): Decision {
        controls.firstOrNull { it.second.matches(text) }?.let { return it.first }
        val question = text.replaceFirst(tell, "")
        questions.firstOrNull { it.second.matches(question) }?.let { return Inquiry(it.first) }
        val prior = state.topic
        if (currentTime.matches(question)) return when (prior?.topic) {
            Topic.MEETING_POINT, Topic.START -> Inquiry(Topic.START)
            Topic.ARRIVAL, Topic.CONFIRMATION, Topic.HELP_BY -> prior
            else -> Command.CLARIFY
        }
        val place = location.find(question)
        val room = when {
            place?.groups?.get(1) != null -> Room.LIVING
            place?.groups?.get(2) != null -> Room.OFFICE
            else -> null
        }
        val kind = if (place == null) question else question.removeRange(place.range).trim()
        val priorRoom = prior?.takeIf { it.topic == Topic.TEMPERATURE || it.topic == Topic.SETPOINT }
        return when {
            measurement.matches(kind) -> Inquiry(Topic.TEMPERATURE, room ?: priorRoom?.room)
            target.matches(kind) -> Inquiry(Topic.SETPOINT, room ?: priorRoom?.room)
            kind.isEmpty() && room != null -> priorRoom?.copy(room = room) ?: Command.CLARIFY
            else -> Command.UNKNOWN
        }
    }
}

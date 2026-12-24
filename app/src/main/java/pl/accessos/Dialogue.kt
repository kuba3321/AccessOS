package pl.accessos

import java.time.LocalTime

data class Exchange(val q: String, val a: String)

data class AiStats(
    val inputTokens: Long,
    val outputTokens: Long,
    val microUsd: Long,
    val ttftMs: Long,
    val tools: List<String>
)

sealed interface AiResult {
    data class Success(val text: String, val stats: AiStats) : AiResult
    data class Failure(val reason: String) : AiResult
}

// The PC selects the model. Android only accepts these exact pairing modes.
enum class DialogueSource(val wire: String, val label: String, private val recipient: String?) {
    LOCAL("local", "AI na PC", null),
    OPENAI("openai", "OpenAI", "Open AI"),
    GEMINI("gemini", "Google Gemini", "Google Gemini"),
    PRACTICE("voice-test", "Próba offline", null),
    LIVE("voice", "Qwen + GPT", "Qwen i OpenAI"),
    QWEN_PRACTICE("voice-qwen-test", "Próba Qwen", null),
    QWEN("voice-qwen", "Qwen", "Qwen w Singapurze"),
    DEVICE_TEST("device-qwen-test", "Test AVD", null),
    DEVICE("device-qwen", "Qwen", "Qwen w Singapurze");

    val isCloud get() = recipient != null
    val deviceMode get() = this == DEVICE || this == DEVICE_TEST
    val realtime get() = when (this) {
        LIVE, PRACTICE, QWEN, QWEN_PRACTICE, DEVICE, DEVICE_TEST -> true
        else -> false
    }
    internal val recipientHint get() = when {
        recipient != null -> "$recipient • tylko odczyt"
        this == QWEN_PRACTICE || this == DEVICE_TEST -> "Symulacja na komputerze • bez chmury"
        else -> "Odpowiedzi symulowane"
    }
    val notice get() = when (this) {
        DEVICE -> "Po naciśnięciu Mów mikrofon działa do stopu lub końca rozmowy. " +
            "Qwen w Singapurze dostanie dźwięk, styl rozmowy i wybrane odczyty z emulatora. " +
            "Obejmują zasilanie, pamięć, zegar, system, sieć, dźwięk, Bluetooth, uprawnienia AccessOS i widoczność pięciu aplikacji. " +
            "Może też dostać treść panelu i fikcyjnej poczty. Używaj tylko danych testowych."
        DEVICE_TEST -> "Próba odczytów telefonu. Komputer otrzyma dźwięk z emulatora i odczyty Androida. " +
            "Odpowiedzi są symulowane. Nic nie trafi do chmury."
        PRACTICE -> "Próba rozmowy. Mikrofon emulatora trafi do komputera. Odpowiedzi są symulowane."
        QWEN_PRACTICE -> "Próba Qwena bez chmury. Dźwięk z mikrofonu emulatora trafi do komputera. " +
            "Odpowiedzi są symulowane."
        LIVE, QWEN -> "Po naciśnięciu Mów mikrofon działa do stopu lub końca rozmowy. " +
            "Qwen w Singapurze otrzyma dźwięk, styl rozmowy i odczyty urządzenia. " +
            (if (this == LIVE) "Open AI może otrzymać tekst zadania do analizy. " else "") +
            "Używaj tylko danych testowych."
        LOCAL -> "Rozmowa z modelem na komputerze."
        else -> "Test chmurowy. $recipient otrzyma przez komputer tekst pytania, " +
            "do czterech wcześniejszych par pytań i odpowiedzi oraz potrzebne odczyty telefonu."
    }

    // Polish phonetics for Justyna, limited to the built-in notice.
    val spokenNotice get() = when (this) {
        GEMINI -> notice.replace(label, "Gugl Dżemini")
        LIVE, QWEN, QWEN_PRACTICE, DEVICE -> notice.replace("Qwen", "Kłen").replace("Bluetooth", "blutut")
        else -> notice
    }
}

// Only an ephemeral bridge token can be paired. Provider credentials stay on the PC.
internal class Pairing private constructor(val source: DialogueSource, val token: String) {
    companion object {
        private val tokenFormat = Regex("[a-f0-9]{64}")

        fun parse(lines: List<String>): Pairing? {
            if (lines.size != 2 || !tokenFormat.matches(lines[1])) return null
            val source = DialogueSource.entries.singleOrNull { it.wire == lines[0] } ?: return null
            return Pairing(source, lines[1])
        }
    }
}

// A model answer cannot become a Decision. A future write needs its own authorization path.
interface Dialogue {
    val source: DialogueSource
    fun ask(text: String, history: List<Exchange>, progress: (String) -> Unit, finish: (AiResult) -> Unit)
    fun cancel()
}

internal val toolLabels = mapOf(
    "battery" to "bateria", "storage" to "miejsce na pliki", "device" to "urządzenie", "clock" to "zegar"
)

internal fun validLine(text: String, limit: Int): Boolean =
    text.length in 1..limit && text.isNotBlank() &&
        text.none { it.isISOControl() && it !in "\n\t\r" || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' } &&
        text.toByteArray().toString(Charsets.UTF_8) == text

// The display keeps the original units. Polish speech should not spell out "gie be".
internal fun spokenUnits(text: String): String {
    val size = Regex("""(?<![\d.,])(\d+)([.,]\d+)?\s*GB\b""", RegexOption.IGNORE_CASE)
    val time = Regex("""(?<![\d:])([01]?\d|2[0-3]):([0-5]\d)(?![\d:])""")
    val sizes = size.replace(text) { match ->
        val (integer, fraction) = match.destructured
        val value = integer.toIntOrNull() ?: return@replace match.value
        val unit = when {
            fraction.isNotEmpty() -> "gigabajta"
            value == 1 -> "gigabajt"
            value % 10 in 2..4 && value % 100 !in 12..14 -> "gigabajty"
            else -> "gigabajtów"
        }
        integer + fraction.replace('.', ',') + " " + unit
    }
    return time.replace(sizes) { match ->
        val (hour, minute) = match.destructured
        Conversation.spokenTime(LocalTime.of(hour.toInt(), minute.toInt()))
            .removePrefix("Jest ").removeSuffix(".")
    }
}

// Keep expensive native synthesis interruptible between short, complete phrases.
internal fun speechParts(text: String): List<String> {
    val parts = mutableListOf<String>()
    var rest = text.replace(Regex("\\s+"), " ").trim()
    while (rest.isNotEmpty()) {
        val window = rest.take(180)
        val sentence = Regex("[.!?](?=\\s|$)").find(window)?.range?.last
        var end = when {
            sentence != null -> sentence + 1
            rest.length <= 180 -> rest.length
            window.lastIndexOf(' ') > 0 -> window.lastIndexOf(' ')
            else -> 180
        }
        if (rest[end - 1].isHighSurrogate()) end--
        parts += rest.take(end)
        rest = rest.drop(end).trimStart()
    }
    return parts
}

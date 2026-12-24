package pl.accessos

import java.util.Collections

// Match a complete request. Preserve quotes, questions and corrections as such.
private val separators = Regex("[ ,]+")
private val interruptionRequest = Regex(
    """(?:mila )?(?:proszę )?(stop|anuluj(?: to)?|zatrzymaj(?: się)?|przerwij(?: rozmowę)?|""" +
        """przestań(?: mówić)?|zakończ(?: rozmowę)?|(?:dobra )?wystarczy|nie czytaj(?: już)?(?: tego)?|""" +
        """(?:po|za)?czekaj(?: chwilę)?(?: bo nie zrozumiał(?:em|am))?)(?: proszę)?[.!]?"""
)

private fun interruptionVerb(text: String): String? {
    if (text.length !in 1..500) return null
    val phrase = text.trim().lowercase().replace(separators, " ")
    val request = interruptionRequest.matchEntire(phrase)?.groupValues?.get(1) ?: return null
    return request.removePrefix("dobra ").removePrefix("nie ").substringBefore(' ')
}

internal enum class MilaInterruption { STOP, PAUSE }

internal fun milaInterruption(text: String): MilaInterruption? =
    when (interruptionVerb(text)) {
        null -> null
        "czekaj", "zaczekaj", "poczekaj" -> MilaInterruption.PAUSE
        else -> MilaInterruption.STOP
    }

internal fun milaStop(text: String) = milaInterruption(text) == MilaInterruption.STOP

// One utterance. Durations use 40 ms of captured audio, independent of CPU speed.
internal class MilaDialog(
    private val onPartial: (String) -> Unit,
    private val onSpeech: () -> Unit
) {
    private var noise = 45.0
    private var voiced = 0
    private var quiet = 0
    private var committed = ""
    private var pending = ""
    private var shown = ""
    private var interrupted = false
    private var lastClip: String? = null
    private var tail = 0
    private val references = mutableSetOf<String>()
    private val spoken = mutableSetOf<String>()
    private val phrases = mutableSetOf<Pair<String, String>>()
    private var numeric = false
    private var canInterrupt = true

    // Null means keep listening, "" means audible but unclear. A provisional
    // hypothesis may cancel playback but can never become the user's request.
    fun frame(rms: Double, playing: String?, isolated: Boolean, words: String?,
        endpoint: Boolean, flush: () -> String): String? {
        if (playing != null) {
            lastClip = playing
            tail = 6
        } else if (tail > 0) tail-- else lastClip = null

        val loud = rms > maxOf(150.0, noise * 2.8)
        if (loud) {
            if (voiced < 3 && quiet >= 3) voiced = 0
            voiced++
            quiet = 0
            // Associate the guard with the recorded speech, not the moment
            // a delayed recognizer result happens to arrive.
            lastClip?.let { clip ->
                if (references.add(clip)) {
                    val tokens = tokens(clip)
                    spoken += tokens
                    phrases += tokens.zipWithNext()
                    numeric = numeric || clip.any { it.isDigit() }
                }
                // A reply may be queued between speech confirmation and its
                // delivery to the UI. Keep an already confirmed utterance,
                // while still checking it against any overlapping clip.
                canInterrupt = canInterrupt && (isolated || interrupted)
            }
        } else {
            noise += (rms.coerceAtMost(240.0) - noise) * 0.06
            if (voiced > 0) quiet++
        }

        if (voiced >= 3 && words != null) {
            val text = join(words)
            if (endpoint) {
                committed = text
                // In steady ambient noise the decoder can hear a pause before
                // the level detector. Still allow 200 ms to resume speaking.
                if (words.isNotEmpty() && rms <= 480.0) {
                    noise = maxOf(noise, rms.coerceAtMost(240.0))
                    quiet = maxOf(quiet, 13)
                }
            }
            if (text.isNotEmpty() && allowed(text)) {
                if (references.isEmpty() || endpoint || pending == text) notifySpeech(text)
                pending = text
            } else {
                pending = ""
                if (endpoint && !interrupted && references.isNotEmpty() && echoSegment(text)) discard()
            }
        }
        // A Vosk segment can end before a short hesitation or a correction.
        // Retain its exact text until a full pause. Never concatenate partials.
        if (quiet < 18) return null
        val text = if (endpoint) committed else join(flush())
        val result = when {
            voiced < 3 -> null
            text.isNotEmpty() && allowed(text) -> {
                notifySpeech(text, final = true)
                text
            }
            interrupted || (references.isEmpty() && voiced >= 6) -> ""
            else -> null
        }
        if (result == null) discard()
        return result
    }

    private fun discard() {
        voiced = 0
        quiet = 0
        committed = ""
        pending = ""
        references.clear()
        spoken.clear()
        phrases.clear()
        numeric = false
        canInterrupt = true
    }

    private fun join(words: String) = if (committed.isEmpty()) words else "$committed $words".trimEnd()

    private fun notifySpeech(text: String, final: Boolean = false) {
        if (!interrupted) {
            interrupted = true
            onSpeech()
        }
        if (!final && text != shown) {
            shown = text
            onPartial(text)
        }
    }

    private fun allowed(text: String): Boolean {
        if (references.isEmpty()) return true
        // Adding "Mila" or "proszę" does not make an echoed verb safe.
        interruptionVerb(text)?.let { return it !in spoken }
        val heard = tokens(text)
        if (!canInterrupt || spoken.isEmpty() || heard.zipWithNext().any { it in phrases }) return false
        // AEC being enabled is not proof of effective echo cancellation.
        // Require independent lexical evidence as well as sustained energy.
        val unique = heard.toSet()
        val distinct = unique.count { it !in spoken && !(numeric && NUMBER.containsMatchIn(it)) }
        return distinct >= 2 && distinct * 2 > unique.size
    }

    private fun tokens(text: String) = WORD.findAll(text.lowercase().replace("%", " procent "))
        .map { it.value }.toList()

    // Vosk can close just a fragment of a clip before the user says STOP.
    // A shared word or a mixture of words from different clips is not enough.
    private fun echoSegment(text: String): Boolean {
        val heard = tokens(text)
        if (heard.isEmpty() || CONTEXT.containsMatchIn(text.lowercase())) return false
        return references.any {
            val clip = tokens(it)
            heard == clip || (heard.size >= 2 && Collections.indexOfSubList(clip, heard) >= 0)
        }
    }

    private companion object {
        val WORD = Regex("""[\p{L}\d]+""")
        // Keep negation and quotation markers attached to the following words.
        val CONTEXT = Regex("""["„”«»]|\b(?:nie|bez|(?:cyt|słow|powiedz|oznacz|znacz)\p{L}*)\b""")
        // Numeric answers can be written as digits but heard as words.
        val NUMBER = Regex("""^(\d|zero|jed|pierw|dw|dru|trz|czte|czwa|pię|sz[óe]|sied|o[sś]|dziew|dzies|sto|tysi)""")
    }
}

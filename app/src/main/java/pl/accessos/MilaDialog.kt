package pl.accessos

import java.util.Collections

// Match a complete request. Preserve quotes, questions and corrections as such.
private val separators = Regex("[ ,]+")
private val interruptionRequest = Regex(
    """(?:mila )?(?:proszę )?(stop|pauza|anuluj(?: to)?|zatrzymaj(?: się)?|przerwij(?: rozmowę)?|""" +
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
        "pauza", "czekaj", "zaczekaj", "poczekaj" -> MilaInterruption.PAUSE
        else -> MilaInterruption.STOP
    }

internal fun milaStop(text: String) = milaInterruption(text) == MilaInterruption.STOP

// One utterance. Durations use 40 ms of captured audio, independent of CPU speed.
internal class MilaDialog(
    private val onPartial: (String) -> Unit,
    private val onSpeech: () -> Unit,
    private val overlap: Voice63.Evidence? = null,
    private val longTurn: Boolean = false
) {
    private var noise = 45.0
    private var voiced = 0
    private var quiet = 0
    private var committed = ""
    private var pending = ""
    private var shown = ""
    private var interrupted = false
    private var cutDuringClip = false
    private var lastClip: String? = null
    private var tail = 0
    private val references = mutableSetOf<String>()
    private val spoken = mutableSetOf<String>()
    private val phrases = mutableSetOf<Pair<String, String>>()
    private var numeric = false
    private var canInterrupt = true
    private var independentFrames = 0
    private var cloudHypothesis = false
    private var localPending = ""
    private var turnFrames = 0

    // Null means keep listening, "" means audible but unclear. A provisional
    // hypothesis may cancel playback but can never become the user's request.
    fun cloudFinal(text: String): String? {
        if (text.isNotBlank() && allowed(text, allowUnisolated = independentFrames >= 10)) {
            notifySpeech(text, final=true)
            return text
        }
        return if (references.isEmpty() || interrupted) "" else null
    }

    var cloudMode = false
    fun frame(rms: Double, playing: String?, isolated: Boolean, words: String?,
        endpoint: Boolean, flush: () -> String): String? {
        overlap?.frame(playing, isolated)
        // A cut does not prove that the remaining words are free of speaker echo.
        // A reply already detected before playback retains the original treatment.
        if (cutDuringClip && !isolated) canInterrupt = false
        if (playing != null) {
            lastClip = playing
            // A late reflection can start after several quiet frames. Keep
            // guarding the clip for 400 ms, including the last frame.
            tail = 10
        } else if (tail > 0) tail-- else lastClip = null

        val loud = rms > maxOf(150.0, noise * 2.8)
        if (loud) {
            if (cloudMode && quiet > 0) {
                pending = ""
                localPending = ""
            }
            if (voiced < 3 && quiet >= 3) voiced = 0
            voiced++
            if (cloudMode) independentFrames = if (lastClip == null) independentFrames + 1 else 0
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

        if (longTurn && !cloudMode && (voiced >= 3 || turnFrames > 0) && ++turnFrames >= VOICE_TURN_FRAMES101) {
            val audible = references.isEmpty() || interrupted
            discard()
            return if (audible) "" else null
        }

        if (voiced >= 3 && words != null) {
            if (cloudMode) cloudHypothesis = true
            val text = join(words)
            if (longTurn && !transcriptFits101(text, true)) {
                if (endpoint && (references.isEmpty() || interrupted)) return ""
                // A revised partial may still fit. It cannot interrupt playback or become the final.
                if (!endpoint) return null
                discard()
                return null
            }
            overlap?.hypothesis(text)
            if (endpoint) {
                committed = text
                // In steady ambient noise the decoder can hear a pause before
                // the level detector. Still allow 200 ms to resume speaking.
                if (words.isNotEmpty() && loud && rms <= 480.0) {
                    noise = maxOf(noise, rms.coerceAtMost(240.0))
                    // This pause was counted as voice by the level detector.
                    // Retain the minimum confirmed speech, discount the pause.
                    voiced = maxOf(3, voiced - 13)
                    quiet = maxOf(quiet, 13)
                }
            }
            // With the task detector, strong independent words without AEC may
            // cut playback. The final below still requires isolation.
            if (text.isNotEmpty() && allowed(text, allowUnisolated = overlap != null)) {
                // A new whole word after a stable partial also confirms the
                // prefix. Never use a growing STOP as a confirmed command.
                val stable = pending == text || (pending.isNotEmpty() &&
                    milaInterruption(pending) == null && text.startsWith("$pending "))
                if (references.isEmpty() || endpoint || stable) notifySpeech(text)
                pending = text
            } else {
                pending = ""
                if (endpoint && !interrupted && references.isNotEmpty() && echoSegment(text)) discard()
            }
        }
        if (cloudMode) {
            // Scribe may send a whole control only once. Silence after that
            // hypothesis can cut playback, never authorize a command.
            if (!interrupted && playing != null && quiet >= 4 &&
                milaInterruption(pending) != null && allowed(pending)) notifySpeech(pending)
            return null
        }
        // A Vosk segment can end before a short hesitation or a correction.
        // Retain its exact text until a full pause. Never concatenate partials.
        // After roughly a second of speech allow a longer hesitation (1.04 s).
        // Short questions keep their 720 ms pause. STOP still interrupts
        // immediately on the first confirmed hypothesis.
        val ordinarySpeech = milaInterruption(shown) == null
        val standardPause = if (voiced >= 24 && interrupted && ordinarySpeech) 26 else 18
        val extendedPause = if (longTurn && ordinarySpeech) dictationPause101(voiced) else 0
        if (quiet < maxOf(standardPause, extendedPause)) return null
        val text = if (endpoint) committed else join(flush())
        val result = when {
            voiced < 3 -> null
            longTurn && !transcriptFits101(text, true) -> if (references.isEmpty() || interrupted) "" else null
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

    // Independent Vosk hypotheses may only silence the active reply.
    // Never expose local text to the consumer or promote it to a final.
    fun localHint(words: String) {
        if (!cloudMode || interrupted || cloudHypothesis || voiced < 3 || references.isEmpty()) return
        if (words == localPending && milaInterruption(words) != null && allowed(words)) {
            interrupted = true
            onSpeech()
        }
        localPending = words
    }

    private fun discard() {
        voiced = 0
        turnFrames = 0
        independentFrames = 0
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
            cutDuringClip = !cloudMode && references.isNotEmpty()
            interrupted = true
            onSpeech()
        }
        if (!final && text != shown) {
            shown = text
            onPartial(text)
        }
    }

    private fun allowed(text: String, allowUnisolated: Boolean = false): Boolean {
        if (references.isEmpty()) return true
        // Adding "Mila" or "proszę" does not make an echoed verb safe.
        interruptionVerb(text)?.let { return it !in spoken }
        val heard = tokens(text)
        if ((!canInterrupt && !allowUnisolated) || spoken.isEmpty() || heard.zipWithNext().any { it in phrases }) return false
        // AEC being enabled is not proof of effective echo cancellation.
        // Require independent lexical evidence as well as sustained energy.
        val unique = heard.toSet()
        val distinct = unique.count { it !in spoken && !(numeric && NUMBER.containsMatchIn(it)) }
        return distinct >= (if (canInterrupt) 2 else 3) && distinct * 2 > unique.size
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

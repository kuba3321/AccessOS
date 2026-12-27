package pl.accessos

/** Main thread. Only completion of a whole clip advances the private position. */
internal class DailyPlayback101(private val parts: List<String>) {
    private var next = 0

    fun move(delta:Int) { next = (next + delta).coerceIn(0,parts.size) }
    fun restart() { next = 0 }
    fun location()=parts.getOrNull(next)?.let {
        "Fragment "+(next+1)+" z "+parts.size+". Cytat. $it Koniec cytatu."
    } ?: "Koniec odczytu."

    fun play(voice: Voice, current: () -> Boolean, status: (String) -> Unit) {
        if (!current()) return
        if (next >= parts.size) return status("Koniec odczytu")
        status("Odczytuję lokalnie")
        var handled = false
        fun finish(ok:Boolean) {
            if (handled || !current()) return
            handled = true
            if (ok) {
                next++
                play(voice,current,status)
            } else {
                val notice = "Przerwałam odsłuch. Wybierz Wznów albo Pomiń fragment."
                status(notice)
                // One short local notice. If the engine is unavailable the live region remains.
                if (current()) runCatching { voice.say(notice,1f,{}){} }
            }
        }
        try { voice.say(parts[next],1f,{},::finish) }
        catch (_:RuntimeException) { finish(false) }
    }
}

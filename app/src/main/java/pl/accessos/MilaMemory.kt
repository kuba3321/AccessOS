package pl.accessos

/** A local playback candidate. Keep the text out of provider history, logs and preferences. */
internal class MilaReading internal constructor(
    val speech: List<String>,
    val remember: Boolean,
    internal val revision: Any,
    internal val measurements: Map<String, String>
)

internal class MilaMemory {
    private val first = mutableMapOf<String, String>()
    private val last = mutableMapOf<String, String>()
    private var revision = Any()

    // Snapshot before reading. A slow system service must never hold the lock needed by STOP.
    fun prepare(steps: String, read: (String) -> String): MilaReading {
        require(valid(steps))
        val plan = steps.split(',')
        val (token, history) = synchronized(this) {
            revision to plan.map {
                val field = it.substringAfter('.')
                when (it.substringBefore('.')) {
                    "first" -> first[field]
                    "last" -> last[field]
                    else -> null
                }
            }
        }
        val measurements = mutableMapOf<String, String>()
        val compare = plan.any { !it.startsWith("now.") }
        var complete = true
        val speech = plan.mapIndexed { index, step ->
            val field = step.substringAfter('.')
            val prior = history[index]
            when {
                step.startsWith("now.") -> {
                    val result = read(field)
                    check(result.isNotBlank())
                    measurements[field] = result
                    if (compare) "Teraz. $result" else result
                }
                prior == null -> {
                    complete = false
                    "Brak wcześniejszego odczytu ${labels.getValue(field)} w tej rozmowie."
                }
                step.startsWith("first.") -> "Pierwszy odczyt. $prior"
                else -> "Ostatni odczyt. $prior"
            }
        }
        return MilaReading(speech, complete, token, measurements)
    }

    /** Called only by the owner of the current turn after the whole queue has played. */
    @Synchronized fun current(reading: MilaReading) = reading.revision === revision

    @Synchronized fun commit(reading: MilaReading) {
        if (reading.revision !== revision) return
        revision = Any()
        for ((key, result) in reading.measurements) {
            first.putIfAbsent(key, result)
            last[key] = result
        }
    }

    @Synchronized fun clear() {
        revision = Any()
        first.clear()
        last.clear()
    }

    companion object {
        private val labels = mapOf(
            "battery" to "poziomu baterii", "charging" to "stanu ładowania",
            "model" to "modelu telefonu", "android" to "wersji Androida",
            "time" to "godziny", "date" to "daty", "storage" to "wolnego miejsca",
            "internet" to "dostępu do internetu", "ring" to "ustawień dzwonka",
            "supply" to "zasilania", "media" to "głośności multimediów",
            "outputs" to "wyjść dźwięku", "wifi" to "stanu Wi-Fi", "network" to "aktywnej sieci",
            "airplane" to "trybu samolotowego", "saver" to "trybu oszczędzania energii",
            "bluetooth" to "stanu Bluetooth", "microphone" to "dostępu do mikrofonu",
            "connection" to "stanu połączenia Mili"
        )
        private val allowed = labels.keys.flatMap { listOf("now.$it", "first.$it", "last.$it") }.toSet()

        fun valid(steps: String): Boolean {
            if (steps.length > 64) return false
            val plan = steps.split(',')
            return plan.size in 1..3 && plan.distinct().size == plan.size && plan.all { it in allowed }
        }
    }
}

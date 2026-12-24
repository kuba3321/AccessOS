package pl.accessos

import android.content.Context
import java.io.InputStream

internal class MilaVoiceMap {
    @Volatile private var server: Set<String>? = null
    @Volatile private var observer: (() -> Unit)? = null

    fun observe(observer: (() -> Unit)?) { this.observer = observer }
    fun update(ids: List<String>) {
        server = ids.filterTo(mutableSetOf()) { it in MilaVoices.profiles }
        observer?.invoke()
    }

    fun catalog(previews: Set<String>) = MilaVoiceCatalog(previews, server)
}

internal class MilaVoiceCatalog(private val previews: Set<String>, server: Set<String>?) {
    val unconfirmed = server == null
    fun canPreview(id: String) = id == "local" || (id in MilaVoices.profiles && id in previews)
    val available = listOf("local") + MilaVoices.profiles.keys.filter { it in server.orEmpty() && canPreview(it) }
}

internal object MilaVoices {
    const val SAMPLE = "Dzień dobry, tu Mila. Pan Grzegorz Brzęczek potwierdził spotkanie 12 maja o 15:30 przy ul. Łąkowej 8. Kwota wynosi 123,45 zł. Czy mam powtórzyć?"
    val profiles = mapOf(
        "ada" to "Ciepła i spokojna, o nieco niższej barwie.",
        "ewa" to "Dojrzała i głęboka, precyzyjnie wymawia słowa.",
        "iga" to "Jasna, energiczna, w żywszym tempie.",
        "ola" to "Miękka i pogodna, z delikatnym uśmiechem.",
        "zosia" to "Neutralna i wyraźna, jak lektorka."
    )
    private val cues = setOf("listen", "wait", "search", "cancel", "confirm", "offline")
    private val map = MilaVoiceMap()

    fun name(id: String) = when (id) {
        "local" -> "Justyna"
        in profiles -> id.replaceFirstChar { it.uppercaseChar() }
        else -> "Nieznany głos"
    }

    // Only the user's choice survives a restart. Server capability must be learned anew.
    @Suppress("UNUSED_PARAMETER")
    fun updateServer(context: Context, ids: List<String>) = map.update(ids)
    fun observe(observer: (() -> Unit)?) = map.observe(observer)

    fun catalog(context: Context): MilaVoiceCatalog {
        val samples = profiles.keys.filterTo(mutableSetOf()) { id ->
            runCatching { "preview.pcm" in context.assets.list("mila42/$id").orEmpty() }.getOrDefault(false)
        }
        return map.catalog(samples)
    }

    fun available(context: Context): List<String> = catalog(context).available

    private fun prefs(context: Context) = context.getSharedPreferences("mila_voice", Context.MODE_PRIVATE)
    fun saved(id: String?) = id?.takeIf { it in profiles } ?: "local"
    fun selected(context: Context) = saved(prefs(context).getString("selected", null))

    fun choose(context: Context, id: String): Boolean {
        if (id != "local" && id !in available(context)) return false
        prefs(context).edit().putString("selected", id).apply()
        return true
    }

    fun clip(context: Context, id: String, cue: String): ByteArray? =
        if (cue in cues) read(id, cue) { context.assets.open(it) } else null

    fun preview(context: Context, id: String): ByteArray? =
        read(id, "preview") { context.assets.open(it) }

    internal fun read(id: String, cue: String, open: (String) -> InputStream): ByteArray? {
        if (id !in profiles || (cue !in cues && cue != "preview")) return null
        val limit = OUTPUT_RATE * 2 * if (cue == "preview") 60 else 10
        return runCatching {
            open("mila42/$id/$cue.pcm").use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(count > 0 && out.size() + count <= limit)
                    out.write(buffer, 0, count)
                }
                check(out.size() >= 4800 && out.size() % 2 == 0)
                val bytes = out.toByteArray()
                check((1 until bytes.size step 2).any { bytes[it].toInt() !in -1..0 })
                bytes
            }
        }.getOrNull()
    }
}

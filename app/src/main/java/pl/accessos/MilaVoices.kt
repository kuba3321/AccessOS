package pl.accessos

import android.content.Context
import java.io.InputStream

internal class MilaPreviewGroup(val heading: String, val names: List<String>)

/** A local, reversible preference for each design. It never grants access to speech synthesis. */
internal class MilaAuditions(
    files: (String) -> List<String>,
    private val load: (String) -> Int?,
    private val save: (String, Int?) -> Unit
) {
    private val samples = MilaVoices.profiles.keys.associateWith { id ->
        val names = files(id)
        (1..3).filter { "$it.pcm" in names }
    }

    fun variants(id: String) = samples[id].orEmpty()
    fun favorite(id: String) = if (id in samples) load(id)?.takeIf { it in 1..3 } else null
    // STOP can cancel the introduction before the player announces the first sample.
    fun candidate(id: String, heard: Int?) = heard ?: favorite(id)
    fun name(id: String, number: Int) = MilaVoices.profiles.getValue(id).names[number - 1]

    fun summary(): String {
        val saved = samples.keys.mapNotNull { id ->
            val n = favorite(id) ?: return@mapNotNull null
            name(id, n) + if (n in variants(id)) "" else ", brak pliku"
        }
        if (saved.isNotEmpty()) return "Zapamiętane próbki. " + saved.joinToString(". ") + "."
        val names = samples.flatMap { (id, numbers) -> numbers.map { name(id, it) } }
        return if (names.isEmpty()) "Brak próbek do porównania."
            else "Próbki do wyboru. " + names.joinToString(", ") + "."
    }

    fun action(id: String, heard: Int?): String {
        val number = candidate(id, heard) ?: return "Zapamiętaj głos"
        return if (favorite(id) == number) "Cofnij wybór głosu ${name(id, number)}"
            else "Zapamiętaj głos ${name(id, number)}"
    }

    fun toggle(id: String, number: Int): Boolean {
        val remove = number == favorite(id)
        if (!remove && number !in variants(id)) return false
        save(id, if (remove) null else number)
        return true
    }
}

internal class MilaVoiceMap {
    @Volatile private var server: Set<String>? = null
    @Volatile private var observer: (() -> Unit)? = null

    fun observe(observer: (() -> Unit)?) { this.observer = observer }
    fun update(ids: List<String>?) {
        server = ids?.filterTo(mutableSetOf()) { it in MilaVoices.voiceIds }
        observer?.invoke()
    }

    fun catalog(previews: Set<String>) = MilaVoiceCatalog(previews, server)
}

internal class MilaVoiceCatalog(private val previews: Set<String>, server: Set<String>?) {
    val unconfirmed = server == null
    fun canPreview(id: String) = id == "local" || (id in MilaVoices.voiceIds && id in previews)
    val available = listOf("local") + MilaVoices.voiceIds.filter { it in server.orEmpty() && canPreview(it) }
}

internal object MilaVoices {
    const val SAMPLE = "Dzień dobry, tu Mila. Pan Grzegorz Brzęczek potwierdził spotkanie 12 maja o 15:30 przy ul. Łąkowej 8. Kwota wynosi 123,45 zł. Czy mam powtórzyć?"
    val profiles = mapOf(
        "ada" to MilaPreviewGroup("Ciepłe i spokojne", listOf("Luna", "Selena", "Elara")),
        "ewa" to MilaPreviewGroup("Dojrzałe i głębokie", listOf("Diana", "Kalisto", "Hekate")),
        "iga" to MilaPreviewGroup("Jasne i energiczne", listOf("Lira", "Wega", "Astra")),
        "ola" to MilaPreviewGroup("Miękkie i pogodne", listOf("Leda", "Miranda", "Rea")),
        "zosia" to MilaPreviewGroup("Neutralne i wyraźne", listOf("Talasa", "Dione", "Asteria"))
    )
    fun variantId(id: String, number: Int): String = profiles.getValue(id).names[number - 1].lowercase()

    // A group id also identifies a legacy voice, never one of its three recordings.
    private val variants = buildMap {
        profiles.forEach { (id, group) ->
            for (number in 1..group.names.size) put(variantId(id, number), id to number)
        }
    }
    val voiceIds = profiles.keys + variants.keys
    private val cues = setOf("listen", "wait", "search", "cancel", "confirm", "offline")
    private val map = MilaVoiceMap()

    fun name(id: String) = when (id) {
        "local" -> "Justyna"
        in voiceIds -> id.replaceFirstChar { it.uppercaseChar() }
        else -> "Nieznany głos"
    }

    // Only the user's choice survives a restart. Server capability must be learned anew.
    @Suppress("UNUSED_PARAMETER")
    fun updateServer(context: Context, ids: List<String>?) = map.update(ids)
    fun observe(observer: (() -> Unit)?) = map.observe(observer)

    fun catalog(context: Context): MilaVoiceCatalog = map.catalog(previews { path ->
        context.assets.list(path).orEmpty().toList()
    })

    internal fun previews(files: (String) -> List<String>): Set<String> = buildSet {
        profiles.forEach { (id, group) ->
            if (runCatching { "preview.pcm" in files("mila42/$id") }.getOrDefault(false)) add(id)
            val names = runCatching { files("mila45/$id") }.getOrDefault(emptyList())
            for (number in 1..group.names.size) {
                if ("$number.pcm" in names) add(variantId(id, number))
            }
        }
    }

    fun available(context: Context): List<String> = catalog(context).available

    fun auditions(context: Context): MilaAuditions {
        val choices = context.getSharedPreferences("mila_previews", Context.MODE_PRIVATE)
        return MilaAuditions(
            { id -> runCatching { context.assets.list("mila45/$id").orEmpty().toList() }.getOrDefault(emptyList()) },
            { id -> choices.getInt(id, 0) },
            { id, number ->
                val editor = choices.edit()
                if (number == null) editor.remove(id) else editor.putInt(id, number)
                editor.apply()
            }
        )
    }

    private fun prefs(context: Context) = context.getSharedPreferences("mila_voice", Context.MODE_PRIVATE)
    fun saved(id: String?) = id?.takeIf { it in voiceIds } ?: "local"
    fun selected(context: Context) = saved(prefs(context).getString("selected", null))

    fun choose(context: Context, id: String): Boolean {
        if (id != "local" && id !in available(context)) return false
        prefs(context).edit().putString("selected", id).apply()
        return true
    }

    fun clip(context: Context, id: String, cue: String): ByteArray? =
        if (cue in cues) read(id, cue) { context.assets.open(it) } else null

    fun preview(context: Context, id: String, number: Int? = null): ByteArray? =
        if (number == null) read(id, "preview") { context.assets.open(it) }
        else readVariant(id, number) { context.assets.open(it) }

    internal fun readVariant(id: String, number: Int, open: (String) -> InputStream): ByteArray? {
        if (id !in profiles || number !in 1..3) return null
        return pcm("mila45/$id/$number.pcm", 60, open)
    }

    internal fun read(id: String, cue: String, open: (String) -> InputStream): ByteArray? {
        if (cue == "preview") variants[id]?.let { (group, number) -> return readVariant(group, number, open) }
        if (id in setOf("elara","hekate","lira") && cue in cues) return pcm("mila46/$id/$cue.pcm", 10, open)
        if (id !in profiles || (cue !in cues && cue != "preview")) return null
        return pcm("mila42/$id/$cue.pcm", if (cue == "preview") 60 else 10, open)
    }

    private fun pcm(path: String, seconds: Int, open: (String) -> InputStream): ByteArray? {
        val limit = OUTPUT_RATE * 2 * seconds
        return runCatching {
            open(path).use { input ->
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

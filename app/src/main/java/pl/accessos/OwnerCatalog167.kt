package pl.accessos

import java.text.Normalizer
import java.util.Locale

/** Search only the caller's current OWNER grants. Nothing here persists an
 * offer, chooses a route or authorises a package outside that snapshot. */
internal object OwnerCatalog167 {
    private val unsafe = Regex("""[\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}\uFFFD]""")
    private val marks = Regex("""\p{M}+""")
    private val word = Regex("""[\p{L}\p{N}_]+|[+#]""")

    private fun words(text:String):List<String> {
        val folded = Normalizer.normalize(text,Normalizer.Form.NFKD).lowercase(Locale.ROOT)
            .replace(marks,"").replace('ł','l')
        return word.findAll(folded).map { it.value }.toList()
    }

    private fun catalog(grants:Map<String,Grant61>):Map<String,List<String>>? {
        val packages = mutableSetOf<String>()
        return grants.mapValues { (alias,g) ->
            if (!packages.add(g.pkg) || alias!=g.alias || !Owner106.eligible(g) ||
                unsafe.containsMatchIn(g.signer) || g.signer.any { it.isWhitespace() || it=='/' || it=='|' } ||
                g.label!=g.label.trim() || unsafe.containsMatchIn(g.label) ||
                !OwnerProtocol106.apps(listOf("app_$alias"))) return null
            words(g.label).takeIf { it.isNotEmpty() } ?: return null
        }
    }

    fun select(grants:Map<String,Grant61>,goal:String):Set<String>? {
        if (unsafe.containsMatchIn(goal)) return null
        val tokens = words(goal)
        val names = catalog(grants) ?: return null
        val matched = arrayOfNulls<String>(tokens.size)
        for ((alias,name) in names) {
            for (start in 0..(tokens.size-name.size)) {
                if (tokens[start]!=name.first() || !name.indices.all { tokens[start+it]==name[it] }) continue
                // A shared word position means the names compete for the same
                // mention. Neither order nor the longest name breaks the tie.
                for (i in name.indices) {
                    val previous = matched[start+i]
                    if (previous!=null && previous!=alias) return null
                    matched[start+i]=alias
                }
            }
        }
        return matched.filterNotNull().toSet().takeIf { aliases ->
            OwnerProtocol106.apps(aliases.map { "app_$it" })
        }
    }

    fun exact167(grants:Map<String,Grant61>,name:String):Set<String>? {
        if (unsafe.containsMatchIn(name)) return null
        val tokens = words(name)
        val match = catalog(grants)?.entries?.singleOrNull { it.value==tokens } ?: return null
        return setOf(match.key)
    }

    // Local review only. Never return the first page as a substitute offer.
    fun pages(grants:Map<String,Grant61>):List<Set<String>> {
        val aliases = catalog(grants)?.keys?.sortedWith(compareBy<String> {
            grants.getValue(it).label.lowercase(Locale.ROOT)
        }.thenBy { it }) ?: return emptyList()
        val result = mutableListOf<Set<String>>()
        val page = linkedSetOf<String>()
        for (alias in aliases) {
            if (page.size>=20 || !OwnerProtocol106.fits158((page+alias).map { "app_$it" })) {
                result.add(page.toSet())
                page.clear()
            }
            page.add(alias)
        }
        if (page.isNotEmpty()) result.add(page.toSet())
        return result
    }
}

package pl.accessos

import java.text.Normalizer

/** A discovery delta only. The caller owns the reviewed baseline, fresh
 * package inspection and the atomic check of all decisions before writing. */
internal object BroadSelection172 {
    // Veto collisions under both the group picker and spoken catalog folding.
    private fun name(g:Grant61) = Normalizer.normalize(ScreenIndex105.labelKey(g.label),Normalizer.Form.NFKD)
        .replace('ł','l').filter(Char::isLetterOrDigit)

    fun select(known:Set<String>, installed:List<Grant61>, occupied:Set<String>, future:Boolean):List<Grant61> {
        if (!future || known.isEmpty()) return emptyList()
        val excluded = (known + occupied).mapTo(mutableSetOf()) { it.trim().lowercase() }
        if ("" in excluded) return emptyList()

        // A known, manually assigned or incompatible entry may share a name
        // with a new one. Never break ties by filtering first or by list order.
        val packages = installed.groupingBy { it.pkg.trim().lowercase() }.eachCount()
        val aliases = installed.groupingBy { it.alias }.eachCount()
        val names = installed.groupingBy(::name).eachCount()
        return installed.filter { g ->
            val pkg = g.pkg.trim().lowercase()
            val label = name(g)
            pkg !in excluded && packages[pkg] == 1 && aliases[g.alias] == 1 &&
                label.isNotEmpty() && names[label] == 1 && Owner106.broad172(g) != null &&
                OwnerCatalog167.exact167(mapOf(g.alias to g),g.label) != null
        }
    }
}

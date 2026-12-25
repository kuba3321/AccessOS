package pl.accessos

internal const val NAV_PACKAGE = "pl.accessos.fixture"
internal const val NAV_ASSISTANT = "pl.accessos"

// The planner only receives the following three fields and visible, labelled elements.
// Neither the Android window identity nor the identity of another application leaves the phone.
internal data class NavFrame(val nodes: List<NavItem>, val scroll: Boolean, val opened: Boolean)
internal data class NavItem(val id: String, val text: String, val clickable: Boolean)
internal data class NavStep(val op: String, val id: String = "")

internal data class NavSnapshot(
    val frame: NavFrame,
    val window: Int,
    val revision: Long,
    val bounds: List<Int> = emptyList()
)

internal interface NavSurface {
    fun snapshot(): NavSnapshot?
    fun recheck(expected: NavSnapshot): Boolean = snapshot() == expected
    fun stillCurrent(expected: NavSnapshot): Boolean = snapshot() == expected
    fun perform(expected: NavSnapshot, step: NavStep): Boolean
}

// Layers are ordered from front to back. Other applications are never inspected below the root.
internal enum class NavOwner { FIXTURE, ASSISTANT, OTHER }
internal data class NavLayer(
    val id: Int, val owner: NavOwner, val foreground: Boolean, val overlay: Boolean = false
)

internal object NavPolicy {
    private val id = Regex("n(?:0[1-9]|[1-9][0-9])")

    fun owner(packageName: String?): NavOwner = when (packageName) {
        NAV_PACKAGE -> NavOwner.FIXTURE
        NAV_ASSISTANT -> NavOwner.ASSISTANT
        else -> NavOwner.OTHER
    }

    // One foreground application, optionally under the assistant. No side-by-side apps,
    // pop-up dialogs, other interactive overlays or input methods.
    fun target(layers: List<NavLayer>): NavLayer? {
        if (layers.size !in 1..2 || layers.any { it.id < 0 } || !layers.any { it.foreground }) return null
        if (layers.last().overlay || layers.any { it.overlay && it.owner != NavOwner.ASSISTANT }) return null
        if (layers.size == 2 && (!layers.first().overlay || layers.last().overlay ||
                layers.first().id == layers.last().id)) return null
        return layers.last()
    }

    fun current(expected: NavSnapshot, layer: NavLayer?, revision: Long): Boolean =
        expected.revision == revision && layer?.id == expected.window &&
            (layer.owner == NavOwner.FIXTURE) == expected.frame.opened

    // A caption describes an already selected action. Never forward a sender, subject,
    // message, arbitrary label or planner string to the status UI or diagnostics.
    fun clickCaption(frame: NavFrame, step: NavStep): String {
        val label = frame.nodes.single { it.id == step.id }.text
        if (label.equals("Wstecz", ignoreCase = true)) return "Wracam"
        if (frame.nodes.any { !it.clickable && it.text.equals("Skrzynka odbiorcza", ignoreCase = true) }) {
            return "Otwieram list"
        }
        return when (label.substringBefore('·').trim().lowercase()) {
            "poczta" -> "Otwieram pocztę"
            "ustawienia" -> "Otwieram ustawienia"
            "dom" -> "Otwieram dom"
            "ekran" -> "Otwieram ustawienia ekranu"
            "jasność" -> "Otwieram ustawienia jasności"
            "informacje o systemie" -> "Otwieram informacje o systemie"
            "salon" -> "Otwieram salon"
            "kuchnia" -> "Otwieram kuchnię"
            else -> "Otwieram szczegóły"
        }
    }

    fun valid(frame: NavFrame): Boolean {
        if (!frame.opened) return frame.nodes.isEmpty() && !frame.scroll
        if (frame.nodes.size !in 1..40 || frame.nodes.sumOf { it.text.length } > 4000) return false
        val ids = mutableSetOf<String>()
        return frame.nodes.all { item ->
            id.matches(item.id) && ids.add(item.id) && item.text.length in 1..600 &&
                item.text.isNotBlank() && item.text.none {
                    it.isISOControl() && it != '\n' || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069'
                } && item.text.toByteArray().toString(Charsets.UTF_8) == item.text
        }
    }

    fun permits(frame: NavFrame, step: NavStep): Boolean {
        if (!valid(frame)) return false
        return when (step.op) {
            "launch" -> step.id.isEmpty() && !frame.opened
            "scroll" -> step.id.isEmpty() && frame.opened && frame.scroll
            "click", "done" -> frame.opened && frame.nodes.any {
                it.id == step.id && it.clickable == (step.op == "click")
            }
            else -> false
        }
    }
}

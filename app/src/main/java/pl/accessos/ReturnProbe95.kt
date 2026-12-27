package pl.accessos

import android.text.InputType

internal enum class Window95 { WAIT, BLOCKED, PUBLIC, FOCUSED, UNAVAILABLE }
internal enum class Gate96 { CLEAR, LOGIN, UNKNOWN }

internal data class Part95(
    val role: String, val id: String?, val box: Box60,
    val visible: Boolean = true, val sensitive: Boolean = false, val password: Boolean = false,
    val editable: Boolean = false, val input: Int = 0, val setText: Boolean = false,
    val placeholder: Boolean = false, val canFocus: Boolean = false, val children: Int = 0,
    val focused: Boolean = false
)

internal data class Frame95(val window: Int, val parts: List<Part95>)

internal object Probe95 {
    private val containers = setOf("android.widget.FrameLayout", "android.widget.LinearLayout",
        "android.widget.RelativeLayout", "android.widget.ScrollView", "android.widget.HorizontalScrollView",
        "android.widget.ListView", "android.widget.GridLayout", "android.view.ViewGroup",
        "androidx.recyclerview.widget.RecyclerView", "androidx.constraintlayout.widget.ConstraintLayout")
    private val widgets = setOf("android.widget.TextView", "android.widget.Button", "android.widget.ImageView",
        "android.widget.ImageButton", "android.widget.CheckBox", "android.widget.Switch", "android.widget.RadioButton")

    fun plain(part: Part95): Boolean {
        if (part.role !in containers && (part.role !in widgets || part.children != 0) || part.password || part.sensitive ||
            part.editable || part.input != 0 || part.setText || part.placeholder) return false
        val name = part.id?.substringAfterLast('/') ?: return true
        return name.length in 1..128 && !Mask62.forbidden(name) && !Mask62.risk(name) &&
            !name.contains("permission", ignoreCase = true)
    }

    fun public(parts: List<Part95>) = parts.all(::plain) && parts.any { it.visible && it.role in widgets }

    private fun editor(part: Part95) = part.role == "android.widget.EditText" && part.visible &&
        part.editable && !part.sensitive && part.children == 0

    fun candidate96(pkg: String, part: Part95): Boolean {
        if (!editor(part) || part.password || !part.placeholder || !(part.canFocus || part.focused)) return false
        val email = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        return when (part.id) {
            "$pkg:id/username", "$pkg:id/login" -> part.input == InputType.TYPE_CLASS_TEXT || part.input == email
            "$pkg:id/email" -> part.input == email
            else -> false
        }
    }

    // The password is only a companion role. It can never become an action target.
    private fun login96(pkg: String, parts: List<Part95>): Int? {
        val nonPlain = parts.indices.filterNot { plain(parts[it]) }
        val button = nonPlain.singleOrNull { i ->
            val part = parts[i]
            part.role == "android.widget.Button" && part.visible &&
                part.id in setOf("$pkg:id/login_button", "$pkg:id/sign_in", "$pkg:id/login") &&
                plain(part.copy(id = null))
        }
        val exceptions = nonPlain.filterNot { it == button }
        if (exceptions.size !in 1..2) return null
        val index = exceptions.singleOrNull { candidate96(pkg, parts[it]) } ?: return null
        val user = parts[index]
        val blocked = parts.filter { it.visible && it.role in widgets }.map { it.box }
        if (!HandsPolicy60.clear(user.box, user.box, blocked)) return null
        val companion = exceptions.singleOrNull { it != index }?.let(parts::get)
            ?: return index.takeIf { button == null && user.id == "$pkg:id/username" && user.input == InputType.TYPE_CLASS_TEXT }
        if (!editor(companion) || !companion.password || !companion.placeholder || companion.focused ||
            companion.id != "$pkg:id/password" ||
            companion.input != (InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) ||
            !HandsPolicy60.clear(companion.box, companion.box, blocked + user.box)) return null
        return index
    }

    private inline fun <T> sample(allowed: () -> Boolean, scan: () -> Frame95?, wait: T, unavailable: T,
                                  decide: (List<Part95>) -> T): T {
        if (!allowed()) return unavailable
        val first = scan() ?: return wait
        if (!allowed()) return unavailable
        if (first.window < 0 || first != scan()) return wait
        val result = decide(first.parts)
        return if (allowed()) result else unavailable
    }

    fun gate96(pkg: String, allowed: () -> Boolean, scan: () -> Frame95?) =
        sample(allowed, scan, Gate96.UNKNOWN, Gate96.UNKNOWN) { parts ->
            when {
                public(parts) -> Gate96.CLEAR
                login96(pkg, parts) != null -> Gate96.LOGIN
                else -> Gate96.UNKNOWN
            }
        }

    fun run(pkg: String, focus: Boolean, allowed: () -> Boolean, scan: () -> Frame95?,
            dispatch: (Int) -> Boolean): Window95 = sample(allowed, scan, Window95.WAIT, Window95.UNAVAILABLE) { parts ->
        if (!focus) return@sample if (public(parts)) Window95.PUBLIC else Window95.BLOCKED
        if (parts.isNotEmpty() && parts.all(::plain)) return@sample Window95.UNAVAILABLE
        val index = login96(pkg, parts) ?: return@sample Window95.BLOCKED
        if (parts[index].focused) return@sample Window95.FOCUSED
        // Never return WAIT after attempting an action, even on an inconclusive result.
        if (allowed() && dispatch(index)) Window95.FOCUSED else Window95.UNAVAILABLE
    }
}

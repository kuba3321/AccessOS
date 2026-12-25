package pl.accessos

import android.text.InputType

internal data class Layer60(val id: Int, val owner: String, val box: Box60, val active: Boolean = false,
    val focused: Boolean = false, val overlay: Boolean = false, val parent: Int? = null)

internal object HandsPolicy60 {
    // In descending Z order, after excluding passive system bars.
    fun target(layers: List<Layer60>, pkg: String, assistant: String): Layer60? {
        if (layers.size !in 2..3 || pkg.isBlank() || pkg == assistant ||
            layers.any { it.id < 0 } || layers.distinctBy { it.id }.size != layers.size) return null
        val stop = layers.first()
        if (!stop.overlay || stop.owner != assistant || stop.active || stop.focused) return null
        if (layers.drop(1).any { it.owner != pkg || it.overlay }) return null
        val active = layers.singleOrNull { it.active || it.focused } ?: return null
        if (!active.active || !active.focused) return null
        if (active != layers[1] && layers[1].parent != active.id) return null
        return active
    }

    fun safeInput(type: Int, password: Boolean, sensitive: Boolean): Boolean {
        if (password || sensitive) return false
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> variation !in setOf(
                InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
            InputType.TYPE_CLASS_NUMBER -> variation != InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> true
        }
    }

    fun clear(box: Box60, area: Box60, blocked: List<Box60>, inset: Box60 = area) =
        box.left >= area.left && box.top >= area.top && box.right <= area.right && box.bottom <= area.bottom &&
            box.left >= inset.left && box.top >= inset.top && box.right <= inset.right && box.bottom <= inset.bottom &&
            box.left < box.right && box.top < box.bottom &&
            blocked.none { it.left < box.right && it.right > box.left && it.top < box.bottom && it.bottom > box.top }

    private val decimal = Regex("-?[0-9]{1,12}(?:[.][0-9]{1,9})?")

    fun progress(text: String, min: Float, max: Float, integer: Boolean): Boolean {
        if (!decimal.matches(text) || !min.isFinite() || !max.isFinite() || min >= max ||
            integer && (min % 1f != 0f || max % 1f != 0f)) return false
        val value = text.toBigDecimal()
        return value >= min.toBigDecimal() && value <= max.toBigDecimal() &&
            (!integer || value.stripTrailingZeros().scale() <= 0) &&
            value.compareTo(value.toFloat().toBigDecimal()) == 0
    }

    fun permits(before: View60, fresh: View60, move: Move60): Boolean {
        if (move.op == "back" || move.op == "home") return fresh == before && move == Move60(move.op)
        if (move.op == "tap") {
            val box = move.box ?: return false
            return before == fresh && move == Move60("tap", box = box) &&
                clear(box, Box60(0, 0, fresh.width, fresh.height), emptyList())
        }
        if (move.box != null || move.id.isEmpty() || before.copy(items = fresh.items) != fresh ||
            before.items.size != fresh.items.size) return false
        val target = fresh.items.singleOrNull { it.id == move.id } ?: return false
        if (move.op !in target.ops) return false
        for ((index, item) in fresh.items.withIndex()) {
            val old = before.items[index]
            if (old == item) continue
            // A passive clock's caption may tick. Never ignore a window revision.
            if (item.id == move.id || item.ops.isNotEmpty() || item.role !in listOf("TextClock", "Chronometer") ||
                old.copy(text = item.text) != item) return false
        }
        return when (move.op) {
            "click", "toggle", "long", "up", "down", "left", "right" -> move.value.isEmpty()
            "set_text" -> move.value.length <= 512 && move.value.none { it.isISOControl() }
            "progress" -> decimal.matches(move.value)
            else -> false
        }
    }
}

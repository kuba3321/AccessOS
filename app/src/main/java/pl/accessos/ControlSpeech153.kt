package pl.accessos

/** Presentation only. Control60 checks the live grant and the complete effect
 * with Controller106 before using these words. Never quote StateDescription. */
internal object ControlSpeech153 {
    private const val risk = "Aplikacja może od razu zapisać tę zmianę."
    private val digits = "zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć".split(' ')

    // Keep the native scale. RangeInfo does not tell us the physical unit.
    private fun number(value: Float): String {
        val plain = value.toBigDecimal().stripTrailingZeros().toPlainString().replace("-", "minus ")
        if ('.' !in plain) return plain
        val fraction = plain.substringAfter('.').map { digits[it - '0'] }.joinToString(" ")
        return plain.substringBefore('.') + " przecinek " + fraction
    }

    private fun control(v: View60, m: Move60): Item60? {
        val i = v.items.singleOrNull { it.id == m.id } ?: return null
        if (!Controller106.state(i, m.op) || !Ground60.safeLabel(i.text) ||
            !Guard60.distinct(v, i) || Guard60.classify(i, m.op, view = v) != Decision60.ASK ||
            ScreenReading60.capture(v, i.id) == null) return null
        return i
    }

    private fun requested(v: View60, m: Move60): Item60? {
        val i = control(v, m) ?: return null
        return when (m.op) {
            "toggle" -> i.takeIf { m == Move60("toggle", i.id) }
            "progress" -> i.takeIf { m == Move60("progress", i.id, m.value) && Slider62.permits(i, m.value) }
            else -> null
        }
    }

    // Controller106.state has already checked the unique native flag.
    private fun checked(i: Item60) = "checked=true" in i.state.split(' ')

    private fun toggleState(i: Item60): String {
        val on = checked(i)
        if (i.role == "CheckBox") {
            return "Pole wyboru „${i.text}” jest " + if (on) "zaznaczone." else "odznaczone."
        }
        return "Przełącznik „${i.text}” jest " + if (on) "włączony." else "wyłączony."
    }

    fun question(v: View60, m: Move60): String? {
        val i = requested(v, m) ?: return null
        val prompt = when (m.op) {
            "progress" -> {
                val range = i.slider ?: return null
                "Suwak „${i.text}”, zakres od ${number(range.min)} do ${number(range.max)}. $risk " +
                    "Zmienić wartość z ${number(range.current)} na ${number(m.value.toFloat())}?"
            }
            "toggle" -> {
                val change = if (i.role == "CheckBox") {
                    if (checked(i)) "Odznaczyć to pole?" else "Zaznaczyć to pole?"
                } else if (checked(i)) "Wyłączyć go?" else "Włączyć go?"
                "${toggleState(i)} $risk $change"
            }
            else -> return null
        }
        // Control60.ask appends its own instructions. Never truncate a confirmation.
        return prompt.takeIf { it.length <= 240 }
    }

    fun result(before: View60, after: View60, m: Move60): String? {
        if (after.revision <= before.revision || !Guard60.sameObservationWindow(before, after) ||
            !Guard60.applied(before, after, m)) return null
        val old = requested(before, m) ?: return null
        val current = control(after, m) ?: return null
        if (current.linkedLabel138 != old.linkedLabel138) return null
        return when (m.op) {
            "progress" -> "Suwak „${current.text}” ma teraz wartość ${number(current.slider?.current ?: return null)}."
            "toggle" -> toggleState(current)
            else -> null
        }
    }
}

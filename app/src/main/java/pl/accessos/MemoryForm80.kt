package pl.accessos

import android.content.Context
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun memoryDate80(at: Long): String =
    SimpleDateFormat("d MMMM yyyy, HH:mm", Locale.forLanguageTag("pl-PL")).format(Date(at))

internal fun Entry80.validity80() = if (expiresAt == 0L) "Bez terminu wygaśnięcia."
    else "Wygasa ${memoryDate80(expiresAt)}."

internal val kinds81 = mapOf("fact" to "Fakt", "person" to "Osoba", "device" to "Urządzenie", "place" to "Miejsce")

// Keep ambiguous names separate. Ordinals are spoken only for this local list.
internal fun Entry80.choice81(entries: List<Entry80>, reference: Boolean = false): String {
    val same = entries.filter { it.kind == kind && it.name.equals(name, ignoreCase = true) }
    val position = same.indexOfFirst { it.id == id }
    val index = if (same.size > 1 && position >= 0) " Wariant ${position + 1} z ${same.size}." else ""
    val description = if (detail.isEmpty() || reference && same.size == 1) "" else " $detail."
    return "${kinds81.getValue(kind)}. $name.$index$description"
}

internal fun Entry80.description81(entries: List<Entry80>): String = buildString {
    append(choice81(entries))
    if (aliases.isNotEmpty()) append(" Inne nazwy. ${aliases.joinToString(". ")}.")
    if (related.isNotEmpty()) {
        append(" Powiązania.")
        related.forEach { target ->
            val item = entries.singleOrNull { it.id == target && it.kind != "fact" }
            append(" ${item?.choice81(entries, reference = true) ?: "Wpis niedostępny."}")
        }
    }
    append(" ${validity80()}")
}

/** Replaced as a unit on navigation. Detached controls cannot act on newer pages. */
internal class MemoryForm80(context: Context, private val current: () -> Boolean) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        isSaveFromParentEnabled = false
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        if (Build.VERSION.SDK_INT >= 30)
            importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        setPadding(context.ice(20), context.ice(8), context.ice(20), context.ice(36))
    }

    fun label(value: String, heading: Boolean = false): TextView =
        context.type(value, if (heading) 21 else 17, if (heading) Ice.white else Ice.quiet, heading).apply {
            gravity = Gravity.START
            isSaveEnabled = false
            if (heading) isAccessibilityHeading = true
            setLineSpacing(context.ice(3).toFloat(), 1f)
            setPadding(0, context.ice(if (heading) 22 else 9), 0, context.ice(7))
            this@MemoryForm80.addView(this, -1, -2)
        }

    fun action(value: String, primary: Boolean = false, danger: Boolean = false, run: () -> Unit) =
        Button(context).apply {
            text = value
            textSize = 18f
            isAllCaps = false
            isSaveEnabled = false
            minimumHeight = context.ice(56)
            setTextColor(if (danger) Ice.warm else if (primary) Ice.ink else Ice.frost)
            background = context.touch(if (primary) Ice.frost else Ice.surface, 18)
            setPadding(context.ice(14), context.ice(14), context.ice(14), context.ice(14))
            filterTouchesWhenObscured = true
            setOnClickListener { if (isEnabled && isShown && current()) run() }
            this@MemoryForm80.addView(this, LayoutParams(-1, -2).apply { topMargin = context.ice(10) })
        }

    fun field(title: String, existing: String, limit: Int, dictate: (EditText, Int) -> Unit): EditText {
        val caption = label("$title, do $limit znaków")
        val input = EditText(context).apply {
            id = View.generateViewId()
            caption.labelFor = id
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            isSaveEnabled = false
            filterTouchesWhenObscured = true
            minimumHeight = context.ice(56)
            setTextColor(Ice.white)
            setPadding(context.ice(14), context.ice(12), context.ice(14), context.ice(12))
            background = context.surface(Ice.surface, 15, Ice.quiet)
            setText(existing)
            this@MemoryForm80.addView(this, -1, -2)
        }
        action("Dyktuj lokalnie. $title") { dictate(input, limit) }
        return input
    }

    private fun section() = MemoryForm80(context, current).also {
        it.setPadding(0, 0, 0, 0)
        addView(it, -1, -2)
    }

    private fun shortFields(
        title: String, initial: List<String>, limit: Int, dictate: (EditText, Int) -> Unit
    ): () -> List<String>? {
        val fields = section()
        val inputs = mutableListOf<EditText>()
        fun add(value: String) {
            inputs.add(fields.field("$title ${inputs.size + 1}", value, 36, dictate))
        }
        initial.ifEmpty { listOf("") }.forEach(::add)
        if (inputs.size < limit) {
            lateinit var more: Button
            more = action("Dodaj kolejne pole. $title") {
                if (inputs.size < limit) {
                    add("")
                    inputs.last().requestFocus()
                    if (inputs.size == limit) more.visibility = GONE
                }
            }
        }
        return {
            val bad = inputs.firstOrNull { it.text.trim().length > 36 }
            if (bad != null) {
                bad.requestFocus()
                bad.error = "Skróć tekst do 36 znaków."
                null
            } else inputs.map { it.text.toString().trim() }.filter { it.isNotEmpty() }
        }
    }

    private fun relations(entry: Entry80, entries: List<Entry80>): Set<String> {
        val targets = entries.filter { it.kind != "fact" && it.id != entry.id }
        val selected = entry.related.toMutableSet()
        if (targets.isEmpty()) return selected
        label("Powiązania", true)
        val count = label("").apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val choices = section()
        val step = 12
        fun show(start: Int) {
            choices.removeAllViews()
            val end = minOf(start + step, targets.size)
            fun status() {
                count.text = "Pozycje od ${start + 1} do $end z ${targets.size}. Wybrano ${selected.size}."
            }
            status()
            targets.subList(start, end).forEach { target ->
                val check = CheckBox(context).apply {
                    text = target.choice81(entries, reference = true)
                    isChecked = target.id in selected
                    isSaveEnabled = false
                    textSize = 17f
                    setTextColor(Ice.white)
                    minimumHeight = context.ice(56)
                    filterTouchesWhenObscured = true
                    setOnClickListener {
                        if (!isShown || !current()) return@setOnClickListener
                        error = null
                        if (!isChecked) selected.remove(target.id)
                        else if (selected.size < MemoryRows94.LINK_SLOTS) selected.add(target.id)
                        else {
                            isChecked = false
                            error = "Powiązania nie zmieszczą się we wpisie. Odznacz część z nich."
                        }
                        status()
                    }
                }
                choices.addView(check, -1, -2)
            }
            fun move(to: Int) {
                show(to)
                choices.getChildAt(0).requestFocus()
            }
            if (start > 0) choices.action("Poprzednie powiązania") { move(start - step) }
            if (end < targets.size) choices.action("Następne powiązania") { move(end) }
        }
        show(0)
        return selected
    }

    fun search(
        dictate: (EditText, Int) -> Unit,
        submit: (String, List<String>, String) -> Unit,
        cancel: () -> Unit
    ) {
        label("Wybierz rodzaj wpisu i podaj nazwę, alias lub powiązanie. Wyszukiwanie odbywa się na telefonie.")
        val options = RadioGroup(context).also { addView(it, -1, -2) }
        val kinds = (mapOf("any" to "Wszystkie rodzaje") + kinds81).mapValues { (_, name) ->
            options.choice(name)
        }
        options.check(kinds.getValue("any").id)
        val terms = shortFields("Nazwa lub alias", emptyList(), 4, dictate)
        val relation = field("Powiązana osoba, miejsce lub urządzenie", "", 48, dictate)
        action("Szukaj", primary = true) {
            val kind = kinds.entries.single { it.value.id == options.checkedRadioButtonId }.key
            val keys = terms() ?: return@action
            val related = relation.text.toString().trim()
            if (related.length > 48 || keys.isEmpty() && related.isEmpty()) {
                relation.requestFocus()
                relation.error = "Podaj nazwę, alias lub powiązanie do 48 znaków."
            } else submit(kind, keys, related)
        }
        action("Anuluj", run = cancel)
    }

    private fun RadioGroup.choice(title: String) = RadioButton(context).apply {
        id = View.generateViewId()
        text = title
        textSize = 17f
        setTextColor(Ice.white)
        minimumHeight = context.ice(52)
        isSaveEnabled = false
        filterTouchesWhenObscured = true
        this@choice.addView(this, -1, -2)
    }

    fun editor(
        entry: Entry80,
        entries: List<Entry80>,
        dictate: (EditText, Int) -> Unit,
        preview: (Entry80) -> Unit,
        cancel: () -> Unit
    ) {
        label("Wpisz tekst lub wybierz dyktowanie na telefonie. Po wibracji powiedz jedną frazę. " +
            "Zastąpi ona zawartość pola. Nie podawaj haseł ani kodów.")
        val fact = entry.kind == "fact"
        val name = field("Nazwa", entry.name, 48, dictate)
        val detail = field(if (fact) "Treść faktu" else "Opis opcjonalny", entry.detail, 96, dictate)
        label("Inne nazwy", true)
        label("Opcjonalnie dodaj aliasy. Puste pola zostaną pominięte.")
        val aliases = shortFields("Alias", entry.aliases, MemoryRows94.ALIAS_SLOTS, dictate)
        val selected = relations(entry, entries)
        label("Jak długo pamiętać?", true)
        val options = RadioGroup(context).also { addView(it, -1, -2) }
        val keep = if (entry.expiresAt != 0L) options.choice("Zachowaj termin. ${entry.validity80()}") else null
        val forever = options.choice("Bez terminu wygaśnięcia")
        val tomorrow = options.choice("Jeden dzień od przygotowania wpisu")
        val week = options.choice("Siedem dni od przygotowania wpisu")
        options.check((keep ?: forever).id)
        action("Odsłuchaj przed zapisaniem", primary = true) {
            val title = name.text.toString().trim()
            val text = detail.text.toString().trim()
            val invalid = when {
                title.length !in 1..48 -> name
                text.length > 96 || fact && text.isEmpty() -> detail
                else -> null
            }
            if (invalid != null) {
                invalid.requestFocus()
                invalid.error = "Uzupełnij pole zgodnie z podanym limitem."
            } else {
                val expiry = when (options.checkedRadioButtonId) {
                    forever.id -> 0L
                    tomorrow.id -> System.currentTimeMillis() + 86_400_000L
                    week.id -> System.currentTimeMillis() + 7 * 86_400_000L
                    else -> entry.expiresAt
                }
                val names = aliases() ?: return@action
                val draft = entry.copy(name = title, detail = text, aliases = names,
                    related = selected.toList(), expiresAt = expiry)
                val sized = if (draft.id.isEmpty()) draft.copy(id = Core80.fresh()) else draft
                if (runCatching { MemoryRows94.size(sized) }.isFailure) {
                    name.requestFocus()
                    name.error = "Wpis zajmuje za dużo miejsca. Usuń część aliasów lub powiązań."
                } else preview(draft)
            }
        }
        action("Anuluj", run = cancel)
    }
}

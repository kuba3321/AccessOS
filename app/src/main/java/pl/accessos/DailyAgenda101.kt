package pl.accessos

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.res.ColorStateList
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

internal object DailyAgenda101 {
    fun show(
        activity: Activity,
        body: LinearLayout,
        valid: () -> Boolean,
        submit: (Agenda101Request) -> Unit,
        feedback: (String) -> Unit
    ) = with(activity) {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(panel, -1, -2)
        var first = LocalDate.now()
        var last = first
        var start: LocalTime? = null
        var end: LocalTime? = null
        var mode = "list"
        fun current() = valid() && panel.isShown && panel.isAttachedToWindow

        fun add(view: View) {
            panel.addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ice(8) })
        }

        fun action(label: String, strong: Boolean = false, run: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 17f
            minHeight = ice(52)
            setTextColor(if (strong) Ice.ink else Ice.white)
            background = touch(if (strong) Ice.frost else Ice.surface, 18)
            filterTouchesWhenObscured = true
            isSaveEnabled = false
            setOnClickListener { if (current()) run() }
        }.also(::add)

        fun pickDate(initial: LocalDate, minimum: LocalDate, maximum: LocalDate, chosen: (LocalDate) -> Unit) {
            val zone = ZoneId.systemDefault()
            val dialog = DatePickerDialog(this, { _, year, month, day ->
                if (current() && zone == ZoneId.systemDefault()) chosen(LocalDate.of(year, month + 1, day))
            }, initial.year, initial.monthValue - 1, initial.dayOfMonth)
            dialog.datePicker.minDate = minimum.atStartOfDay(zone).toInstant().toEpochMilli()
            dialog.datePicker.maxDate = maximum.atStartOfDay(zone).toInstant().toEpochMilli()
            dialog.show()
        }

        fun pickTime(initial: LocalTime, chosen: (LocalTime) -> Unit) {
            val zone = ZoneId.systemDefault()
            TimePickerDialog(this, { _, hour, minute ->
                if (current() && zone == ZoneId.systemDefault()) chosen(LocalTime.of(hour, minute))
            }, initial.hour, initial.minute, true).show()
        }

        val description = type("", 17, Ice.quiet).apply { isSaveEnabled = false }
        val choices = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            isSaveEnabled = false
        }
        val modes = listOf("list" to "Wydarzenia", "free" to "Wolne okna", "conflict" to "Sprawdź kolizję")
        val ids = modes.associate { (value, label) ->
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                text = label
                textSize = 17f
                minHeight = ice(48)
                setTextColor(Ice.white)
                buttonTintList = ColorStateList.valueOf(Ice.frost)
                filterTouchesWhenObscured = true
                isSaveEnabled = false
            }
            choices.addView(button, -1, -2)
            button.id to value
        }
        choices.check(ids.entries.first().key)
        add(choices)
        add(description)
        lateinit var refresh: () -> Unit
        val maxDate = LocalDate.of(2099, 12, 31)
        val from = action("") {
            pickDate(first, LocalDate.of(2000, 1, 1), maxDate) {
                first = it
                if (last < first || last > first.plusDays(6)) last = first
                refresh()
            }
        }
        val to = action("") {
            pickDate(last, first, minOf(first.plusDays(6), maxDate)) { last = it; refresh() }
        }
        val fromTime = action("") {
            pickTime(start ?: LocalTime.of(9, 0)) { start = it; refresh() }
        }
        val toTime = action("") {
            pickTime(end ?: LocalTime.of(if (mode == "free") 18 else 10, 0)) { end = it; refresh() }
        }
        val reset = action("Przywróć godziny 09:00 do 18:00") {
            start = null
            end = null
            refresh()
        }
        refresh = {
            description.text = when (mode) {
                "free" -> "Wybierz do siedmiu dni. Domyślne godziny to od 09:00 do 18:00 każdego dnia."
                "conflict" -> "Wybierz jeden dzień i obie godziny. Mila sprawdzi widoczne kalendarze telefonu."
                else -> "Wybierz od jednego do siedmiu dni z widocznych kalendarzy telefonu."
            }
            from.text = (if (mode == "conflict") "Dzień, " else "Pierwszy dzień, ") + PhoneSpeech.date(first)
            to.text = "Ostatni dzień, " + PhoneSpeech.date(last)
            to.visibility = if (mode == "conflict") View.GONE else View.VISIBLE
            fromTime.text = start?.let { "Godzina rozpoczęcia, $it" } ?: "Wybierz godzinę rozpoczęcia"
            toTime.text = end?.let { "Godzina zakończenia, $it" } ?: "Wybierz godzinę zakończenia"
            fromTime.visibility = if (mode == "list") View.GONE else View.VISIBLE
            toTime.visibility = fromTime.visibility
            reset.visibility = if (mode == "free" && (start != null || end != null)) View.VISIBLE else View.GONE
        }
        choices.setOnCheckedChangeListener { _, id ->
            val next = ids[id] ?: return@setOnCheckedChangeListener
            if (!current()) return@setOnCheckedChangeListener
            mode = next
            start = null
            end = null
            refresh()
        }
        action("Sprawdź i przeczytaj na telefonie", strong = true) {
            val endDate = if (mode == "conflict") first else last
            val query = runCatching {
                Agenda101Request.parse(mode, first.toString(), endDate.toString(), start?.toString(), end?.toString())
            }.getOrNull()
            if (query == null) feedback("Podaj obie godziny. Zakończenie musi być późniejsze niż rozpoczęcie.")
            else submit(query)
        }
        refresh()
    }
}

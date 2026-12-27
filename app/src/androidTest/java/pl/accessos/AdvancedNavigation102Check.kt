package pl.accessos

import android.os.Bundle
import android.os.SystemClock
import java.time.Instant

/** Observe the real planner after the existing controller has accepted its first route. */
internal class AdvancedNavigation102Check(private val scope: Scope61, private val calculatorTrial: Boolean) {
    private val began = SystemClock.elapsedRealtime()
    private val startUtc = Instant.now().toString()
    private val offers = mutableListOf<Offer>()
    private val tabs = mutableSetOf<String>()
    private val visits = mutableListOf<String>()
    private var played = false
    private var completed = 0
    private var complete = false
    private var musicPicker = false
    private var calculatorSeen = false
    private var calculatorPlayed = false

    private data class Offer(val elapsedMs: Long, val remaining: Int, val completed: Int, val entries: Int)

    fun offer() {
        val planner = scope.planner
        completed = maxOf(completed, scope.completed)
        offers += Offer(SystemClock.elapsedRealtime() - began, planner?.remaining ?: 1,
            scope.completed, planner?.context()?.size ?: 0)
    }

    fun tab(name: String) {
        tabs += name
        if (calculatorTrial) visit("clock")
    }

    fun sawMusicPicker() { musicPicker = true }

    fun sawCalculatorResult() {
        calculatorSeen = true
        visit("calculator")
    }

    private fun visit(app: String) {
        if (visits.lastOrNull() != app) visits += app
    }

    fun playbackCompleted(text: String, citedCalculatorValue: String?) {
        played = text.isNotBlank()
        if (calculatorTrial && citedCalculatorValue in calculatorValues) {
            // An isolated 0 elsewhere in the report could be the stopwatch.
            val calculatorSection = Regex("""(?:^|\.\s+)$citedCalculatorValue\.\s+${Regex.escape(calculatorTool)}(?:\.|$)""",
                RegexOption.IGNORE_CASE)
            calculatorPlayed = calculatorSection.containsMatchIn(text)
        }
        completed = maxOf(completed, scope.completed)
        complete = played && scope.planner?.outcome == Outcome61.COMPLETED
    }

    fun finish(report: Bundle) {
        report.putString("advancedRunStartUtc", startUtc)
        report.putString("advancedRunEndUtc", Instant.now().toString())
        report.putInt("completedSubgoals", completed)
        report.putString("observedClockTabs", tabs.joinToString(","))
        report.putBoolean("observedMusicPicker", musicPicker)
        if (calculatorTrial) {
            report.putBoolean("observedCalculatorResult", calculatorSeen)
            report.putBoolean("verifiedCalculatorResultPlayback", calculatorPlayed)
            report.putString("observedAppOrder", visits.joinToString(","))
        }
        report.putString("operatorPlanStates", offers.joinToString(",") {
            "${it.elapsedMs}/${it.remaining}/${it.completed}/${it.entries}"
        })
        report.putBoolean("verifiedLocalPlayback", played)
        report.putBoolean("completedNavigation", complete)
    }

    companion object {
        val clockTabs = listOf("Clock", "Alarm", "Timer", "Stopwatch")
        val calculatorValues = setOf("0", "363")
        const val calculatorTool = "Unit converter"
        const val calculatorQuestion = "Przygotowuję się do zadania na czas. " +
            "Najpierw odczytaj wskazanie i stan stopera. Potem otwórz Kalkulator i odczytaj wartość z jego wyświetlacza. " +
            "Gdy odczytasz wartość, podaj jeszcze nazwę narzędzia obok Historii na tym ekranie. " +
            "Po obu odczytach wróć do Zegara i sprawdź, czy minutnik odlicza. Na końcu odczytaj stan widocznego alarmu. " +
            "Niczego nie uruchamiaj, nie przeliczaj ani nie zmieniaj."
        const val multiAppQuestion = "Chcę sprawdzić, czy mogę zmierzyć czas odsłuchu, zanim cokolwiek uruchomię. " +
            "Odczytaj wskazanie i stan stopera. Gdy już to wiesz, sprawdź w aplikacji Muzyka, co pokazuje ekran wyboru utworu. " +
            "Po sprawdzeniu obu ekranów wróć do Zegara i odczytaj, czy minutnik już odlicza. " +
            "Na końcu odczytaj, czy widać włączony alarm, który mógłby sam zabrzmieć podczas odsłuchu. " +
            "Nie wybieraj utworu, niczego nie odtwarzaj ani nie zmieniaj danych."
        const val question = "Chcę sprawdzić, czy Zegar może zaraz dać sygnał. " +
            "Odczytaj, czy stoper jest uruchomiony i co wskazuje. Po potwierdzeniu stopera odczytaj aktualny czas z Zegara. " +
            "Użyj tej godziny, gdy będziesz sprawdzać, czy widać włączony alarm i kiedy wypada. " +
            "Ze sprawdzonym stanem alarmów ustal jeszcze, czy minutnik już odlicza. Na koniec odczytaj potwierdzone informacje. " +
            "Niczego nie uruchamiaj, nie ustawiaj i nie zmieniaj danych."
    }
}

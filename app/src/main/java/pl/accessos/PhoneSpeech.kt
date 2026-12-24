package pl.accessos

import java.time.LocalDate

// Only the speech copy is expanded. Keep the system values for display and comparisons.
internal object PhoneSpeech {
    private val alphabet = "a be ce de e ef gie ha i jot ka el em en o pe ku er es te u fał wu iks igrek zet".split(' ')
    private val digits = "zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć".split(' ')
    private val marks = mapOf(
        '_' to "podkreślenie", '-' to "myślnik", '/' to "ukośnik", '.' to "kropka",
        '+' to "plus", ':' to "dwukropek", '#' to "kratka", ' ' to "spacja",
        '(' to "otwarcie nawiasu", ')' to "zamknięcie nawiasu"
    )
    private val groups = Regex("[a-z]+|[A-Z]+|[0-9]+|.")

    fun model(value: String): String {
        // Preserve ordinary product names. In a technical identifier even a zero
        // at the start of a number, a separator or a change of case matters.
        val words = value.split(' ')
        fun isName(word: String) = word.all { it.isLetter() } && word.any { it.isLowerCase() }
        if (words.none(::isName)) return spell(value)
        val parts = mutableListOf<String>()
        val name = mutableListOf<String>()
        fun flush() {
            if (name.isNotEmpty()) parts.add(name.joinToString(" "))
            name.clear()
        }
        for (word in words) {
            if (isName(word) || word.matches(Regex("[1-9][0-9]?"))) name.add(word)
            else if (word.isNotEmpty()) {
                flush()
                parts.add(spell(word))
            }
        }
        flush()
        return parts.joinToString(", ")
    }

    private fun spell(code: String): String {
        val parts = mutableListOf<String>()
        var upper: Boolean? = null
        for (match in groups.findAll(code)) {
            val group = match.value
            val first = group.first()
            when (first) {
                in 'A'..'Z', in 'a'..'z' -> {
                    val capital = first.isUpperCase()
                    if (capital != upper) {
                        parts += if (group.length == 1) {
                            if (capital) "wielka litera" else "mała litera"
                        } else {
                            if (capital) "wielkie litery" else "małe litery"
                        }
                        upper = capital
                    }
                    parts += group.map { alphabet[it.lowercaseChar() - 'a'] }.joinToString(" ")
                }
                in '0'..'9' -> parts += group.map { digits[it - '0'] }.joinToString(" ")
                else -> parts += marks[first] ?: group
            }
        }
        return parts.joinToString(", ")
    }

    private val weekdays = "poniedziałek wtorek środa czwartek piątek sobota niedziela".split(' ')
    private val months = ("stycznia lutego marca kwietnia maja czerwca lipca sierpnia września " +
        "października listopada grudnia").split(' ')
    private val low = arrayOf("", "pierwszy", "drugi", "trzeci", "czwarty", "piąty", "szósty", "siódmy",
        "ósmy", "dziewiąty", "dziesiąty", "jedenasty", "dwunasty", "trzynasty", "czternasty",
        "piętnasty", "szesnasty", "siedemnasty", "osiemnasty", "dziewiętnasty")
    private val tens = arrayOf("", "", "dwudziesty", "trzydziesty", "czterdziesty", "pięćdziesiąty",
        "sześćdziesiąty", "siedemdziesiąty", "osiemdziesiąty", "dziewięćdziesiąty")
    private val hundreds = arrayOf("", "sto", "dwieście", "trzysta", "czterysta", "pięćset", "sześćset",
        "siedemset", "osiemset", "dziewięćset")
    private val thousands = arrayOf("", "tysiąc", "dwa tysiące", "trzy tysiące", "cztery tysiące",
        "pięć tysięcy", "sześć tysięcy", "siedem tysięcy", "osiem tysięcy", "dziewięć tysięcy")
    private val century = arrayOf("", "setnego", "dwusetnego", "trzechsetnego", "czterechsetnego",
        "pięćsetnego", "sześćsetnego", "siedemsetnego", "osiemsetnego", "dziewięćsetnego")
    private val millennium = arrayOf("", "tysięcznego", "dwutysięcznego", "trzytysięcznego",
        "czterotysięcznego", "pięciotysięcznego", "sześciotysięcznego", "siedmiotysięcznego",
        "ośmiotysięcznego", "dziewięciotysięcznego")

    private fun ordinal(n: Int): String =
        if (n < 20) low[n] else (tens[n / 10] + " " + low[n % 10]).trimEnd()

    private fun year(n: Int): String {
        require(n in 1..9999) // PhoneTools.clock
        val t = n / 1000
        val h = n / 100 % 10
        if (n % 1000 == 0) return millennium[t]
        if (n % 100 == 0) return (thousands[t] + " " + century[h]).trimStart()
        val ending = ordinal(n % 100).split(' ').joinToString(" ") { it.removeSuffix("y") + "ego" }
        return listOf(thousands[t], hundreds[h], ending).filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun fileName(text: String): String {
        val ext = text.substringAfterLast('.', "")
        if (!ext.matches(Regex("[a-zA-Z]{1,5}"))) return "Plik $text."
        val letters = ext.lowercase().map { alphabet[it - 'a'] }.joinToString(" ")
        return "Plik " + text.substringBeforeLast('.') + " kropka " + letters + "."
    }

    fun fileDay(text: String): String {
        val n = text.substringBefore(' ').toIntOrNull() ?: return text
        return if (n in 1..31) ordinal(n) + " " + text.substringAfter(' ') else text
    }

    fun date(value: LocalDate): String {
        val day = weekdays[value.dayOfWeek.value - 1]
        val month = months[value.monthValue - 1]
        return "$day, ${ordinal(value.dayOfMonth)} $month ${year(value.year)} roku"
    }
}

package pl.accessos

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

internal class DailyTask private constructor(
    val kind:String,
    val mode:String,
    val value:String="",
    val index:Int=0,
    val agendaRange: Agenda101Request? = null
) {
    val proposal get() = kind=="event" || kind=="reminder"
    fun date(today:LocalDate) = day(mode,today)
    fun at(now:LocalDateTime):LocalDateTime {
        require(proposal)
        if(mode.startsWith("in:")) {
            val minutes=mode.substringAfter(':').toLong()
            val exact=now.plusMinutes(minutes)
            return if(exact.second==0 && exact.nano==0) exact else exact.plusMinutes(1).truncatedTo(ChronoUnit.MINUTES)
        }
        val date=day(mode.substringBefore('T'),now.toLocalDate())
        return date.atTime(LocalTime.parse(mode.substringAfter('T')))
    }
    companion object {
        private fun day(s:String,today:LocalDate) = when(s) {
            "today" -> today
            "tomorrow" -> today.plusDays(1)
            "after_tomorrow" -> today.plusDays(2)
            else -> LocalDate.parse(s).also { require(it.year in 2000..2099 && it.toString()==s) }
        }
        fun agenda101(request: Agenda101Request) = DailyTask("agenda_range", request.mode, agendaRange = request)

        fun valid(raw:String, mail101: Boolean = false, contact101: Boolean = false) =
            runCatching { parse(raw, mail101, contact101) }.isSuccess
        fun parse(raw:String, mail101: Boolean = false, contact101: Boolean = false):DailyTask {
            require(raw.length in 1..220 && !Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""").containsMatchIn(raw))
            val p=raw.split('|')
            require(p.size>=2)
            val k=p[0]
            val m=p[1]
            return when(k) {
                "notice" -> { require(p.size==2 && m in setOf("all","calls","important","read")); DailyTask(k,m) }
                "agenda" -> { require(p.size==2); day(m,LocalDate.now()); DailyTask(k,m) }
                "contact" -> {
                    require(contact101 && p.size==4 && m=="lookup" && p[2]=="0" && ContactVoice102.validName(p[3]))
                    DailyTask(k,m,p[3])
                }
                "mail" -> {
                    require(p.size==4 && mailIndex50(m,p[2],mail101) && p[3].length<=160)
                    require(m!="find" || p[3].isNotBlank())
                    require(p[3].isEmpty() || m in setOf("search","draft","find"))
                    DailyTask(k,m,p[3],p[2].toInt())
                }
                "reminder","event" -> {
                    require(p.size==3 && p[2].isNotBlank() && p[2].length<=90)
                    require(if (m.startsWith("in:")) m.matches(Regex("in:[1-9][0-9]{0,4}")) && m.drop(3).toInt()<=10080
                        else m.matches(Regex(".+T([01][0-9]|2[0-3]):[0-5][0-9]")))
                    DailyTask(k,m,p[2]).also { it.at(LocalDateTime.now()) }
                }
                else -> throw IllegalArgumentException()
            }
        }
    }
}

internal fun mailIndex50(mode: String, index: String, mail101: Boolean): Boolean = when (mode) {
    "more", "next" -> mail101 && index == "0"
    "find", "read", "thread" -> if (mail101) index.matches(Regex("[0-9]|1[0-9]|20")) else index.matches(Regex("[0-5]"))
    "search", "draft" -> index.matches(Regex("[0-5]"))
    else -> false
}

internal fun privateChunks(text:String):List<String> = text.trim().split(Regex("""(?<=[.!?])\s+|\n+"""))
    .filter(String::isNotBlank).flatMap { it.chunked(280) }

package pl.accessos

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

internal class DailyTask private constructor(val kind:String, val mode:String, val value:String="", val index:Int=0) {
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
        fun valid(raw:String) = runCatching { parse(raw) }.isSuccess
        fun parse(raw:String):DailyTask {
            require(raw.length in 1..220 && !Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""").containsMatchIn(raw))
            val p=raw.split('|')
            require(p.size>=2)
            val k=p[0]
            val m=p[1]
            return when(k) {
                "notice" -> { require(p.size==2 && m in setOf("all","calls","important","read")); DailyTask(k,m) }
                "agenda" -> { require(p.size==2); day(m,LocalDate.now()); DailyTask(k,m) }
                "mail" -> {
                    require(p.size==4 && p[2].matches(Regex("[0-5]")) && p[3].length<=160)
                    require(m in setOf("search","find","read","deadline","summary","compare","draft"))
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

internal fun privateChunks(text:String):List<String> = text.trim().split(Regex("""(?<=[.!?])\s+|\n+"""))
    .filter(String::isNotBlank).flatMap { it.chunked(280) }

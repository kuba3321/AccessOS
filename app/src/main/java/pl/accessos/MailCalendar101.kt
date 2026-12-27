package pl.accessos

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun String.plainLines103()=replace('\r',' ').replace('\n',' ').replace('\t',' ')

internal class PrintedInterval101(val from:String,val to:String,val printed:String="")
internal class MailDate101(val day:LocalDate, val quote:String,val interval:PrintedInterval101?,val literal:String="") {
    fun request(zone:ZoneId):Agenda101Request? {
        val slot=interval ?: return null
        return runCatching {
            Agenda101Request.parse("conflict",day.toString(),day.toString(),slot.from,slot.to).also { it.window(zone) }
        }.getOrNull()
    }
}
internal class ReadingHit101(val quote:String,val context:()->String?)
internal class MailFragment101(
    private val source:String, private val body:String, private val offset:Int,
    val page:Int?=null, val count:Int=0, val scan:Boolean=false, private val atEnd:Boolean=false,
    val gmailDraft:Boolean=false, val current:()->Boolean
) {
    companion object {
        fun page(number:Int,count:Int,raw:String,scan:Boolean,current:()->Boolean):MailFragment101 {
            require(number in 1..count && count<=500 && raw.length<=12000)
            val warning=if(scan)" Tekst ze skanu. Może zawierać błędy." else ""
            return MailFragment101("Strona $number z $count.$warning",raw,0,number,count,scan,number==count,current=current)
        }
        fun validPhrase(query:String)=query.trim().length in 1..160 && query.none(Char::isISOControl)
        private val pl=Locale.forLanguageTag("pl")
        val dateFormat:DateTimeFormatter=DateTimeFormatter.ofPattern("d MMMM uuuu",pl)
        private val months=(1..12).associateBy { LocalDate.of(2026,it,1).format(DateTimeFormatter.ofPattern("MMMM",pl)) }
        // A literal, adjacent clock pair can be offered for review. No NLP,
        // guessed end, cross-page joins, automatic actions or commands.
        private val pair=Regex("""(?:,?[ \u00a0]{1,3})([01]\d:[0-5]\d|2[0-3]:[0-5]\d)[ \u00a0]?[-–—][ \u00a0]?([01]\d:[0-5]\d|2[0-3]:[0-5]\d)(?=\z|[.?!](?:\s|\z))""")
        // A complete, contiguous, printed range is only a candidate. Hints
        // without an end, across paragraphs or with a time zone stay manual.
        private val fromTo=Regex("""(?:[ \u00a0]{1,3}(?:roku|r\.))?,?[ \u00a0]{1,3}od[ \u00a0]{1,3}(?:godz\.[ \u00a0]{1,3})?([01]\d:[0-5]\d|2[0-3]:[0-5]\d)[ \u00a0]{1,3}do[ \u00a0]{1,3}([01]\d:[0-5]\d|2[0-3]:[0-5]\d)(?=\z|[.?!](?:\s|\z))""",RegexOption.IGNORE_CASE)
        private fun interval(text:String,after:Int,atEnd:Boolean):PrintedInterval101? {
            val found=pair.matchAt(text,after) ?: fromTo.matchAt(text,after) ?: return null
            if(!atEnd && found.range.last==text.lastIndex)return null
            val (from,to)=found.destructured
            return PrintedInterval101(from,to,found.value).takeIf { from<to }
        }
        private val dates=Regex("""(?<![\p{L}\p{N}_/-])(?:20\d\d-\d\d-\d\d|\d{1,2}\.\d{1,2}\.20\d\d|\d{1,2} \p{L}{4,12} 20\d\d)(?![\p{L}\p{N}_/-]|\.\d)""")
        private fun day(value:String):LocalDate? = runCatching {
            if ('-' in value) LocalDate.parse(value) else {
                val (day,month,year) = value.split('.',' ')
                LocalDate.of(year.toInt(),month.toIntOrNull() ?: months.getValue(month.lowercase(pl)),day.toInt())
            }
        }.getOrNull()
    }

    private val origin=if(page==null)"Gmail" else "PDF"
    val location="Źródło. $origin. $source"
    val dateSource=if(gmailDraft)"ze szkicu" else if(page==null)"z tej części wiadomości" else "ze strony $page"
    val hasText=body.isNotBlank()

    // A snapshot is limited to this open document page or this part of a message.
    fun passage103():String? = body.takeIf { current() }
    fun complete103() = if(page!=null)count==1 && offset==0 && atEnd else offset==0 && atEnd

    fun review102(mode:String,question:String,targets:Set<String> = emptySet()):MailReading102? =
        if(page!=null || scan)null else MailReading102.prepare(mode,question,body,location,offset,current,gmailDraft,targets)

    // Separate one-off consent for a synthetic, text-only fragment.
    // Replace line breaks one for one, preserving UTF-16 offsets for citations.
    fun reviewDocument103(question:String,targets:Set<String>):MailReading102? {
        if(page==null || scan)return null
        return MailReading102.prepare("question",question,body.plainLines103(),location,offset,current,false,targets,true)
    }

    fun question(text:String)=ReadingQuestion101.create(text,body,current,::quote)

    private fun quote(at:Int, length:Int, margin:Int=55):String {
        val start = (at - margin).coerceAtLeast(0)
        val end = (at + length + margin).coerceAtMost(body.length)
        val text = body.substring(start,end).dropWhile(Char::isLowSurrogate).dropLastWhile(Char::isHighSurrogate)
        // A trailing OCR newline before an added period produces a silent TTS clip.
        val excerpt=text.trimEnd()
        val endMark=if (excerpt.lastOrNull() in listOf('.', '!', '?')) "" else "."
        return "$location Znak "+(offset+at+1)+". Cytat. $excerpt$endMark Koniec cytatu."
    }

    fun dates(first:Int=0) = if(scan)emptyList() else findDates(first)
    fun onlySlot103()=dates().singleOrNull()?.takeIf {
        val at=body.indexOf(it.literal)
        it.interval!=null && it.literal.isNotBlank() && at>=0 &&
            body.lastIndexOf(it.literal)==at && ReadingQuestion101.boundary(body,at,at+it.literal.length)
    }

    fun scanDates(first:Int=0) = if(scan)findDates(first) else emptyList()

    private fun findDates(first:Int):List<MailDate101> {
        if (!current() || first !in 0..body.length) return emptyList()
        return dates.findAll(body).mapNotNull { match ->
            if (match.range.first==0 && (offset>0 || (page ?: 1)>1) ||
                match.range.last==body.lastIndex && !atEnd) return@mapNotNull null
            day(match.value)?.let { it to match }
        }.drop(first).take(9).map { (date,match) ->
            val slot=interval(body,match.range.last+1,atEnd)
            MailDate101(date,quote(match.range.first,match.value.length),slot,match.value+slot?.printed.orEmpty())
        }.toList()
    }

    fun hits(query:String,first:Int=0,wholeWord:Boolean=false):List<ReadingHit101> {
        if (!current() || !validPhrase(query) || first !in 0..body.length) return emptyList()
        val phrase=query.trim()
        val matches=mutableListOf<ReadingHit101>()
        var start=0
        var skip=first
        while (matches.size < 4) {
            val at=body.indexOf(phrase,start,ignoreCase=true)
            if (at<0) break
            start=at+phrase.length
            if(wholeWord && !ReadingQuestion101.boundary(body,at,start))continue
            if(skip>0){skip--;continue}
            matches += ReadingHit101(quote(at,phrase.length)) {
                if (current()) quote(at,phrase.length,420) else null
            }
        }
        return matches
    }

    fun lookup(query:String,first:Int=0,wholeWord:Boolean=false):String? {
        if (!current()) return null
        if (!validPhrase(query)) return "Wpisz fragment tekstu do znalezienia."
        val matches=hits(query,first,wholeWord)
        if (matches.isEmpty()) return "$location Brak tej frazy w odczytywanym fragmencie."
        val tail=if(matches.size>3)" Są dalsze trafienia." else ""
        return matches.take(3).mapIndexed { i,hit -> (first+i+1).toString()+". "+hit.quote }.joinToString(" ","Trafienia. ",tail)
    }

    fun conflict(index:Int,zone:ZoneId,now:Long,first:Int=0):MailCalendar101? {
        val token=dates(first).take(8).getOrNull(index) ?: return null
        return token.request(zone)?.let { MailCalendar101(it,zone,now,current) }
    }

    fun prepare(index:Int,from:String,to:String,zone:ZoneId,now:Long,first:Int=0):MailCalendar101? {
        val date=dates(first).take(8).getOrNull(index)?.day?.toString() ?: return null
        return runCatching {
            val request=Agenda101Request.parse("free",date,date,from,to)
            request.window(zone)
            MailCalendar101(request,zone,now,current)
        }.getOrNull()
    }

    fun reviewScanDate(index:Int,zone:ZoneId,now:Long,first:Int=0):PdfTerm102? {
        val candidate=scanDates(first).take(8).getOrNull(index) ?: return null
        return PdfTerm102(candidate,zone,now,current)
    }
}

internal class MailCalendar101(
    private val request:Agenda101Request, private val zone:ZoneId, now:Long,
    private val current:()->Boolean, verifiedScan:Boolean=false
) {
    private val gate=Readback100(request,now)
    val conflict=request.mode=="conflict"
    val notice=(if(verifiedScan)"Termin przepisany po sprawdzeniu skanu. " else "")+
        (if(conflict)"Godziny z tekstu. Sprawdź, czy termin jest aktualny. Sprawdzę kolizję " else "Sprawdzę wolne godziny ")+
        request.startDate.format(MailFragment101.dateFormat)+
        " od "+request.startTime+" do "+request.endTime+", w strefie telefonu "+zone.id+
        ". Odczytam dostępność z widocznych kalendarzy na telefonie. Nie odczytam tytułów. Niczego nie zapiszę."
    fun played(ok:Boolean) = gate.played(ok && current())
    fun consume(zone:ZoneId,now:Long,allowed:Boolean):Agenda101Request? =
        request.takeIf { gate.consume(request,now) && allowed && zone==this.zone && current() }
}

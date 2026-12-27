package pl.accessos

import android.content.Context
import java.time.ZoneId

// Only capabilities backed by an on-device citation verifier may consume a passage.
internal val readingLabels103 = mapOf(
    "agenda" to "Sprawdź termin z cytatu w kalendarzu",
    ContactVoice102.TOOL to "Sprawdź osobę z cytatu w kontaktach"
)

// An installed tool is only an upper bound. Re-discover the local intersection
// on every transition. No query or account data enters the tool catalogue.
internal fun IntegrationHub50.targets103(context:Context,profile:MilaProfile?,remote:Boolean):Set<String> = buildSet {
    if(!context.dailyUnlocked() || !Handoff91.blocked)return@buildSet
    if(remote && (profile?.offers103!=true || !profile.identity90.current || !profile.integrations100))return@buildSet
    if(Day48.agendaSourceCurrent(context,ZoneId.systemDefault()))add("agenda")
    if(Contact101.enabled(context) && (!remote || ContactVoice102.offered(context,profile)))add(ContactVoice102.TOOL)
}

internal fun Task50.link103(part:MailFragment101,now:Long,live:()->Boolean):ReadingUse103? {
    if(part.scan || !live())return null // a scan requires manual re-entry and the existing PDF gate
    val text=part.passage103() ?: return null
    val source=Source103(part.location,java.util.UUID.randomUUID().toString(),now,now+900_000L,
        Quality103.CITED,part.complete103()){live() && part.current()}
    val readers=offered.intersect(readingLabels103.keys)
    if(readers.isEmpty())return null
    return ReadingUse103(this,part,results.issue(source,Passage103,text,readers))
}

/** Only the currently selected fragment can supply a citation. Switching
 * between manual and quoted selection keeps its original expiry and grants. */
internal class ReadingSelection177(private val task:Task50,initial:MailFragment101,private val live:()->Boolean) {
    private var bound:ReadingUse103?=null
    @Volatile var excerpt=initial
        set(value) {
            if(field===value)return
            field=value
            bound?.release()
            bound=null
        }

    fun link(now:Long):ReadingUse103? {
        val existing=bound
        if(existing!=null) {
            if(existing.current(now))return existing
            existing.release()
            bound=null
            return null
        }
        val selected=excerpt
        return task.link103(selected,now){live() && excerpt===selected}.also { bound=it }
    }
}

internal class ReadingUse103(private val task:Task50,private val part:MailFragment101,private val input:Ref103) {
    private var lastInterval:Ref103?=null
    fun current(now:Long)=task.results.current(input,now)
    fun release() {
        task.results.releasePassage(input)
        lastInterval=null
    }

    fun fromQuote(tool:String,literal:String,now:Long):Ref103? {
        val text=task.results.peek(input,Passage103,tool,now) ?: return null
        val at=text.indexOf(literal)
        if(literal.isBlank() || at<0 || text.lastIndexOf(literal)!=at ||
            !ReadingQuestion101.boundary(text,at,at+literal.length))return null
        return when(tool) {
            "agenda" -> verifiedInterval(literal,now,null)
            ContactVoice102.TOOL -> if(ContactVoice102.validName(literal) && task.contactSession102?.current==true)
                task.results.derive(input,Person103,literal,tool,now) else null
            else -> null
        }
    }
    fun date(selected:MailDate101,now:Long):Ref103? = verifiedInterval(selected.literal,now,selected)

    // Manual selections and model suggestions must match the same original passage.
    // Reconstruct rather than trusting caller-supplied hours under a valid quote.
    private fun verifiedInterval(literal:String,now:Long,selected:MailDate101?):Ref103? {
        val text=task.results.peek(input,Passage103,"agenda",now) ?: return null
        if(literal.isBlank() || literal !in text)return null
        fun matches(date:MailDate101)=date.literal==literal && date.interval!=null &&
            (selected==null || selected.interval!=null && date.quote==selected.quote && date.day==selected.day &&
                date.interval.from==selected.interval.from && date.interval.to==selected.interval.to)
        lastInterval?.let { ref ->
            val date=task.results.peek(ref,Interval103,"agenda",now) ?: return null
            if(matches(date))return ref
        }
        var start=0
        do {
            val dates=part.dates(start)
            val date=dates.firstOrNull(::matches)
            if(date!=null){
                return task.results.derive(input,Interval103,date,"agenda",now).also { lastInterval=it }
            }
            start+=9
        } while(dates.size==9 && start<=text.length)
        return null
    }
}

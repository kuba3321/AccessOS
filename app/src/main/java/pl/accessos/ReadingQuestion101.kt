package pl.accessos

/** Main-thread, one local utterance. While the recorder is open the ticket
 * allows capture but is deliberately not yet ready for private speech. */
internal class ReadingDictation101(
    private val audio:Privacy91,private val ticket:Handoff91.Ticket,
    private val current:()->Boolean
) {
    private var active=true
    fun listening()=active && audio.localAllowed(ticket) && current()
    fun cancel(){active=false}
    fun finish(heard:Heard):String? {
        val allowed=listening() && audio.ready(ticket)
        cancel()
        return if(allowed)(heard as? Heard.Words)?.text?.trim() else null
    }
}

/** Local, literal concordance. No term ranking, intent inference, prompt
 * construction, persistence or transport. A candidate answer can only be an
 * extract from this question's source. It is never a command or permission. */
internal class ReadingQuestion101 private constructor(
    private val question:String, private val body:String,private val current:()->Boolean,
    private val cite:(Int,Int,Int)->String
) {
    val reference:String=java.util.UUID.randomUUID().toString()

    companion object {
        private val token=Regex("""[\p{L}\p{N}][\p{L}\p{M}\p{N}]*""")
        private val unsafe=Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""")
        fun create(text:String,body:String,current:()->Boolean,cite:(Int,Int,Int)->String):ReadingQuestion101? {
            val value=text.trim()
            if(!current() || body.isBlank() || body.length>12000 || value.length !in 1..160 ||
                unsafe.containsMatchIn(text) || !token.containsMatchIn(value) || milaStop(value) ||
                VoicePrivacy96.secret(value))return null
            return ReadingQuestion101(value,body,current,cite)
        }
        private fun word(c:Char)=c.isLetterOrDigit() || c.category==CharCategory.NON_SPACING_MARK
        fun boundary(text:String,at:Int,end:Int)=
            (at==0 || !word(text[at-1])) && (end==text.length || !word(text[end]))
    }

    private fun matches(start:Int,extract:String)=extract.length in 1..420 && extract.isNotBlank() &&
        start in 0..(body.length-extract.length) && body.startsWith(extract,start) &&
        !extract.first().isLowSurrogate() && !extract.last().isHighSurrogate() &&
        boundary(body,start,start+extract.length)

    /** Proposed UTF-16 start is relative to the displayed page / message part.
     * Only render exact source text bounded by punctuation or the source edge.
     * This checks attribution, not semantic relevance or truth. */
    fun verify(id:String,start:Int,extract:String):String? {
        if(id!=reference || !current() || !matches(start,extract) || extract!=extract.trim())return null
        val end=start+extract.length
        if(start>0 && (!body[start-1].isWhitespace() ||
            body.take(start).trimEnd().lastOrNull()?.let { it !in ".?!" }==true))return null
        if(end<body.length && (extract.last() !in ".?!" || !body[end].isWhitespace()))return null
        return cite(start,extract.length,0).takeIf { current() }
    }

    fun words():List<String> {
        if(!current())return emptyList()
        val wanted=token.findAll(question).map { it.value }.distinctBy { it.lowercase() }.toList()
        val remaining=wanted.mapTo(mutableSetOf()) { it.lowercase() }
        val present=mutableSetOf<String>()
        for(match in token.findAll(body)){
            val key=match.value.lowercase()
            if(key in remaining && matches(match.range.first,match.value)){
                remaining.remove(key)
                present+=key
            }
            if(remaining.isEmpty())break
        }
        return if(current())wanted.filter { it.lowercase() in present } else emptyList()
    }
}

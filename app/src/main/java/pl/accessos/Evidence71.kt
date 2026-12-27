package pl.accessos

import java.text.Normalizer

internal class Space71(val total:Long,val free:Long) {
    init { require(total>0 && free in 0L..total) }
    val used get()=total-free
}

internal enum class Use71 { ARITHMETIC, REFERENCE }
internal enum class SourceStatus71 { FOUND, MISSING, CONFLICT, EXPIRED }

/** Built by a registered local adapter. A model never chooses origin, lifetime or consumer. */
internal class EvidenceSource71<T:Any>(
    private val source:String, private val revision:String, allowed:Set<Use71>,
    private val ttl:Long, private val now:()->Long,
    private val retrieve:(String)->List<T>
) {
    private val consumers = allowed.toSet()
    init { require(source.isNotBlank() && revision.isNotBlank() && ttl>0 && consumers.size==1) }
    fun lookup(fragment:String):Evidence71<T> {
        require(fragment.isNotBlank())
        val at=now()
        val values=retrieve(fragment).distinct()
        return Evidence71(source,fragment,revision,at,Math.addExact(at,ttl),consumers.single(),values)
    }
}

// A reference can inform a decision. It cannot authorize or prove an action.
internal class Evidence71<T:Any>(
    val sourceId:String, val fragmentId:String, val revision:String, val observedAt:Long, val validUntil:Long,
    private val consumer:Use71, values:List<T>
) {
    private val single=values.singleOrNull()
    private val missing=values.isEmpty()
    fun status(now:Long) = when {
        now !in observedAt until validUntil -> SourceStatus71.EXPIRED
        missing -> SourceStatus71.MISSING
        single==null -> SourceStatus71.CONFLICT
        else -> SourceStatus71.FOUND
    }
    fun forUse(use:Use71,now:Long):T? = single?.takeIf { use==consumer && status(now)==SourceStatus71.FOUND }
}

// Full payloads stay local. The wire sees only the authorised projection of
// an individual reference. Type, freshness and permissions are independent.
internal enum class Quality103 { STRUCTURAL, CITED, OCR, OBSERVED }
internal class Source103(val origin:String,val revision:String,val observed:Long,val until:Long,
                         val quality:Quality103,val complete:Boolean,val current:()->Boolean) {
    init { require(origin.isNotBlank() && revision.isNotBlank() && observed < until) }
    fun valid(now:Long)=now in observed until until && current()
}
internal sealed class Kind103<T:Any>
internal object Person103:Kind103<String>()
internal object Interval103:Kind103<MailDate101>()
internal object Passage103:Kind103<String>()
internal object Spoken103:Kind103<String>()
internal class Ref103 internal constructor(val taskId:String,val source:Source103)

internal class Results103(private val id:String,private val ceiling:Set<String>) {
    private class Entry<T:Any>(val type:Kind103<T>,val payload:T,val consumers:Set<String>)
    private val entries=mutableMapOf<Ref103,Entry<*>>()
    private var stopped=false

    @Synchronized fun <T:Any> issue(source:Source103,type:Kind103<T>,value:T,uses:Set<String>):Ref103 {
        check(!stopped && uses.isNotEmpty() && ceiling.containsAll(uses))
        val ref=Ref103(id,source)
        entries[ref]=Entry(type,value,uses.toSet())
        return ref
    }

    // The local permission check can itself revoke the task or switch
    // passages. Recheck membership after it returns, even on this thread.
    @Synchronized fun current(ref:Ref103,at:Long):Boolean {
        if(stopped || ref.taskId!=id || ref !in entries)return false
        val valid=try { ref.source.valid(at) } catch (_:RuntimeException) { false }
        return valid && !stopped && ref in entries
    }

    @Synchronized fun releasePassage(ref:Ref103) {
        if(entries[ref]?.type!==Passage103)return
        // A person, interval and local spoken answer carry the exact same
        // source object. Do not match by display name or discard unrelated work.
        entries.keys.removeAll { it.source===ref.source }
    }

    // A delayed local result cannot recreate a retired passage or broaden
    // its consumers. Bind it under the same lock as the last source check.
    @Synchronized fun <T:Any> derive(parent:Ref103,type:Kind103<T>,value:T,use:String,at:Long):Ref103? {
        val entry=entries[parent] ?: return null
        if(use !in entry.consumers || !current(parent,at))return null
        return issue(parent.source,type,value,setOf(use))
    }

    @Suppress("UNCHECKED_CAST") // dispatch on the exact sealed key issued with T
    @Synchronized fun <T:Any> peek(ref:Ref103,type:Kind103<T>,use:String,at:Long):T? {
        val entry=entries[ref] ?: return null
        if(type!==entry.type || use !in entry.consumers || !current(ref,at))return null
        return entry.payload as T
    }
    @Synchronized fun stop() { stopped=true; entries.clear() }
}

internal object Guard71 {
    private val sensitive=Regex("""\b(?:kod|pin\b|hasl|otp\b|token|sekret|cyfr|uwierzytel|logow|odblok|weryfikac|autoryzac|kart|pesel|cvv|cvc|rachun|przelew|platno|blik)""")
    private val consent=Regex("""\b(?:potwierd|zgod[ae]|zatwierd)""")
    private val sequence=Regex("""(?:\d[\s-]*){4,}""")
    fun safe(text:String,answer:Boolean=false)=checkText(text,answer,control=false)
    // The operator may interpret consent language, never read it as evidence.
    fun safeControl(text:String)=checkText(text,false,control=true)
    private fun checkText(text:String,answer:Boolean,control:Boolean):Boolean {
        val folded=Normalizer.normalize(text,Normalizer.Form.NFKD).replace(Regex("""\p{M}"""),"")
            .lowercase().replace('ł','l')
        return !Guard60.privateText(text) && !sensitive.containsMatchIn(folded) &&
            (control || !consent.containsMatchIn(folded)) &&
            (!answer || !sequence.containsMatchIn(folded))
    }
}

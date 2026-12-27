package pl.accessos

/** Main thread only. No recipient, outgoing intent, persistent storage or tool access. */
internal class MailReply102 private constructor(
    private val source:MailFragment101, private val lease:Epoch90.Lease, seed:String
) {
    companion object {
        private fun safe(s:String)=contactText101(s,CONTACT_BODY_LIMIT101,multiline=true) &&
            !VoicePrivacy96.secret(s.replace('\n',' '))

        fun start(part:MailFragment101,session:Epoch90.Lease,seed:String=""):MailReply102? {
            if(part.gmailDraft || part.page!=null || part.scan || !part.hasText || !session.current || !part.current() || !safe(seed))return null
            return MailReply102(part,session,seed)
        }
    }

    var version=0L
        private set
    private var value:String?=seed
    private var previous:String?=null
    private var last:ContactDraftEdit101?=null

    fun discard() {
        value=null
        previous=null
        last=null
        version++
    }

    fun text():String? {
        if(value!=null && (!lease.current || !source.current()))discard()
        return value
    }

    fun canReplace()=text()!=null && last!=null
    fun canUndo()=text()!=null && previous!=null

    // The IME only edits a blank buffer. Never give it the old message or draft.
    fun typed(expected: Long, entry: String, append: Boolean): Boolean {
        val old=text() ?: return false
        if(entry.isBlank() || !safe(entry))return false
        return edit(expected,if(append && old.isNotBlank())old+" "+entry else entry)
    }

    fun edit(expected:Long,replacement:String):Boolean {
        val before=text() ?: return false
        if(expected!=version || replacement==before || !safe(replacement))return false
        previous=before
        value=replacement
        last=null
        version++
        return true
    }

    fun dictate(expected:Long,phrase:String,replace:Boolean):Boolean {
        val before=text() ?: return false
        if(expected!=version || milaStop(phrase) || replace && last==null)return false
        val change=contactDraftEdit101(before,phrase,if(replace)last else null) ?: return false
        if(!edit(expected,change.after))return false
        last=change
        return true
    }

    fun undo():Boolean {
        if(!canUndo())return false
        value=previous
        previous=null
        last=null
        version++
        return true
    }

    class Readback(val text:String,val current:()->Boolean)
    fun readback():Readback? {
        val body=text()?.takeIf { it.isNotBlank() } ?: return null
        val expected=version
        return Readback(source.location+" Początek szkicu. "+body+" Koniec szkicu. Niczego nie wysłałam.") {
            expected==version && text()!=null
        }
    }
}

package pl.accessos

/** Transport capability is not user consent. Both are checked again on dispatch. */
internal enum class ReaderCheck102 { READY, RETRY, DENY }

internal object Wire100 {
    const val GMAIL = "gmail_mcp"
    fun ready(session:Epoch90.Lease, allowed:()->Boolean, preflight:()->Boolean) =
        probe(session,allowed,preflight=preflight)==ReaderCheck102.READY

    fun probe(session:Epoch90.Lease, allowed:()->Boolean, network:()->Boolean={true},
              preflight:()->Boolean):ReaderCheck102 {
        fun live()=session.current && runCatching(allowed).getOrDefault(false)
        if(!live())return ReaderCheck102.DENY
        // Network availability can short-circuit an offline wait, never grant access.
        val online=runCatching(network).getOrElse { return ReaderCheck102.DENY }
        if(!live())return ReaderCheck102.DENY
        if(!online)return ReaderCheck102.RETRY
        val check=runCatching(preflight)
        if(!live())return ReaderCheck102.DENY
        if(check.getOrNull()==true)return ReaderCheck102.READY
        return when(check.exceptionOrNull()){
            is java.net.SocketTimeoutException, is java.net.UnknownHostException, is java.net.ConnectException ->
                ReaderCheck102.RETRY
            else -> ReaderCheck102.DENY
        }
    }
    // A cached bookmark carries a position, never a new right to hear mail.
    fun replay(mail:Epoch90.Lease?, current:()->Boolean, preflight:()->Boolean):Boolean =
        if (mail == null) current() else ready(mail,current,preflight)

    fun accepts(scope:Access96, compatible:Boolean, header:String?, access:String?) =
        scope==Access96.READER && scope.accepts(access,compatible) && header=="100"
}

// Model and provider output have no API to issue commands, accept a prompt,
// grant a capability or create history. Hold data only for its local consumer.
internal enum class Origin100 { MAIL, ATTACHMENT, DOCUMENT, NOTIFICATION, SCREEN, MCP, CALENDAR, CONTACT }
internal class LocalResult100(
    private val source:Origin100, private val body:String, private val current:()->Boolean
) {
    fun forLocalReading():String {
        check(current())
        val boundary=when(source) {
            Origin100.MAIL -> "Odczyt z poczty."
            Origin100.DOCUMENT, Origin100.ATTACHMENT -> "Treść dokumentu."
            Origin100.NOTIFICATION -> "Odczyt powiadomień."
            Origin100.SCREEN -> "Treść na ekranie."
            Origin100.MCP -> "Treść z usługi."
            Origin100.CALENDAR -> "Odczyt kalendarza."
            Origin100.CONTACT -> "Odczyt kontaktów."
        }
        return "$boundary $body"
    }
    override fun toString()="[dane lokalne]"
}

/** Only the first full completion may arm a decision. A mismatch burns it. */
internal class Readback100<T:Any>(private val revision:T, private val issued:Long) {
    private var complete:Boolean?=null
    private var used=false
    @Synchronized fun played(ok:Boolean):Boolean {
        if(complete!=null || used)return false
        complete=ok
        return ok
    }
    @Synchronized fun consume(current:T, now:Long):Boolean {
        if(used)return false
        used=true
        return complete==true && current==revision && now>=issued && now-issued<120_000L
    }
}

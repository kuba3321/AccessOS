package pl.accessos

import android.app.KeyguardManager
import android.content.Context
import android.os.CancellationSignal
import java.time.ZoneId

internal fun Context.dailyUnlocked() = getSystemService(KeyguardManager::class.java)?.let {
    !it.isKeyguardLocked && !it.isDeviceLocked
} == true

// Never persist the access token, mailbox rows, or voice activation for the mailbox.
internal object DailyAccess {
    val google100=GoogleAccount100()
    @Volatile private var approved100:GoogleLease100?=null
    @Volatile private var allowed100=false
    fun bound100()=approved100!=null
    fun voice100()=allowed100 && approved100?.valid()==true
    fun voice100(enabled:Boolean) {
        if(!enabled) Identity90.stopWork()
        allowed100=enabled && approved100?.valid()==true
    }
    fun attach100(value:GoogleLease100):Boolean {
        if(google100.lease()!==value || !value.valid() || approved100!=null)return false
        mailEpoch.advance()
        clearReader()
        allowed100=false
        approved100=value
        val stamp=lease()
        value.onRevoke { expire.post { if(stamp.current)expireMail() } }
        expire.postDelayed({ if(stamp.current)expireMail() },GoogleLease100.LIFETIME)
        return value.valid()
    }
    private val mailEpoch=Epoch90()
    fun lease()=mailEpoch.now()
    private val expire=android.os.Handler(android.os.Looper.getMainLooper())
    private var reader:Mail48?=null
    // Check Reader remotely before each mailbox operation, and again after
    // a human decision. Never include a query, Google identifier or Google token.
    fun ready100(c:Context, session:Epoch90.Lease) = checkReader102(c,session)==ReaderCheck102.READY
    private fun checkReader102(c:Context,session:Epoch90.Lease) = Wire100.probe(session, {
        c.dailyUnlocked() && Handoff91.blocked
    },network={
        c.getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork!=null
    }) {
        val profile=checkNotNull(MilaVault.read(c))
        profile.integrations100 && profile.identity90.current && MilaClient(profile).currentReader100(session)
    }
    fun currentReader100(c:Context)=checkPlayback102(c,lease(),false)==ReaderCheck102.READY
    fun checkPlayback102(c:Context,session:Epoch90.Lease,retainDraft:Boolean):ReaderCheck102 {
        val account=approved100 ?: return ReaderCheck102.DENY
        fun current()=session.current && approved100===account && account.valid() && c.dailyUnlocked() && Handoff91.blocked
        if(!current())return ReaderCheck102.DENY
        val result=checkReader102(c,session)
        if(result==ReaderCheck102.DENY || result==ReaderCheck102.RETRY && !retainDraft)account.revoke()
        return if(current())result else ReaderCheck102.DENY
    }
    fun connected()=approved100?.valid()==true
    private val observers=mutableSetOf<()->Unit>()
    fun watch(callback:()->Unit) { observers.add(callback) }
    fun forget(callback:()->Unit) { observers.remove(callback) }
    private fun expireMail() {
        disconnect()
        observers.toList().forEach { it() }
        LiveSetup.closeLive?.invoke()
    }
    fun disconnect() {
        mailEpoch.advance()
        approved100=null
        allowed100=false
        google100.disconnect()
        expire.removeCallbacksAndMessages(null)
        clearReader()
    }
    private var revokeReader:(()->Unit)?=null
    fun clearReader() {
        reader?.cancel()
        reader=null
        revokeReader?.let { approved100?.forget(it) }
        revokeReader=null
    }
    fun mailbox():Mail48? {
        if(!connected()){ disconnect();return null }
        val account=approved100 ?: return null
        if(!account.valid())return null
        return reader ?: Mail48(GmailSource100(account,
            approve={ prompt -> ApprovalPort100.ask(prompt) },
            onRefused={ account.revoke() }), refresh=true).also { box ->
            reader=box
            val cancel={ box.cancel() }
            revokeReader=cancel
            account.onRevoke(cancel)
        }
    }
    fun allowsVoice(c:Context)=MilaVault.permissions(c,"access48").getBoolean("daily",false)
    fun setVoice(c:Context,allowed:Boolean) {
        if(!allowed)voice100(false)
        MilaVault.permissions(c,"access48").edit().putBoolean("daily",allowed).apply()
    }
}

internal fun readDaily(
    c: Context,
    task: DailyTask,
    mail: Mail48?,
    signal: CancellationSignal? = null,
    agendaZone: ZoneId = ZoneId.systemDefault(),
    noticeWindow: NoticeWindow101? = null,
    contactAllowed: (() -> Boolean)? = null
): LocalResult100 {
    val session=Identity90.lease()
    val stamp=if(task.kind=="mail")DailyAccess.lease() else null
    var agendaVerified = false
    fun current()=session.current && stamp?.current!=false && (stamp==null || DailyAccess.connected()) &&
        Handoff91.blocked && Policy93.read(true,c.dailyUnlocked())==Risk93.R1 && signal?.isCanceled!=true &&
        (!agendaVerified || Day48.agendaSourceCurrent(c, agendaZone))
    check(current())
    if (task.kind=="contact") {
        val allowed=checkNotNull(contactAllowed)
        check(allowed())
        return Contact101.lookup(c,task.value,signal) { current() && allowed() }
    }
    val source=when(task.kind) {
        "mail" -> Origin100.MAIL
        "agenda", "agenda_range" -> Origin100.CALENDAR
        "notice" -> Origin100.NOTIFICATION
        else -> error("Only local reads are allowed")
    }
    if(task.kind=="mail"){
        check(DailyAccess.currentReader100(c) && current())
    }
    val raw=when(task.kind){
        "mail" -> mail?.ask(task.mode,task.value,task.index) ?: "W Moich sprawach połącz testowy Gmail."
        "agenda" -> Day48.agenda(c,task.date(java.time.LocalDate.now()))
        "agenda_range" -> Day48.agendaRange(c, checkNotNull(task.agendaRange), signal, agendaZone) {
            agendaVerified = true
        }
        "notice" -> if (noticeWindow == null) Day48.notifications(c,task.mode)
            else Day48.notifications(c,task.mode,noticeWindow)
        else -> error("Unknown source")
    }
    return LocalResult100(source,raw,::current)
}

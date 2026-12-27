package pl.accessos

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

internal class MemoryAccess81(val revision:String,val generation:Long,val lookupOnly:Boolean,val selection:Selection93?=null){
    private val lease90=Identity90.lease()
    fun valid()=lease90.current && generation==Memory80.epoch &&
        selection?.current(SystemClock.elapsedRealtime(),System.currentTimeMillis())!=false
    fun valid(s:Snapshot80)=valid() && s.personal && s.revision==revision
}

private fun <T> Handoff81<T>.post(value:T):String {
    val token=issue(value,SystemClock.elapsedRealtime())
    Handler(Looper.getMainLooper()).postDelayed({ discard(token) },30000)
    return token
}

internal object MemoryLaunch81 {
    private val pending=Handoff81<MemoryAccess81>()
    fun selected(c:MemoryActivity80,state:Snapshot80,choice:Selection93,profile:MilaProfile):Intent {
        require(c.dailyUnlocked() && profile.identity90.current && profile.context93 && state.personal)
        val access=MemoryAccess81(state.revision,Memory80.epoch,false,choice)
        require(access.valid())
        return Intent(c,MilaFrontActivity::class.java).putExtra("request81",pending.post(access))
    }
    fun offer(context:MemoryActivity80,ui:MemoryForm80,state:Snapshot80,close:()->Unit) {
        val session=Identity90.lease()
        val generation=Memory80.epoch
        val profile=runCatching { MilaVault.read(context) }.getOrNull()
        if(profile?.supports81!=true || !profile.orchestration71 || !profile.selectiveContext){
            ui.label("Polecenia o pamięci przez internet wymagają zgodnego serwera i nowego parowania. Lokalne wyszukiwanie i dyktowanie są dostępne.")
            return
        }
        ui.label("Polecenia przez internet",true)
        ui.label("Pytania i informację o użyciu pamięci otrzyma ${profile.processor.display}. "+
            "Wynik odczytam na telefonie po wyłączeniu mikrofonu. Nie podawaj sekretów.")
        fun launch(lookupOnly:Boolean) {
            val access=MemoryAccess81(state.revision,generation,lookupOnly)
            if(!session.current || !context.dailyUnlocked() || !access.valid())return close()
            val token=pending.post(access)
            context.startActivity(Intent(context,MilaFrontActivity::class.java).putExtra("request81",token))
            close()
        }
        ui.label("Podczas rozmowy Mila może skorzystać z kontekstu i zaproponować wyszukanie wpisu. Przejście do wyniku kończy rozmowę.")
        ui.action("Rozmawiaj z wyszukiwaniem w pamięci") { launch(true) }
        ui.label("Jedno polecenie bez historii. Możesz wyszukać wpis albo zaproponować zmianę do zatwierdzenia na telefonie.")
        ui.action("Wydaj jedno polecenie o pamięci") { launch(false) }
    }
    fun take(token:String)=pending.take(token,SystemClock.elapsedRealtime())?.takeIf { it.valid() }
}

internal object Proposals81 {
    private class Item(val access:MemoryAccess81,val request:Request81)
    private val pending=Handoff81<Item>()
    fun route(context:MilaFrontActivity,access:MemoryAccess81,request:Request81):Intent {
        require(context.dailyUnlocked() && access.valid() && (!access.lookupOnly || request.lookup))
        return Intent(context,MemoryActivity80::class.java).putExtra(
            if(request.lookup)"lookup81" else "review81",pending.post(Item(access,request)))
    }
    private fun consume(token:String,s:Snapshot80)=pending.take(token,SystemClock.elapsedRealtime())
        ?.takeIf { it.access.valid(s) }?.request
    fun take(token:String,snapshot:Snapshot80)=consume(token,snapshot)?.change(snapshot,System.currentTimeMillis())
    fun lookup(token:String,snapshot:Snapshot80)=consume(token,snapshot)?.takeIf { it.lookup }
}

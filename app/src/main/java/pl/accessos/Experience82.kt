package pl.accessos

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.security.MessageDigest

/** The generation of both grants is local. Revocation and re-pairing make old keys unreachable. */
internal fun key82(c:Context,g:Grant61):String? {
    if(!PublicLearning94.eligible(g) || !Registry61.current(c,g))return null
    if(g.network && !Apps60.consented(c))return null
    val owner=MilaVault.generation82(c)?:return null
    val grant=Registry61.namespace82(c,g)?:return null
    return hash82("$owner/$grant/"+Paths82.scope(g))
}

internal fun hash82(input:String):String = MessageDigest.getInstance("SHA-256")
    .digest(input.toByteArray()).joinToString(""){ "%02x".format(it) }

internal class Visit82(val grant:Grant61,val key:String,val epoch:Long,val revision:String,val explore:Boolean=false,
                       val listOnly:Boolean=false,val extended:Boolean=false,val discover105:Boolean=false) {
    fun valid(c:Context)=PublicLearning94.allows(grant,explore,listOnly) &&
        (!discover105 || extended && Access96.current(c)==Access96.DEV) &&
        (!extended || explore && !listOnly && PublicLearning94.extendedTabs(grant)) &&
        epoch==Memory80.epoch && c.dailyUnlocked() && key82(c,grant)==key
    companion object {
        private val waiting=Handoff81<Visit82>()
        fun route(c:Context,visit:Visit82):Intent {
            val token=waiting.issue(visit,SystemClock.elapsedRealtime())
            Handler(Looper.getMainLooper()).postDelayed({ waiting.discard(token) },30000)
            return Intent(c,MilaFrontActivity::class.java).putExtra("visit82",token)
        }
        fun take(c:Context,token:String)=waiting.take(token,SystemClock.elapsedRealtime())?.takeIf{it.valid(c)}
    }
}

/** Stage an observation, then commit only a locally verified effect (ARTEMIS transcript pattern).
 * Do not preserve an observation beyond its follow-up or let a stale verdict recreate a record. */
internal class Experience82(private val c:Context,state:Snapshot80,grants:Collection<Grant61>,
                            private val visit:Visit82?,plan:Planner61?) {
    private val session=Core80.fresh()
    private var epoch=Memory80.epoch
    private var committing=false
    private val revision=state.revision
    private val keys=grants.mapNotNull { g ->
        if(g.network && visit?.grant!=g) return@mapNotNull null
        key82(c,g)?.takeIf { PublicLearning94.admitted(g,state,it,visit,epoch) }?.let { g to it }
    }.toMap()
    private val data=keys.mapValues{state.paths.getValue(it.value).copyOf()}.toMutableMap()
    private val changed=mutableSetOf<Grant61>()
    private val routine=plan?.takeIf{keys.size==grants.size && grants.none { it.network }}?.let{
        Routine83(it,keys.mapKeys{e->e.key.alias},state.routines)
    }
    fun seen(g:Grant61,v:View60){if(live(g))routine?.observe(g,v) else routine?.cancel()}
    fun verified(g:Grant61,v:View60){if(live(g))routine?.verified(g,v) else routine?.cancel()}
    fun abandon(){routine?.cancel();clear()}
    private class Pending(val grant:Grant61,val view:View60,val move:Move60)
    private var staged:Pending?=null
    private var disabled=false
    private fun bound(g:Grant61)=!disabled && g in keys && c.dailyUnlocked() && key82(c,g)==keys[g]
    fun live(g:Grant61)=epoch==Memory80.epoch && bound(g)
    fun currentVisit(g:Grant61):Boolean {
        if(visit==null)return true
        val current=Memory80.epoch
        return visit.grant==g && bound(g) && (current==epoch || committing && current==epoch+1)
    }
    fun visitOK(g:Grant61)=live(g) && visit?.grant==g && visit.revision==revision && visit.valid(c)

    fun clear(){ staged=null }
    fun close(){
        clear()
        routine?.cancel()
        disabled=true
        data.values.forEach{it.fill(0)}
        data.clear()
    }

    fun sent(g:Grant61,v:View60,m:Move60){
        val approved=g.network && visitOK(g) && visit?.explore==true &&
            m.op == (if(visit.listOnly)"down" else "click")
        staged=if(live(g) && Paths82.motion(g,v,m,approved)!=null)Pending(g,v,m) else null
        if(staged!=null)routine?.begin(g,v,m) else routine?.cancel()
    }

    fun unchanged(v:View60)=staged?.view?.let{it.window==v.window && it.items==v.items}==true
    fun observed(g:Grant61,v:View60,checkedAgain:Boolean){
        val pending=staged?:return
        clear()
        val from=pending.view
        val move=pending.move
        if(g!=pending.grant || !live(g) || v.window!=from.window || v.pkg!=from.pkg || v.revision<from.revision)
            return abandon()
        val approved=g.network && visitOK(g) && visit?.explore==true
        val success=Transit82.verdict(from,move,v,checkedAgain)?:return abandon()
        routine?.arrived(g,v,success)
        val prev=data.getValue(g)
        val next=Paths82.learn(prev,g,from,move,v,success,session,System.currentTimeMillis(),approved)
        if(!next.contentEquals(prev)) {
            data[g]=next
            changed.add(g)
        }
    }

    /** Explicit single-task consent. No aliases, old IDs, paths, app hashes or scores go on the wire. */
    fun known(g:Grant61,view:View60,moves:List<Move60>):Set<String>{
        if(!visitOK(g))return emptySet()
        return Paths82.known(data.getValue(g),g,view,moves,System.currentTimeMillis(),g.network && visit?.explore==true)
    }
    fun hint(g:Grant61,view:View60,offer:View60):String?{
        if(g.network || visit?.explore==true || !visitOK(g))return null
        val choices=offer.items.flatMap { item ->
            item.ops.map { Move60(it,item.id) }
        }
        val now=System.currentTimeMillis()
        val bytes=data.getValue(g)
        val score=Paths82.score(bytes,g,view,choices,now)
        val ranked=Paths82.hints(bytes,g,view,choices,now).filter{it in choices}
        val preferred=routine?.prefer(g,view,ranked,bytes,now)
        return Transit82.message(choices,if(preferred==null)ranked else listOf(preferred)+ranked,score)
    }

    fun flush(active:()->Boolean,done:(Boolean)->Unit){
        val procedures=if(keys.keys.all(::live))routine?.save(System.currentTimeMillis()) else null
        if(changed.isEmpty() && procedures==null)return done(true)
        val affected=if(procedures==null)changed else keys.keys
        if(affected.any{!live(it)})return done(false)
        val copy=affected.associate { keys.getValue(it) to data.getValue(it).copyOf() }
        committing=true
        Memory80.edit(c,revision,Edit80.Experience(copy,procedures),{
            active() && affected.all(::bound)
        }) { result ->
            committing=false
            if(result.isSuccess && Memory80.epoch==epoch+1)epoch++
            copy.values.forEach{it.fill(0)}
            result.getOrNull()?.clearBuffers()
            done(result.isSuccess)
        }
    }
}

internal object Transit82 {
    // Match the intended selected tab, or a directional shift with a shared anchor.
    // Text comparisons are temporary. A different tree alone is not progress.
    fun verdict(from:View60,move:Move60,to:View60,checkedAgain:Boolean=false):Boolean?{
        if(from.window!=to.window || from.pkg!=to.pkg || to.revision<from.revision ||
            from.dialog || to.dialog || !Guard60.safe(from) || !Guard60.safe(to))return null
        val item=from.items.singleOrNull { it.id==move.id && move.op in it.ops }?:return null
        if(move.op=="click"){
            val before=Navigation61.selected(from)?:return null
            val after=Navigation61.selected(to)?:return null
            if(before.text!=item.text && after.text==item.text && to.revision>from.revision)return true
            return if(checkedAgain && before==after && from.items==to.items && to.revision>from.revision)false else null
        }
        if(move.op !in setOf("up","down","left","right"))return null
        if(checkedAgain && from.items==to.items && to.revision>from.revision)return false
        if(to.revision==from.revision)return null
        fun inside(i:Item60)=i.text.isNotBlank() && i.box.top>=item.box.top && i.box.bottom<=item.box.bottom &&
            i.box.left>=item.box.left && i.box.right<=item.box.right && i.ops.isEmpty()
        val a=from.items.filter(::inside).groupBy{it.text}
        val b=to.items.filter(::inside).groupBy{it.text}
        if(a.keys==b.keys)return null
        val shifts=a.keys.intersect(b.keys).mapNotNull{ k->
            val old=a[k]?.singleOrNull()?:return@mapNotNull null
            val fresh=b[k]?.singleOrNull()?.takeIf{it.role==old.role}?:return@mapNotNull null
            when(move.op){
                "down"->old.box.top-fresh.box.top
                "up"->fresh.box.top-old.box.top
                "right"->old.box.left-fresh.box.left
                else->fresh.box.left-old.box.left
            }
        }
        return if(shifts.count{it>0}>=2 && shifts.none{it<0})true else null
    }
    fun message(live:List<Move60>,ranked:List<Move60>,score:Map<Move60,Int>):String?{
        val safe=ranked.filter { it in live && it.id.matches(Regex("n[0-9]{2,3}")) &&
            it.op in setOf("click","up","down","left","right") && it==Move60(it.op,it.id) }
        fun find(value:Int)=safe.firstOrNull{ score[it]==value }?.let{it.op+" "+it.id}
        val wire=find(-1).orEmpty()+"|"+find(1).orEmpty()
        return wire.takeUnless{it=="|"}
    }
}

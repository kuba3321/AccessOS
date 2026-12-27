package pl.accessos

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Chosen in the local panel, never serialized into a model turn or Android saved state. */
internal class Note83(val title:String,val revision:String,val epoch:Long,val owner:String,
                      val limitedTo:Set<String>?=null) {
    fun current(c:Context)=c.dailyUnlocked() && Memory80.epoch==epoch && owner==MilaVault.generation82(c)
    fun tools(c:Context):List<String>{
        if(!current(c) || NavService.current==null || !Apps60.consented(c))return emptyList()
        val grants=Apps60.legacyGrants(c,Access96.DEV).values.filter { g->
            !g.network && (limitedTo==null || scope83(c,g) in limitedTo)
        }
        if(grants.isEmpty() || limitedTo!=null && grants.size!=limitedTo.size)return emptyList()
        return grants.map{"app_"+it.alias}.sorted()+"control61"
    }
    companion object {
        private val waiting=Handoff81<Note83>()
        fun route(c:Context,note:Note83):Intent {
            val token=waiting.issue(note,SystemClock.elapsedRealtime())
            Handler(Looper.getMainLooper()).postDelayed({ waiting.discard(token) },30000)
            return Intent(c,MilaFrontActivity::class.java).putExtra("note83",token)
        }
        fun take(c:Context,token:String)=waiting.take(token,SystemClock.elapsedRealtime())?.takeIf{it.current(c)}
    }
}

internal fun scope83(c:Context,g:Grant61):String? {
    if(g.network || !Registry61.current(c,g))return null
    val owner=MilaVault.generation82(c)?:return null
    val app=Registry61.namespace82(c,g)?:return null
    return hash82("case83/$owner/$app/"+Paths82.scope(g))
}

/** A read-only case is historical evidence only. A new task has to be requested from scratch.
 * Incomplete means unknown. A crash at any instruction cannot synthesize a permission. */
internal class Continuity83 private constructor(private val context:Context,private val scope:Scope61,
        private var entry:Case83,private var revision:String,private var generation:Long) {
    private var writing=false
    private var failed=false
    private fun scopesValid()=context.dailyUnlocked() && scope.current(context) &&
        ids(scope).map{ scope83(context,scope.grants.getValue(it)) }==entry.scopes
    fun current(ending:Boolean=false)=sameWrite(generation,Memory80.epoch,writing,failed,ending) &&
        scopesValid() && System.currentTimeMillis() in entry.created until entry.expires

    fun checkpoint(completed:Int,active:()->Boolean,done:(Boolean)->Unit) {
        if(writing || !current() || !active())return done(false)
        val all=(1 shl entry.scopes.size)-1
        val updated=entry.copy(completed=completed,uncertain=completed!=all)
        Memory80.load(context){result->
            val state=result.getOrNull()
            if(state==null || !state.personal || state.revision!=revision || !current() || !active()){
                state?.clearBuffers()
                return@load done(false)
            }
            val change=runCatching { Edit80.Cases(Cases83.put(state.cases,updated,System.currentTimeMillis())) }.getOrNull()
            state.clearBuffers()
            if(change==null)return@load done(false)
            writing=true
            Memory80.edit(context,revision,change,{active() && scopesValid()}) { outcome->
                writing=false
                val saved=outcome.getOrNull()
                if(saved==null || Memory80.epoch!=generation+1){
                    saved?.clearBuffers()
                    failed=true
                    return@edit done(false)
                }
                generation++
                revision=saved.revision
                entry=updated
                saved.clearBuffers()
                done(current() && active())
            }
        }
    }

    companion object {
        // Memory80 increments exactly once before its final disk authorization.
        // On failure only a local, content-free closing notice may outlive that change.
        internal fun sameWrite(start:Long,now:Long,writing:Boolean,failed:Boolean,ending:Boolean):Boolean {
            if(failed && !ending)return false
            return now==start || ((writing || failed) && now==start+1)
        }
        private fun ids(scope:Scope61)=scope.planner?.shape83?.map{it.first}?:scope.grants.keys.toList()
        fun create(c:Context,scope:Scope61,note:Note83):Continuity83?{
            if(!note.current(c) || !scope.current(c) || !Cases83.validTitle(note.title))return null
            val keys=ids(scope).map { alias->
                val g=scope.grants.getValue(alias)
                Registry61.prepare82(c,g)
                scope83(c,g)?:return null
            }
            if(note.limitedTo?.containsAll(keys)==false)return null
            val deps=scope.planner?.shape83?.map{it.second}?:listOf(0)
            val item=Case83(Core80.fresh(),note.title,System.currentTimeMillis(),keys,deps)
            return Continuity83(c,scope,item,note.revision,note.epoch)
        }

        // Even a confirmed button may modify data. A recorded inquiry never crosses this boundary.
        fun offer(g:Grant61,v:View60,offered:View60)=offered.copy(items=offered.items.map{ item->
            item.copy(ops=item.ops.filter { safe(g,v,Move60(it,item.id)) })
        })
        fun safe(g:Grant61,v:View60,m:Move60):Boolean {
            if(g.network || g.pkg!=v.pkg || !Guard60.safe(v) || v.dialog)return false
            if(m.op in setOf("wait","done","defer","abort"))return true
            val item=v.items.singleOrNull { it.id==m.id }?:return false
            return m.op in setOf("click","up","down","left","right") &&
                Guard60.classify(item,m.op,g,v)==Decision60.AUTO &&
                (m.op!="click" || Guard60.distinct(v,item))
        }
    }
}

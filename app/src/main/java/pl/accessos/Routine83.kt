package pl.accessos

/** An index of verified dependencies. No action sequence, objective, text or replay. */
internal class Routine83(private val plan:Planner61, private val keys:Map<String,String>, stored:ByteArray) {
    private val graph=plan.shape83
    private val shape=hash82("graph83/"+graph.joinToString("/") { keys[it.first].orEmpty()+":"+it.second })
    private val proofs=mutableMapOf<Int,String>()
    private val steps=linkedMapOf<String,String>()
    private var valid=graph.size in 2..6 && graph.all { it.first in keys } && graph.any{it.second!=0}
    private val history=stored.copyOf()
    private var start:String?=null
    private var edge:String?=null
    private var actual:String?=null
    private var index=-1

    fun cancel(){valid=false;history.fill(0);proofs.clear();steps.clear()}

    private fun here(g:Grant61,view:View60):String?{
        if(!valid || plan.current?.app!=g.alias)return null
        val slot=plan.index83
        if(slot !in graph.indices)return null
        val mask=graph[slot].second
        val ancestors=graph.indices.filter{mask and (1 shl it)!=0}
        if(ancestors.any{it !in proofs})return null
        val screen=Paths82.structure(g,view)?:return null
        return hash82("$shape/$slot/$screen/"+ancestors.joinToString("/"){proofs.getValue(it)})
    }

    fun observe(g:Grant61,v:View60) {
        if(!valid || start!=null)return
        index=plan.index83
        start=here(g,v)?:return cancel()
    }
    fun begin(g:Grant61,v:View60,m:Move60){
        if(!valid || start==null || edge!=null || here(g,v)!=start)return cancel()
        edge=Paths82.motion(g,v,m)?:return cancel()
    }
    fun arrived(g:Grant61,v:View60,success:Boolean) {
        if(!valid || !success || edge==null)return cancel()
        actual=Paths82.structure(g,v)?:return cancel()
    }
    // Called only after Planner61 verifies the corresponding milestone.
    fun verified(g:Grant61,v:View60){
        if(!valid || index !in graph.indices || graph[index].first!=g.alias ||
            plan.completed83 and (1 shl index)==0 || index in proofs)return cancel()
        val key=start?:return cancel()
        val end=Paths82.structure(g,v)?:return cancel()
        if(edge!=null){
            if(end!=actual)return cancel()
            steps[key]=hash82(edge!!+"/"+end)
        }
        proofs[index]=hash82("$key/$end")
        start=null;edge=null;actual=null
    }

    // Only rank an already twice-confirmed edge from the current offer.
    fun prefer(g:Grant61,v:View60,moves:List<Move60>,paths:ByteArray,now:Long):Move60? {
        if(!valid || plan.current?.dependsOn.isNullOrEmpty() || start==null || edge!=null || here(g,v)!=start)return null
        val record=read(history,now).singleOrNull { it.key==start && it.confirmed }?:return null
        return moves.singleOrNull { m->
            val result=Paths82.destination(paths,g,v,m,now)?:return@singleOrNull false
            hash82(Paths82.motion(g,v,m)+"/"+result)==record.effect
        }
    }

    fun save(now:Long):ByteArray? {
        if(!valid || proofs.size!=graph.size || plan.outcome!=Outcome61.COMPLETED || steps.isEmpty())return null
        val rows=read(history,now).associateByTo(linkedMapOf()){it.key}
        for((key,effect) in steps){
            val old=rows.remove(key)
            rows[key]=Row(key,effect,now,old?.effect==effect)
        }
        valid=false
        return encode(rows.values.toList().takeLast(40))
    }
    private data class Row(val key:String,val effect:String,val at:Long,val confirmed:Boolean)
    companion object {
        private val hex=Regex("[0-9a-f]{64}")
        private fun read(bytes:ByteArray,now:Long):List<Row>{
            if(bytes.size !in 1..8192)return emptyList()
            return bytes.decodeToString().lines().mapNotNull{ line->
                val p=line.split('|')
                if(p.size!=4 || !hex.matches(p[0]) || !hex.matches(p[1]))return@mapNotNull null
                val at=p[2].toLongOrNull()?:return@mapNotNull null
                if(at<1 || now<at || now-at>=2592000000L)return@mapNotNull null
                Row(p[0],p[1],at,p[3].toBooleanStrictOrNull()?:return@mapNotNull null)
            }.takeLast(40)
        }
        private fun encode(rows:List<Row>)=rows.joinToString("\n"){ "${it.key}|${it.effect}|${it.at}|${it.confirmed}" }.toByteArray()
        fun prune(bytes:ByteArray,now:Long)=encode(read(bytes,now))
        fun count(bytes:ByteArray,now:Long)=read(bytes,now).count{it.confirmed}
    }
}

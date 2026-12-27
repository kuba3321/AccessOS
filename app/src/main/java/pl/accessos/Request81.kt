package pl.accessos

/** Strict, bounded projection of ONE current utterance. No opaque IDs from a model. */
internal class Request81 private constructor(
    private val operation:String,private val kind:String,private val name:String,private val detail:String
) {
    val lookup get()=operation=="lookup" || operation=="selected"
    companion object {
        private val kinds=setOf("person","place","device","fact")
        fun forLocalEntry(kind:String,id:String):Request81 {
            require(kind in kinds && id.isNotBlank())
            return Request81("selected",kind,id,"")
        }
        fun parse(wire:String,utterance:String):Request81 {
            require(wire.length in 1..256 && utterance.isNotBlank())
            val fields=wire.split('|')
            require(fields.size==4)
            val (operation,kind,name,detail)=fields
            fun literal(value:String,limit:Int)=value.length in 1..limit && Core80.allowed(value) &&
                Regex("""(?<![\p{L}\p{M}\p{N}])${Regex.escape(value)}(?![\p{L}\p{M}\p{N}])""",
                    RegexOption.IGNORE_CASE).containsMatchIn(utterance)
            if(operation=="lookup"){
                require(kind in kinds || kind=="any")
                val terms=if(name.isEmpty()) emptyList() else name.split('~')
                require(terms.size<=4 && terms.distinct().size==terms.size && (name.isNotEmpty() || detail.isNotEmpty()))
                require(terms.all { it.length<=36 && Core80.allowed(it) })
                require(detail.isEmpty() || detail.length<=48 && Core80.allowed(detail))
            } else {
                require(operation in setOf("create","update","remove") && kind in kinds && literal(name,48))
                require(if(operation=="remove") detail.isEmpty() else literal(detail,96))
            }
            return Request81(operation,kind,name,detail)
        }
    }
    fun results(state:Snapshot80,now:Long):List<Entry80> {
        require(lookup)
        if(operation=="selected"){
            require(state.personal)
            return listOf(state.entries.single {
                it.id==name && it.kind==kind && (it.expiresAt==0L || now<it.expiresAt)
            })
        }
        return Entity81.find(state,kind,if(name.isEmpty()) emptyList() else name.split('~'),detail,now)
    }
    fun change(state:Snapshot80,now:Long):Edit80? {
        require(!lookup)
        if(!state.personal || Core80.prune(state,now)!==state)return null
        // Disallow approximate and partial matches for modifications.
        val targets=state.entries.filter { item -> item.kind==kind &&
            (item.aliases+item.name).any { it.equals(name,ignoreCase=true) } }
        if(operation=="create")return if(targets.isEmpty()) Edit80.Put(Entry80(kind=kind,name=name,detail=detail)) else null
        val old=targets.singleOrNull() ?: return null
        return if(operation=="remove")Edit80.Remove(old.id) else Edit80.Put(old.copy(detail=detail))
    }
}

/** Main-thread handoff across two private activities. No data in the intent. */
internal class Handoff81<T> {
    private var slot:Triple<String,Long,T>?=null
    fun issue(value:T,now:Long):String {
        val token=Core80.fresh()
        slot=Triple(token,now,value)
        return token
    }
    fun discard(token:String) { if(slot?.first==token)slot=null }
    fun take(token:String,now:Long):T? {
        val item=slot?.takeIf { it.first==token } ?: return null
        slot=null
        return item.third.takeIf { now-item.second in 0L until 30000L }
    }
}

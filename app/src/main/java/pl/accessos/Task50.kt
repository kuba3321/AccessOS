// Copyright 2026 Google LLC (original multiset guard). Licensed under Apache-2.0.
// AccessOS modification: Kotlin typed obligations, abort instead of repairing the plan.
// Source and license in assets/licenses/ARTEMIS-{NOTICE,Apache-2.0}.txt.
package pl.accessos

internal data class Proof50(val kind:String, val whenRequired:String, val text:String, val parent:String)

internal fun preserves50(before:List<Proof50>, after:List<Proof50>):Boolean {
    val remaining=after.groupingBy { it }.eachCount().toMutableMap()
    for(rule in before) {
        val n=remaining[rule] ?: return false
        if(n==1)remaining.remove(rule) else remaining[rule]=n-1
    }
    return true
}

internal class Trail50 {
    private val seen=ArrayDeque<NavFrame>()
    fun observe(frame:NavFrame):Boolean {
        if(!frame.opened || !NavPolicy.valid(frame) || frame in seen)return false
        if(seen.size==3)seen.removeFirst()
        seen.addLast(frame)
        return true
    }
}

internal fun step50(raw:String,frame:NavFrame):NavStep? {
    if(raw=="abort")return NavStep("abort")
    if(!Regex("(?:scroll|(?:done|click):n[0-9]{2})").matches(raw))return null
    val step=NavStep(raw.substringBefore(':'),raw.substringAfter(':',""))
    return step.takeIf{ NavPolicy.permits(frame,it) }
}

internal class Task50(val goal:String, offered:List<String>) {
    val offered = offered.toList()
    // Snapshot the account generation before the planner sees the offer.
    val mailSession100 = if (Wire100.GMAIL in offered) DailyAccess.lease() else null
    val contactSession102 = if (ContactVoice102.TOOL in offered) ContactVoice102.lease() else null
    // Only the approved utterances already selected for this task, never tool results.
    var turns96:List<String> = emptyList()
    var disclosed96=0
    fun route96(route:String,history:List<MilaExchange>):String {
        val alias=route.substringBefore('|')
        require("app_"+alias in offered)
        if(history.isEmpty()){ require(alias==route);return alias }
        val suffix=route.removePrefix(alias+"|turns96=")
        require(suffix!=route && history.size<=6)
        val indices=if(suffix.isEmpty())emptyList() else suffix.split(',').map {
            require(it.length==1 && it[0] in '0'..'5')
            it.toInt()
        }
        require(indices.size<=5 && indices.all{ it in history.indices } &&
            indices.zipWithNext().all { (a,b)->a<b })
        if(turns96.isNotEmpty()){
            // Synthetic markers (e.g. the mailbox hint) cannot become user context.
            require(turns96==listOf(goal) && indices.all{it<disclosed96})
            turns96=indices.map { history[it].user } + goal
        }
        return alias
    }
    var applications95:Map<String,Offer95> = emptyMap()
    // Per task only. The previous server revision never receives the new phase field.
    @Volatile var planning104=false
    @Volatile var choices163=false
    @Volatile var revision179=false
    @Volatile var readAvailable129=false
    @Volatile var supportsDefer=false
    @Volatile var supports63=false
    @Volatile var supports70=false
    @Volatile var supports71=false
    @Volatile var controlStarted101: Long? = null
        private set
    val controlCeiling101: ControlProfile101?
        get() = controlStarted101?.let {
            ControlProfile101.ceiling(offered.asSequence().filter { tool -> tool.startsWith("app_") }.distinct().count())
        }

    @Synchronized fun acceptControl101(startedAt: Long) {
        require(startedAt >= 0)
        if (controlStarted101 == null) controlStarted101 = startedAt
    }

    val id=java.util.UUID.randomUUID().toString().replace("-","")
    // Bound to this task, never to the model that proposed the next read.
    val results = Results103(id,this.offered.toSet())
    fun stopResults() = results.stop()
    val trail=mutableListOf<String>()
    private val views=Trail50()
    private var waiting:String?=null
    private val attempted=mutableMapOf<NavFrame,MutableSet<String>>()
    private var observedFrame:NavFrame?=null
    private var previous:NavFrame?=null
    val offeredFrame:NavFrame get()=checkNotNull(previous)
    val seq get()=trail.size+1
    private fun checks(tools:List<String>,enabled:Boolean,visible:Boolean,same:Boolean)=buildList {
        if("android_control" in tools)add(Proof50("access","before","allowed",id))
        if(enabled)add(Proof50("access","before","signed",id))
        if(visible)add(Proof50("stop","before","visible",id))
        if(same)add(Proof50("window","before","fresh",id))
        trail.forEachIndexed { index,op -> add(Proof50("observed","after",op,"$id/$index")) }
    }
    // A worker can propose an action, never drop or rewrite a local verification condition.
    private var required=checks(offered,true,true,true)
    fun valid(tools:List<String>,signed:Boolean,stop:Boolean,fresh:Boolean)=
        "android_control" in offered && preserves50(required,checks(tools,signed,stop,fresh))
    fun observed(frame:NavFrame):Boolean {
        if(!frame.opened || !NavPolicy.valid(frame))return false
        // NavEngine calls this only after two stable, changed frames. A legitimate
        // return may expose a new route. Never offer the same edge from this screen.
        waiting?.let { action ->
            val source=observedFrame?:return false
            if(frame==source)return false
            attempted.getOrPut(source){mutableSetOf()}.add(action)
            trail.add(action)
        }
        waiting=null
        previous=null
        required=checks(offered,true,true,true)
        if(seq>8)return false
        val spent=attempted[frame].orEmpty()
        val offer=frame.copy(
            nodes=frame.nodes.filterNot { it.clickable && "click:"+it.id in spent },
            scroll=frame.scroll && "scroll" !in spent
        )
        if(!views.observe(offer))return false
        observedFrame=frame
        previous=offer
        return true
    }
    fun proposed(raw:String):NavStep? {
        val step=step50(raw,previous?:return null)?:return null
        if(waiting!=null)return null
        if(step.op=="click"||step.op=="scroll"){
            if(seq>=8)return null
            waiting=raw
        }
        return step
    }
}

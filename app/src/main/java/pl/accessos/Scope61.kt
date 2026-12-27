package pl.accessos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class Phase62(val context: List<String>, val next: String, val defer: String? = null,
                           val ready163: List<Ready> = emptyList()) {
    data class Ready(val id: String, val app: String, val objective: String)
}

// Do not truncate local evidence just to support an older wire protocol.
internal fun Phase62.wireContext103(extended:Boolean,planning104:Boolean=false) = context.mapIndexed { i,text ->
    val limit=if(extended && i>0)512 else if (extended && planning104) 320 else 160
    if(text.length<=limit)text else text.take(limit-1).dropLastWhile { it.isHighSurrogate() }+"…"
}

/** Freeze selected grants at task start. The model cannot add a package mid-run. */
internal class Scope61 private constructor(
    val grants:Map<String,Grant61>,
    val planner:Planner61?,
    val control101: ControlProfile101? = null
) {
    val steps=control101?.steps ?: if(planner==null)12 else 18
    val timeout=control101?.ms ?: if(planner==null)110_000L else 150_000L
    val completed get() = planner?.completed ?: 0
    private var offeredAlternative: Planner61.Alternative? = null
    private val pinned163 = grants.toMap()
    private data class Choices163(val runtime: Runtime60, val byId: Map<String, Planner61.Alternative>)
    private var offeredChoices163: Choices163? = null
    fun current(c:Context)=grants.values.all{Registry61.current(c,it)}

    /** Called after the controller's live consent, window and generation checks. */
    fun observe(app: String, view: View60, runtime: Runtime60): Boolean {
        offeredAlternative = null
        offeredChoices163 = null
        val grant = grants[app] ?: return false
        if (grant.pkg != view.pkg || !Guard60.safe(view) || planner?.canObserve(app) == false) return false
        return runtime.observe(view, grant) && planner?.restore(runtime) != false
    }

    private fun revised(goal: String?, correction: String) =
        if (goal == null) CORRECTION169+correction else "$goal. "+CORRECTION169+correction

    // Local to this task. Never include the key or a previous correction in the phase.
    fun correctionKey179(app: String): String? {
        if (app.isBlank() || grants != pinned163) return null
        val grant = pinned163[app] ?: return null
        if (planner == null) return app.takeIf { pinned163.size == 1 }
        val id = planner.correctionId179(app, grant.pkg) ?: return null
        return "$app|$id"
    }

    fun correct(correction: String, planning104:Boolean=false): Boolean {
        val goal = planner?.current
        val app = if (planner == null) pinned163.keys.singleOrNull() else goal?.app
        if (app == null || correctionKey179(app) == null || correction.isBlank() || correction.length > 135 ||
            unsafe.containsMatchIn(correction) || Guard60.privateText(correction)) return false
        val limit = if (planning104 && goal != null && control101 != null) 320 else 160
        return revised(goal?.objective, correction).length <= limit
    }

    // Structural ceiling only. Control60 checks the live voice grant and
    // requests fresh image consent before capturing the corrected reading.
    fun correctHybrid169(correction:String,app:String):Boolean {
        val grant=grants[app] ?: return false
        return planner==null && control101!=null && grants.size==1 && grants==pinned163 &&
            app==grant.alias && OwnerProtocol106.publicApp(app) &&
            Owner106.compatible(grant,setOf(Owner106.Scope.HYBRID149,Owner106.Scope.VOICE_IMAGE168),qa=false) &&
            correct(correction) && publicCorrection169(correction)
    }

    private fun ready163(plan: Planner61, runtime: Runtime60): List<Phase62.Ready> {
        val current = plan.current ?: return emptyList()
        if (grants != pinned163 || current.app !in grants) return emptyList()
        val offers = plan.alternatives163()
        if (offers.size !in 1..19 || offers.distinctBy { it.to }.size != offers.size) return emptyList()
        val byId = linkedMapOf<String, Planner61.Alternative>()
        val ready = offers.mapNotNull { offer ->
            if (offer.from != current.id || offer.app !in grants) return emptyList()
            val objective = plan.description163(offer) ?: return emptyList()
            // A non-exportable description keeps its place in the plan.
            // Issue dense IDs only for the options actually sent this turn.
            if (!OwnerProtocol106.objective163(objective)) return@mapNotNull null
            val id = "r${byId.size + 1}"
            byId[id] = offer
            Phase62.Ready(id, offer.app, objective)
        }
        if (!runtime.offerChoices163(ready.map { it.app }, plan.remaining)) return emptyList()
        offeredChoices163 = Choices163(runtime, byId)
        return ready
    }

    fun snapshot(correction: String, runtime: Runtime60, planning104:Boolean=false,
                 choices163:Boolean=false): Phase62 {
        offeredAlternative = null
        offeredChoices163 = null
        // Never expose prerequisites to a caller still waiting for the resumed offer.
        if (planner?.restore(runtime) == false) return Phase62(emptyList(), "")
        val sub = planner?.context().orEmpty()
        val context = if (correction.isBlank() || planner != null && sub.isEmpty()) sub else {
            require(correct(correction,planning104))
            listOf(revised(sub.firstOrNull(), correction)) + sub.drop(1)
        }
        if (choices163) {
            runtime.offerDefer(null, 0)
            val ready = if (planning104 && control101 != null && planner != null && correction.isBlank() &&
                context.isNotEmpty() && context.all(OwnerProtocol106::public129))
                ready163(planner, runtime) else emptyList()
            return Phase62(context, planner?.nextApp.orEmpty(), ready163 = ready)
        }
        val target = if (correction.isBlank()) planner?.alternative(planning104) else null
        val alias = runtime.offerDefer(target?.app, planner?.remaining ?: 0)
        if (alias != null) offeredAlternative = target
        return Phase62(context, planner?.nextApp.orEmpty(), alias)
    }
    fun phase(correction: String, runtime: Runtime60, planning104:Boolean=false,
              choices163:Boolean=false): JSONObject {
        val p = snapshot(correction, runtime, planning104, choices163)
        return JSONObject().put("context", JSONArray(p.wireContext103(control101!=null,planning104))).put("next", p.next).apply {
            if (p.defer != null) put("defer", p.defer)
            if (p.ready163.isNotEmpty()) put("ready163", JSONArray(p.ready163.map {
                JSONObject().put("id", it.id).put("app", it.app).put("objective", it.objective)
            }))
        }
    }
    fun defer(app: String, view: View60, runtime: Runtime60, choice163: String = ""): Boolean {
        val plan = planner ?: return false
        val legacy = offeredAlternative
        val choices = offeredChoices163
        offeredAlternative = null
        offeredChoices163 = null
        if (plan.current?.app != app || grants[app]?.pkg != view.pkg || !Guard60.safe(view)) return false
        // Control60 checks live consent. Planner61 checks the original instance,
        // so do not regenerate alternatives or select one by alias here.
        val offer = if (choices == null) {
            if (choice163.isNotEmpty()) return false
            legacy ?: return false
        } else {
            if (choices.runtime !== runtime || grants != pinned163) return false
            choices.byId[choice163] ?: return false
        }
        return plan.defer(offer) { alias ->
            alias == offer.app && alias in grants && runtime.defer(view, alias, plan.remaining)
        }
    }

    companion object {
        const val CORRECTION169="Korekta użytkownika: "
        fun publicCorrection169(text:String)=text.length in 1..135 && !text.startsWith(CORRECTION169) &&
            OwnerProtocol106.objective163(text)

        private val unsafe = Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""")
        fun parse(route:String,task:Task50,available:Map<String,Grant61>):Scope61{
            val ceiling = task.controlCeiling101
            require(route.length <= if (ceiling != null) ControlProfile101.MAX_ROUTE_LENGTH else 2048)
            val app=route.substringBefore('|')
            val grants=available.filterKeys{"app_"+it in task.offered}
            require(app in grants)
            if('|' !in route)return Scope61(mapOf(app to grants.getValue(app)),null,
                ceiling?.forGoals(1,control="control61" in task.offered))
            require("control61" in task.offered)
            val a=JSONArray(route.substringAfter('|'))
            require(a.length() in 2..(ceiling?.goals ?: 6))
            val steps=(0 until a.length()).map{i->
                val step=a.getJSONObject(i)
                val deps=step.getJSONArray("dependsOn")
                require(step.length()==4&&deps.length()<a.length())
                Subgoal61(step.get("id") as String,step.get("app") as String,step.get("objective") as String,
                    (0 until deps.length()).map{deps.get(it) as String})
            }
            return fromPlan(steps, app, grants, ceiling)
        }
        fun fromPlan(steps: List<Subgoal61>, app: String, grants: Map<String, Grant61>,
                     control101: ControlProfile101? = null): Scope61 {
            steps.forEachIndexed{i,g->require(g.dependsOn.all{dep->steps.take(i).any{it.id==dep}})}
            val scope=grants.filterKeys{alias->steps.any{it.app==alias}}
            require(scope.values.none{it.assisted95})
            val profile=control101?.forGoals(steps.size,scope.size)
            val planner=requireNotNull(Planner61.create(steps,app,scope.keys,scope.mapValues{it.value.pkg},profile))
            return Scope61(scope,planner,profile)
        }
    }
}

internal fun Voice61Turn.packet(id:String,seq:Int):JSONObject{
    require(!overlap || paused && pending==null)
    require(text.length in 1..500&&!Guard60.privateText(text)&&seq in 1..8)
    return JSONObject().put("text",text).put("history",JSONArray()).put("voices",JSONArray(listOf("local")))
        .put("task",JSONObject().put("id",id).put("seq",seq).put("tools",JSONArray(listOf("voice61"))))
        .put("screen",JSONObject().put("interrupt",true).put("paused",paused).put("pending",pending!=null)
            .apply{if(overlap)put("overlap",true)})
}

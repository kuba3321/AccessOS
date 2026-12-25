package pl.accessos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class Phase62(val context: List<String>, val next: String, val defer: String? = null)

/** Freeze selected grants at task start. The model cannot add a package mid-run. */
internal class Scope61 private constructor(
    val grants:Map<String,Grant61>,
    val planner:Planner61?
) {
    val steps=if(planner==null)12 else 18
    val timeout=if(planner==null)110_000L else 150_000L
    val completed get() = planner?.completed ?: 0
    fun current(c:Context)=grants.values.all{Registry61.current(c,it)}

    /** Called after the controller's live consent, window and generation checks. */
    fun observe(app: String, view: View60, runtime: Runtime60): Boolean {
        val grant = grants[app] ?: return false
        if (grant.pkg != view.pkg || !Guard60.safe(view) || planner?.canObserve(app) == false) return false
        return runtime.observe(view, grant) && planner?.restore(runtime) != false
    }

    private fun revised(goal: String?, correction: String) =
        if (goal == null) "Korekta użytkownika: $correction" else "$goal. Korekta użytkownika: $correction"

    fun correct(correction: String): Boolean = correction.isNotBlank() && correction.length <= 135 &&
        !unsafe.containsMatchIn(correction) && !Guard60.privateText(correction) &&
        (planner == null || planner.current != null) &&
        revised(planner?.current?.objective, correction).length <= 160

    fun snapshot(correction: String, runtime: Runtime60): Phase62 {
        // Never expose prerequisites to a caller still waiting for the resumed offer.
        if (planner?.restore(runtime) == false) return Phase62(emptyList(), "")
        val sub = planner?.context().orEmpty()
        val context = if (correction.isBlank() || planner != null && sub.isEmpty()) sub else {
            require(correct(correction))
            listOf(revised(sub.firstOrNull(), correction)) + sub.drop(1)
        }
        val target = if (correction.isBlank()) planner?.alternativeApp else null
        return Phase62(context, planner?.nextApp.orEmpty(), runtime.offerDefer(target, planner?.remaining ?: 0))
    }
    fun phase(correction: String, runtime: Runtime60): JSONObject {
        val p = snapshot(correction, runtime)
        return JSONObject().put("context", JSONArray(p.context)).put("next", p.next).apply {
            if (p.defer != null) put("defer", p.defer)
        }
    }
    fun defer(app: String, view: View60, runtime: Runtime60): Boolean {
        val plan = planner ?: return false
        if (plan.current?.app != app || grants[app]?.pkg != view.pkg || !Guard60.safe(view)) return false
        return plan.defer { alias -> alias in grants && runtime.defer(view, alias, plan.remaining) }
    }

    companion object {
        private val unsafe = Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}\p{Cs}]""")
        fun parse(route:String,task:Task50,available:Map<String,Grant61>):Scope61{
            val app=route.substringBefore('|')
            val grants=available.filterKeys{"app_"+it in task.offered}
            require(app in grants)
            if('|' !in route)return Scope61(mapOf(app to grants.getValue(app)),null)
            val a=JSONArray(route.substringAfter('|'))
            require(a.length() in 2..6)
            val steps=(0 until a.length()).map{i->
                val step=a.getJSONObject(i)
                val deps=step.getJSONArray("dependsOn")
                require(step.length()==4&&deps.length()<a.length())
                Subgoal61(step.getString("id"),step.getString("app"),step.getString("objective"),
                    (0 until deps.length()).map{deps.getString(it)})
            }
            return fromPlan(steps, app, grants)
        }
        fun fromPlan(steps: List<Subgoal61>, app: String, grants: Map<String, Grant61>): Scope61 {
            steps.forEachIndexed{i,g->require(g.dependsOn.all{dep->steps.take(i).any{it.id==dep}})}
            val scope=grants.filterKeys{alias->steps.any{it.app==alias}}
            val planner=requireNotNull(Planner61.create(steps,app,scope.keys,scope.mapValues{it.value.pkg}))
            return Scope61(scope,planner)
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

package pl.accessos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Freeze selected grants at task start. The model cannot add a package mid-run. */
internal class Scope61 private constructor(
    private val milestones:List<Subgoal61>,
    val grants:Map<String,Grant61>,
    val planner:Planner61?
) {
    val steps=if(planner==null)12 else 18
    val timeout=if(planner==null)110_000L else 150_000L
    var completed=0
        private set
    fun current(c:Context)=grants.values.all{Registry61.current(c,it)}
    fun phase(correction:String):JSONObject {
        val sub=planner?.context().orEmpty()
        val context=if(correction.isBlank())sub else listOf("Korekta użytkownika: "+correction.take(135))+sub
        return JSONObject().put("context",JSONArray(context.take(6)))
            .put("next",milestones.getOrNull(completed+1)?.app.orEmpty())
    }
    fun advance(){completed++}
    companion object {
        fun parse(route:String,task:Task50,available:Map<String,Grant61>):Scope61{
            val app=route.substringBefore('|')
            val grants=available.filterKeys{"app_"+it in task.offered}
            require(app in grants)
            if('|' !in route)return Scope61(emptyList(),mapOf(app to grants.getValue(app)),null)
            val a=JSONArray(route.substringAfter('|'))
            require(a.length() in 2..6)
            val steps=(0 until a.length()).map{i->
                val step=a.getJSONObject(i)
                val deps=step.getJSONArray("dependsOn")
                require(step.length()==4&&deps.length()<a.length())
                Subgoal61(step.getString("id"),step.getString("app"),step.getString("objective"),
                    (0 until deps.length()).map{deps.getString(it)})
            }
            steps.forEachIndexed{i,g->require(g.dependsOn.all{dep->steps.take(i).any{it.id==dep}})}
            val scope=grants.filterKeys{alias->steps.any{it.app==alias}}
            val planner=requireNotNull(Planner61.create(steps,app,scope.keys,scope.mapValues{it.value.pkg}))
            return Scope61(steps,scope,planner)
        }
    }
}

internal fun Voice61Turn.packet(id:String,seq:Int):JSONObject{
    require(text.length in 1..500&&!Guard60.privateText(text)&&seq in 1..8)
    return JSONObject().put("text",text).put("history",JSONArray()).put("voices",JSONArray(listOf("local")))
        .put("task",JSONObject().put("id",id).put("seq",seq).put("tools",JSONArray(listOf("voice61"))))
        .put("screen",JSONObject().put("interrupt",true).put("paused",paused).put("pending",pending!=null))
}
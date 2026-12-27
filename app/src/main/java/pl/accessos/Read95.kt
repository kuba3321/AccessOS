package pl.accessos

import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

internal class Read95(private val port:Port) {
    interface Port {
        fun plan(task:Task50,valid:()->Boolean):List<MilaFrame>
        fun step(body:Map<String,Any>):String
        fun stop()
    }
    constructor(profile:MilaProfile, fresh:()->Boolean):this(object:Port {
        private val client = MilaClient(profile)
        override fun plan(task:Task50,valid:()->Boolean):List<MilaFrame> {
            require(profile.identityServer90 && profile.processor.readerReceiver && profile.access96 in setOf(Access96.READER,Access96.DEV))
            client.readValid95 = valid
            client.readWindow95 = fresh
            return buildList {
                client.plan(task.goal,emptyList(),listOf("local"),task=task) { add(it) }
            }
        }
        override fun step(body:Map<String,Any>) = client.next60(JSONObject(body))
        override fun stop() = client.stop()
    })

    private val used = AtomicBoolean()
    private val stopped = AtomicBoolean()
    fun stop() {
        stopped.set(true)
        port.stop()
    }

    // No dispatch. The caller must compare the original view with a fresh observation
    // and check the approval again before speaking the selected text locally.
    fun select(goal:String,grant:Grant61,view:View60,valid:()->Boolean):String? =
        execute(goal,grant,view,false,valid)?.singleOrNull()

    fun results96(goal:String,grant:Grant61,view:View60,valid:()->Boolean):List<String>? =
        execute(goal,grant,view,true,valid)

    private fun execute(goal:String,grant:Grant61,view:View60,multi:Boolean,valid:()->Boolean):List<String>? {
        if (!used.compareAndSet(false,true)) return null
        fun current() = !stopped.get() && valid()
        return try {
            if (!current()) return null
            val candidates = offer(goal,grant,view,multi)
            if (candidates.isEmpty() || !current()) return null
            val app = grant.alias
            val task = Task50(goal,listOf("app_"+app))
            val frames = port.plan(task,::current)
            if (!current() || !task.supports70 || frames.size!=2 ||
                frames[0].type!="navigate" || frames[0].value!=app || frames[1].type!="done") return null

            val nodes = candidates.map { (id,choice) ->
                // Required shape in capabilities.mjs. Constants disclose no screen geometry.
                mapOf("id" to id,"role" to "TextView","text" to choice.label,"state" to "",
                    "box" to listOf(0,0,1,1),"ops" to emptyList<String>())
            }
            val screen = mapOf("app" to app,"dialog" to false,"image" to "",
                "trail" to emptyList<String>(),"ops" to emptyList<String>(),"nodes" to nodes)
            val body = mapOf("text" to goal,"history" to emptyList<String>(),"voices" to listOf("local"),
                "task" to mapOf("id" to task.id,"tools" to task.offered,"seq" to 1),"screen" to screen)
            if (!current()) return null
            val reply = port.step(body)
            // 0.8.1 serializes step as JSON.stringify({op:call.name,...args}).
            // Exact equality rejects duplicate properties and extra actions as well.
            if (!current()) return null
            if(multi) {
                val parts=reply.removePrefix("""{"op":"done","ids":[""").removeSuffix("]}")
                if(reply!="""{"op":"done","ids":[$parts]}""" || parts.length>40)return null
                val ids=parts.split(",")
                if(ids.size !in 1..6 || ids.distinct().size!=ids.size)return null
                ids.map { id ->
                    if(!id.matches(Regex("\"n[0-9]{2}\"")))return null
                    candidates[id.substring(1,4)]?.local ?: return null
                }
            } else candidates.entries.singleOrNull { (id,_) -> reply=="""{"op":"done","id":"$id"}""" }?.value?.local?.let(::listOf)
        } catch (_:Exception) {
            null
        }
    }

    private class Choice(val local:String,val label:String)
    companion object {
        private val word = Regex("""[\p{L}\p{M}\p{N}_]+""")
        private fun words(text:String) = word.findAll(text).map { it.value }
        private fun offer(goal:String,grant:Grant61,view:View60,multi:Boolean=false):Map<String,Choice> {
            if(multi) {
                val turns=goal.split('\n')
                if(!Access96.READER.permits(grant) || turns.size !in 1..6 ||
                    turns.any{!Values96.safeGoal(it)} || !Values96.safeTogether(turns))return emptyMap()
            } else if(Login95.goal(grant,goal,true)!=goal || goal.length !in 1..500 ||
                !Core80.allowed(goal) || Mask62.forbidden(goal) || Mask62.risk(goal))return emptyMap()
            if (!grant.network || grant.mode!=Access61.NAV || !grant.allows("done") || view.pkg!=grant.pkg ||
                Mask62.forbidden(grant.label) || Mask62.risk(grant.label) || !Mask62.allowed(view) ||
                view.items.distinctBy { it.id }.size!=view.items.size) return emptyMap()
            val excluded = words(grant.label).map { it.lowercase() }.toSet()
            val terms = words(goal).filter { it.length>=5 && it.all(Char::isLetter) &&
                it.lowercase() !in excluded }.distinctBy { it.lowercase() }.toList()
            val choices = Disclosure62.exposed(view).mapNotNull { item ->
                if (item.role !in listOf("TextView","View") || item.ops.isNotEmpty() || item.slider!=null ||
                    item.text.length !in 1..512 || item.state.split(' ').any { it in listOf("interactive","heading") } ||
                    (if(multi)!Values96.safeResult(item.text) else !Guard71.safe(item.text,true))) return@mapNotNull null
                val present = words(item.text).map { it.lowercase() }.toSet()
                val label = terms.filter { it.lowercase() in present }.joinToString(" ")
                if (label.isBlank() || label.length>300) null else Choice(item.id,label)
            }.sortedBy { it.label }
            if (choices.size>32 || choices.distinctBy { it.label }.size!=choices.size) return emptyMap()
            return choices.mapIndexed { i,c -> ("n"+(i+1).toString().padStart(2,'0')) to c }.toMap()
        }
        fun eligible96(goal:String,grant:Grant61,view:View60,id:String) =
            offer(goal,grant,view,true).values.any { it.local==id }
        fun eligible(goal:String,grant:Grant61,view:View60,id:String) =
            offer(goal,grant,view).values.any { it.local==id }
    }
}

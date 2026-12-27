package pl.accessos

import org.json.JSONArray
import org.json.JSONObject

/** Synthetic observations, replies and scroll receipt. The planner and Android wire checks are real. */
class Recovery180Test {
    private val guide = Grant61("org.example.fieldguide", "signed", 7, "Przewodnik", Access61.NAV)
    private val atlas = Grant61("org.example.reference", "signed", 3, "Atlas", Access61.READ)
    private val bounds = Box60(0, 100, 360, 600)
    private val title = Item60("n01", "Katalog", "TextView", "heading", Box60(0, 0, 350, 60), emptyList())
    private val scroll = Item60("n02", "", "ScrollView", "", bounds, listOf("down"))
    private val rows = listOf("Klon", "Lipa", "Sosna", "Grab", "Buk").mapIndexed { i, name ->
        Item60("n1$i", name, "View", "parent=n02", Box60(0, 100+100*i, 360, 200+100*i),
            listOf("click"), browse106 = BrowseNode106(BrowseNode106.Kind.CELL, 7, i, 8))
    }
    private val page = View60(guide.pkg, 8, 1, 360, 760, listOf(title, scroll) + rows)
    private val other = View60(atlas.pkg, 9, 5, 360, 760, listOf(title.copy(text = "Iglaste")))

    fun verify() {
        recover(changedScope = false)
        recover(changedScope = true)
        recover(changedScope = false, revise = true)
    }

    private fun recover(changedScope: Boolean, revise: Boolean = false) {
        val grants = listOf(guide, atlas).associateBy { it.alias }
        val task = Task50("Odczytaj tytuł katalogu, nazwę drzewa i dział atlasu.",
            grants.keys.map { "app_$it" } + "control61").apply {
            supports70 = true
            supports71 = true
            supportsDefer = true
            planning104 = true
            choices163 = true
            acceptControl101(0L)
        }
        fun goal(id: String, g: Grant61, objective: String, vararg deps: String) = JSONObject()
            .put("id", id).put("app", g.alias).put("objective", objective).put("dependsOn", JSONArray(deps.toList()))
        val route = JSONArray().put(goal("title", guide, "Odczytaj tytuł katalogu"))
            .put(goal("tree", guide, "Odczytaj nazwę drzewa", "title"))
            .put(goal("section", atlas, "Odczytaj dział atlasu", "title"))
        val scope = Scope61.parse(guide.alias + "|" + route, task, grants)
        val plan = checkNotNull(scope.planner)
        val run = Runtime60(scope.steps, scope.timeout, control101 = scope.control101, owner106 = true) { 0L }
        val browse = Browse106(guide, true)
        val amendments = Corrections179()
        val rejected = "Podaj skrót nazwy."
        val replacement = "Podaj pełny tytuł działu."
        var seq = 0
        fun screen(g: Grant61, v: View60, nav: Browse106?): JSONObject {
            check(scope.observe(g.alias, v, run))
            check(Controller106.observe(g, v, nav, local = false, image = false))
            val offer = Controller106.offer(g, v, run.available(v), nav, false, Owner105.Scroll())
            val key = checkNotNull(scope.correctionKey179(g.alias))
            if (revise && g == atlas) {
                val gate = Voice61Gate()
                for ((i, text) in listOf(rejected, replacement).withIndex()) {
                    val input = checkNotNull(gate.arm(null, i > 0))
                    check(gate.detect(input))
                    val turn = checkNotNull(gate.finish(input, text))
                    check(amendments.safeBeforeOperator(key, turn.text))
                    OwnerProtocol106.checkScreen(turn.packet(task.id, i+1),false,null)
                    check(gate.resolve(turn, "correct")=="correct")
                    check(scope.correct(turn.text, planning104=true) && amendments.record(key, turn.text))
                }
                gate.close()
                check(scope.correctionKey179(guide.alias)==null)
            }
            val phase = scope.phase(amendments.current(key), run, planning104 = true, choices163 = true)
            val global = Wire60.operations(v, g.mode, false).toSet()
            val ceiling = nav?.operations(v, global) ?: global.intersect(setOf("wait"))
            val ops = run.availableOps(v, ceiling, offer)
            val packet = Wire60.packet(task, ++seq, g.alias, v, run.history(), null, g, phase, offer, ops)
            val body = JSONObject(packet.toString())
            check(rejected !in body.toString() && key !in body.toString())
            check((replacement in body.toString()) == (revise && g == atlas))
            OwnerProtocol106.checkScreen(body, true, run.progress70(plan.remaining, plan.completed), choices163 = true)
            check(body.getJSONObject("task").getInt("seq") == seq)
            return body.getJSONObject("screen")
        }
        fun read(g: Grant61, v: View60, nav: Browse106?, s: JSONObject, id: String, next: String?) {
            val reply = JSONObject().put("op", "done").put("id", id)
            if (next != null) reply.put("advance", next)
            val m = Wire60.authorized(reply.toString(), v, s, choices163 = true)
            check(run.allows(v, m) && Controller106.decision(g, v, m, nav, false) == Decision60.AUTO)
            val fresh = v.copy(revision = v.revision + 1)
            check(plan.verify(g.alias, v, fresh, m, cited = true))
            if (next != null) check(run.advance(v, m))
        }
        val first = screen(guide, page, browse)
        check(!first.getJSONObject("phase").has("ready163"))
        val replaced = page.copy(revision = 2, items = listOf(title.copy(text = "Inny dział"), scroll) + rows)
        check(!plan.verify(guide.alias, page, replaced, Move60("done", title.id), cited = true))
        check(plan.completed == 0 && plan.alternatives163().isEmpty())
        read(guide, page, browse, first, title.id, guide.alias)
        val before = page.copy(revision = 2)
        val source = screen(guide, before, browse)
        val downReply = """{"op":"down","id":"n02"}"""
        val down = Wire60.authorized(downReply, before, source, choices163 = true)
        check(Controller106.decision(guide, before, down, browse, false) == Decision60.AUTO)
        check(run.reserve175(before, down))
        run.accepted(before, down)
        check(browse.accepted(before, down, 100))
        browse.scroll(Scroll106.Sample(guide.pkg, before.window, 3, 110, bounds, 0, 900, 0))
        val still = before.copy(revision = 3)
        check(run.alternative177(before, still, down, Dispatch60.ACCEPTED, plan.remaining, browse))
        val blocked = screen(guide, still, browse)
        check(blocked.getJSONArray("trail").toString().contains("bez postępu"))
        check(browse.verifiedMoves == 0 && plan.completed == 1 && !run.allows(still, down))
        check(run.pause(remaining = plan.remaining) && plan.pause())
        check(plan.context().isEmpty() && !scope.defer(guide.alias, still, run, "r1"))
        check(!plan.resume(atlas.alias))
        check(run.resume() && plan.resume(guide.alias) && plan.context().isEmpty())
        val resumed = still.copy(revision = 4)
        val fresh = screen(guide, resumed, browse)
        check(run.progress70(plan.remaining, plan.completed) == "2.2.1.1.1.1")
        check(runCatching { Wire60.authorized(downReply, resumed, fresh, choices163 = true) }.isFailure)
        val choice = fresh.getJSONObject("phase").getJSONArray("ready163")
        check(choice.length() == 1 && choice.getJSONObject(0).getString("app") == atlas.alias)
        fun select(alias: String) = Wire60.authorized(JSONObject().put("op", "defer")
            .put("choice163", choice.getJSONObject(0).getString("id")).put("advance", alias).toString(),
            resumed, fresh, choices163 = true)
        check(runCatching { select(guide.alias) }.isFailure)
        val shift = select(atlas.alias)
        if (changedScope) {
            // Same alias and package, different permissions after the decision was offered.
            val changed = atlas.copy(mode = Access61.NAV)
            check(changed.alias == atlas.alias)
            val live = scope.grants as MutableMap<String, Grant61>
            live[atlas.alias] = changed
            check(!scope.defer(guide.alias, resumed, run, shift.value))
            live[atlas.alias] = atlas
            check(!scope.defer(guide.alias, resumed, run, shift.value))
            check(plan.current?.id == "tree" && plan.completed == 1 && !run.allows(resumed, down))
            return
        }
        check(scope.defer(guide.alias, resumed, run, shift.value))
        check(!scope.defer(guide.alias, resumed, run, shift.value))
        check(!scope.observe(guide.alias, resumed, run))
        val remote = screen(atlas, other, null)
        val context = remote.getJSONObject("phase").getJSONArray("context")
        check(context.length() == 2 && context.getString(1).contains("Katalog"))
        read(atlas, other, null, remote, title.id, guide.alias)
        val back = page.copy(window = 10, revision = 7)
        val returned = Browse106(guide, true)
        val last = screen(guide, back, returned)
        check(!run.allows(back, down) && plan.current?.id == "tree")
        check(!last.toString().contains("Iglaste"))
        read(guide, back, returned, last, "n12", null)
        check(plan.outcome == Outcome61.COMPLETED && plan.completed == 3)
        val report = plan.report()
        check(report.contains("Katalog") && report.contains("Sosna") && report.contains("Iglaste"))
        check(report.indexOf("Sosna") < report.indexOf("Iglaste"))
        check(scope.correctionKey179(atlas.alias)==null)
        amendments.clear()
        task.stopResults()
    }
}

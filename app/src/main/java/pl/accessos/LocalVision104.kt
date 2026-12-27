package pl.accessos

/** A proposal can cite one passive graphic or a literal word from this task.
 * The model cannot provide an image, coordinates, a grant or a speech result.
 * The controller owns the fresh scoped consent (including OWNER 106 opt-in). */
internal class LocalVision104 private constructor(
    val access: Access96, val view: View60, val grant: Grant61, val word: String,
    private val permitted: () -> Boolean
) {
    fun current() = runCatching { permitted() }.getOrDefault(false)
    fun covers(source: View60) = view == source &&
        LocalFrame106.allowed(access,grant,source,word,this)

    companion object {
        private val separators = Regex("""[ .,;:?!„”“«»"'()]+""")
        private val punctuation = Regex("""[;„”“«»]""")
        private val nativeId = Regex("n[0-9]{2,3}")
        // Hands60 assigns n01..n160. Preserve the legacy single-node contract.
        private val mixedId = Regex("n(?:0[1-9]|[1-9][0-9]|1[0-5][0-9]|160)")
        private val passiveStates = setOf("", "focused", "heading", "focused heading")

        // Mixed screens must contain only independent native leaves. A rejected
        // sibling vetoes both OCR and a terminal reading of a different label.
        private fun safeSiblings(view: View60, image: Item60?): Boolean {
            if (view.revision < 0 || Disclosure62.restricted(view).isNotEmpty()) return false
            val ids = mutableSetOf<String>()
            val boxes = mutableListOf<Box60>()
            val labels = mutableListOf<String>()
            for (item in view.items) {
                if (!mixedId.matches(item.id) || !ids.add(item.id) || item.state !in passiveStates ||
                    !HandsPolicy60.clear(item.box,item.box,boxes)) return false
                boxes += item.box
                if (item === image) continue
                val text = item.text
                if (item != Item60(item.id,text,"TextView",item.state,item.box,emptyList()) ||
                    text.length !in 1..100 || text.any(Char::isDigit) || !Values96.safeResult(text) ||
                    !Ground60.safeLabel(text) || !LocalFrame106.publicText(text) || Explore83.riskyTitle(text))
                    return false
                labels += text
            }
            return Values96.safeTogether(labels)
        }

        fun onlyAppTitle(view:View60,name:String):Boolean {
            val item=view.items.singleOrNull() ?: return false
            return item.id=="n01" && item.text==name && item.state in setOf("","heading") &&
                item.box.bottom<=view.height/5 && HandsPolicy60.clear(item.box,
                    Box60(0,0,view.width,view.height),emptyList()) &&
                !Visual61.risky(name) && !Visual61.restrictedCaption(name) && safeSiblings(view,null)
        }

        // Observe the whole native tree before deciding whether a single
        // image survived projection. A second unlabelled sibling still counts.
        fun observed(view:View60, pictures:Int, graphic:Box60?, blocked:Boolean,
                     allowed:(View60)->Boolean):View60 {
            if (view.localOcrVeto || blocked || pictures !in 0..1 ||
                pictures==1 && graphic==null) return view.copy(localOcrVeto=true)
            if (graphic==null) return view
            val visible=view.items.filter { it.role=="ImageView" }
            if (visible.isNotEmpty())
                return if(visible.singleOrNull()?.box==graphic)view else view.copy(localOcrVeto=true)
            if(view.items.size !in 1..6 || view.items.any{it.role!="TextView"})return view
            val leaf=Item60("n"+(view.items.size+1).toString().padStart(2,'0'),"","ImageView","",graphic,emptyList())
            val mixed=view.copy(items=view.items+leaf)
            return if(area(mixed)!=null && allowed(mixed)) mixed else view
        }

        fun area(view: View60): Box60? {
            if (view.localOcrVeto || view.items.size > 7 || !Mask62.allowed(view)) return null
            if (view.items.isEmpty()) return Box60(0,0,view.width,view.height)
            val item = view.items.singleOrNull { it.role == "ImageView" } ?: return null
            if (!nativeId.matches(item.id) || item.state !in passiveStates ||
                item != Item60(item.id,"","ImageView",item.state,item.box,emptyList()) ||
                (view.items.size > 1 && !safeSiblings(view,item)) ||
                !Ground60.unmapped(view,item.box)) return null
            return item.box
        }

        fun passiveLabel(view: View60, move: Move60): Boolean =
            move == Move60("done",move.id) && view.items.size in 2..7 && area(view) != null &&
                view.items.any { it.role == "TextView" && it.id == move.id }

        // A public title may orient the listener. It never describes the pixels.
        fun headingId(view: View60): String? {
            if (view.items.size < 2 || area(view) == null) return null
            return uniqueTitle(view)
        }

        private fun uniqueTitle(view: View60): String? {
            val title = view.items.singleOrNull { "heading" in it.state.split(' ') } ?: return null
            if (title.role != "TextView") return null
            val key = ScreenIndex105.labelKey(title.text)
            if (key.isBlank() || view.items.count { ScreenIndex105.labelKey(it.text) == key } != 1) return null
            return title.id
        }

        // Called only after a completed, authorised gesture and local proof
        // of a changed target. Never infer task success from a page title.
        fun afterGesture(before: View60, after: View60, grant: Grant61): ScreenReading60? {
            if (!OwnerSurface133.eligible(grant,before) ||
                after.revision <= before.revision || !Guard60.sameObservationWindow(before, after) ||
                !ImageGate104.eligible(Access96.OWNER,grant,after) || !Mask62.sameZones(before,after) ||
                after.items.size !in 1..6 || !safeSiblings(after,null)) return null
            val id = uniqueTitle(after) ?: return null
            val source = ScreenReading60.capture(after,id) ?: return null
            val text = source.read(after) ?: return null
            if (before.items.any { ScreenIndex105.labelKey(text)==ScreenIndex105.labelKey(it.text) }) return null
            if (source.timeSensitive || text != after.items.single { it.id == id }.text ||
                Visual61.risky(text) || Visual61.restrictedCaption(text) || privateChunks(text).size != 1) return null
            return source
        }

        fun heading(view: View60): String? {
            val id = headingId(view) ?: return null
            return ScreenReading60.capture(view,id)?.read(view)?.takeIf { privateChunks(it).size == 1 }
        }

        private fun words(goal: String): List<String> {
            if (goal.length !in 1..500 || goal.any(Char::isDigit) || !LocalFrame106.publicText(goal) ||
                !Values96.safeGoal(punctuation.replace(goal, "\"")) || VoicePrivacy96.secret(goal)) return emptyList()
            val words = goal.split(separators)
            return words.filter { word -> Ocr105.localWord106(word) && words.count { it.equals(word,true) } == 1 }
        }

        private fun scope(access: Access96, view: View60, grant: Grant61, word: String, permitted: () -> Boolean) =
            LocalVision104(access,view.copy(items=view.items.toList()),grant,word,permitted)
                .takeIf { it.current() && it.covers(view) }

        fun offer(access: Access96, view: View60, grant: Grant61, goal: String, permitted: () -> Boolean) =
            area(view) != null && words(goal).isNotEmpty() && scope(access,view,grant,"",permitted) != null

        fun anchor(goal: String, value: String) = value in words(goal)

        fun accepts(view: View60, goal: String, move: Move60): Boolean {
            if (area(view) == null || words(goal).isEmpty()) return false
            if (view.items.isNotEmpty()) return view.items.any {
                it.role == "ImageView" && move == Move60("read_local",it.id)
            }
            return move == Move60("read_local") ||
                move == Move60("read_local",value=move.value) && anchor(goal,move.value)
        }

        fun request(access: Access96, view: View60, grant: Grant61, goal: String,
                    move: Move60, permitted: () -> Boolean): LocalVision104? {
            if (!accepts(view,goal,move)) return null
            return scope(access,view,grant,move.value,permitted)
        }
    }
}

/** Local speech only. This is neither proof of an action nor a model input.
 * Consume once on the main thread. A change during playback is terminal. */
internal class LocalReading104 private constructor(
    private val request: LocalVision104, private var speech: String?,
    private val now: () -> Long, private val issued: Long, private val maxStartAge: Long
) {
    private var retired = false
    fun canStart(fresh: View60?, grant: Grant61): Boolean {
        if (!current(fresh,grant)) return false
        if (now() - issued !in 0L..maxStartAge) {
            retired = true
            speech = null
        }
        return !retired
    }

    fun take(fresh: View60?, grant: Grant61): String? {
        val result = speech ?: return null
        speech = null
        return result.takeIf { canStart(fresh,grant) }
    }

    fun current(fresh: View60?, grant: Grant61): Boolean {
        if (!retired && (fresh != request.view || grant != request.grant ||
                !request.current() || now() - issued !in 0L until 15_000L)) {
            retired = true
            speech = null
        }
        return !retired
    }

    companion object {
        // Only a scope announced before local consent. An inaccessible or
        // changed window cannot be used to read even a previously visible title.
        fun orientation(request: LocalVision104, first: LocalFrame106, fresh: LocalFrame106,
                        announced: String?, checked: Long, now: () -> Long): LocalReading104? {
            val issued = now()
            if (announced == null || !request.current() || !first.orientationAllowed(request,announced,checked) ||
                !first.matches(fresh,checked) || LocalVision104.headingId(request.view) != announced) return null
            val title = LocalVision104.heading(request.view) ?: return null
            val speech = "Nie odczytałam napisu z obrazu, ale etykieta panelu to „$title”."
            return LocalReading104(request,speech,now,issued,fresh.remaining(checked))
        }

        fun confirm(request: LocalVision104, first: LocalFrame106, fresh: LocalFrame106,
                    text: String, checked: Long, now: () -> Long): LocalReading104? {
            val issued = now()
            if (!request.current() || !first.approved(request,checked) || !first.matches(fresh,checked)) return null
            val speech = Ocr105.localSpoken104(request.word,text) ?: return null
            return LocalReading104(request,speech,now,issued,fresh.remaining(checked))
        }
    }
}

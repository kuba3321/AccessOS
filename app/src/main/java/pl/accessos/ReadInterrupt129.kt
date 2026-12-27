package pl.accessos

/** One Control60, main thread only. The controller owns the session, deadline
 * and interpretation of both replies. This holds no utterance or result. */
internal class ReadInterrupt129 {
    private enum class State { NEW, READING, INTERRUPTED, CORRECTED, DONE, READY, CLOSED }
    private var state = State.NEW
    private var source: View60? = null
    private var sourceGrant: Grant61? = null

    fun open(view: View60) = begin(view,null,null)
    fun openRead(view: View60, grant: Grant61, offer: View60) = begin(view,grant,offer)

    private fun begin(view: View60, grant: Grant61?, offer: View60?): Boolean {
        if (state != State.NEW) return false
        if (!valid(view,grant,offer)) {
            stop()
            return false
        }
        // Different native actions can project to the same passive offer.
        source = view.copy(items=view.items.map { it.copy(ops=it.ops.toList()) })
        sourceGrant = grant
        state = State.READING
        return true
    }

    fun intercept(): Boolean {
        if (state != State.READING) return false
        state = State.INTERRUPTED
        return true
    }

    fun finishRead(terminalRead: Boolean) {
        if (!terminalRead) return stop()
        state = when (state) {
            State.INTERRUPTED -> State.DONE
            State.CORRECTED -> State.READY
            else -> return stop()
        }
    }

    fun corrected(): Boolean {
        state = when (state) {
            State.INTERRUPTED -> State.CORRECTED
            State.DONE -> State.READY
            else -> return false
        }
        return true
    }

    fun ready() = state == State.READY

    fun consume(view: View60) = take(view,null,null)
    fun consumeRead(view: View60, grant: Grant61, offer: View60) = take(view,grant,offer)

    private fun take(view: View60, grant: Grant61?, offer: View60?): Boolean {
        val first = source.takeIf { ready() && sourceGrant == grant }
        stop()
        return first != null && Guard60.sameObservationWindow(first,view) && first.items == view.items &&
            valid(view,grant,offer)
    }

    fun stop() {
        source = null
        sourceGrant = null
        state = State.CLOSED
    }

    private fun valid(view: View60, grant: Grant61?, offer: View60?): Boolean {
        if (view.revision < 0 || view.localOcrVeto || view.items.isEmpty() || !Mask62.allowed(view) ||
            Disclosure62.restricted(view).isNotEmpty()) return false
        if (grant != null) return offer != null && projectedRead(view,grant,offer)
        val ids = mutableSetOf<String>()
        return view.items.all { item ->
            item.id.isNotBlank() && ids.add(item.id) && item.state in listOf("","focused","heading","focused heading") &&
                item == Item60(item.id,item.text,"TextView",item.state,item.box,emptyList()) &&
                Ground60.safeLabel(item.text) && LocalFrame106.publicText(item.text)
        } && Values96.safeTogether(view.items.map { it.text })
    }

    private fun projectedRead(view: View60, grant: Grant61, offer: View60): Boolean {
        if (grant.network || grant.mode != Access61.READ || grant.autoTabs || grant.pkg != view.pkg ||
            grant.pkg in Apps60.packages.values || !Owner106.eligible(grant)) return false
        // No omitted nodes, extra actions or changes to local evidence.
        if (offer != view.copy(items=view.items.map { it.copy(ops=emptyList()) })) return false
        val originals = view.items.takeWhile { it.role != "TextLine" }
        val ids = mutableSetOf<String>()
        for (item in originals) {
            if (item.role !in roles || item.ops.any { it !in actions } ||
                item != Item60(item.id,item.text,item.role,item.state,item.box,item.ops) ||
                !nodeId.matches(item.id) || !nativeState.matches(item.state) ||
                item.state.startsWith("parent=") && item.state.substringAfter('=').substringBefore(' ') !in ids ||
                !ids.add(item.id)) return false
        }
        // Only ReadingLines may append citations with synthetic ids and states.
        if (originals.none { it.text.isNotBlank() } ||
            ReadingLines.project(grant,view.copy(items=originals)) != view) return false
        for (item in view.items) {
            if (item.text.length > 300 || item.state.length > 120) return false
            // Wire60.clean flattens each line separator. Reject other controls.
            val text = item.text.replace('\r',' ').replace('\n',' ')
            if (!OwnerProtocol106.readLabel129(item.role+" "+text+" "+item.state)) return false
        }
        return visible(offer)!=null
    }

    companion object {
        fun currentUpload(sequence: Int, initial: Int, current: Int, correcting: Boolean,
                          offeredRevision: Long, revision: Long) =
            // The voice reservation may win the race with upload one.
            // A correction pauses and resumes the same read exactly once.
            // It never relaxes the screen, profile or cancellation checks.
            sequence in 1..2 && revision == offeredRevision && (current == initial ||
                sequence == 1 && correcting && current == initial + 1)

        // Keep local evidence intact, including omitted values. Remote identifiers and
        // geometry stay in their original positions. Hidden labels are never answers.
        fun visible(offer: View60): View60? {
            if(offer.items.any { it.ops.isNotEmpty() })return null
            val labels=offer.items.map { it.text }
            fun safe(parts:List<String>)=Values96.safeTogether(parts+"")
            if(safe(labels))return offer
            if(!labels.any { it.any(Char::isDigit) } ||
                !safe(labels.map { text -> text.filterNot(Char::isDigit) }))return null
            val masked=offer.items.map { if(it.text.any(Char::isDigit))it.copy(text="") else it }
            val remaining=masked.map { it.text }.filter { it.isNotBlank() }
            if(remaining.isEmpty() || !safe(remaining))return null
            return offer.copy(items=masked)
        }

        fun citable(visible:View60,id:String)=visible.items.singleOrNull { it.id==id }?.text?.isNotBlank()==true

        private val roles = setOf("TextView","View","Button","LinearLayout","RelativeLayout","FrameLayout",
            "ScrollView","HorizontalScrollView","RecyclerView","ListView","GridView")
        private val actions = setOf("click","long","up","down","left","right")
        private val nodeId = Regex("n[0-9]{2,3}")
        private val nativeState = Regex("(?:parent=n[0-9]{2,3} ?)?(?:disabled ?)?(?:selected ?)?(?:focused ?)?(?:heading)?")
    }
}

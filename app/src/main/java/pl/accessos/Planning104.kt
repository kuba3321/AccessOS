package pl.accessos

/** An extra checkpoint may collect evidence in its parent's application.
 * It cannot grant an operation, widen a disclosure or acknowledge a side effect. */
internal object Planning104 {
    fun guard(grant: Grant61, view: View60, move: Move60): Boolean {
        if (view.pkg!=grant.pkg || grant.network || grant.assisted95 || view.dialog ||
            !Guard60.safe(view) || !grant.allows(move.op)) return false
        return when(move.op) {
            "abort","wait" -> move==Move60(move.op)
            "done" -> move==Move60("done",move.id) && ScreenReading60.capture(view,move.id)!=null
            "click" -> {
                val item=view.items.singleOrNull { it.id==move.id } ?: return false
                move==Move60("click",item.id) && item.verifiedTab && item.role=="Tab" &&
                    item.ops==listOf("click") && Guard60.distinct(view,item) &&
                    Guard60.classify(item,"click",grant,view)==Decision60.AUTO
            }
            else -> false
        }
    }

    fun readOffer(grant:Grant61, view:View60, available:View60) =
        available.copy(items=available.items.map { item ->
            val canSwitch=item.verifiedTab && "click" in item.ops && guard(grant,view,Move60("click",item.id))
            item.copy(ops=if(canSwitch)listOf("click") else emptyList())
        })

    /** Two fresh samples are still required. Ignore only passive ticking digits
     * when waiting for a layout. Neither a proof nor a dispatch uses this test. */
    fun settled(previous:View60?, latest: View60): Boolean {
        if (previous==null || latest.dialog || !Guard60.sameObservationWindow(previous,latest) ||
            previous.items.size!=latest.items.size || !Guard60.safe(previous) || !Guard60.safe(latest)) return false
        return latest.items.indices.all { i ->
            val a=previous.items[i]
            val b=latest.items[i]
            a==b || b.role in setOf("Chronometer","TextClock") && b.ops.isEmpty() && !b.editable &&
                a.copy(text=b.text)==b && a.text.replace(Regex("[0-9]"),"#")==b.text.replace(Regex("[0-9]"),"#")
        }
    }
}

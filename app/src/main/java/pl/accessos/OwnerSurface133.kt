package pl.accessos

/** Local ceiling only. App identity comes from the current signed grant,
 * never from a title. No node is removed from the actuator or the checker. */
internal object OwnerSurface133 {
    private val gestures174=setOf("tap_image","hold_image","swipe_up","swipe_down","swipe_left","swipe_right","drag_slider")
    private val passive174=setOf("View","TextView","ImageView","LinearLayout","FrameLayout","RelativeLayout")
    fun passiveRole174(role:String)=role in passive174

    // This ceiling is separate from the QA canvas protocol. The controller
    // checks the live grant and the one-use confirmation for this exact move.
    fun eligible174(grant:Grant61,view:View60):Boolean {
        if(grant.mode!=Access61.NAV || grant.network || grant.assisted95 || grant.autoTabs || grant.publicOnly157 ||
            grant.pkg!=view.pkg || grant.pkg in Apps60.packages.values || view.dialog || view.localOcrVeto ||
            view.omitted161.isNotEmpty() || view.proof173!=null || !Mask62.whole171(view) ||
            !ImageGate104.eligible(Access96.OWNER,grant,view,hybrid149=true))return false
        return view.items.all { i ->
            passiveRole174(i.role) && PublicNumbers149.plainState(i.state) &&
                i==Item60(i.id,i.text,i.role,i.state,i.box,emptyList()) &&
                !Visual61.risky(i.text) && !HandsPolicy60.authorization171(i.text) &&
                !PublicNumbers149.sensitiveContext(i)
        }
    }

    fun permits174(grant:Grant61,view:View60,move:Move60):Boolean {
        val box=move.box ?: return false
        if(move.op !in gestures174 || move.id.isNotEmpty() || move.chart!=null ||
            !eligible174(grant,view) || !Ground60.unmapped(view,box) ||
            !Visual61.proposal174(view,move) || HandsPolicy60.authorization171(move.value))return false
        val area=Box60(0,0,view.width,view.height)
        return view.items.all { i ->
            // Only a blank passive canvas may contain the entire target.
            // An Android label anywhere else is never a pixel-only control.
            !i.text.trim().equals(move.value.trim(),ignoreCase=true) &&
                (HandsPolicy60.clear(box,area,listOf(i.box)) ||
                    i.text.isEmpty() && i.role in setOf("View","ImageView") &&
                    i.state in setOf("","focused") && HandsPolicy60.clear(box,i.box,emptyList()))
        }
    }

    fun eligible(grant:Grant61,view:View60):Boolean {
        if(grant.pkg!=view.pkg || grant.mode!=Access61.NAV || view.dialog || view.revision<0 ||
            view.localOcrVeto || !ImageGate104.eligible(Access96.OWNER,grant,view))return false
        if(view.items.isEmpty())return LocalVision104.area(view)!=null
        return LocalVision104.onlyAppTitle(view,grant.label)
    }

    fun permits(grant:Grant61,view:View60,move:Move60):Boolean {
        val box=move.box ?: return false
        if(move.id.isNotEmpty() || move.op !in OwnerProtocol106.GESTURES127 || move.op=="read_chart" ||
            !eligible(grant,view) || !Ground60.unmapped(view,box))return false
        // Reserve the entire title band including the space on either side.
        // Shape63 keeps the measured slider track inside the proposed box.
        return view.items.isEmpty() || box.top>=view.height/4
    }
}

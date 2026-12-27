package pl.accessos

/** Ceiling shared by the advertised actions, decision and actuator. Image
 * reads have a disjoint contract, never a fallback for an absent grant. */
internal object Controller106 {
    // Never call the normal hybrid offer or image gate for a search field.
    // The full second local observation must equal the first before Wire60
    // can project just the blank write-only slot. Results have a separate receipt.
    fun observeSearch176(g:Grant61,v:View60,browse:Browse106?,live:()->Boolean) =
        browse?.observeSearch176(g,v,live)==true

    fun offerSearch176(g:Grant61,v:View60?,available:View60,browse:Browse106?):View60? {
        if (browse==null || !browse.searchCurrent176(g,v,offer=true) || v==null) return null
        val field=BrowsePage106.emptySearch176(g,v)
        if (field==null || available.copy(items=v.items)!=v || available.items.size!=v.items.size ||
            available.items.indices.any { i ->
                val original=v.items[i]
                val item=available.items[i]
                item.copy(ops=original.ops)!=original || original.ops.filter { it in item.ops }!=item.ops ||
                    item.id==field.id && "set_text" !in item.ops
            }) {
            browse.stop()
            return null
        }
        return v.copy(items=listOf(field.copy(ops=listOf("set_text"))))
    }

    fun permitsSearch176(g:Grant61,v:View60,m:Move60,browse:Browse106?,goal:String) =
        browse?.searchCurrent176(g,v,offer=false)==true && Search152.permits(g,v,m,goal,network176=g.network)

    // The public-network profile is a separate ceiling. Never feed its
    // grant to Owner105 or infer an image, form or control permission.
    internal fun networkGrant(g:Grant61) = g.network && !g.assisted95 && !g.autoTabs &&
        g.mode in setOf(Access61.READ,Access61.NAV) && g.pkg !in Apps60.packages.values && Owner106.eligible(g)

    internal fun networkPage(g:Grant61,v:View60,hybrid149:Boolean=false):Boolean = networkGrant(g) && v.pkg==g.pkg &&
        ImageGate104.public149(v,hybrid149) && v.items.all { i ->
            id.matches(i.id) && !i.pager105 && i.role!="ViewPager" && !i.verifiedWrite &&
                !i.editable && !i.emptyEditor && !i.searchField && i.editorText==null && i.editorHint==null
        }

    // A public picture of a control grants neither a native state citation
    // nor an action. Keep its original node in the exact local observation.
    internal fun visualControl149(i:Item60) = i.linkedLabel138!=null || ImageGate104.passiveControl149(i)

    // Veto only. Wire and dispatch both have the original traversal. A virtual
    // child can claim a native class or bounds outside its web parent.
    internal fun nativeTarget158(v:View60,i:Item60):Boolean {
        if (v.items.none { it.role.endsWith("WebView",true) }) return true
        return isolatedTarget159(v,i) { it.role.endsWith("WebView",true) }
    }

    // Structural ceiling only. Browse106 owns the live permission and
    // requires an observed document capable of proving a directional change.
    internal fun webHost175(g:Grant61,v:View60,m:Move60):Boolean {
        if (g.pkg!=v.pkg || g.mode!=Access61.NAV || g.autoTabs || g.assisted95 || g.publicOnly157 ||
            m.op !in setOf("up","down") || m!=Move60(m.op,m.id) ||
            v.items.any { it.role=="Tab" || it.webTab165!=null } || !WebScroll175.permits(v,m)) return false
        val host=v.items.singleOrNull { it.id==m.id && it.role=="WebView" } ?: return false
        return Guard60.classify(host,m.op,g,v)==Decision60.AUTO
    }

    // Only the native target can act. Controls, their labels and descendants
    // are evidence, never authority. Test the complete traversal, not the projection.
    internal fun isolatedTarget159(v:View60,i:Item60,blocked:(Item60)->Boolean=::visualControl149):Boolean {
        val source=v.items.singleOrNull { it.id==i.id } ?: return false
        if (source.copy(ops=i.ops)!=i || source.ops.filter { it in i.ops }!=i.ops ||
            source.editable || source.pager105 || visualControl149(source)) return false
        val click=source.ops==listOf("click") && source.browse106?.kind in setOf(
            BrowseNode106.Kind.NAVIGATION,BrowseNode106.Kind.ROW,BrowseNode106.Kind.CELL)
        val scroll=source.role in setOf("ListView","RecyclerView","GridView","ScrollView") &&
            source.ops.isNotEmpty() && source.ops.all { it=="up" || it=="down" }
        if (!click && !scroll) return false
        val seen=mutableSetOf<String>()
        val restricted=mutableSetOf<String>()
        val destination=mutableSetOf<String>()
        for (node in v.items) {
            val parent=node.state.substringBefore(' ').takeIf { it.startsWith("parent=") }?.removePrefix("parent=")
            if (parent!=null && parent !in seen || !seen.add(node.id)) return false
            if (node.id==source.id || parent in destination) destination.add(node.id)
            if (blocked(node) || parent in restricted) {
                if (node.id in destination || !HandsPolicy60.clear(source.box,source.box,listOf(node.box))) return false
                restricted.add(node.id)
            }
        }
        return true
    }

    // A narrower subset of an already offered ASK. Require a native flat,
    // non-selectable collection, independent heading and no other actions.
    // Control60 separately binds the broad consent and both pixel samples.
    internal fun routine172(g:Grant61,v:View60,m:Move60,browse:Browse106?):Boolean {
        if(browse?.hybrid149!=true || !browse.covers(g) || g.mode!=Access61.NAV ||
            m!=Move60("click",m.id) || v.dialog || v.omitted161.isNotEmpty() ||
            decision(g,v,m,browse,false,imageSession157=true)!=Decision60.ASK)return false
        val target=v.items.singleOrNull { it.id==m.id } ?:return false
        if(target.browse106?.kind!=BrowseNode106.Kind.CELL || !HybridTarget151.supports(v) ||
            !HybridTarget151.candidate(v,target))return false
        val root=v.items.singleOrNull { it.role=="ListView" || it.role=="RecyclerView" } ?:return false
        if(root!=Item60(root.id,"",root.role,"",root.box,root.ops) || root.ops.any { it!="up" && it!="down" })
            return false
        val rows=v.items.filter { it.state=="parent="+root.id }.sortedBy { it.box.top }
        if(target !in rows || !BrowseNode106.indexedRun(rows.mapNotNull { it.browse106 },rows.size) ||
            rows.any { it!=Item60(it.id,it.text,it.role,it.state,it.box,listOf("click"),browse106=it.browse106) ||
                BrowsePage106.destination(it.text)!=it.text || Visual61.risky(it.text) })return false
        val rest=v.items.filterNot { it==root || it in rows }
        return rest.count { it.state=="heading" }==1 && rest.all {
            it==Item60(it.id,it.text,"TextView",it.state,it.box,emptyList()) &&
                it.state in setOf("","heading") && Ground60.safeLabel(it.text) && !Visual61.risky(it.text)
        }
    }

    private fun networkDecision(g:Grant61,v:View60,m:Move60,browse:Browse106?):Decision60 {
        if(m.op !in setOf("wait","abort","done","up","down","click","back") ||
            m!=Move60(m.op,m.id) || !g.allows(m.op))return Decision60.DENY
        if(browse!=null)return browse.decision(v,m)
        if(m.op=="wait" || m.op=="abort")return if(m.id.isEmpty())Decision60.AUTO else Decision60.DENY
        val i=v.items.singleOrNull { it.id==m.id } ?:return Decision60.DENY
        if(visualControl149(i))return Decision60.DENY
        if(m.op=="done" && !Explore83.riskyTitle(i.text) && ScreenReading60.capture(v,i.id)!=null)return Decision60.AUTO
        if(v.items.any(::visualControl149) || !nativeTarget158(v,i))return Decision60.DENY
        if(m.op in setOf("up","down") && i.role in setOf("ListView","RecyclerView","GridView","ScrollView") &&
            Guard60.classify(i,m.op,g,v)==Decision60.AUTO)return Decision60.AUTO
        return Decision60.DENY
    }

    // A public canvas is not a failed traversal. It may start a separately
    // authorised, read-only observation, never confirm a navigation step.
    fun observe(g:Grant61,v:View60,browse:Browse106?,local:Boolean,image:Boolean,controls:Boolean=false):Boolean {
        // DEV also passes through here without a Browse106. Without an
        // active route, only OWNER's offer and decision apply this ceiling.
        if(browse==null)return true
        if(!browse.covers(g) || !Privacy91.windowAllowed(g.pkg,v))return false
        if(browse.hybrid149) {
            if(!image || local || controls)return false
            // Only a genuinely empty first frame is exclusively visual.
            // Even a single public heading needs a live page for done.
            if(browse.initialObservation && v.items.isEmpty())
                return ImageGate104.eligible(Access96.OWNER,g,v,hybrid149=true)
            return browse.observe(v)
        }
        if(g.network && (local || image || controls))return false
        if(browse.initialObservation && (local || image && v.items.size<=1) && LocalVision104.area(v)!=null)return true
        if(controls && v.items.any { it.slider!=null } &&
            publicControls(g,v) && v.items.any { control(g,v,it) })
            return browse.observeControls(v)
        return browse.observe(v)
    }

    private fun editable(g:Grant61,v:View60,i:Item60)=g.allows("set_text") && !v.items.any { it.pager105 } &&
        "set_text" in i.ops && Fields63.offer(v,i) && Guard60.classify(i,"set_text",g,v)==Decision60.ASK

    private val id=Regex("n[0-9]{2,3}")
    private val switches=setOf("Switch","CheckBox","ToggleButton")
    private val sliders=setOf("SeekBar","Slider")
    private val changes=setOf("toggle","progress")
    // Match the word boundaries used by proposal106 on the server, including
    // punctuation and locally escaped accessibility descriptions.
    private val blockedState = Regex("""(?<![A-Za-z0-9_])(?:disabled|masked|editable|interactive|heading|selected)(?![A-Za-z0-9_])""")

    private fun publicControls(g:Grant61,v:View60):Boolean {
        if(g.network || !Owner106.eligible(g) || g.mode!=Access61.NAV || g.pkg in Apps60.packages.values ||
            v.pkg!=g.pkg || v.revision<0 || !Mask62.allowed(v) ||
            v.items.distinctBy { it.id }.size!=v.items.size ||
            Disclosure62.restricted(v)!=v.items.filter { it.editable })return false
        return v.items.all { i ->
            id.matches(i.id) && !i.pager105 && !i.role.endsWith("WebView") && i.role!="ocr" &&
                LocalFrame106.publicText(i.text+" "+i.state) && !Visual61.risky(i.text+" "+i.state) &&
                if(i.editable) i.editorText==null && Fields63.offer(v,i)
                else !i.emptyEditor && !i.searchField && i.editorText==null && i.editorHint==null
        }
    }

    // On a detail route every action must already be a permitted native control.
    // The title and an independent passive description must prove the transition.
    fun controlDetail(g:Grant61,v:View60):Boolean = publicControls(g,v) &&
        v.items.any { it.slider!=null } && v.items.count { it.state=="heading" }==1 &&
        v.items.all { i ->
            !i.editable && i.browse106==null &&
                if(i.ops.isEmpty()) i == Item60(i.id,i.text,"TextView",i.state,i.box,emptyList()) && i.state in setOf("","heading") &&
                    i.text.isNotBlank() && Ground60.safeLabel(i.text) &&
                    !Explore83.riskyTitle(i.text) && HandsPolicy60.clear(i.box,Box60(0,0,v.width,v.height),
                        v.items.filter { it!=i }.map { it.box })
                else control(g,v,i)
        }

    // StateDescription is untrusted. Only the native flag or the exact
    // RangeInfo prefix supplies a value. A second structural token is ambiguous.
    internal fun state(i:Item60,op:String):Boolean {
        val raw=if(i.state.startsWith("parent="))i.state.substringAfter(' ',"") else i.state
        val prefix=when(op) {
            "toggle" -> raw.substringBefore(' ').takeIf { i.role in switches && i.slider==null &&
                it in setOf("checked=true","checked=false") }
            "progress" -> i.slider?.takeIf { it.valid && i.role in sliders }?.description()
            else -> null
        } ?:return false
        val facts=if(op=="progress") raw.removePrefix("focused ") else raw
        if(facts==prefix)return true
        if(!facts.startsWith("$prefix "))return false
        val description=facts.removePrefix("$prefix ")
        return '=' !in description && Ground60.safeLabel(description) &&
            !blockedState.containsMatchIn(description)
    }

    private fun control(g:Grant61,v:View60,i:Item60):Boolean {
        val op=i.ops.singleOrNull() ?:return false
        if(op !in changes || !g.allows(op) || i.editable || i.verifiedWrite || i.externalTab || i.verifiedTab ||
            i.state.length>120 || !state(i,op) || !Ground60.safeLabel(i.text) || i.text.length>64 ||
            !Guard60.distinct(v,i) ||
            Guard60.classify(i,op,g,v)!=Decision60.ASK)return false
        val parent=if(i.state.startsWith("parent=")) {
            val name=i.state.substringBefore(' ').removePrefix("parent=")
            v.items.takeWhile { it!=i }.singleOrNull { it.id==name && !it.editable &&
                it.role in setOf("LinearLayout","FrameLayout","RelativeLayout","ScrollView","RecyclerView","ListView") &&
                it.ops.all { op -> op=="up" || op=="down" } } ?: return false
        } else null
        val label=ScreenIndex105.labelKey(i.text)
        val unique=if(i.linkedLabel138!=null) ControlLabel138.valid(v,i)
            else v.items.count { ScreenIndex105.labelKey(it.text)==label }==1
        return unique &&
            HandsPolicy60.clear(i.box,parent?.box ?: i.box,v.items.filter { it!=i && it!=parent }.map { it.box })
    }

    fun decision(g:Grant61,v:View60,m:Move60,browse:Browse106?,edit:Boolean,controls:Boolean=false,local:Boolean=false,
                 imageSession157:Boolean=false):Decision60 {
        if(!Owner106.eligible(g) || v.pkg!=g.pkg || v.dialog || !Guard60.safe(v) ||
            !g.allows(m.op) || browse?.covers(g)==false) return Decision60.DENY
        if(g.network)return if(edit || controls || local || !networkPage(g,v,imageSession157 || browse?.hybrid149==true))Decision60.DENY
            else networkDecision(g,v,m,browse)
        if(browse?.hybrid149==true)return if(edit || controls || local)Decision60.DENY else browse.decision(v,m)
        if(g.pkg in Apps60.packages.values)
            return if(Planning104.guard(g,v,m))Decision60.AUTO else Decision60.DENY
        if(browse?.multipleFields==true || browse?.restoredDown166(v)!=null)return browse.decision(v,m)
        if(browse==null && m.op !in setOf("wait","done","abort") &&
            v.items.any { it.role.endsWith("WebView",true) } && (m.op !in setOf("up","down") ||
                v.items.singleOrNull { it.id==m.id }?.let { nativeTarget158(v,it) }!=true))return Decision60.DENY
        if(Guard60.pager106(v) && m.op !in setOf("wait","done","abort")) {
            if (browse!=null && m==Move60("back")) return browse.decision(v,m)
            val root=v.items.singleOrNull { it.id==m.id } ?:return Decision60.DENY
            if(browse==null || m!=Move60(m.op,m.id) ||
                Guard60.classify(root,m.op,g,v)!=Decision60.AUTO)return Decision60.DENY
            return browse.decision(v,m)
        }
        if(browse!=null && v.items.any { it.slider!=null } && !controls &&
            m.op !in setOf("back","abort")) return Decision60.DENY
        // An initial controls-only observation is not a navigation page. Cite only
        // a native control that was eligible for that exact, still permitted view.
        if(m.op=="done" && browse?.controlsPage(v)==true) {
            val i=v.items.singleOrNull { it.id==m.id } ?:return Decision60.DENY
            return if(controls && publicControls(g,v) && control(g,v,i) && Owner105.permits(g,v,m))
                Decision60.AUTO else Decision60.DENY
        }
        if(m.op in changes) {
            if(!controls || browse?.controlsCurrent(v)==false || !publicControls(g,v))return Decision60.DENY
            val i=v.items.singleOrNull { it.id==m.id } ?:return Decision60.DENY
            return if(i.ops==listOf(m.op) && control(g,v,i) && m==Move60(m.op,m.id,m.value) &&
                (if(m.op=="toggle")m.value.isEmpty() else Slider62.permits(i,m.value))) Decision60.ASK
                else Decision60.DENY
        }
        if(edit && m.op=="set_text" && m==Move60(m.op,m.id,m.value) &&
            Fields63.safeValue(m.value,m.value.length>Fields63.LEGACY_LIMIT) &&
            v.items.singleOrNull { it.id==m.id }?.let { editable(g,v,it) }==true)return Decision60.ASK
        if(local && browse?.initialObservation==true && LocalVision104.passiveLabel(v,m) &&
            Owner105.permits(g,v,m))return Decision60.AUTO
        if(browse!=null)return browse.decision(v,m)
        return if(Owner105.permits(g,v,m))Decision60.AUTO else Decision60.DENY
    }

    fun applied(g:Grant61,before:View60,after:View60,m:Move60,controls:Boolean):Boolean {
        if(m.op !in changes || decision(g,before,m,null,false,controls)!=Decision60.ASK ||
            after.revision<=before.revision || !Guard60.applied(before,after,m) || !publicControls(g,after))
            return false
        val old=before.items.single { it.id==m.id }
        val changed=after.items.single { it.id==m.id }
        fun parent(i:Item60)=i.state.substringBefore(' ').takeIf { it.startsWith("parent=") }
        if(parent(old)!=parent(changed) || !control(g,after,changed))return false
        val expected=before.copy(revision=after.revision,items=before.items.map {
            if(it==old)old.copy(state=changed.state,slider=changed.slider) else it
        })
        if(expected==after)return true
        if(m.op!="progress")return false
        val prior=indicator153(before,old) ?:return false
        val fresh=indicator153(after,changed) ?:return false
        return prior.copy(text=fresh.text)==fresh && prior.text.endsWith('%')==fresh.text.endsWith('%') &&
            expected.copy(items=expected.items.map { if(it==prior)fresh else it })==after
    }

    // Guard60 already proved the requested native RangeInfo change. Only
    // tolerate a second rendering of that exact value in a dedicated group.
    // A numeric label by itself, proximity or traversal order proves nothing.
    private fun indicator153(v:View60,slider:Item60):Item60? {
        val range=slider.slider ?:return null
        if(range.step!=1f || v.localOcrVeto ||
            v.items.any { it.editable } || slider!=Item60(slider.id,slider.text,slider.role,slider.state,
                slider.box,listOf("progress"),slider=range,linkedLabel138=slider.linkedLabel138))return null
        val link=slider.state.substringBefore(' ')
        val group=v.items.singleOrNull { link=="parent="+it.id } ?:return null
        if(group.role !in setOf("LinearLayout","FrameLayout","RelativeLayout") ||
            group!=Item60(group.id,group.text,group.role,"",group.box,emptyList()) ||
            group.text.isNotEmpty() && !Ground60.safeLabel(group.text))return null
        // control() validated the optional Android labelFor relationship
        // independently in both observations. Its text must remain unchanged.
        val children=v.items.filter { it.state.substringBefore(' ')==link }
        val value=children.singleOrNull { it!=slider && it.box!=slider.linkedLabel138 } ?:return null
        if(!Ground60.safeLabel(value.text) || value!=Item60(value.id,value.text,"TextView",link,value.box,emptyList()) ||
            v.items.drop(v.items.indexOf(group)+1).take(children.size)!=children ||
            v.items.any { node -> children.any { node.state.substringBefore(' ')=="parent="+it.id } } ||
            !HandsPolicy60.clear(value.box,group.box,children.filter { it!=value }.map { it.box }) ||
            !HandsPolicy60.clear(group.box,group.box,v.items.filter { it!=group && it !in children }.map { it.box }))
            return null
        val number=range.current.toInt().toString()
        return value.takeIf { it.text==number || range.min==0f && range.max==100f && it.text=="$number%" }
    }

    fun offer(g:Grant61,v:View60,available:View60,browse:Browse106?,edit:Boolean,scroll:Owner105.Scroll,
              controls:Boolean=false,imageSession157:Boolean=false):View60 {
        if(!Owner106.eligible(g) || v.pkg!=g.pkg || v.dialog || !Guard60.safe(v) ||
            browse?.covers(g)==false)return v.copy(items=emptyList())
        if(g.network && (edit || controls || !networkPage(g,v,imageSession157 || browse?.hybrid149==true)))return v.copy(items=emptyList())
        if(g.pkg in Apps60.packages.values)return Planning104.readOffer(g,v,available)
        if((controls || g.network) && (available.copy(items=v.items)!=v || available.items.size!=v.items.size ||
            available.items.indices.any { n ->
                val source=v.items[n]
                val item=available.items[n]
                item.copy(ops=source.ops)!=source || source.ops.filter { it in item.ops }!=item.ops
            }))return v.copy(items=emptyList())
        if(browse?.hybrid149==true)return if(edit || controls)v.copy(items=emptyList()) else browse.offer(v,available)
        if(browse?.restoredDown166(v)!=null)return browse.offer(v,available)
        if(g.network)return browse?.offer(v,available) ?: available.copy(items=available.items.mapIndexedNotNull { n,item ->
            if(visualControl149(v.items[n]))return@mapIndexedNotNull null
            item.copy(ops=item.ops.filter { op ->
                val move=Move60(op,item.id)
                op in setOf("up","down") && networkDecision(g,v,move,null)==Decision60.AUTO && scroll.allows(v,move)
            })
        })
        if(browse!=null && !controls && v.items.any { it.slider!=null })return v.copy(items=emptyList())
        val base=browse?.offer(v,available) ?: Owner105.offer(g,v,available,scroll)
        if(browse==null && v.items.any { it.role.endsWith("WebView",true) })return base.copy(items=base.items.map { i ->
            i.copy(ops=i.ops.filter { (it=="up" || it=="down") && nativeTarget158(v,i) })
        })
        if(browse?.multipleFields==true)return base
        if(Guard60.pager106(v))return base
        val enabled=controls && browse?.controlsCurrent(v)!=false && publicControls(g,v)
        if(!edit && !enabled)return base
        val items=base.items.associateBy { it.id }
        return v.copy(items=available.items.mapNotNull { item->
            val source=v.items.singleOrNull { it.id==item.id } ?:return@mapNotNull null
            if(edit && "set_text" in item.ops && editable(g,v,source))source.copy(ops=listOf("set_text"))
            else if(enabled && item.ops==source.ops && control(g,v,source))source
            else items[item.id]
        })
    }
}

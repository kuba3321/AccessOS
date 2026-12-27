package pl.accessos

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

internal object Apps60 {
    val packages=mapOf("clock" to "com.android.deskclock","calendar" to "com.android.calendar","music" to "com.android.music")
    val supported get()=Build.VERSION.SDK_INT>=34 && BuildConfig.BUILD_TYPE in setOf("pilot","mobileQa")
    fun consented(c:Context)=supported && Registry61.enabled(c)
    fun set(c:Context,on:Boolean)=Registry61.enable(c,on)
    fun launch(pm:PackageManager,pkg:String):Intent? {
        pm.getLaunchIntentForPackage(pkg)?.let{return it.takeIf{candidate->candidate.component?.packageName==pkg}}
        if(pkg!=packages["music"])return null
        // Some system music packages expose only the official picker. No URI grants.
        val pick=Intent(Intent.ACTION_PICK).setType(MediaStore.Audio.Media.CONTENT_TYPE).setPackage(pkg)
        val component=pick.resolveActivity(pm)?.takeIf{it.packageName==pkg}?:return null
        return pick.setComponent(component)
    }
    // Older turns and saved local cases share this ceiling. OWNER106 grants
    // are never inherited by DEV or a previous pairing, even on a resume.
    fun legacyGrants(c:Context,scope:Access96):Map<String,Grant61> =
        Registry61.grants(c).filterValues { scope.permits(it) && Registry61.record106(c,it)==null }
            .takeIf { it.size<=8 } ?: emptyMap()
    fun grants(c:Context,scope:Access96=Access96.current(c)):List<String>{
        if(!consented(c)||NavService.current==null||!c.dailyUnlocked())return emptyList()
        // A 106 task is constructed by Owner106 with the complete bound scope.
        val allowed=legacyGrants(c,scope)
            .keys.sorted().map{"app_"+it}
        return if(allowed.isEmpty() || scope!=Access96.DEV)allowed else allowed+"control61"
    }
}
internal enum class Decision60 { DENY, ASK, AUTO }
internal object Guard60 {
    private val secret=Regex("""(?i)hasł|password|passkey|passcode|kod weryfik|verification code|one.time|authenticat|uwierzytel|logowanie|sign in|log in|zaloguj|\b(pin|otp|totp|2fa|cvv)\b|\b\d{6,}\b|\S+@\S+""")
    private val blocked=Regex("""(?i)wyczyść|wykasuj|clear data|przelew|usuń|wyślij|delete|remove|send|buy|zapłać|płatność|allow|grant|zezwól|share|udostępnij|konto|account|reset|factory|restore|erase|instal|purchase|pay now""")
    private fun canonical(s:String)=java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC)
        .lowercase(java.util.Locale.ROOT).replace(Regex("""\p{Cf}"""),"")
    fun blockedLabel(s:String)=blocked.containsMatchIn(canonical(s))
    fun privateText(s:String)=secret.containsMatchIn(canonical(s)) || SecureIdentity62.protected(s)
    fun pager106(view:View60)=view.items.any { it.browse106?.kind==BrowseNode106.Kind.PAGER }

    // The native actuator checks structure alone after Controller106 has
    // validated the current grant and Browse106's one-use proposal.
    private fun pageAction(i:Item60,op:String,g:Grant61?,view:View60?):Boolean {
        val marker=i.browse106 ?: return false
        return marker.kind==BrowseNode106.Kind.PAGER && marker.group>0 && i.pager105 &&
            i.role=="ViewPager" && !i.editable && i.slider==null && !i.verifiedTab && !i.externalTab &&
            op in i.ops && i.ops.size in 1..2 && i.ops.distinct().size==i.ops.size &&
            i.ops.all { it=="left" || it=="right" } &&
            view!=null && view.revision>=0 && Mask62.allowed(view) &&
            (g==null || g.mode==Access61.NAV && g.autoTabs && !g.network && view.pkg==g.pkg && Owner106.eligible(g)) &&
            view.items.singleOrNull { it.browse106?.kind==BrowseNode106.Kind.PAGER }==i &&
            view.items.count { it.id==i.id }==1 && Disclosure62.restricted(view).isEmpty()
    }

    fun classify(i:Item60,op:String,g:Grant61?=null,view:View60?=null)=
        Policy93.classify(evaluate(i,op,g,view),op)
    private fun evaluate(i:Item60,op:String,g:Grant61?,view:View60?):Decision60 {
        if(g?.allows(op)==false || "masked" in i.state.split(' '))return Decision60.DENY
        if(g?.network==true && view?.dialog==true && op !in listOf("up","down","left","right"))return Decision60.DENY
        if(op !in i.ops || privateText(i.text+" "+i.state))return Decision60.DENY
        if(Visual61.risky(i.text+" "+i.state) &&
            !(i.role=="WebView" && op in setOf("up","down") && view!=null &&
                WebScroll175.passiveDocument(view) && WebScroll175.target(view,i)))return Decision60.DENY
        if(i.browse106?.kind==BrowseNode106.Kind.PAGER || view!=null && pager106(view))
            return if(pageAction(i,op,g,view)) Decision60.AUTO else Decision60.DENY
        if(i.editable || op=="set_text"){
            return if(op=="set_text" && i.editable && i.emptyEditor && g!=null && !g.network && view!=null &&
                g.pkg==view.pkg && !view.dialog && i.text.length in 1..64 && !Mask62.risk(i.text+" "+i.state) &&
                Fields63.offer(view,i)) Decision60.ASK else Decision60.DENY
        }
        if(op in listOf("up","down","left","right"))return Decision60.AUTO
        if(op=="click" && (i.verifiedTab || i.externalTab) && Explore83.riskyTitle(i.text))return Decision60.DENY
        if(op=="click" && view!=null && g!=null && PublicAccess62.canSwitch(view,i,g))return Decision60.AUTO
        if(op=="click"&&i.verifiedTab&&view?.dialog!=true&&i.role=="Tab"&&i.text.isNotBlank())return Decision60.AUTO
        return Decision60.ASK
    }
    fun safe(view:View60)=SecureIdentity62.inspect(view)==IdentityDisposition62.PUBLIC && view.width>0 && view.height>0
    fun boundary(event:Int,change:Int)=event!=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
        change!=AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT
    fun sameRead(previous:View60,fresh:View60?)=fresh==previous
    fun sameObservationWindow(previous: View60, fresh: View60?) =
        fresh != null && fresh.revision >= previous.revision &&
            previous.copy(revision = fresh.revision, items = fresh.items) == fresh
    fun distinct(v:View60,i:Item60)=i.text.isNotBlank() && v.items.count {
        it.ops.isNotEmpty() && it.text.trim().equals(i.text.trim(),true)
    }==1
    fun visualText(v:View60,text:String,box:Box60):Pair<String,Boolean>{
        require(text.isNotBlank() && !privateText(text))
        val matched=Ground60.reading(v,text,box)
        return if(matched!=null && matched.role!="ocr")Pair(text,true)
            else Pair("To interpretacja obrazu. Mogę się mylić. "+text,false)
    }
    fun applied(before:View60,after:View60,m:Move60,extendedEditor:Boolean=false):Boolean {
        if(before.pkg!=after.pkg || before.window!=after.window || before.window162!=after.window162)return false
        val old=before.items.singleOrNull{it.id==m.id}?:return false
        val item=after.items.singleOrNull{it.id==m.id}?:return false
        if(old.role!=item.role||m.op !in old.ops)return false
        if(old.box!=item.box && !(m.op=="set_text" && old.nativeSearch152 && item.nativeSearch152 &&
            old.searchField && Guard60.sameObservationWindow(before,after) &&
            HandsSearch176.afterEntry(old.box,item.box)))return false
        if(m.op=="set_text")return old.emptyEditor && old.editorText==null && !item.emptyEditor && item.editable &&
            item.searchField==old.searchField && item.editorHint==old.editorHint && item.editorText==m.value &&
            (!extendedEditor || !old.searchField && !after.dialog && before.width==after.width && before.height==after.height) &&
            Fields63.safeValue(m.value,extendedEditor)
        if(m.op=="progress")return Slider62.applied(old,item,m.value)
        if(old.text!=item.text || old.state==item.state)return false
        fun flag(i:Item60)=i.state.split(' ').firstOrNull{it.startsWith("checked=")}
        return when(m.op){
            "toggle"->setOf(flag(item),flag(old))==setOf("checked=true","checked=false")
            else->false
        }
    }
    // Android may expose the same duration twice, as text and content description.
    // Read explicit units only. Keep both sources when their numbers disagree.
    private val duration=Regex("""(\d{1,4})\s*h(?:ours?)?,?\s+([0-5]?\d)\s*m(?:inutes?)?,?\s+([0-5]?\d)\s*s(?:econds?)?""",RegexOption.IGNORE_CASE)
    fun explicitDuration104(label:String) = duration.matches(label.substringBefore(" · ")) && spokenLabel(label) != label
    private val civilTime104=Regex("""(0?[1-9]|1[0-2]):([0-5][0-9])[\p{Zs} ]*(AM|PM)""", RegexOption.IGNORE_CASE)
    fun explicitClock106(label:String)=civilTime104.matches(label)
    private fun spokenLabel(label:String):String{
        civilTime104.matchEntire(label)?.let {
            val hour=it.groupValues[1].toInt()%12 + if(it.groupValues[3].equals("pm",true))12 else 0
            val time=java.time.LocalTime.of(hour,it.groupValues[2].toInt())
            return if(time==java.time.LocalTime.MIDNIGHT) "Północ"
                else "Godzina "+Conversation.clockValue(time)
        }
        val parts=label.split(" · ",limit=3)
        if(parts.size>2)return label
        val times=parts.map { part ->
            val match=duration.matchEntire(part)?:return label
            match.groupValues.drop(1).map{it.toInt()}
        }
        val (h,m,s)=times.distinct().singleOrNull()?:return label
        fun unit(n:Int,stem:String)="$n "+stem+when{
            n==1->"a"
            n%10 in 2..4 && n%100 !in 12..14->"y"
            else->""
        }
        return listOf(unit(h,"godzin"),unit(m,"minut"),unit(s,"sekund")).joinToString(", ")
    }
    fun spoken(i:Item60):String{
        val suffix=when{
            "checked=true" in i.state->"Włączone."
            "checked=false" in i.state->"Wyłączone."
            "current=" in i.state->"Wartość "+i.state.substringAfter("current=").substringBefore(' ')
            HandsPolicy60.selected139(i.state)->"Zaznaczone."
            else->""
        }
        val label=spokenLabel(i.text)
        val rendered=if(label==i.text && !i.editable) LabelSpeech105.render(label) else label
        return (rendered+" "+suffix).trim()
    }
}

internal object Wire60 {
    internal fun projected106(goal:String,view:View60,grant:Grant61,photo:Photo60?,available:Set<String>?,
                              localRead106:Boolean,ownerImage106:(()->Boolean)?,charts:Boolean,
                              gesture127:Boolean=false):List<String> {
        val ops=requireNotNull(available).toList()
        if(gesture127)require(grant.mode==Access61.NAV && ownerImage106!=null &&
            (!localRead106 || view.items.isEmpty()) && OwnerSurface133.eligible(grant,view))
        if(localRead106) {
            val access=if(grant.mode==Access61.VISUAL)Access96.DEV else Access96.OWNER
            require(photo==null && LocalVision104.offer(access,view,grant,goal){localRead106})
            if(ownerImage106!=null || "vision" in ops) {
                require(OwnerProtocol106.choiceShape125(grant.alias,ops,false,
                    ownerImage106!=null,access==Access96.DEV,"",view.items.size) &&
                    ImageGate104.eligible(access,grant,view) &&
                    (access==Access96.DEV || OwnerProtocol106.active(ownerImage106)))
            } else require(ops==listOf("read_local"))
        } else {
            require(ImageGate104.eligible(Access96.OWNER,grant,view) && goal.isNotBlank() && LocalFrame106.publicText(goal) &&
                !VoicePrivacy96.secret(goal) && OwnerProtocol106.active(ownerImage106))
            if(photo==null)require(ops==listOf("vision"))
            else require(photo.view==view && photo.intact() && Pixel63.valid(photo) &&
                (if(gesture127) charts && ops==OwnerProtocol106.GESTURES127
                 else ops.isEmpty() || charts && ops==listOf("read_chart")))
        }
        return ops
    }

    private fun clean(s:String,n:Int)=s.replace(Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""")," ").take(n).dropLastWhile { it.isHighSurrogate() }
    internal fun box(view:View60,b:Box60):JSONArray{
        fun unit(n:Int,d:Int)=(n.toLong()*1000/d).coerceIn(0,1000).toInt()
        val x=unit(b.left,view.width).coerceAtMost(999)
        val y=unit(b.top,view.height).coerceAtMost(999)
        return JSONArray(listOf(x,y,maxOf(x+1,unit(b.right,view.width)),maxOf(y+1,unit(b.bottom,view.height))))
    }
    // Bind local choices to every advertised leaf, including its bounds.
    private fun boundCaption(view:View60,nodes:JSONArray):Boolean {
        if(nodes.length()!=view.items.size || LocalVision104.area(view)==null)return false
        val seen=mutableListOf<Box60>()
        return view.items.withIndex().all { (i,item) ->
            val n=nodes.getJSONObject(i)
            val actual=n.getJSONArray("box")
            val expected=box(view,item.box)
            val projected=Box60(expected.getInt(0),expected.getInt(1),expected.getInt(2),expected.getInt(3))
            val clear=HandsPolicy60.clear(projected,Box60(0,0,1000,1000),seen)
            seen.add(projected)
            clear && n.length()==6 && n.get("id")==item.id && n.get("text")==item.text &&
                n.get("state")==item.state && n.get("role")==item.role && n.getJSONArray("ops").length()==0 &&
                actual.length()==4 && (0..3).all { k-> actual.get(k)==expected.get(k) }
        }
    }

    fun operations(view:View60,mode:Access61,picture:Boolean,extra:Boolean=false,single:Boolean=false):List<String>{
        val visual=mode==Access61.VISUAL && !view.dialog
        if(visual && !picture && view.items.none{it.text.isNotBlank() || it.ops.isNotEmpty()})
            return listOf("vision")
        return buildList<String>{
            add("wait")
            if(mode!=Access61.READ)add("back")
            if(visual){
                if(!picture)add("vision")
                else {
                    addAll(listOf("tap","swipe_up","swipe_down","swipe_left","swipe_right"))
                    if(extra)add("drag_slider")
                    if(extra && single)add("read_chart")
                }
            }
        }
    }
    private val native149=setOf("click","up","down","left","right")
    private val controls149=setOf("Switch","CheckBox","ToggleButton","RadioButton","SeekBar","Slider","EditText")
    internal fun nativeAction149(item:Item60,op:String,g:Grant61,v:View60,webScroll175:(()->Boolean)?=null) =
        if(item.role.endsWith("WebView",true))HybridTarget151.webAction175(v,item,op,g,webScroll175)
        else op in native149 && (if(item.webTab165!=null)
            op=="click" && g.mode==Access61.NAV && item.ops==listOf("click") && WebNav165.target(v,item)
            else Controller106.nativeTarget158(v,item)) &&
            (!v.items.any(Controller106::visualControl149) || Controller106.isolatedTarget159(v,item)) &&
            item.role !in controls149 &&
            item.slider==null && !item.editable && item.ops.none { it in setOf("set_text","progress","toggle") } &&
            Guard60.classify(item,op,g,v)!=Decision60.DENY && (op!="click" || Guard60.distinct(v,item))

    // Keep the original task envelope. A voice correction is a single
    // contextual reading and cannot serve as a plan or another action.
    private fun corrected169(phase:JSONObject):Boolean {
        val context=phase.getJSONArray("context")
        if(context.length()==0)return false
        val line=context.get(0) as String
        if(!line.startsWith(Scope61.CORRECTION169))return false
        require(context.length()==1 && phase.get("next")=="" &&
            Scope61.publicCorrection169(line.removePrefix(Scope61.CORRECTION169)))
        return true
    }

    // Local playback check only. No opaque handles for masked text on the wire.
    internal fun localLine170(g:Grant61,v:View60,item:Item60):Boolean {
        if(g.mode!=Access61.READ || g.network || g.assisted95 || g.pkg!=v.pkg ||
            v.dialog || v.omitted161.isNotEmpty() || v.items.any { it.role.endsWith("WebView",true) } ||
            item.role!="TextView" || item.ops.isNotEmpty() || item.editable || item.webTab165!=null ||
            item.slider!=null || item.editorText!=null || !PublicNumbers149.plainState(item.state) ||
            item.text.length !in 5..180 || item.text.count { it.isDigit() }>2 ||
            item.text.split(' ').count { word -> word.count { it.isLetter() }>=2 }<2 ||
            item.text.any { !it.isLetterOrDigit() && it !in " ,.!?–-’'" } ||
            Visual61.risky(item.text) || Visual61.restrictedCaption(item.text) ||
            !LocalFrame106.publicText(item.text) || item !in Disclosure62.exposed(v)) return false
        return ScreenReading60.capture(v,item.id)?.read(v)==item.text
    }

    // A gap is local evidence of an incomplete tree. It never authorizes
    // sending an image with pixel masks, even if the remaining nodes are public.
    private fun fullFrame173(view:View60,frame:Photo60)=frame.view==view &&
        frame.blocked63==view.omitted161 && (view.omitted161.isEmpty() || Partial161.verified173(view))

    private fun hybridOps149(task:Task50,view:View60,offer:View60,grant:Grant61,frame:Photo60,initial:Boolean,
                             phase:JSONObject,available:Set<String>,live:(()->Boolean)?):List<String> {
        require(OwnerProtocol106.active(live) && task.supports70 && task.supports71 && task.controlCeiling101!=null &&
            task.goal.isNotBlank() && LocalFrame106.publicText(task.goal) && !VoicePrivacy96.secret(task.goal) &&
            "app_"+grant.alias in task.offered && OwnerProtocol106.publicApp(grant.alias) &&
            ImageGate104.eligible(Access96.OWNER,grant,view,hybrid149=true))
        require(frame.view==view && frame.intact() && Pixel63.valid(frame) &&
            view.items.distinctBy { it.id }.size==view.items.size &&
            offer.copy(items=view.items)==view && offer.items.distinctBy { it.id }.size==offer.items.size)
        for(item in offer.items) {
            val source=view.items.single { it.id==item.id }
            require(item.copy(ops=source.ops)==source && source.ops.filter { it in item.ops }==item.ops)
        }
        val next=phase.get("next") as String
        val context=phase.getJSONArray("context")
        require(phase.length()==2 && (next.isEmpty() || task.planning104 && "app_"+next in task.offered))
        val ops=available.toList()
        if(OwnerProtocol106.pixels174(ops))require(initial && task.supports63 && !task.planning104 &&
            next.isEmpty() && context.length()==0 && view.omitted161.isEmpty() && frame.blocked63.isEmpty() &&
            offer.items.all { it.ops.isEmpty() } && OwnerSurface133.eligible174(grant,view))
        else require(ops.all { it=="wait" || it=="back" || it=="tap" ||
            it=="read_chart" && task.supports63 && next.isEmpty() && context.length()==0 })
        if(view.omitted161.isNotEmpty()) require(!task.planning104 && next.isEmpty() && context.length()==0 &&
            ops.isEmpty() && view.items.isEmpty() && offer.items.isEmpty())
        return ops
    }

    // Keep the full, potentially populated editor exclusively on the phone.
    // Results and a correction are separate, mutually exclusive offers.
    internal fun searchNodes176(g:Grant61,v:View60,offer:View60,prior:SearchResult152?,live:()->Boolean):List<Item60> {
        require(OwnerProtocol106.active(live) && g.mode==Access61.NAV && g.pkg==v.pkg && Owner106.eligible(g) &&
            !v.dialog && v.omitted161.isEmpty() && Guard60.safe(v) && offer.copy(items=v.items)==v &&
            offer.items.isNotEmpty() && offer.items.distinctBy { it.id }.size==offer.items.size)
        val field=offer.items.singleOrNull()?.takeIf { it.nativeSearch152 }
        if(field!=null) {
            val original=v.items.single { it.id==field.id }
            require(field==original.copy(ops=listOf("set_text")) &&
                Search152.offer(g,v,original,g.network,prior))
            val state=if(prior==null)OwnerProtocol106.SEARCH176 else OwnerProtocol106.RETRY176
            return listOf(Item60(field.id,OwnerProtocol106.SEARCH_LABEL176,"SearchField",state,
                Box60(0,0,v.width,v.height),listOf("set_text")))
        }
        requireNotNull(prior)
        val layout=if(g.network)NetworkVision63.layout(v,g).associateBy { it.id } else null
        val exposed=Disclosure62.exposed(v).associateBy { it.id }
        return offer.items.mapNotNull { row ->
            require(row==exposed[row.id]?.copy(ops=emptyList()) && !row.editable && !row.nativeSearch152 &&
                !row.searchField && row.editorText==null && row.editorHint==null &&
                !row.state.startsWith("write_only") && row.role!="SearchField" && prior.citable(g,v,row.id))
            val region=if(layout==null)row.box else layout[row.id]?.box ?: return@mapNotNull null
            Item60(row.id,row.text,row.role,row.state,region,emptyList())
        }.also { require(it.isNotEmpty()) }
    }

    private fun searchScreen176(g:Grant61,v:View60,offer:View60,prior:SearchResult152?,live:()->Boolean):JSONObject {
        val nodes=JSONArray()
        var budget=23000
        for(item in searchNodes176(g,v,offer,prior,live)) {
            val node=JSONObject().put("id",item.id).put("role",clean(item.role,60))
                .put("text",clean(item.text,300)).put("state",clean(item.state,120))
                .put("box",box(v,item.box)).put("ops",JSONArray(item.ops))
            val size=node.toString().length+1
            if(size>budget)break
            nodes.put(node)
            budget-=size
        }
        require(nodes.length()>0 && OwnerProtocol106.active(live))
        return JSONObject().put("app",g.alias).put("dialog",false).put("image","")
            .put("phase",JSONObject().put("next","").put("context",JSONArray()))
            .put("nodes",nodes).put("ops",JSONArray()).put("trail",JSONArray())
    }

    private fun envelope(task:Task50,seq:Int,screen:JSONObject)=
        JSONObject().put("text",task.goal).put("history",JSONArray()).put("voices",JSONArray(listOf("local")))
            .put("task",JSONObject().put("id",task.id).put("seq",seq).put("tools",JSONArray(task.offered.filter{it.startsWith("app_")})))
            .put("screen",screen)

    fun packet(task:Task50,seq:Int,app:String,view:View60,history:List<String>,photo:Photo60?, grant:Grant61?=null, phase:JSONObject?=null, offer:View60=view, available:Set<String>?=null,editorRanges101:Boolean=false,
               localRead106:Boolean=false,ownerImage106:(()->Boolean)?=null,gesture127:Boolean=false,
               hybrid149:Boolean=false,publicNetwork149:Boolean=false,webScroll175:(()->Boolean)?=null,
               search176:(()->Boolean)?=null,prior176:SearchResult152?=null):JSONObject{
        require(hybrid149 || webScroll175==null)
        require(view.omitted161.isEmpty() || hybrid149 && seq==1)
        require(hybrid149 || available==null || "tap_image" !in available && "hold_image" !in available)
        require(!publicNetwork149 || !hybrid149 && grant?.network==true && !grant.assisted95 &&
            photo==null && !localRead106 && !gesture127 && ownerImage106==null && ImageGate104.public149(view))
        // Legacy exchanges did not disclose a new category of numeric labels.
        require(hybrid149 || view.items.none { PublicNumbers149.kind(it.text)==PublicNumbers149.Kind.QUANTITY })
        val maxSeq = task.controlCeiling101?.steps ?: 24
        require(Guard60.safe(view)&&view.pkg==(grant?.takeIf{it.alias==app}?.pkg?:Apps60.packages[app])&&seq in 1..maxSeq)
        val mode=grant?.mode?:Access61.VISUAL
        require(grant==null || grant.alias==app && PublicAccess62.validMode(mode,grant.network,grant.autoTabs))
        require(prior176==null || search176!=null && seq>=2)
        if(search176!=null) {
            require(!task.planning104 && task.controlCeiling101!=null && task.supports70 && task.supports71 &&
                !hybrid149 && !publicNetwork149 && !gesture127 && !editorRanges101 && !localRead106 &&
                photo==null && ownerImage106==null && history.isEmpty() && available?.isEmpty()==true &&
                phase!=null && phase.length()==2 && phase.get("next")=="" && phase.getJSONArray("context").length()==0)
            val screen=searchScreen176(requireNotNull(grant),view,offer,prior176,search176)
            return envelope(task,seq,screen).also { OwnerProtocol106.checkScreen(it,false,null) }
        }
        require(localRead106 || available?.contains("read_local")!=true)
        val choices=phase?.has("ready163")==true
        if(choices)require(task.choices163 && task.supportsDefer && task.planning104 &&
            task.controlCeiling101!=null && photo==null && !view.dialog && !localRead106 &&
            ownerImage106==null && !hybrid149 && !gesture127)
        if(gesture127)require(ownerImage106!=null && grant?.alias==app && offer==view && seq==(if(photo==null)1 else 2))
        // Validate and send the same phase even if a consent callback changes
        // the planner's JSON while the frame is being prepared.
        val sentPhase=if(choices || hybrid149)JSONObject(requireNotNull(phase).toString()) else phase
        val projected=if(hybrid149) {
            require(!gesture127 && !editorRanges101 && !localRead106)
            requireNotNull(sentPhase)
            if(corrected169(sentPhase))require(seq>1 && !task.planning104 && history.isEmpty() &&
                view.omitted161.isEmpty() && available?.isEmpty()==true && offer.items.all { it.ops.isEmpty() })
            else require(task.planning104 || sentPhase.getJSONArray("context").length()==0)
            hybridOps149(task,view,offer,requireNotNull(grant),requireNotNull(photo),seq==1 && history.isEmpty(),
                sentPhase,requireNotNull(available),ownerImage106)
        }else if(localRead106 || ownerImage106!=null){
            require(!editorRanges101 && phase!=null && phase.get("next")=="" &&
                !phase.has("defer") && !phase.has("split104") && "app_"+app in task.offered)
            if(gesture127 || localRead106 && ownerImage106!=null)
                require(!task.planning104 && phase.length()==2 && phase.getJSONArray("context").length()==0)
            projected106(task.goal,view,requireNotNull(grant),photo,available,localRead106,ownerImage106,
                task.supports63 && phase.getJSONArray("context").length()==0,gesture127)
        }else null
        require(photo==null || ownerImage106!=null || mode==Access61.VISUAL && grant?.network!=true && Mask62.allowed(view))
        require(photo==null || fullFrame173(view,photo) && Pixel63.valid(photo))
        // A separately authorised full hybrid JPEG has exact native boxes.
        // Keep coarse layout for network-only access.
        val layout=grant?.takeIf{it.network && !hybrid149}?.let{NetworkVision63.layout(view,it,publicNetwork149).associateBy{r->r.id}}
        require(layout==null || layout.isNotEmpty())
        val exposed=(photo?.let(Pixel63::exposed)?:Disclosure62.exposed(view)).associateBy{it.id}
        val nodes=JSONArray()
        val web=(hybrid149 || publicNetwork149) && view.items.any { it.role.endsWith("WebView",true) }
        val group=if(hybrid149 && web)HybridTarget151.webGroup165(view) else emptyList()
        val groupIds=group.mapTo(mutableSetOf()) { it.id }
        var sentSelectable=false
        var sentWebScroll=false
        val canPoint=hybrid149 && projected?.contains("tap")==true && HybridTarget151.supports(view)
        var budget=23000
        val selected=Navigation61.selected(view)
        val candidates=when{
            // A passive app title constrains the canvas locally. Neither
            // the consent question nor the frame grants a node citation.
            gesture127 -> emptyList()
            localRead106 -> view.items
            hybrid149 -> offer.items.filter { it.id in exposed && !ImageGate104.passiveControl149(it) &&
                !(view.localOcrVeto && it.role=="FrameLayout" && it.text.isEmpty() && it.ops.isEmpty() && it.state.isEmpty()) }
            ownerImage106!=null && photo!=null -> emptyList()
            else -> offer.items
        }
        // Keep the current page first. A long list must not exhaust the node
        // budget before an already offered native search field is considered.
        val ordered=candidates.sortedByDescending { item ->
            when {
                item.id in groupIds -> 5
                item.id==selected?.id -> 4
                item.nativeSearch152 && item.ops==listOf("set_text") -> 3
                // Keep native targets and their containers ahead of incidental descriptions.
                hybrid149 && item.ops.isNotEmpty() -> 2
                hybrid149 && candidates.any { it.ops.isNotEmpty() && it.state.substringBefore(' ')=="parent="+item.id } -> 1
                else -> 0
            }
        }
        for(item in ordered){
            val original=view.items.singleOrNull{it.id==item.id}?:continue
            require(item.copy(ops=original.ops)==original && original.ops.containsAll(item.ops))
            if(layout!=null && item.id !in layout)continue
            val onlyWrite=item.id !in exposed
            if(onlyWrite && (photo!=null || !item.emptyEditor || "set_text" !in item.ops ||
                    Guard60.classify(original,"set_text",grant,view)!=Decision60.ASK))continue
            // A passive web pane cannot lend its gestures to a native sibling.
            // Recheck the original tree before projecting any sibling's offered actions.
            val offeredOps=if(original.webTab165!=null && original.id !in groupIds)emptyList()
            else if(hybrid149 && original.role=="WebView")listOf("up","down").filter {
                it in item.ops && nativeAction149(original,it,requireNotNull(grant),view,webScroll175)
            }
            else if(hybrid149) item.ops.filter { nativeAction149(original,it,requireNotNull(grant),view) }
            else if(web && !Controller106.nativeTarget158(view,original))emptyList()
            else if(projected!=null)emptyList() else if(onlyWrite) listOf("set_text") else item.ops.filter{
                mode.allows(it) && Guard60.classify(original,it,grant,view)!=Decision60.DENY &&
                    (it !in listOf("click","toggle","progress","long") || Guard60.distinct(view,original))
            }
            val state=when{
                onlyWrite && editorRanges101 && task.controlCeiling101!=null && photo==null && grant?.network==false &&
                    !item.searchField && phase?.optJSONArray("context")?.length()==0 &&
                    phase.optString("next").isEmpty() && !phase.has("defer")->Fields63.WRITE_ONLY101
                onlyWrite->"write_only"
                photo==null && layout==null && item.id==selected?.id->item.state+" · "+Navigation61.describe(view)
                else->item.state
            }
            val obj=JSONObject().put("id",item.id).put("role",when {
                onlyWrite && item.searchField -> "SearchField"
                else -> clean(item.role,60).also { require(!hybrid149 || it!="LocalText") }
            }).put("text",clean(item.text,300)).put("state",clean(state,120))
                .put("box",box(view,layout?.get(item.id)?.box?:item.box)).put("ops",JSONArray(offeredOps))
            val size=obj.toString().length+1
            if(size>budget)continue
            budget-=size
            nodes.put(obj)
            if(hybrid149 && original.role=="WebView" && offeredOps.isNotEmpty())sentWebScroll=true
            if(canPoint && "click" in offeredOps && HybridTarget151.candidate(view,item))sentSelectable=true
        }
        // A mask, narrowed offer or size limit can remove part of the evidence.
        // Keep the remaining labels passive. Never restore an omitted node.
        if(group.isNotEmpty() && !HybridTarget151.completeWeb165(view,group,nodes)) {
            for(index in 0 until nodes.length()) {
                val node=nodes.getJSONObject(index)
                if(node.getString("id") in groupIds)node.put("ops",JSONArray())
            }
        }
        if(localRead106 && (view.items.size>1 || ownerImage106!=null))require(boundCaption(view,nodes))
        val sentIds=(0 until nodes.length()).map{nodes.getJSONObject(it).getString("id")}.toSet()
        val hints=if(projected!=null)emptyList() else history.filter{line->Regex("""\bn\d{2,3}\b""").findAll(line).all{it.value in sentIds}}
        val simple=phase!=null && phase.getString("next").isEmpty() && phase.getJSONArray("context").length()==0
        // A selector requires a click surviving exposure and the JSON budget.
        val ops=if(hybrid149)requireNotNull(projected).filterNot { it=="tap" && !sentSelectable }
        else projected ?: operations(view,mode,photo!=null,task.supports63 && phase!=null,simple).filter{
            (available==null || it in available) && (grant?.allows(it)?:!it.startsWith("swipe_")) &&
                (it!="vision" || Mask62.allowed(view))
        }
        if(ownerImage106!=null)require(OwnerProtocol106.active(ownerImage106) &&
            (photo==null || android.os.SystemClock.uptimeMillis()-photo.capturedAt in 0L..2_500L))
        val screen=JSONObject().put("phase",sentPhase).put("app",app).put("dialog",view.dialog).put("nodes",nodes)
            .put("ops",JSONArray(ops)).put("trail",JSONArray(hints.map{clean(it,160)}))
            .put("image",photo?.let {
                require(fullFrame173(view,it))
                if(!hybrid149)Base64.encodeToString(it.jpeg,Base64.NO_WRAP)
                else {
                    // STOP can destroy a held frame while the offer is being
                    // built. Authenticate the very bytes being encoded.
                    val bytes=it.jpeg.copyOf()
                    try {
                        require(Ground60.stamp(bytes)==it.stamp)
                        Base64.encodeToString(bytes,Base64.NO_WRAP)
                    }finally{bytes.fill(0)}
                }
            }?:"")
        if(hybrid149)require(OwnerProtocol106.hybridShape(screen) && OwnerProtocol106.active(ownerImage106) &&
            fullFrame173(view,requireNotNull(photo)) && (!sentWebScroll || OwnerProtocol106.active(webScroll175)))
        if(choices)OwnerProtocol106.ready163(screen,task.offered)
        return envelope(task,seq,screen)
    }
    // A visual selection must fit the advertised box even before conversion
    // to pixels. Never return the model's coordinates as an executable gesture.
    private fun resolveTap151(body:String,reply:JSONObject,view:View60,screen:JSONObject):Move60 {
        fun contains(ops:JSONArray,op:String)=(0 until ops.length()).any { ops.get(it)==op }
        fun bounds(a:JSONArray)=Box60(a.get(0) as Int,a.get(1) as Int,a.get(2) as Int,a.get(3) as Int)
        require(contains(screen.getJSONArray("ops"),"tap") && view.items.none { it.role.endsWith("WebView",true) })
        val label=reply.get("value") as String
        require(label.length in 1..96 && Ground60.safeLabel(label) && !Visual61.risky(label) && !Mask62.risk(label))
        val region=reply.getJSONArray("box")
        require(region.length()==4)
        val target=bounds(region)
        val nodes=screen.getJSONArray("nodes")
        val clicks=(0 until nodes.length()).map(nodes::getJSONObject)
            .filter { contains(it.getJSONArray("ops"),"click") }
            .associate { (it.get("id") as String) to bounds(it.getJSONArray("box")) }
        val match=clicks.entries.single { HandsPolicy60.clear(target,it.value,emptyList()) }
        require(HandsPolicy60.clear(target,match.value,(clicks-match.key).values.toList()))
        val resolved=requireNotNull(HybridTarget151.resolve(view,screen,parse(body,view)))
        require(resolved==Move60("click",match.key))
        return resolved
    }

    // Both gesture contracts accept only a proposed region and public label.
    // The device measures the actual slider track after this validation.
    private fun gestureProposal(body:String,reply:JSONObject,view:View60,fields:Set<String>,hybrid:Boolean):Move60 {
        val expected=if(reply.get("op")=="drag_slider")setOf("op","value","box","percent") else setOf("op","value","box")
        require(fields==expected)
        val label=reply.get("value") as String
        require(label.length in 1..96 && Ground60.safeLabel(label) && !Visual61.risky(label) && !Mask62.risk(label))
        return parse(body,view,hybrid).also { require(it.box!=null && it.id.isEmpty()) }
    }

    // Only a visual selector is rewritten. The shared authorizer still
    // checks the resulting native action against this exact node offer.
    private fun checkHybrid149(body:String,reply:JSONObject,view:View60,screen:JSONObject,grant:Grant61,
                               webScroll175:(()->Boolean)?):Move60? {
        require(OwnerProtocol106.hybridShape(screen) && screen.get("app")==grant.alias &&
            ImageGate104.eligible(Access96.OWNER,grant,view,hybrid149=true))
        val pixels=OwnerProtocol106.pixels174(screen)
        if(pixels)require(view.omitted161.isEmpty() && OwnerSurface133.eligible174(grant,view))
        val phase=screen.getJSONObject("phase")
        if(view.omitted161.isNotEmpty()) {
            require(Partial161.verified173(view) && view.items.isEmpty() &&
                screen.getJSONArray("nodes").length()==0 && screen.getJSONArray("ops").length()==0 &&
                screen.getJSONArray("trail").length()==0 && phase.get("next")=="" &&
                phase.getJSONArray("context").length()==0 && (reply.get("op") as String) in setOf("read_image","abort"))
        }
        if(corrected169(phase)) {
            val nodes=screen.getJSONArray("nodes")
            require(view.omitted161.isEmpty() && screen.getJSONArray("ops").length()==0 &&
                screen.getJSONArray("trail").length()==0 &&
                (0 until nodes.length()).all { nodes.getJSONObject(it).getJSONArray("ops").length()==0 } &&
                (reply.get("op") as String) in setOf("done","read_image","abort"))
        }
        val keys=keys106(body,4)
        if((reply.get("op") as String) in OwnerProtocol106.PIXELS174) {
            require(pixels)
            return gestureProposal(body,reply,view,keys,true).also {
                require(OwnerSurface133.permits174(grant,view,it))
            }
        }
        val selection=if(reply.get("op")=="tap") {
            require(keys==setOf("op","box","value"))
            resolveTap151(body,reply,view,screen)
        }else null
        val op=selection?.op ?: (reply.get("op") as String)
        val advance=if(phase.get("next")=="")emptySet() else setOf("advance")
        when(op) {
            "abort","wait","back" -> require(keys==setOf("op"))
            "read_chart","read_image" -> {
                val field=if(op=="read_chart")"value" else "text"
                if(op=="read_chart")require(advance.isEmpty() && phase.getJSONArray("context").length()==0)
                require(keys==setOf("op",field,"box")+advance &&
                    Ocr105.hybridCaption158(view,reply.get(field) as String)!=null)
                val region=reply.getJSONArray("box")
                require((0..3).any { region.get(it)!=(if(it<2)0 else 1000) })
            }
            else -> {
                require(selection!=null || (op=="done" || op in native149) &&
                    keys==(if(op=="done")setOf("op","id")+advance else setOf("op","id")))
                val id=selection?.id ?: (reply.get("id") as String)
                val item=view.items.single { it.id==id }
                val nodes=screen.getJSONArray("nodes")
                if(item.webTab165!=null && op!="done")require(selection==null && op=="click" &&
                    HybridTarget151.completeWeb165(view,HybridTarget151.webGroup165(view),nodes))
                val n=(0 until nodes.length()).map(nodes::getJSONObject).single { it.get("id")==id }
                val actual=n.getJSONArray("box")
                val expected=box(view,item.box)
                require((0..3).all { actual.get(it)==expected.get(it) })
                require(n.get("role")==clean(item.role,60) && n.get("text")==clean(item.text,300) &&
                    n.get("state")==clean(item.state,120))
                require(if(op=="done")Guard60.spoken(item).isNotBlank() else nativeAction149(item,op,grant,view,webScroll175))
            }
        }
        return selection
    }

    private fun searchReply176(body:String,reply:JSONObject,view:View60,screen:JSONObject,grant:Grant61,
                               goal:String,prior:SearchResult152?,live:()->Boolean):Move60 {
        require(OwnerProtocol106.active(live) && grant.pkg==view.pkg && grant.alias==screen.get("app") &&
            grant.mode==Access61.NAV && Owner106.eligible(grant) && !view.dialog && view.omitted161.isEmpty() &&
            screen.get("dialog")==false && screen.get("image")=="" && screen.getJSONArray("ops").length()==0 &&
            screen.getJSONArray("trail").length()==0 && screen.getJSONObject("phase").let {
                it.length()==2 && it.get("next")=="" && it.getJSONArray("context").length()==0 })
        val keys=keys106(body,strings=reply)
        val op=reply.get("op") as String
        if(op=="abort") {
            require(keys==setOf("op"))
            return Move60("abort")
        }
        val id=reply.get("id") as String
        val nodes=screen.getJSONArray("nodes")
        val node=(0 until nodes.length()).map(nodes::getJSONObject).single { it.get("id")==id }
        if(OwnerProtocol106.search176(screen)) {
            OwnerProtocol106.checkSearch176(screen,allowRetry=prior!=null)
            val expected=if(prior==null)OwnerProtocol106.SEARCH176 else OwnerProtocol106.RETRY176
            require(op=="set_text" && keys==setOf("op","id","value") && node.get("state")==expected)
            val move=parse(body,view)
            require(Search152.permits(grant,view,move,goal,grant.network,prior))
            return move
        }
        require(op=="done" && keys==setOf("op","id") && node.getJSONArray("ops").length()==0 &&
            prior?.citable(grant,view,id)==true)
        return Move60("done",id)
    }

    /** A reply cannot add a command, address a withheld node or choose the
     * next app. Check against this exact offer, not just Android capabilities. */
    fun authorized(body:String,view:View60,screen:JSONObject,goal101:String?=null,
                   localGoal106:String?=null,ownerImage106:Boolean=false,gesture127:Boolean=false,
                   canvasGrant133:Grant61?=null,hybrid149:Boolean=false,choices163:Boolean=false,
                   webScroll175:(()->Boolean)?=null,search176:(()->Boolean)?=null,
                   prior176:SearchResult152?=null):Move60 {
        require(hybrid149 || webScroll175==null)
        require(view.omitted161.isEmpty() || hybrid149)
        val reply=JSONObject(body)
        if(search176!=null) {
            require(!ownerImage106 && !gesture127 && !hybrid149 && !choices163 && localGoal106==null)
            return searchReply176(body,reply,view,screen,requireNotNull(canvasGrant133),
                requireNotNull(goal101),prior176,search176)
        }
        require(prior176==null && !OwnerProtocol106.search176(screen))
        val nodes=screen.getJSONArray("nodes")
        val op=reply.get("op") as String
        val localOps=screen.getJSONArray("ops")
        require(hybrid149 || (0 until localOps.length()).none {
            localOps.get(it)=="tap_image" || localOps.get(it)=="hold_image"
        })
        require(localGoal106!=null || (0 until localOps.length()).none { localOps.get(it)=="read_local" })
        if(screen.optJSONObject("phase")?.has("ready163")==true) {
            require(choices163 && !ownerImage106 && !gesture127 && !hybrid149 && localGoal106==null &&
                !view.dialog && Guard60.safe(view))
            val ready=OwnerProtocol106.ready163(screen,null)
            if(op=="defer") {
                require(keys106(body,strings=reply)==setOf("op","choice163","advance"))
                val choice=reply.get("choice163") as String
                require(ready[choice]==(reply.get("advance") as String))
                return Move60("defer",value=choice)
            }
        }
        require(!reply.has("choice163"))
        if(gesture127) {
            require(ownerImage106 && goal101==null && (localGoal106==null || view.items.isEmpty()))
            if(canvasGrant133==null)require(view.items.isEmpty() && LocalVision104.area(view)!=null)
            else require(canvasGrant133.mode==Access61.NAV && screen.get("app")==canvasGrant133.alias &&
                OwnerSurface133.eligible(canvasGrant133,view))
        }
        if((op=="left" || op=="right") && Guard60.pager106(view)) {
            require(keys106(body)==setOf("op","id") && reply.get("id") is String)
            val root=view.items.single { it.browse106?.kind==BrowseNode106.Kind.PAGER }
            require(root.id==reply.get("id") && op in root.ops)
        }
        val selection=if(hybrid149) {
            require(ownerImage106 && !gesture127 && goal101==null && localGoal106==null)
            checkHybrid149(body,reply,view,screen,requireNotNull(canvasGrant133),webScroll175)
        }else null
        if(!hybrid149 && (ownerImage106 || localGoal106!=null || op=="read_local")){
            require(ownerImage106 || localGoal106!=null)
            val phase=screen.getJSONObject("phase")
            require(!view.dialog && screen.get("dialog")==false && phase.get("next")=="" &&
                !phase.has("defer") && !phase.has("split104"))
            val ops=List(localOps.length()){ localOps.get(it) as String }
            val hasImage=(screen.get("image") as String).isNotEmpty()
            if(gesture127) {
                OwnerProtocol106.checkGesture127(screen)
                require((localGoal106!=null)==("read_local" in ops))
            } else if(ownerImage106 && hasImage)require(ops.isEmpty() || ops==listOf("read_chart"))
            val fields=keys106(body,if(gesture127 && op=="drag_slider")4 else 3)
            if(localGoal106!=null && (ownerImage106 || "vision" in ops)) {
                require(goal101==null && boundCaption(view,nodes))
                OwnerProtocol106.checkChoice125(screen,localGoal106,false,ownerImage106,!ownerImage106)
                val local=Move60("read_local",view.items.singleOrNull()?.id.orEmpty())
                require(LocalVision104.accepts(view,localGoal106,local))
            }
            if(op=="abort")return Move60("abort").also { require(fields==setOf("op")) }
            if(localGoal106!=null){
                val choice=ops==listOf("read_local","vision")
                require(!hasImage && (ops==listOf("read_local") || choice) && nodes.length()==view.items.size)
                if(view.items.size>1) {
                    require(!choice && fields==setOf("op","id") && boundCaption(view,nodes))
                    val move=Move60(op,reply.get("id") as String)
                    require(LocalVision104.passiveLabel(view,move) || LocalVision104.accepts(view,localGoal106,move))
                    return move
                }
                if(choice && op=="vision" && fields==setOf("op"))return Move60("vision")
                require(op=="read_local")
                val read=when(fields){
                    setOf("op") -> Move60(op)
                    setOf("op","value") -> Move60(op,value=(reply.get("value") as String).also{require(it.isNotBlank())})
                    setOf("op","id") -> Move60(op,reply.get("id") as String).also {
                        require(it.id.isNotBlank() && nodes.length()==1 && nodes.getJSONObject(0).get("id")==it.id)
                    }
                    else -> error("invalid local read")
                }
                require(LocalVision104.accepts(view,localGoal106,read))
                return read
            }
            if(gesture127 && hasImage && op in ops && op!="read_chart") {
                return gestureProposal(body,reply,view,fields,false).also {
                    if(canvasGrant133!=null)require(OwnerSurface133.permits(canvasGrant133,view,it))
                }
            }
            require(when(op){
                "vision" -> !hasImage && ops==listOf("vision") && fields==setOf("op")
                "done" -> !hasImage && ops==listOf("vision") && fields==setOf("op","id") &&
                    (reply.get("id") as String).isNotBlank()
                "read_image" -> hasImage && nodes.length()==0 && fields==setOf("op","text","box") &&
                    Ocr105.caption(reply.get("text") as String)!=null
                "read_chart" -> hasImage && nodes.length()==0 && (gesture127 || ops==listOf("read_chart")) &&
                    fields==setOf("op","value","box") && Ocr105.caption(reply.get("value") as String)!=null
                else -> false
            })
        }
        // The only scope change a model can request is a proposed supporting read.
        // No ID, previous result, app, next pointer or approval can come from the model.
        if (reply.get("op")=="split") {
            val phase=screen.getJSONObject("phase")
            val objective=reply.get("objective") as String
            require(phase.opt("split104")==true && phase.getJSONArray("context").length()>0 &&
                reply.length()==2 && !view.dialog && screen.getString("image").isEmpty() &&
                objective.length in 1..120 && objective==objective.trim() && Values96.safeGoal(objective))
            return Move60("split",value=objective)
        }
        val editorRanges=(0 until nodes.length()).any { nodes.getJSONObject(it).getString("state")==Fields63.WRITE_ONLY101 }
        val proposal=selection ?: if(reply.getString("op")=="set_text" && editorRanges) {
            require(goal101!=null && reply.length()==4 && screen.getString("image").isEmpty() && !view.dialog)
            val id=reply.get("id") as String
            val value=requireNotNull(Fields63.fragment101(goal101,reply.get("start") as Int,reply.get("end") as Int))
            val field=(0 until nodes.length()).map(nodes::getJSONObject).single{it.getString("id")==id}
            require(if(value.length<=Fields63.LEGACY_LIMIT) Fields63.safeValue(value)
                else field.getString("state")==Fields63.WRITE_ONLY101)
            Move60("set_text",id,value)
        }else parse(body,view,hybrid149)
        val phase=screen.getJSONObject("phase")
        val expected=when(proposal.op){
            "defer"->(phase.get("defer") as String).also {
                require(it.isNotBlank() && keys106(body,strings=reply)==setOf("op","advance"))
            }
            "done","read_image"->phase.getString("next")
            else->""
        }
        require(if(expected.isEmpty()) !reply.has("advance") else reply.getString("advance")==expected)
        fun offered(options:JSONArray)=(0 until options.length()).any{options.getString(it)==proposal.op}
        if(proposal.id.isNotEmpty()){
            if(proposal.op!="done" && view.items.any { it.id==proposal.id && it.webTab165!=null })
                require(hybrid149 && proposal==Move60("click",proposal.id))
            val nodes=screen.getJSONArray("nodes")
            val node=(0 until nodes.length()).map{nodes.getJSONObject(it)}.single{it.getString("id")==proposal.id}
            require(if(proposal.op=="done")node.getString("state") !in setOf("write_only",Fields63.WRITE_ONLY101)
                else offered(node.getJSONArray("ops")))
        }else when(proposal.op){
            "defer","abort"->require(proposal==Move60(proposal.op))
            "read_image"->require(screen.getString("image").isNotEmpty())
            else->require(offered(screen.getJSONArray("ops")))
        }
        return proposal
    }

    // JSONObject alone replaces duplicate keys. Reject them before authorising
    // a projected decision, including escaped or conflicting field names.
    private fun keys106(body:String,limit:Int=3,strings:JSONObject?=null):Set<String> {
        val fields=mutableSetOf<String>()
        android.util.JsonReader(java.io.StringReader(body)).use { r ->
            r.beginObject()
            while(r.hasNext()){
                val key=r.nextName()
                require(fields.add(key) && fields.size<=limit)
                if(strings==null)r.skipValue()
                else require(r.peek()==android.util.JsonToken.STRING && r.nextString()==strings.get(key))
            }
            r.endObject()
            require(r.peek()==android.util.JsonToken.END_DOCUMENT)
        }
        return fields
    }
    fun parse(body:String,view:View60):Move60 = parse(body,view,false)
    private fun parse(body:String,view:View60,hybrid149:Boolean):Move60 {
        val json=JSONObject(body)
        // A ready goal is meaningful only in authorized(), against its exact offer.
        require(!json.has("choice163"))
        val op=json.get("op") as String
        require(hybrid149 || op!="tap_image" && op!="hold_image")
        require(!json.has("box") || json.optJSONArray("box")!=null)
        if(op=="set_text")require(json.length()==3 && json.opt("value") is String && json.opt("id") is String)
        val b=json.optJSONArray("box")?.let{
            require(it.length()==4)
            if(hybrid149 && (op=="read_image" || op=="read_chart")) {
                val unit=Box60(it.get(0) as Int,it.get(1) as Int,it.get(2) as Int,it.get(3) as Int)
                val local=requireNotNull(Window162.fromUnit(view,unit))
                require(local!=Box60(0,0,view.width,view.height))
                return@let local
            }
            fun x(i:Int,d:Int)=(it.get(i) as Int).also{n->require(n in 0..1000)}*d/1000
            Box60(x(0,view.width),x(1,view.height),x(2,view.width),x(3,view.height)).also{r->require(r.left<r.right&&r.top<r.bottom)}
        }
        val value=json.optString(when(op){"read_image"->"text";"open"->"app";else->"value"},"")
        require(value.length<=180 && value==clean(value,180) && (!Guard60.privateText(value) ||
            hybrid149 && (op=="read_image" || op=="read_chart") && PublicNumbers149.hybridValue158(view,value)))
        val percent=if(op=="drag_slider"){
            require(json.length()==4 && b!=null && json.opt("value") is String)
            (json.opt("percent") as? Int)?.takeIf{it in 1..99}?:error("position")
        }else{require(!json.has("percent"));null}
        if(op=="read_chart")require(json.length()==3 && b!=null && json.opt("value") is String)
        if(op=="read_chart"||op=="drag_slider")require(!json.has("id") && value.length in 1..96)
        return Move60(op,json.optString("id",""),value,b,percent)
    }
}

// A transient pane may arrive only after the launch animation and disappear seconds later.
// Delay observation, never replay a pending action. A permanent pane is observed as-is.
internal class Settling60 {
    private var until=0L
    private var transientStatusUntil = 0L
    private var offerQuietUntil = 0L
    private var launchDeadline = 0L
    private var rowDeadline104 = 0L
    private var surfaceDeadline = 0L
    private var structuralUntil104 = 0L
    private var requestWindow106:Int?=null
    private var requestUntil106=0L

    // A selected tab can recycle its children before the framework has even
    // delivered the event. While a muted, read-only proposal is pending keep
    // watching the package, focused window and overlays, without walking rows.
    // This holds no nodes and cannot authorise an action or an answer.
    fun holdProposal106(g:Grant61, view:View60, now:Long) {
        endProposal106()
        if(g.mode!=Access61.NAV || g.network || g.assisted95 || view.dialog ||
            view.items.any { it.editable } || view.items.none {
                it.verifiedTab && Planning104.guard(g,view,Move60("click",it.id))
            })return
        requestWindow106=view.window
        requestUntil106=now+8_000L
    }
    fun surfaceOnly106(now:Long, pendingAndMuted:Boolean):Int? =
        requestWindow106?.takeIf { pendingAndMuted && now<requestUntil106 }
    fun endProposal106(){ requestWindow106=null; requestUntil106=0L }

    // External navigation can change the selected tab before the row tree.
    // Only the unissued proposal may be delayed. No retry of a rejected inspection.
    fun beforeTab104(now:Long, offered:Long, current:Long):Long {
        if(current <= offered || structuralUntil104 <= now) return 0L
        rowDeadline104 = structuralUntil104
        return rowDeadline104 - now
    }

    fun launching(now:Long) {
        opened(now)
        launchDeadline = now + 1200
        rowDeadline104 = now + 750
        surfaceDeadline = now + 1500
    }

    // Only while the recorder is held. Control60 checks the original window
    // and STOP during the entire transition. No failed read is retried.
    fun turningPage(now:Long) {
        observationReady()
        rowDeadline104 = now + 380
        surfaceDeadline = now + 1200
    }

    // Both watchdog and operator use this same, non-renewable launch window.
    // Only STOP or the same departing assistant may keep the transition muted.
    // Once any other app or layer appears, never retry a rejected inspection.
    fun waitingForApp(now:Long, departing:()->Boolean):Boolean {
        if (now < launchDeadline && departing()) return true
        launchDeadline = 0
        return false
    }

    fun opened(now: Long, automaticTab: Boolean = false) {
        surfaceDeadline = 0L
        launchDeadline = 0
        until = now + 360
        rowDeadline104 = if (automaticTab) now + 750 else 0
        transientStatusUntil = if (automaticTab) now + 4_500 else 0
        offerQuietUntil = 0
    }

    // Allow a dismissible Android announcement to finish before offering the
    // new page to the operator. A permanent notice cannot hold the task.
    fun awaitingTransientStatus(now: Long, visible: Boolean) = visible && now < transientStatusUntil
    fun awaitingOffer(now: Long, visibleStatus: Boolean) =
        now < offerQuietUntil || awaitingTransientStatus(now, visibleStatus)

    // A dismissible live region can be removed between getChildCount()
    // and getChild(). While the microphone is held, check the surface only.
    // Offer a new full inspection after removal has settled, or at the
    // fixed deadline. Never retry a failed inspection or reissue the move.
    fun waitForNotice106(now:Long, visible:Boolean) =
        awaitingTransientStatus(now,visible) && (offerQuietUntil == 0L || now < offerQuietUntil)

    fun observationReady() {
        surfaceDeadline = 0L
        structuralUntil104 = 0L
        rowDeadline104 = 0
        transientStatusUntil = 0
        offerQuietUntil = 0
    }

    fun event(type:Int,change:Int,now:Long){
        if(now < surfaceDeadline) {
            val quiet = when {
                type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> 650L
                type == AccessibilityEvent.TYPE_VIEW_SCROLLED -> 180L
                type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
                    change and AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE != 0 -> 260L
                else -> 0L
            }
            if(quiet != 0L)rowDeadline104 = maxOf(rowDeadline104,minOf(surfaceDeadline,now+quiet))
        }
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_VIEW_SELECTED ||
            type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
                change and AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE != 0)
            structuralUntil104 = now + 750
        if (now < transientStatusUntil) {
            if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
                type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
                change and AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE != 0) {
                offerQuietUntil = minOf(now + 220, transientStatusUntil)
            }
        }
        if(type!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return
        if(change and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED!=0)until=now+650
        if(change and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED!=0)until=now+180
    }
    fun changingPage104(now:Long)=now < rowDeadline104
    fun busy(now:Long)=now<until
}

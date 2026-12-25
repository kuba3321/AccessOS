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
    fun grants(c:Context):List<String>{
        if(!consented(c)||NavService.current==null||!c.dailyUnlocked())return emptyList()
        val allowed=Registry61.grants(c).keys.sorted().map{"app_"+it}
        return if(allowed.isEmpty())allowed else allowed+"control61"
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
    fun classify(i:Item60,op:String,g:Grant61?=null,view:View60?=null):Decision60 {
        if(g?.allows(op)==false || "masked" in i.state.split(' '))return Decision60.DENY
        if(g?.network==true && view?.dialog==true && op !in listOf("up","down","left","right"))return Decision60.DENY
        if(op !in i.ops || privateText(i.text+" "+i.state) || Visual61.risky(i.text+" "+i.state))return Decision60.DENY
        if(i.editable || op=="set_text"){
            return if(op=="set_text" && i.editable && i.emptyEditor && g!=null && !g.network && view!=null &&
                g.pkg==view.pkg && !view.dialog && i.text.length in 1..64 && !Mask62.risk(i.text+" "+i.state) &&
                Fields63.offer(view,i)) Decision60.ASK else Decision60.DENY
        }
        if(op in listOf("up","down","left","right"))return Decision60.AUTO
        if(op=="click" && view!=null && g!=null && PublicAccess62.canSwitch(view,i,g))return Decision60.AUTO
        if(op=="click"&&i.verifiedTab&&view?.dialog!=true&&i.role=="Tab"&&i.text.isNotBlank())return Decision60.AUTO
        return Decision60.ASK
    }
    fun safe(view:View60)=SecureIdentity62.inspect(view)==IdentityDisposition62.PUBLIC && view.width>0 && view.height>0
    fun boundary(event:Int,change:Int)=event!=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
        change!=AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT
    fun sameRead(previous:View60,fresh:View60?)=fresh==previous
    fun distinct(v:View60,i:Item60)=i.text.isNotBlank() && v.items.count {
        it.ops.isNotEmpty() && it.text.trim().equals(i.text.trim(),true)
    }==1
    fun visualText(v:View60,text:String,box:Box60):Pair<String,Boolean>{
        require(text.isNotBlank() && !privateText(text))
        val matched=Ground60.reading(v,text,box)
        return if(matched!=null && matched.role!="ocr")Pair(text,true)
            else Pair("To interpretacja obrazu. Mogę się mylić. "+text,false)
    }
    fun applied(before:View60,after:View60,m:Move60):Boolean {
        if(before.pkg!=after.pkg || before.window!=after.window)return false
        val old=before.items.singleOrNull{it.id==m.id}?:return false
        val item=after.items.singleOrNull{it.id==m.id}?:return false
        if(old.box!=item.box||old.role!=item.role||m.op !in old.ops)return false
        if(m.op=="set_text")return old.emptyEditor && old.editorText==null && !item.emptyEditor && item.editable &&
            item.searchField==old.searchField && item.editorHint==old.editorHint && item.editorText==m.value && Fields63.safeValue(m.value)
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
    private fun spokenLabel(label:String):String{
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
            "selected" in i.state->"Zaznaczone."
            else->""
        }
        return (spokenLabel(i.text)+" "+suffix).trim()
    }
}

internal object Wire60 {
    private fun clean(s:String,n:Int)=s.replace(Regex("""[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]""")," ").take(n).dropLastWhile { it.isHighSurrogate() }
    private fun box(view:View60,b:Box60):JSONArray{
        fun unit(n:Int,d:Int)=(n.toLong()*1000/d).coerceIn(0,1000).toInt()
        val x=unit(b.left,view.width).coerceAtMost(999)
        val y=unit(b.top,view.height).coerceAtMost(999)
        return JSONArray(listOf(x,y,maxOf(x+1,unit(b.right,view.width)),maxOf(y+1,unit(b.bottom,view.height))))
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
    fun packet(task:Task50,seq:Int,app:String,view:View60,history:List<String>,photo:Photo60?, grant:Grant61?=null, phase:JSONObject?=null, offer:View60=view, available:Set<String>?=null):JSONObject{
        require(Guard60.safe(view)&&view.pkg==(grant?.takeIf{it.alias==app}?.pkg?:Apps60.packages[app])&&seq in 1..24)
        val mode=grant?.mode?:Access61.VISUAL
        require(grant==null || grant.alias==app && PublicAccess62.validMode(mode,grant.network,grant.autoTabs))
        require(photo==null || mode==Access61.VISUAL && grant?.network!=true && Mask62.allowed(view))
        require(photo==null || photo.view==view && Pixel63.valid(photo))
        val layout=grant?.takeIf{it.network}?.let{NetworkVision63.layout(view,it).associateBy{r->r.id}}
        require(layout==null || layout.isNotEmpty())
        val exposed=(photo?.let(Pixel63::exposed)?:Disclosure62.exposed(view)).associateBy{it.id}
        val nodes=JSONArray()
        var budget=23000
        val selected=Navigation61.selected(view)
        // Put the current page (with its actual content) ahead of destinations.
        for(item in offer.items.sortedByDescending{it.id==selected?.id}){
            val original=view.items.singleOrNull{it.id==item.id}?:continue
            require(item.copy(ops=original.ops)==original && original.ops.containsAll(item.ops))
            if(layout!=null && item.id !in layout)continue
            val onlyWrite=item.id !in exposed
            if(onlyWrite && (photo!=null || !item.emptyEditor || "set_text" !in item.ops ||
                    Guard60.classify(original,"set_text",grant,view)!=Decision60.ASK))continue
            val offeredOps=if(onlyWrite) listOf("set_text") else item.ops.filter{
                mode.allows(it) && Guard60.classify(original,it,grant,view)!=Decision60.DENY &&
                    (it !in listOf("click","toggle","progress","long") || Guard60.distinct(view,original))
            }
            val state=when{
                onlyWrite->"write_only"
                photo==null && layout==null && item.id==selected?.id->item.state+" · "+Navigation61.describe(view)
                else->item.state
            }
            val obj=JSONObject().put("id",item.id).put("role",if(onlyWrite && item.searchField)"SearchField" else clean(item.role,60))
                .put("text",clean(item.text,300)).put("state",clean(state,120))
                .put("box",box(view,layout?.get(item.id)?.box?:item.box)).put("ops",JSONArray(offeredOps))
            budget-=obj.toString().length+1
            if(budget<0)break
            nodes.put(obj)
        }
        val sentIds=(0 until nodes.length()).map{nodes.getJSONObject(it).getString("id")}.toSet()
        val hints=history.filter{line->Regex("""\bn\d{2,3}\b""").findAll(line).all{it.value in sentIds}}
        val simple=phase!=null && phase.getString("next").isEmpty() && phase.getJSONArray("context").length()==0
        val ops=operations(view,mode,photo!=null,task.supports63 && phase!=null,simple).filter{
            (available==null || it in available) && (grant?.allows(it)?:!it.startsWith("swipe_")) &&
                (it!="vision" || Mask62.allowed(view))
        }
        val screen=JSONObject().put("phase",phase).put("app",app).put("dialog",view.dialog).put("nodes",nodes)
            .put("ops",JSONArray(ops)).put("trail",JSONArray(hints.map{clean(it,160)}))
            .put("image",photo?.let{require(it.view==view);Base64.encodeToString(it.jpeg,Base64.NO_WRAP)}?:"")
        return JSONObject().put("text",task.goal).put("history",JSONArray()).put("voices",JSONArray(listOf("local")))
            .put("task",JSONObject().put("id",task.id).put("seq",seq).put("tools",JSONArray(task.offered.filter{it.startsWith("app_")})))
            .put("screen",screen)
    }
    /** A reply cannot add a command, address a withheld node or choose the
     * next app. Check against this exact offer, not just Android capabilities. */
    fun authorized(body:String,view:View60,screen:JSONObject):Move60 {
        val proposal=parse(body,view)
        val reply=JSONObject(body)
        val phase=screen.getJSONObject("phase")
        val expected=when(proposal.op){
            "defer"->phase.getString("defer").also{require(it.isNotBlank() && reply.length()==2)}
            "done","read_image"->phase.getString("next")
            else->""
        }
        require(if(expected.isEmpty()) !reply.has("advance") else reply.getString("advance")==expected)
        fun offered(options:JSONArray)=(0 until options.length()).any{options.getString(it)==proposal.op}
        if(proposal.id.isNotEmpty()){
            val nodes=screen.getJSONArray("nodes")
            val node=(0 until nodes.length()).map{nodes.getJSONObject(it)}.single{it.getString("id")==proposal.id}
            require(if(proposal.op=="done")node.getString("state")!="write_only" else offered(node.getJSONArray("ops")))
        }else when(proposal.op){
            "defer","abort"->require(proposal==Move60(proposal.op))
            "read_image"->require(screen.getString("image").isNotEmpty())
            else->require(offered(screen.getJSONArray("ops")))
        }
        return proposal
    }
    fun parse(body:String,view:View60):Move60 {
        val json=JSONObject(body)
        val op=json.get("op") as String
        require(!json.has("box") || json.optJSONArray("box")!=null)
        if(op=="set_text")require(json.length()==3 && json.opt("value") is String && json.opt("id") is String)
        val b=json.optJSONArray("box")?.let{
            require(it.length()==4)
            fun x(i:Int,d:Int)=(it.get(i) as Int).also{n->require(n in 0..1000)}*d/1000
            Box60(x(0,view.width),x(1,view.height),x(2,view.width),x(3,view.height)).also{r->require(r.left<r.right&&r.top<r.bottom)}
        }
        val value=json.optString(when(op){"read_image"->"text";"open"->"app";else->"value"},"")
        require(value.length<=180&&value==clean(value,180)&&!Guard60.privateText(value))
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
    fun opened(now:Long){until=now+360}
    fun event(type:Int,change:Int,now:Long){
        if(type!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return
        if(change and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED!=0)until=now+650
        if(change and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED!=0)until=now+180
    }
    fun busy(now:Long)=now<until
}
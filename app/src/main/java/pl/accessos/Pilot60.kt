package pl.accessos

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.content.pm.ApplicationInfo
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

internal object Apps60 {
    val packages=mapOf("clock" to "com.android.deskclock","calendar" to "com.android.calendar","music" to "com.android.music")
    val supported get()=Build.VERSION.SDK_INT>=34 && BuildConfig.BUILD_TYPE in setOf("pilot","mobileQa")
    private fun prefs(c:Context)=c.getSharedPreferences("pilot60",Context.MODE_PRIVATE)
    fun consented(c:Context)=supported && prefs(c).getBoolean("systemApps1",false)
    fun set(c:Context,on:Boolean){
        prefs(c).edit().putBoolean("systemApps1",on).apply()
        if(!on)NavService.current?.run60?.stop()
    }
    fun launch(pm:PackageManager,pkg:String):Intent? {
        if(pkg !in packages.values)return null
        pm.getLaunchIntentForPackage(pkg)?.let{return it.takeIf{candidate->candidate.component?.packageName==pkg}}
        if(pkg!=packages["music"])return null
        // Some system music packages expose only the official picker. No URI grants.
        val pick=Intent(Intent.ACTION_PICK).setType(MediaStore.Audio.Media.CONTENT_TYPE).setPackage(pkg)
        val component=pick.resolveActivity(pm)?.takeIf{it.packageName==pkg}?:return null
        return pick.setComponent(component)
    }
    fun grants(c:Context):List<String>{
        if(!consented(c)||NavService.current==null||!c.dailyUnlocked())return emptyList()
        return packages.filterValues { pkg -> runCatching {
            val pm=c.packageManager
            val app=pm.getApplicationInfo(pkg,0)
            val component=launch(pm,pkg)?.component
            app.enabled && app.flags and ApplicationInfo.FLAG_SYSTEM!=0 && component?.packageName==pkg
        }.getOrDefault(false) }.keys.map{"app_"+it}
    }
}
internal enum class Decision60 { DENY, ASK, AUTO }
internal object Guard60 {
    private val secret=Regex("""(?i)hasł|password|passkey|passcode|kod weryfik|verification code|one.time|authenticat|uwierzytel|logowanie|sign in|log in|zaloguj|\b(pin|otp|totp|2fa|cvv)\b|\b\d{6,}\b|\S+@\S+""")
    private val blocked=Regex("""(?i)usuń|wyślij|delete|remove|send|buy|zapłać|płatność|allow|grant|zezwól|share|udostępnij|konto|account|reset|factory|restore|erase|instal|purchase|pay now""")
    fun privateText(s:String)=secret.containsMatchIn(s)
    fun classify(i:Item60,op:String):Decision60 {
        if(op !in i.ops || privateText(i.text) || blocked.containsMatchIn(i.text))return Decision60.DENY
        if(op in listOf("up","down","left","right"))return Decision60.AUTO
        if(op=="click"&&i.role in listOf("Tab","TabView","ActionBar\$Tab","TabLayout\$Tab")&&i.text.isNotBlank())return Decision60.AUTO
        return Decision60.ASK
    }
    fun safe(view:View60)=view.items.none{privateText(it.text+" "+it.state)} && view.width>0 && view.height>0
    fun boundary(event:Int,change:Int)=event!=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
        change!=AccessibilityEvent.CONTENT_CHANGE_TYPE_TEXT
    fun sameRead(previous:View60,fresh:View60?)=fresh==previous
    fun distinct(v:View60,i:Item60)=i.text.isNotBlank() && v.items.count {
        it.ops.isNotEmpty() && it.text.trim().equals(i.text.trim(),true)
    }==1
    fun visualText(v:View60,text:String,box:Box60):Pair<String,Boolean>{
        require(text.isNotBlank() && !privateText(text))
        // Explorer drops a duplicate only if the Android label overlaps this region.
        val merged=Ground60.ocr(v,listOf(Item60("",text,"ocr","",box, emptyList())))
        val match=merged.size==v.items.size && v.items.any{it.text.trim().equals(text.trim(),true)}
        return if(match)Pair(text,true)
            else Pair("To interpretacja obrazu. Mogę się mylić. "+text,false)
    }
    fun applied(before:View60,after:View60,m:Move60):Boolean {
        if(before.pkg!=after.pkg || before.window!=after.window)return false
        val old=before.items.singleOrNull{it.id==m.id}?:return false
        val item=after.items.singleOrNull{it.id==m.id}?:return false
        if(old.box!=item.box||old.role!=item.role||m.op !in old.ops)return false
        if(m.op=="set_text")return item.text.substringBefore(" · ")==m.value && item.text!=old.text
        if(old.text!=item.text || old.state==item.state)return false
        fun flag(i:Item60)=i.state.split(' ').firstOrNull{it.startsWith("checked=")}
        return when(m.op){
            "progress"-> item.state.substringAfter("current=","").substringBefore(' ').toFloatOrNull()?.let{
                it.isFinite()&&it==m.value.toFloatOrNull()
            }==true
            "toggle"->setOf(flag(item),flag(old))==setOf("checked=true","checked=false")
            else->false
        }
    }
    fun spoken(i:Item60):String{
        val suffix=when{
            "checked=true" in i.state->"Włączone."
            "checked=false" in i.state->"Wyłączone."
            "current=" in i.state->"Wartość "+i.state.substringAfter("current=").substringBefore(' ')
            "selected" in i.state->"Zaznaczone."
            else->""
        }
        return (i.text+" "+suffix).trim()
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
    fun packet(task:Task50,seq:Int,app:String,view:View60,history:List<String>,photo:Photo60?):JSONObject{
        require(Guard60.safe(view)&&view.pkg==Apps60.packages[app]&&seq in 1..24)
        val nodes=JSONArray()
        var budget=23000
        for(item in view.items){
            val obj=JSONObject().put("id",item.id).put("role",clean(item.role,60))
                .put("text",clean(item.text,300)).put("state",clean(item.state,120))
                .put("box",box(view,item.box)).put("ops",JSONArray(item.ops.filter{ Guard60.classify(item,it)!=Decision60.DENY }))
            budget-=obj.toString().length+1
            if(budget<0)break
            nodes.put(obj)
        }
        val ops=mutableListOf("back","wait","home")
        if(!view.dialog)ops.add(if(photo==null)"vision" else "tap")
        val screen=JSONObject().put("app",app).put("dialog",view.dialog).put("nodes",nodes)
            .put("ops",JSONArray(ops)).put("trail",JSONArray(history.map{clean(it,160)}))
            .put("image",photo?.let{require(it.view==view);Base64.encodeToString(it.jpeg,Base64.NO_WRAP)}?:"")
        return JSONObject().put("text",task.goal).put("history",JSONArray()).put("voices",JSONArray(listOf("local")))
            .put("task",JSONObject().put("id",task.id).put("seq",seq).put("tools",JSONArray(task.offered.filter{it.startsWith("app_")})))
            .put("screen",screen)
    }
    fun parse(body:String,view:View60):Move60 {
        val json=JSONObject(body)
        val op=json.getString("op")
        val b=json.optJSONArray("box")?.let{
            require(it.length()==4)
            fun x(i:Int,d:Int)=it.getInt(i).also{n->require(n in 0..1000)}*d/1000
            Box60(x(0,view.width),x(1,view.height),x(2,view.width),x(3,view.height)).also{r->require(r.left<r.right&&r.top<r.bottom)}
        }
        val value=json.optString(when(op){"read_image"->"text";"open"->"app";else->"value"},"")
        require(value.length<=180&&value==clean(value,180)&&!Guard60.privateText(value))
        return Move60(op,json.optString("id",""),value,b)
    }
}

// A transient pane may arrive only after the launch animation and disappear seconds later.
// Delay observation, never replay a pending action. A permanent pane is observed as-is.
internal class Settling60 {
    private var until=0L
    fun opened(now:Long){until=now+1650}
    fun event(type:Int,change:Int,now:Long){
        if(type!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return
        if(change and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED!=0)until=now+6500
        if(change and AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED!=0)until=now+320
    }
    fun busy(now:Long)=now<until
}

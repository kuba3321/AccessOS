package pl.accessos

import android.annotation.TargetApi
import android.content.*
import android.media.*
import android.os.*
import android.util.Log
import kotlin.concurrent.thread

private val logOps60=setOf("done","click","long","toggle","set_text","progress","up","down","left","right","back","home","wait","open","abort","tap","read_image","vision")

/** One user-initiated run. All decisions and service actions serialize on the main looper. */
@TargetApi(34)
internal class Control60(
    private val service:NavService, private val task:Task50, private val profile:MilaProfile,
    private var app:String, private val dismiss:()->Unit
) {
    private val main=Handler(Looper.getMainLooper())
    private val voice=(service.application as AccessApp).liveVoice
    private val panel=ControlPanel50(service,::stop)
    private val driver=Hands60(service){service.revision60}
    private val observer:Observation60=driver
    private val actuator:Actuator60=driver
    private val vision=Vision60(service)
    private val audio=service.getSystemService(AudioManager::class.java)
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener{if(it<0)stop()}.build()
    val settling=Settling60()
    private val runtime=Runtime60(now=SystemClock::elapsedRealtime)
    private var next=1
    private var running=false
    private var transferred=false
    private var ending=false
    private var attempts=0
    private var deadline=0L
    private var speaking=false
    private var afterCue:(()->Unit)?=null
    private var call:MilaClient?=null
    private var mutation:Pair<View60,Move60>?=null
    private var held:Photo60?=null
    private var evidence:View60?=null
    private var readArea:Box60?=null
    private fun stillVisible(v:View60,fresh:View60?):Boolean {
        if(fresh==null)return false
        return readArea?.let{Ground60.sameRegion(v,fresh,it)}?:Guard60.sameRead(v,fresh)
    }
    private val pkg get()=Apps60.packages.getValue(app)
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){stop()}
    }
    private val progress=ControlProgress50{msg->
        if(active() && !ending && !speaking){
            speaking=true
            voice.say(msg,1f,{}){ok->
                speaking=false
                val pending=afterCue
                afterCue=null
                if(!ok)stop() else if(active())pending?.invoke()
            }
        }
    }

    private fun active()=running && SystemClock.elapsedRealtime()<deadline && service.run60===this && NavService.current===service &&
        service.dailyUnlocked() && panel.ready && Apps60.consented(service)
    private fun allowed(alias:String)=active() && "app_"+alias in task.offered && "app_"+alias in Apps60.grants(service)
    private fun read():View60?=if(!active())null else observer.observe(pkg)?.takeIf(Guard60::safe)
    private fun exact(view:View60)=active() && read()==view
    private fun current(v:View60,m:Move60):Boolean {
        val fresh=read()?:return false
        val valid=fresh==v || (m.id.isNotEmpty() && HandsPolicy60.permits(v,fresh,m))
        if(!valid)Log.i("MilaAndroid","stale rev=${fresh.revision!=v.revision} count=${v.items.size!=fresh.items.size} labels=${fresh.items.map{it.text}!=v.items.map{it.text}} bounds=${fresh.items.map{it.box}!=v.items.map{it.box}}")
        return valid
    }
    private fun stage(id:String){
        panel.stage(id)
        progress.stage(id)
        Log.i("MilaAndroid","stage=$id")
    }
    fun start(announced:Boolean){
        deadline=SystemClock.elapsedRealtime()+150000
        service.run60=this
        running=true
        try{
            val f=IntentFilter(Intent.ACTION_SCREEN_OFF).apply{addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)}
            service.registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED)
            if(!panel.show())return stop()
        }catch(_:RuntimeException){return stop()}
        fun arm(n:Int){
            if(!running)return
            if(!panel.ready && n>0){main.postDelayed({arm(n-1)},50);return}
            if(!allowed(app))return stop()
            if(!launch(app))return stop()
            transferred=true
            dismiss()
            if(!running || audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)return stop()
            voice.onRouteLost=::stop
            progress.start(announced)
            progress.stage("open")
            watch()
        }
        main.postDelayed({arm(20)},120)
        main.postDelayed({stop()},150000)
    }
    private fun launch(alias:String):Boolean {
        if(!allowed(alias))return false
        return runCatching {
            val name=Apps60.packages.getValue(alias)
            val intent=checkNotNull(Apps60.launch(service.packageManager,name))
            require(intent.component?.packageName==name)
            service.scope60(name)
            require(!service.isCacheEnabled && service.serviceInfo.packageNames?.singleOrNull()==name)
            service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            app=alias
            settling.opened(SystemClock.elapsedRealtime())
            awaitView(58,650)
            true
        }.getOrDefault(false)
    }
    private fun watch(){
        if(!active() || evidence?.let{!stillVisible(it,read())}==true)return stop()
        main.postDelayed(::watch,350)
    }

    // Only re-read; never replay an operation if an acknowledgement is missing.
    private fun awaitView(left:Int=48,delay:Long=310,last:View60?=null){
        main.postDelayed({
            if(!active() || ending)return@postDelayed
            val v=if(settling.busy(SystemClock.elapsedRealtime()))null else read()
            if(v!=null && v==last)decide(v,null)
            else if(left>0)awaitView(left-1,145,v)
            else fail("Nie widzę stabilnego, dozwolonego okna. Przerwałam działanie.")
        },delay)
    }
    private fun decide(v:View60,photo:Photo60?){
        if(!allowed(app) || !exact(v))return stop()
        mutation?.let { (before,op)->
            mutation=null
            if(!Guard60.applied(before,v,op))return fail("Nie potwierdziłam zmiany. Sprawdź stan przed ponowną próbą.")
        }
        if(!runtime.observe(v))return fail()
        if(held!==photo)held?.jpeg?.fill(0)
        held=photo
        val seq=next++
        val client=MilaClient(profile)
        val alias=app
        val history=runtime.history()
        call=client
        stage("search")
        thread(name="Mila-operator",isDaemon=true){
            val result=runCatching{
                val body=Wire60.packet(task,seq,alias,v,history,photo)
                val proposal=Wire60.parse(client.next60(body),v)
                if(proposal.id.isNotEmpty()){
                    val nodes=body.getJSONObject("screen").getJSONArray("nodes")
                    require((0 until nodes.length()).any{nodes.getJSONObject(it).getString("id")==proposal.id})
                }
                proposal
            }
            main.post {
                if(!active() || ending || call!==client)return@post
                call=null
                val move=result.getOrNull()
                Log.i("MilaAndroid","seq=$seq image=${photo!=null} op=${move?.op?.takeIf{it in logOps60}?:"refused"}")
                if(move==null)return@post fail((result.exceptionOrNull() as? MilaHttpFailure)?.hint
                    ?:"Nie otrzymałam bezpiecznej odpowiedzi. Spróbuj ponownie.")
                handle(v,photo,move)
            }
        }
    }
    private fun handle(v:View60,photo:Photo60?,m:Move60){
        if(!allowed(app))return stop()
        if(m.op=="read_image" || m.op=="done" || m.op=="abort"){
            if(m.op=="abort" || (m.op=="done" && !runtime.allows(v,m)))return fail()
            // These are terminal server decisions. Never request another step from a closed task.
            val fresh=read()
            readArea=if(m.op=="read_image")m.box else null
            if(fresh==null || !stillVisible(v,fresh)){
                Log.i("MilaAndroid","read=stale sameWindow=${fresh?.window==v.window} sameLayout=${fresh?.items?.map{it.box}==v.items.map{it.box}}")
                return fail("Ekran się zmienił. Nie potwierdzę wyniku.")
            }
            Log.i("MilaAndroid","read=stable")
            if(m.op=="done"){
                val node=fresh.items.singleOrNull{it.id==m.id}?:return fail()
                return finish(Guard60.spoken(node).ifBlank{return fail()},fresh)
            }
            val img=photo?:return fail()
            val box=m.box?:return fail()
            if(fresh.dialog || m.value.isBlank())return fail()
            val (text,verified)=Guard60.visualText(fresh,m.value,box)
            return checkPixels(fresh,img,box,false){finish(text,fresh,verified)}
        }
        if(!current(v,m)){
            if(m.op in listOf("vision","open","home"))return fail("Ekran się zmienił. Spróbuj ponownie.")
            return changed(v)
        }
        if(!runtime.allows(v,m))return fail("Nie widzę postępu. Zatrzymuję działanie.")
        runtime.sent(v,m)
        when(m.op){
            "wait"->{stage("wait");awaitView(delay=750)}
            "open"->if(!launch(m.value))fail()
            "vision"->{
                if(v.dialog||photo!=null)return fail()
                stage("verify")
                vision.capture(v,{exact(v)}){img->
                    if(active()&&!ending){
                        if(img==null)fail("Nie mogę bezpiecznie pobrać obrazu tego okna.")
                        else decide(v,img)
                    }
                }
            }
            "tap"->{
                val img=photo?:return fail()
                val box=m.box?:return fail()
                if(v.dialog)return fail()
                val hit=Ground60.match(v,box)
                if(hit==null && !Ground60.unmapped(v,box))return fail()
                if(hit!=null && Guard60.classify(hit,"click")==Decision60.DENY)return fail()
                val target=hit?.text?.takeIf{it.isNotBlank()} ?: return fail("Nie mogę potwierdzić znaczenia tego elementu.")
                if(!Guard60.distinct(v,hit))return fail("Kilka elementów ma ten opis. Nie naciskam.")
                ask(v,m,"Nacisnąć element $target?"){
                    checkPixels(v,img,box,true){execute(v,Move60("click",hit.id))}
                }
            }
            "back"->execute(v,m)
            "home"->ask(v,m,"Wrócić na ekran główny?"){execute(v,m)}
            else->{
                val item=v.items.singleOrNull{it.id==m.id}?:return fail()
                if(m.op=="click"&&!Guard60.distinct(v,item))return fail("Nie mogę jednoznacznie wskazać przycisku.")
                when(Guard60.classify(item,m.op)){
                    Decision60.DENY->fail()
                    Decision60.AUTO->execute(v,m)
                    Decision60.ASK->{
                        val verb=when(m.op){
                            "progress"->"Ustawić wartość ${m.value} na suwaku"
                            "toggle"->"Przełączyć"
                            "long"->"Przytrzymać"
                            "set_text"->"Zastąpić treść tekstem ${m.value} w polu"
                            else->"Nacisnąć"
                        }
                        if(!Guard60.distinct(v,item))return fail("Nie mogę rozpoznać elementu.")
                        ask(v,m,"$verb ${item.text}?"){execute(v,m)}
                    }
                }
            }
        }
    }
    private fun changed(v:View60){
        if(++attempts>2 || read()?.window!=v.window)return fail("Ekran się zmienił. Przerwałam działanie.")
        // A stale proposal is consumed but never executed.
        if(!runtime.allows(v,Move60("wait")))return fail()
        runtime.sent(v,Move60("wait"))
        awaitView()
    }
    private fun checkPixels(v:View60,img:Photo60,box:Box60,node:Boolean,perform:()->Unit){
        stage("verify")
        fun currentArea()=if(node)exact(v) else stillVisible(v,read())
        vision.capture(v,{currentArea()}){latest->
            if(!active()||ending){latest?.jpeg?.fill(0);return@capture}
            if(latest==null)return@capture fail()
            thread(name="Mila-region",isDaemon=true){
                val ok=runCatching{if(node)Ground60.sameTarget(img,latest,box) else Ground60.samePixels(img,latest,box)}.getOrDefault(false)
                latest.jpeg.fill(0)
                main.post{
                    if(active()&&!ending){
                        if(ok&&currentArea()){
                            Log.i("MilaAndroid","pixels=stable")
                            perform()
                        }else fail("Obraz się zmienił. Nie potwierdzę wyniku.")
                    }
                }
            }
        }
    }
    private fun execute(v:View60,m:Move60){
        if(!allowed(app))return stop()
        stage(if(m.op=="back")"back" else "verify")
        when(actuator.perform(v,m)){
            Dispatch60.STALE->return fail("Widok się zmienił. Nie wykonałam gestu.")
            Dispatch60.UNSUPPORTED->return fail("Android nie udostępnia tej czynności.")
            Dispatch60.UNKNOWN->return fail("Nie potwierdziłam działania. Nie powtarzam go.")
            Dispatch60.ACCEPTED->Log.i("MilaAndroid","dispatch=accepted")
        }
        if(m.op=="home"){
            main.postDelayed({
                if(!active())return@postDelayed
                val home=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                val launcher=home.resolveActivity(service.packageManager)?.packageName
                val foreground=runCatching{service.rootInActiveWindow?.packageName?.toString()}.getOrNull()
                if(launcher!=null && foreground==launcher)finish("Widzę ekran główny.",null)
                else fail("Nie potwierdziłam ekranu głównego.")
            },800)
            return
        }
        if(m.op in listOf("toggle","set_text","progress"))mutation=v to m
        if(m.op in listOf("click","back","long"))settling.opened(SystemClock.elapsedRealtime())
        awaitView(58)
    }
    private fun afterSpeech(f:()->Unit){
        progress.close()
        if(speaking)afterCue=f else f()
    }
    private fun ask(v:View60,m:Move60,question:String,act:()->Unit){
        if(question.length>240)return fail()
        afterSpeech {
            if(!current(v,m))return@afterSpeech fail()
            panel.stage("verify")
            voice.say("$question Potwierdź po lewej na dolnym pasku albo dotknij Stop.",1f,{}){ok->
                if(!ok)stop()
                else if(!current(v,m))fail("Okno zmieniło się przed zgodą.")
                else panel.confirmation{if(current(v,m))act() else fail()}
            }
        }
    }
    private fun fail(msg:String="Nie potrafię potwierdzić wyniku. Spróbuj ponownie.")=finish(msg,null)
    private fun finish(msg:String,v:View60?,confirmed:Boolean=v!=null){
        if(!active()||ending)return
        ending=true
        evidence=v
        panel.stage(if(v==null)"error" else "verify")
        Log.i("MilaAndroid","evidence=$confirmed")
        afterSpeech{
            if(!active()||v!=null&&!stillVisible(v,read()))return@afterSpeech stop()
            voice.say(msg,1f,{}){ok->
                if(!active())return@say
                val back=ok && read()!=null
                Log.i("MilaAndroid","played=$ok return=$back")
                stop()
                if(back)runCatching{
                    service.startActivity(Intent(service,MilaFrontActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }
    fun stop(){
        if(!running)return
        running=false
        held?.jpeg?.fill(0)
        held=null
        runtime.stop()
        call?.stop()
        call=null
        afterCue=null
        main.removeCallbacksAndMessages(null)
        progress.close()
        runCatching{service.unregisterReceiver(receiver)}
        runCatching{service.scope60(null)}
        if(service.run60===this)service.run60=null
        panel.close()
        if(transferred){
            voice.onRouteLost=null
            voice.stop()
            audio.abandonAudioFocusRequest(focus)
        }else dismiss()
        Log.i("MilaAndroid","stopped")
    }
}

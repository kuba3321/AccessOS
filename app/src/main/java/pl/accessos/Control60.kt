package pl.accessos

import android.annotation.TargetApi
import android.content.*
import android.media.*
import android.os.*
import android.util.Log
import kotlin.concurrent.thread

private val logOps60=setOf("done","click","long","toggle","set_text","progress","up","down","left","right","back","home","wait","open","abort","tap","read_image","vision","defer","drag_slider","read_chart")

/** One user-initiated run. All decisions and service actions serialize on the main looper. */
@TargetApi(34)
internal class Control60(
    private val service:NavService, private val task:Task50, private val profile:MilaProfile,
    private var app:String, private val scope:Scope61, private val dismiss:()->Unit
) {
    private val main=Handler(Looper.getMainLooper())
    private val voice=(service.application as AccessApp).liveVoice
    private val panel=ControlPanel50(service,::stop)
    private var frameDeadline=Long.MAX_VALUE
    private val driver=Hands60(service,{active()&&!ending&&!frozen()&&SystemClock.uptimeMillis()<=frameDeadline}){service.revision60}
    private val observer:Observation60=driver
    private val actuator:Actuator60=driver
    private val vision=Vision60(service)
    private val audio=service.getSystemService(AudioManager::class.java)
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener{if(it<0)stop()}.build()
    val settling=Settling60()
    private val runtime=Runtime60(scope.steps,scope.timeout,now=SystemClock::elapsedRealtime)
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
    private val pkg get()=scope.grants.getValue(app).pkg
    private val grant get()=scope.grants.getValue(app)
    private val planner get()=scope.planner
    private var paused=false
    private var commandSpeaking=false
    private var generation=0
    private var nextNeedsPhoto=false
    private var priorTerminal=false
    private fun pauseTask(unissued:Boolean=false):Boolean{
        if(paused)return true
        if(!runtime.pause(unissued=unissued||awaitingConsent)||planner?.pause()==false)return false
        ++generation
        paused=true
        deferred=null
        invalidateQuestion()
        held?.jpeg?.fill(0)
        held=null
        if(visualEffect!=null)return false
        return true
    }
    private fun resumeTask():Boolean{
        if(!paused||!runtime.resume()||planner?.resume(app)==false)return false
        paused=false
        if(call==null)deferred=::freshDecision
        return true
    }
    private fun freshDecision(){
        // A terminal answer cannot be reopened. A requested image is always acquired again.
        if(priorTerminal)return fail("Zakończyłam poprzedni odczyt bez potwierdzenia. Poproś o nowy.")
        if(!nextNeedsPhoto)return awaitView(delay=100)
        val v=read()?:return fail()
        if(v.dialog||grant.mode!=Access61.VISUAL||!runtime.prepareCapture(v))return fail()
        val epoch=generation
        vision.capture(v,{generation==epoch&&exact(v)&&!frozen()}){pic->
            if(epoch!=generation||!active()||ending){pic?.jpeg?.fill(0);return@capture}
            if(pic==null)return@capture fail()
            held=pic
            gate{decide(v,pic)}
        }
    }
    private var deferred:(()->Unit)?=null
    private var awaitingConsent=false
    private var pending:String?=null
    private var accept:(()->Unit)?=null
    private var repeatQuestion:(()->Unit)?=null
    private var commandCall:MilaClient?=null
    private var controls=0
    private var correction=""
    private var localCorrection=false
    private fun consent63()=task.supports63 && Registry61.overlap(service)
    private fun mayCapture63()=consent63() && !issued && !ending && !awaitingConsent && pending==null &&
        visualEffect==null && mutation==null && !priorTerminal && afterCue==null && active()
    private var visualEffect:Pair<Photo60,Move60>?=null
    private var issued=false
    private val commands:Voice61?=if(Registry61.microphone(service))Voice61(profile,
        valid={active() && !ending && Registry61.microphone(service)},
        permittedWindow={transferred && read()!=null},
        freeze={panel.confirmation(null);panel.stage("listen")},heard=::heard,stop=::stop,
        failure={msg->if(!ending)fail(msg)}
    ) else null
    private fun frozen()=paused || commandSpeaking || commands?.blocked==true
    // Exactly one continuation. No unverified execution while the user is speaking.
    private fun gate(action:()->Unit){
        if(!active()||ending)return
        if(frozen()){
            if(deferred!=null)return stop()
            deferred=action
        }else action()
    }
    private fun resumeFlow(){
        if(!active()||ending)return
        val askAgain=repeatQuestion
        if(!paused && askAgain!=null){
            invalidateQuestion()
            askAgain()
            return
        }
        commands?.listen(paused=paused)
        if(paused)return
        val action=deferred
        deferred=null
        action?.invoke()
    }
    private fun invalidateQuestion(){
        panel.confirmation(null)
        awaitingConsent=false
        pending=null
        accept=null
        repeatQuestion=null
    }
    private fun heard(turn:Voice61Turn){
        if(!active()||ending)return
        if(read()==null)return lostWindow()
        if(turn.overlap && (!paused || !mayCapture63() || turn.pending!=null))return stop()
        if(Guard60.privateText(turn.text))return fail("Przerwałam działanie, żeby chronić dane logowania.")
        if(turn.text.isEmpty())return command(turn,"unclear")
        val client=MilaClient(profile)
        commandCall=client
        val seq=++controls
        thread(name="Mila-goal",isDaemon=true){
            val result=runCatching{
                require(!turn.overlap || consent63())
                client.next60(turn.packet(task.id,seq))
            }.getOrNull()
            main.post{
                if(!active()||ending||protected||client!==commandCall)return@post
                commandCall=null
                if(read()==null)return@post lostWindow()
                if(turn.overlap && (!paused || !mayCapture63()))return@post stop()
                if(result==null)fail("Nie rozpoznałam dalszego polecenia. Przerwałam działanie.")
                else command(turn,result)
            }
        }
    }
    private fun command(turn:Voice61Turn,action:String){
        commands?.resolve(turn,action){op->
            if(!active()||ending)return@resolve
            Log.i("MilaAndroid","voice=$op")
            when(op){
                "cancel","reject"->return@resolve fail("Anulowałam dalsze działania.")
                "confirm"->{
                    if(turn.pending==null||turn.pending!=pending||paused)return@resolve stop()
                    val go=accept?:return@resolve stop()
                    invalidateQuestion()
                    commands.listen()
                    return@resolve go()
                }
                "pause","unclear"->if(!pauseTask())return@resolve fail()
                "resume"->if(!resumeTask())return@resolve fail()
                "correct"->{
                    // A correction never repeats an earlier gesture or authorizes a new app.
                    if(issued||!scope.correct(turn.text)||!pauseTask())
                        return@resolve fail("Zatrzymałam poprzedni plan. Podaj nowy cel po powrocie do Mili.")
                    if(!turn.overlap){
                        correction=turn.text
                        localCorrection=false
                        if(!resumeTask())return@resolve fail()
                    }
                }
            }
            val msg=when(op){
                "pause"->"Wstrzymałam zadanie. Możesz je wznowić."
                "resume"->"Wznawiam."
                "status"->"Aplikacja "+grant.label+". Potwierdzone odczyty: "+scope.completed+
                    if(paused)" . Zadanie wstrzymane." else if(pending!=null)" . Czekam na decyzję." else " . Sprawdzam ekran."
                "correct"->if(turn.overlap)"Usłyszałam poprawkę. ${turn.text}. Zadanie wstrzymane. Poproś o wznowienie lub popraw." else "Uwzględnię poprawkę."
                else->"Nie zrozumiałam. Wstrzymuję działanie.".also{paused=true}
            }
            if(!commands.mute())return@resolve stop()
            commandSpeaking=true
            announce(msg){ok->
                commandSpeaking=false
                if(!ok||!active()||ending)return@announce stop()
                if(turn.overlap && op=="correct"){
                    if(!paused || !mayCapture63() || read()==null)return@announce lostWindow()
                    // Commit only after the user heard the complete proposed correction.
                    localCorrection=true
                    correction=turn.text
                }
                resumeFlow()
            }
        }
    }
    // During announcements, an opt-in local transcript can propose a correction.
    // It may never grant permission or resume execution.
    private fun announce(text:String,unissued:Boolean=false,done:(Boolean)->Unit){
        val input=commands?:return voice.say(text,1f,{},done)
        val commandReading=commandSpeaking && paused && !unissued
        fun interrupt(turn:Voice61Turn?){
            val waitingForQuestion=afterCue!=null && !ending
            speaking=false
            afterCue=null
            commandSpeaking=false
            if(!active() || ending || commandReading)stop()
            else if(!pauseTask(unissued || waitingForQuestion))fail("Nie mogę bezpiecznie wznowić tej czynności.")
            else {
                panel.stage("listen")
                if(turn==null)input.listen(paused=true) else heard(turn)
            }
        }
        input.announce(voice,text,interrupted={interrupt(null)},done=done,
            allowOverlap={ !unissued && !commandReading && mayCapture63() },overlap={interrupt(it)})
    }
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){stop()}
    }
    private val progress:ControlProgress50=ControlProgress50{msg->
        if(active() && !ending && !speaking && !frozen() && pending==null && commands?.mute()!=false){
            speaking=true
            announce(msg){ok->
                speaking=false
                val pending=afterCue
                afterCue=null
                if(!ok)stop() else if(active()){if(pending!=null)pending() else if(!ending)commands?.listen()}
            }
        }
    }

    private fun active()=running && SystemClock.elapsedRealtime()<deadline && service.run60===this && NavService.current===service &&
        (!localCorrection || consent63()) && service.dailyUnlocked() && panel.ready && Apps60.consented(service) && scope.current(service)
    private fun allowed(alias:String)=active() && "app_"+alias in task.offered && alias in scope.grants
    private val identity:SecureIdentity63=SecureIdentity63.localOnly
    private var protected=false
    private fun read():View60?{
        if(!active() || protected)return null
        val screen=observer.observe(pkg)
        if(driver.handoffRequired || screen!=null && !Guard60.safe(screen)){
            protected=true
            commands?.close()
            call?.stop()
            commandCall?.stop()
            held?.jpeg?.fill(0)
            invalidateQuestion()
            identity.handoff(IdentityScope63(pkg,grant.signer,grant.version))
            main.post{if(active() && !ending)fail("Zatrzymałam się przed chronionym ekranem. Nie dyktuj haseł ani kodów.")}
            return null
        }
        return screen
    }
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
    fun start(announced:Boolean,host:MilaFrontActivity){
        deadline=SystemClock.elapsedRealtime()+scope.timeout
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
            fun transfer(){
            if(!launch(app))return fail("Nie otworzyłam aplikacji. Uruchom zadanie ponownie.")
            transferred=true
            dismiss()
            if(!running || audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)return stop()
            voice.onRouteLost=::stop
            progress.start(announced)
            progress.stage("open")
            watch()
            }
            if(commands==null)transfer() else commands.start(host,::transfer)
        }
        main.postDelayed({arm(20)},120)
        main.postDelayed({stop()},scope.timeout)
    }
    private fun launch(alias:String):Boolean {
        if(!allowed(alias)||frozen())return false
        return runCatching {
            val name=scope.grants.getValue(alias).pkg
            val intent=checkNotNull(Apps60.launch(service.packageManager,name))
            require(intent.component?.packageName==name)
            driver.form.clear()
            service.scope60(name)
            require(!service.isCacheEnabled && service.serviceInfo.packageNames?.singleOrNull()==name)
            require(allowed(alias)&&!frozen())
            service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            app=alias
            settling.opened(SystemClock.elapsedRealtime())
            awaitView(58,360)
            true
        }.getOrDefault(false)
    }
    private fun lostWindow(){
        if(!protected)fail("Nie widzę dozwolonego okna. Przerwałam działanie.")
    }
    private var watchRevision=-1L
    private fun watch(){
        if(!active() || evidence?.let{!stillVisible(it,read())}==true)return stop()
        if(!ending && commands!=null && transferred && !settling.busy(SystemClock.elapsedRealtime()) &&
            (paused || pending!=null || commands.blocked || watchRevision!=service.revision60)){
            val screen=read()
            if(screen==null && (protected || paused || pending!=null || commands.blocked))return lostWindow()
            if(screen!=null)watchRevision=screen.revision
        }
        main.postDelayed(::watch,350)
    }

    // Only re-read; never replay an operation if an acknowledgement is missing.
    private fun awaitView(left:Int=48,delay:Long=185,last:View60?=null,stable:Int=0){
        val epoch=generation
        main.postDelayed({
            if(!active() || ending || epoch!=generation)return@postDelayed
            if(frozen()){gate{awaitView(left,100)};return@postDelayed}
            val v=if(settling.busy(SystemClock.elapsedRealtime()))null else read()
            val matches=if(v!=null && v==last)stable+1 else 0
            val settlingPane=v!=null && (v.dialog || v.items.none{it.text.isNotBlank() || it.ops.isNotEmpty()} ||
                v.items.any{it.role=="ProgressBar" && it.slider==null})
            if(protected)return@postDelayed fail("Zatrzymałam się przed chronionym ekranem. Nie dyktuj haseł ani kodów.")
            if(v!=null && matches >= (if(settlingPane) 6 else 1))decide(v,null)
            else if(left>0)awaitView(left-1,145,v,matches)
            else fail("Nie widzę stabilnego, dozwolonego okna. Przerwałam działanie.")
        },delay)
    }
    private fun decide(v:View60,photo:Photo60?){
        if(!allowed(app) || !exact(v))return stop()
        mutation?.let { (before,op)->
            mutation=null
            if(!Guard60.applied(before,v,op))return fail("Nie potwierdziłam zmiany. Sprawdź stan przed ponowną próbą.")
            if(op.op=="set_text"){
                driver.form.accepted(before,op)
                return decide(driver.form.observe(v),null)
            }
        }
        val prior=visualEffect
        if(prior!=null){
            val epoch=generation
            return vision.capture(v,{epoch==generation && held===prior.first && exact(v) && !frozen()}){after->
                if(epoch!=generation || !active() || ending){after?.jpeg?.fill(0);return@capture}
                if(after==null)return@capture fail("Nie potwierdziłam obrazu po geście.")
                thread(name="Mila-verify",isDaemon=true){
                    val move=prior.second
                    val changed=try{
                        val result=Visual61.effect(prior.first,after,move)
                        when {
                            move.op=="drag_slider" -> result==VisualEffect61.REGION_CHANGED &&
                                Shape63.measure(move,after).track?.let{move.track?.moved(it,move.percent?:0)}==true
                            else -> result==VisualEffect61.REGION_CHANGED ||
                                result==VisualEffect61.INVALID && prior.first.view.window!=v.window
                        }
                    }catch(_:RuntimeException){false}finally{after.jpeg.fill(0)}
                    main.post{
                        if(epoch!=generation || !active() || ending || held!==prior.first)return@post
                        visualEffect=null
                        if(!changed || !exact(v))fail("Nie potwierdziłam zmiany po geście. Nie powtarzam go.")
                        else gate{decide(v,null)}
                    }
                }
            }
        }
        if(!scope.observe(app,v,runtime))return fail()
        if(held!==photo)held?.jpeg?.fill(0)
        held=photo
        Log.i("MilaAndroid","view nodes=${v.items.size} labels=${v.items.count{it.text.isNotEmpty()}}")
        val seq=next++
        val client=MilaClient(profile)
        val alias=app
        val offer=runtime.available(v)
        val epoch=generation
        val phase=scope.phase(correction,runtime).also{if(!task.supportsDefer)it.remove("defer")}
        val ops=runtime.availableOps(v,Wire60.operations(v,grant.mode,photo!=null,task.supports63,planner==null && correction.isBlank()).toSet())
        val history=runtime.history(includeTab=photo==null && !grant.network)
        val progress=if(task.supports70) runtime.progress70(planner?.remaining ?: 1,scope.completed) else null
        val snapshotGrant=grant
        val needsConsent=localCorrection
        call=client
        stage("search")
        thread(name="Mila-operator",isDaemon=true){
            val result=runCatching{
                val body=Wire60.packet(task,seq,alias,v,history,photo,snapshotGrant,phase,offer,ops)
                require(!needsConsent || consent63())
                Shape63.measure(Wire60.authorized(client.next60(body,progress),v,body.getJSONObject("screen")),photo)
            }
            main.post {
                if(!active() || ending || protected || call!==client)return@post
                call=null
                val move=result.getOrNull()
                Log.i("MilaAndroid","seq=$seq image=${photo!=null} op=${move?.op?.takeIf{it in logOps60}?:"refused"}")
                if(move==null)return@post fail((result.exceptionOrNull() as? MilaHttpFailure)?.hint
                    ?:"Nie otrzymałam bezpiecznej odpowiedzi. Spróbuj ponownie.")
                nextNeedsPhoto=move.op=="vision"
                priorTerminal=move.op in setOf("home","abort","done","read_image","read_chart","open","defer")
                if(epoch!=generation){
                    if(!paused)gate(::freshDecision)
                }else gate{handle(v,photo,move)}
            }
        }
    }
    private fun handle(v:View60,photo:Photo60?,m:Move60){
        if(!allowed(app))return stop()
        if(m.op=="defer"){
            if(!task.supportsDefer || correction.isNotBlank() || m!=Move60("defer") ||
                frozen() || !exact(v) || !scope.defer(app,v,runtime))return fail()
            return nextMilestone(planner?.current?.app?:return fail())
        }
        if(!grant.allows(m.op))return fail()
        if(m.box!=null && (photo==null || !Pixel63.clear(photo,m.box)))return fail("Ten obszar może zawierać dane prywatne.")
        if(m.id.isEmpty()&&m.op !in setOf("abort","read_image")&&
            m.op !in Wire60.operations(v,grant.mode,photo!=null,task.supports63,planner==null && correction.isBlank()))return fail()
        if(m.op=="read_chart" || m.op=="read_image" || m.op=="done" || m.op=="abort"){
            if(m.op=="abort" || !runtime.allows(v,m))return fail()
            // These are terminal server decisions. Never request another step from a closed task.
            val fresh=read()
            readArea=if(m.op=="read_image"||m.op=="read_chart")m.box else null
            if(fresh==null || !stillVisible(v,fresh)){
                Log.i("MilaAndroid","read=stale sameWindow=${fresh?.window==v.window} sameLayout=${fresh?.items?.map{it.box}==v.items.map{it.box}}")
                return fail("Ekran się zmienił. Nie potwierdzę wyniku.")
            }
            Log.i("MilaAndroid","read=stable")
            if(m.op=="done"){
                val node=fresh.items.singleOrNull{it.id==m.id}?:return fail()
                val selected=node==Navigation61.selected(fresh)
                if(selected && (photo!=null || grant.network) && planner!=null)return fail()
                val reading=if(selected && photo==null && !grant.network)Navigation61.describe(fresh) else Guard60.spoken(node)
                return complete(v,m,fresh,reading.ifBlank{return fail()},true)
            }
            val img=photo?:return fail()
            val box=m.box?:return fail()
            if(fresh.dialog || m.value.isBlank())return fail()
            if(m.op=="read_chart"){
                val chart=m.chart?:return fail("Nie widzę wyraźnych słupków o wspólnej podstawie.")
                return checkPixels(fresh,img,box,false){complete(v,m,fresh,chart,false)}
            }
            val (text,verified)=Visual61.read(fresh,m)?:return fail()
            if(verified){
                val proof=Ground60.reading(fresh,m.value,box)?:return fail()
                if(proof !in Pixel63.exposed(img) || proof==Navigation61.selected(fresh))return fail()
                return checkPixels(fresh,img,proof.box,false,entireFrame=true){complete(v,m,fresh,text,true)}
            }
            return checkPixels(fresh,img,box,false){complete(v,m,fresh,text,verified)}
        }
        if(!current(v,m)){
            if(m.op in listOf("vision","open","home"))return fail("Ekran się zmienił. Spróbuj ponownie.")
            return changed(v)
        }
        if(!runtime.allows(v,m)){
            if(runtime.replan(v,m))return awaitView()
            return fail("Nie widzę postępu. Zatrzymuję działanie.")
        }
        runtime.sent(v,m)
        when(m.op){
            "wait"->{stage("wait");awaitView(delay=750)}
            "open"->if(!launch(m.value))fail()
            "vision"->{
                if(v.dialog||photo!=null||!Mask62.allowed(v))return fail()
                stage("verify")
                val epoch=generation
                vision.capture(v,{epoch==generation&&exact(v)}){img->
                    if(epoch!=generation||!active()||ending){img?.jpeg?.fill(0);return@capture}
                    if(active()&&!ending){
                        if(img==null)fail("Nie mogę bezpiecznie pobrać obrazu tego okna.")
                        else {held=img;gate{decide(v,img)}}
                    }
                }
            }
            "drag_slider"->{
                val img=photo?:return fail()
                val prompt=Shape63.question(v,m)?:return fail("Nie widzę jednoznacznego uchwytu suwaka.")
                ask(v,m,prompt){visualGesture(v,img,m)}
            }
            "tap","swipe_left","swipe_right","swipe_up","swipe_down"->{
                val img=photo?:return fail()
                val box=m.box?:return fail()
                if(v.dialog)return fail()
                val hit=Ground60.match(v,box)
                if(hit==null){
                    val prompt=Visual61.question(v,m)?:return fail("Nie mogę bezpiecznie wskazać tej kontrolki.")
                    return ask(v,m,prompt){visualGesture(v,img,m)}
                }
                if(m.op!="tap" || hit !in Pixel63.exposed(img))return fail()
                if(Guard60.classify(hit,"click",grant,v)==Decision60.DENY)return fail()
                if(hit.text.isBlank()){
                    val prompt=Visual61.iconQuestion(v,m)?:return fail("Nie mogę potwierdzić znaczenia tego elementu.")
                    return ask(v,m,prompt){
                        checkPixels(v,img,hit.box,true,entireFrame=true){
                            visualEffect=img to m
                            execute(v,Move60("click",hit.id))
                        }
                    }
                }
                val target=hit.text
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
                if(m.op=="set_text" && !Fields63.fromGoal(m.value,correction.ifBlank{task.goal}))
                    return fail("Nie znalazłam takiego tekstu w Twoim poleceniu. Nie wpisuję go.")
                if(m.op=="progress" && !Slider62.permits(item,m.value))
                    return fail("Nie potwierdziłam zakresu lub zmiany wartości suwaka.")
                when(Guard60.classify(item,m.op,grant,v)){
                    Decision60.DENY->fail()
                    Decision60.AUTO->{
                        Log.i("MilaAndroid","automatic=${if(m.op=="click")"tab" else "scroll"}")
                        execute(v,m)
                    }
                    Decision60.ASK->{
                        val verb=when(m.op){
                            "progress"->"Zmienić wartość z ${item.slider?.current} na ${m.value} na suwaku"
                            "toggle"->"Przełączyć"
                            "long"->"Przytrzymać"
                            "set_text"->if(item.searchField)"Wpisać „${m.value}” w wyszukiwarce" else "Wpisać tekst ${m.value} w pustym polu"
                            else->"Nacisnąć"
                        }
                        if(!Guard60.distinct(v,item))return fail("Nie mogę rozpoznać elementu.")
                        ask(v,m,"$verb ${item.text}?"){execute(v,m)}
                    }
                }
            }
        }
    }
    private fun complete(v:View60,m:Move60,fresh:View60,text:String,verified:Boolean){
        if(!active()||ending||frozen()||!stillVisible(v,read()))return fail("Stan się zmienił. Nie potwierdzę wyniku.")
        val plan=planner?:return finish(text,fresh,verified)
        if(!plan.verify(app,v,fresh,m,m.op=="read_image" && verified))return fail("Nie potwierdziłam odczytu w tym kroku.")
        correction=""
        localCorrection=false
        val target=plan.current
        Log.i("MilaAndroid","milestone=${scope.completed} complete=${target==null}")
        if(target==null)return finish(plan.report(),fresh)
        if(!runtime.advance(v,m))return fail()
        nextMilestone(target.app)
    }
    private fun nextMilestone(target:String){
        readArea=null
        priorTerminal=false
        nextNeedsPhoto=false
        correction=""
        held?.jpeg?.fill(0)
        held=null
        if(target==app)awaitView(delay=120) else if(!launch(target))fail()
    }
    private fun visualGesture(v:View60,img:Photo60,m:Move60){
        if(!active()||ending||frozen()||!exact(v)||held!==img)return fail()
        val epoch=generation
        fun authorized()=epoch==generation && held===img && !frozen() && !ending && exact(v)
        vision.capture(v,::authorized){latest->
            if(epoch!=generation || held!==img || !active() || ending){latest?.jpeg?.fill(0);return@capture}
            if(latest==null)return@capture fail("Nie potwierdziłam aktualności obrazu.")
            val result=try {
                actuator.performVisual(img,latest,m){
                    authorized() && grant.allows(m.op) && !frozen()
                }
            }finally{latest.jpeg.fill(0)}
            Log.i("MilaAndroid","gesture=$result")
            if(result!=Dispatch60.ACCEPTED)return@capture fail("Nie potwierdziłam gestu. Nie powtarzam go.")
            runtime.accepted(v,m)
            issued=true
            visualEffect=img to m
            settling.opened(SystemClock.elapsedRealtime())
            awaitView(58,360)
        }
    }
    private fun changed(v:View60){
        if(++attempts>2 || read()?.window!=v.window)return fail("Ekran się zmienił. Przerwałam działanie.")
        // A stale proposal is consumed but never executed.
        if(!runtime.allows(v,Move60("wait")))return fail()
        runtime.sent(v,Move60("wait"))
        awaitView()
    }
    private fun checkPixels(v:View60,img:Photo60,box:Box60,node:Boolean,entireFrame:Boolean=false,perform:()->Unit){
        stage("verify")
        val epoch=generation
        fun authorized()=epoch==generation && held===img && active() && !ending
        fun currentArea()=authorized() && (if(node)exact(v) else stillVisible(v,read()))
        vision.capture(v,{currentArea()}){latest->
            if(!authorized()){latest?.jpeg?.fill(0);return@capture}
            if(latest==null)return@capture fail()
            thread(name="Mila-region",isDaemon=true){
                val until=runCatching{
                    when{
                        !Pixel63.clear(img,box) || !Pixel63.clear(latest,box) -> null
                        entireFrame -> Visual61.validThrough(img,latest)
                        node -> if(Ground60.sameTarget(img,latest,box))Long.MAX_VALUE else null
                        else -> if(Ground60.samePixels(img,latest,box))Long.MAX_VALUE else null
                    }
                }.getOrNull()
                latest.jpeg.fill(0)
                main.post{
                    if(authorized()){
                        if(until!=null && !frozen() && currentArea() && SystemClock.uptimeMillis() in latest.capturedAt..until){
                            Log.i("MilaAndroid","pixels=stable")
                            frameDeadline=until
                            try { perform() } finally { frameDeadline=Long.MAX_VALUE }
                        }else fail("Obraz się zmienił. Nie potwierdzę wyniku.")
                    }
                }
            }
        }
    }
    private fun execute(v:View60,m:Move60){
        if(!allowed(app))return stop()
        stage(if(m.op=="back")"back" else "verify")
        if(frozen()||!grant.allows(m.op)||!current(v,m)||frozen())return fail()
        when(actuator.perform(v,m)){
            Dispatch60.STALE->return fail("Widok się zmienił. Nie wykonałam gestu.")
            Dispatch60.UNSUPPORTED->return fail("Android nie udostępnia tej czynności.")
            Dispatch60.UNKNOWN->return fail("Nie potwierdziłam działania. Nie powtarzam go.")
            Dispatch60.ACCEPTED->Log.i("MilaAndroid","dispatch=accepted")
        }
        runtime.accepted(v,m)
        val automaticTab=m.op=="click" && v.items.singleOrNull{it.id==m.id}?.let{
            Guard60.classify(it,"click",grant,v)==Decision60.AUTO
        }==true
        if(!automaticTab && m.op !in setOf("up","down","left","right","back"))issued=true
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
        awaitingConsent=true
        val epoch=generation
        afterSpeech {
            if(epoch!=generation)return@afterSpeech
            if(!current(v,m))return@afterSpeech fail()
            if(frozen()||commands?.mute()==false)return@afterSpeech gate{ask(v,m,question,act)}
            panel.stage("verify")
            val prompt=if(commands==null)"Potwierdź po lewej na dolnym pasku albo dotknij Stop."
                else "Odpowiedz po dwóch wibracjach."
            announce("$question $prompt",unissued=true){ok->
                if(!ok||!active()||ending)stop()
                else if(!current(v,m))fail("Okno zmieniło się przed zgodą.")
                else {
                    val ticket=java.util.UUID.randomUUID().toString()
                    pending=ticket
                    accept={if(!frozen()&&current(v,m))act() else fail()}
                    repeatQuestion={ask(v,m,question,act)}
                    panel.confirmation{
                        if(pending==ticket&&!frozen()){
                            val go=accept
                            invalidateQuestion()
                            commands?.listen()
                            go?.invoke()
                        }
                    }
                    Log.i("MilaAndroid","question=ready")
                    commands?.listen(pending=ticket)
                }
            }
        }
    }
    private fun fail(msg:String="Nie potrafię potwierdzić wyniku. Spróbuj ponownie."){
        val partial=if(!protected && scope.completed>0&&active())planner?.report().orEmpty() else ""
        finish((msg+" "+partial).trim(),null)
    }
    private fun finish(msg:String,v:View60?,confirmed:Boolean=v!=null){
        if(!active()||ending)return
        ending=true
        held?.jpeg?.fill(0)
        held=null
        visualEffect=null
        commands?.close()
        invalidateQuestion()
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
        driver.form.clear()
        mutation=null
        invalidateQuestion()
        commands?.close()
        commandCall?.stop()
        planner?.stop()
        deferred=null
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
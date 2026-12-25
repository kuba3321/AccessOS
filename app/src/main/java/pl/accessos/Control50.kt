package pl.accessos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlin.concurrent.thread

/** One bounded handoff from the existing conversation to NavEngine. No task survives process death. */
internal class Control50(
    private val service:NavService,
    private val task:Task50,
    private val profile:MilaProfile,
    private val leaveConversation:()->Unit
) {
    private val main=Handler(Looper.getMainLooper())
    private val panel=ControlPanel50(service,::stop)
    private val voice=(service.application as AccessApp).liveVoice
    private val finalCue=ControlHandoff50()
    private var progressAudible=false
    private val progress=ControlProgress50 { text ->
        if(enabled() && moved && !ending)voice.say(text,1f,{progressAudible=true}){ok->
            progressAudible=false
            if(active) {
                if(ok)finalCue.completed() else stop()
            }
        }
    }
    private val audio=service.getSystemService(AudioManager::class.java)
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener({ if(it<0)stop() },main).build()
    private var active=false
    private var moved=false
    private var ending=false
    private var call:MilaClient?=null
    private var failure:String?=null
    private var listening=false
    private val interrupt=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){stop()}
    }
    private val engine=NavEngine(service,::decide,::launch,
        {delay,action->main.postDelayed({if(active)action()},delay)},::stage,::finish)

    fun enabled()=active && service.run50===this && panel.ready && service.dailyUnlocked() &&
        IntegrationHub50.optedIn(service)
    private fun allowed()=enabled() && task.valid(IntegrationHub50.offered(service),
        service.signed50(),panel.ready,NavService.current===service)

    fun begin(announced:Boolean=false){
        if(service.run50!=null){leaveConversation();return}
        service.run50=this
        active=true
        // Cover the whole transfer, including the cold-start window after the activity closes.
        listening=runCatching {
            val filter=IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY) }
            if(android.os.Build.VERSION.SDK_INT>=33) service.registerReceiver(interrupt,filter,Context.RECEIVER_NOT_EXPORTED)
            else return@runCatching false
            true
        }.getOrDefault(false)
        if(!listening || !panel.show())return stop()
        fun ready(n:Int){
            if(!active)return
            if(panel.ready){
                if(!allowed())return stop()
                progress.start(announced)
                engine.start()
            } else if(n==0)stop() else main.postDelayed({ready(n-1)},50)
        }
        main.postDelayed({ready(20)},120)
        main.postDelayed({stop()},110000)
    }

    private fun stage(message:String){
        val id=when(message){
            "Otwieram aplikację","Otwieram szczegóły"->"open"
            "Przewijam"->"scroll"
            "Sprawdzam wynik","Sprawdzam odpowiedź"->"verify"
            "Analizuję ekran"->"search"
            else->"check"
        }
        Log.i("MilaControl","stage=$id")
        panel.stage(id)
        progress.stage(id)
    }

    private fun releaseConversation(){
        if(moved)return
        moved=true
        leaveConversation()
        if(!active)return
        if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED)return stop()
        voice.onRouteLost=::stop
    }

    private fun launch(before:NavSnapshot):Boolean {
        if(!allowed() || moved || !service.launchFixture(before))return false
        releaseConversation()
        return active
    }

    private fun decide(frame:NavFrame,deliver:(NavStep?)->Unit){
        if(!allowed())return stop()
        if(!frame.opened && !moved)return deliver(NavStep("launch"))
        if(!moved || !task.observed(frame))return deliver(null)
        val offer=task.offeredFrame
        val client=MilaClient(profile)
        call=client
        // The task cannot advance again until this exact call has returned on the main looper.
        thread(name="Mila-control",isDaemon=true) {
            val result=runCatching { client.screen(task,offer) }
            main.post {
                if(!active || call!==client)return@post
                call=null
                if(!allowed())return@post stop()
                if(result.isFailure)failure=(result.exceptionOrNull() as? MilaHttpFailure)?.hint
                    ?: "Przerwałam sterowanie. Nie otrzymałam bezpiecznej odpowiedzi."
                val step=result.getOrNull()?.let { task.proposed(it) }
                Log.i("MilaControl","seq=${task.seq} proposed=${step?.op ?: "refused"}")
                deliver(step)
            }
        }
    }

    private fun finish(verified:Boolean,message:String){
        if(!active||ending)return
        ending=true
        Log.i("MilaControl","verified=$verified steps=${task.trail.size}")
        progress.close()
        call?.stop()
        call=null
        releaseConversation()
        if(!allowed())return stop()
        val proof=engine.evidence
        if(verified && (proof==null || proof!=service.snapshot()))return stop()
        panel.stage(if(verified)"verify" else "error")
        val parts=privateChunks(if(verified)message else failure?:message)
        fun play(i:Int){
            if(!enabled())return stop()
            if(i>=parts.size){
                Log.i("MilaControl","played=true verified=$verified")
                return stop()
            }
            voice.say(parts[i],1f,{}){ok-> if(active && ok)play(i+1) else stop()}
        }
        finalCue.offer(progressAudible) {
            if(!allowed() || (proof!=null && proof!=service.snapshot())) stop()
            else {
                voice.stop()
                play(0)
            }
        }
        fun watch(){
            if(!active)return
            if(!enabled() || (proof!=null && !service.stillCurrent(proof)))stop()
            else main.postDelayed({watch()},250)
        }
        watch()
    }

    fun stop(){
        if(!active)return
        active=false
        finalCue.cancel()
        if(listening)runCatching { service.unregisterReceiver(interrupt) }
        listening=false
        Log.i("MilaControl","stopped")
        engine.stop()
        main.removeCallbacksAndMessages(null)
        call?.stop()
        call=null
        progress.close()
        panel.close()
        if(service.run50===this) service.run50=null
        if(moved){
            voice.onRouteLost=null
            voice.stop()
            audio.abandonAudioFocusRequest(focus)
        } else leaveConversation()
    }
}

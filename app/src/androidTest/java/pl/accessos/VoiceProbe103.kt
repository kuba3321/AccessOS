package pl.accessos

import android.Manifest.permission.*
import android.accounts.AccountManager
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import java.io.File
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

/** One question and, only if actually asked, one reply. Operator checks the
 * isolated account-free AVD and stages only synthetic recordings via run-as.
 * No transcription, task identifier, bearer or raw transport data is logged. */
internal object VoiceProbe103 {
    private const val ORIGIN="https://oai-runtime103---mila-example.invalid"
    private const val RECEIVER="c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk"

    fun run(host:Instrumentation, report:Bundle) {
        val ctx=host.targetContext
        val pin=ctx.filesDir.resolve("one.pin")
        val first=ctx.filesDir.resolve("clip1.pcm")
        val second=ctx.filesDir.resolve("clip2.pcm")
        val fixture=ctx.filesDir.resolve("fixture103.json")
        val calendar=fixture.exists()
        fun granted(permission:String)=ctx.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED
        report.putString("stage","isolation")
        report.putBoolean("calendar",calendar)
        report.putBoolean("audioComplete",false)
        report.putBoolean("asked",false)
        check(Build.HARDWARE in setOf("ranchu","goldfish") && Build.VERSION.SDK_INT>=29 &&
            BuildConfig.BUILD_TYPE=="mobileQa" && ctx.packageName=="pl.accessos.qa" &&
            BuildConfig.MILA_ORIGIN==ORIGIN && !MilaEndpoint.provisionable)
        val wire=Requests()
        var paired:MilaProfile?=null
        var cleanup:(()->Unit)?=null
        var daily=false
        val prefs=MilaVault.permissions(ctx,"access48")
        val hadGrant=prefs.contains("daily")
        try {
            check(!MilaVault.configured(ctx) && !DailyAccess.connected() && !DailyAccess.allowsVoice(ctx))
            check(ctx.dailyUnlocked() && AccountManager.get(ctx).accounts.isEmpty())
            check(!granted(RECORD_AUDIO) && !granted(READ_CONTACTS) && !granted(WRITE_CALENDAR) &&
                granted(READ_CALENDAR)==calendar && granted(INTERNET))
            check(pin.length() in 8..12 && validSize(first))
            if(calendar) {
                report.putString("stage","fixture")
                check(fixture.length() in 1..256)
                val json=JSONObject(fixture.readText())
                check(json.length()==3)
                val date=json.getString("date")
                val interval=Agenda101Request.parse("conflict",date,date,json.getString("start"),json.getString("end"))
                cleanup=seed(host,interval)
                check(!granted(WRITE_CALENDAR))
                DailyAccess.setVoice(ctx,true)
                daily=true
            }
            val offer=IntegrationHub50.offered(ctx).toSet()
            check(offer==if(calendar)setOf("agenda","proposal") else emptySet())
            report.putString("stage","pair")
            val code=try { pin.readText().trim() } finally { check(pin.delete()) }
            paired=wire.client(null).exchange(code,false,Recipient70.parse(RECEIVER))
            check(paired.access96==Access96.DEV && paired.identityServer90 && paired.processor.openai101 &&
                paired.offers103 && !paired.integrations100)
            val profile=MilaProfile(ORIGIN,paired.bearer,externalVoice=false,scribe=true,processor=paired.processor,
                orchestration71=true,supports81=paired.supports81,identityServer90=true,identity90=paired.identity90,
                access96=Access96.DEV,offers103=true)
            report.putString("stage","activity")
            val activity=host.startActivitySync(Intent(ctx,MilaFrontActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("localOnly",true).putExtra("noMemory80",true))
                as MilaFrontActivity
            try {
                host.waitForIdleSync()
                check(!activity.isFinishing && !activity.isDestroyed && Handoff91.audio.permit()!=null)
                conversation(host,activity,profile,wire,report,first,second)
            } finally { host.runOnMainSync { activity.finish() } }
        } finally {
            report.putInt("agentCalls",wire.calls.get())
            report.putInt("blockedCalls",wire.blocked.get())
            try {
                paired?.let {
                    val status=disconnect(it)
                    report.putInt("revoked",status)
                    check(status==204)
                }
            } finally {
                try {
                    if(daily) {
                        DailyAccess.setVoice(ctx,false)
                        if(!hadGrant)check(prefs.edit().remove("daily").commit())
                    }
                } finally {
                    try {
                        cleanup?.invoke()
                        if(calendar && cleanup!=null)report.putBoolean("fixtureRemoved",true)
                    } finally {
                        val deleted=listOf(pin,first,second,fixture).map { !it.exists() || it.delete() }
                        check(deleted.all { it })
                    }
                }
            }
        }
        report.putString("stage","finished")
    }

    private fun conversation(host:Instrumentation,activity:MilaFrontActivity,profile:MilaProfile,
                             wire:Requests,report:Bundle,first:File,second:File) {
        fun field(name:String)=MilaConversation::class.java.getDeclaredField(name).apply { isAccessible=true }
        val sessionField=field("session")
        val work=field("work")
        val current=field("currentPrivate")
        val question=field("question71")
        val output=MilaCloudEar::class.java.getDeclaredField("output").apply { isAccessible=true }
        val feed=Feed()
        val events=LinkedBlockingQueue<String>()
        val clips=mutableListOf<ShortArray>()
        var chat:MilaConversation?=null
        var ear:MilaCloudEar?=null
        var asr=0
        var asked=0
        var completed=0
        var privateAudio=false
        val heard=mutableListOf<String>()
        val started=SystemClock.elapsedRealtime()
        fun checkTurn(turn:MilaConversation) {
            val metrics=turn.metrics
            check(metrics.completed==completed+1 && metrics.completed==asr && asr==wire.calls.get())
            check(metrics.failures==0 && metrics.interrupted==0 && metrics.lastStartMs>=0 &&
                metrics.lastDecisionMs>=0 && heard.isNotEmpty())
            completed=metrics.completed
            report.putLong("decisionMs"+completed,metrics.lastDecisionMs)
            report.putLong("audioStartMs"+completed,metrics.lastStartMs)
            report.putInt("completed",completed)
            report.putBoolean("privateAudio",privateAudio)
            val more=question.get(turn)!=null
            if(more) {
                asked++
                report.putBoolean("asked",true)
                report.putInt("questions",asked)
            }
            report.putString(if(more)"ask"+completed else "answer",heard.joinToString(" "))
            heard.clear()
            events.offer(if(more)"ask" else "done")
        }
        fun state(value:String) {
            val turn=checkNotNull(chat)
            val session=sessionField.get(turn) as MilaSession
            when(value) {
                "Analizuję" -> {
                    check(++asr<=wire.allowed.get())
                    report.putInt("asrFinals",asr)
                    report.putString("stage","decision")
                }
                "Wykonuję","Obliczam na telefonie","Odpowiadam","Odczytuję lokalnie" -> {
                    val frame=session.command(work.getLong(turn))
                    val action=when(frame?.type) {
                        "plan","bundle" -> frame.type+" "+frame.value
                        "flow" -> "flow "+FlowWire71.plan(frame.value).nodes.joinToString(","){ it.op }
                        "agenda_range" -> {
                            val request=Agenda101Request.decode(JSONObject(frame.value))
                            listOfNotNull("agenda_range",request.mode,request.startDate,request.endDate,
                                request.startTime,request.endTime).joinToString(" ")
                        }
                        "daily" -> {
                            check(frame.value.startsWith("agenda|"))
                            frame.value
                        }
                        null -> "say"
                        else -> frame.type
                    }
                    report.putString("decision"+asr,action)
                    if(value=="Odczytuję lokalnie" || value=="Odpowiadam") {
                        privateAudio=value=="Odczytuję lokalnie"
                        val spoken=if(privateAudio) {
                            check(Handoff91.blocked && feed.active.get()==0)
                            current.get(turn)
                        } else output.get(ear)
                        check(spoken is String && spoken.isNotBlank())
                        report.putString("stage","audio")
                        // Only the isolated, synthetic run's safe speech is eligible.
                        // No user turn, raw model payload, account, address or credential.
                        heard+=if(frame?.type in setOf("plan","bundle","flow","agenda_range","daily","ask","refuse",null)
                            && !Guard60.privateText(spoken) && !unsafe.containsMatchIn(spoken))spoken else "[pominięto]"
                    }
                }
                "Słucham" -> if(turn.metrics.completed>completed)checkTurn(turn)
                "Powtórz pytanie","Wstrzymano","Rozmowa przerwana" -> events.offer("failed")
            }
        }
        try {
            report.putString("stage","scribe")
            feed.next.set(pcm(first).also { clips+=it })
            host.runOnMainSync {
                runCatching {
                    (activity.application as AccessApp).liveVoice.stop()
                    val mic=MilaCloudEar(activity,profile,feed::open)
                    ear=mic
                    chat=MilaConversation(activity,profile,{ name ->
                        runCatching { state(name) }.onFailure { events.offer("failed") }
                    },{ events.offer("exit") },mic,client=wire::client,armAfterPrivate={
                        runCatching {
                            val turn=checkNotNull(chat)
                            check(privateAudio && Handoff91.blocked && feed.active.get()==0)
                            check((sessionField.get(turn) as MilaSession).history.isEmpty())
                            checkTurn(turn)
                        }.onFailure { events.offer("failed") }
                        // Never invoke the fresh-listen action after a private read.
                    })
                    chat!!.start()
                }.onFailure { events.offer("failed") }
            }
            var result=events.poll(100,TimeUnit.SECONDS)
            if(result=="ask" && second.exists()) {
                check(asked==1 && completed==1 && wire.calls.get()==1)
                report.putString("stage","clarification")
                val reply=pcm(second).also { clips+=it }
                wire.allowed.set(2)
                check(feed.next.compareAndSet(null,reply))
                result=events.poll(100,TimeUnit.SECONDS)
            }
            check(result=="done" || result=="ask")
            report.putBoolean("audioComplete",true)
            report.putBoolean("answeredClarification",asked>0 && asr==2)
            report.putString("outcome",if(result=="ask")"awaiting_reply" else "played")
            report.putLong("totalMs",SystemClock.elapsedRealtime()-started)
        } finally {
            host.runOnMainSync { chat?.close(); ear?.stop() }
            feed.next.set(null)
            clips.forEach { it.fill(0) }
        }
    }

    private val unsafe=Regex("""(?iu)https?:|@|www\.|\d{5,}|[\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]|\b(?:pin|token|bearer|otp|iban)\b|[A-Za-z0-9_-]{32,}""")

    private class Requests {
        val calls=AtomicInteger()
        val blocked=AtomicInteger()
        val allowed=AtomicInteger(1)
        private val pairs=AtomicInteger()
        fun client(profile:MilaProfile?)=MilaClient(profile) { path ->
            when(path) {
                "/v1/pair" -> check(profile==null && pairs.incrementAndGet()==1)
                "/v2/agent" -> {
                    check(profile?.access96==Access96.DEV && !profile.externalVoice)
                    val prior=calls.get()
                    if(prior>=allowed.get() || !calls.compareAndSet(prior,prior+1)) {
                        blocked.incrementAndGet()
                        error("No extra probe requests")
                    }
                }
                else -> error("Unapproved route")
            }
            URL(ORIGIN+path).openConnection() as HttpsURLConnection
        }
    }

    private fun disconnect(profile:MilaProfile):Int {
        val h=URL(ORIGIN+"/v1/disconnect").openConnection() as HttpsURLConnection
        return try {
            h.requestMethod="POST"
            h.instanceFollowRedirects=false
            h.connectTimeout=5000
            h.readTimeout=5000
            h.setRequestProperty("Authorization","Bearer "+profile.bearer)
            h.setRequestProperty("X-Mila-Recipient",profile.processor.wire)
            h.setFixedLengthStreamingMode(0)
            h.doOutput=true
            h.outputStream.close()
            h.responseCode
        } finally { h.disconnect() }
    }

    private fun validSize(file:File)=file.length() in 16_000..480_000 && file.length()%2==0L

    private fun pcm(file:File):ShortArray {
        require(validSize(file))
        val b=try { file.readBytes() } finally { check(file.delete()) }
        return try {
            require(b.size in 16_000..480_000 && b.size%2==0)
            ShortArray(8000+b.size/2).also {
                ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it,8000,b.size/2)
            }
        } finally { b.fill(0) }
    }

    // The production ear re-arms while planning. Give that recorder silence
    // until the main thread has played the question and armed Pending71.
    private class Feed {
        val next=AtomicReference<ShortArray?>()
        val active=AtomicInteger()
        fun open():MilaInput=object:MilaInput {
            override val isolated=true
            private var source:MilaSample?=null
            private val silence=MilaSample(ShortArray(0))
            init { active.incrementAndGet() }
            override fun start()=silence.start()
            override fun halt()=Unit
            override fun close() { active.decrementAndGet() }
            override fun read(samples:ShortArray,offset:Int):Int {
                if(source==null)next.getAndSet(null)?.let { source=MilaSample(it).also { clip->clip.start() } }
                return (source ?: silence).read(samples,offset)
            }
        }
    }

    private fun seed(host:Instrumentation,slot:Agenda101Request):()->Unit {
        val r=host.targetContext.contentResolver
        val zone=ZoneId.systemDefault()
        val key="pl.accessos.qa.voice-"+UUID.randomUUID()
        fun emptyEvents()=checkNotNull(r.query(Events.CONTENT_URI,arrayOf(Events._ID),null,null,null))
            .use { !it.moveToFirst() }
        check(checkNotNull(r.query(Calendars.CONTENT_URI,arrayOf(Calendars._ID),null,null,null))
            .use { !it.moveToFirst() } && emptyEvents())
        val table=Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME,key)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL).build()
        fun <T> write(block:()->T):T {
            val ui=host.uiAutomation
            ui.adoptShellPermissionIdentity(WRITE_CALENDAR)
            return try { block() } finally { ui.dropShellPermissionIdentity() }
        }
        fun millis(time:java.time.LocalTime):Long {
            val local=slot.startDate.atTime(time)
            require(zone.rules.getValidOffsets(local).size==1)
            return local.atZone(zone).toInstant().toEpochMilli()
        }
        val start=millis(checkNotNull(slot.startTime))
        val end=millis(checkNotNull(slot.endTime))
        val id=write { ContentUris.parseId(checkNotNull(r.insert(table,ContentValues().apply {
            put(Calendars.ACCOUNT_NAME,key)
            put(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.OWNER_ACCOUNT,key)
            put(Calendars.NAME,key)
            put(Calendars.CALENDAR_DISPLAY_NAME,"Próba głosu")
            put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER)
            put(Calendars.CALENDAR_COLOR,0xff225588.toInt())
            put(Calendars.VISIBLE,1)
            put(Calendars.SYNC_EVENTS,1)
        }))) }
        fun removeEmptyCalendar() {
            check(emptyEvents())
            write { check(r.delete(ContentUris.withAppendedId(table,id),null,null)==1) }
        }
        val event=try {
            write { checkNotNull(r.insert(Events.CONTENT_URI,ContentValues().apply {
                put(Events.CALENDAR_ID,id)
                put(Events.TITLE,"Próba głosu")
                put(Events.DTSTART,start)
                put(Events.DTEND,end)
                put(Events.AVAILABILITY,Events.AVAILABILITY_BUSY)
                put(Events.EVENT_TIMEZONE,zone.id)
            })) }
        } catch(e:Exception) {
            removeEmptyCalendar()
            throw e
        }
        return {
            val ownEvent=event.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
                .appendQueryParameter(Calendars.ACCOUNT_NAME,key)
                .appendQueryParameter(Calendars.ACCOUNT_TYPE,CalendarContract.ACCOUNT_TYPE_LOCAL).build()
            write { check(r.delete(ownEvent,null,null)==1) }
            removeEmptyCalendar()
        }
    }
}

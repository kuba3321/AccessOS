package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

// Private instrumentation only. Two synthetic clips in an account-free,
// read-only AVD. No AudioRecord permissions, stored pairing or API keys.
internal object Voice101CloudTest {
    private const val origin="https://oai-runtime103---mila-example.invalid"
    private class Input : MilaInput {
        override val isolated = true
        @Volatile var source: ShortArray? = null
        var position = 0
        override fun start() = Unit
        override fun halt() = Unit
        override fun close() = Unit
        override fun read(samples: ShortArray, offset: Int): Int {
            Thread.sleep(40)
            check(offset == 0)
            samples.fill(0)
            val pcm=source
            if (pcm!=null && position<pcm.size) {
                val n=minOf(samples.size,pcm.size-position)
                pcm.copyInto(samples,0,position,position+n)
                position+=n
            }
            return samples.size
        }
    }

    fun run(test:Instrumentation,report:Bundle, toolTrial:Boolean=false) {
        val ctx=test.targetContext
        check(Build.HARDWARE in setOf("ranchu","goldfish") && ctx.packageName=="pl.accessos.qa")
        check(!MilaVault.configured(ctx) && !MilaEndpoint.provisionable && BuildConfig.MILA_ORIGIN==origin)
        check(ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_DENIED)
        val clips=(if(toolTrial)listOf(1,2,4) else listOf(1,2)).map {
            val b=ctx.filesDir.resolve("clip$it.pcm").readBytes()
            require(b.size in 16000..480000 && b.size%2==0)
            ShortArray(b.size/2).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        }
        val pin=ctx.filesDir.resolve("one.pin").let { try { it.readText().trim() } finally { check(it.delete()) } }
        fun api(p:MilaProfile?)=MilaClient(p){ path->URL(origin+path).openConnection() as HttpsURLConnection }
        val pair=api(null).exchange(pin,true,Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk"))
        try {
            check(pair.access96==(if(toolTrial)Access96.DEV else Access96.READER) && pair.identityServer90)
            val profile=MilaProfile(origin,pair.bearer,true,true,pair.processor,orchestration71=true,
                supports81=pair.supports81,paths82=pair.paths82,identityServer90=true,context93=pair.context93,
                access96=pair.access96,integrations100=pair.integrations100)
            val activity=test.startActivitySync(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val events=LinkedBlockingQueue<String>()
            val inputs=LinkedBlockingQueue<Input>()
            val stream=java.util.concurrent.atomic.AtomicInteger()
            var chat:MilaConversation?=null
            try {
                val ids=api(profile).voices()
                check("elara" in ids)
                test.runOnMainSync {
                    MilaVoices.updateServer(ctx,ids)
                    check(MilaVoices.choose(ctx,"elara"))
                    val mic=MilaCloudEar(activity,profile) { Input().also { inputs.put(it) } }
                    chat=MilaConversation(activity,profile,{events.add(it)},{events.add("exit")},mic,::api,
                        level={ if (it>0f) stream.incrementAndGet() })
                    chat!!.start()
                }
                fun awaitReady(n:Int) {
                    val until=SystemClock.elapsedRealtime()+48000
                    while(true) {
                        val status=events.poll((until-SystemClock.elapsedRealtime()).coerceAtLeast(1),TimeUnit.MILLISECONDS)
                            ?: error("timeout $n")
                        if(status=="exit") error("early exit $n")
                        if(status=="Słucham" && chat!!.metrics.completed==n)return
                    }
                }
                awaitReady(0)
                clips.forEachIndexed { index,clip ->
                    val before=stream.get()
                    val feed=checkNotNull(inputs.poll(1,TimeUnit.SECONDS))
                    val start=SystemClock.elapsedRealtime()
                    feed.source=clip
                    awaitReady(index+1)
                    val c=checkNotNull(chat)
                    report.putInt("fallbacks$index",c.metrics.speechFallbacks)
                    report.putInt("local$index",c.metrics.localPlayed)
                    check(c.metrics.failures==0 && c.metrics.speechFallbacks<=1)
                    if(c.metrics.speechFallbacks==0)check(stream.get()>before)
                    else check(c.metrics.localPlayed>=1 && (index==0 || c.metrics.localPlayed==index+1))
                    val session=MilaConversation::class.java.getDeclaredField("session").apply { isAccessible=true }.get(c) as MilaSession
                    if(toolTrial) {
                        check(c.metrics.speechFallbacks==0)
                        if(index==2) {
                            report.putBoolean("newVoice",MilaVoices.selected(ctx)=="lira")
                            report.putInt("toolAudioLevels",stream.get()-before)
                            check(MilaVoices.selected(ctx)=="lira" && session.history.size==2)
                            return@forEachIndexed
                        }
                    }
                    val exchange=session.history.last()
                    report.putInt("levels$index",stream.get()-before)
                    report.putLong("decision$index",c.metrics.lastDecisionMs)
                    report.putLong("playback$index",c.metrics.lastStartMs)
                    report.putLong("total$index",SystemClock.elapsedRealtime()-start)
                    // No raw transcript or output in the instrumentation report.
                    report.putBoolean("response$index",exchange.user.isNotBlank() && exchange.answer.isNotBlank())
                    check(session.history.size==index+1)
                    check(exchange.answer.contains(if(index==0)"Warszaw" else "Wisł",ignoreCase=true))
                }
            }finally{
                test.runOnMainSync { chat?.close(); activity.finish() }
            }
        } finally {
            val disconnect=URL(origin+"/v1/disconnect").openConnection() as HttpsURLConnection
            try {
                disconnect.requestMethod="POST"
                disconnect.instanceFollowRedirects=false
                disconnect.setRequestProperty("Authorization","Bearer "+pair.bearer)
                disconnect.connectTimeout=5000
                disconnect.readTimeout=5000
                report.putInt("revoked",disconnect.responseCode)
                check(disconnect.responseCode==204)
            }finally{ disconnect.disconnect() }
        }
    }
}

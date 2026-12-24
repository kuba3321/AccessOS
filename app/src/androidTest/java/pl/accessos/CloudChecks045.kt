package pl.accessos

import android.app.Instrumentation
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.LinearLayout
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONObject

/** Synthetic text only. Compiled into the instrumentation APK, never the pilot.
 * The loopback server rejects anything outside the six frozen questions and its own history. */
internal object CloudChecks045 {
    fun run(test: Instrumentation, report: Bundle) {
        val ctx = test.targetContext
        check(Build.HARDWARE in setOf("ranchu","goldfish") && ctx.packageName == "pl.accessos.qa")
        check(!MilaVault.configured(ctx) && !MilaEndpoint.provisionable)
        val file = java.io.File(ctx.filesDir,"test045.json")
        val bytes = try { file.readText() } finally { check(file.delete()) }
        val data = runCatching { JSONObject(bytes) }.getOrNull() ?: error("Invalid QA fixture")
        val profile = MilaProfile("https://mila-test.run.app",data.getString("token"),false)
        val texts = data.getJSONArray("texts")
        check(texts.length()==6)
        val host = test.startActivitySync(Intent(ctx,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        val states = LinkedBlockingQueue<String>()
        val output = mutableListOf<String>()
        var send: ((String)->Unit)? = null
        val ear = object : MilaEar {
            override fun start(onReady:()->Unit,onPartial:(String)->Unit,onSpeech:()->Unit,
                onFinal:(String)->Unit,onError:()->Unit) {
                send = { onSpeech(); onFinal(it) }
                onReady()
            }
            override fun speaking(text:String?) { if (text != null) output.add(text) }
            override fun stop() { send = null }
        }
        lateinit var chat: MilaConversation
        lateinit var question: android.widget.TextView
        fun ready() {
            val until = SystemClock.elapsedRealtime()+45000
            while (true) {
                val state = states.poll((until-SystemClock.elapsedRealtime()).coerceAtLeast(0),TimeUnit.MILLISECONDS)
                check(state != null && state != "closed" && state != "Rozmowa przerwana") { "Cloud conversation ended early" }
                if (state=="Słucham") return
            }
        }
        try {
            test.runOnMainSync {
                LiveSetup.interruptHome?.invoke()
                val stop = VoiceAction(host,true)
                val screen = MilaFrontFace(host,true,stop,VoiceAction(host,false),android.view.View(host))
                question = host.type("",18,Ice.frost,true).apply {
                    setPadding(host.ice(20),host.ice(8),host.ice(20),host.ice(36))
                }
                val layout = LinearLayout(host).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Ice.night)
                    addView(screen,LinearLayout.LayoutParams(-1,0,1f))
                    addView(question,LinearLayout.LayoutParams(-1,host.ice(152)))
                }
                host.setContentView(layout)
                fun close() { chat.close(); states.add("closed") }
                stop.setOnClickListener { close() }
                chat = MilaConversation(host,profile,{ screen.update(it,false); states.add(it) },::close,ear) {
                    MilaClient(it) { path ->
                        check(path=="/v2/turn")
                        URL("http://127.0.0.1:18795$path").openConnection() as HttpURLConnection
                    }
                }
                chat.start()
            }
            ready()
            for (i in 0 until texts.length()) {
                val text = texts.getString(i)
                test.runOnMainSync {
                    output.clear()
                    question.text = "Pytanie testowe " + (i+1) + " z 6\n" + text
                }
                Thread.sleep(1400)
                val mark = SystemClock.elapsedRealtime()
                test.runOnMainSync { send?.invoke(text) }
                ready()
                check(chat.metrics.completed == i+1 && chat.metrics.lastStartMs >= 0)
                // No recordings or text in production logs. Only synthetic output returned to this QA harness.
                report.putString("turn"+(i+1), listOf(chat.metrics.lastDecisionMs, chat.metrics.lastStartMs,
                    SystemClock.elapsedRealtime()-mark, output.joinToString(" ")).joinToString("|"))
            }
            Thread.sleep(850)
            test.runOnMainSync { send?.invoke("Mila stop") }
            check(send == null && chat.metrics.failures == 0)
            report.putString("conversation045","PASS")
        } finally {
            test.runOnMainSync { chat.close(); host.finish() }
        }
    }
}

package pl.accessos

import android.app.Instrumentation
import android.os.Build
import android.os.Bundle
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Explicit opt-in suite on a disposable account-free emulator. No hardware microphone. */
internal object MilaMobileChecks {
    fun returnFromControl(test: Instrumentation, report: Bundle) {
        val ctx = test.targetContext
        check(Build.HARDWARE in setOf("ranchu","goldfish") && ctx.packageName=="pl.accessos.qa" &&
            !MilaVault.configured(ctx) && ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED)
        val intent = returnFromControl60(ctx)
        check(intent.component?.className == MainActivity::class.java.name && intent.action != android.content.Intent.ACTION_MAIN &&
            intent.data == null && intent.extras == null)
        val activity = test.startActivitySync(intent)
        try {
            checkHome(test, activity, finish = false)
            test.runOnMainSync {
                val matches = arrayListOf<android.view.View>()
                val root = activity.window.decorView
                root.findViewsWithText(matches,"Ustawienia AccessOS",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                check(matches.single { it.isShown }.performClick())
                matches.clear()
                root.findViewsWithText(matches,"Mów",android.view.View.FIND_VIEWS_WITH_TEXT)
                check(matches.none { it is VoiceAction && it.isShown })
                activity.startActivity(returnFromControl60(ctx))
            }
            test.waitForIdleSync()
            checkHome(test, activity, finish = false, timeout = 3_000)
            check(LiveSetup.closeLive == null)
        } finally { test.runOnMainSync { activity.finish() } }
        report.putString("returnHome","PASS")
    }

    private fun checkHome(test: Instrumentation, home: android.app.Activity, finish: Boolean = true, timeout: Long = 15_000) {
        var entrance = false
        val deadline = android.os.SystemClock.elapsedRealtime() + timeout
        while (!entrance && android.os.SystemClock.elapsedRealtime() < deadline) {
            test.runOnMainSync {
                val matches = arrayListOf<android.view.View>()
                home.window.decorView.findViewsWithText(matches,"Mów",android.view.View.FIND_VIEWS_WITH_TEXT)
                entrance = matches.any { it is VoiceAction && it.isShown && it.isClickable &&
                    it.contentDescription?.startsWith("Mów.") == true }
            }
            if (!entrance) Thread.sleep(100)
        }
        if (finish) test.runOnMainSync { home.finish() }
        check(entrance) { "No primary Live entrance" }
    }

    fun run(test: Instrumentation, report: Bundle) {
        check(Build.HARDWARE in setOf("ranchu","goldfish"))
        val ctx = test.targetContext
        val home = test.startActivitySync(android.content.Intent(ctx,MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK))
        checkHome(test, home)
        report.putString("home","PASS")
        PanelChecks.run(test)
        report.putString("live_panel","PASS")
        check(!MilaVault.configured(ctx))
        val profile = MilaProfile("https://mila-test.run.app","A".repeat(43),false)
        check(!MilaEndpoint.provisionable)
        check(runCatching { MilaClient(profile) }.isFailure)
        report.putString("no_qa_network","PASS")
        val full = listOf("local") + MilaVoices.voiceIds
        val synthetic = MilaProfile(profile.origin, profile.bearer, true)
        fun catalog(ids: List<String>): List<String> = MilaClient(synthetic) { path ->
            check(path == "/v1/voices")
            object : HttpURLConnection(URL(profile.origin)) {
                override fun connect() {}
                override fun usingProxy() = false
                override fun disconnect() {}
                override fun getResponseCode() = 200
                override fun getContentType() = "application/json"
                override fun getHeaderField(key:String?) : String? = null
                override fun getInputStream() = org.json.JSONObject()
                    .put("voices",org.json.JSONArray(ids)).toString().byteInputStream()
            }
        }.voices()
        check(full.size == 21 && catalog(full) == full)
        check(catalog(listOf("local","elara","lira","hekate")).size == 4)
        for (invalid in listOf(listOf("elara"), listOf("local","local"), listOf("local","bogus"))) {
            check(runCatching { catalog(invalid) }.exceptionOrNull() is IllegalArgumentException)
        }
        report.putString("voice_catalog","PASS")
        for (code in listOf(200,302,401,403,429)) {
            var requests = 0
            val checkClient = MilaClient(profile) {
                requests++
                object : HttpURLConnection(URL(profile.origin)) {
                    override fun connect() {}
                    override fun usingProxy() = false
                    override fun disconnect() {}
                    override fun getResponseCode():Int {
                        check(!instanceFollowRedirects)
                        return code
                    }
                    override fun getContentType() = "application/json"
                    override fun getHeaderField(key:String?) = when(key) {
                        "X-Mila-Mode" -> "check"
                        "Location" -> "https://obcy.run.app"
                        else -> null
                    }
                    override fun getInputStream() = """{"voices":["local"]}""".byteInputStream()
                }
            }
            if (code==200) check(checkClient.voices()==listOf("local") && checkClient.checkOnly)
            else check(runCatching { checkClient.voices() }.exceptionOrNull() is MilaHttpFailure)
            check(requests==1)
        }
        report.putString("check_only_and_redirect","PASS")
        try {
            MilaVault.save(ctx,profile)
            val actual = checkNotNull(MilaVault.read(ctx))
            check(actual.origin==profile.origin && actual.bearer==profile.bearer && !actual.externalVoice)
            check(!ctx.getSharedPreferences("mila42",0).all.values.any { it.toString().contains(profile.bearer) })
            report.putString("keystore","PASS")
            var localButton = false
            test.runOnMainSync {
                val matches = arrayListOf<android.view.View>()
                HomeView(home).findViewsWithText(matches,"Rozmawiaj bez internetu",android.view.View.FIND_VIEWS_WITH_TEXT)
                localButton = matches.size==1
            }
            check(localButton) { "No offline entry with cloud configured" }
            report.putString("offline_option","PASS")
        } finally { MilaVault.clear(ctx) }
        check(!MilaVault.configured(ctx))
        check(MilaWire.frame("""{"type":"read","field":"android"}""").value=="android")
        for (invalid in listOf("""{"type":"done","type":"end"}""","""{"type":"say","text":1}""",
            """{"type":"read","field":"model","extra":"cloud"}""","""{"type":"done"}[]""")) {
            check(runCatching { MilaWire.frame(invalid) }.isFailure)
        }
        report.putString("protocol","PASS")
        val sink = java.io.ByteArrayOutputStream()
        lateinit var rescue: MilaClient
        rescue = MilaClient(profile) {
            object: HttpURLConnection(URL("https://mila-test.run.app")) {
                override fun connect() {}
                override fun usingProxy() = false
                override fun disconnect() {}
                override fun getOutputStream(): java.io.OutputStream {
                    rescue.stop()
                    return sink
                }
            }
        }
        check(runCatching { rescue.turn("Anuluj", emptyList(),listOf("local")) {} }.isFailure)
        check(sink.size()==0) { "STOP sent " + sink.size() + " bytes" }
        report.putString("stop_during_connect","PASS")
        val transports = java.util.concurrent.atomic.AtomicInteger()
        fun client() = MilaClient(profile) { path ->
            transports.incrementAndGet()
            URL("http://127.0.0.1:18792$path").openConnection() as HttpURLConnection
        }
        check(client().voices()==listOf("local"))
        val session=MilaSession()
        fun ask(text:String, field:String) {
            val id=session.begin(text)
            client().turn(text,session.history,listOf("local")) { event ->
                session.event(id,event,listOf("local"))
            }
            check(session.command(id)?.value==field && session.played(id))
        }
        ask("Ile mam baterii?","battery")
        ask("A czy się ładuje?","charging")
        session.close()
        report.putString("http","PASS")
        val audio = java.io.File(ctx.filesDir,"test042.pcm").readBytes()
        check(audio.size in 16000..200000 && audio.size%2 == 0)
        val pcm = ShortArray(audio.size/2)
        java.nio.ByteBuffer.wrap(audio).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
        val streamPcm = waitPcm(FloatArray(pcm.size) { pcm[it] / 32768f }, 16000)
        val audioDone = CountDownLatch(1)
        var began = false
        var ended = false
        val player = MilaVoiceStream(ctx, { began = true }, { ended = it; audioDone.countDown() })
        try {
            for (at in streamPcm.indices step 1849)
                player.write(streamPcm.copyOfRange(at,minOf(at+1849,streamPcm.size)))
            player.finish()
            check(audioDone.await(12,TimeUnit.SECONDS) && began && ended)
            report.putString("stream_pcm","PASS")
        } finally { player.stop() }
        val listener = MilaListen(ctx)
        val final = CountDownLatch(1)
        var heard = ""
        var partials = 0
        var interruptions = 0
        test.runOnMainSync {
            listener.startPcm(pcm,{}, { partials++ },{ interruptions++ },
                { heard=it; final.countDown() },{ final.countDown() })
        }
        try {
            check(final.await(18,TimeUnit.SECONDS))
            check(PhoneScope.permits(heard,"battery") && partials>0 && interruptions==1)
            report.putString("pcm","PASS partials=$partials")
        } finally { test.runOnMainSync { listener.stop() } }
        val chain = CountDownLatch(1)
        var sampleStarts = 0
        val wifi = java.io.File(ctx.filesDir,"wifi044.pcm").readBytes()
        check(wifi.size == 51840)
        // Listening restarts during the battery reply. Leave time to hear it.
        val wifiPcm = ShortArray(16000 * 4 + wifi.size/2)
        java.nio.ByteBuffer.wrap(wifi).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(wifiPcm,16000 * 4,wifi.size/2)
        var wifiAnswers = 0
        var clips = 0
        val loop = object : MilaEar {
            override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
                onFinal: (String) -> Unit, onError: () -> Unit) {
                val input = when (++sampleStarts) { 1 -> pcm; 2 -> wifiPcm; else -> ShortArray(16000) }
                listener.startPcm(input,onReady,onPartial,onSpeech,onFinal,onError)
            }
            override fun speaking(text: String?) {
                listener.speaking(text)
                if (text?.startsWith("Bateria ma ") == true) clips++
                if (text=="Wi-Fi jest wyłączone.") wifiAnswers++
            }
            override fun stop() = listener.stop()
        }
        lateinit var real: MilaConversation
        test.runOnMainSync {
            real = MilaConversation(ctx,profile,{ if (sampleStarts==3 && it=="Słucham") chain.countDown() },
                { real.close(); chain.countDown() },loop,{ client() })
            real.start()
        }
        try {
            check(chain.await(24,TimeUnit.SECONDS))
            check(real.metrics.completed==2 && clips==1 && sampleStarts==3 && wifiAnswers==1) {
                "complete=${real.metrics.completed} interruptions=${real.metrics.interrupted} battery=$clips starts=$sampleStarts wifi=$wifiAnswers"
            }
            report.putString("wifi_pcm","PASS")
            report.putString("pcm_to_speech","PASS")
        } finally { test.runOnMainSync { real.close() } }
        // The trigger is text. The interruption travels through real Vosk, not a final-result callback.
        val bargeDone = CountDownLatch(1)
        var bargeStarts = 0
        val spoken = mutableListOf<String>()
        val barge = object : MilaEar {
            override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
                onFinal: (String) -> Unit, onError: () -> Unit) {
                when (++bargeStarts) {
                    1 -> { onReady(); onSpeech(); onFinal("Powiedz coś.") }
                    2 -> listener.startPcm(ShortArray(6000)+pcm,onReady,onPartial,onSpeech,onFinal,onError)
                    else -> listener.startPcm(ShortArray(16000),onReady,onPartial,onSpeech,onFinal,onError)
                }
            }
            override fun speaking(text: String?) {
                listener.speaking(text)
                if (text != null) spoken += text
            }
            override fun stop() = listener.stop()
        }
        lateinit var interruptible: MilaConversation
        test.runOnMainSync {
            interruptible = MilaConversation(ctx,profile,{ if (bargeStarts==3 && it=="Słucham") bargeDone.countDown() },
                { interruptible.close(); bargeDone.countDown() },barge,{ client() })
            interruptible.start()
        }
        try {
            check(bargeDone.await(21,TimeUnit.SECONDS))
            check(interruptible.metrics.interrupted==1 && interruptible.metrics.completed==1 && bargeStarts==3)
            check(spoken.first()=="To lokalna próba rozmowy." && spoken.last().startsWith("Bateria ma "))
            report.putString("pcm_interruption","PASS")
        } finally { test.runOnMainSync { interruptible.close() } }
        val events = java.util.concurrent.LinkedBlockingQueue<String>()
        val output = mutableListOf<String>()
        val ear = object : MilaEar {
            var next: ((String)->Unit)? = null
            var starts = 0
            var delayed: (() -> Unit)? = null
            override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
                onFinal: (String) -> Unit, onError: () -> Unit) {
                this.starts++
                next = { onSpeech(); onFinal(it) }
                if (this.starts == 2) delayed = onReady else onReady()
            }
            override fun speaking(text: String?) { if (text != null) output += text }
            override fun stop() { next = null }
        }
        lateinit var dialog: MilaConversation
        fun awaitState(expected: String) {
            val end = System.nanoTime()+TimeUnit.SECONDS.toNanos(25)
            val seen = mutableListOf<String?>()
            while (true) {
                val got = events.poll((end-System.nanoTime()).coerceAtLeast(0),TimeUnit.NANOSECONDS)
                seen.add(got)
                check(got!=null && (got!="koniec" || got==expected)) { "Expected $expected, got $seen, errors=${dialog.metrics.failures}" }
                if (got==expected) break
            }
        }
        fun prompt(question: String) = test.runOnMainSync { checkNotNull(ear.next).invoke(question) }
        // The user may speak immediately upon hearing the cue. Never prompt for a missing voice.
        val pref = ctx.getSharedPreferences("mila_voice",0)
        check(MilaVoices.selected(ctx)=="local")
        val announced = java.util.concurrent.atomic.AtomicBoolean()
        try {
            pref.edit().putString("selected","ada").commit()
            test.runOnMainSync {
                val remote = MilaProfile(profile.origin,profile.bearer,true)
                dialog = MilaConversation(ctx,remote,{ events.add(it) },{ dialog.close(); events.add("koniec") },ear,{ client() })
                dialog.start { announced.set(true); it() }
            }
            awaitState("Sprawdzam dostępność głosu")
            awaitState("Rozmowa przerwana")
            check(!announced.get() && ear.starts==0)
            report.putString("catalog_before_cue","PASS")
        } finally {
            test.runOnMainSync { dialog.close() }
            pref.edit().remove("selected").commit()
        }
        fun begin(local: Boolean = false) = test.runOnMainSync {
            events.clear()
            dialog = MilaConversation(ctx,if (local) null else profile,{ events.add(it) },{ dialog.close(); events.add("koniec") },ear,{ client() })
            dialog.start()
        }
        begin()
        try {
            awaitState("Słucham")
            prompt("Ile mam baterii?")
            awaitState("Odpowiadam")
            // The next capture has not returned a frame. Hold its ready callback through playback.
            val premature = events.poll(4200, TimeUnit.MILLISECONDS)
            check(premature==null) { "premature ready" }
            test.runOnMainSync { checkNotNull(ear.delayed).invoke() }
            awaitState("Słucham")
            check(output.last().startsWith("Bateria ma "))
            report.putLong("battery_first_ms",dialog.metrics.lastStartMs)
            prompt("A czy się ładuje?")
            awaitState("Słucham")
            check(output.last().startsWith("Telefon się "))
            prompt("Powiedz coś.")
            awaitState("Słucham")
            check(output.takeLast(2)==listOf("To lokalna próba rozmowy.", "To jest drugie zdanie."))
            check(dialog.metrics.completed==3 && ear.starts==4 && dialog.metrics.failures==0)
            report.putString("conversation","PASS")
            prompt("Powiedz coś.")
            awaitState("Odpowiadam")
            prompt("Ile mam baterii?")
            awaitState("Słucham")
            check(dialog.metrics.interrupted==1 && dialog.metrics.completed==4 && output.last().startsWith("Bateria ma "))
            report.putString("interruption","PASS")
            prompt("Powiedz coś.")
            prompt("Anuluj")
            awaitState("koniec")
            val count = output.size
            Thread.sleep(800)
            test.runOnMainSync { check(ear.next==null && output.size==count && dialog.metrics.completed==4) }
            report.putString("cancel","PASS")
            // v2 also routes Wi-Fi via the provider. Keep the 12/min production limit.
            Thread.sleep(61_000L) // sliding window from the LAST request, not the first
            val response=mutableListOf<String>()
            client().turn("Powiedz coś.",session.history,listOf("local")) { response+=it.type }
            check(response==listOf("say","say","done"))
            begin()
            awaitState("Słucham")
            prompt("Powiedz coś.")
            awaitState("Odpowiadam")
            prompt("Poczekaj chwilę")
            awaitState("Słucham")
            // Leave time for the test transport to observe disconnect.
            Thread.sleep(450)
            check(dialog.metrics.interrupted==1 && dialog.metrics.completed==0)
            prompt("Która godzina?")
            awaitState("Słucham")
            check(dialog.metrics.completed==1)
            prompt("Dobra, wystarczy")
            awaitState("koniec")
            report.putString("pause_resume","PASS")
            begin()
            awaitState("Słucham")
            prompt("Wolna próba.")
            awaitState("Odpowiadam")
            awaitState("Słucham")
            check(output.takeLast(2)==listOf("Już sprawdzam.", "Próba zakończona."))
            check(dialog.metrics.completed==1)
            report.putString("wait","PASS")
            val beforeError = output.size
            prompt("Przerwij połączenie.")
            awaitState("Rozmowa przerwana")
            awaitState("koniec")
            check(ear.next==null && dialog.metrics.completed==1 && dialog.metrics.failures==1)
            check("Odpowiedź niepełna." !in output.drop(beforeError))
            report.putString("disconnect","PASS")
            begin()
            awaitState("Słucham")
            test.runOnMainSync {
                val stale = checkNotNull(ear.next)
                dialog.expire()
                stale("Ile mam baterii?")
            }
            awaitState("Mikrofon wyłączony")
            awaitState("koniec")
            check(ear.next==null && dialog.metrics.completed==0)
            report.putString("stalled","PASS")
            begin()
            awaitState("Słucham")
            val beforeCloud = transports.get()
            fun online(text: String) {
                prompt(text)
                awaitState("Analizuję")
                awaitState("Odpowiadam")
                awaitState("Słucham")
            }
            online("Ile mam baterii i czy się ładuje?")
            val percent = PhoneTools(ctx).spoken("battery")
            check(output.takeLast(2)==listOf(percent,PhoneTools(ctx).spoken("charging")))
            online("A ile było na początku?")
            check(output.last()=="Pierwszy odczyt. $percent")
            online("Jak z połączeniem?")
            check(output.last()=="Pytasz o internet czy o Bluetooth?")
            online("O internet")
            check(output.last()==PhoneDiagnostics(ctx).spoken("internet"))
            online("Jednak tylko godzina")
            check(output.last().startsWith("Jest "))
            online("Wyłącz Wi-Fi")
            check(output.last().startsWith("Nie mogę tego bezpiecznie"))
            check(transports.get()==beforeCloud+6 && dialog.metrics.completed==6)
            report.putString("plans_v2","PASS")
            prompt("Mila stop")
            awaitState("koniec")
            begin(local=true)
            awaitState("Słucham lokalnie")
            val beforeReads = transports.get()
            for ((question,field) in listOf("Czemu nie mam internetu?" to "internet",
                "Nie słyszę dzwonka" to "ring", "Czy ładowarka działa?" to "supply")) {
                prompt(question)
                awaitState("Odpowiadam")
                awaitState("Słucham lokalnie")
                val expected = PhoneDiagnostics(ctx).spoken(field)
                check(output.last() == expected) { "wrong source: $field" }
                check(transports.get() == beforeReads)
                report.putString("local_" + field,"PASS")
            }
            prompt("Mila stop")
            awaitState("koniec")
            check(dialog.metrics.completed==3)
            report.putString("local_no_http","PASS")
        } finally { test.runOnMainSync { dialog.close() } }
    }
}

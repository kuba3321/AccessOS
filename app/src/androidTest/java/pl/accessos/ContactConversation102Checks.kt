package pl.accessos

import android.Manifest
import android.app.Instrumentation
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.RawContacts
import android.provider.Settings
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

/** Real Android contact and local audio; only the recognizer result and model transport are fixtures. */
internal object ContactConversation102Checks {
    private const val OPENAI = "c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk"
    private const val NAME = "Jan Kowalski"
    private const val NUMBER = "+12025550114"
    private const val QUESTION = "Znajdź w kontaktach Jana Kowalskiego i odczytaj jego numer."
    private const val GOAL = "Odczytaj numer osoby z moich kontaktów."
    private const val ASK = "O którą osobę chodzi?"
    private const val COMMAND = "contact|lookup|0|Jan Kowalski"

    fun run(host: Instrumentation, report: Bundle) {
        val context = host.targetContext
        val resolver = context.contentResolver
        check(BuildConfig.BUILD_TYPE == "mobileQa" && context.packageName == "pl.accessos.qa" &&
            Build.HARDWARE in setOf("ranchu", "goldfish") && context.dailyUnlocked())
        check(Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 &&
            context.getSystemService(ConnectivityManager::class.java).activeNetwork == null)
        check(!MilaVault.configured(context) && !DailyAccess.connected() && !DailyAccess.allowsVoice(context))
        check(Contact101.permitted(context) &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED)
        checkNotNull(resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), null, null, null)).use {
            check(it.count == 0) { "Expected an empty contacts provider" }
        }
        val recipient = Recipient70.parse(OPENAI)
        val paired = MilaClient(null) { path ->
            check(path=="/v1/pair")
            FixtureWire(pair=true, offers103=true)
        }.exchange("0".repeat(8), false, recipient)
        check(paired.offers103 && paired.identityServer90 && paired.supports81 &&
            paired.access96==Access96.DEV && !paired.integrations100)
        fun <T> write(action: () -> T): T {
            val ui = host.uiAutomation
            ui.adoptShellPermissionIdentity(Manifest.permission.WRITE_CONTACTS)
            return try { action() } finally { ui.dropShellPermissionIdentity() }
        }
        val contact = write { Contact101ProviderChecks.insert(context, listOf(NUMBER), null, NAME) }
        try {
            MilaVault.save(context, MilaProfile(paired.origin, paired.bearer, false, processor=recipient,
                orchestration71=true, supports81=paired.supports81, identityServer90=paired.identityServer90,
                access96=paired.access96, offers103=paired.offers103))
            val profile = checkNotNull(MilaVault.read(context))
            check(profile.offers103 && profile.access96==Access96.DEV && !profile.integrations100)
            DailyAccess.setVoice(context, true)
            Contact101.optIn(context, true)
            check(ContactVoice102.TOOL !in IntegrationHub50.offered(context, profile))
            check(ContactVoice102.setConsent(context, recipient, true))
            check(ContactVoice102.TOOL in IntegrationHub50.offered(context, profile))
            check(ContactVoice102.TOOL !in IntegrationHub50.offered(context))
            verifyRejections(context,profile)
            val activity = host.startActivitySync(Intent(context, MilaFrontActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("localOnly", true).putExtra("noMemory80", true))
            try {
                readInConversation(host, activity, profile, clarify=false)
                readInConversation(host, activity, profile, clarify=true)
            }
            finally { host.runOnMainSync { activity.finish() } }
            val beforeRevocation = ContactVoice102.lease()
            ContactVoice102.setConsent(context, recipient, false)
            check(!beforeRevocation.current && ContactVoice102.TOOL !in IntegrationHub50.offered(context, profile))
        } finally {
            MilaVault.clear(context)
            write {
                val uri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, contact).buildUpon()
                    .appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build()
                check(resolver.delete(uri, null, null) == 1) { "Synthetic contact cleanup failed" }
            }
        }
        report.putString("contactConversation102", "PASS negotiated wire and negative frames, real ContactsContract, private playback, no history, revocation")
        report.putString("contactClarification103", "PASS offline fixture pair, played ask, same task and grants, second request, private contact read")
    }

    private fun verifyRejections(context:android.content.Context, profile: MilaProfile) {
        val tool = ContactVoice102.TOOL
        fun rejected(tools: List<String>, turn: Turn71, command: String = COMMAND, compatible: Boolean = true,
            active:MilaProfile=profile, offers103:Boolean=active.offers103) {
            var emitted = false
            val wire=FixtureWire(command,compatible,offers103)
            val client = MilaClient(active) { wire }
            client.contactValid103={ContactVoice102.offered(context,active)}
            val task = Task50(QUESTION, tools)
            task.supports71=turn.sequence>0
            val result = runCatching { client.plan(QUESTION, emptyList(), listOf("local"), daily = true, task = task, turn71 = turn) { emitted = true } }
            check(wire.received && result.isFailure && !emitted) { "A forbidden contact frame escaped wire validation" }
        }
        rejected(emptyList(), Turn71())
        rejected(listOf(tool), Turn71(), compatible = false)
        rejected(listOf(tool), Turn71(), command = "contact|lookup|0|Jan  Kowalski")
        val follow=Turn71(1, JSONObject().put("kind", "ask").put("proof", ASK).put("answer", NAME))
        rejected(listOf(tool), follow, offers103=false)
        rejected(listOf(tool), follow, active=MilaProfile(profile.origin,profile.bearer,false,
            processor=profile.processor,orchestration71=true))
    }

    private fun readInConversation(host: Instrumentation, activity: android.app.Activity, profile: MilaProfile, clarify:Boolean) {
        val app = activity.application as AccessApp
        val complete = CountDownLatch(1)
        val readyForAnswer = CountDownLatch(1)
        val expected = if(clarify) 2 else 1
        val goal = if(clarify) GOAL else QUESTION
        val id = AtomicReference<String?>()
        val failure = AtomicReference<String?>()
        val opens = AtomicInteger()
        val utterances = mutableListOf<String>()
        var delivered: ((String) -> Unit)? = null
        var heardQuestion = false
        var earStopped = false
        val ear = object : MilaEar {
            override fun start(onReady: () -> Unit, onPartial: (String) -> Unit, onSpeech: () -> Unit,
                onFinal: (String) -> Unit, onError: () -> Unit) {
                earStopped=false
                delivered = { text -> onSpeech(); onFinal(text) }
                onReady()
            }
            override fun speaking(text: String?) { if(text==ASK)heardQuestion=true }
            override fun stop() { earStopped = true; delivered=null }
        }
        val clip = MilaConversation::class.java.getDeclaredField("currentPrivate").apply { isAccessible = true }
        val session = MilaConversation::class.java.getDeclaredField("session").apply { isAccessible = true }
        lateinit var turn: MilaConversation
        try {
            host.runOnMainSync {
                app.liveVoice.stop()
                turn = MilaConversation(activity, profile, { state ->
                    if (state=="Słucham" && turn.metrics.completed==1) readyForAnswer.countDown()
                    if (state == "Odczytuję lokalnie") {
                        if (!earStopped || !Handoff91.blocked) failure.set("Private audio barrier was lost")
                        utterances += clip.get(turn) as String
                    }
                }, {
                    failure.compareAndSet(null,"Conversation ended before private playback completed")
                    readyForAnswer.countDown()
                    complete.countDown()
                }, ear,
                    client = {
                        MilaClient(it) { path ->
                            val seq=opens.getAndIncrement()
                            check(path == "/v2/agent" && seq < expected) { "Unexpected QA request $path" }
                            FixtureWire(offers103=true, ask=clarify && seq==0) { json ->
                                val task=json.getJSONObject("task")
                                check(task.getInt("seq")==seq && json.getString("text")==goal)
                                val taskId=task.getString("id")
                                if(seq==0) {
                                    check(!json.has("follow") && id.compareAndSet(null,taskId))
                                    if(clarify)check(!json.toString().contains(NAME))
                                } else {
                                    check(id.get()==taskId && !json.has("canResume"))
                                    val follow=json.getJSONObject("follow")
                                    check(follow.length()==3 && follow.getString("kind")=="ask" &&
                                        follow.getString("proof")==ASK && follow.getString("answer")==NAME)
                                }
                            }
                        }
                    }, contactDisclosure = ContactVoice102.lease(), armAfterPrivate = {
                        val localSession = session.get(turn) as MilaSession
                        if (turn.metrics.completed != expected || turn.metrics.failures != 0 || localSession.history.isNotEmpty() ||
                            !Handoff91.blocked || !earStopped) {
                            failure.set("Contact read entered history or did not complete")
                        }
                        complete.countDown()
                    })
                turn.start()
                checkNotNull(delivered).invoke(goal)
            }
            if(clarify) {
                // Capture is re-armed during planning. Wait until the question
                // has actually finished playing and Pending71 has been armed.
                check(readyForAnswer.await(30,TimeUnit.SECONDS)) { "No completed clarification question" }
                check(failure.get()==null && heardQuestion && opens.get()==1)
                host.runOnMainSync { checkNotNull(delivered).invoke(NAME) }
            }
            check(complete.await(65, TimeUnit.SECONDS)) { "No completed local contact readback" }
            check(failure.get() == null) { failure.get().orEmpty() }
            val spoken = utterances.joinToString(" ")
            check(spoken.contains(NAME) && spoken.contains(contactDigits101(NUMBER))) { "Wrong real contact result" }
            check(earStopped && opens.get()==expected) { "Unexpected request count during local contact playback" }
        } finally {
            host.runOnMainSync { turn.close() }
        }
    }

    private class FixtureWire(private val command: String=COMMAND, private val compatible: Boolean=true,
        private val offers103:Boolean=false, private val pair:Boolean=false, private val ask:Boolean=false,
        private val validate:((JSONObject)->Unit)?=null) : HttpURLConnection(URL("https://contact-fixture.invalid")) {
        private val request = ByteArrayOutputStream()
        val received get()=request.size()>0
        override fun connect() = error("No network permitted")
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getOutputStream() = request
        override fun getResponseCode() = 200
        override fun getContentType() = if(pair) "application/json" else "application/x-ndjson"
        override fun getHeaderField(name: String?) = when (name) {
            "X-Mila-Recipient" -> if(pair) OPENAI else null
            "X-Mila-Identity" -> if(pair) "90" else null
            "X-Mila-Memory" -> if(pair) "81" else null
            "X-Mila-Access" -> if(pair) "dev" else null
            "X-Mila-Offers" -> if(offers103) "103" else null
            "X-Mila-Control" -> "62"
            "X-Mila-Features" -> "control63"
            "X-Mila-Agent" -> "70"
            "X-Mila-Orchestration" -> "71"
            "X-Mila-Features-Server" -> if (compatible) "101" else null
            else -> null
        }
        override fun getInputStream(): java.io.InputStream {
            if(pair) {
                check(getRequestProperty("X-Mila-Offers-Client")=="103" && getRequestProperty("X-Mila-Client")=="96" &&
                    getRequestProperty("X-Mila-Recipient")==OPENAI && getRequestProperty("X-Mila-Identity-Client")=="90")
                return JSONObject().put("token","A".repeat(43)).toString().byteInputStream()
            }
            if (validate!=null) {
                check(getRequestProperty("X-Mila-Recipient") == OPENAI &&
                    getRequestProperty("X-Mila-Offers")=="103" && getRequestProperty("X-Mila-Client")=="96" &&
                    getRequestProperty("X-Mila-Agent")=="70" &&
                    getRequestProperty("X-Mila-Features-Client") == "101" && getRequestProperty("X-Mila-Orchestration") == "71")
                val text = request.toString(Charsets.UTF_8.name())
                check(!text.contains(NUMBER))
                val json = JSONObject(text)
                val task = json.getJSONObject("task")
                val tools = task.getJSONArray("tools")
                check((0 until tools.length()).map(tools::getString) == listOf("proposal", ContactVoice102.TOOL))
                check(json.get("offers103")==true && json.getJSONArray("history").length() == 0)
                check(listOf("context93", "memory81", "paths82", "resume96", "integration100").none(json::has))
                validate(json)
            }
            val frame=if(ask)JSONObject().put("type","ask").put("value",ASK)
                else JSONObject().put("type","daily").put("task",command)
            val frames = frame.toString() + "\n{\"type\":\"done\"}\n"
            return frames.byteInputStream()
        }
    }
}

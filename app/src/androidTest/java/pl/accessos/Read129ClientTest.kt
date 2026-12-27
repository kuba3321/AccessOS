package pl.accessos

import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Real Android JSON and clock, fake transport only. */
class Read129ClientTest {
    private val processor=Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val app="x0123abcd_Mapa"
    private val id="a".repeat(32)
    private val header="X-Mila-Read-Interrupt"
    private var allowed=true
    private var opened=0
    private var streams=0
    private var revoke=false
    private var viewCurrent=true
    private var changeAtOpen=false
    private var changeOnClose=false
    private var bytesWritten=0
    private val headers=mutableMapOf("X-Mila-Control" to "62","X-Mila-Features" to "control63",
        "X-Mila-Agent" to "70","X-Mila-Features-Server" to "101","X-Mila-Owner" to "106",
        "X-Mila-Access" to "owner","X-Mila-Recipient" to processor.wire)
    private var reply="""{"type":"step","step":"{\"op\":\"abort\"}"}"""
    private lateinit var connection:HttpURLConnection

    private fun client(read:Boolean=true,scribe:Boolean=true,voice:Boolean=false):MilaClient {
        val profile=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,scribe=scribe,processor=processor,
            orchestration71=true,identityServer90=true,access96=Access96.OWNER,owner106=true)
        return MilaClient(profile) { path ->
            assertEquals("/v2/agent",path)
            opened++
            connection=object:HttpURLConnection(URL("https://example.invalid/")) {
                override fun connect()=error("Unexpected network")
                override fun disconnect() {}
                override fun usingProxy()=false
                override fun getOutputStream():OutputStream {
                    if(changeAtOpen)viewCurrent=false
                    return object:OutputStream() {
                        override fun write(b:Int) { bytesWritten++ }
                        override fun close() { if(changeOnClose)viewCurrent=false }
                    }
                }
                override fun getResponseCode():Int { if(revoke)allowed=false; return 200 }
                override fun getHeaderField(name:String?)=name?.let { this@Read129ClientTest.headers[it] }
                override fun getContentType()="application/x-ndjson"
                override fun getInputStream():java.io.InputStream {
                    streams++
                    return (reply+"\n{\"type\":\"done\"}\n").byteInputStream()
                }
            }
            connection
        }.apply {
            ownerValid105={allowed}
            read129=read
            if(read && !voice)readUpload129={viewCurrent}
        }
    }

    private fun body(seq:Int=1):JSONObject {
        val context=JSONArray()
        if(seq==2)context.put("Korekta użytkownika: Odczytaj tytuł")
        val node=JSONObject("""{"id":"n01","role":"TextView","text":"Mapa","state":"","ops":[],"box":[0,0,500,500]}""")
        val screen=JSONObject().put("app",app).put("nodes",JSONArray().put(node)).put("image","")
            .put("ops",JSONArray()).put("trail",JSONArray()).put("dialog",false)
            .put("phase",JSONObject().put("context",context).put("next",""))
        return JSONObject().put("text","Odczytaj mapę").put("voices",JSONArray().put("local")).put("history",JSONArray())
            .put("task",JSONObject().put("id",id).put("seq",seq).put("tools",JSONArray().put("app_"+app).put("app_clock")))
            .put("screen",screen)
    }

    @Test fun availableRequiresAnInitialNegotiatedNavigation() {
        val task=Task50("Odczytaj mapę",listOf("app_"+app,"control61"))
        headers["X-Mila-Orchestration"]="71"
        reply="""{"type":"navigate","app":"$app"}"""
        for(version in listOf("129",null)) {
            if(version==null)headers.remove("X-Mila-Read-Available") else headers["X-Mila-Read-Available"]=version
            client(false).plan(task.goal,emptyList(),listOf("local"),task=task,turn71=Turn71()) {
                if(it.type=="navigate")assertEquals(version!=null,task.readAvailable129)
            }
            assertNull(connection.getRequestProperty(header))
        }
        assertEquals(2,streams)
    }

    @Test fun publicReadAndInterruptRequireAcknowledgementBeforeReading() {
        headers[header]="129"
        val voice=Voice61Turn("Odczytaj tytuł",null,false).packet(id,1)
        for(packet in listOf(body(),voice,body(2))) {
            val interrupt=packet.getJSONObject("screen").optBoolean("interrupt")
            val state=if(interrupt)null else "2.1.0.0.0.0"
            assertEquals("""{"op":"abort"}""",client(voice=interrupt).next60(packet,state))
            assertEquals("129",connection.getRequestProperty(header))
            assertEquals(state,connection.getRequestProperty("X-Mila-State"))
        }
        assertEquals(3,streams)
    }

    @Test fun bothScreenReadsRequireAnUploadGuardBeforeOpening() {
        headers[header]="129"
        for(seq in 1..2) {
            val unguarded=client().apply { readUpload129=null }
            assertTrue(runCatching { unguarded.next60(body(seq)) }.isFailure)
        }
        assertEquals(0,opened)
        assertEquals(0,bytesWritten)
    }

    @Test fun viewChangeWhileOpeningTheStreamBlocksEvenTheFirstByte() {
        headers[header]="129"
        changeAtOpen=true
        for(seq in 1..2) {
            viewCurrent=true
            assertTrue(runCatching { client().next60(body(seq)) }.isFailure)
            assertFalse(viewCurrent)
            assertEquals(0,bytesWritten)
        }
        assertEquals(2,opened)
        assertEquals(0,streams)
    }

    @Test fun viewChangeAfterUploadLeavesTheReplyForLocalVerification() {
        headers[header]="129"
        changeOnClose=true
        val done="""{"op":"done","id":"n01"}"""
        reply=JSONObject().put("type","step").put("step",done).toString()
        for(seq in 1..2) {
            viewCurrent=true
            val packet=body(seq)
            val before=bytesWritten
            assertEquals(done,client().next60(packet))
            assertEquals(packet.toString().toByteArray().size,bytesWritten-before)
            assertFalse(viewCurrent)
        }
        assertEquals(2,streams)
    }

    @Test fun missingWrongUnsolicitedOrRevokedResponsesAreUnread() {
        assertTrue(runCatching { client().next60(body()) }.isFailure)
        headers[header]="128"
        assertTrue(runCatching { client().next60(body()) }.isFailure)
        headers[header]="129"
        assertTrue(runCatching { client(false).next60(body()) }.isFailure)
        revoke=true
        assertTrue(runCatching { client().next60(body()) }.isFailure)
        assertEquals(4,opened)
        assertEquals(0,streams)
    }

    @Test fun invalidRequestsAreBlockedBeforeOpening() {
        assertTrue(runCatching { client().apply { ownerValid105=null }.next60(body()) }.isFailure)
        assertTrue(runCatching { client(scribe=false).next60(body()) }.isFailure)
        assertTrue(runCatching { client().apply { plannedStep104=true }.next60(body()) }.isFailure)
        val invalid=listOf(body(3),body().apply { getJSONObject("screen").getJSONArray("ops").put("wait") },
            body().apply { getJSONObject("screen").getJSONArray("nodes").getJSONObject(0).getJSONArray("ops").put("click") },
            body().apply { getJSONObject("screen").getJSONArray("nodes").getJSONObject(0).put("text","Hasło") },
            body(2).apply { getJSONObject("screen").getJSONObject("phase").getJSONArray("context")
                .put(0,"Korekta użytkownika: "+"a".repeat(136)) },
            body(2).apply { getJSONObject("screen").getJSONObject("phase").put("context",JSONArray()) },
            Voice61Turn("Odczytaj tytuł",null,true,true).packet(id,1))
        invalid.forEach { packet ->
            val voice=packet.getJSONObject("screen").optBoolean("interrupt")
            assertTrue(runCatching { client(voice=voice).next60(packet) }.isFailure)
        }
        assertEquals(0,opened)
    }
}

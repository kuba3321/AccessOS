package pl.accessos

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Only a variant with a pinned origin can construct a profile. No socket
 * is opened. The injected client intercepts every attempted connection. */
class Owner106ClientTest {
    private val policy=Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private fun profile(version:Boolean=true,tts:Boolean=false,ear:Boolean=false,
                        access:Access96=Access96.OWNER,memory:Boolean=false,agent:Boolean=version):MilaProfile {
        assumeTrue(MilaEndpoint.valid(BuildConfig.MILA_ORIGIN))
        return MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),tts,ear,policy,orchestration71=agent,
            supports81=memory,identityServer90=true,access96=access,owner106=version)
    }

    @Test fun noProfilePromotionOrUnrequestedVoice() {
        val owner=profile()
        assertTrue(owner.owner106 && owner.orchestration71)
        assertFalse(owner.scribe || owner.externalVoice)
        assertTrue(profile(tts=true).externalVoice)
        assertTrue(profile(ear=true).scribe)
        assertFalse(profile(version=false).owner106)
        for(make in listOf({profile(version=false,tts=true)},{profile(version=false,ear=true)},
            {profile(access=Access96.DEV)},{profile(memory=true)},{profile(agent=false)}))
            assertTrue(runCatching{make()}.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun unrelatedPairingCannotRequest106() {
        var opened=false
        val client=MilaClient(null){ opened=true;error("unexpected connection") }
        assertTrue(runCatching { client.exchange("12345678",false,policy,owner106=true) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { client.exchange("12345678",false,owner=true,owner106=true) }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(opened)
    }

    @Test fun liveDenialPrecedesNetworkAndResponseRelease() {
        val owner=profile(tts=true)
        var valid=true
        var opened=0
        val client=MilaClient(owner){ path->
            opened++
            assertEquals("/v1/voices",path)
            object:HttpURLConnection(URL(owner.origin+path)) {
                override fun connect(){}
                override fun disconnect(){}
                override fun usingProxy()=false
                override fun getResponseCode():Int {
                    assertEquals("106",getRequestProperty("X-Mila-Owner"))
                    assertEquals("tts101",getRequestProperty("X-Mila-Voice"))
                    assertNull(getRequestProperty("X-Mila-Memory"))
                    assertNull(getRequestProperty("X-Mila-Orchestration"))
                    valid=false
                    return 200
                }
                override fun getInputStream()=error("revoked before disclosure")
            }
        }
        assertTrue(runCatching { client.voices() }.isFailure)
        assertEquals(0,opened)
        client.ownerValid105={ valid }
        assertTrue(runCatching { client.voices() }.isFailure)
        assertFalse(valid)
        assertEquals(1,opened)
        assertTrue(runCatching { client.voices() }.isFailure)
        assertEquals(1,opened)
    }

    @Test fun identicalFrameRequiresFreshCaptureAfterAnotherVerifiedAppInTheSameTask() {
        assumeTrue(android.os.Build.VERSION.SDK_INT>0)
        val session = OwnerProtocol106.HybridSession()
        val id = "a".repeat(32)
        val app = "x12345678_example"
        val other = "x45678123_second"
        fun packet(seq:Int,alias:String=app,taskId:String=id) = JSONObject()
            .put("task",JSONObject().put("id",taskId).put("seq",seq))
            .put("screen",JSONObject().put("app",alias).put("image","/9j/2Q=="))
        fun denied(send:()->Unit) = assertThrows(IllegalStateException::class.java) { send() }
        session.complete(session.claim(packet(1),100))
        denied { session.claim(packet(2),150) }
        // A separate, verified, image-free read in another app occupied step 2.
        session.verifiedReturn(id,app,app,3,200)
        session.verifiedReturn("b".repeat(32),other,app,3,200)
        session.verifiedReturn(id,other,app,2,200)
        denied { session.claim(packet(2),201) }
        denied { session.claim(packet(3),201) }
        session.verifiedReturn(id,other,app,3,200)
        denied { session.claim(packet(3),200) }
        denied { session.claim(packet(3,other),201) }
        denied { session.claim(packet(4),201) }
        denied { session.claim(packet(3,app,"b".repeat(32)),201) }
        assertEquals(3,session.claim(packet(3),201))
        session.complete(3)
        denied { session.claim(packet(4),250) }
        session.close()
        denied { session.claim(packet(5),300) }
    }

    @Test fun imageConsentIsPerRequestAndRevocationStopsTheNextChunk() {
        // Run with the mobileQa instrumentation suite for Android JSON and uptime.
        assumeTrue(android.os.Build.VERSION.SDK_INT>0)
        val owner=profile()
        var consent=true
        val live={consent}
        val sent=object:ByteArrayOutputStream(){
            override fun write(bytes:ByteArray,offset:Int,length:Int) {
                super.write(bytes,offset,length)
                consent=false
            }
        }
        var opened=0
        var vision:String?=null
        var image:String?=null
        val client=MilaClient(owner){ path->
            opened++
            assertEquals("/v2/agent",path)
            object:HttpURLConnection(URL(owner.origin+path)) {
                override fun connect(){}
                override fun disconnect(){}
                override fun usingProxy()=false
                override fun getOutputStream():ByteArrayOutputStream {
                    vision=getRequestProperty("X-Mila-Vision")
                    image=getRequestProperty("X-Mila-Image")
                    return sent
                }
                override fun getResponseCode():Int=error("revoked before response")
            }
        }.apply { ownerValid105={true} }
        val jpeg="/9j/"+"AAAA".repeat(12_000)+"AP/Z"
        val body=JSONObject("""{"text":"Odczytaj wskazanie.","history":[],"voices":["local"],
            "task":{"id":"0123456789abcdef0123456789abcdef","seq":2,"tools":["app_x12345678_example"]},
            "screen":{"app":"x12345678_example","dialog":false,"phase":{"next":"","context":[]},
            "trail":[],"ops":[],"nodes":[],"image":"$jpeg"}}""")
        val at=android.os.SystemClock.uptimeMillis()
        assertTrue(runCatching { client.next60(body,ownerImage106=live) }.isFailure)
        assertTrue(runCatching { client.next60(body,imageCapturedAt106=at) }.isFailure)
        assertEquals(0,opened)
        assertTrue(runCatching { client.next60(body,ownerImage106=live,imageCapturedAt106=at) }.isFailure)
        assertEquals("106",image)
        assertEquals("1",vision)
        assertTrue(sent.size() in 1 until jpeg.length)
        consent=true
        assertTrue(runCatching { client.next60(body) }.isFailure)
        client.stop()
        assertTrue(runCatching { client.next60(body,ownerImage106=live,imageCapturedAt106=at) }.isFailure)
        assertEquals(1,opened)
    }

    @Test fun owner106CannotSendHistoryLegacyToolsOrMemoryEvenWithAGuard() {
        val owner=profile()
        var opened=false
        val client=MilaClient(owner){opened=true;error("unexpected connection")}.apply { ownerValid105={true} }
        fun refused(task:Task50,history:List<MilaExchange> = emptyList(),turn:Turn71?=Turn71()) {
            val result=runCatching { client.plan(task.goal,history,listOf("local"),task=task,turn71=turn){} }
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        }
        refused(Task50("Pytanie",emptyList()),listOf(MilaExchange("A","B")))
        refused(Task50("Pytanie",listOf("gmail_read")))
        refused(Task50("Pytanie",emptyList()),turn=null)
        refused(Task50("Pytanie",emptyList()),turn=Turn71(memoryValid81={true}))
        assertFalse(opened)
    }
}

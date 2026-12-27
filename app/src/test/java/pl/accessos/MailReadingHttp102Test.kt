package pl.accessos

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Only a variant with a pinned origin can instantiate a MilaProfile.
 * All HTTP is intercepted below, including Reader preflight. */
class MailReadingHttp102Test {
    private val openAI=Recipient70.parse("c3b468c883a1c9e464b1d9294edb958e415442372509f2bca9a4ed300b47f7f4.T3BlbkFJ.Z2xvYmFsbnk")
    private val paths=mutableListOf<String>()
    private val bytes=ByteArrayOutputStream()
    private val mail=Epoch90()
    private var denied=false
    private var scope="reader"
    private var version:String?="102"
    private var stopped=false
    private var interruptBeforeWrite=false
    private var response="""{"answer":"Wtorek.","quotes":["Spotkanie we wtorek."]}"""
    private val source=MailFragment101("Nadawca lokalny","Spotkanie we wtorek.",0){true}
    private fun call(recipient:Recipient70=openAI,access:Access96=Access96.READER,prepared:MailReading102?=null):String {
        assumeTrue(MilaEndpoint.valid(BuildConfig.MILA_ORIGIN))
        val profile=MilaProfile(BuildConfig.MILA_ORIGIN,"A".repeat(43),false,processor=recipient,
            identityServer90=true,access96=access,integrations100=access==Access96.READER)
        val client=MilaClient(profile){path->
            paths+=path
            object:HttpURLConnection(URL(profile.origin+path)) {
                override fun connect(){}
                override fun disconnect(){}
                override fun usingProxy()=false
                override fun getResponseCode()=if(denied)403 else 200
                override fun getContentType()="application/json"
                override fun getHeaderField(name:String?)=when(name) {
                    "X-Mila-Access" -> scope
                    "X-Mila-Integrations" -> "100"
                    "X-Mila-Reading" -> version
                    else -> null
                }
                override fun getInputStream()=(if(path=="/v1/integrations")"{}" else response).byteInputStream()
                override fun getOutputStream():ByteArrayOutputStream {
                    assertEquals("POST",requestMethod)
                    assertFalse(instanceFollowRedirects)
                    assertEquals("102",getRequestProperty("X-Mila-Reading"))
                    assertEquals("100",getRequestProperty("X-Mila-Integrations"))
                    assertEquals("96",getRequestProperty("X-Mila-Client"))
                    assertEquals("70",getRequestProperty("X-Mila-Agent"))
                    assertEquals(openAI.wire,getRequestProperty("X-Mila-Recipient"))
                    if(interruptBeforeWrite)mail.advance()
                    return bytes
                }
            }
        }
        val ticket=checkNotNull(Handoff91.audio.block())
        try {
            assertTrue(Handoff91.audio.confirm(ticket))
            val plan=prepared ?: checkNotNull(source.review102("summary",""))
            assertTrue(plan.played(true,0))
            return client.reading102(plan,mail.now(),ticket,1,true){!stopped}
        } finally { Handoff91.end(ticket) }
    }

    @Test fun preflightThenSinglePostNoMetadataOrHistory() {
        assertTrue(call().contains("Wtorek."))
        assertEquals(listOf("/v1/integrations","/v1/reading"),paths)
        val fields=WireObject100(bytes.toString("UTF-8")).read()
        assertEquals(mapOf("consent" to "fictional102","mode" to "summary","question" to "",
            "fragment" to "Spotkanie we wtorek."),fields)
    }

    @Test fun draftQuestionUsesSameReaderAndOnlyTheReviewedTextReachesTheServer() {
        val text="Spotkanie 14 lipca 2030, 10:15–10:45."
        val question="Kiedy mam przyjść?"
        val part=MailFragment101("Niewysłany szkic. Temat AccessOS próba.",text,0,atEnd=true,gmailDraft=true){true}
        val plan=checkNotNull(part.review102("question",question))
        assertTrue(plan.notice.contains("szkicu") && plan.notice.contains(text) && plan.notice.contains(question))
        assertFalse(plan.notice.contains("Temat AccessOS"))
        response="""{"answer":"14 lipca 2030 o 10:15.","quotes":["$text"]}"""
        val result=call(prepared=plan)
        assertTrue(result.contains(part.location) && result.contains("Znak 1. Cytat. $text"))
        assertEquals(listOf("/v1/integrations","/v1/reading"),paths)
        assertEquals(mapOf("consent" to "fictional102","mode" to "question","question" to question,
            "fragment" to text),WireObject100(bytes.toString("UTF-8")).read())
        assertEquals("2030-07-14",part.dates().single().day.toString())
        assertNull(plan.takeReply(part,mail.now()))
    }

    @Test fun staleReaderStopOrDifferentProcessorNeverUpload() {
        assumeTrue(MilaEndpoint.valid(BuildConfig.MILA_ORIGIN))
        assertTrue(runCatching { call(Recipient70.standard) }.isFailure)
        assertTrue(runCatching { call(access=Access96.DEV) }.isFailure)
        assertTrue(paths.isEmpty())
        stopped=true
        assertTrue(runCatching { call() }.isFailure)
        stopped=false
        denied=true
        assertTrue(runCatching { call() }.isFailure)
        denied=false
        scope="dev"
        assertTrue(runCatching { call() }.isFailure)
        assertFalse(paths.contains("/v1/reading"))
        scope="reader"
        interruptBeforeWrite=true
        assertTrue(runCatching { call() }.isFailure)
        assertEquals("/v1/reading",paths.last())
        assertEquals(0,bytes.size())
    }

    @Test fun missingResponseCapabilityOrOversizedBodyCannotBeRead() {
        assumeTrue(MilaEndpoint.valid(BuildConfig.MILA_ORIGIN))
        version=null
        assertTrue(runCatching { call() }.isFailure)
        version="102"
        response+=" ".repeat(32768)
        assertTrue(runCatching { call() }.isFailure)
    }
}

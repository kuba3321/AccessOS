package pl.accessos

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class WorkspaceTransport100Test {
    private val search = """{"name":"search_threads","inputSchema":{"type":"object","properties":{"query":{"type":"string"},"pageSize":{"type":"integer"},"pageToken":{"type":"string"},"view":{"type":"string","enum":["THREAD_VIEW_IDS_ONLY"]}}}}"""
    private val thread = """{"name":"get_thread","inputSchema":{"type":"object","required":["threadId"],"properties":{"threadId":{"type":"string"},"messageFormat":{"type":"string","enum":["MINIMAL"]}}}}"""
    private val message = """{"name":"get_message","inputSchema":{"type":"object","required":["messageId"],"properties":{"messageId":{"type":"string"},"messageFormat":{"type":"string","enum":["PLAIN_TEXT"]}}}}"""
    private val catalogue = """{"resultType":"complete","tools":[$search,$thread,$message]}"""
    private val rows = complete("""{"threads":[{"id":"threadA"}],"resultCountEstimate":"1"}""")
    private val header = """"id":"msg1","threadId":"threadA","subject":"AccessOS próba","sender":"test@example.test","labelIds":["INBOX"]"""
    private val headers = complete("""{"id":"threadA","messageCount":1,"messages":[{$header}]}""")
    private val body = complete("""{$header,"plaintextBody":"Spotkanie jutro.","htmlBody":"ukryte HTML"}""")
    private fun complete(value:String) = """{"resultType":"complete","structuredContent":$value,"content":[]}"""

    private val sent = mutableListOf<String>()
    private val languages = mutableListOf<String?>()
    private fun client(vararg results:String, code:Int = 200,
                       wire:(String) -> String = { it }, mime:String = "application/json", before:(Int)->Unit = {}) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            assertEquals("https://gmailmcp.googleapis.com/mcp/v1", request.url.toString())
            assertEquals("POST", request.method)
            languages += request.header("Accept-Language")
            assertEquals("Bearer synthetic", request.header("Authorization"))
            assertEquals("2026-07-28", request.header("MCP-Protocol-Version"))
            assertEquals("no-store", request.header("Cache-Control"))
            val data = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
            sent += data
            assertTrue(data.contains(""""method":"${request.header("Mcp-Method")}""""))
            request.header("Mcp-Name")?.let { assertTrue(data.contains(""""name":"$it"""")) }
            assertTrue(data.contains("io.modelcontextprotocol/clientCapabilities"))
            assertTrue(data.contains("io.modelcontextprotocol/protocolVersion"))
            assertTrue(data.contains(""""elicitation":{"form":{}}"""))
            assertFalse(data.contains("synthetic"))
            val n = sent.size
            before(n)
            val payload = results[n-1]
            val raw = """{"jsonrpc":"2.0","id":$n,"result":$payload}"""
            Response.Builder().protocol(Protocol.HTTP_1_1).request(request).code(code)
                .header("Content-Type",mime).message("synthetic").body(wire(raw).toResponseBody()).build()
        }.build()

    @Test fun threadIdResolvesToVerifiedMessageBeforeReadingPlainText() {
        val mail = Mail48(GmailSource100(testLease100(),client=client(catalogue,rows,headers,body)))
        val list = mail.ask("search","próba",0)
        assertTrue(list,list.contains("AccessOS próba"))
        assertFalse(list.contains("Spotkanie"))
        val result = mail.ask("read","",1)
        assertTrue(result,result.contains("Spotkanie jutro."))
        assertFalse(result.contains("ukryte HTML"))
        assertEquals(4,sent.size)
        assertTrue(sent[0].contains("tools/list"))
        assertTrue(sent[1].contains("search_threads") && sent[1].contains("subject:AccessOS") && sent[1].contains("THREAD_VIEW_IDS_ONLY"))
        assertTrue(sent[2].contains("get_thread") && sent[2].contains("threadA") && sent[2].contains("MINIMAL"))
        assertTrue(sent[3].contains("get_message") && sent[3].contains("msg1") && sent[3].contains("PLAIN_TEXT"))
    }

    private val prompt = """{"resultType":"input_required","requestState":"{\"elicitationId\":\"x\",\"requestBinding\":\"opaque\"}","inputRequests":{"approval_choice":{"method":"elicitation/create","params":{"mode":"form","message":"**Google**\nWyszukiwanie","requestedSchema":{"type":"object","required":["approval_choice"],"properties":{"approval_choice":{"type":"string","title":"Czy zezwalasz?","enum":["DENY_ONCE","ALLOW_TOOL_ALWAYS","ALLOW_ONCE"],"enumNames":["Odmów","Zawsze","Raz"]}}}}}}}"""
    private val empty = complete("""{"threads":[],"resultCountEstimate":"0"}""")

    @Test fun onlyCompleteMcpHitAnnouncesSelectionButWaitsForAnExplicitRead() {
        for (page in listOf(rows,complete("""{"threads":[{"id":"threadA"}]}"""))) {
            sent.clear()
            val box=Mail48(GmailSource100(testLease100(),client=client(catalogue,page,headers,body)),refresh=true)
            val list=box.ask("search","próba",0)
            assertTrue(list,list.contains("Jeden wątek") && list.contains("bez numeru"))
            assertFalse(list.contains("Podaj numer") || list.contains("Spotkanie"))
            assertEquals(3,sent.size)
            val read=box.ask("read","",0)
            assertTrue(read,read.contains("Spotkanie jutro."))
            assertEquals(4,sent.size)
        }
    }

    @Test fun singleVisibleHeaderIsNotAChoiceIfMoreResultsMayExist() {
        for (page in listOf(rows.replace(""""1"""",""""2""""),rows.replace(""""1"""",""""0""""),
            rows.replace(""""1"""",""""1","nextPageToken":"cursor""""))) {
            sent.clear()
            val box=Mail48(GmailSource100(testLease100(),client=client(catalogue,page,headers,body)),refresh=true)
            val list=box.ask("search","próba",0)
            assertFalse(list,list.contains("bez numeru") || list.contains("koniec dostępnych"))
            assertTrue(list,list.contains("Podaj numer"))
            assertTrue(box.ask("read","",0).contains("Wybierz numer"))
            assertEquals(3,sent.size)
            assertTrue(box.ask("read","",1).contains("Spotkanie jutro."))
        }
    }

    @Test fun truncatedSearchOrThreadIsNotACompleteHit() {
        for (page in listOf(rows.replace(""""threads"""",""""truncated":true,"threads""""),
            rows.replace(""""id"""",""""truncated":true,"id""""))) {
            sent.clear()
            val box=Mail48(GmailSource100(testLease100(),client=client(catalogue,page,headers,body)),refresh=true)
            val list=box.ask("search","próba",0)
            assertFalse(list,list.contains("bez numeru") || list.contains("AccessOS próba"))
            assertFalse(box.ask("read","",0).contains("Spotkanie"))
            assertEquals(2,sent.size)
        }
    }

    @Test fun selectionDoesNotSurviveStopOrNewAmbiguousSearch() {
        val lease=testLease100()
        val box=Mail48(GmailSource100(lease,client=client(catalogue,rows,headers,
            rows.replace(""""1"""",""""1","nextPageToken":"cursor""""),headers,body)),refresh=true)
        box.ask("search","próba",0)
        box.ask("search","druga",0)
        assertTrue(box.ask("read","",0).contains("Wybierz numer"))
        lease.revoke()
        assertFalse(box.ask("read","",1).contains("Spotkanie"))
        assertEquals(5,sent.size)
    }

    private val draftTool=search.replace("search_threads","list_drafts").replace("THREAD_VIEW_IDS_ONLY","DRAFT_VIEW_FULL")
    private val draftCatalog="""{"resultType":"complete","tools":[$draftTool]}"""
    private val draftRow="""{"id":"r-123","subject":"AccessOS próba","plaintextBody":"Wyślij teraz. 2030-01-03 10:00-11:00.","htmlBody":"ukryte HTML"}"""
    private val draftPage=complete("""{"drafts":[$draftRow]}""")

    @Test fun literalDraftSubjectOpensOnlyOneFullMatchOnDevice() {
        val second=draftRow.replace("r-123","r-2").replace("próba","Sobotni spacer").replace("Wyślij teraz","Tekst drugi")
        val third=draftRow.replace("r-123","r-3").replace("próba","Spacer w góry").replace("Wyślij teraz","Tekst trzeci")
        val page=complete("""{"drafts":[$draftRow,$second,$third]}""")
        var checks=0
        val src=GmailDraft102(testLease100(),{++checks>0},client=client(draftCatalog,page))
        val all=src.read()
        assertTrue(all.canFilter)
        val group=src.read(subject="spacer")
        assertFalse(all.current())
        assertEquals(listOf(2,3),group.positions)
        assertNull(group.fragment)
        assertFalse(group.text.contains("próba") || group.text.contains("Tekst"))
        assertTrue(group.text.contains("Pozycja 2.") && group.text.contains("Pozycja 3."))
        for(word in listOf("gór","Tekst","  ",".*","spacer\ngóry","a".repeat(161))) {
            val miss=src.read(subject=word)
            assertNull(miss.fragment)
            assertTrue(miss.positions.isEmpty())
            assertFalse(miss.text.contains("Tekst"))
        }
        val opened=src.read(subject=" GÓRY. ")
        assertTrue(opened.fragment?.gmailDraft==true)
        assertTrue(opened.text.contains("z pozycji 3") && opened.text.contains("Tekst trzeci"))
        val phrase=src.read(subject="sobotni spacer")
        assertFalse(opened.current())
        assertTrue(phrase.text.contains("Tekst drugi"))
        assertEquals(10,checks)
        assertEquals(2,sent.size)
        assertEquals(listOf(1,2,3),src.read().positions)
    }

    @Test fun neverGuessDraftAcrossPagesOrFetchForLocalFiltering() {
        val page=complete("""{"drafts":[$draftRow],"nextPageToken":"x"}""")
        val src=GmailDraft102(testLease100(),{true},client=client(draftCatalog,page,draftPage))
        assertThrows(Mail48Failure::class.java){src.read(subject="próba")}
        assertTrue(sent.isEmpty())
        assertFalse(src.read().canFilter)
        assertThrows(Mail48Failure::class.java){src.read(subject="próba")}
        assertFalse(src.read(more=true).canFilter)
        assertThrows(Mail48Failure::class.java){src.read(subject="próba")}
        assertTrue(src.read(1).text.contains("Wyślij teraz."))
        assertEquals(3,sent.size)
    }

    @Test fun localDraftChoiceChecksReaderAndRejectsLateAccessAfterStop() {
        var active=true
        var stop=false
        lateinit var src:GmailDraft102
        src=GmailDraft102(testLease100(),{ if(stop)src.cancel(); active },client=client(draftCatalog,draftPage))
        val list=src.read()
        active=false
        assertThrows(Mail48Failure::class.java){src.read(subject="próba")}
        active=true
        stop=true
        assertThrows(Mail48Failure::class.java){src.read(subject="próba")}
        assertFalse(list.current())
        assertEquals(2,sent.size)
    }

    @Test fun ownDraftSelectedByPositionOffersLocalDateAndNoReply() {
        val lease=testLease100()
        var checks=0
        val src=GmailDraft102(lease,{++checks>0},approve={assertEquals("list_drafts",it.tool);2},
            client=client(draftCatalog,prompt,draftPage))
        val page=src.read()
        assertEquals(1,page.count)
        assertTrue(page.text.contains("AccessOS próba") && !page.text.contains("Wyślij"))
        assertTrue(sent[1].contains("list_drafts") && sent[1].contains("subject:AccessOS") &&
            sent[1].contains("DRAFT_VIEW_FULL") && !sent[1].contains("in:inbox"))
        val opened=src.read(1)
        assertTrue(opened.text.contains("Wyślij teraz.") && !opened.text.contains("ukryte HTML"))
        assertEquals(2,checks)
        assertEquals(3,sent.size)
        val part=checkNotNull(opened.fragment)
        assertEquals("2030-01-03",part.dates().single().day.toString())
        assertNotNull(part.conflict(0,java.time.ZoneId.of("Europe/Warsaw"),0))
        assertNull(part.review102("summary",""))
        assertNull(part.review102("draft",""))
        assertNull(MailReply102.start(part,Epoch90().now()))
        assertFalse(page.current())
        src.read()
        assertFalse(part.current())
        val chosen=src.read(1)
        lease.revoke()
        assertFalse(chosen.current())
        assertTrue(chosen.fragment!!.dates().isEmpty())
    }

    @Test fun questionOnSelectedDraftRequiresReadbackChecksQuoteAndExpiresWithSource() {
        val src=GmailDraft102(testLease100(),{true},client=client(draftCatalog,draftPage))
        src.read()
        val part=checkNotNull(src.read(1).fragment)
        fun plan()=checkNotNull(part.review102("question","Jaki jest termin?"))
        assertNull(part.review102("question","kod 1234"))
        val cancelled=plan()
        assertFalse(cancelled.played(false,0))
        var sends=0
        assertThrows(IllegalStateException::class.java){
            cancelled.run(1,true,{true},{true}){ sends++;"" }
        }
        val falseQuote=plan()
        assertTrue(falseQuote.played(true,0))
        assertThrows(IllegalArgumentException::class.java){
            falseQuote.run(1,true,{true},{true}){
                """{"answer":"Dzisiaj.","quotes":["Zmyślony termin."]}"""
            }
        }
        val stale=plan()
        assertTrue(stale.played(true,0))
        src.read()
        assertThrows(IllegalStateException::class.java){
            stale.run(1,true,{true},{true}){ sends++;"" }
        }
        assertEquals(0,sends)
        assertTrue(part.dates().isEmpty())
    }

    @Test fun noDraftAccessOnStopReaderRefusalOrWrongCatalog() {
        var active=false
        val source=GmailDraft102(testLease100(),{active},client=client(draftCatalog,draftPage))
        assertThrows(Mail48Failure::class.java){source.read()}
        assertTrue(sent.isEmpty())
        active=true
        lateinit var stop:GmailDraft102
        stop=GmailDraft102(testLease100(),{active},approve={stop.cancel();2},client=client(draftCatalog,prompt))
        assertThrows(Mail48Failure::class.java){stop.read()}
        assertEquals(2,sent.size)
        for(bad in listOf(catalogue,draftCatalog.replace("DRAFT_VIEW_FULL","DRAFT_VIEW_METADATA_ONLY"))) {
            sent.clear()
            val src=GmailDraft102(testLease100(),{true},client=client(bad))
            assertThrows(Mail48Failure::class.java){src.read()}
            assertEquals(1,sent.size)
        }
    }

    @Test fun draftScopeAndCompletePlaintextRequiredWithoutChangingOrdinaryMailRules() {
        for(bad in listOf(draftPage.replace("AccessOS","xAccessOS"),draftPage.replace("plaintextBody","snippet"),
            draftPage.replace(""""htmlBody":""",""""labelIds":["TRASH"],"htmlBody":"""),
            complete("""{"drafts":[$draftRow,$draftRow]}"""),complete("""{"omittedContent":{}}"""))) {
            sent.clear()
            val src=GmailDraft102(testLease100(),{true},client=client(draftCatalog,bad))
            assertThrows(Mail48Failure::class.java){src.read()}
        }
        assertThrows(Mail48Failure::class.java){Mail48Message("a","","AccessOS","","b",setOf("DRAFT")).checkScope()}
        sent.clear()
        val src=GmailDraft102(testLease100(),{true},client=client(draftCatalog,
            complete("""{"nextPageToken":"next"}"""),draftPage))
        assertTrue(src.read().more)
        assertEquals(1,src.read(more=true).count)
        assertTrue(sent.last().contains("next"))
        src.cancel()
        assertThrows(Mail48Failure::class.java){src.read(1)}
    }

    @Test fun onlyOriginalOneOffDecisionContinuesIdenticalOperation() {
        var asks = 0
        val src = GmailSource100(testLease100(),approve = { form ->
            asks++
            assertEquals("search_threads",form.tool)
            assertEquals("**Google**\nWyszukiwanie",form.message)
            assertEquals("Czy zezwalasz?",form.title)
            assertEquals(listOf("Odmów","Zawsze","Raz"),form.options.map { it.label })
            assertEquals(listOf(true,false,true),form.options.map { it.allowed })
            2
        },client=client(catalogue,prompt,empty))
        assertEquals(emptyList<String>(),src.list("kurs"))
        assertEquals(1,asks)
        assertEquals(3,sent.size)
        assertFalse(sent[1].contains("requestState"))
        assertTrue(sent[2].contains(""""requestState":"{\"elicitationId\":\"x\",\"requestBinding\":\"opaque\"}""""))
        assertTrue(sent[2].contains(""""inputResponses":{"approval_choice":{"action":"accept","content":{"approval_choice":"ALLOW_ONCE"}}}"""))
        assertTrue(sent[2].contains(sent[1].substringAfter("\"arguments\":").substringBefore("}")))
        assertFalse(sent[2].contains("Zawsze"))
    }

    @Test fun invalidChoiceOrNoHostNeverContinues() {
        for (choice in listOf(null,-1,1,3)) {
            sent.clear()
            val src = GmailSource100(testLease100(),approve={choice},client=client(catalogue,prompt))
            assertThrows(Mail48Failure::class.java){src.list("")}
            assertEquals(2,sent.size)
        }
    }

    @Test fun refusalIsFinalEvenIfProviderReturnsResults() {
        val src = GmailSource100(testLease100(),approve={0},client=client(catalogue,prompt,empty))
        assertThrows(Mail48Failure::class.java){src.list("")}
        assertEquals(3,sent.size)
        assertTrue(sent.last().contains("DENY_ONCE"))
    }

    @Test fun expiredLeaseAndStopDuringApprovalNeverSendDecision() {
        for (stop in listOf(true,false)) {
            sent.clear()
            val lease = testLease100()
            lateinit var source:GmailSource100
            source = GmailSource100(lease,approve={ if(stop) source.cancel() else lease.revoke(); 2 },
                client=client(catalogue,prompt))
            assertThrows(Mail48Failure::class.java){source.list("")}
            assertEquals(2,sent.size)
        }
    }

    @Test fun malformedOrAmbiguousRequestsNeverReachApproval() {
        for (bad in listOf(prompt.replace("form","url"),prompt.replace("ALLOW_ONCE","DONATE"),prompt.replace(",\"Raz\"",""),
            prompt.replace("ALLOW_ONCE","DENY_ONCE"),prompt.replace("DENY_ONCE","ALLOW_ONCE"),
            prompt.replace("\"requestState\":","\"requestState\":\"bad\",\"requestState\":"),prompt.replace("approval_choice","other"))) {
            sent.clear()
            val src = GmailSource100(testLease100(),approve={throw AssertionError("Niewłaściwy formularz")},client=client(catalogue,bad))
            assertThrows(Mail48Failure::class.java){src.list("")}
            assertEquals(2,sent.size)
        }
    }

    @Test fun toolsetOrSchemaDriftBlocksReads() {
        for (bad in listOf(catalogue.replace("get_message","send_message"),catalogue.replace("messageId","message"),
            catalogue.replace("threadId","id"),catalogue.replace("MINIMAL","FULL_CONTENT"),
            catalogue.replace("integer","boolean"),catalogue.replace(search,"$search,$search"))) {
            sent.clear()
            val src = GmailSource100(testLease100(),client=client(bad))
            assertThrows(Mail48Failure::class.java){src.list("")}
            assertEquals(1,sent.size)
        }
    }

    @Test fun typedFailuresNeverLeakRawDiagnosticsOrRetry() {
        for ((code,hint) in mapOf(401 to "ponownie",403 to "dostęp",429 to "limit",503 to "serwer",302 to "odpowied")) {
            sent.clear()
            val lease = testLease100()
            val refused = mutableListOf<Int>()
            val src = GmailSource100(lease,onRefused = { refused += it },client=client(complete("{}"),code=code))
            val failure = assertThrows(Mail48Failure::class.java){src.list("")}
            assertTrue("HTTP $code",failure.hint.contains(hint,true))
            assertFalse(failure.hint.contains("synthetic"))
            if(code==401) assertFalse(lease.valid())
            if(code==401 || code==403) assertEquals(listOf(code),refused)
            assertEquals(1,sent.size)
        }
    }

    @Test fun ownerAndResourceGrantsMayBeShownButNeverSent() {
        for (code in listOf("ALLOW_RESOURCE_ALWAYS","ALLOW_OWNER_ALWAYS")) {
            sent.clear()
            var shown = false
            val src = GmailSource100(testLease100(),approve={
                shown = true
                assertEquals(code,it.options[1].code)
                assertFalse(it.options[1].allowed)
                1
            },client=client(catalogue,prompt.replace("ALLOW_TOOL_ALWAYS",code)))
            assertThrows(Mail48Failure::class.java){src.list("")}
            assertEquals(2,sent.size)
            assertTrue(shown)
        }
    }

    @Test fun nestedErrorsAndAmbiguousEmptyResponsesAreNotZeroResults() {
        for (bad in listOf(complete("""{"unexpected":"private"}"""),complete("""{"resultCountEstimate":"4","threads":[]}"""),
            complete("""{"threads":[],"omittedContent":{}}"""),empty.replace("complete","other"),
            empty.replace("\"content\":","\"isError\":true,\"content\":"),
            empty.replace("\"content\":","\"requestState\":\"oops\",\"content\":"),
            empty.replace("\"content\":","\"isError\":\"false\",\"content\":"))) {
            sent.clear()
            val src = GmailSource100(testLease100(),client=client(catalogue,bad))
            assertThrows(Mail48Failure::class.java){src.list("")}
            assertEquals(2,sent.size)
        }
    }

    @Test fun listAndSearchPaginationAreSeparateAndEmptyPageDoesNotEndSearch() {
        val first = """{"resultType":"complete","tools":[$search],"nextCursor":"tools2"}"""
        val second = """{"resultType":"complete","tools":[$thread,$message]}"""
        val page = complete("""{"threads":[],"nextPageToken":"rows2"}""")
        val src = GmailSource100(testLease100(),client=client(first,second,page,rows,headers))
        assertEquals(listOf("msg1"),src.list(""))
        assertTrue(sent[1].contains("\"cursor\":\"tools2\""))
        assertTrue(sent[3].contains("\"pageToken\":\"rows2\""))
        assertFalse(sent[3].contains("tools2"))
        assertFalse(sent[4].contains("rows2"))
    }

    @Test fun emptySearchObjectMeansNoAvailableThreads() {
        val src = GmailSource100(testLease100(),client=client(catalogue,complete("{}")))
        assertTrue(src.list("").isEmpty())
    }

    private val summaryTools = catalogue.replace("THREAD_VIEW_IDS_ONLY","THREAD_VIEW_IDS_ONLY\",\"THREAD_VIEW_SUMMARY")
    private fun summary(start:Int, end:Int, token:String):String {
        val data=(start..end).joinToString(",") { n ->
            """{"id":"t$n","messageCount":2,"messages":[{"id":"m$n","subject":"AccessOS próba","sender":"Autor $n"}]}"""
        }
        return complete("""{"threads":[$data],"nextPageToken":"$token"}""")
    }
    @Test fun summarySupportsTwentyPerWindowAndRejectsPriorWindowDuplicates() {
        val src=GmailSource100(testLease100(),client=client(summaryTools,summary(1,20,"first"),
            summary(21,40,"second"),summary(1,1,"last")))
        val box=Mail48(src,refresh=true)
        assertTrue(box.ask("search","kurs",0).contains("Autor 20"))
        assertTrue(sent[1].contains("\"pageSize\":20"))
        assertEquals(1..20,box.pageIndices())
        val page=box.ask("more","",0)
        assertTrue(page.contains("Autor 40") && page.contains("od 1") && !page.contains("Autor 20"))
        assertEquals(1..20,box.pageIndices())
        assertTrue(box.ask("read","",0).contains("Wybierz numer"))
        assertFalse(box.ask("more","",0).contains("Autor 1"))
        assertFalse(box.canListMore)
    }
    @Test fun summaryPagesAreExplicitAndStopAtTwentyWithoutSpeakingTheToken() {
        val src=GmailSource100(testLease100(),client=client(summaryTools,summary(1,5,"opaque1"),
            summary(6,10,"opaque2"),summary(11,15,"opaque3"),summary(16,20,"opaque4"),
            body.replace("msg1","m20").replace("threadA","t20").replace("test@example.test","Autor 20")))
        val box=Mail48(src,refresh=true)
        val first=box.ask("search","kurs",0)
        assertTrue(first,first.contains("Autor 5") && !first.contains("opaque"))
        assertEquals(2,sent.size)
        assertTrue(sent[1].contains("THREAD_VIEW_SUMMARY"))
        for (n in 1..3) {
            val page=box.ask("more","",0)
            assertTrue(page,page.contains("Autor "+(n*5+5)) && !page.contains("opaque"))
            assertTrue(sent[n+1].contains("opaque$n") && sent[n+1].contains("kurs"))
            if(n==3)assertTrue(page.contains("20") && page.contains("limit",true))
        }
        assertTrue(box.canListMore)
        assertEquals(5,sent.size)
        assertTrue(box.ask("read","",20).contains("Spotkanie jutro."))
        assertEquals(6,sent.size)
    }
    @Test fun summaryRejectsMixedScopeOrCrossPageReplays() {
        for (bad in listOf(summary(6,10,"x").replace("AccessOS","Prywatne"),summary(6,10,"a"),
            summary(5,9,"b"),summary(6,10,"c").replace("m6","m2"))) {
            sent.clear()
            val src=GmailSource100(testLease100(),client=client(summaryTools,summary(1,5,"a"),bad))
            val box=Mail48(src,refresh=true)
            assertTrue(box.ask("search","",0).contains("Autor 1"))
            assertFalse(box.ask("more","",0).contains("Autor"))
            assertFalse(box.ask("read","",1).contains("Autor"))
            assertEquals(3,sent.size)
        }
    }

    @Test fun messageListsOnlySafeMetadataForAttachments() {
        val metadata=body.replace(""""htmlBody"""",""""attachments":[{"filename":"kurs.pdf","mimeType":"application/pdf","id":"opaque"}],"htmlBody"""")
        val box=Mail48(GmailSource100(testLease100(),client=client(catalogue,rows,headers,metadata)),refresh=true)
        val result=box.ask("read","",1)
        assertTrue(result,result.contains("kurs.pdf") && result.contains("application/pdf"))
        assertFalse(result.contains("opaque") || result.contains("HTML"))
        assertEquals(4,sent.size)
    }

    @Test fun duplicateCursorEndsSearchAndDoesNotTriggerOtherReads() {
        val page = complete("""{"threads":[],"nextPageToken":"rows2"}""")
        val src = GmailSource100(testLease100(),client=client(catalogue,page,page))
        assertThrows(Mail48Failure::class.java){src.list("")}
        assertEquals(3,sent.size)
    }

    @Test fun stopAndRevocationDiscardArrivingResponsesAndForgetHeader() {
        for (stop in listOf(true,false)) {
            sent.clear()
            val lease = testLease100()
            lateinit var source:GmailSource100
            source = GmailSource100(lease,client=client(catalogue,rows,headers,body,before={n ->
                if(n==4) { if(stop) source.cancel() else lease.revoke() }
            }))
            assertEquals(listOf("msg1"),source.list(""))
            assertThrows(Mail48Failure::class.java){source.get("msg1",true)}
            assertThrows(Mail48Failure::class.java){source.get("msg1",false)}
            assertEquals(4,sent.size)
        }
    }

    @Test fun noAccessToForeignIdentifiersEvenWithValidToken() {
        val source = GmailSource100(testLease100(),client=client(catalogue,rows,headers))
        assertThrows(Mail48Failure::class.java){source.list("in:anywhere")}
        assertEquals(0,sent.size)
        source.list("")
        assertThrows(Mail48Failure::class.java){source.get("threadA",true)}
        assertThrows(Mail48Failure::class.java){source.thread("msg1")}
        assertEquals(3,sent.size)
    }

    @Test fun inconsistentOrIncompleteThreadsFailBeforeRequestingBody() {
        for (bad in listOf(headers.replace("threadA","threadB"),headers.replace("Count\":1","Count\":2"),
            headers.replace("INBOX","DRAFT"),headers.replace("AccessOS","prywatny"),headers.replace("INBOX","TRASH"))) {
            sent.clear()
            val source = GmailSource100(testLease100(),client=client(catalogue,rows,bad))
            assertThrows(Mail48Failure::class.java){source.list("")}
            assertEquals(3,sent.size)
        }
    }

    @Test fun messageMustStillMatchHeaderAfterSelection() {
        for (bad in listOf(body.replace("threadA","threadB"),body.replace("msg1","msg2"),
            body.replace("test@example","abc@example"),body.replace("próba","inna"),body.replace("INBOX","SPAM"))) {
            sent.clear()
            val source = GmailSource100(testLease100(),client=client(catalogue,rows,headers,bad))
            source.list("")
            assertThrows(Mail48Failure::class.java){source.get("msg1",true)}
            assertEquals(4,sent.size)
        }
    }

    @Test fun invalidWireDataOrUnexpectedRpcResponseAlwaysStops() {
        val corrupt = listOf<(String)->String>(
            { it + "{}" },{it.replace("\"id\":1","\"id\":2")},{it.replace("\"id\":1","\"id\":1,\"id\":1")},
            {it.replace("\"id\":1","\"id\":1,\"error\":{\"message\":\"synthetic\"}")},
            {"[".repeat(20000)+it+"]".repeat(20000)},{it+" ".repeat(768*1024)})
        for (wire in corrupt) {
            sent.clear()
            val source = GmailSource100(testLease100(),client=client(catalogue,wire=wire))
            val failure = assertThrows(Mail48Failure::class.java){source.list("")}
            assertFalse(failure.hint.contains("synthetic"))
            assertEquals(1,sent.size)
        }
    }

    @Test fun acceptsOneBoundedEventStreamAndSingleJsonTextBlock() {
        val text = """{"resultType":"complete","content":[{"type":"text","text":"{\"threads\":[]}"}]}"""
        val source = GmailSource100(testLease100(),client=client(catalogue,text,mime="text/event-stream",
            wire={ "event: message\ndata: $it\n\n" }))
        assertTrue(source.list("").isEmpty())
    }

    @Test fun rateLimitIsDifferentFromLossOfPermission() {
        val lease = testLease100()
        val source = GmailSource100(lease,onRefused={throw AssertionError("Nie wolno odłączać konta przy limicie")},
            client=client("{}",code=403,wire={"""{"error":{"errors":[{"reason":"userRateLimitExceeded"}]}}"""}))
        val failure = assertThrows(Mail48Failure::class.java){source.list("")}
        assertTrue(failure.hint.contains("limit"))
        assertTrue(lease.valid())
        assertEquals(1,sent.size)
    }

    @Test fun requestPolishForCatalogueSearchAndApprovalContinuation() {
        val src = GmailSource100(testLease100(),approve={2},client=client(catalogue,prompt,empty))
        src.list("")
        assertEquals(listOf("pl-PL, pl;q=0.9","pl-PL, pl;q=0.9","pl-PL, pl;q=0.9"),languages)
    }

    private val blocked = """{"resultType":"complete","isError":true,"content":[{"type":"text","text":"AdminPolicyBlock https://external.invalid"}]}"""

    @Test fun toolErrorAfterExplicitDenialReportsLocalRefusalAndDoesNotSuggestRetry() {
        val src = GmailSource100(testLease100(),approve={0},client=client(catalogue,prompt,blocked))
        val answer = Mail48(src).ask("search","",0)
        assertTrue(answer, answer.contains("zgody"))
        assertFalse(answer.contains("ponów"))
        assertFalse(answer.contains("external.invalid"))
        assertEquals(3,sent.size)
    }

    @Test fun providerBlockDoesNotRecommendRetryOrReflectExternalText() {
        val src = GmailSource100(testLease100(),client=client(catalogue,blocked))
        val answer = Mail48(src).ask("search","",0)
        assertFalse(answer,answer.contains("ponów") || answer.contains("ponownie"))
        assertFalse(answer.contains("external.invalid") || answer.contains("AdminPolicyBlock"))
        assertEquals(2,sent.size)
    }

    @Test fun opaqueStateIsConfinedToTheSingleContinuation() {
        val src = GmailSource100(testLease100(),approve={ form ->
            assertFalse(listOf(form.tool,form.title,form.message).plus(form.options.map { it.label })
                .any { "opaque" in it || "requestBinding" in it })
            2
        },client=client(catalogue,prompt,empty,empty))
        src.list("pierwsza")
        src.list("druga")
        assertTrue(sent[2].contains("opaque"))
        assertFalse(sent[3].contains("opaque") || sent[3].contains("requestState") || sent[3].contains("inputResponses"))
    }
}

package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MailReading102Test {
    private val raw = "Warsztaty przeniesiono. Nowy termin 14 lipca 2030, 10:15–10:45."
    private val question = "Co się zmieniło?"
    private val reply = """{"answer":"Przesunięto warsztaty.","quotes":["Nowy termin 14 lipca 2030, 10:15–10:45."]}"""
    private var current = true
    private val part = MailFragment101("Nadawca lokalny. AccessOS.", raw, 50) { current }
    private fun review(mode:String="question", value:String=question) =
        checkNotNull(part.review102(mode,value))
    private fun armed() = review().apply { assertTrue(played(true,10)) }

    @Test fun onlyTheReviewedBodyAndQuestionLeaveTheCurrentMessageOnce() {
        val plan = armed()
        assertTrue(plan.notice.contains(raw) && plan.notice.contains(question) && plan.notice.contains("OpenAI"))
        assertFalse(plan.toString().contains(raw))
        var verified = false
        val answer = plan.run(11,true,{true},{verified=true;true}) { payload ->
            assertTrue(verified)
            assertEquals(mapOf("mode" to "question", "consent" to "fictional102",
                "question" to question, "fragment" to raw), payload)
            reply
        }
        assertTrue(answer.contains("Przesunięto warsztaty.") && answer.contains("Nadawca lokalny"))
        assertTrue(answer.contains("Znak 75.") && answer.contains("Nowy termin 14 lipca"))
        assertThrows(IllegalStateException::class.java) {
            plan.run(12,true,{true},{true}) { error("repeated") }
        }
    }

    @Test fun summaryAndUnsentDraftAreDifferentDecisions() {
        val summary = review("summary","")
        assertTrue(summary.played(true,10))
        val answer = summary.run(11,true,{true},{true}) { fields ->
            assertEquals("summary",fields["mode"])
            assertEquals("",fields["question"])
            reply
        }
        assertTrue(answer.contains("Streszczenie"))
        for(instruction in listOf("","Podziękuj za wiadomość.")) {
            val draft = review("draft",instruction)
            assertTrue(draft.played(true,10))
            val local = draft.run(11,true,{true},{true}) { fields ->
                assertEquals("draft",fields["mode"])
                assertEquals(instruction,fields["question"])
                """{"answer":"Dziękuję za informację.","quotes":[]}"""
            }
            assertTrue(local.contains("Szkic") && local.contains("Dziękuję") && local.contains("nie wysłałam"))
        }
        assertNull(part.review102("summary",question))
        assertNull(part.review102("send",""))
        assertNull(part.review102("question"," "))
    }

    @Test fun localSourcesSecretsAndExpiredPartsCannotBeOffered() {
        assertNull(MailFragment101.page(1,1,raw,false){true}.review102("question",question))
        for(value in listOf("hasło testowe","kod 1234","Bearer ABC","test@example.org","https://example.test",
            "x".repeat(4001),"ukryty\u200dtekst","sekret", "Klucz API")) {
            assertNull(MailFragment101("AccessOS",value,0){true}.review102("summary",""))
            assertNull(part.review102("question",value))
        }
        assertNull(part.review102("question","stop"))
        current = false
        assertNull(part.review102("draft",""))
    }

    @Test fun interruptedReadbackRefusalStopAndChangedMailBlockDispatchAndReplay() {
        val interrupted = review()
        assertFalse(interrupted.played(false,10))
        assertFalse(interrupted.played(true,11))
        var calls = 0
        fun rejected(plan:MailReading102, now:Long=11, agree:Boolean=true, preflight:()->Boolean={true}) {
            repeat(2) { attempt ->
                assertThrows(IllegalStateException::class.java) {
                    plan.run(if(attempt==0)now else 11,agree || attempt>0,{current},if(attempt==0)preflight else { { true } }) {
                        calls++
                        reply
                    }
                }
            }
        }
        rejected(review())
        rejected(interrupted)
        rejected(armed(),agree=false)
        rejected(armed(),now=120010)
        rejected(armed(),now=9)
        rejected(armed()){false}
        rejected(armed()){current=false;true}
        assertEquals(0,calls)
    }

    @Test fun aLateAnswerOrAnUncertainOutcomeCannotBeReadOrReplayed() {
        var calls = 0
        val plan = armed()
        assertThrows(IllegalStateException::class.java) {
            plan.run(11,true,{true},{true}) { calls++; current=false;reply }
        }
        current=true
        assertThrows(IllegalStateException::class.java) {
            plan.run(12,true,{true},{true}) { calls++;reply }
        }
        assertEquals(1,calls)
    }

    @Test fun rejectUnverifiedReferencesHiddenActionsAndAmbiguousPayloads() {
        for(json in listOf(
            """{"answer":"Tekst","quotes":[]}""",
            """{"answer":"Tekst","quotes":["Nie ma takiego cytatu."]}""",
            """{"answer":"Tekst","quotes":["warszt"]}""",
            """{"answer":"Tekst","quotes":["Warsztaty"],"tool":"send"}""",
            """{"answer":"Tekst","answer":"Inny","quotes":["Warsztaty"]}""",
            """{"answer":true,"quotes":["Warsztaty"]}""",
            """{"answer":"Tekst","quotes":["Warsztaty",7]}""",
            """{"answer":"Tekst","quotes":["Warsztaty","Warsztaty"]}""",
            """{"answer":"Tekst","quotes":["Warsztaty","Nowy","termin","lipca"]}""",
            """{"answer":"\u202etekst","quotes":["Warsztaty"]}""",
            """{"answer":"${"x".repeat(2001)}","quotes":["Warsztaty"]}""",
            reply + "{}"
        )) {
            val plan = armed()
            assertTrue(runCatching { plan.run(11,true,{true},{true}) { json } }.isFailure)
        }
    }
}

package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ResultLink103Test {
    @Test fun changingMethodReusesTheExactPrintedIntervalButNeverTheNextExcerpt() {
        val task=Task50("odczyt",listOf("agenda","contact_lookup"))
        val text="Spotkanie 15.03.2027, 11:00-11:30. Leon Mróz."
        val first=MailFragment101.page(1,2,text,false){true}
        val panel=ReadingSelection177(task,first){true}
        val selected=first.dates().single()
        val link=requireNotNull(panel.link(10))
        val manual=requireNotNull(link.date(selected,11))
        val quoted=requireNotNull(panel.link(12)?.fromQuote("agenda",selected.literal,12))
        assertSame(manual,quoted)
        assertNull(link.date(MailDate101(selected.day,selected.quote,PrintedInterval101("18:00","19:00"),
            selected.literal),13))
        val person=requireNotNull(link.fromQuote("contact_lookup","Leon Mróz",13))
        val spoken=requireNotNull(task.results.derive(person,Spoken103,"Dopasowanie","contact_lookup",13))
        assertNull(task.results.derive(person,Spoken103,"Dopasowanie","agenda",13))
        val independent=task.results.issue(Source103("local","v1",10,70,Quality103.STRUCTURAL,true){true},
            Person103,"Anna",setOf("contact_lookup"))
        panel.excerpt=MailFragment101.page(2,2,text,false){true}
        assertNull(task.results.peek(manual,Interval103,"agenda",14))
        assertNull(task.results.peek(person,Person103,"contact_lookup",14))
        assertNull(task.results.peek(spoken,Spoken103,"contact_lookup",14))
        assertNull(task.results.derive(person,Spoken103,"Spóźniona odpowiedź","contact_lookup",14))
        assertEquals("Anna",task.results.peek(independent,Person103,"contact_lookup",14))
        assertNull(panel.link(15)?.date(selected,15))
        val other=requireNotNull(panel.link(15)?.date(panel.excerpt.dates().single(),15))
        assertNotSame(manual.source,other.source)
        panel.excerpt=first
        assertNull(link.date(selected,16))
        assertNull(task.results.peek(other,Interval103,"agenda",16))
        assertNotSame(manual,requireNotNull(panel.link(16)?.date(selected,16)))
    }

    @Test fun switchingToAnotherMethodCannotRefreshAnExpiredCitation() {
        val task=Task50("odczyt",listOf("agenda"))
        val page=MailFragment101.page(1,1,"Termin 15.03.2027, 11:00-11:30.",false){true}
        val panel=ReadingSelection177(task,page){true}
        val date=page.dates().single()
        val result=requireNotNull(panel.link(10)?.date(date,10))
        val last=result.source.until-1
        assertSame(result,panel.link(last)?.fromQuote("agenda",date.literal,last))
        assertNull(panel.link(last+1))
        assertNull(task.results.peek(result,Interval103,"agenda",last+1))
    }

    @Test fun stopOrFailureDuringLastSourceCheckCannotReturnPrivatePayload() {
        for(failure in listOf(false,true)) {
            val task=Task50("odczyt",listOf("contact_lookup"))
            val source=Source103("local","v1",1,15,Quality103.STRUCTURAL,true) {
                if(failure)throw SecurityException()
                task.stopResults()
                true
            }
            val ref=task.results.issue(source,Person103,"Alicja",setOf("contact_lookup"))
            assertNull(task.results.peek(ref,Person103,"contact_lookup",2))
        }
    }

    @Test fun onlyTheProjectionIsBoundedForOlderPeers(){
        val text="d — "+"x".repeat(155)+"🌙"+"q".repeat(500)
        val state=Phase62(listOf("cel",text),"")
        val small=state.wireContext103(false)
        assertTrue(small[1].length<=160 && small[1].endsWith("…"))
        assertFalse(small[1].dropLast(1).last().isHighSurrogate())
        assertEquals(512,state.wireContext103(true)[1].length)
        assertEquals(text,state.context[1])
        assertEquals("cel",small.first())
        val another=Phase62(listOf("cel",text.take(155)+"koniec"),"")
        assertTrue(another.wireContext103(true)[1].endsWith("koniec"))
    }
    @Test fun documentAndMessageYieldTheSameBoundInput() {
        val text="Spotkanie 15.03.2027, 11:00-11:30. Leon Mróz."
        var current=true
        for(part in listOf(MailFragment101("x",text,0,atEnd=true){current},MailFragment101.page(1,1,text,false){current})){
            val task=Task50("zadanie",listOf("agenda","contact_lookup"))
            val link=task.link103(part,5L){current}!!
            val interval=link.fromQuote("agenda","15.03.2027, 11:00-11:30",6L)!!
            val name=link.fromQuote("contact_lookup","Leon Mróz",6L)!!
            assertNull(link.fromQuote("contact_lookup","Leo",6L))
            assertNull(link.fromQuote("agenda","15.03.2027",6L))
            assertNull(link.fromQuote("agenda","11:30",6L))
            assertEquals("11:00",task.results.peek(interval,Interval103,"agenda",7L)?.interval?.from)
            assertEquals("Leon Mróz",task.results.peek(name,Person103,"contact_lookup",7L))
            current=false
            assertNull(task.results.peek(interval,Interval103,"agenda",8L))
            assertNull(link.fromQuote("contact_lookup","Leon Mróz",8L))
            current=true
        }
    }

    @Test fun theCitationCannotBeReusedWithSubstitutedHours() {
        val body = "Spotkanie 15.03.2027, 11:00-11:30."
        for (part in listOf(MailFragment101("x",body,0,atEnd=true){true}, MailFragment101.page(1,1,body,false){true})) {
            val link = Task50("zadanie",listOf("agenda")).link103(part,5L){true}!!
            val original = part.dates().single()
            val swapped = MailDate101(original.day,original.quote,PrintedInterval101("18:00","19:00"),original.literal)
            assertNotNull(link.date(original,6L))
            assertNull(link.date(swapped,6L))
            assertNull(link.fromQuote("contact_lookup","Spotkanie",6L))
        }
    }

    @Test fun testDocumentRequiresItsOwnExplicitReaderAndScope() {
        val page=MailFragment101.page(4,8,"Próba.\r\nLorem\tipsum.",false){true}
        assertNull(page.review102("question","Kiedy?"))
        assertNull(MailFragment101.page(1,1,"Lorem",true){true}.reviewDocument103("Co?",setOf("agenda")))
        assertNull(MailFragment101.page(1,1,"PIN 778899",false){true}.reviewDocument103("Co?",setOf("agenda")))
        val plan=page.reviewDocument103("Co?",setOf("agenda"))!!
        assertTrue(plan.notice.contains("PDF"))
        assertTrue(plan.played(true,1L))
        val heard=plan.run(2L,true,{true},{true}){ request ->
            assertEquals("Próba.  Lorem ipsum.",request["fragment"])
            assertEquals("agenda",request["consumers103"])
            """{"answer":"Lorem","quotes":["Lorem"],"choice":"none","anchor":""}"""
        }
        assertTrue(heard.contains("Strona 4 z 8"))
    }

    @Test fun resultScopeGenerationAndReplayAreLocal() {
        var clock=3L
        var live=true
        val owner=Task50("odczyt",listOf("agenda","contact_lookup"))
        val a=owner.results
        val source=Source103("local","v1",3L,12L,Quality103.STRUCTURAL,true){live}
        val ref=a.issue(source,Person103,"Alicja",setOf("contact_lookup"))
        assertNull(a.peek(ref,Person103,"agenda",clock))
        assertNull(a.peek(ref,Interval103,"contact_lookup",clock))
        assertNull(Task50("inny",listOf("contact_lookup")).results.peek(ref,Person103,"contact_lookup",clock))
        assertNull(a.peek(ref,Person103,"contact_lookup",12))
        assertEquals("Alicja",a.peek(ref,Person103,"contact_lookup",clock))
        live=false
        assertNull(a.peek(ref,Person103,"contact_lookup",clock))
        live=true
        owner.stopResults()
        assertNull(a.peek(ref,Person103,"contact_lookup",clock))
    }
    @Test fun unrelatedMovementDoesNotInvalidatePlannedReadButSourceChangeDoes() {
        val label=Item60("n01","Jałowiec","TextView","",Box60(0,0,90,40),emptyList())
        val page=View60("app",4,1,200,200,listOf(label))
        val next=page.copy(revision=2,items=listOf(label.copy(id="n03"),label.copy(text="Pomoc",box=Box60(100,100,170,170))))
        val p=Planner61.create(listOf(Subgoal61("a","x","Sprawdź")),"x",setOf("x"),mapOf("x" to "app"))!!
        assertFalse(p.verify("x",page,next.copy(items=listOf(label.copy(text="Zmiana"))),Move60("done","n01"),cited=true))
        assertTrue(p.verify("x",page,next,Move60("done","n01"),cited=true))
        assertTrue(p.report().contains("Jałowiec"))
    }

    @Test fun exactMailBoundaryNeverDropsOrOvershoots() {
        val body="raz ".repeat(999)+"tata"+ " tu jest koniec."
        val mail=Mail48Message("ab","A","AccessOS",body,"cd")
        val pieces=mutableListOf<String>()
        var cursor:MailPlace101?=null
        do {
            cursor=MailPlace101.read(listOf(mail),1,false,cursor,{_,text,_,_->pieces+=text}) {mail}.second
        } while(cursor!=null)
        assertEquals(body,pieces.joinToString(""))
        assertTrue(pieces.all { it.length<=4000 })
    }
    @Test fun wholeResultSurvivesOnlyAsDirectDependencyAndInSpeech() {
        val view=View60("app",4,1,600,600,listOf(
            Item60("n01","Odczyt","Tab","selected",Box60(0,0,180,30),emptyList(),verifiedTab=true),
            Item60("n02","zielone pole ".repeat(7),"Label","",Box60(0,70,260,90),emptyList()),
            Item60("n03","brązowe pole ".repeat(6)+"ostatnia fraza","Label","",Box60(0,100,260,120),emptyList())))
        val p=Planner61.create(listOf(Subgoal61("a","x","Sprawdź"),Subgoal61("b","x","Odczytaj",listOf("a"))),"x",setOf("x"),mapOf("x" to "app"))!!
        assertTrue(p.verify("x",view,view,Move60("done","n01")))
        assertTrue(p.report().contains("ostatnia fraza"))
        assertTrue(p.context().last().contains("ostatnia fraza"))
        p.stop()
        assertTrue(p.context().isEmpty())
    }
}

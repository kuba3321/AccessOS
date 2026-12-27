package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Corrections179Test {
    private val state=Corrections179()

    @Test fun preflightAlsoChecksTheFirstUtteranceWithoutLosingOrdinaryValues() {
        for (text in listOf("P I N 1234", "Użyj 987654", "pass word")) {
            assertFalse(text,state.safeBeforeOperator(null,text))
            assertFalse(text,state.safeBeforeOperator("new",text))
        }
        for (text in listOf("Pauza","Wznów","Cofnij dostęp","Status","W 2026 roku","O 15:30","Dodaj 1250 zł")) {
            assertTrue(text,state.safeBeforeOperator("new",text))
        }
    }

    @Test fun aVoiceControlTurnIsNotASavedGoalOrApproval() {
        assertTrue(state.record("app","Pokaż wynik"))
        for(text in listOf("Potwierdzam.","Zgoda","Cofnij zgodę")) {
            assertTrue(text,state.safeBeforeOperator("app",text))
            assertFalse(text,state.record("app",text))
            assertFalse(text,state.safeBeforeOperator("app","$text P I N 5789"))
            assertFalse(text,state.safeBeforeOperator("app","$text 778899"))
        }
        assertEquals(listOf("Pokaż wynik"),state.history("app"))
    }

    @Test fun latestCompleteCorrectionAndHistoryBelongOnlyToTheExactSubgoal() {
        assertTrue(state.record("one","Odczytaj lewą stronę"))
        assertTrue(state.record("two","Sprawdź tytuł"))
        assertTrue(state.record("one","Jednak prawą stronę"))
        assertEquals("Jednak prawą stronę",state.current("one"))
        assertEquals(listOf("Odczytaj lewą stronę","Jednak prawą stronę"),state.history("one"))
        assertEquals("Sprawdź tytuł",state.current("two"))
        assertEquals(listOf("Sprawdź tytuł"),state.history("two"))
        for(key in listOf(null,"","ONE","missing")) {
            assertEquals("",state.current(key))
            assertTrue(state.history(key).isEmpty())
        }
    }

    @Test fun sixAcceptedTurnsAreGlobalAndNeverEvictedOnOverflow() {
        repeat(6) { index -> assertTrue(state.record(if(index%2==0)"a" else "b","Odczytaj nazwę")) }
        assertFalse(state.record("a","Odczytaj inną nazwę"))
        assertFalse(state.record("c","Sprawdź wynik"))
        assertEquals(List(3) { "Odczytaj nazwę" },state.history("a"))
        assertEquals(List(3) { "Odczytaj nazwę" },state.history("b"))
        assertEquals("",state.current("c"))
        state.clear()
        assertTrue(state.history("a").isEmpty())
        assertEquals("",state.current("b"))
        assertTrue(state.record("c","Sprawdź wynik"))
    }

    @Test fun invalidInputNeverReplacesThePreviousCorrectionOrUsesASlot() {
        val full="Odczytaj ".repeat(14)+"nagłówek."
        assertEquals(135,full.length)
        assertTrue(state.record("a",full))
        for(key in listOf(""," ","a\nb"))assertFalse(state.record(key,"Odczytaj nazwę"))
        for(text in listOf("","   ",full+"!","A\nB","A\u007fB","A\u200bB","A\u2028B","PIN 1234",
            "Hasło","Kod SMS","Korekta użytkownika: odczytaj wynik"))
            assertFalse(state.record("a",text))
        assertEquals(full,state.current("a"))
        assertEquals(listOf(full),state.history("a"))
        repeat(5) { assertTrue(state.record("b","Odczytaj nagłówek")) }
    }

    @Test fun splitSecretsAreRejectedWithinAKeyAndReturnedHistoryIsDetached() {
        assertTrue(state.record("a","pass"))
        assertTrue(state.record("b","Odczytaj nazwę"))
        assertFalse(state.safeBeforeOperator("a","word"))
        assertTrue(state.safeBeforeOperator("a","Inna prośba"))
        assertEquals(1,state.history("a").size)
        assertFalse(state.record("a","word"))
        assertTrue(state.record("a","Odczytaj wynik"))
        val snapshot=state.history("a")
        if(snapshot is MutableList<*>)runCatching { snapshot.clear() }
        assertEquals(listOf("pass","Odczytaj wynik"),state.history("a"))
        assertTrue(state.record("c","12"))
        assertFalse(state.safeBeforeOperator("c","34"))
        assertFalse(state.record("c","34"))
        assertEquals("12",state.current("c"))
    }
}

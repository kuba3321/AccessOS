package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class Editor101Test {
    private val text = "Zdanie do pustego pola. ".repeat(120).take(2001).trimEnd()

    @Test fun resolvesOnlyALiteralCompleteQuotedFragment() {
        val exact = ("Piszę spokojnie. ".repeat(150)).take(1800).trimEnd()
        val goal = "Wprowadź tekst „$exact” i zakończ"
        val start = goal.indexOf('„') + 1
        assertNull(Fields63.fragment101(goal, start, start + exact.length - 1))
        assertEquals(exact, Fields63.fragment101(goal, start, start + exact.length))
        assertFalse(Fields63.safeValue(exact))
        assertNull(Fields63.fragment101(text + "Dodatkowe zdanie.", 0, text.length + 2))
    }

    @Test fun forbidsLoginDataAnywhereInAProposedFragment() {
        for (blocked in listOf("hasło", "PIN", "numer konta", "A  B", "1234", "A\u202eB", "test@example.com")) {
            val phrase = "Zwykły tekst. ".repeat(30) + blocked
            assertNull(blocked, Fields63.fragment101(phrase, 0, phrase.length))
        }
    }

    @Test fun exactValueAndOriginalFieldAreRequiredForTheFullTwoThousandCharacters() {
        val full = "Zwykły opis. ".repeat(200).take(1999) + "a"
        assertEquals(2000,full.length)
        assertEquals(full,Fields63.fragment101(full,0,full.length))
        val field = Item60("n01","Opis","EditText","editable",Box60(20,30,160,80),listOf("set_text"),
            editable=true,emptyEditor=true,editorHint="Opis")
        val before = View60("org.lab",3,1,200,300,listOf(field))
        val move = Move60("set_text",field.id,full)
        val after = before.copy(revision=2,items=listOf(field.copy(emptyEditor=false,editorText=full)))
        assertFalse(HandsPolicy60.permits(before,before,move))
        assertTrue(HandsPolicy60.permits(before,before,move,extendedEditor=true))
        assertFalse(HandsPolicy60.permits(before,before.copy(revision=2),move,extendedEditor=true))
        assertFalse(Guard60.applied(before,after,move))
        assertTrue(Guard60.applied(before,after,move,extendedEditor=true))
        assertFalse(Guard60.applied(before,after.copy(items=listOf(after.items.single().copy(editorText=full.dropLast(1)))),
            move,extendedEditor=true))
        assertFalse(Guard60.applied(before,after.copy(window=4),move,extendedEditor=true))
    }

    @Test fun finalAudibleClipMustCompleteBeforeConsentAndStopInvalidatesCallbacks() {
        class FakeVoice : Voice {
            val clips = mutableListOf<String>()
            lateinit var started: () -> Unit
            lateinit var completion: (Boolean) -> Unit
            override fun say(text: String, speed: Float, started: () -> Unit, done: (Boolean) -> Unit) {
                clips += text
                this.started = started
                completion = done
            }
            override fun stop() = Unit
        }
        val voice=FakeVoice()
        var current=true
        val result=mutableListOf<Boolean>()
        playField101(listOf("Pierwsza część","Ostatnia część"),voice,{current},result::add)
        voice.started()
        voice.completion(true)
        assertEquals(listOf("Pierwsza część","Ostatnia część"),voice.clips)
        assertTrue(result.isEmpty())
        val late=voice.completion
        current=false
        late(true)
        assertTrue(result.isEmpty())
        current=true
        playField101(listOf("Właściwy fragment"),voice,{current},result::add)
        voice.completion(true)
        assertEquals(listOf(false),result)
        playField101(listOf("Właściwy fragment"),voice,{current},result::add)
        voice.started()
        voice.completion(true)
        voice.completion(true)
        assertEquals(listOf(false,true),result)
    }
}

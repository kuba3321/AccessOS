package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PublicNumbers149Test {
    private val label = Item60("n01","Trasa","TextView","",Box60(10,10,200,45),emptyList())
    private val other = label.copy(id="n02",text="Legenda",box=Box60(10,100,200,140))
    private fun screen(item:Item60) = View60("pkg",5,0,400,700,listOf(item,other))

    @Test fun ordinaryDatesAndShortValuesStayAvailable() {
        for (text in listOf("Pomiar 2026-01-02","Trasa 123,45 km","15:03:21","Cena 12345 zł")) {
            val view = screen(label.copy(text=text))
            assertTrue(text,Guard60.safe(view))
            assertTrue(text,Mask62.allowed(view))
            assertEquals(text,view.items,Disclosure62.exposed(view))
        }
    }

    @Test fun publicQuantityIsVisibleWithoutChangingTheVoiceOrActionFilter() {
        for (text in listOf("Odległość: 1234567 km","Cena 123\u202f456,78 zł","123456 kg",
                "Wykres: 234567","Y axis 12345678","123 456 m/s")) {
            val item = label.copy(text=text,state="parent=n03")
            val view = screen(item)
            assertFalse(text,Mask62.forbiddenObservation(text,item.state))
            assertTrue(text,Guard60.safe(view))
            assertTrue(text,Mask62.clear(view,item.box))
            assertEquals(text,view.items,Disclosure62.exposed(view))
            assertTrue(text,Guard60.privateText(text))
            assertTrue(text,VoicePrivacy96.secret(text))
        }
    }

    @Test fun bareNumberIsMaskedAlongWithItsEchoButOtherContentSurvives() {
        for (text in listOf("123456","123 456","12345678")) {
            val item = label.copy(text=text)
            val echo = item.copy(id="n03",text="$text kg",box=Box60(10,175,200,210))
            val view = screen(item).copy(items=listOf(item,other,echo))
            assertFalse(text,Mask62.forbiddenObservation(text))
            assertTrue(text,PublicNumbers149.restricted(text))
            assertTrue(text,Guard60.safe(view))
            assertTrue(text,Mask62.clear(view,other.box))
            assertFalse(text,Mask62.clear(view,item.box))
            assertFalse(text,Mask62.clear(view,echo.box))
            assertEquals(text,listOf(other),Disclosure62.exposed(view))
            assertNull(text,ScreenReading60.capture(view,item.id))
        }
    }

    @Test fun unitsNeverOverrideCredentialsIdentifiersOrOtherSensitiveContext() {
        for (text in listOf("PIN 123456 km","OTP 123 456 kg","Hasło\n123456 km","Login 123456 zł",
                "Kod • 1234567 km","PESEL 12345678901 kg","ID: 123456 kg","Token 123456 km",
                "123-456 km","1 2 3 4 5 6 km","123456789 kg","1234567890123456 zł",
                "123456 km 654321","123456\u200b km","123\u200b456kg","123456 kg\nKod SMS","123456 123456 kg")) {
            val view = screen(label.copy(text=text))
            assertTrue(text,Mask62.forbiddenObservation(text))
            assertFalse(text,Guard60.safe(view))
            assertNull(text,Mask62.plan(view))
        }
        assertFalse(Guard60.safe(screen(label.copy(text="123456",state="OTP"))))
        assertFalse(Guard60.safe(screen(label.copy(text="123456 kg",editable=true))))
        assertFalse(Guard60.safe(screen(label.copy(text="123456 kg",ops=listOf("click")))))
        assertFalse(Guard60.safe(screen(label.copy(text="123456 kg",state="654321"))))
        assertTrue(Mask62.forbiddenObservation("123456","kg"))
        for (marker in listOf("PIN","Wpisz kod","PESEL","Numer karty","Telefon","Moje konto")) {
            val view = screen(label).copy(items=listOf(label.copy(text="123456 kg"),other.copy(text=marker)))
            assertFalse(marker,Guard60.safe(view))
            assertNull(marker,Mask62.plan(view))
        }
    }
}

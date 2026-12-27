package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class LabelSpeech105Test {
    private fun spoken(label:String) = Guard60.spoken(Item60("n01", label,"View","", Box60(3,4,50,80),emptyList()))
    @Test fun neverTurnMeasuredDecimalsIntoThousandsOrLoseTrailingZeros() {
        val label="14\nSi\nSilicon\nMetalloid • Solid\n28.085 u"
        assertEquals("14. Duże es, małe i. Silicon. Metalloid • Solid. 28 kropka zero osiem pięć, jednostka u",spoken(label))
        assertEquals("Masa. minus 2 przecinek pięć zero, jednostka kg",spoken("Masa\n−2,50 kg"))
        assertEquals("1 kropka zero zero dwa, jednostka m",spoken("1.002 m"))
        assertEquals("Duże wu. Moc. 7 kropka dziewięć, jednostka W",spoken("W\nMoc\n7.9 W"))
    }
    @Test fun doNotRewriteOrdinaryStringsDatesOrPayloads() {
        for(label in listOf("Si","Si\nabc","25.12.2026","17:00","x\n1.2.3 MB","12.299 PLN","12 kg","12 maja","14 marca","tekst 1.003 m","3.45 kg lub 9","https://example.org/2.5","90.07"))assertEquals(label,spoken(label))
    }
}

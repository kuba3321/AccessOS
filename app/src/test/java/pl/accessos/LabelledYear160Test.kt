package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class LabelledYear160Test {
    private val label=Item60("n01","Rok 2026","TextView","heading",Box60(8,10,240,60),emptyList())
    private val view=View60("org.example.canvas",2,3,400,300,listOf(label))

    @Test fun onlyHybridAcceptsAnEntireLabelledCalendarYearAsAReading() {
        for(text in listOf("Rok 1900","YEAR:2099","Styczeń 2023","września: 2020","December 2026")) {
            assertTrue(text,PublicNumbers149.labelledYear160(text))
            assertEquals(text,PublicNumbers149.Kind.ORDINARY,PublicNumbers149.windowKind157(text,false))
            assertEquals(text,PublicNumbers149.Kind.QUANTITY,PublicNumbers149.windowKind157(text,true))
            assertTrue(text,PublicNumbers149.qualifiedMeasure157(text))
            assertTrue(text,PrivacyText157.safe(text))
            assertEquals(text,Ocr105.hybridCaption158(view,text))
            assertNull(text,Ocr105.caption(text))
        }
    }

    @Test fun aBareNumberOrPartialLabelCannotBorrowCalendarContext() {
        for(text in listOf("2026","Rok 1899","Year 2100","Jan 2004","Rok2026","Rok 20 26",
            "Rok 2026 99","Rok 2026.","Rok 20260","Rok\n2026","Rok 20\u200B26",
            "Kod rok 2026","Rok urodzenia 2001","June 2001 PIN","ID: 2026")) {
            assertFalse(text,PublicNumbers149.labelledYear160(text))
            assertFalse(text,PublicNumbers149.qualifiedMeasure157(text))
        }
        assertNull(Ocr105.hybridCaption158(view,"2026"))
        assertFalse(PrivacyText157.safe("2026"))
    }

    @Test fun yearRemainsPassiveAndSubjectToNeighboringPrivacyVetoes() {
        assertTrue(ImageGate104.public149(view,true))
        for(node in listOf(label.copy(ops=listOf("click")),label.copy(state="masked"),label.copy(state="editable")))
            assertFalse(ImageGate104.public149(view.copy(items=listOf(node)),true))
        for(marker in listOf("Data urodzenia","DOB","PIN","Kod SMS","Hasło","ID")) {
            val page=view.copy(items=listOf(label,label.copy(id="n02",text=marker,box=Box60(8,85,200,155))))
            assertFalse(marker,ImageGate104.public149(page,true))
            assertFalse(marker,PrivacyText157.safe(marker+"\n"+label.text))
            assertNull(marker,Ocr105.hybridCaption158(page,label.text))
        }
    }
}

package pl.accessos

import org.junit.Assert.*
import org.junit.Test

/** The accessibility tree must stand on its own even if OCR sees no text. */
class HybridYear160Test {
    private val month = Item60("n01","Maj 2026","TextView","heading",Box60(8,10,290,50),emptyList())
    private val value = Item60("n02","18 °C","TextView","",Box60(8,60,290,100),emptyList())
    private val note = Item60("n03","35%","TextView","",Box60(8,110,290,150),emptyList())
    private fun allowed(vararg nodes:Item60) = ImageGate104.public149(
        View60("org.example.weather",2,3,320,200,nodes.toList()),hybrid149=true)

    @Test fun wholeMonthIsPublicOnlyOnAPassiveNonPersonalPage() {
        assertTrue(allowed(month,value,note))
        assertFalse(allowed(month.copy(ops=listOf("click")),value,note))
        for (marker in listOf("Data urodzenia","Nazwisko","ID")) {
            val context = note.copy(text=marker)
            assertFalse(marker,allowed(month,value,context))
            assertFalse(marker,allowed(context,value,month))
        }
    }

    @Test fun fourPassiveDigitsBesideAnIdentifierNeedNoEditorOrOcrToBeBlocked() {
        for (marker in listOf("Data urodzenia","ID")) {
            val context = note.copy(text=marker)
            for (digits in listOf("2026","1234")) {
                val number = value.copy(text=digits)
                assertFalse(marker,allowed(context,number))
                assertFalse(marker,allowed(number,context))
            }
        }
    }

    @Test fun aMonthHeadingNeverMakesFourDigitsInAFieldPublic() {
        for (digits in listOf("2026","1234")) {
            val node = value.copy(text=digits)
            for (field in listOf(node.copy(role="EditText"),node.copy(editable=true),
                node.copy(editorText=digits),node.copy(state="editable focused"),
                node.copy(ops=listOf("set_text")),node.copy(state="masked"))) {
                assertFalse(allowed(month,field,note))
            }
        }
    }
}

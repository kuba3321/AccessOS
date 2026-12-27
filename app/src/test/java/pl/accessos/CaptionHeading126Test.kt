package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class CaptionHeading126Test {
    private val title = Item60("n01","Górskie szlaki","TextView","heading",Box60(20,20,480,70),emptyList())
    private val image = Item60("n02","","ImageView","",Box60(20,90,480,250),emptyList())
    private val label = Item60("n03","Mapa","TextView","",Box60(20,260,480,290),emptyList())
    private fun panel(vararg items: Item60) = View60("org.example.canvas",2,4,500,700,items.toList())

    @Test fun onlyTheVerifiedNativeHeadingIsReadWithoutAPrefixOrOtherLabels() {
        for (page in listOf(panel(title,image),panel(label,image,title.copy(state="focused heading")))) {
            val reading = requireNotNull(ScreenReading60.capture(page,title.id)?.read(page))
            assertEquals(title.text,reading)
            assertEquals(reading,LocalVision104.heading(page))
        }
    }

    @Test fun neitherAPlainLabelNorAnAmbiguousHeadingCanStandInForTheImage() {
        for (page in listOf(
            panel(title,label),panel(image),panel(image,title.copy(state="focused")),
            panel(title,image,label.copy(state="focused heading")),
            panel(title,image,label.copy(text=title.text)),
            panel(title,image,label.copy(text="GÓRSKIE  SZLAKI")),
            panel(title,image,label.copy(role="ImageView",text=""))
        )) assertNull(LocalVision104.heading(page))
    }

    @Test fun theWholePanelMustRemainPublicPassiveAndApprovedForLocalOcr() {
        for (page in listOf(
            panel(title,image).copy(localOcrVeto=true),
            panel(title.copy(ops=listOf("click")),image),
            panel(title,image.copy(ops=listOf("click"))),
            panel(title,image,label.copy(role="Button",ops=listOf("click"))),
            panel(title,image,label.copy(text="Kod dostępu")),
            panel(title.copy(text="Moje konto"),image)
        )) assertNull(LocalVision104.heading(page))
    }
}

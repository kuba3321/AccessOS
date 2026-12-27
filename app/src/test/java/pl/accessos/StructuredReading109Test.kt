package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class StructuredReading109Test {
    private val caption=Item60("n01","Napełnienie","ProgressBar","25%",Box60(8,12,190,80),emptyList())
    private fun screen(item:Item60)=View60("org.example.monitor",4,7,300,150,listOf(item))
    private fun read(item:Item60)=ScreenReading60.capture(screen(item),item.id)?.read(screen(item))

    @Test fun anExplicitMeasurementBelongsToTheCaptionOnThatNodeOnly() {
        assertEquals("Napełnienie. 25 procent",read(caption))
        val meter=caption.copy(role="TextView",text="Masa",state="−2,50 kg")
        val speech="Masa. minus 2 przecinek pięć zero, jednostka kg"
        assertEquals(speech,read(meter))
        val other=screen(meter.copy(role="View")).copy(pkg="org.example.chart")
        assertEquals(speech,ScreenReading60.capture(other,meter.id)?.read(other))
        for(item in listOf(meter.copy(state="25"),meter.copy(state="12 maja"),meter.copy(state="1.23 PLN"),
            meter.copy(state="25% lub 35%"),meter.copy(state="25%\nWłącz"),meter.copy(state="disabled 25%"),
            meter.copy(ops=listOf("click")),meter.copy(role="Button"),meter.copy(pager105=true)))
            assertEquals(item.toString(),"Masa",read(item))
        assertNull(read(meter.copy(state="masked 25%")))
        assertNull(read(meter.copy(editable=true)))
        assertNull(read(meter.copy(state="Hasło 25%")))
    }

    @Test fun aChangedValueOrSourceCannotPassTheLastCheckBeforePlayback() {
        val group=Item60("n02","Pomiar","LinearLayout","",Box60(0,0,240,110),emptyList())
        val child=caption.copy(state="parent=n02 25%")
        val view=screen(child).copy(items=listOf(group,child))
        val proof=requireNotNull(ScreenReading60.capture(view,child.id))
        assertTrue(proof.timeSensitive)
        val fresh=view.copy(revision=8)
        assertEquals("Napełnienie. 25 procent",proof.read(fresh))
        assertNull(proof.read(fresh.copy(items=listOf(group,child.copy(state="parent=n02 26%")))))
        assertNull(proof.read(fresh.copy(items=listOf(group.copy(text="Inny pomiar"),child))))
        assertNull(proof.read(fresh.copy(items=listOf(group,child.copy(text="Poziom")))))
        assertNull(proof.read(fresh.copy(items=listOf(group,child.copy(state="parent=n02")))))
        assertNull(proof.read(fresh.copy(items=listOf(child))))
        assertNull(proof.read(fresh.copy(window=6)))
    }

    @Test fun numericRangeRequiresItsNativeSourceAndMatchingCurrentValue() {
        val range=Slider62(0f,100f,25f,0)
        val bar=caption.copy(state=range.description(),slider=range)
        assertEquals("Napełnienie Wartość 25.0",read(bar))
        assertTrue(requireNotNull(ScreenReading60.capture(screen(bar),bar.id)).timeSensitive)
        assertNull(read(bar.copy(slider=null)))
        assertNull(read(bar.copy(slider=range.copy(current=26f))))
        assertNull(read(bar.copy(state=bar.state+" current=99.0")))
        assertNull(read(bar.copy(state="checked=true "+bar.state)))
        assertNull(read(bar.copy(state="25%")))
        val invalid=range.copy(current=103f)
        assertNull(read(bar.copy(slider=invalid,state=invalid.description())))
    }
}

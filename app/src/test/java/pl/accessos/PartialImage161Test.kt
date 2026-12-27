package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class PartialImage161Test {
    private val mask=Box60(32,220,220,260)
    private val view=View60("org.example.canvas",2,3,400,300,emptyList(),
        localOcrVeto=true,omitted161=listOf(mask))
    private val jpeg=byteArrayOf(1,2,3)
    private val photo=Photo60(view,jpeg,Ground60.stamp(jpeg),1,"a".repeat(44),listOf(mask))
    private val read=Move60("read_image",value="Mapa szlaków",box=Box60(8,10,224,60))

    @Test fun warningAndEntireVisibleCaptionFitOneClip() {
        val text="Widok ".repeat(29)+"piksel"
        val result=requireNotNull(Visual61.hybridRead149(photo,read.copy(value=text)))
        assertTrue(result.contains("część obrazu jest zasłonięta"))
        assertTrue(result.contains("Mogę się mylić"))
        assertTrue(result.contains(text))
        assertEquals(listOf(result),privateChunks(result))
        assertNull(Visual61.hybridRead149(photo,read.copy(value=text+"e")))
        val complete=photo.copy(view=view.copy(omitted161=emptyList(),localOcrVeto=false),blocked63=emptyList())
        val ordinary=requireNotNull(Visual61.hybridRead149(complete,read))
        assertFalse(ordinary.contains("zasłonięta"))
        assertTrue(ordinary.contains(read.value))
    }

    @Test fun noSpeechForCoveredOrInconsistentContext() {
        assertNull(Visual61.hybridRead149(photo,read.copy(box=mask)))
        assertNull(Visual61.hybridRead149(photo,read.copy(box=Box60(10,180,180,221))))
        assertNull(Visual61.hybridRead149(photo.copy(blocked63=emptyList()),read))
        assertNull(Visual61.hybridRead149(photo.copy(blocked63=listOf(mask,requireNotNull(read.box))),read))
        assertNull(Visual61.hybridRead149(photo.copy(view=view.copy(localOcrVeto=false)),read))
        val item=Item60("n01","Tytuł","TextView","",Box60(8,75,220,100),emptyList())
        assertNull(Visual61.hybridRead149(photo.copy(view=view.copy(items=listOf(item))),read))
    }

    @Test fun partialFrameCannotEstablishAChartTrackOrLegacyRead() {
        assertNull(Visual61.hybridChart149(photo,Move60("read_chart",value="Wykres",box=read.box,chart="50, 100")))
        val track=Track63(16,202,35,108,SliderProfile63(20,18,4,50))
        assertNull(Visual61.hybridRead149(photo,read.copy(track=track)))
        assertNull(Visual61.read(view,read))
    }
}

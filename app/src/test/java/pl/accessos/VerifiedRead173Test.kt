package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class VerifiedRead173Test {
    @Test fun unknownRegionsNeedLegiblePublicTextAndAccurateScaling() {
        val area=Gap173(803,1200,Box60(9,11,30,44))
        assertEquals(Box60(4,5,16,22),area.scaled(402,600))
        assertNull(area.scaled(0,600))
        assertFalse(PolishOcr101.privacyVerdict173("",0,true))
        assertFalse(PolishOcr101.privacyVerdict173("Kod autoryzacji",98,true))
        assertFalse(PolishOcr101.privacyVerdict173("Mapa szlaków",4,true))
        assertTrue(PolishOcr101.privacyVerdict173("Mapa szlaków",90,true))
    }

    @Test fun aVerifiedGapCanBeCitedButIsNeverPermissionToAct() {
        val item=Item60("n01","Atlas","TextView","",Box60(140,200,300,260),emptyList())
        val view=View60("org.example.guide",7,12,1000,1000,listOf(item))
        val gap=Box60(50,60,130,140)
        val pass=Partial161.Pass(view,gap,2,0,4)
        val verified=requireNotNull(Partial161.confirm173(pass,pass.copy(view=view.copy())))
        val jpeg=byteArrayOf(1,2,3)
        val p=Photo60(verified,jpeg,Ground60.stamp(jpeg),10,Ground60.stamp(byteArrayOf(4,5,6)),verified.omitted161)
        val m=Move60("read_image",value="Mapa szlaków",box=gap)
        assertFalse(Pixel63.clear(p,gap))
        assertTrue(p.intact())
        assertTrue(Partial161.verified173(verified))
        assertTrue(Pixel63.valid(p))
        assertTrue(Visual61.readable173(p,gap))
        assertNotNull(Ocr105.hybridCaption158(verified,m.value))
        assertNotNull(Ground60.reading(verified,m.value,gap,true))
        val speech=requireNotNull(Visual61.hybridRead149(p,m))
        assertTrue(speech.contains("Mapa szlaków"))
        assertEquals(listOf(speech),privateChunks(speech))
        assertTrue(Ground60.sameRegion(verified,verified.copy(),gap))
        assertFalse(Ground60.sameRegion(verified,verified.copy(revision=13),gap))
        assertNull(Visual61.hybridRead149(p.copy(view=verified.copy(proof173=null)),m))
        assertNull(Visual61.hybridRead149(p,m.copy(op="tap")))
    }
}

package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ImageGate104Test {
    @Test fun noConflictingImageChoiceOrImplicitPromotionOfLegacyPermissions() {
        val old = grant.copy(autoTabs = true)
        val nav = grant.copy(mode = Access61.NAV)
        val choices = listOf(old, grant, nav, grant.copy(network = true),
            grant.copy(assisted95 = true), grant.copy(pkg = "com.android.deskclock"),
            grant.copy(mode = Access61.READ), grant.copy(label = "Photo album"))
        for (access in Access96.entries) for (g in choices) {
            assertEquals(ImageGate104.eligible(access,g,page.copy(pkg=g.pkg)),
                ImageGate104.supports(access,g))
        }
        assertFalse(ImageGate104.supports(Access96.DEV, old))
        assertTrue(ImageGate104.supports(Access96.DEV, grant))
        assertFalse(ImageGate104.supports(Access96.OWNER, grant))
        assertFalse(ImageGate104.supports(Access96.DEV, nav))
        assertTrue(ImageGate104.supports(Access96.OWNER, nav))
        assertFalse(ImageGate104(Access96.OWNER, nav, page).current(Access96.OWNER, nav, page))
    }

    private val page = View60("org.example.canvas", 3, 5, 400, 190, emptyList())
    private val grant = Grant61(page.pkg,"signed",7,"Plansza",Access61.VISUAL)

    @Test fun onlyHybridCanInspectAnUnlabelledPassiveWebCanvas() {
        val web = Item60("n01","","WebView","",Box60(10,10,360,170),emptyList())
        val child = Item60("n02","","CustomSurface","parent=n01",Box60(20,20,210,90),emptyList())
        val reader = grant.copy(mode=Access61.READ,network=true,publicOnly157=true)
        for (items in listOf(listOf(web),listOf(web.copy(text="WebView"),child))) {
            val view=page.copy(items=items)
            assertTrue(ImageGate104.eligible(Access96.OWNER,reader,view,hybrid149=true))
            assertFalse(ImageGate104.public149(view))
            assertFalse(ImageGate104.eligible(Access96.DEV,grant,view,hybrid149=true))
            assertFalse(ImageGate104.eligible(Access96.OWNER,grant.copy(mode=Access61.NAV),view))
            assertNull(LocalVision104.area(view))
        }
        assertTrue(ImageGate104.public149(page.copy(items=listOf(web,child.copy(text="Mapa")))))
    }

    @Test fun anUnlabelledWebBranchCannotHideActionsSensitiveContentOrInvalidBounds() {
        val web = Item60("n01","","WebView","",Box60(10,10,360,170),emptyList())
        val child = Item60("n02","","View","parent=n01",Box60(20,20,210,90),emptyList())
        fun allowed(vararg items:Item60)=ImageGate104.public149(page.copy(items=items.toList()),hybrid149=true)
        assertFalse(allowed(web.copy(ops=listOf("click"))))
        assertFalse(allowed(web.copy(state="interactive")))
        for (bad in listOf(child.copy(ops=listOf("click")),child.copy(role="Switch"),
            child.copy(role="EditText"),child.copy(state="parent=n01 masked"),child.copy(text="Logowanie"),
            child.copy(text="123456"),child.copy(text="1234"),child.copy(id="n01"),
            child.copy(state="parent=n99"),child.copy(box=Box60(0,20,210,90)))) {
            assertFalse(allowed(web,bad))
        }
        val second=web.copy(id="n03",box=Box60(365,10,390,170),ops=listOf("click"))
        assertFalse(allowed(web,child.copy(text="Mapa"),second))
    }

    @Test fun aScrollableBlankWebCanvasNeedsNoLabelAndCannotLendAnAction() {
        val web=Item60("n01","","WebView","",Box60(0,0,400,190),listOf("down"))
        val nested=Item60("n02","","WebView","parent=n01 focused",Box60(10,10,360,170),listOf("up","down"))
        val custom=Item60("n03","","CustomSurface","parent=n02",Box60(20,20,210,90),emptyList())
        val reader=grant.copy(mode=Access61.READ,network=true,publicOnly157=true)
        val view=page.copy(items=listOf(web,nested,custom),localOcrVeto=true)
        assertTrue(ImageGate104.eligible(Access96.OWNER,reader,view,hybrid149=true))
        assertTrue(ImageGate104.public149(page.copy(items=listOf(custom.copy(state=""))),true))
        assertFalse(ImageGate104.public149(view))
        assertFalse(HybridTarget151.supports(view))
        assertNull(LocalVision104.area(view))
        for (item in view.items) assertFalse(Controller106.nativeTarget158(view,item))
        for (bad in listOf(
            nested.copy(ops=listOf("down","click")), nested.copy(ops=listOf("up","up")),
            nested.copy(ops=listOf("set_text")), nested.copy(verifiedTab=true),
            nested.copy(state="parent=n99"), nested.copy(state="parent=n01 masked")
        )) assertFalse(ImageGate104.public149(view.copy(items=listOf(web,bad,custom)),true))
        for (bad in listOf(custom.copy(box=Box60(0,20,210,90)),custom.copy(ops=listOf("long")),
            custom.copy(role="EditText"),custom.copy(text="1234"),custom.copy(text="Login")))
            assertFalse(ImageGate104.public149(view.copy(items=listOf(web,nested,bad)),true))
    }

    @Test fun sparseTreeLabelsCannotSplitASecretToMakeAWebBranchReadable() {
        val web=Item60("n01","","WebView","",Box60(0,0,400,190),listOf("down"))
        val a=Item60("n02","To","View","parent=n01",Box60(10,10,360,50),emptyList())
        val b=Item60("n03","ken","View","parent=n01",Box60(10,60,360,90),emptyList())
        assertFalse(ImageGate104.public149(page.copy(items=listOf(web,a,b)),true))
        assertTrue(ImageGate104.public149(page.copy(items=listOf(web,a,b.copy(text="mapa"))),true))
    }

    @Test fun longPublicPagesStillCheckTheBoundaryBetweenAdjacentLabels() {
        val web=Item60("n01","","WebView","",Box60(0,0,400,190),listOf("down"))
        val text="Stały opis publicznej trasy. ".repeat(10)
        val nodes=(2..74).map { i ->
            Item60("n"+i.toString().padStart(2,'0'),text,"View","parent=n01",Box60(0,i*2,400,i*2+1),emptyList())
        }
        val view=page.copy(items=listOf(web)+nodes)
        assertTrue(ImageGate104.public149(view,true))
        val split=nodes.dropLast(2)+nodes[71].copy(text=text+"To")+nodes.last().copy(text="ken "+text)
        assertFalse(ImageGate104.public149(page.copy(items=listOf(web)+split),true))
    }

    @Test fun noProfileCanExportWithALocalConsentOrWithoutASeparateLiveApproval() {
        for (access in Access96.entries) {
            val grant = if (access==Access96.OWNER) grant.copy(mode=Access61.NAV) else grant
            assertFalse(ImageGate104(access,grant,page).current(access,grant,page))
            val approved = ImageGate104(access,grant,page) { a,g,v -> a == access && g == grant && v == page }
            assertEquals(access == Access96.DEV || access == Access96.OWNER,approved.current(access,grant,page))
        }
        val owner = grant.copy(mode=Access61.NAV)
        val failed = ImageGate104(Access96.OWNER,owner,page) { _,_,_ -> error("unavailable") }
        assertFalse(failed.current(Access96.OWNER,owner,page))
        assertFalse(ImageGate104.eligible(Access96.DEV,owner,page))
        assertFalse(ImageGate104.eligible(Access96.OWNER,grant,page))
    }

    @Test fun explicitApprovalCannotUpgradeARestrictedWindowOrApp() {
        val access = Access96.OWNER
        val grant = this.grant.copy(mode=Access61.NAV)
        fun allowed(g: Grant61 = grant, v: View60 = page) =
            ImageGate104(access,g,v) { _,_,_ -> true }.current(access,g,v)
        val graphic = Item60("n01","","ImageView","",Box60(45,15,250,130),emptyList())
        assertTrue(allowed(v=page.copy(items=listOf(graphic))))
        for (g in listOf(grant.copy(mode=Access61.READ),grant.copy(mode=Access61.VISUAL),
            grant.copy(network=true),grant.copy(autoTabs=true),grant.copy(assisted95=true),
            grant.copy(signer=""),grant.copy(version=-1),grant.copy(label="Album"),grant.copy(pkg="another"))) {
            assertFalse(allowed(g))
        }
        for (node in listOf(graphic.copy(text="Moje zdjęcia"),graphic.copy(text="token"),
            graphic.copy(role="WebView"),graphic.copy(role="EditText"),graphic.copy(state="masked"),
            graphic.copy(editorText="prywatny"),graphic.copy(editorHint="pole"))) {
            assertFalse(allowed(v=page.copy(items=listOf(node))))
        }
        assertFalse(allowed(v=page.copy(dialog=true)))
    }

    @Test fun revocationOrRebindingRetiresTheGateEvenWhenOriginalStateReturns() {
        val access = Access96.DEV
        var consent = true
        val change = listOf<(ImageGate104) -> Boolean>(
            { consent = false; it.current(access,grant,page) },
            { it.current(Access96.OWNER,grant,page) },
            { it.current(access,grant.copy(version=8),page) },
            { it.current(access,grant.copy(signer="changed"),page) },
            { it.current(access,grant,page.copy(window=4)) },
            { it.current(access,grant,page.copy(revision=6)) },
            { it.current(access,null,page) },
            { it.current(access,grant,null) }
        )
        for (revoke in change) {
            val gate = ImageGate104(access,grant,page) { _,_,_ -> consent }
            assertTrue(gate.current(access,grant,page))
            assertFalse(revoke(gate))
            consent = true
            assertFalse(gate.current(access,grant,page))
        }
    }

    @Test fun transientStopErasesTheJpegAndForbidsAutomaticRetry() {
        var allowed = true
        var delivered = false
        val shot = Shot60({ allowed }) { delivered = it != null }
        assertTrue(shot.allowed())
        allowed = false
        assertFalse(shot.allowed())
        allowed = true
        assertFalse(shot.claimTimeoutRetry())
        val bytes = byteArrayOf(1,2,3)
        shot.finish(Photo60(page,bytes,Ground60.stamp(bytes)))
        assertFalse(delivered)
        assertArrayEquals(ByteArray(3),bytes)
    }

    @Test fun imageAgeIsCheckedAfterTheLastLiveConsentCall() {
        var now = 100L
        val bytes = byteArrayOf(1,2,3)
        var result: Photo60? = null
        val shot = Shot60({ now += 1_500L; true }) { result = it }
        assertTrue(shot.allowed())
        val image = Photo60(page,bytes,Ground60.stamp(bytes),100L)
        shot.finish(image) { now - it.capturedAt in 0L..2_500L }
        assertNull(result)
        assertArrayEquals(ByteArray(3),bytes)
    }

    @Test fun aTexturedSourceIsVetoedBeforeExportEvenWithNoDenseContours() {
        assertNull(Pixel63.prepare(page, read={ y,row ->
            row.fill(-1)
            if (y in 93..140) for (x in 10..120)
                row[x] = 0xffdddddd.toInt() + (x * y % 16) * 0x010101
        }, write={ _,_ -> fail() }))
    }
}

package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class LocalVision104Test {
    private val page = View60("org.example.canvas", 3, 5, 400, 190, emptyList())
    private val grant = Grant61(page.pkg, "signed", 7, "Plansza", Access61.VISUAL)
    private val goal = "Przeczytaj napis od „Zielona”."
    private val move = Move60("read_local", value = "Zielona")
    private var allowed = true
    private var now = 5_000L
    private val openGoal = "Jaki napis jest na ekranie?"
    private val icon = Item60("n01","","ImageView","focused",Box60(55,20,245,65),emptyList())

    @Test fun noHintIsAllowedOnlyForAnEmptyWindowOrOneNamedPassiveGraphic() {
        fun active(v: View60, action: Move60, text: String = openGoal) =
            LocalVision104.request(Access96.OWNER,v,grant,text,action) { allowed }
        val blank = Move60("read_local")
        val byId = Move60("read_local",icon.id)
        val picture = page.copy(items=listOf(icon))
        assertNotNull(active(page,blank))
        assertNotNull(active(picture,byId))
        assertTrue(LocalVision104.offer(Access96.OWNER,picture,grant,openGoal) { true })
        assertNull(active(page,byId))
        for (invalid in listOf(blank,byId.copy(id="n99"),byId.copy(value="Zielona"),move,
            byId.copy(box=icon.box))) assertNull(active(picture,invalid,goal))
        for (node in listOf(icon.copy(role="ImageButton"),icon.copy(text="Mapa"),
            icon.copy(editorText="Dane"),icon.copy(ops=listOf("click")),icon.copy(state="disabled"),
            icon.copy(state="interactive"),icon.copy(editable=true),icon.copy(state="parent=n99"),
            icon.copy(box=Box60(-1,20,100,30)),icon.copy(id="fake"))) {
            assertNull(active(page.copy(items=listOf(node)),byId.copy(id=node.id)))
        }
        assertNull(active(picture.copy(items=listOf(icon,icon.copy(id="n02"))),byId))
        for (g in listOf("", "Podaj kod dostępu", "Pokaż moje konto", "Zaloguj mnie",
            "Prywatna galeria", "Odczytaj 1234", "Odczytaj hasło", "Podaj frazę odzyskiwania")) {
            assertNull(g,active(page,blank,g))
            assertNull(g,active(picture,byId,g))
        }
        allowed = false
        assertNull(active(page,blank))
        assertNull(active(picture,byId))
    }

    @Test fun noHintStillRequiresTheWholeSafeTwoWordCaptionInTheSameWindow() {
        for (v in listOf(page,page.copy(items=listOf(icon)))) {
            val action = Move60("read_local", v.items.singleOrNull()?.id.orEmpty())
            val req = requireNotNull(LocalVision104.request(Access96.OWNER,v,grant,openGoal,action) { true })
            val first = frame(90,v)
            val second = frame(600,v)
            try {
                fun output(text: String) = LocalReading104.confirm(req,first,second,text,610) { now }?.take(v,grant)
                assertEquals("Z obrazu odczytuję „Czerwona linia”. Mogę się mylić.",output("Czerwona linia"))
                assertEquals("Z obrazu odczytuję „Schroniska górskie”. Mogę się mylić.",output("Schroniska górskie"))
                for (text in listOf("Czerwona", "Czerwona linia kolejowa", "Czerwona Linia", "Moje hasło",
                    "Czerwona 4403", "Moja dziewiątka", "Słowa ratunkowe", "Pytanie pomocnicze",
                    "Odpowiedź tymczasowa", "Recovery phrase", "Verification check", "Kod dostępu",
                    "Konto prywatne", "Hasło rodzinne", "Przywróć dostęp", "Moja fraza")) {
                    assertNull(text,output(text))
                }
            } finally { first.erase(); second.erase() }
        }
    }

    @Test fun aLineOutsideTheChosenGraphicCannotBeSubstituted() {
        val other = page.copy(items=listOf(icon.copy(box=Box60(55,65,245,133))))
        val frame = LocalFrame106.inspect(other,90,null) { y,row ->
            row.fill(-1)
            if (y in 33..45) for (x in 80 until 190) if ((x - 80) % 9 < 4)
                row[x] = 0xff101010.toInt()
        }
        try { assertNull(frame) } finally { frame?.erase() }
    }

    @Test fun synthesisDoesNotExtendTheFreshFrameDeadline() {
        val read = requireNotNull(reading())
        assertNotNull(read.take(page,grant))
        now += 2_490L
        assertTrue(read.canStart(page,grant))
        now++
        assertFalse(read.canStart(page,grant))
        assertFalse(read.current(page,grant))
    }

    @Test fun requiresDistinctConsentForPublicOfflineWindows() {
        fun offer(access: Access96 = Access96.DEV, g: Grant61 = grant, v: View60 = page,
                  permitted: () -> Boolean = { allowed }) = LocalVision104.offer(access, v, g, goal, permitted)
        assertTrue(offer())
        assertTrue(offer(Access96.OWNER))
        for (mode in listOf(Access61.NAV,Access61.READ)) {
            assertTrue(offer(Access96.OWNER,grant.copy(mode=mode)))
            assertFalse(offer(Access96.DEV,grant.copy(mode=mode)))
        }
        assertFalse(offer(Access96.NONE))
        assertFalse(offer(Access96.READER))
        for (access in listOf(Access96.DEV,Access96.OWNER)) {
            assertFalse(offer(access) { false })
            assertFalse(offer(access) { error("revoked") })
            for (g in listOf(grant.copy(network=true),grant.copy(assisted95=true),grant.copy(autoTabs=true),
                grant.copy(pkg="another"),grant.copy(label="Album"),grant.copy(version=-1),grant.copy(signer=""))) {
                assertFalse(offer(access,g))
            }
            val label = Item60("n01", "Zielona", "TextView", "", Box60(3,3,150,95), emptyList())
            for (v in listOf(page.copy(dialog=true),page.copy(window=-1),page.copy(items=listOf(label)))) {
                assertFalse(offer(access,v=v))
            }
        }
    }

    @Test fun anchorMustBeOneLiteralStandaloneWordInTheOriginalSafeRequest() {
        assertTrue(LocalVision104.anchor(goal,"Zielona"))
        assertTrue(LocalVision104.anchor("Jaki napis jest po Schroniska?", "Schroniska"))
        assertTrue(LocalVision104.anchor("Przeczytaj napis od słowa Schroniska.", "Schroniska"))
        for (g in listOf("Zielona Zielona", "zielona, Zielona", "Zielona-góra", "MałaZielona",
            "Zielona2", "Zielona\u200d", "Zielona\u0301", "Hasło Zielona", "Podaj kod Zielona",
            "Zielona 1234", "Zielona z mojego konta", "Zdjęcia Zielona", "Zielona z profilu",
            "Zielona po zalogowaniu", "Zielona token", "Karta Zielona", "Zielona\n")) {
            assertFalse(g, LocalVision104.anchor(g,"Zielona"))
            assertFalse(g, LocalVision104.offer(Access96.DEV, page, grant, g) { true })
        }
        for (value in listOf("zielona", "Zielona.", "Zielon", "Zielona góra", "", "Łąka")) {
            assertFalse(value, LocalVision104.anchor(goal,value))
        }
    }

    private fun request(proposal: Move60 = move) =
        LocalVision104.request(Access96.DEV, page, grant, goal, proposal) { allowed }

    @Test fun mixedOperationsCannotSupplyATargetOrDescription() {
        assertNotNull(request())
        for (m in listOf(move.copy(op="vision"),move.copy(op="read_image"),move.copy(id="n01"),
            move.copy(value="Zielona góra"),move.copy(box=Box60(2,2,200,65)),
            move.copy(chart="chart"),move.copy(percent=50))) assertNull(request(m))
        allowed = false
        assertNull(request())
    }

    private fun frame(at: Long, v: View60 = page, changed: Boolean = false) =
        requireNotNull(LocalFrame106.inspect(v, at, null) { y, row ->
            row.fill(-1)
            if (y in 33..45) for (x in 80 until 190) if ((x - 80) % 9 < 4)
                row[x] = 0xff101010.toInt()
            if (changed && y == 110) row[201] = 0xffd0d0d0.toInt()
        })

    private fun reading(text: String = "Zielona góra", v: View60 = page, changed: Boolean = false,
                        at: Long = 600L, checked: Long = 610L): LocalReading104? {
        val first = frame(90, v)
        val fresh = frame(at, v, changed)
        return try {
            LocalReading104.confirm(requireNotNull(request()), first, fresh, text, checked) { now }
        } finally { first.erase(); fresh.erase() }
    }

    @Test fun orientationAfterUnreadableCaptionRequiresAnAnnouncedHeadingAndTwoApprovedFrames() {
        val title = Item60("n02","Górskie szlaki","TextView","heading",Box60(20,105,280,145),emptyList())
        val panel = page.copy(items=listOf(icon,title))
        val action = Move60("read_local",icon.id)
        var lag = 0L
        val req = requireNotNull(LocalVision104.request(Access96.OWNER,panel,grant,openGoal,action) {
            now += lag
            allowed
        })
        fun panelFrame(at: Long, changed: Boolean = false, hint: String? = title.id, texture: Boolean = false) =
            LocalFrame106.inspect(panel,at,null,hint) { y,row ->
                row.fill(-1)
                if (changed && y==40) row[150]=0xffdddddd.toInt()
                if (texture && y==75) for (x in row.indices) row[x]=-1-(x%16)
            }
        assertNull(panelFrame(90,hint=null))
        assertNull(panelFrame(90,hint=icon.id))
        assertNull(panelFrame(90,texture=true))
        val first = requireNotNull(panelFrame(90))
        assertFalse(first.approved(req,610))
        fun fallback(announced:String?=title.id,changed:Boolean=false):LocalReading104? {
            val fresh = requireNotNull(panelFrame(600,changed))
            return try {
                LocalReading104.orientation(req,first,fresh,announced,610) { now }
            } finally { fresh.erase() }
        }
        try {
            assertNull(fallback(null))
            assertNull(fallback(icon.id))
            assertNull(fallback(changed=true))
            val answer = requireNotNull(fallback())
            assertEquals("Nie odczytałam napisu z obrazu, ale etykieta panelu to „Górskie szlaki”.",answer.take(panel,grant))
            assertNull(answer.take(panel,grant))
            assertNull(fallback()?.take(panel.copy(revision=6),grant))
            lag = 2_500L
            val delayed = fallback()
            lag = 0
            assertNull(delayed?.take(panel,grant))
            val revoked = requireNotNull(fallback())
            allowed = false
            assertNull(revoked.take(panel,grant))
            assertNull(fallback())
        } finally { first.erase() }
    }

    @Test fun matchingPixelsAndScopeAreNecessaryAndOnlyOneLocalUtteranceIsIssued() {
        val answer = requireNotNull(reading())
        assertFalse(answer.toString().contains("góra"))
        assertEquals("Z obrazu odczytuję „Zielona góra”. Mogę się mylić.",answer.take(page,grant))
        assertTrue(answer.current(page,grant))
        assertNull(answer.take(page,grant))
        assertNull(reading(changed=true))
        assertNull(reading(v=page.copy(window=4)))
        assertNull(reading(at=90))
        assertNull(reading(checked=3101))
        for (text in listOf("Zielona", "Zielona 5656", "Zielona hasło", "Zielona profil",
            "Zielona zaloguj", "Inne miejsce", "Zielona góra kod", "Zielona konto")) {
            assertNull(text, reading(text))
        }
    }

    @Test fun aLostWindowStaleResultOrRevokedPermissionRetiresTheRead() {
        val moved = requireNotNull(reading())
        assertNull(moved.take(page.copy(revision=6),grant))
        assertNull(moved.take(page,grant))
        assertNull(requireNotNull(reading()).take(null,grant))
        assertNull(requireNotNull(reading()).take(page,grant.copy(signer="new")))
        val expired = requireNotNull(reading())
        now += 2_501L
        assertNull(expired.take(page,grant))
        val abandoned = requireNotNull(reading())
        assertNotNull(abandoned.take(page,grant))
        allowed = false
        assertFalse(abandoned.current(page,grant))
        allowed = true
        assertFalse(abandoned.current(page,grant))
        val delayed = requireNotNull(reading())
        assertNotNull(delayed.take(page,grant))
        now += 15_001L
        assertFalse(delayed.current(page,grant))
    }
}

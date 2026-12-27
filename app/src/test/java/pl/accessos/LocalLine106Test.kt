package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class LocalLine106Test {
    private val width = 400
    private val height = 190
    private val page = View60("org.example.canvas", 3, 5, width, height, emptyList())
    private val grant = Grant61(page.pkg, "signed", 7, "Plansza", Access61.VISUAL)

    @Test fun anOfflineCanvasStillCannotBelongToAnAccountOrPrivateAlbum() {
        for (label in listOf("Konto", "Zdjęcia", "Album prywatny", "Dokumenty", "Mój portfel", "Password vault")) {
            assertFalse(label, LocalFrame106.allowed(Access96.DEV, grant.copy(label = label), page, "Zielona"))
        }
        for (pkg in listOf("org.private.gallery", "org.example.login", "com.android.calendar", "org.example.photos")) {
            assertFalse(pkg, LocalFrame106.allowed(Access96.DEV, grant.copy(pkg = pkg), page.copy(pkg = pkg), "Zielona"))
        }
    }

    @Test fun texturedOrTranslucentContentOutsideTheCaptionBlocksLocalReadToo() {
        for (alpha in listOf(0x7f, 0xff)) {
            val frame = LocalFrame106.inspect(page, 90, null) { y, row ->
                row.fill(-1)
                if (y in 33..45) for (x in 80 until 190) if ((x - 80) % 9 < 4)
                    row[x] = 0xff101010.toInt()
                if (y in 93..140) for (x in 10..120)
                    row[x] = (alpha shl 24) or (0xdddddd + (x * y % 16) * 0x010101)
            }
            try { assertNull("alpha=$alpha", frame) } finally { frame?.erase() }
        }
    }

    @Test fun onlyAnEmptyPermittedOfflineWindowCanUseTheLocalReader() {
        fun allowed(access: Access96 = Access96.DEV, g: Grant61 = grant, v: View60 = page,
                    word: String = "Zielona") = LocalFrame106.allowed(access, g, v, word)
        assertTrue(allowed())
        for (profile in Access96.entries - Access96.DEV) assertFalse(allowed(access = profile))
        for (invalid in listOf(grant.copy(network = true), grant.copy(pkg = "other"),
            grant.copy(mode = Access61.NAV), grant.copy(mode = Access61.READ), grant.copy(autoTabs = true),
            grant.copy(assisted95 = true), grant.copy(signer = ""))) assertFalse(allowed(g = invalid))
        val node = Item60("n01", "", "EditText", "", Box60(3,3,150,95), emptyList(), editable = true)
        for (invalid in listOf(page.copy(dialog = true), page.copy(window = -1),
            page.copy(items = listOf(node)))) assertFalse(allowed(v = invalid))
        for (bad in listOf("", "Klucz", "Hasło", "Słowo", "Dane 1234", "One time"))
            assertFalse(allowed(word = bad))
    }

    @Test fun aSecondFrameMustMatchEvenOutsideTheLineAndNotBeLate() {
        fun frame(at: Long, changed: Boolean = false) =
            requireNotNull(LocalFrame106.inspect(page, at, null) { y, row ->
                row.fill(-1)
                if (y in 33..45) for (x in 80 until 190) if ((x - 80) % 9 < 4)
                    row[x] = 0xff101010.toInt()
                if (changed && y == 110) row[201] = 0xffd0d0d0.toInt()
            })
        val first = frame(90)
        val second = frame(600)
        val changed = frame(600, true)
        try {
            assertTrue(first.matches(second, 630))
            assertFalse(first.matches(first, 90))
            assertFalse(first.matches(changed, 630))
            assertFalse(first.matches(second, 3101))
            assertFalse(first.matches(second, 599))
        } finally { first.erase(); second.erase(); changed.erase() }
    }

    @Test fun oneLiteralWordCanRevealOnlyOneOrdinaryAdditionalWord() {
        assertEquals("Zielona góra", Ocr105.localCaption106("Zielona", "Zielona góra"))
        assertEquals("Schroniska górskie", Ocr105.localCaption106("schroniska", "Schroniska górskie"))
        for (text in listOf("Zielona", "Zielona 219", "Zielona TEST", "Zielona api_key",
            "Zielona Hasło", "Zielona telegram.", "Zielona linia kolejowa", "Zielona kod", "Inne miejsce",
            "Zielona siedem", "Zielona dwa", "Zielona sześć", "Zielona recovery", "Zielona kontrolny",
            "Zielona dostęp", "Zielona Mapa", "Zielona zielona", "Zielona kodowanie", "Zielona weryfikacja")) {
            assertNull(text, Ocr105.localCaption106("Zielona", text))
        }
    }

    @Test fun guardBothWordsAgainstSpokenDigitsInflectionsAndRecoveryPrompts() {
        for (marker in listOf("zero", "zera", "zerem", "zerowy", "zerówka",
            "jedna", "jedno", "jedynka", "dwójka", "trójka", "czwórka",
            "szóstka", "siódemka", "ósemka", "dziewiątka", "pierwszy", "druga", "trzeci",
            "token", "kluczem", "tożsamość", "zapasowe", "autoryzacja", "weryfikacja",
            "profil", "zaloguj", "bankowy", "portfel", "zdjęcia", "galeria", "prywatny")) {
            assertNull(marker, Ocr105.localCaption106("Zielona", "Zielona $marker"))
            assertNull(marker, Ocr105.localCaption106(marker, "$marker góra"))
        }
    }

    private fun scan(local: Boolean, pixel: (Int, Int) -> Int): List<Box60>? {
        val scanner = if (local) Pixel63Scan.localLine(width, height) else Pixel63Scan(width, height)
        try {
            for (y in 0 until height) scanner.observe(y, IntArray(width) { x ->
                (0xff000000.toInt() or (pixel(x, y) * 0x010101))
            })
            return scanner.zones()
        } finally { scanner.erase() }
    }

    @Test fun smoothSingleContourIsNotAMatrixForLocalAnalysisButStillCannotLeaveTheCapturer() {
        // Two monotonic, antialiased edges per axis on a single circular glyph.
        val glyph = { x: Int, y: Int ->
            val r = kotlin.math.hypot((x - 90).toDouble(), (y - 90).toDouble())
            ((kotlin.math.abs(r - 26) - 2) * 55).toInt().coerceIn(0, 255)
        }
        assertNull(scan(false, glyph))
        assertNotNull(scan(true, glyph))
    }

    @Test fun localAnalysisAlsoRefusesPatternsBarsAndMatrices() {
        for (local in listOf(false, true)) {
            assertNull(scan(local) { x, y ->
                if (x in 40..160 && y in 40..160 && (x / 4 + y / 4) % 2 == 0) 0 else 255
            })
            assertNull(scan(local) { x, y ->
                if (x in 40..160 && y in 40..160 && x % 9 < 2) 0 else 255
            })
            assertNull(scan(local) { x, y ->
                if (x < 150 && y < 150 && x % 50 in 10..25 && y % 50 in 10..25) 0 else 255
            })
        }
    }
}

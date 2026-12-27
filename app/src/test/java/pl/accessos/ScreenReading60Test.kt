package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class ScreenReading60Test {
    private val page = Item60("n01", "Pomiary", "Tab", "selected",
        Box60(0, 0, 120, 45), emptyList(), verifiedTab = true)
    private val group = Item60("n02", "Ostatni pomiar", "LinearLayout", "",
        Box60(0, 50, 200, 125), emptyList())
    private val first = Item60("n03", "19", "TextView", "parent=n02",
        Box60(4, 60, 75, 96), emptyList())
    private val second = Item60("n04", "cm", "TextView", "parent=n02",
        Box60(80, 60, 120, 96), emptyList())
    private val banner = Item60("n05", "Pomoc jest dostępna", "TextView", "",
        Box60(2, 220, 280, 290), emptyList())
    private val original = View60("fixture", 5, 6, 300, 300, listOf(page, group, first, second))

    @Test fun readSurvivesUnrelatedContentAndRenumbering() {
        val fresh = original.copy(revision = 8, items = listOf(
            banner.copy(id = "n01"),
            page.copy(id = "n02"),
            group.copy(id = "n03"),
            first.copy(id = "n04", state = "parent=n03"),
            second.copy(id = "n05", state = "parent=n03")
        ))
        val single = requireNotNull(ScreenReading60.capture(original, first.id))
        val summary = requireNotNull(ScreenReading60.capture(original, page.id))
        assertEquals("19", single.read(fresh))
        assertEquals(Navigation61.describe(original), summary.read(fresh))
        assertFalse(summary.read(fresh).orEmpty().contains(banner.text))
        assertFalse(Guard60.sameRead(original, fresh))
        assertFalse(HandsPolicy60.permits(original, fresh, Move60("click", first.id)))
    }

    @Test fun refusesChangedOrMissingContributorsAndAmbiguousAnchors() {
        val proof = requireNotNull(ScreenReading60.capture(original, page.id))
        fun reading(vararg items: Item60) = proof.read(original.copy(revision = 8, items = items.toList()))
        assertNull(reading(page, group, first.copy(text = "20"), second))
        assertNull(reading(page, group, first))
        assertNull(reading(page, group, first, second, first.copy(id = "n06")))
        assertNull(reading(page, group.copy(text = "Poprzedni pomiar"), first, second))
        assertNull(reading(page, group, first.copy(box = first.box.copy(top = 61)), second))
        assertNull(reading(page, group, first, second, banner.copy(box = first.box)))
    }

    @Test fun resultMayOutliveAnUnquotedBannerButNotAQuotedOne() {
        val withBanner = original.copy(items = original.items + banner)
        val fresh = original.copy(revision = 8)
        val single = requireNotNull(ScreenReading60.capture(withBanner, first.id))
        val summary = requireNotNull(ScreenReading60.capture(withBanner, page.id))
        assertEquals("19", single.read(fresh))
        var rejection: ScreenReading60.Rejection? = null
        assertNull(summary.read(fresh) { rejection = it })
        assertEquals(ScreenReading60.Rejection.CITATION, rejection)
    }

    @Test fun refusesOtherWindowsPrivateNodesOrChangedTab() {
        val proof = requireNotNull(ScreenReading60.capture(original, first.id))
        assertNull(proof.read(null))
        assertNull(proof.read(original.copy(pkg = "other")))
        assertNull(proof.read(original.copy(window = 9)))
        assertNull(proof.read(original.copy(dialog = true)))
        assertNull(proof.read(original.copy(width = 310)))
        assertNull(proof.read(original.copy(revision = 5)))
        assertNull(proof.read(original.copy(items = original.items + banner.copy(text = "Hasło"))))
        assertNull(proof.read(original.copy(items = original.items + banner.copy(state = "masked", box = first.box))))
        assertNull(proof.read(original.copy(items = listOf(page.copy(text = "Ustawienia"), group, first, second))))
        assertNull(ScreenReading60.capture(original.copy(dialog = true), first.id))
        assertNull(ScreenReading60.capture(original.copy(items = listOf(page, group, first.copy(editable = true))), first.id))
    }
}

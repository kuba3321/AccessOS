package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class HandsStatus107Test {
    private val status = Item60("n01", "", "View", "Połączono", Box60(8, 8, 160, 64), emptyList())
    private fun screen(item: Item60) = View60("fixture", 7, 12, 400, 240, listOf(item))

    @Test fun passiveStatusCanBeReadOnlyWhileItsDescriptionRemainsCurrent() {
        val original = screen(status)
        assertNull(ScreenReading60.capture(original, status.id))
        val labeled = HandsStatus107.label(status, status.state)
        assertEquals(status.copy(text = "Połączono"), labeled)
        val view = screen(labeled)
        val proof = requireNotNull(ScreenReading60.capture(view, status.id))
        assertEquals("Połączono", proof.read(view.copy(revision = 13)))
        val changed = status.copy(state = "Rozłączono")
        assertNull(proof.read(screen(HandsStatus107.label(changed, changed.state)).copy(revision = 13)))
        assertNull(proof.read(original))
        assertNull(proof.read(view.copy(window = 8)))
    }

    @Test fun aDescriptionCannotReplaceACaptionOrAuthorizeAnAction() {
        for (item in listOf(
            status.copy(text = "Łączność"), status.copy(role = "Button"),
            status.copy(ops = listOf("click")), status.copy(editable = true),
            status.copy(state = "masked Połączono"), status.copy(state = "selected Połączono"),
            status.copy(state = "parent=n02 Połączono"), status.copy(pager105 = true)
        )) assertSame(item, HandsStatus107.label(item, status.state))
        assertSame(status, HandsStatus107.label(status, "Zmieniony opis"))
    }

    @Test fun privateCommandsAndStructuralTokensAreNotLabels() {
        for (description in listOf("Kod SMS", "Mój profil", "Zapisz", "parent=n04", "checked=true",
            "selected", "masked", "editable", "Kontakt", "Status\u202e", "Stan\nprywatny", "a".repeat(65))) {
            val item = status.copy(state = description)
            assertSame(description, item, HandsStatus107.label(item, description))
        }
    }
}

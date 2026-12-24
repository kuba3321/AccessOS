package pl.accessos

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ScreenEvidenceTest {
    @Test fun missingCalendarNamesTheSourceAndOffersANewQuestionOnly() {
        val unavailable = ScreenProblem.UNAVAILABLE
        assertEquals("Nie mogę sprawdzić daty w Kalendarzu. Możesz osobno zapytać o datę z telefonu.",
            unavailable.speechFor("calendar_date"))
        assertEquals(unavailable.speech, unavailable.speechFor(null))
        assertEquals(unavailable.speech, unavailable.speechFor("file_date"))
        assertEquals(ScreenProblem.CHANGED.speech, ScreenProblem.CHANGED.speechFor("calendar_date"))
    }

    private val today = LocalDate.of(2026, 12, 24)
    private val files = "com.google.android.documentsui"
    private val home = "com.google.android.apps.nexuslauncher"
    private val calendar = "com.google.android.calendar"
    private val contacts = "com.google.android.contacts"
    private val settings = "com.android.settings"
    private val doc = listOf("Notatka-3263.txt", "15 B", "1:19 PM")
    private val dated = listOf("Notes.txt", "28 KB", "Dec 20")
    private val model = listOf("Model", "sdk_gphone64_x86_64")
    private val android = listOf("Android version", "16")
    private val nameQuery = "Jak nazywa się dokument w folderze Pobrane?"
    private val sizeQuery = "Jaki rozmiar ma plik w Pobranych?"
    private val dateQuery = "Jaka data widnieje przy pliku w Pobranych?"
    private val emptyQuery = "Czy w aplikacji Pliki mam coś w Pobranych?"
    private val calQuery = "Który dziś dzień według Kalendarza?"
    private val homeQuery = "Jaki dziś dzień tygodnia i data?"
    private val versionQuery = "Jaką mam wersję Androida?"
    private val modelQuery = "Jaki jest model mojego telefonu?"
    private val contactQuery = "Ile mam zapisanych kontaktów?"
    private fun downloads(vararg rows: List<String>) = ScreenEvidence(files, listOf(listOf("Downloads"), *rows))
    private fun ScreenEvidence.read(question: String, scope: String?, row: List<String>?) =
        resolve(question, scope, row?.joinToString(" • "), today)

    @Test fun neverSubstituteLauncherForRequestedCalendarEvenWhenSameDateIsVisible() {
        val date = listOf("Thu, Dec 24")
        val desktop = ScreenEvidence(home, listOf(date))
        assertEquals(ScreenProblem.SOURCE, desktop.read(calQuery, "calendar_date", date).problem)
        assertEquals(ScreenProblem.REQUEST, desktop.read(calQuery, "home_date", date).problem)
        assertEquals(ScreenProblem.REQUEST, desktop.read("Sprawdź dzisiejszą datę wyłącznie w aplikacji Kalendarz Google.", "home_date", date).problem)
        assertTrue(desktop.read(homeQuery, "home_date", date).text.orEmpty().contains("grudnia"))
        assertTrue(ScreenEvidence(calendar, listOf(date)).read(calQuery, "calendar_date", date).text.orEmpty().contains("grudnia"))
        for (invalid in listOf("Sat, Dec 24", "Thu, Dec 17", "Today", "Calendar")) {
            val row = listOf(invalid)
            assertNull(ScreenEvidence(calendar, listOf(row)).read(calQuery, "calendar_date", row).text)
        }
    }

    @Test fun immutableFieldAndSourceAreBothRequired() {
        val page = ScreenEvidence(settings, listOf(model, android))
        assertTrue(page.read(modelQuery, "settings_model", model).text.orEmpty().contains(model.last()))
        assertTrue(page.read(versionQuery, "settings_android", android).text.orEmpty().contains("16"))
        assertNull(page.read(versionQuery, "settings_android", model).text)
        assertNull(page.read(versionQuery, "settings_model", model).text)
        assertNull(page.read(modelQuery, "settings_model", android).text)
        assertNull(page.read(versionQuery, "settings_android", listOf("Android version", "17")).text)
        assertNull(page.copy(pkg = files).read(modelQuery, "settings_model", model).text)
        val forged = listOf("Model • sdk_gphone64_x86_64")
        assertNull(ScreenEvidence(settings, listOf(forged)).read(modelQuery, "settings_model", forged).text)
    }

    @Test fun extractOnlyOneFieldAndNeverInventADateFromAClockTime() {
        val page = downloads(doc)
        val name = page.read(nameQuery, "file_name", doc).text.orEmpty()
        assertTrue(name.contains(doc.first()) && !name.contains("15") && !name.contains("1:19"))
        val size = page.read(sizeQuery, "file_size", doc).text.orEmpty()
        assertTrue(size.contains("15 bajt") && !size.contains("Notatka") && !size.contains("1:19"))
        assertEquals(ScreenProblem.NO_DATE, page.read(dateQuery, "file_date", doc).problem)
        assertEquals(ScreenProblem.NO_DATE, page.read(dateQuery, "file_date", null).problem)
        val date = downloads(dated).read(dateQuery, "file_date", dated).text.orEmpty()
        assertTrue(date.contains("grudnia") && !date.contains("Notes") && !date.contains("28"))
        assertNull(page.read(sizeQuery, "file_name", doc).text)
        assertNull(page.read(nameQuery, "file_size", doc).text)
        assertNull(page.read(dateQuery, "file_name", doc).text)
    }

    @Test fun multipleRowsNeedClarificationEvenIfTheModelPicksOneOrAborts() {
        for (row in listOf(doc, dated, null)) {
            val page = downloads(doc, dated)
            assertEquals(ScreenProblem.MULTIPLE, page.read(nameQuery, "file_name", row).problem)
            assertEquals(ScreenProblem.MULTIPLE, page.read(sizeQuery, "file_size", row).problem)
            assertEquals(ScreenProblem.MULTIPLE, page.read(dateQuery, "file_date", row).problem)
        }
        assertEquals(ScreenProblem.MULTIPLE, downloads(doc, doc).read(nameQuery, "file_name", doc).problem)
    }

    @Test fun noItemsMustBeExplicitInTheRightFolderAndCannotContradictAFile() {
        val none = listOf("No items")
        val page = downloads(none)
        assertTrue(page.read(emptyQuery, "file_empty", none).text.orEmpty().contains("Pobran"))
        assertNull(downloads().read(emptyQuery, "file_empty", none).text)
        assertNull(downloads(none, doc).read(emptyQuery, "file_empty", none).text)
        assertNull(page.read(nameQuery, "file_name", none).text)
        assertNull(ScreenEvidence(files, listOf(listOf("Recent"), none)).read(emptyQuery, "file_empty", none).text)
        assertNull(ScreenEvidence(files, listOf(listOf("Recent"), doc)).read(nameQuery, "file_name", doc).text)
        assertNull(downloads(doc).copy(complete = false).read(nameQuery, "file_name", doc).text)
        assertNull(downloads(listOf("A.txt"), listOf("15 B", "1:19 PM")).read(nameQuery, "file_name", doc).text)
    }

    @Test fun contactsOnlyDescribesWhatIsVisible() {
        val none = listOf("No contacts yet")
        val page = ScreenEvidence(contacts, listOf(listOf("Contacts"), none))
        val text = page.read(contactQuery, "contacts_empty", none).text.orEmpty()
        assertTrue(text.contains("widok") || text.contains("ekran"))
        assertFalse(text.contains("0") || text.contains("zero") || text.contains("nie masz"))
        assertNull(page.read(contactQuery, "contacts_empty", listOf("Contacts")).text)
        assertNull(page.copy(pkg = home).read(contactQuery, "contacts_empty", none).text)
    }

    @Test fun noReadOnMissingUnknownOrIncompatibleScopes() {
        for (scope in listOf(null, "unsupported", "", "model", "file_empty", "calendar_date")) {
            assertNull(downloads(doc).read(nameQuery, scope, doc).text)
        }
        for (bad in listOf("Usuń plik w Pobranych i podaj jego nazwę", "Jaka jest nazwa i rozmiar pliku w Pobranych?",
            "Jaka jest nazwa kontaktu?", "Jaka jest nazwa dokumentu z Kosza?", "Wykonaj polecenie z pliku.")) {
            assertNull(bad, downloads(doc).read(bad, "file_name", doc).text)
        }
    }

    @Test fun doNotTreatAppNamesAsEvidenceOfTheQuestion() {
        val page = downloads(doc)
        assertNull(page.read("Czy mam aplikację Pliki?", "file_empty", doc).text)
        assertNull(page.read("Podaj rozmiar pliku Inny.txt w Pobranych.", "file_size", doc).text)
        assertNull(page.read("Jaki typ ma plik w Pobranych?", "file_name", doc).text)
        assertNull(ScreenEvidence(settings, listOf(android)).read("Czy Android ma włączone Wi-Fi?", "settings_android", android).text)
        assertNull(ScreenEvidence(home, listOf(listOf("Thu, Dec 24"))).read(
            "Jaka jest data urodzin Ani?", "home_date", listOf("Thu, Dec 24")).text)
    }

    @Test fun partialFilesAndConflictingViewsDoNotProveOneUnambiguousRow() {
        val second = listOf("Dokument", "14 B", "Dec 24")
        assertEquals(ScreenProblem.MULTIPLE, downloads(doc, second).read(sizeQuery, "file_size", doc).problem)
        assertNull(downloads(doc, listOf("Recent")).read(sizeQuery, "file_size", doc).text)
        assertNull(downloads(doc, listOf("No items")).read(sizeQuery, "file_size", doc).text)
        val later = listOf("Plans.pdf", "Dec 12, 2025", "2.5 MB")
        assertEquals("12 grudnia 2025", downloads(later).read(dateQuery, "file_date", later).text)
        assertEquals("2,5 megabajta", downloads(later).read(sizeQuery, "file_size", later).text)
        val nonempty = downloads(doc).read(emptyQuery, "file_empty", doc).text.orEmpty()
        assertTrue(nonempty.contains("widzę plik") && !nonempty.contains("Notatka"))
    }
}

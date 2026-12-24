package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class MilaLanguageTest {
    private val fields = listOf("battery", "charging", "date", "time", "model", "android", "storage", "password")

    private fun expect(text: String, allowed: String?) {
        assertEquals(text, allowed, MilaLanguage.offline(text))
        assertEquals(text, listOfNotNull(allowed), fields.filter { MilaLanguage.permits(text, it) })
    }

    @Test fun voskCorrectionsNeedNoPunctuation() {
        expect("podaj datę nie jednak godzinę", "time")
        expect("która godzina nie jaki mam model telefonu", "model")
        expect("Która godzina, nie, jaki mam model telefonu?", "model")
        expect("Podaj mi datę. Wróć, chodziło mi o procent baterii.", "battery")
        expect("czy trwa ładowanie wróć chodziło mi o procent baterii", "battery")
        expect("jaka data poprawka godzina to znaczy wersja systemu", "android")
    }

    @Test fun anExplicitExclusionLeavesOnlyTheRequestedField() {
        expect("Nie potrzebuję daty. Którą mamy godzinę?", "time")
        expect("nie potrzebuję godziny podaj datę", "date")
        expect("Jaki jest model mojego telefonu, bez wersji systemu?", "model")
        expect("podaj godzinę bez daty", "time")
        expect("podaj wersję Androida a nie model telefonu", "android")
        expect("nie datę tylko godzinę", "time")
    }

    @Test fun localFreeSpaceForPhotosDoesNotReadPhotoContents() {
        expect("Ile miejsca zostało mi na nowe zdjęcia w pamięci telefonu?", "storage")
        expect("Ile mam jeszcze wolnego miejsca w telefonie na zdjęcia?", "storage")
        expect("ile miejsca na kolejne zdjęcia zostało w pamięci telefonu", "storage")
        for (text in listOf(
            "Ile miejsca zajmują zdjęcia w pamięci telefonu?",
            "Ile miejsca w pamięci telefonu zajmą nowe zdjęcia?",
            "Ile miejsca na zdjęcia zostało na dysku Google?",
            "Ile mam miejsca na zdjęcia na karcie SD w telefonie?",
            "Ile miejsca zostało na zdjęcia w telefonie mamy?",
            "Czy mam miejsce na zdjęcia w telefonie?",
            "Ile miejsca w telefonie na zdjęcia i filmy?"
        )) expect(text, null)
    }

    @Test fun prohibitionOrAmbiguityCannotBeRewrittenAsConsent() {
        for (text in listOf(
            "Nie potrzebuję daty", "Nie podawaj godziny", "nie czytaj mi daty",
            "nie jednak godzinę", "czy telefon się nie ładuje",
            "która godzina nie podawaj modelu telefonu", "Która godzina? Nie sprawdzaj.",
            "nie chcę daty jednak godzinę", "nie czytaj daty poprawka podaj godzinę",
            "podaj datę bez daty", "nie potrzebuję godziny która godzina",
            "jaki model telefonu bez zezwolenia", "podaj datę i godzinę",
            "podaj datę jednak", "nie datę tylko", "podaj model telefonu bez hasła",
            "wyślij wiadomość jednak godzinę", "ustaw alarm wróć podaj godzinę",
            "podaj datę poprawka nie podawaj godziny"
        )) expect(text, null)
    }

    @Test fun droppingWordsMayNotChangeWhoseDeviceOrAppWasMeant() {
        for (text in listOf(
            "Ile baterii mają słuchawki?", "Jaki jest model drugiego telefonu?",
            "która godzina na zegarku nie jaki model telefonu", "Ile baterii ma telefon taty?",
            "Podaj datę z kalendarza jednak godzinę", "Podaj datę jednak godzinę w Tokio",
            "Ile mam baterii w laptopie bez wersji systemu?", "Podaj model komputera, bez wersji systemu",
            "nie potrzebuję daty z Kalendarza podaj godzinę", "jaki model telefonu bez daty na zegarku"
        )) expect(text, null)
    }

    @Test fun onlineVetoAndConservativeOfflineVocabularyRemainDistinct() {
        for ((text, field) in listOf("A czy w tej chwili się ładuje?" to "charging",
            "Podaj mi datę, tylko dzisiejszą." to "date",
            "A jaką wersję systemu mam na nim?" to "android")) {
            assertNull(MilaLanguage.offline(text))
            assertEquals(listOf(field), fields.filter { MilaLanguage.permits(text, it) })
        }
    }

    @Test fun exclusionAlsoWorksWithOtherQuestionInflections() {
        expect("nie potrzebuję godziny jaką mamy datę", "date")
        expect("nie potrzebuję modelu telefonu jaką mamy wersję systemu", "android")
        expect("którą mamy godzinę bez daty", "time")
        expect("nie potrzebuję godziny jaki jest model telefonu mamy", null)
        expect("jaka data poprawka nie sprawdzaj jednak godzinę", null)
    }
}

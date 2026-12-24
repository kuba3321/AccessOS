package pl.accessos

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneSpeechTest {
    @Test fun namesPreserveOnlyTheRequestedFieldWithAnAudibleLeadIn() {
        assertEquals("Plik Lato kropka te iks te.", PhoneSpeech.fileName("Lato.txt"))
        assertEquals("Plik Plan.1 kropka pe de ef.", PhoneSpeech.fileName("Plan.1.pdf"))
        assertEquals("dwunasty grudnia", PhoneSpeech.fileDay("12 grudnia"))
    }

    @Test fun emulatorCanBeCopiedWithItsThreeUnderscores() {
        assertEquals(
            "małe litery, es de ka, podkreślenie, gie pe ha o en e, sześć cztery, " +
                "podkreślenie, iks, osiem sześć, podkreślenie, sześć cztery",
            PhoneSpeech.model("sdk_gphone64_x86_64")
        )
    }

    @Test fun technicalCodePreservesLeadingZeroAndNonLetterSeparators() {
        assertEquals(
            "wielkie litery, es em, myślnik, es, zero cztery osiem, be, ukośnik, de es",
            PhoneSpeech.model("SM-S048B/DS")
        )
    }

    @Test fun changesInCaseAreAudibleAndLetterOIsDistinctFromZero() {
        assertEquals(
            "wielka litera, o, zero, małe litery, iks igrek, kropka, wielkie litery, fał wu",
            PhoneSpeech.model("O0xy.VW")
        )
    }

    @Test fun naturalModelNamesRemainReadableAndOnlyCodesAreSpelled() {
        assertEquals("Pixel 9 Pro", PhoneSpeech.model("Pixel 9 Pro"))
        assertEquals("Samsung Galaxy, wielka litera, es, dwa sześć, Ultra",
            PhoneSpeech.model("Samsung Galaxy S26 Ultra"))
    }

    @Test fun dateUsesOrdinalDayGenitiveMonthAndFullSpokenYear() {
        assertEquals("czwartek, dwudziesty czwarty grudnia dwa tysiące dwudziestego szóstego roku",
            PhoneSpeech.date(LocalDate.of(2026, 12, 24)))
    }

    @Test fun leapDayUsesActualWeekdayAndPolishGenitive() {
        assertEquals("czwartek, dwudziesty dziewiąty lutego dwa tysiące dwudziestego czwartego roku",
            PhoneSpeech.date(LocalDate.of(2024, 2, 29)))
    }

    @Test fun compoundOrdinalsAndYearsAtCenturyBoundaries() {
        assertEquals("piątek, trzydziesty pierwszy grudnia tysiąc dziewięćset dziewięćdziesiątego dziewiątego roku",
            PhoneSpeech.date(LocalDate.of(1999, 12, 31)))
        assertEquals("sobota, pierwszy stycznia dwutysięcznego roku",
            PhoneSpeech.date(LocalDate.of(2000, 1, 1)))
        assertEquals("środa, drugi stycznia dwa tysiące drugiego roku",
            PhoneSpeech.date(LocalDate.of(2002, 1, 2)))
    }

    @Test fun exactTensAndTeensHaveNoSpuriousUnits() {
        assertEquals("poniedziałek, dwudziesty kwietnia dwa tysiące dwudziestego roku",
            PhoneSpeech.date(LocalDate.of(2020, 4, 20)))
        assertEquals("czwartek, trzynasty czerwca dwa tysiące trzynastego roku",
            PhoneSpeech.date(LocalDate.of(2013, 6, 13)))
    }
}

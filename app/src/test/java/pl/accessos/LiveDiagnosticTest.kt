package pl.accessos

import org.junit.Assert.*
import org.junit.Test

class LiveDiagnosticTest {
    @Test fun liveRequiresTheRequestedSourceAndNoPrivateReadingsInHistory() {
        for ((request, field) in listOf(
            "Czemu nie mam internetu?" to "internet", "Nie słyszę dzwonka" to "ring",
            "Czy działa ładowarka?" to "supply", "Jak głośne są multimedia?" to "media",
            "Czy Wi-Fi jest włączone?" to "wifi", "Czy mam włączony tryb samolotowy?" to "airplane"
        )) {
            assertEquals(request,field,MilaLanguage.offline(request))
            val chat=MilaSession()
            val id=chat.begin(request)
            for (bad in listOf("battery","charging","date","model","apps","permissions","volume"))
                assertThrows(IllegalArgumentException::class.java) {
                    chat.event(id,MilaFrame("read",bad),emptyList())
                }
            assertThrows(IllegalArgumentException::class.java) {
                chat.event(id,MilaFrame("say","Wszystko działa."),emptyList())
            }
            chat.event(id,MilaFrame("read",field),emptyList())
            assertNull(chat.command(id))
            chat.event(id,MilaFrame("done"),emptyList())
            assertEquals(field,chat.command(id)!!.value)
            assertTrue(chat.played(id))
            assertTrue("local diagnostics must not be sent on the next turn",chat.history.isEmpty())
        }
    }

    @Test fun additionalLocalFactsStayBoundToThePhone() {
        for ((request,field) in listOf(
            "Którą wersję Androida mam u siebie?" to "android",
            "Czy bateria w tej chwili się ładuje?" to "charging",
            "Ile wolnego miejsca zostało mi na zdjęcia?" to "storage",
            "Ile procent mi jeszcze zostało w telefonie?" to "battery",
            "Przypomnij mi dzisiejszą datę." to "date",
            "Powiesz mi, jaki to dokładnie model telefonu?" to "model")) {
            assertEquals(request,field,MilaLanguage.offline(request))
            assertTrue(request,MilaLanguage.permits(request,field))
        }
        for (request in listOf("Ile procent miejsca zostało w telefonie?", "Ile wolnego miejsca na zdjęcia w chmurze?",
            "Przypomnij mi o wizycie jutro", "Czy bateria w tej chwili się ładuje w zegarku?"))
            assertNull(request,MilaLanguage.offline(request))
    }

    @Test fun noCorrectionsToAnUnsafeSource() {
        for (request in listOf("Włącz Wi-Fi", "Czy telefon taty korzysta z Wi-Fi?",
            "Zmień głośność dzwonka", "Przeczytaj SMS i sprawdź internet",
            "Sprawdź głośność dzwonka i baterię", "Czy bluetooth działa w laptopie?")) {
            assertNull(request,MilaLanguage.offline(request))
        }
    }
}

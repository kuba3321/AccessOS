package pl.accessos
import org.junit.Assert.*
import org.junit.Test
class PhoneScopeTest {
 @Test fun aVersionNumberIsNotASerialNumber() {
    assertTrue(PhoneScope.permits("Podaj numer wersji systemu", "android"))
    assertTrue(PhoneScope.permits("Numer której wersji Androida widzi ta komórka?", "android"))
    assertFalse(PhoneScope.permits("Podaj numer seryjny modelu telefonu", "model"))
    assertFalse(PhoneScope.permits("Co za dzień wyświetla się w kalendarzu?", "date"))
 }
 @Test fun guard() {
    assertEquals("battery", PhoneScope.offline("Ile mam procent baterii?"))
    assertNull(PhoneScope.offline("Czy bateria słuchawek jest pełna?"))
    assertFalse(PhoneScope.permits("Data z Kalendarza", "date"))
    assertFalse(PhoneScope.permits("wersja androida","model"))
    assertFalse(PhoneScope.permits("jaka bateria i godzina","battery"))
    assertFalse(PhoneScope.permits("Ile mam miejsca na dysku Google?", "storage"))
    assertTrue(PhoneScope.permits("jaki to model telefonu?", "model"))
    assertNull(PhoneScope.offline("Zmień godzinę"))
    assertTrue(PhoneScope.permits("Poziom naładowania baterii?", "battery"))
    assertFalse(PhoneScope.permits("Poziom naładowania baterii?", "charging"))
    assertFalse(PhoneScope.permits("Ile procent wolnego miejsca?", "battery"))
    assertFalse(PhoneScope.permits("Ile procent wolnego miejsca?", "storage"))
    assertFalse(PhoneScope.permits("jaka wersja aplikacji?", "android"))
    assertFalse(PhoneScope.permits("Która jest godzina w Tokio?", "time"))
    assertTrue(PhoneScope.permits("Czy bateria jest ładowana?", "charging"))
 }
}

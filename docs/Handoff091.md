# AccessOS 0.9.1 · Prywatny krok i powrót

## Obsługa bez wzroku

Mila kończy zadanie przy chronionym, nieznanym lub obcym oknie. Zamyka sterowanie, naukę, rozpoznawanie i połączenie głosowe. Dopiero po potwierdzeniu zwolnienia nagrywarek lokalny głos informuje o wyłączeniu mikrofonu. Nie dyktuj haseł, kodów ani danych logowania. Samodzielnie obsłuż prywatny krok w systemie lub aplikacji.

Po powrocie do AccessOS na ekranie **Powrót do Mili** pierwszy przycisk **STOP. Anuluj i wróć** zamyka prośbę. Tak samo działa Wstecz. Kolejne elementy to nagłówek, instrukcja, **Sprawdź okno** i **Powtórz instrukcję**. W trakcie ręcznej obsługi prywatnego okna nie ma nakładki ani nasłuchiwania poleceń głosowych. Zablokowanie telefonu lub przerwanie usługi również anuluje oczekiwanie.

Po wybraniu **Sprawdź okno** AccessOS przechodzi do tła. Jednorazowo sprawdza widoczne okno po przełączeniu. Jeśli Android pokazuje ekran główny lub inną aplikację, próba kończy się odmową. Mila informuje lokalnie, czy widzi dozwolone okno. Nie potwierdza logowania ani poprzedniej czynności. Aby kontynuować, wróć do Mili i podaj nowe zadanie.

## Warunki techniczne

- [Privacy91](../app/src/main/java/pl/accessos/Privacy91.kt) unieważnia generację nagrywania i blokuje kolejne otwarcia. [Handoff91](../app/src/main/java/pl/accessos/Handoff91.kt) zamyka sesje na głównym wątku. Systemowy krok może rozpocząć wyłącznie właściciel bieżącego biletu po dodatnim wywołaniu zwrotnym i sprawdzeniu gotowości. Brak potwierdzenia w ciągu 2,5 s lub blokada ekranu wykluczają start. Błąd zwolnienia urządzenia trwale wyłącza nagrywanie w tym procesie.
- Rezerwacja obejmuje konstrukcję urządzenia, odczyt i zwolnienie. Samo zlecenie zatrzymania nie wystarcza. Przed każdą ramką bufora, transmisją i zakończeniem wypowiedzi w nawigacji kontrolowane są okno, sesja i zgoda. Zamknięcie gniazda nie cofnie pakietów przyjętych wcześniej przez sieć. Ochrona nie wykrywa wszystkich graficznych ani błędnie opisanych ekranów.
- [Powrót](../app/src/main/java/pl/accessos/Handoff91Navigation.kt) jest ograniczony do czasu pierwotnego zadania i maksymalnie dwóch minut. Sprawdza profil, zgodę, instalację, wersję, podpis, pakiet, odblokowanie oraz świeży widok. Nie ma ścieżki do dawnej decyzji ani do narzędzi modelu. Nie odtwarza gestu i nie uruchamia poprzedniej aplikacji. Android [moveTaskToBack](https://developer.android.com/reference/android/app/Activity#moveTaskToBack(boolean)) przenosi zadanie do tła. Dokumentacja Androida odczytana także przez Context7, bez potwierdzenia dokładnej wersji w indeksie. W projekcie compileSdk 36.

## Dowody i ograniczenia

[Testy JVM](../app/src/test/java/pl/accessos/Handoff91Test.kt) obejmują między innymi odcięcie bufora, konstrukcję nagrywarki, zwolnienie urządzenia, anulowanie, spóźnione zdarzenia, zmianę uprawnienia i jednorazowe sprawdzenie okna. W warsztacie 742 testy debug przeszły, w tym 15 nowych. W [pilocie 0.9.4](../dowody/0.9.4/README.md) zintegrowano ekran główny, manifest i warstwę tożsamości. Wariant debug na Androidzie 16 potwierdził blokadę uzyskiwania pozwoleń podczas autoryzacji bez aktywnego mikrofonu. Pozostaje sprawdzenie aktywnego dźwięku, gestów TalkBacka, wydajności odczytu okna podczas nagrywania, logowania, gniazda zdalnego i odsłuchu.

Do późniejszego odbioru na odizolowanym urządzeniu za osobną zgodą pozostaje próba z fikcyjnym ekranem. Przed zmianą kontroler mógł wysłać dalsze ramki po zaakceptowaniu pierwszej i zgubić komunikat przy zamykaniu zadania. Po zmianie sprawdź zatrzymanie rejestracji, brak pakietów po odcięciu, kolejność i słyszalność instrukcji, STOP, Wstecz oraz brak powtórzenia działania po powrocie i po przekroczeniu czasu. W razie problemu wyłącz sterowanie i nie uruchamiaj logowania przez starszą ścieżkę bez tej blokady.

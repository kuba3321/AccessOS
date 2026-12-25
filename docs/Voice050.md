# Mila 0.5.0 · Jak przerwać sterowanie

**Dotknij paska u dołu ekranu.** Możesz dotknąć napisu albo koralowego przycisku STOP po prawej. Oba miejsca przerywają pracę przy pierwszym kontakcie. Jeśli urządzenie pozwala na wibrację przycisków, wyczujesz krótki impuls. Po błędzie ten sam przycisk nadal służy do zatrzymania. Do kolejnej próby potrzebny jest nowy start.

Przy krótkim zadaniu Mila pomija zapowiedź postępu. Po dwóch sekundach może powiedzieć na przykład „Szukam.”. Jeśli etap zmieni się kilka razy, usłyszysz tylko ostatni z nich, najwcześniej po kolejnych pięciu sekundach. „Sprawdzam wynik.” oznacza trwającą kontrolę. Wynik lub przyczynę przerwania podaje oddzielnie usługa sterowania.

## Zakres integracji

[Panel](../app/src/main/java/pl/accessos/ControlPanel50.kt) i [zapowiedzi](../app/src/main/java/pl/accessos/ControlProgress50.kt) obsługują jedno zadanie na głównym wątku. Moduły nie czytają ekranu, nie uruchamiają mikrofonu, nie zapisują treści, nie mają klienta sieciowego ani zdalnej syntezy.

1. Usługa tworzy `ControlPanel50(service, onStop)`. Jeżeli `show()` zwróci `false`, kończy próbę. Wartość `true` oznacza przyjęcie widoku przez system i nadanie mu rodzica. Usługa czeka na pierwszy układ z ograniczonym czasem oczekiwania. Przed akcją sprawdza `ready`. Warunkiem gotowości jest dołączenie, włączenie i widoczny obszar STOP o wymiarach co najmniej 48 × 48 dp. Ten warunek nie wykrywa przesłonięcia przez obce okno.
2. Po `ControlProgress50(speak).start()` właściciel przekazuje identyfikator etapu do obu metod `stage(text)`. Funkcja `speak` ma zlecać krótką lokalną wypowiedź bez blokowania obsługi STOP. Czas liczymy od startu planowania zapowiedzi do jej zlecenia. Czas syntezy i odtwarzania wymaga osobnego pomiaru.
3. STOP i nieoczekiwane odłączenie paska unieważniają przycisk i jednokrotnie wywołują `onStop`. Właściciel unieważnia pracę, zamyka zapowiedzi i zatrzymuje już odtwarzany głos. Przed zwykłą odpowiedzią końcową również trzeba zamknąć zapowiedzi i wyciszyć poprzedni dźwięk. `panel.close()` zwalnia okno bez dodatkowego przerwania. Zamkniętych obiektów nie można uruchomić ponownie.

| Etap | Polski komunikat |
|---|---|
| `start` | Zaczynam. |
| `open` | Otwieram. |
| `check` lub inna wartość | Sprawdzam. |
| `search` | Szukam. |
| `scroll` | Przewijam. |
| `back` | Wracam. |
| `verify` | Sprawdzam wynik. |
| `wait` | Czekam na odpowiedź. |
| `error` | Wystąpił błąd. |

## Wygląd i dostępność

Nieruchomy pasek [Obsidian](Obsidian047.md) ma wysokość 76 dp i szerokość do 432 dp. Przycisk STOP ma docelowo co najmniej 116 × 60 dp. Po zwiększeniu skali pisma powyżej 1,3 znika dekoracyjny podpis „Mila”. Długi opis może zostać wizualnie skrócony. Pełny tekst pozostaje w etykiecie dostępności. W obrębie paska kolejność to „Stop. Przerwij sterowanie”, następnie opis etapu. Zmiany etapu nie wymuszają przejęcia fokusu ani automatycznego odczytu przez czytnik.

Okno `TYPE_ACCESSIBILITY_OVERLAY` korzysta z `FLAG_NOT_FOCUSABLE` i `FLAG_NOT_TOUCH_MODAL`. Dotyk poza paskiem należy do okna pod nim. Od API 30 układ uwzględnia paski systemu, wycięcie wyświetlacza i klawiaturę przez `setFitInsetsTypes`. Źródła dla projektu z compileSdk 36 i minSdk 28 stanowią [parametry okien Androida](https://developer.android.com/reference/android/view/WindowManager.LayoutParams), [dodawanie widoku](https://developer.android.com/reference/android/view/ViewManager) oraz [stan widoku](https://developer.android.com/reference/android/view/View). Context7 odnalazł bieżącą dokumentację Android Developers bez gwarancji zgodności wersji. Natywny układ wykorzystuje lokalne komponenty z [IceStyle.kt](../app/src/main/java/pl/accessos/IceStyle.kt).

## Dowody i ograniczenia

Próbę wykonano na bazie `ab60638` w oddzielnym katalogu. Przed wdrożeniem test zegara wykazał brak „Szukam.” po dwóch sekundach. Sześć z siedmiu testów panelu wykryło brak obsługi okna. Po wdrożeniu przeszło 439/439 testów JVM, w tym [7 testów zegara](../app/src/test/java/pl/accessos/ControlProgress50Test.kt) i [7 testów okna](../app/src/test/java/pl/accessos/ControlPanel50Test.kt). Wykonano `gradlew.bat --offline --max-workers=2 -x checkSpeechModels testDebugUnitTest` oraz `lintDebug` z tymi samymi opcjami. Lint zgłosił 0 błędów, 28 ostrzeżeń w aplikacji i 2 w aplikacji testowej, wszystkie poza nowymi plikami.

Testy korzystają z zegara sterowanego ręcznie i zastępczego okna. Bez użycia ADB, kont, usług, syntezy, głośnika, Samsunga i TalkBacka. Narzędzia Figma i Kombai były widoczne w sesji. Wykorzystano istniejącą specyfikację i natywny przycisk, bez łączenia z prywatnymi projektami i bez przesyłania treści.

### Scenariusze do sprawdzenia w izolowanym środowisku z fikcyjną aplikacją

- Widoczność STOP przy powiększonym tekście, po obrocie i przy dolnej nawigacji systemowej. Środek ekranu pozostaje dostępny.
- Szybki wynik, dłuższe zadanie i zmianę etapu. Zmierzyć pierwszy słyszalny dźwięk i koniec poprzedniej wypowiedzi.
- Dotknięcie etykiety, przycisku i miejsca poza paskiem w osobnych próbach. Zatrzymanie ma działać również po awarii modelu. Po STOP sprawdzić ciszę, spóźnioną odpowiedź, brak dalszych działań i możliwość świadomego rozpoczęcia nowej próby.
- Odmowę pokazania paska i jego utratę. Sterowanie nie może trwać bez dostępnego STOP.

## Plan drugiej rundy · Centrum integracji

1. Utrwalić w testach JVM warunki dostępności każdej funkcji. Blokada telefonu wyłącza wszystkie propozycje, zgoda na sprawy i zgoda na sterowanie są niezależne. Sprawdzić również przerwane odtwarzanie informacji i polecenia panelu poczty.
2. W `IntegrationHub50.kt` zebrać wyłącznie stan uprawnień, dostępności usług i zgód. Wymagać podpisanej Pracowni, wydania pilot lub mobileQa i Androida 13 lub nowszego. Wycofać obsługę Gmaila w rozmowie z początkiem 1 lutego 2027 roku w Warszawie. Zachować ręczną obsługę poczty.
3. W `DailyActivity.kt` dodać dostęp do centrum, odsłuch stanu, osobną zgodę po pełnej zapowiedzi, ustawienia Androida, odłączenie konta w aplikacji i wskazanie sposobu cofnięcia dostępu po stronie Google. Zaktualizować wyszukiwanie, odczyt wątku i odczyt własnego tekstu.
4. Powtórzyć testy JVM oraz lint, sprawdzić linki i przekazać osobny commit do recenzji. Integrację z usługą i odczytami sprawdza koordynator.

## Moje sprawy → Integracje i sterowanie

[Centrum integracji](../app/src/main/java/pl/accessos/DailyActivity.kt) odczytuje stan sterowania, spraw w rozmowie, powiadomień, kalendarza i testowego Gmaila. Przycisk **Przeczytaj stan integracji** sprawdza połączenia ponownie. **Stop i powrót** pozostaje pod przewijaną treścią i ma pierwszeństwo przed nagłówkiem w kolejności dostępności.

Wybierz **Ustaw sterowanie w rozmowie**. Po odtworzeniu całej informacji możesz nacisnąć **Zgadzam się na sterowanie w rozmowie**. Przerwanej informacji możesz posłuchać ponownie. Mila korzysta z polecenia i etykiet w testowej Pracowni. Przesyła je przez serwer Mili do Qwena przez punkt dostępu w Singapurze. Przetwarzanie może odbywać się również w innych krajach. Do próby używaj tylko fikcyjnych danych. Podczas pracy dotknięcie paska u dołu przerywa zadanie.

Wyłączanie sterowania jest dostępne od razu. Uprawnienie Androida można cofnąć osobno przez **Otwórz ustawienia dostępności**. Centrum prowadzi również do zmiany dostępu do powiadomień i kalendarza. Ustawienia otwiera użytkownik. Żaden przycisk nie przyznaje automatycznie uprawnień systemowych.

[Lista funkcji dla rozmowy](../app/src/main/java/pl/accessos/IntegrationHub50.kt) jest pusta przy blokadzie. Zawiera wyłącznie nazwy dostępnych funkcji. Stan połączeń ustalamy bez odczytu treści powiadomień, kalendarza i poczty.

| Funkcja | Warunki po odblokowaniu |
|---|---|
| Sterowanie | Osobna zgoda, wydanie pilot albo mobileQa, API od 33, zgodny podpis Pracowni i połączony NavService |
| Powiadomienia | Zgoda na sprawy w rozmowie, dostęp przyznany przez Androida i połączony odbiornik |
| Kalendarz | Zgoda na sprawy w rozmowie i odczyt kalendarza |
| Propozycja | Zgoda na sprawy w rozmowie. Zapis nadal wymaga potwierdzenia |
| Gmail | Zgoda na sprawy w rozmowie i aktywna sesja do końca stycznia 2027 według czasu warszawskiego. Potem wyłącznie z panelu |

### Poczta

Przed autoryzacją panel wyjaśnia zakres odczytu całej skrzynki i ustawień Gmaila, ograniczenia samej aplikacji oraz deklarację ograniczonego wykorzystania danych. Źródła to [zakresy Gmail API](https://developers.google.com/workspace/gmail/api/auth/scopes) i [reguły Limited Use](https://developers.google.com/workspace/workspace-api-user-data-developer-policy). Odłączenie Gmaila w Mili kończy bieżącą sesję. [Cofnięcie zgody na koncie Google](https://support.google.com/accounts/answer/13533235?hl=pl) jest osobną czynnością.

Wyszukiwanie przyjmuje słowa i adresy bez operatorów. Puste pole wybiera odebrane. **Przeczytaj wątek** przekazuje wyłącznie numer i pustą frazę. Zero albo puste pole numeru oznacza poprzedni wybór lub pierwszy wynik. **Odczytaj mój tekst** wymaga własnego tekstu. Nie ma przycisków automatycznego skrótu, wykrywania terminu i porównania.

### Wynik drugiej rundy

Przed wdrożeniem na bazie `a871f91` siedem z ośmiu testów wykazało brak reguł i obsługi zapowiedzi. Dwa dodatkowe przypadki odtworzyły awarię syntezy i podwójne zgłoszenie zakończenia. Po zmianie 449/449 testów JVM przeszło bez pominięć, w tym [10 testów centrum](../app/src/test/java/pl/accessos/IntegrationHub50Test.kt). Skompilowano Kotlin dla debug, mobileQa i pilot. Lint debug zgłosił 0 błędów oraz 28 ostrzeżeń w aplikacji i 2 w aplikacji testowej. Kompilator zgłosił rozbieżność wersji XML narzędzi SDK. Nie zmieniano narzędzi ani zależności. Rozszerzenia Kotlin pochodzą z dostępnego już core-ktx 1.2.0. Ustawienia i dostęp odbiornika sprawdzono w dokumentacji [Settings](https://developer.android.com/reference/android/provider/Settings) i [NotificationManager](https://developer.android.com/reference/android/app/NotificationManager).

To próby reguł, argumentów panelu i lokalnej wypowiedzi z zastępczym odtwarzaczem. W tej rundzie nie uruchamiano urządzeń, dostępu do kont ani usług. Obsługę `thread` w parserze i odrzucanie operatorów przez czytnik Gmaila po zmianach innych wykonawców należy sprawdzić w zintegrowanej wersji. Na izolowanym urządzeniu pozostają do sprawdzenia kolejność fokusu, przerwanie informacji przed zgodą, powrót z ustawień, odblokowanie oraz działanie czytnika z wycofanym dostępem.

## Po integracji

[Odbiór na emulatorach, zakres prób i pozostałe ograniczenia](../dowody/0.5.0/README.md).

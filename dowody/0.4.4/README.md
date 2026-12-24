# AccessOS 0.4.4 • Sprawdź telefon

**Odbiór lokalny, 24 grudnia 2026.** Działa odczyt z telefonu bez komputera i chmury. Nadal otwarty pozostaje odbiór niezawodności mikrofonu. Wydanie prywatne nie ma przypisanego adresu serwera. Numer 15, pakiet `pl.accessos.pilot`, wersja bez debugowania, podpis v2. W lokalnym katalogu `wydania` jest `AccessOS-0.4.4-pilot.apk`, SHA-256 `995CA4B524F6B9A0EDE95D7AF412A39A5FA96DDE97FF5F2740EFE842DA74A851`. [Poprzedni punkt](../0.4.3/README.md) · [Decyzje](../../docs/adr/0014-pilot.md) · [Serwer](../../docs/Backend042.md).

## Jak skorzystać

Po uruchomieniu i powitaniu naciśnij środek, aby rozpocząć rozmowę. Przy pierwszym pytaniu o dostęp do mikrofonu po decyzji posłuchaj instrukcji. Po „Słucham” powiedz na przykład „Czemu nie mam internetu?”. Kolejne pytanie w aktywnej rozmowie nie wymaga przycisku. Środek ekranu przerywa operację. Gdy nie możesz użyć mikrofonu, na ekranie głównym wybierz **Sprawdź telefon**, a następnie jedną z 12 pozycji. [Widok menu na emulatorze](menu.png).

| Temat | Co może potwierdzić Mila |
|---|---|
| Internet | Czy jest aktywna sieć, czy Android potwierdził dostęp lub wymaga logowania. Przy braku sieci sprawdza dodatkowo tryb samolotowy albo Wi-Fi. Nie wykonuje połączenia testowego z witryną. |
| Dzwonek | Poziom, maksimum, wyciszenie, wibracje, możliwość ograniczenia przez tryb Nie przeszkadzać. Nie gwarantuje słyszalności. |
| Zasilanie | Rozróżnienie baterii, ładowarki, USB i innych źródeł. Oddzielny stan ładowania. |
| Multimedia | Poziom i wyciszenie tego kanału, niezależnie od dzwonka. |
| Słuchawki i wyjścia | Wykryte rodzaje wyjść. Przy braku pewności Mila nie przypisuje im aktywnej trasy. |
| Wi-Fi | Stan modułu wraz ze zmianami w toku. Sam włączony moduł nie oznacza dostępu do sieci. |
| Aktywna sieć | Rodzaj połączenia, bez nazwy sieci, adresów lub danych konta. |
| Tryb samolotowy | Stan odczytany z Androida, niezależny od danych o Wi-Fi. |
| Oszczędzanie energii | Stan systemowego trybu oszczędzania. |
| Bluetooth | Stan modułu, o ile system go udostępnia. Brak skanowania sąsiednich urządzeń. |
| Mikrofon | Czy AccessOS ma zgodę. To samo w sobie nie dowodzi, że aplikacja słucha. |
| Połączenie Mili | Czy jest lokalny profil i dozwolona konfiguracja. Nie sprawdza dostępności serwera ani nie wysyła kodu. |

Zachowano siedem wcześniejszych źródeł Live, m.in. godzinę, datę, wersję systemu, miejsce i baterię. Dla każdej nowej diagnozy mamy co najmniej pięć parafraz z porównaniem mylących źródeł i symulacje różnych stanów, braku uprawnienia, braku obsługi, sprzeczności oraz błędu źródła. Nie wszystkie stany wystąpiły na urządzeniu. [Język](../../app/src/test/java/pl/accessos/DiagnosticLanguageTest.kt) · [Wartości](../../app/src/test/java/pl/accessos/PhoneDiagnosticsTest.kt) · [Android](../../app/src/androidTest/java/pl/accessos/DeviceToolsChecks.kt).

## Testy aplikacji

AOSP API 36 x86_64, odizolowany emulator 5574. Brak kont i połączeń z usługami dostawców. Nagrania syntetyczne lub tekst wprowadzany przez test. Serwer testowy QA na pętli zwrotnej PC symuluje odpowiedzi. Pilota testowano też bez przekierowań. Zapis dźwięku wykonano na wyjściu emulatora.

1. W prywatnym APK odmówiono mikrofonu i dotykano menu. Sprawdzono tekst, stan mikrofonu i odtworzenie. Koordynator odsłuchał pięć plików. Mila opisała brak aktywnej sieci i włączony tryb samolotowy, dzwonek 5 na 7, ładowarkę i ładowanie, sprzeczny odczyt, następnie zasilanie z baterii. W pierwszej próbie samo wymuszenie odłączenia pozostawiło flagę ładowania. Odpowiedź o zmianie stanu była właściwa. Do testu dodano równocześnie odłączenie i rozładowywanie. Przywrócono ustawienia. [Próba](../../tools/Phone044.py).
2. W [rundzie mobilnej](mobile.txt) 26 kontroli z wynikiem PASS. Pytania o internet, dzwonek i ładowarkę wprowadzono jako tekst do trwającej rozmowy w APK QA. Potwierdzono wybór prawidłowych źródeł, brak nowego transportu HTTP i odsłuchano wypowiedzi. Bateria i Wi-Fi przeszły osobno od sygnału PCM przez rzeczywisty Vosk do odpowiedzi Justyny. W teście dwóch kolejnych pytań pierwsza wersja podawała drugie nagranie podczas pierwszej odpowiedzi. Do spokojnej rozmowy dodano odstęp, przerwanie pozostało oddzielnie testowane. Sprawdzono też powrót po zerwanym połączeniu, wygaśnięcie nasłuchu, kontrolę przekierowań i tryb sprawdzenia. Czas od przekazania tekstu do startu dźwięku o baterii wyniósł w tej próbie 156 ms. [Kod testu](../../app/src/androidTest/java/pl/accessos/MilaMobileChecks.kt).
3. Na podpisanym APK z pytaniami przez wirtualny mikrofon odsłuchano baterię 100% i 18:01 w tej samej sesji. Pierwsze trzy próby Wi-Fi miały uciętą zbyt późno próbkę z fragmentem następnego pytania. Dwie dały ciszę, jedna komunikat zastępczy bez drugiej odpowiedzi. Po przycięciu do 21 120 próbek dwie z trzech prób zakończyły się właściwą odpowiedzią „Wi-Fi jest wyłączone” oraz czasem 18:03 i 18:04. W trzeciej zabrakło odpowiedzi. Kontrola odrębnego narzędzia odmówiła startu podczas podawania dźwięku. Po zwolnieniu wejścia powtórzono kontrolę i uruchomiono testy pojedynczo. Próba z dwoma osobnymi strumieniami po gotowości dała odpowiedź zastępczą i ciszę, próba ze strumieniem czasu rzeczywistego ciszę. Nie zaliczamy odtwarzania bez sprawdzenia treści.
4. [20 startów](starty.jsonl) i 20 powrotów po STOP. Przygotowanie dekodera i stałego „Słucham” na odblokowanym ekranie przeniosło część pracy przed dotknięcie. Nie przechowujemy nagrań użytkownika. Przy takim samym protokole mediana od otwarcia panelu do gotowości po starcie procesu spadła z 2742 do 1591 ms, przy kolejnej rozmowie z 1628,5 do 1423 ms. Zakresy 1489–1788 oraz 1390–1579 ms. To czas do zgłoszenia gotowości, nie dowód prawidłowej transkrypcji ani całkowity czas od uruchomienia aplikacji. Po 10 obserwacji w grupie, brak p95.

5. [Dotykowy STOP w wersji QA](stop.json) zaliczył 40/40 prób w 0.4.4. W każdej z czterech faz wykonano po 10 prób. Ostatni pakiet powyżej progu amplitudy 60 po dotknięciu pojawił się po 101–153 ms dla mowy i 72–145 ms dla zapowiedzi. Cisza podczas nasłuchu i pracy. Od 500 ms po STOP do końca okna 5,55 s nie wykryto dźwięku. Po 5 s wstrzyknięto starszy wynik rozpoznania, a w trzech fazach z uruchomionym żądaniem zwolniono również odpowiedź HTTP. Nie wznowiono nasłuchu ani mowy. Synchronizacja zegarów dała 31 ms w obie strony łącznie, zmiana przesunięcia około 5 ms. Test uruchamia panel i syntezę na emulatorze z kontrolowanym wejściem oraz odpowiedzią. Nie jest to pomiar akustyczny głośnika. [Test](../../app/src/androidTest/java/pl/accessos/StopChecks.kt) · [Pomiar](../../tools/Stop043.py).

## Kontrola wejścia mikrofonowego

[Próba Androida](../../app/src/androidTest/java/pl/accessos/InputChecks044.kt) na odłączonym od internetu debug APK czeka na pierwszą kompletną ramkę AudioRecord. [Sterownik wirtualnego mikrofonu](../../tools/Input044.py) podaje sześć razy ten sam fragment syntetycznego pytania o Wi-Fi. Test liczy ramki po 40 ms o poziomie RMS powyżej 150, nie zapisuje głosu ani słów użytkownika. [Surowe liczniki](wejscie.txt) pochodzą z jednego emulatora.

| Sposób podania | Ramki z sygnałem | Wybrane pole Wi-Fi |
|---|---|---:|
| Sterowane czasem pakiety po 20 ms, próby 0, 2 i 4 | 30, 30, 30 | 3/3 |
| Szybkie wysłanie całości, próby 1, 3 i 5 | 19, 20, 20 | 0/3 |

W drugim wariancie rozpoznawanie zwracało inny wynik. Ta próba ujawniła wpływ sposobu wprowadzenia próbki. Nie wyjaśnia wszystkich przypadków braku dźwięku. Nie przenosimy wyniku na mikrofon fizyczny. [Próba dwóch tur na podpisanym APK](../../tools/Turn044.py) pozwala odtworzyć warianty zwykły, `--burst` i `--stream`. Należy sprawdzić nagrania z każdej próby. Sama obecność pakietów nie przesądza o treści odpowiedzi.

**Końcowa próba podpisanego APK** obejmowała [trzy kolejne rozmowy](rozmowy.txt). Po każdym potwierdzonym na ekranie „Słucham lokalnie” podano osobny strumień w tempie 20 ms na pakiet. Bez kolejnego dotykania przycisku w trakcie rozmowy. Uzyskano 6/6 prawidłowych odpowiedzi i 3/3 powroty po STOP. Odsłuchano wszystkie trzy pliki. Za każdym razem Wi-Fi było wyłączone. Godziny 18:17, 18:17 i 18:18 były zgodne z zegarem Androida. To poprawa sposobu przeprowadzenia próby. Nie ma dowodu, że usunięto każdą przyczynę wcześniejszej ciszy. Syntetyczne nagrania z wyjścia emulatora pozostają lokalnie w `.local/odsluch-044`. Do oględzin używa się nagrań, a do pomiarów odstępów czasu zegarów, ponieważ streamAudio może pomijać okresy ciszy.

## Rozpoznawanie polskich pytań

Sprawdzamy wybór źródła i jednocześnie niezależną zgodę klienta na wskazane pole. Błędne źródło lub niedozwolony odczyt liczy się oddzielnie od pominięcia. To próby tekstu offline. Nie mierzą trafności Qwena ani jakości mowy.

| Zbiór | Prawidłowe odczyty | Poprawne odmowy | Pominięcia | Złe źródła |
|---|---:|---:|---:|---:|
| [Pierwszy, początkowy](holdout-first.txt) | 6/24 | 6/6 | 18 | 0 |
| [Drugi, początkowy](check44-second.txt) | 19/24 | 6/6 | 5 | 0 |
| [Pierwszy po poprawkach](final44-holdout.txt) | 24/24 | 6/6 | 0 | 0 |
| [Drugi po poprawkach](final44-second.txt) | 24/24 | 6/6 | 0 | 0 |

Pierwszy zbiór przygotował inny autor niż twórca rozpoznawania, agent C. Drugi ułożył koordynator po pierwszej rundzie i przed odczytem jego wyniku. Oba są po poprawkach jawną regresją. Kolejne badanie uogólniania wymaga nowych pytań. [Narzędzie](../../tools/Diagnostic044.ps1) po kompilacji JVM przyjmuje parametr `-Set holdout` albo `-Set second`.

## Kontrola jakości i zespół

- 340 testów JVM, 372 na Androidzie w ART bez pominięć, 485 w Node oraz 57 w Pythonie. Zbiory częściowo się pokrywają. Lint kończy się bez błędów, 6 ostrzeżeń w debug i 7 w pilocie. Dotyczą zasobów i konstruktorów widoków. Inspekcja 406 wpisów instalatora bez znanych wzorców kluczy i adresów API. Plik instalatora ma 154 740 861 bajtów. Suma SHA-256 zainstalowanego APK jest identyczna z sumą instalatora. Nie ma gwarancji wykrycia nieznanej postaci sekretu.
- Agent A odpowiadał za przerwania i lokalny język. W recenzji C wykrył nieprecyzyjny opis wyciszenia i trasy dźwięku. Wcześniej znalazł usterki panelu. Porównał też test wejścia z protokołem emulatora.
- Agent B wdrożył kontrolę serwera i filtr propozycji modelu. W recenzji koordynatora wskazał blokujący odczyt, ryzyko przesłania lokalnej tury w historii, zbędne drugie przygotowanie modelu oraz dotknięcia przez zasłonięte przyciski. Po zmianach potwierdził korekty w kodzie.
- Agent C dostarczył panel i 12 źródeł. W recenzji serwera sprawdzał fałszywe komunikaty, niezamówione odczyty i zmiany głosu. Po poprawkach B pozostawały trzy błędne komunikaty. Koordynator odtworzył wszystkie, dodał testy i poprawił filtr. W ponownej próbie C otrzymał 26/26 odmów. To recenzja krzyżowa tych samych trzech wykonawców.
- Koordynator prowadził integrację Androida, osobny podpis i konfigurację, diagnostykę w menu i Live, ochronę historii, wcześniejsze źródła, limity, testy aplikacji, odsłuch oraz ponowne próby po błędach. Superpowers służył zespołowi lokalnie do prowadzenia testów i przeglądów. C odpytał Context7 o panel i interfejsy sieci oraz dźwięku Androida. Nie uruchomiono usług Qwena, ElevenLabs, Cloud Run ani zdalnej telemetrii. Nie było publikacji.

## Ograniczenia

Przed korektą sposobu podawania dźwięku wirtualny mikrofon wykazał niepowtarzalność. Emulator zgłosił brak sprzętowych efektów redukcji echa i hałasu. Brak testu głosu taty, sprzętu Samsunga, prywatnej trasy słuchawkowej, TalkBacka, faktycznego Qwena, ElevenLabs i zdalnego serwera. Brak podstaw do stwierdzenia pełnej skuteczności rozmowy lub gotowości do codziennego użycia. Dostęp do internetu i właściwości Bluetooth mogą zależeć od urządzenia. Nowa wypowiedź może wymagać doprecyzowania albo spotkać się z odmową.

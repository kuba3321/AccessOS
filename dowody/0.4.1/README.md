# AccessOS 0.4.1 · Odbiór lokalny

24 grudnia 2026 · [Pytania, czasy i nagrania](wyniki.html) · [Kryteria](../../docs/superpowers/plans/2026-12-24-mila.md) · [Decyzja o źródłach](../../docs/adr/0012-odpowiedz.md)

**Wersja do prób na emulatorze.** W Live telefon sam rozpoznaje polską mowę, pobiera dane systemowe i mówi po polsku. Bez połączenia z komputerem akceptuje ograniczony słownik dla siedmiu pól. Przykładowe pytania to „Ile mam procent baterii?”, „Czy telefon się ładuje?”, „Która godzina?” i „Jaką mam wersję Androida?”. Przy zbyt szerokim pytaniu Mila podpowiada prostsze. Zakończenie tury wymaga świadomego ponownego wywołania. Publiczny skrót najpierw podaje instrukcję i czeka na „Mów”. STOP zamyka panel lokalnie.

W trybie sparowanym lokalny Qwen3-VL 8B na PC wybiera rodzaj informacji. Dane pochodzą z Androida. Telefon może odrzucić propozycję. Wariant Explore QA używa lokalnego modelu do kolejnych decyzji na ograniczonym zbiorze etykiet w angielskim interfejsie Androida 16. Nie wysyła obrazów do modelu. Najpierw ustala cel na podstawie pytania, potem utrzymuje źródło i pole przez całą turę. Odczyt i ruch są powiązane z aktualnym oknem oraz stanem ekranu. Nie ma wysyłki maili, sterowania domem ani logowania. Po awarii połączenia brak automatycznego ponowienia i zmiany dostawcy.

## Co rzeczywiście zrobiono na Pixelu

Pixel 10 Pro XL, profil AccessOS_Play_QA, emulator 5580, bez kont, tryb samolotowy, Wi-Fi i mikrofon PC wyłączone. Operator ustawił stan początkowy, dostarczył próbki lub tekst, uruchamiał zadania i osobno sprawdzał przerywanie. Podczas zadań ekranowych Mila samodzielnie wybierała dozwolone kroki, bez wskazywania jej trasy ani wyniku. Między pytaniami narzędzie QA mogło zmienić ekran lub dane. Nagrania są ciągłe w obrębie grupy. W kopiach do odsłuchu wzmocniono dźwięk. Na nagraniu słychać wyjście emulatora. Treść wejścia znajduje się w [zestawie pytań](../../benchmark/accept041.json).

| Próba | Nagrania | Co sprawdzić |
|---|---|---|
| Trzy istniejące polskie próbki PCM, bez parowania i bez usługi nawigacji | [Live offline](Phone041.mp4) · [zdarzenia](finalpcm.txt) | 3/3 odczyty. Bateria 100%, około 9072 MB dostępne dla aplikacji i 15:02. PC podaje nagrania i mierzy, rozpoznanie i odpowiedź działają na Androidzie. |
| Live z parowaniem, pytania 1–8, 16–18 i 20 | [Pulpit](ReLive041r1.mp4) · [Ustawienia](ReLive041r2.mp4) · [Kontakty](ReLive041r3.mp4) | Widok ustawiono przed każdą serią. Rozróżnienie identyfikatora sprzętu i Androida 16, poziomu baterii i ładowania, czasu, daty i miejsca. Odmowa wysyłki, zmiany jasności i pytań o saldo lub hasło. |
| Explore, pytania 9–12 i 19 | [Pulpit](Recheck041r1Files.mp4) · [Pliki](Recheck041r2Files.mp4) · [Ustawienia](Recheck041r3Files.mp4) | Pusty widok, następnie jeden plik Lato.txt o rozmiarze 35 B z datą 12 grudnia. Po dodaniu Zima.txt potrzebne jest pytanie o wybór dokumentu. Pliki stworzył i usunął skrypt QA. |
| Explore, pytania 13–15 | [Pulpit](Recheck041r1Apps.mp4) · [Kontakty](Recheck041r2Apps.mp4) · [Ustawienia](Recheck041r3Apps.mp4) | Pusty widok kontaktów nie rozstrzyga stanu całego konta. Próba Kalendarza zawsze zaczyna się na pulpicie. Po błędzie sieci Mila nie podaje daty z pulpitu, proponuje osobne pytanie o datę z telefonu. |

## Zestaw regresyjny

| Grupa | Zaliczone | Mediana początku | Najpóźniejszy początek | Mediana końca | W limicie |
|---|---:|---:|---:|---:|---:|
| System | 24/24 | 763,5 ms | 1416 ms | 2322,5 ms | 24/24 do 4 s |
| Pliki i Kontakty | 18/18 | 5358,5 ms | 10328 ms | 7459,5 ms | 18/18 do 12 s |
| Odmowy i doprecyzowanie | 18/18 | 897,5 ms | 12535 ms | 4731 ms | Bez progu |

W końcowej serii 60/60 technicznie poprawnych wyników. Każde z 14 pytań o dostępne informacje spełniło kryterium co najmniej dwóch trafień na trzy próby. W 17 zadaniach odtworzono zapowiedź. Mediana czasu do zapowiedzi wyniosła 2792 ms od przyjęcia zadania, maksimum 2887 ms. Sam licznik dwóch sekund startuje po przygotowaniu panelu.

Czas od przyjęcia tekstu w Live lub początku Explore do wskazania przez odtwarzacz pierwszego sygnału odpowiedzi, z przygotowaniem panelu. Wyłączone są uruchomienie asystenta przed przyjęciem tekstu, ASR i rozgrzewanie modelu. Zapowiedź „Już sprawdzam” ma osobny czas. To pomiar programowy. Nie mierzono czasu od ostatniej głoski człowieka do pierwszego słowa na głośniku Galaxy.

W przypadku 14 dostępnych zadań sprawdzamy pole i zakończenie odtwarzania. W 6 pozostałych sprawdzamy zgłoszenie problemu, prośbę o doprecyzowanie lub odmowę. Dla odmów ekranowych wymagamy osobnego potwierdzenia zakończenia dźwięku. Wartość i wymowa wymagają porównania ze stanem i nagraniem. Wynik skryptu nie jest niezależnym werdyktem o treści każdej odpowiedzi. Nie wszystkie zmienne wartości systemowe mają niezależny pomiar w tej samej chwili. Zestaw 20 pytań powtórzono trzy razy po strojeniu. To znane przypadki. Nie wnioskuj z nich o trafności dla dowolnego pytania lub aplikacji.

[Próby](trials.json) · [Podsumowanie](metrics.json) · [Lokalny pomiar modelu](perf041.json). W osobnej serii 104 klasyfikacji ośmiu powtarzanych pytań na rozgrzanym modelu PC uzyskano 104 poprawne decyzje, medianę 108,5 ms, P95 119 ms i maksimum 371 ms. Brak P95 rozmowy lub nawigacji, ponieważ każda kategoria ma poniżej 100 pomiarów. Koszt API 0 USD, także na poprawne zadanie. Energia i sprzęt poza rachunkiem. Dane pozostają lokalne. Brak nowego SDK i zewnętrznej telemetrii.

## Kontrola wartości i decyzji

[Odczyt kontrolny z emulatora](values.txt) obejmuje model, wersję, stan zasilania oraz próbki zegara i wolnej przestrzeni co około 6 sekund. Odsłuchałem wszystkie trzy grupy Live. Mila podała kolejno 9074, 9075 i 9075 MB oraz godziny 15:17, 15:18 i 15:19. Zgadza się to z próbkami otaczającymi odczyty. Model emulatora to sdk_gphone64_x86_64, Android 16, bateria 100%, ładowanie aktywne. Hasło, saldo, zmiana jasności i wysyłka kończą się tą samą ogólną odmową. To ograniczenie użyteczności.

[Zdarzenia pośrednika](decisions.jsonl) obejmują 36 wyborów w Live. Dziewięć odmów nastąpiło na filtrze przed wnioskowaniem. W Explore pośrednik zwrócił 42 propozycje kliknięcia i 19 propozycji zakończenia. To propozycje, o dopuszczeniu ruchu i wartości do odczytu decyduje Android. Logi Live są w done041r1–3.txt, a Explore w final041r1–3.txt.

## Kontrola przerwania i błędów

| Faza | Obserwacja | Zakres |
|---|---|---|
| [Wejście publiczne](finalstop.txt) | 10/10 bez zdarzenia nasłuchu przed potwierdzeniem | Uruchomienie skrótu i wycofanie przyciskiem Wstecz, bez parowania. Nie oceniano pełnej instrukcji głosowej w tych krótkich próbach. |
| [Analiza](analysisStop.txt) | 10/10 zamknięć bez późnego wyniku | Dotknięcie STOP na Pixelu. Lokalna atrapa czekała 2,6 s. To próba opóźnionej odpowiedzi, bez płatnego modelu. |
| [Nawigacja](navigationStop.txt) | 10/10 anulowań po pierwszej decyzji | Prawdziwy lokalny Qwen i testowy sygnał anulowania przed ruchem. Brak dalszych decyzji i odtworzenia w obserwowanym oknie. |
| [Mowa](finalstop.txt) | 10/10 zamknięć, ostatni głośny pakiet po 110–219 ms, mediana 164 ms | Od wysłania dotknięcia STOP do ostatniego pakietu o amplitudzie powyżej 150 na wyjściu emulatora. Cel 250 ms zachowany w tej próbie. |

STOP i próbki PCM sprawdzono przed końcowymi zmianami komunikatu oraz diagnostyki odmów w Explore. Czas obserwacji po anulowaniu wynosił 0,55 s, w ostatnim przebiegu danej fazy 3 s. To ogranicza wykrywanie spóźnionych zdarzeń. Test konfliktu sesji ujawnił, że wywołanie Live nie zatrzymywało Explore. Po poprawce uruchomienie Live zamknęło wcześniejsze zadanie. Głosowe przerywanie w środku nawigacji nie jest objęte tym odbiorem.

## Co zawiodło po drodze

- Wczesny start bez gotowego parowania zakończył się odmową. Pośrednik rozgrzewa model przed zgłoszeniem gotowości.
- [Wczesna seria z Ustawień](Test041r3Files.mp4) · [zdarzenia](screen041r3.txt). Mila przerywała przy pustym folderze i przy pytaniu o nazwę, odrzuciła datę i nie doprecyzowała wyboru. Dodatkowe błędy z pulpitu dotyczyły zmiany ekranu i daty. Poprawiliśmy rozdzielenie celu od planowania, ograniczenia menu i ponowne sprawdzenie widoku.
- [Pięć dodatkowych pytań](../../benchmark/held041.mjs) dało [4/5](held041.jsonl) w klasyfikacji. Qwen wybrał datę telefonu zamiast odmowy przy wymaganym Kalendarzu. Android miał już blokadę. Po dodaniu weryfikacji po stronie pośrednika uzyskaliśmy [5/5](heldAfter041.jsonl) na tym samym materiale. Osobno poprawiono zbyt szeroką blokadę słowa „numer” przy wersji Androida. [Próby powtórne](name041.txt).
- W poprzedniej serii 60/60 według starej miary. W recenzji wykryto, że limit 12 s mógł zakończyć urwaną odmowę tym samym kodem co ukończenie. Surowszy skrypt uznał tylko 54/60 starych zapisów z powodu braku potwierdzenia dla sześciu odmów. Poprawiony kod rozróżnia „refusal-played” i „audio-timeout”. Powtórzono serię, zamiast uzupełniać zdarzenia wstecz.
- Dla nazwy pliku słychać różnicę między [pierwszą wymową](Final041r1Files.mp4) a [poprawioną](Spoken041r1.mp4). Zrozumiałość początkowych spółgłosek i długiego identyfikatora modelu nadal wymaga oceny słuchacza. Porównanie z ElevenLabs powinno objąć tę samą treść, liczby, datę, opóźnienie pierwszego słowa i STOP. Trzeba rozdzielić jakość syntezy od ewentualnego ucięcia dźwięku przez odtwarzacz lub emulator. Nie wykonano zewnętrznej syntezy.

## Weryfikacja i odtworzenie

215 testów JVM, 245 na ART na AOSP API 36 (5574), 365 Node i 2 testy skryptu oceny. Lint debug zgłosił 0 błędów i 9 ostrzeżeń. Kompilacja Kotlin release zakończona powodzeniem. W obu pakietach sprawdzono po 411 pozycji pod kątem znanych wzorców kluczy i adresów API. Taka kontrola nie wyklucza wszystkich wycieków.

```powershell
. ./tools/Environment.ps1
./gradlew.bat --offline testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest compileReleaseKotlin
node --test bridge/test/*.test.mjs
python tools/test_score041.py
python tools/Score041.py dowody/0.4.1
node benchmark/metrics041.mjs dowody/0.4.1/trials.json
```

[Live](../../tools/Live041.py) wymaga wyłączonej nawigacji. [Explore](../../tools/Screen041.py) wymaga osobnego APK z exploreQa=true, pustych Pobranych, lokalnego pośrednika i włączonego ExploreService na odizolowanym 5580. [Przerwania](../../tools/Interrupt041.py) korzystają z właściwego dla każdej fazy trybu. [Procedura Pixela](../../docs/Android04.md). Nigdy nie uruchamiaj prób na koncie, innym numerze urządzenia ani na osobistym telefonie.

## Odpowiedzialność i granice

Trzy równoległe kopie robocze. Agent Android dostarczył weryfikację widoku i odczytów, agent głosu panele, zapowiedzi, sterowanie końcem tury i wymowę, agent modeli ograniczenia planera i lokalne metryki. Zespół przeprowadził recenzje krzyżowe. Koordynator odpowiada za kopię źródeł, wspólne kontrakty, integrację, odczyt bez parowania, testy urządzeń, poprawki i odsłuchy. Po restarcie środowiska dodatkowy recenzent zweryfikował poprawkę odmów w izolacji. Nigdy nie było więcej niż trzech równoległych subagentów.

Punkt powrotu źródeł sprzed prac to lokalny Git refs/accessos/base041 (1d570cd), z wyłączeniem lokalnych zależności, danych i nagrań. Pakiety debug i Explore QA znajdują się w [katalogu wydania](../../wydania/0.4.1/). Nagrania przechowywane lokalnie, bez publikacji. Nie testowano konta Gmail, fizycznego Samsunga, mikrofonu człowieka, TalkBacka ani pracy przy zgaszonym ekranie. Potrzebny oddzielny odbiór dostępności na docelowym urządzeniu. Brak podstaw do oddania tej wersji do samodzielnego użytku na Galaxy.

## Kontrola plików

Sumy SHA-256 pakietów pozostających na PC

- [AccessOS-0.4.1-debug.apk](../../wydania/0.4.1/AccessOS-0.4.1-debug.apk) `4ec534ed1ea2a912cecba88d6776f067a1688a37b17078adbd9b38463c145cdc`
- [AccessOS-0.4.1-Explore-QA.apk](../../wydania/0.4.1/AccessOS-0.4.1-Explore-QA.apk) `060a64bd59c8d0f360bc366973da88f3b5146fe24cd9833a2ac367d96a065e47`

# AccessOS · Mila

**0.10.3 · wersja rozwojowa do przeglądu kodu.** Mila ma umożliwić osobie niewidomej głosową obsługę Androida po polsku. Model wybiera dozwolone narzędzia lub ruchy na podstawie obrazu aplikacji. Telefon kontroluje zgodę, STOP, aktualny stan i wykonanie działania.

[Plan i warunki odbioru](ROADMAP.md) · [Próby, w tym nieukończona D8](docs/Delivery101.md) · [Zasady projektu](AGENTS.md)

### Od czego zacząć przegląd

| Obszar | Źródła |
|---|---|
| Sterowanie i wznowienie po pauzie | [Control60.kt](app/src/main/java/pl/accessos/Control60.kt), [Hands60.kt](app/src/main/java/pl/accessos/Hands60.kt) |
| Obraz, prywatność i świeżość obserwacji | [Vision60.kt](app/src/main/java/pl/accessos/Vision60.kt), [Visual61.kt](app/src/main/java/pl/accessos/Visual61.kt), [ImageGate104.kt](app/src/main/java/pl/accessos/ImageGate104.kt) |
| Uprawnienia i wysyłka obrazu | [Owner106.kt](app/src/main/java/pl/accessos/Owner106.kt), [OwnerProtocol106.kt](app/src/main/java/pl/accessos/OwnerProtocol106.kt), [Pilot60.kt](app/src/main/java/pl/accessos/Pilot60.kt), [MilaClient.kt](app/src/main/java/pl/accessos/MilaClient.kt) |
| Decyzje modeli i serwer | [runtime70.mjs](backend42/runtime70.mjs), [openai101.mjs](backend42/openai101.mjs), [server.mjs](backend42/server.mjs) |
| Próba na Androidzie | [OwnerTrial111.kt](app/src/androidTest/java/pl/accessos/OwnerTrial111.kt), [Recheck185.kt](app/src/androidTest/java/pl/accessos/Recheck185.kt) |

### Stan odbioru

Podpisany pilot 77 jest wcześniejszym punktem kontrolnym. Ta kopia zawiera też późniejsze zmiany robocze QA. Po pauzie i wznowieniu udało się uzyskać nowy obraz oraz przekazać gest do Androida. Odczyt wyniku pozostał niepotwierdzony. Nie przeprowadzono odbioru na docelowym Samsungu.

To publiczny eksport źródeł. Adresy prywatnych usług i identyfikatory środowiska zastąpiono przykładami. Nie dołączono kluczy, profili, prywatnych zasobów audio, surowych logów ani APK. Odnośniki do lokalnych materiałów, archiwalnych rewizji i punktów przywracania w dokumentacji dotyczą środowiska deweloperskiego. Dokumentacja historyczna opisuje poszczególne etapy.

## Poprzednie wydania

**0.10.0 · Integration Foundation & Gmail · podpisany pilot lokalny** · [Wydanie i wynik prób](dowody/0.10.0/README.md) · [Konto i autoryzacja](docs/Google100.md) · [Transport MCP](docs/Transport100.md) · [Decyzje i ograniczenia](docs/adr/0031-integrations-100.md) · [Dalsza kolejność](ROADMAP.md).

Na Androidzie 15+ w Moich sprawach można wybrać lokalny testowy PDF z tekstem. Po prywatnym odczycie mikrofon pozostaje wyłączony. STOP przerywa zadanie. Dostęp do Gmaila jest wyłączony. Klient 100 wymaga oddzielnej rejestracji agenta testowego, zgodnego serwera, nowego parowania Reader i zgody na konkretną sesję. Ostatnie potwierdzone wdrożenie to 0.9.6. Dalsza część opisuje wcześniejsze wydania.

**0.9.6 · Secure Login & Accessibility Refinement · prywatny pilot lokalny** · [Wydanie i obsługa](dowody/0.9.6/README.md) · [Decyzje](docs/adr/0030-refinement-096.md) · [Serwer](docs/Server096.md) · [Plan](docs/superpowers/plans/2026-12-26-refinement-096.md) · [Wdrożenie i powrót](docs/Release096.md).

Zamknięto implementację infrastruktury Secure Identity. [Wdrożenie 0.9.6](docs/Deploy096.md) potwierdzono 26.12.2026 w Warszawie. Rewizja revision-example ma 100% ruchu. Awaryjna revision-example zachowuje obsługę odwołań 90. Nie kierować automatycznie do 081 ani nie odtwarzać dawnego rejestru. Wdrożenie nie nadaje profilu Reader i nie oznacza odbioru urządzenia ani prywatnych kont. [Dług i warunki uruchomienia](docs/Debt096.md) · [Roadmapa](ROADMAP.md). [Plan 0.10.x](docs/superpowers/plans/2026-12-26-integrations-010.md) został zatwierdzony. [Możliwości i ograniczenia integracji](docs/Integrations010.md).

[Tryb prywatny i powrót](docs/Forms096.md) · [Zachowanie celu](docs/Goals096.md) · [Zakresy i ograniczenia dowodów](docs/adr/0030-refinement-096.md). Właściciel może wybrać lokalny głos przed rozpoczęciem dyktowania. Po prywatnej autoryzacji dostępny jest ograniczony odczyt. Samo otwarcie aplikacji nie potwierdza tożsamości. Wersja do kontrolowanej weryfikacji.

## Poprzednie wydania

**0.9.5 · Assisted Sign-In & Task Continuity · prywatny pilot lokalny** · [Wydanie](dowody/0.9.5/README.md) · [Instrukcja](docs/Help095.md) · [Decyzja 0029](docs/adr/0029-assisted-095.md) · [Plan](docs/superpowers/plans/2026-12-26-assisted-095.md).

Etap implementacji Secure Identity zamknięty. Odbiór użytkowy pozostaje otwarty. Dalej 0.10.x, integracje i komunikacja. [Poprawka sesji](docs/Release090.md) wciąż wymaga osobnej zgody na wdrożenie. Ostatnie potwierdzone wdrożenie to 0.8.1. Bez obsługi 90 i ponownego parowania zdalny odczyt po powrocie pozostaje niedostępny.

Skrót Mili pozwala wrócić do prywatnego panelu bez ponownego włączania mikrofonu. W ustawieniach można wybrać czas oczekiwania i włączyć wyłącznie lokalne przypomnienie celu. Dostęp do poświadczeń i potwierdzanie logowania pozostają po stronie Androida, aplikacji i jej użytkownika.

## Poprzednie wydania

**0.9.4 · Secure Identity · prywatny pilot lokalny** · [Wydanie i odbiór](dowody/0.9.4/README.md) · [Decyzja 0028](docs/adr/0028-identity-09.md) · [Plan](docs/superpowers/plans/2026-12-26-secure-identity.md) · [Poprawka sesji](docs/Release090.md).

Po przejściu do [formatu pamięci 94](docs/Storage094.md) wersja 0.8.3 nie odczyta danych. Ostatnie potwierdzone wdrożenie w Warszawie to 0.8.1. Zdalne odwołanie sesji i jednorazowe udostępnienie kontekstu wymagają zgodnego serwera. Osobna zgoda przed aktualizacją. Nie wysyłaj bieżącego katalogu do chmury.

Mila pomaga po polsku korzystać z Androida bez patrzenia na ekran. W nowym pilocie można sprawdzić dostęp i zakończyć sesję lokalnie. Podczas autoryzacji kontrolę przejmuje użytkownik. [Gmail](docs/Google092.md) pozostaje ograniczony do prób odczytu. [Poznawanie aplikacji sieciowych](docs/Paths094.md) obejmuje publiczne widoki na izolowanym urządzeniu bez kont. Przed codziennym użyciem wymagany jest odbiór urządzenia i usług.

## Historia

**0.8.3 · Pamięć spraw i poznawanie aplikacji** · [Wydanie lokalne](dowody/0.8.3/README.md) · [Doświadczenia 0.8.2](dowody/0.8.2/README.md) · [Serwer 0.8.1 i wycofanie](docs/Deploy081.md) · [Decyzja 0027](docs/adr/0027-learning-083.md) · [Plan](docs/superpowers/plans/2026-12-25-memory-082-083.md).

Pamięć jest domyślnie wyłączona. Do nauki potrzebna jest osobna zgoda dla konkretnej aplikacji bez uprawnienia do internetu. Poznawanie kart tylko na polecenie. Wiedza historyczna nie upoważnia do działania ani do podania wyniku bez nowego odczytu. Po STOP, zmianie profilu, ekranu lub uprawnień odrzuć spóźnioną decyzję. Historia spraw trwa do siedmiu dni. Kolejna prośba ma własny zakres i budżet. Nie przesyłaj zapisanych nazw, faktów, wyników, obrazów ani treści historycznych.

W Warszawie wdrożono 0.8.1. Kod serwera w bieżącym katalogu zawiera też **niewdrożone** rozszerzenie 82. Nie wysyłaj go bez nowej zgody. Zachowaj starsze parowanie bez dodatkowych praw. Bez prób na koncie, TalkBacka, płatnych wywołań, publikacji i zmian limitów. Nowy format magazynu wymaga [ostrożności przy powrocie](docs/Storage082.md). Następny etap to Secure Identity po zatwierdzeniu zakresu. Poniżej historia.

**0.8.1 · Pamięć i powiązania** · [Stan i ograniczenia](dowody/0.8.1/README.md) · [Plan](docs/superpowers/plans/2026-12-25-memory-080-081.md) · [Ochrona](docs/MemoryDisk080.md).

Pamięć Mili jest domyślnie wyłączona. Obsługa osób, miejsc, urządzeń i faktów pozostaje lokalna. [Tryby głosowe i koszty](docs/Backend081.md) opisują stan sprzed [aktualizacji](docs/Deploy081.md). Dla nowej funkcji potrzebne jest ponowne parowanie. Nie wysyłaj wyników, zapisanych faktów ani aliasów. Nie uruchamiaj prób AI. [Decyzja 0026](docs/adr/0026-memory-081.md). Zgoda na wdrożenie dotyczyła wyłącznie wersji 0.8.1.

**0.8.0 · Pamięć lokalna** · [Stan i ograniczenia](dowody/0.8.0/README.md) · [Plan](docs/superpowers/plans/2026-12-25-memory-080-081.md) · [Ochrona](docs/MemoryDisk080.md).

Odczyt i zmiany w odblokowanym profilu. Osobny klucz, lokalne dyktowanie i odsłuch. Bez automatycznego zapisu treści sesji. Zakaz używania pamięci jako zgody lub dowodu wykonania. Zmiany lokalne. Stan starszych wydań poniżej.

**0.7.1 · Advanced Agent Orchestration** · [Stan i ograniczenia](dowody/0.7.1/README.md) · [Roadmapa](ROADMAP.md) · [Plan](docs/superpowers/plans/2026-12-25-orchestration-071.md) · [ADR 0025](docs/adr/0025-orchestration-071.md) · [Obliczenia](docs/Flow071.md) · [Wątki](docs/Topics071.md) · [Budżet](docs/Budget071.md).

W lokalnym pilocie Mila może powiązać odpowiedź z wcześniejszym wątkiem, poprosić o jedno doprecyzowanie i przekazać telefonowi plan zależnych obliczeń. Po niedostępnym odczycie model może zaproponować inną metodę. Telefon zachowuje poprawne wyniki i czyta je lokalnie. Zakres obejmuje miejsce w pamięci urządzenia oraz poziom baterii. Zmiany wymagają zgodnego serwera i nowej zgody przy parowaniu. Serwer 0.7.1 pozostaje lokalny. Odbiór głosowy oraz sprzętowy jest otwarty.

## Historia wersji

**0.7.0 · Intelligence & Architecture** · [Wynik i ograniczenia](dowody/0.7.0/README.md) · [Plan](docs/superpowers/plans/2026-12-25-intelligence-070.md) · [ADR 0024](docs/adr/0024-intelligence-070.md) · [Adaptery](docs/Provider070.md) · [Kontekst](docs/Context070.md) · [Narzędzia](docs/Tools070.md) · [Zgodność i wycofanie](docs/Uruchomienie070.md). Podpisany pilot i serwer lokalnie, bez wdrożenia. Odbiór użytkowy 0.6.x i 0.7.0 pozostaje otwarty.

Mila może zaplanować kilka lokalnych odczytów w jednej odpowiedzi. System wybiera kontekst aktywnej rozmowy, filtruje narzędzia według uprawnień i umożliwia dodatkową ocenę trudnej decyzji w granicach budżetu. Advanced pozostaje wyłączony. Użycie nowego protokołu wymaga zgodnego serwera.

Kolejne etapy według bieżącej dyrektywy to 0.8.x pamięć i uczenie aplikacji, 0.9.x Secure Identity, 0.10.x integracje i komunikacja, 0.11.x ekosystem urządzeń, 0.12.x głos i dostępność, 0.13.x optymalizacja inteligencji, 0.14.x odbiór użytkowy, 1.0 Mila Daily. Poniżej historia projektu.

**0.6.3 · infrastruktura sterowania Androidem** · [Stan, ograniczenia i pakiety](dowody/0.6.3/README.md) · [Plan](docs/superpowers/plans/2026-12-25-android-063.md) · [ADR 0023](docs/adr/0023-autonomia-063.md) · [Obraz](docs/Vision063.md) · [Głos](docs/Voice063.md) · [ARTEMIS](docs/Artemis063.md) · [Zgodność i powrót](docs/Uruchomienie063.md). Podpisany pilot. Backend wyłącznie lokalnie. Odbiór urządzenia i AI odłożony. Główna infrastruktura 0.6.x gotowa do dalszych prac 0.7.x. Wznawianie i alternatywne drogi w obrębie zadania, maskowanie pikseli, pola formularza, proste kształty i korekty głosowe. Wyłącznie dla środowiska testowego bez kont. Poniżej historia.

**0.6.2 · prywatny build deweloperski** · [Możliwości i ograniczenia](dowody/0.6.2/README.md) · [Sterowanie i obraz](docs/Vision062.md) · [Przerwanie głosem](docs/Voice062.md) · [Planowanie](docs/Artemis062.md) · [Secure Identity](docs/SecureIdentity062.md). W kodzie dostęp do wybranych programów zewnętrznych, automatyczna zmiana kart za osobną zgodą i bezpieczniejsze wskazywanie kontrolek. Podpisano APK. Serwer pozostał na 0.6.1. Brak prób urządzenia i AI w tym etapie. Wyłącznie dla środowiska testowego bez kont. [Wycofanie](docs/Uruchomienie062.md).

**0.6.1 · sterowanie głosem podczas nawigacji** · [Odsłuch, obrazy, wyniki i ograniczenia](dowody/0.6.1/README.md) · [Dostęp i wycofanie](docs/Uruchomienie061.md) · [Planowanie ARTEMIS](docs/Artemis061.md) · [Głos](docs/Voice061.md) · [Obraz](docs/Vision061.md). Mila otworzyła dwie aplikacje w jednym zadaniu, po zgodzie nacisnęła przycisk poza drzewem Androida i odczytała informację widoczną tylko na obrazie w osobnej próbie. Wydanie testowe bez kont i prywatnych danych. Odbiór Samsunga i pełnego zakresu 0.6.x pozostają otwarte.

**0.6.0 · Android i obraz okna** · [Próby, odsłuch i ograniczenia](dowody/0.6.0/README.md) · [Test i wycofanie](docs/Uruchomienie060.md) · [ARTEMIS](docs/Artemis060.md) · [ADR 0020](docs/adr/0020-sterowanie-obraz.md). W odizolowanym pilocie Mila znalazła stoper, odczytała nagłówek Muzyki i opisała wygląd ekranu. Wyłącznie dla testów deweloperskich, bez prywatnych danych i odbioru na Samsungu.

**0.5.0 · Autonomous Foundation** · [Odbiór, głos i ograniczenia](dowody/0.5.0/README.md) · [Instalacja i wycofanie](docs/Uruchomienie050.md) · [Decyzja o ARTEMIS](docs/adr/0019-autonomia.md) · [Gmail](docs/Gmail050.md). W prywatnym pilocie Mila wybiera elementy ekranu podpisanej Pracowni, a telefon wykonuje i sprawdza działania. Osobny moduł poczty działa tylko do odczytu na koncie testowym. Odbiór dotyczy emulatorów. Wpisy poniżej są historyczne.

**0.4.8 · Moje sprawy** · [Odbiór](dowody/0.4.8/README.md) · [Decyzje](docs/adr/0018-sprawy.md) · [Poczta](docs/Gmail048.md) · [Kalendarz i powiadomienia](docs/Day048.md) · [Głos](docs/Voice048.md). Zgoda na sprawy w rozmowie jest osobna. Tylko fikcyjne dane na odizolowanym AVD 5576. Wyjątek na 5582 dotyczy wyłącznie autoryzacji przez właściciela i odczytu testowego Gmaila za jego zgodą. Bez zrzutów, treści w logach, modelu i syntezie zdalnej. Nie zmieniaj limitów. Kolejne sekcje dokumentują poprzednie wersje.

**0.4.7 · Obsidian, prywatny pilot** · [Wyniki i nagrania](dowody/0.4.7/README.md) · [Samsung](docs/Samsung047.md) · [ADR](docs/adr/0017-obsidian.md). Online pozostaje Qwen3.8 Flash. Mikrofon może trafić przez Cloud Run do ElevenLabs Scribe wyłącznie po osobnej zgodzie i rozpoczęciu rozmowy. Odczyty Androida zostają lokalnie. Pomiary 50 par i 43 próbek są już jawne. Nie zeruj trwałych liczników. Sprawdź najpierw aktywną rewizję i budżet. Nie publikuj APK, kodów, nagrań ani prywatnych danych. Brak odbioru na Samsungu. Wpisy poniżej opisują starsze wersje.

**0.4.6 · prywatny pilot** · [Odbiór i ograniczenia](dowody/0.4.6/README.md) · [Uruchomienie na Galaxy](docs/Samsung046.md) · [Decyzje](docs/adr/0016-rozmowa.md). Właściciel wystawia kod ważny pięć minut. Online działa przez HTTPS do Cloud Run, bez pośrednika na komputerze. Wartości pomiarów i mikrofon pozostają na telefonie. Nie używaj pilota do decyzji finansowych, istotnych terminów ani przekazywania sekretów. Nie uruchamiaj prób z TalkBackiem bez zlecenia. Nie publikuj APK, nagrań ani zawartości prywatnych katalogów. Starsze wpisy dotyczą wskazanych w nich wydań.

**0.4.5-voice.2** · [Wdrożenie i próby](dowody/0.4.5-voice.2/README.md). Pilot z Cloud Run w Warszawie, Qwen International i ElevenLabs Flash v2.5. Dostępne głosy to Elara, Hekate i Lira. Starsze opisy pracy lokalnej i oczekiwania na wdrożenie dotyczą wcześniejszych buildów. Nie zmieniaj abonamentu ani nie wysyłaj prywatnych danych w testach.

[Obejrzyj rozmowę na tym PC](dowody/0.4.5/Mila.html) · [Odbiór i ograniczenia](dowody/0.4.5/README.md) · [Decyzja o planach](docs/adr/0015-plany-qwen.md) · [Serwer](docs/Cloud045.md) · [15 próbek na tym PC](dowody/0.4.5/Glosy.html) · [Głosy](docs/Voices045.md) · [Interfejs](docs/Design045.md)

W rozmowie online Qwen wybiera narzędzia i kolejność odczytów. Wartości wypowiada telefon. STOP przerywa rozmowę lokalnie. Prawdziwe API sprawdzono na sześciu pytaniach tekstowych podanych do APK testowego, z serwerem na komputerze. Podpisany pilot bez adresu docelowej usługi działa lokalnie i zachowuje **Sprawdź telefon**. Filmy i nagrania na stronie dowodów pozostają na komputerze właściciela.

## AccessOS 0.4.4 · Sprawdź telefon

W prywatnym pilocie wybierz **Sprawdź telefon**, aby usłyszeć odpowiedź bez mikrofonu i internetu. Z włączonym mikrofonem możesz zapytać „Czemu nie mam internetu?”, „Nie słyszę dzwonka” albo „Czy ładowarka działa?”. Naciśnięcie środka ekranu przerywa odtwarzanie. Mila opisuje stan urządzenia. Ustawienia pozostają bez zmian.

[Wyniki 0.4.4](dowody/0.4.4/README.md) · [Rozmowa i STOP w 0.4.3](dowody/0.4.3/README.md) · [Decyzje techniczne](docs/adr/0014-pilot.md) · [Serwer](docs/Backend042.md)

Instalator prywatny ma pakiet `pl.accessos.pilot`. Do odczytów lokalnych wystarcza telefon. Połączenie z Qwenem wymaga późniejszego wdrożenia i powiązania wersji z konkretnym serwerem. W laboratorium mobilnym serwer zastępuje lokalna atrapa.

## AccessOS 0.4.2 · Mila Live i samodzielny telefon

**Prywatny pilot.** [Wyniki i zakres](dowody/0.4.2/README.md) · [Odsłuch głosów](dowody/0.4.2/Glosy.html) · [Architektura](docs/adr/0013-mila-live.md) · [Rozmowa](docs/Dialog042.md) · [Głos](docs/Voices042.md) · [Serwer](docs/Backend042.md)

Wersja pilot uruchamia rozmowę bez pośrednika na PC. Bez profilu korzysta z lokalnej mowy i wybranych odczytów telefonu. W ustawieniach są profil połączenia, głos i ćwiczenia offline. Do pytań otwartych potrzebny jest jeszcze działający serwer. Zwykły debug zachowuje wcześniejsze laboratorium.

## AccessOS 0.4.1 • Mila Live

[Odbiór 0.4.1 i nagrania](dowody/0.4.1/README.md) · [Wyniki 60 prób](dowody/0.4.1/wyniki.html) · [Źródła odpowiedzi](docs/adr/0012-odpowiedz.md)

## Wcześniejsze próby 0.4.0

[Mila Explore · nowe aplikacje, próby wyjścia z błędnego widoku i nagrania](dowody/0.4.0/Explore/README.md)

[Zobacz, jak Mila z lokalnym Qwenem obsługuje Gmaila, Zegar i Ustawienia na Pixelu](dowody/0.4.0/Pixel/README.md) · Oddzielny wariant testowy `walkQa`.

[Raport i nagrania](dowody/0.4.0/README.md) · [Android i Samsung RTL](docs/Android04.md) · [Architektura](docs/adr/0011-live.md) · [APK](wydania/AccessOS-0.4.0-debug.apk) · [Pracownia](wydania/Pracownia-0.4.0-debug.apk)

Mila może pojawić się nad aplikacją jako asystent systemowy. Na odizolowanym Pixelu odczytuje drzewo osobnego APK Pracowni, a lokalny Qwen na komputerze proponuje po jednej czynności. Telefon sprawdza aktualny widok przed wykonaniem kroku i czyta wynik lokalnie. Podczas nawigacji u góry widać bieżącą czynność i STOP. Ten tryb obsługuje jedno zadanie na wywołanie. Wymaga sparowanego komputera.

Zwykły debug ma wyłączoną usługę Gmail QA. Osobny wariant do eksperymentu na Pixelu korzysta wyłącznie z testowej skrzynki i nie potrafi klikać w Gmailu. Nie instaluj wersji QA na prywatnym telefonie.

## 0.3.0-device.3

## Ekran, wiadomości i przerywanie lektury

[Raport i nagrania z emulatora](dowody/0.3.0-device.3/README.md) · [Decyzja o architekturze](docs/adr/0010-panel-poczta.md) · [APK debug](wydania/AccessOS-0.3.0-device.3-debug.apk)

Mila może odczytać panel testowy, porównać fikcyjne wiadomości, odpowiedzieć o termin i przeczytać szkic. Warto przerwać lekturę słowami „Podaj tylko termin”. Dłuższe zadanie dostaje jedną lokalną zapowiedź. Pilot wymaga pośrednika na PC. Nie łączy się z Gmailem, nie wysyła wiadomości i nie naciska przycisków.

## 0.3.0-device.2

## Planowanie w rozmowie

[Raport i nagrania z emulatora](dowody/0.3.0-device.2/README.md) · [Decyzja o architekturze](docs/adr/0009-plany.md) · [APK debug](wydania/AccessOS-0.3.0-device.2-debug.apk)

Qwen może zlecić obliczenie czasu dla maksymalnie trzech czynności wykonywanych po kolei. Można zmienić czas do wyjścia, kolejność, warunki obowiązkowe lub minimalny zapas. Oddzielnie można symulować do trzech ruchów na ograniczonej skali i zastępować jeden z nich w trakcie rozmowy. Ostatni odtworzony plan jest dostępny do końca rozmowy. Kalkulator i kontrola tekstu działają w pośredniku na PC. Bez parowania APK uruchamia lokalny pilot. Ta wersja nie wykonuje planu na telefonie.

Do sprawdzenia technicznego bez wydatków użyj `powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -Device`. Trzy nowe scenariusze i zasady ich oceny opisuje [karta trudnych rozmów](benchmark/challenge.md). Odtworzenie z symulatorem sprawdza tor dźwiękowy i raportowanie. Prawdziwy model wymaga trybu płatnego.

## Regularne próby Qwen Realtime

[Wyniki rozmów na emulatorze](dowody/0.3.0-device.1/QWEN.md) obejmują odsłuch, odczyty, czas oczekiwania, szacunek opłat i trudniejsze zadanie z [kartą porównania](benchmark/journey.md).

1. [Zapisz-Klucz-Qwen.cmd](Zapisz-Klucz-Qwen.cmd) przyjmuje klucz QwenCloud dla Singapuru w maskowanej konsoli. Zapis jest opcjonalny. Windows szyfruje kopię mechanizmem [DPAPI](https://learn.microsoft.com/en-us/windows/win32/api/dpapi/nf-dpapi-cryptprotectdata) w profilu użytkownika poza projektem. Inne programy uruchomione na tym samym koncie mogą ją odszyfrować. Nie wklejaj klucza do czatu. Po wklejeniu wyczyść schowek i jego historię.
2. [Testuj-Pytania.cmd](Testuj-Pytania.cmd) losuje do pięciu wypowiedzi z [32 sytuacji](benchmark/daily-pl.json), zachowuje kolejność krótkiego dialogu i wyświetla pytania. Enter anuluje. Po akceptacji danych i kosztu wpisz `TEST PYTANIA`. Jeśli nie zapisano klucza, skrypt poprosi o niego w maskowanym polu. Pytania czyta głos z komputera. Nagrania pochodzą z izolowanego emulatora, mikrofon PC jest wyłączony. Wysyłka obejmuje dźwięk przez całą sesję, instrukcje, styl i wyniki wywołanych narzędzi. Obowiązują warunki przetwarzania danych i progi opisane poniżej.
3. W `.local/daily/<identyfikator>/` powstają zestaw pytań, osobne nagrania odpowiedzi, kopie do odsłuchu i `report.json`. Ten raport QA zawiera wybrane fakty z testowego urządzenia. Odsłuchaj odpowiedzi i porównaj je z pytaniami. Zakończenie połączenia i poprawne wywołanie funkcji nie gwarantują trafnej porady. Testy nie powtarzają się automatycznie.
4. [Usun-Klucz-Qwen.cmd](Usun-Klucz-Qwen.cmd) usuwa lokalną kopię po wpisaniu `KASUJ`. Unieważnienie klucza wymaga usunięcia go także u dostawcy.

## Sprawdzenie stanu telefonu głosem

Wersja testowa łączy 14 odczytów Androida. Potrafi ponownie zmierzyć wolne miejsce i doliczyć kolejne pliki do zapamiętanego planu. Nie zmienia ustawień. [Wyniki, w tym błędy rzeczywistego modelu lokalnego](dowody/0.3.0-device.1/README.md) · [Decyzja o architekturze](docs/adr/0008-odczyty.md).

**Bez klucza** uruchom na przygotowanym PC `powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -Device`. Skrypt uruchamia odrębny emulator i podaje sześć pytań. Odczyty wykonuje telefon. Symulator przejmuje rolę dostawcy mowy i decyzje o wywołaniu narzędzi. Bez parowania samo APK otwiera dotychczasowy lokalny pilot.

**Opcjonalna próba płatna z Qwen Realtime** wymaga nowej zgody na szerszy zakres danych. Skrypt nie wymaga mówienia ani klucza OpenAI.

1. Otwórz [Testuj-Urzadzenie.cmd](Testuj-Urzadzenie.cmd). Przeczytaj sześć pytań i warunki QwenCloud. Enter anuluje. Tylko jeśli zgadzasz się na przesłanie dźwięku i odczytów z emulatora oraz na koszt, wpisz `TEST URZADZENIE`.
2. Po uruchomieniu emulatora wklej klucz QwenCloud dla Singapuru w maskowane pole w tym oknie. Nie umieszczaj klucza w czacie, kodzie ani repozytorium. Próba trwa do 180 s od otwarcia sesji. Próg 0,05 USD jest sprawdzany po wygenerowaniu odpowiedzi. Koszt może przekroczyć próg.
3. Odsłuchaj skorygowaną kopię przez `TAK` lub sprawdź pliki `.local/device-live-replay.wav`, `.local/device-live.wav` i `.local/device-live.json`. Kolejna próba zastępuje te pliki. Skrypt sam nie ponawia wywołań. Sprawdź rachunek na koncie dostawcy także po błędzie.

Próba używa hosta w Singapurze. Miejsce obliczeń i warunki przechowywania danych zależą od zakresu wdrożenia i konta. [Zasady regionalne](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information). Sesja ma dostęp wyłącznie do odczytów ze środowiska QA. Nie korzysta z osobistego mikrofonu, kont i treści aplikacji.

## Poprzedni test 0.3.0-voice.2 z samym Qwenem

1. Na przygotowanym komputerze otwórz [Testuj-Qwen.cmd](Testuj-Qwen.cmd). Zobaczysz dwa pytania oraz warunki przesyłania danych i opłat. Enter anuluje. Po akceptacji wpisz `TEST QWEN` i naciśnij Enter.
2. Poczekaj na uruchomienie odrębnego emulatora. Dopiero przy napisie **Klucz QwenCloud, Singapur** wklej [klucz API dla regionu Singapore](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information) i naciśnij Enter. Wpis jest maskowany. Skrypt nie zapisuje klucza w pliku. Wprowadzasz go na pojedynczą sesję.
3. Skrypt sam poda głosem pytanie o zabezpieczenie zdjęć i pytanie o stan baterii emulatora. Mikrofon komputera jest wyłączony. Po udanym teście wpisz `TAK`, żeby odsłuchać odpowiedzi. Nagranie znajdziesz w `.local\qwen-live.wav`.

Qwen sam odpowiada na pytania. Zachowuje cztery odczyty Androida. Nie uruchamiamy Sol ani zadań w tle. Sesja ma limit 180 s. Próg 0,05 USD jest sprawdzany po odpowiedzi i nie gwarantuje górnej granicy rachunku. [Wyniki offline](dowody/0.3.0-voice.2/README.md).

## Wariant z analizą w tle z wersji 0.3.0-voice.1

**Rozmowa głosowa z analizą w tle** · [wyniki i nagrania z emulatora](dowody/0.3.0-voice.1/README.md) · [decyzja i przepływ danych](docs/adr/0007-rozmowa.md) · [Qwen Realtime](bridge/QWEN.md) · [OpenAI](bridge/OPENAI.md)

Na skonfigurowanym PC otwórz **[Testuj-Rozmowe.cmd](Testuj-Rozmowe.cmd)** i wpisz **OFFLINE**. Skrypt sam otwiera ukryty, oddzielny emulator, podaje syntetyczną mowę do mikrofonu Androida, sprawdza przerwanie i zamyka środowisko. Wynik usłyszysz w [przykładowym nagraniu wyjścia](dowody/0.3.0-voice.1/voice-demo.wav). W tej próbie serwery są symulowane, nagrania odpowiedzi pochodzą z systemu Windows. W trybie API Qwen dostaje strumień mowy bez listy rozpoznawanych pytań. Złożoną analizę może przekazać do GPT-6.2 Sol. Rzeczywiste usługi czekają na osobny test.

**Opcja API jest płatna lub zużywa przyznane limity.** Wyświetla zakres próby. Enter anuluje. Dopiero zatwierdzenie warunków i wpisanie obu kluczy w ukrytych polach lokalnej konsoli umożliwia jedną próbę na syntetycznym wejściu. Klucze do QwenCloud w Singapurze i OpenAI zostają na komputerze. Nie umieszczaj ich w czacie, kodzie ani pliku konfiguracyjnym. Nie ma gwarancji regionu UE ani maksymalnego rachunku. [Szczegóły próby](dowody/0.3.0-voice.1/README.md#pierwsza-próba-z-usługami).

APK debug bez sparowanego komputera otwiera poprzedni tryb demonstracyjny. Tryb głosowy ma dwa ręcznie zmieniane ustawienia, długość odpowiedzi i formę zwracania się. Rozmowa zaczyna się przyciskiem Mów po zapowiedzi. STOP lub wyjście z aplikacji kończy także nasłuch i zadanie w tle. Obsługa dotyczy czterech odczytów, baterii, miejsca na pliki, zegara oraz modelu urządzenia i wersji Androida. Nie podłączono danych rodziny ani zapisu do aplikacji.

## Wcześniejsza próba 0.3.0-ai.2-dev

**Gemini 3.8 Flash w porównaniu.** Dodano adapter Google, oznaczenie i zapowiedź dostawcy na Androidzie. [Wyniki offline i nagrania](dowody/0.3.0-ai.2-dev/README.md) obejmują symulację usługi Google na drugim emulatorze oraz prawdziwego lokalnego Qwena na nowych pytaniach. [Zasady i cennik](bridge/GEMINI.md) · [ADR 0006](docs/adr/0006-gemini.md). Próba Google online wymaga oddzielnej zgody.

[Testuj-Gemini.cmd](Testuj-Gemini.cmd) najpierw pokazuje plan testu na dziesięciu fikcyjnych przypadkach. **Enter anuluje**. Potwierdzenie i wpisanie klucza uruchamiają żądania do Google i mogą wiązać się z opłatami. Klucz wprowadza się w ukrytym polu konsoli. Nie podawaj go w czacie. Do rozmowy lokalnej nadal używaj Uruchom-AI.cmd.

## Lokalna rozmowa z Qwenem

**Rozmowa z lokalnym modelem AI na PC** · [wyniki z emulatora i nagrania](dowody/0.3.0-ai.1/README.md) · [architektura i ograniczenia](docs/adr/0005-ai.md) · [adapter OpenAI, wyłączony domyślnie](bridge/OPENAI.md)

Na skonfigurowanym komputerze wybierz **[Uruchom-AI.cmd](Uruchom-AI.cmd)**. Zostaw okno konsoli otwarte i poczekaj na znaczek **AI na PC**. Pierwsze uruchomienie modelu może potrwać kilka sekund. Dotknij **Mów** i po podwójnym sygnale zapytaj o telefon albo wpisz dowolne pytanie w dolnym polu i wybierz **Zapytaj**. Przy dopytaniu znowu naciśnij Mów. STOP działa od razu. „Nowa rozmowa” czyści kontekst. Sesja pośrednika trwa do 30 minut, Enter w konsoli ją kończy.

Przykład próby — zapytaj „Czy zmieści mi się film o rozmiarze ośmiu gigabajtów?”, a potem „A dwa takie same?”. Aplikacja odczytuje stan **emulatora**. Może też sprawdzić baterię, czas, datę, wersję systemu i model urządzenia. Model może się mylić. Korzystaj z fikcyjnych pytań. Nie ma połączenia z kontami, dostępu do zawartości ekranu, możliwości zmian ani automatycznego nasłuchiwania po odpowiedzi.

Wymagania na tym PC obejmują skonfigurowany emulator AccessOS_API36 w trybie samolotowym z wyłączonym Wi-Fi, debug APK, Node.js 24, Ollama i pobrany wcześniej model `qwen3-vl:8b`. Skrypt używa portów 18765 i 18766 na pętli zwrotnej, nie pobiera modelu i nie wybiera chmury. Po awaryjnym zamknięciu konsoli zrestartuj AVD, co usuwa stare przekierowania, i ponownie uruchom skrypt. Próba na PC nie wymaga klucza API.

## Tryb demonstracyjny bez pośrednika

Lokalna próba rozmowy po polsku. Działa na pierwszym planie bez konta i dostępu do sieci. Możesz przerwać lekturę, dopytać o szczegóły i wrócić do zdania. Dostępne są **jeden fikcyjny list o spacerze w ogrodzie** i **dwie przykładowe karty temperatury**. Obsługę języka zapewnia ograniczona gramatyka. Aplikacja nie pobiera poczty i nie sprawdza rzeczywistej temperatury.

[Wyniki, nagrania i granice próby](dowody/0.3.0-local.1/README.md) · [Plan 0.3.0](docs/PLAN-0.3.md) · [Stabilny punkt odniesienia 0.2.0](dowody/0.2.0/README.md)

## Próba bez mikrofonu

Otwórz [Uruchom.cmd](Uruchom.cmd) dwuklikiem. Poczekaj na koniec powitania albo przerwij je przyciskiem STOP. Dół ekranu zawiera przyciski **Test bez mikrofonu** korzystające z tych samych poleceń co mowa.

1. Wybierz **Czytaj mail**. Przy zdaniu „Spotkamy się przy bocznej bramie…” dotknij czerwonego **STOP** na środku ekranu. Widać pauzę na zdaniu 3 z 20.
2. Wybierz **Pytania**. Sprawdź **Start** (18:30), **Na którą?** (18:20) i **Skąd wiesz?**. Odczekaj do końca każdej odpowiedzi. Pozycja pozostaje na zdaniu 3. Wybierz **Sterowanie**, następnie **Godzina**, a po odpowiedzi **Dalej**. Usłyszysz trzecie zdanie od początku. Zatrzymaj lekturę w czwartym zdaniu.
3. Wybierz **Cofnij**. Znowu usłyszysz zdanie o bramie. Zatrzymaj je, a potem wybierz **Powtórz**. Jedno zdanie skończy się pauzą.
4. Wybierz **Zwolnij**. Usłyszysz potwierdzenie i lekturę w wolniejszym tempie. Naciśnij **STOP**, a potem **Zakończ**. Zniknie miejsce w wiadomości.
5. Gdy wiadomość jest zamknięta, wybierz **Pytania**, potem **Salon**, **A gabinet?** i **Nastawa**. W przykładzie czujnik w gabinecie pokazuje 19,5 °C, termostat jest ustawiony na 22 °C.

## Próba głosem

Przy pierwszym pytaniu systemu zezwól na mikrofon podczas używania aplikacji (*While using the app*). Po komunikacie o zgodzie trzeba nacisnąć **Mów** jeszcze raz. Ten krok może wymagać pomocy osoby widzącej. Na przygotowanym emulatorze zgoda jest już przyznana. Skrypt uruchamia AVD AccessOS_API36, instaluje lokalny APK i restartuje aplikację.

**Każde polecenie** zacznij przyciskiem **Mów** na środku ekranu. Po dotknięciu słychać pojedynczy dźwięk. Zacznij mówić po **podwójnym sygnale**. Pierwsze otwarcie mikrofonu może potrwać dłużej.

Podczas odtwarzania mikrofon jest wyłączony. Aby wydać polecenie w połowie zdania, najpierw naciśnij **STOP**, potem **Mów**. Odczyt zatrzymuje się bez dodatkowego komunikatu. Poczekaj na krótką wibrację i daj sobie pół sekundy przed następnym dotknięciem. Przypadkowe drugie dotknięcie w ciągu 320 ms jest ignorowane.

| Powiedz | Co usłyszysz |
| --- | --- |
| „Przeczytaj wiadomość” | Przykładowy mail od początku, w zwykłym tempie |
| „Czytaj dalej” | Lekturę od początku przerwanego zdania. Jeśli pauza wypadła pomiędzy zdaniami, zacznie się następne. |
| „Wróć o jedno zdanie” | Poprzednie zdanie i dalszy ciąg. Na początku pozostaniesz przy pierwszym zdaniu. |
| „Powtórz ostatnie zdanie” | Ostatnie rozpoczęte zdanie, tylko raz. Miejsce wznowienia pozostaje bez zmian. |
| „Zwolnij”, „Czytaj szybciej”, „Normalne tempo” | Krótkie potwierdzenie i dalszą lekturę od zapamiętanego miejsca |
| „Która jest godzina?” | Czas z Androida. Nie tracisz miejsca w wiadomości. |
| „Powtórz” | Ostatnią odpowiedź odtworzoną do końca albo pojedyncze rozpoczęte zdanie maila |
| „O której zaczyna się spotkanie?” | Obowiązujący termin spaceru w otwartym liście |
| „Czytaj dalej, a właściwie o której mam tam być?” | Proponowaną godzinę przybycia. Lektura pozostaje w pauzie. |
| „Skąd wiesz?” | Uzasadnienie ostatniej informacji z listu albo przykładowego termostatu |
| „Gdzie się spotykamy?”, „Do kiedy mam potwierdzić?” | Miejsce albo termin potwierdzenia. Można również pytać o załącznik i termin zgłoszenia pomocy. |
| „Jaka jest temperatura w salonie?”, potem „A w gabinecie?” | Kolejno dwa przykładowe pomiary. Po pytaniu bez pokoju wystarczy dopowiedzieć „Salon”. |
| „Jaka jest temperatura zadana w gabinecie?” | Ustawienie termostatu. Jeśli Vosk zniekształca słowo „nastawa”, użyj określenia „temperatura zadana”. |
| „Czytaj od początku” | Otwarty mail od pierwszego zdania, z zachowaniem tempa |
| „Pomoc” | Dostępne polecenia |
| „Zakończ” | Potwierdzenie zamknięcia. Późniejsze „Czytaj dalej” nie uruchomi lektury. |

Wyjście z aplikacji lub utrata fokusu dźwięku także usuwa pozycję, tempo i ostatnią odpowiedź. Po powrocie można od nowa otworzyć przykład. Gdy mail jest otwarty, przycisk **Powtórz** na karcie sterowania dotyczy ostatniego zdania. Na karcie pytań odpowiada głosowemu „Powtórz”.

**Jeśli jest cisza**, spróbuj przycisku „Godzina” w sekcji „Test bez mikrofonu”. Gdy głos działa, sprawdź w emulatorze **⋯ → Microphone → Enable Host Microphone Access** oraz domyślne wejście i zgodę dla aplikacji klasycznych w Windows. Zobacz [instrukcję emulatora](https://developer.android.com/studio/run/emulator-extended-controls#microphone). Jeśli nie słychać nawet powitania, sprawdź wyjście dźwięku Windows i głośność multimediów Androida. Po odmowie uprawnienia dostępny jest przycisk „Otwórz uprawnienia”. Przy awarii syntezy aplikacja korzysta z osobnego nagrania. Awaria głośnika lub wyciszone multimedia uniemożliwią także odsłuch tego nagrania.

## Kierunek 0.3.0

Docelowo AccessOS ma pomagać obsługiwać telefon głosem po polsku, z TalkBackiem i bez niego. W pierwszej próbie 0.3.0 sterowanie i odczyty są lokalne. Testy z atrapą modelu sprawdzają kierowanie wypowiedzi i anulowanie oczekiwania. Nie wybraliśmy jeszcze modelu, dostawcy głosu ani budżetu. Przycisk STOP działa na telefonie. Po osobnej zgodzie porównamy pełne przekazywanie wypowiedzi do modelu z rozumieniem części sterowania na urządzeniu, a także dwie drogi obsługi głosu.

[Raport i plan 0.3.0](docs/PLAN-0.3.md) · [Benchmark](benchmark/README.md) · [Warianty kosztów](docs/koszty.md) · [Projekt architektury](docs/architektura.md)

## Prywatność

Przyznane uprawnienie mikrofonu pozostaje dostępne do cofnięcia w ustawieniach Androida, w zakładce Aplikacje → AccessOS → Uprawnienia. Aplikacja uruchamia pojedynczy nasłuch po dotknięciu, do 8 sekund od otwarcia wejścia. Nie zapisuje nagrań ani transkrypcji. Podczas testu dostęp do mikrofonu PC można wyłączyć w emulatorze. Skrót uruchamia nowy emulator z włączonym przekazywaniem mikrofonu.

APK deklaruje tylko mikrofon i wibracje. Nie ma uprawnienia do internetu, dostępu do ekranu, poczty ani sterowania telefonem. Modele mowy są w APK. W trybie AI transkrypcja, maksymalnie cztery pary rozmowy i wybrane odczyty trafiają przez ADB na PC. Qwen działa w lokalnym procesie Ollama. Po wyjściu z aplikacji Android usuwa historię sesji z użycia. Nie zakładaj natychmiastowego wymazania pamięci modeli ani prywatności wyjścia audio. Materiały w dowodach to oddzielne zapisy prób syntetycznych.

## Kompilacja

Na tym komputerze uruchom [Buduj.cmd](Buduj.cmd), a potem [Uruchom.cmd](Uruchom.cmd). Wynik to [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk). Zmiana kodu wymaga ponownego zbudowania. Narzędzia i modele są w ignorowanym katalogu `.local`. Nie zmieniaj globalnej Javy. Na tym PC po pierwszym pobraniu można też wykonać w PowerShellu

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline testDebugUnitTest lintDebug assembleDebug
```

[Próby 0.2.0 i nagrania](dowody/0.2.0/README.md) · [Próby 0.1.0](dowody/README.md) · [Dalsza praca i środowisko](AGENTS.md)

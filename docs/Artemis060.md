# ARTEMIS w sterowaniu Androidem 0.6.0

Osoba niewidoma prosi Milę po polsku o znalezienie informacji w dopuszczonej aplikacji. Wynik może usłyszeć dopiero po sprawdzeniu aktualnego źródła. Gdy widok się nie zmienił, model może wybrać inne działanie lub zakończyć próbę. STOP ma natychmiast oddać sterowanie użytkownikowi. Po błędzie kontroler powinien głosowo poinformować, czego nie udało się potwierdzić. Samo przerwanie nie cofa wykonanego gestu.

[Audyt 0.5.0](Artemis050.md) · [Źródła ARTEMIS 1.0](https://github.com/google/artemis/tree/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis) · [Pochodzenie zmian](../app/src/main/assets/licenses/ARTEMIS060-NOTICE.txt) · [Apache 2.0](../app/src/main/assets/licenses/ARTEMIS-Apache-2.0.txt)

## Zakres adaptacji

[Runtime60.kt](../app/src/main/java/pl/accessos/Runtime60.kt) przenosi wybrane algorytmy do Kotlina. Pozostałe role opisują granice integracji. Nie uruchamiamy pełnego środowiska ARTEMIS.

| Obszar | Zastosowanie i granica |
| --- | --- |
| Flash, graf Pro, Planner, Validator | Model dobiera jeden krok do celu i bieżącej obserwacji. Z pętli Flash pochodzi rezerwacja ostatniej decyzji na wynik lub przerwanie. Domyślne granice lokalne to 18 decyzji i 150 sekund od utworzenia zadania. Kontroler osobno egzekwuje zgodę, czas połączenia i koszty. |
| Perception, Explorer, obraz i OCR | Podstawą jest drzewo. Po żądaniu „vision” jeden następny widok może zawierać dodatkowe wpisy OCR. Zmienione okno lub rewizja wyklucza dotknięcie. Kontroler sprawdza jeszcze bieżące piksele. Indeks i OCR same nie dają prawa do gestu. |
| Operator, sterowniki Androida | Identyfikator elementu i prostokąt obrazu mają osobne ścieżki walidacji. Algorytm „find_element_at_point” znajduje najmniejszy klikalny element zawierający środek wskazania. Używamy go do blokady ponowienia. Prawa i dolna krawędź są wyłączne. Wykonanie wymaga osobnego sprawdzenia przez usługę dostępności. |
| Historia, Summarizer, Data Engine | Po próbie kolejna obserwacja rozróżnia brak zmiany drzewa, powrót i zmianę widoku. Do planisty idzie do ośmiu wpisów po 160 znaków z pakietem, rodzajem operacji i obserwacją. Bez wpisanej wartości, etykiet, obrazu i argumentów tekstowych. Pamięć prób w RAM obejmuje całe zadanie. Brak trwałego archiwum i uczenia tras. |
| Checker, Outputter | Pojedynczy aktualny identyfikator z tekstem lub stanem jest warunkiem dopuszczenia „done”. Brak lub niejednoznaczność dowodu blokuje wynik. Dopasowanie odpowiedzi do celu, aktualność źródła przed mową i komunikat po polsku pozostają po stronie modelu i kontrolera. |
| SDK, CLI, MCP, serwer, diagnostyka, analiza logów i wideo | Poza telefonem pozostają interpreter Pythona, ADB, powłoka, nagrywanie, sondy urządzenia i narzędzia hosta. Moduł nie dodaje dostawcy, transmisji, zdalnej telemetrii ani zależności wykonawczej. |

## Kontrola prób

Kontroler wywołuje „observe” raz na stabilną obserwację, „allows” dla tej samej obserwacji i „sent” po próbie działania. Następna decyzja wymaga nowego odczytu. Zmiana numeru okna, dodanie OCR lub tyknięcie pasywnego zegara nie czyści listy prób. W tym samym widoku można zaczekać dwukrotnie. Po „stop” moduł kasuje historię i odrzuca spóźnione kroki.

Porównanie skrótów elementów służy wyłącznie do wykrywania powrotów i ograniczania powtórzeń. Kolizja może zatrzymać poprawny krok. Inny zmienny napis lub układ może wyglądać jak nowa strona. Wykrycie zmiany nie potwierdza wykonania ani poprawności wyniku.

[Testy JVM](../app/src/test/java/pl/accessos/Runtime60Test.kt) używają wyłącznie fikcyjnych widoków i sterowanego zegara. Obejmują m.in. powrót po zmianie aplikacji, przesunięcie zaznaczenia, niepełny dowód, prywatność historii i STOP. Nie sprawdzają działania urządzenia, rozpoznawania tekstu, głosu ani TalkBacka.

## Co uruchamia się w pilocie

- **Kod Pythona** służył jako źródło algorytmów. Pilot nie importuje modułów ARTEMIS ani nie wymaga osobnego procesu Pythona. Licencję i informacje o zmianach dołączamy do APK.
- [Actuator](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/mcp/actuators/base.py) i ActionResult wyznaczają granicę wykonania. W [Contract60](../app/src/main/java/pl/accessos/Contract60.kt) Observation60 zwraca migawkę, a Actuator60 deklaruje obsługiwane operacje i rozróżnia przyjęcie, utratę aktualności, brak wsparcia i nieznany skutek. Hands60 implementuje obie role, ponownie sprawdza ekran w chwili gestu i nie wynosi uchwytów Androida poza ten odczyt. Wymagane w oryginalnym MCP click_sequence zastąpiliśmy pojedynczym krokiem. Nie ma zgodności protokołu MCP.
- [Context Compressor](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/flash/context_compressor.py#L65-L93) usuwa stare indeksy po pojawieniu się kolejnego ekranu. W Runtime60 trafiają one wyłącznie do lokalnego rejestru prób. Do planisty idzie już skrócony opis skutku. Nie tworzymy kolejki zadań streszczających zrzuty, bo starszych obrazów nie wysyłamy.
- [Planner](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/planner/planner.py) jest odniesieniem. Obecny planista wybiera kolejny ruch z celu, historii efektów i dostępnych funkcji. Nie ma osobnej walidacji planu podcelów ani pliku task_plan.md. Wprowadzenie ich miałoby sens przy zadaniach wymagających wznawiania kilku niezależnych wątków. Zachowujemy zasadę oddzielenia decyzji od sprawdzenia skutku.
- Safety Net pozostaje dodatkową inspiracją i wcześniejszą adaptacją ochrony przed zapętleniem. STOP, uprawnienia, potwierdzenie i blokada ponowień są egzekwowane na urządzeniu. Reguła braku postępu blokuje próbę na tej samej stronie, a licznik czasu ogranicza także zmieniające się interfejsy.

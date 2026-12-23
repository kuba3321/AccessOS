# Jak AccessOS ma prowadzić rozmowę i wykonywać zadania

Stan wdrożenia tego projektu opisują [ADR 0004](adr/0004-pilot.md) i [wyniki próby lokalnej](../dowody/0.3.0-local.1/README.md). Poniższe diagramy pozostają docelową architekturą do porównania.

**Projekt do porównania w 0.3.0.** Telefon prowadzi zadanie, pilnuje źródła odpowiedzi i pozwala przerwać każdy krok. Interpreter proponuje, co zrobić dalej. Można więc porównać różne modele, zachowując to samo zachowanie przycisku, lektury i błędów. W próbie używamy wyłącznie fikcyjnych danych, atrap narzędzi i własnego ekranu. Nie wybrano usługi ani budżetu.

## Punkt wyjścia w 0.2.0

[APK](../app/src/main/AndroidManifest.xml) działa bez internetu. [Session](../app/src/main/java/pl/accessos/Session.kt) kieruje pełną wypowiedź do jednego [Interpreter](../app/src/main/java/pl/accessos/Interpreter.kt). W aplikacji jest nim regułowy `OfflineDemo`. [Próba 20 par](../benchmark/baseline/wyniki.tsv) dała 20/20 trafień na znanych sformułowaniach i 0/20 na parafrazach podanych tekstowo. Po [syntetycznej mowie i rozpoznaniu Vosk na PC](../benchmark/baseline/probe.py) wyniki wyniosły 16/20 i 0/20. W 18 parafrazach zapis słów był poprawny. Sama wymiana mikrofonu lub rozpoznawania nie rozwiąże tego problemu. Tak dobrane pary nie pozwalają oszacować odsetka błędów w codziennej rozmowie.

[Pilot](../dowody/0.2.0/README.md) potwierdził przycisk STOP w aplikacji i powrót do zdania na emulatorze. Brakuje niezależnego sprzętowego STOP. [Mikrofon](../app/src/main/java/pl/accessos/LocalAudio.kt) kończy nasłuch przed odpowiedzią. Obecna wersja nie usłyszy „czekaj” podczas lektury.

## Dwa niezależne porównania w 0.3.0

**1. Dokąd trafia wypowiedź?** W każdej próbie aktywny jest jeden interpreter. W obu wariantach te same transkrypcje, stan początkowy, narzędzia, model testowy i głos. Sygnały bezpieczeństwa zawsze obsługuje telefon.

| Wariant | Decyzja | Co może przesądzić o wyniku |
|---|---|---|
| A. Wszystkie wypowiedzi do modelu | Każda dopuszczona, zakończona wypowiedź trafia w całości do adaptera API, w tym pytanie o godzinę i „wznów”. Telefon odczytuje zegar dopiero po decyzji. | Czy jednolita interpretacja radzi sobie z „O której w końcu zaczynamy?” i poprawkami? Brak sieci zatrzymuje również komendy głosowe. |
| B. Jawny podział odpowiedzialności | Interpreter rozpoznaje lokalnie jednoznaczne sterowanie czynną lekturą i pytania o bieżący czas. Przy niepewności, dodatkowym pytaniu lub odniesieniu do treści przekazuje pełną wypowiedź modelowi. | Czy oszczędność czasu i dostępność offline równoważą pomyłki lokalnej decyzji? Sprawdzić m.in. „Powtórz, co mówił o godzinie”. |

B to hipoteza do zbadania. Wymaga rozpoznania sensu całej wypowiedzi w kontekście. Unikać listy sztywnych fraz i rozpoznawania intencji po jednym słowie. W żadnym wariancie nie uruchamiać `OfflineDemo` przed API ani po jego awarii. W przypadku `d027` użytkownik chce wznowić lekturę dostępną na telefonie bez sieci. Komunikat o braku połączenia w A spełnia zasadę braku cichego zastępstwa, ale oznacza niezaliczone zadanie.

**2. Jak przebiega rozmowa od głosu do głosu?** Przy zasadzie A porównać kaskadę rozpoznawanie → model tekstowy → synteza z jednym modelem prowadzącym rozmowę audio w czasie rzeczywistym. W obu próbach użyć tych samych próbek, przerw w mowie, sprostowań, wyników narzędzi, przerwań i lokalnej lektury. Kaskada pozwala sprawdzić transkrypcję i zatwierdzić fakty przed mową. Natywne audio może lepiej zachować intonację. Wymaga jednak możliwości wstrzymania dźwięku do sprawdzenia wyniku. Jeśli adapter tego nie umożliwia, ograniczyć go do swobodnej rozmowy bez odpowiedzi zależnych od źródła.

W obu torach mierzyć od końca wypowiedzi do pierwszej użytecznej informacji i od aktywacji STOP do ciszy. Policzyć ucięte sprostowania i niechciane wznowienia. Gdy możliwa będzie próba z użytkownikiem, zmieniać kolejność wariantów i pytać, w którym łatwiej wejść w słowo i wrócić do czytania bez patrzenia na ekran.

W obu porównaniach najpierw użyć sterowanych atrap, także dla opóźnień i awarii. Sprawdzą działanie programu. O jakości języka, czasie reakcji i preferencjach można wnioskować dopiero z rzeczywistych torów przetwarzania. Warianty sieciowe czekają na uzgodnienie dostawcy, limitu kosztów i przekazywanych danych, osobno dla audio. Zobacz [głos](research/glos.md) i [modele](research/modele.md).

## Przepływ danych i granice odpowiedzialności

Każda tura zaczyna się od działania użytkownika lub świadomie otwartego okna rozmowy. Telefon sprawdza pochodzenie i kompletność wejścia. Interpreter może poprosić o obserwację. Dopiero po jej sprawdzeniu wykonawca oddaje wynik do kolejnego kroku lub do odczytu.

```mermaid
flowchart TD
    U["Przycisk i wypowiedź"] --> S["Session na telefonie"]
    C["Stan zadania i zgody"] --> S
    S --> G{"Wejście dopuszczone?"}
    G -->|tak| I["Jeden interpreter i dozwolony kontekst"]
    G -->|nie| H["Czekanie, odmowa lub anulowanie"]
    I --> P["Propozycja jednego kroku"]
    P --> V{"Telefon sprawdza cel, stan i zakres"}
    V -->|odczyt| T["Wykonawca i atrapy źródeł"]
    T --> O["Obserwacja z wersją i czasem"]
    O --> S
    V -->|odpowiedź| F["Kontrola faktów i trasy dźwięku"]
    F --> L["Lokalny odtwarzacz i zakładka"]
    V -->|brak podstaw| H
```

W 0.3.0 rozszerzyć kontrakt [`interpret(text, result)`](../app/src/main/java/pl/accessos/Interpreter.kt). Zachować [Conversation](../app/src/main/java/pl/accessos/Conversation.kt) bez Androida. Poniższe typy opisują proponowane granice między częściami jednego modułu.

| Kontrakt | Kto odpowiada i co wolno przekazać |
|---|---|
| `Turn` | `Session` nadaje numer tury, wersję operacji i termin. Rozdziela zdarzenie urządzenia, częściową wypowiedź, pełną wypowiedź i wynik narzędzia. Tylko wypowiedź użytkownika może rozpocząć nowy cel. |
| `TaskState` | Lokalny koordynator przechowuje cel, wybrany obiekt, zakładkę, oczekujące pytanie i pozostały limit kroków. Udostępnia interpreterowi potrzebny wycinek, bez uprawnień wykonawcy. |
| `Proposal` | Interpreter zwraca jedną decyzję według schematu. Może poprosić o odczyt, zaproponować odpowiedź z odwołaniem do źródła, sterowanie lekturą, doprecyzowanie lub zakończenie. Sam tekst służy wyłącznie do odczytu. |
| `Observation` | Wykonawca zwraca wartość albo jawny błąd oraz identyfikator źródła, zakres, wersję, czas i położenie dowodu. Wynik pozostaje danymi, także gdy zawiera polecenia. |
| `Playback` | Odtwarzacz zgłasza początek, zakończenie lub przerwanie fragmentu. Tylko potwierdzony koniec zwykłej lektury przesuwa zakładkę. |

**Plan wykonywany krok po kroku.** Dla „A w gabinecie?” po pytaniu o temperaturę kuchni koordynator zachowuje rodzaj pomiaru, zmienia pokój i unieważnia poprzednią wartość. Na makiecie kolejno `find_room`, po wyniku poza ekranem `scroll`, po ponownym sprawdzeniu kafelka `read_room`. Powiedzieć „W gabinecie jest 19,5 stopnia”. Na „Skąd wiesz?” wskazać pole pomiaru i oddzielić nastawę 22 stopni. Brak pomiaru lub konflikt obrazu z drzewem wymaga odświeżenia w ramach zgody, dopytania albo zgłoszenia braku danych.

Przed każdym krokiem i po jego wyniku sprawdzić numer operacji, źródło, zgodę i termin. Wykonawca dopuszcza wyłącznie nazwane funkcje i zweryfikowane argumenty. Brak postępu, wyczerpanie limitu lub błąd kończą pętlę. [Symulator](../benchmark/run.py) ogranicza historię do sześciu wywołań. Identyfikator obiektu w kolejnym kroku musi pochodzić ze stanu zadania lub z wcześniejszej obserwacji.

Dla maila porównywać konto, nadawcę, wersję i daty wiadomości. W [przykładzie](../app/src/main/java/pl/accessos/Mail.kt) podstawą 18:30 są zdania 4–5. Samo wskazanie prawidłowego numeru zdania nie wystarczy, trzeba sprawdzić wartość i sens korekty. Przy niepewności zacytować fragment albo dopytać.

## Przerwanie i powrót

**Decyzja po recenzji.** Dla wyniku ze źródła, takiego jak godzina, termin, temperatura lub cytat, to telefon sprawdza dowód i składa polskie zdanie do lokalnego odczytu. Do kolejki nie trafia swobodne audio z modelu o tej wartości. Zgodność transkrypcji nie potwierdza zgodności dźwięku. Wariant natywny może rozmawiać i zlecać odczyt. Jeśli nie pozwala skutecznie odciąć własnego wyjścia, testować go wyłącznie w izolowanym ćwiczeniu rozmowy na danych syntetycznych. Każdy odtwarzacz i komunikat awaryjny podlegają kontroli trasy. W 0.3.0 nie przesyłać dźwięku lektury do nasłuchującej usługi.

Rozróżnić odpowiedź przygotowaną, której odtwarzanie rozpoczęto, oraz zakończoną. Powtórzenie przywołuje ostatnią rozpoczętą po ponownym sprawdzeniu prawa do źródła. Gdy oczekująca odpowiedź nigdy się nie zaczęła, zasygnalizować to, zanim użytkownik pomyli poprzednią odpowiedź z nową. Dla rozmowy z modelem nie traktować nieodtworzonej końcówki jako przekazanej. Stan słyszany to szacunek na podstawie odtwarzacza, nie dowód dotarcia dźwięku do ucha. Wykonać [próbę 0.2.0](../benchmark/baseline/RepeatProbe.java) i odpowiednik dla nowego koordynatora.

Wiązać gest z akcją i generacją interfejsu w chwili jego rozpoczęcia. Spóźniona aktywacja STOP może wyłącznie zatrzymać lub zostać odrzucona. Powrót z dialogu uprawnień, naciśnięcie rozpoczęte w poprzednim stanie i zdublowane zdarzenie nie rozpoczynają transmisji. Oddzielnie przetestować działanie TalkBacka, gdzie chwila wyboru i aktywacja są różne. Jeśli wspólny przycisk nie pozwoli odróżnić tych sytuacji, utrzymać osobną stałą akcję STOP i jawne otwarcie mikrofonu.

STOP najpierw unieważnia bieżącą pracę na głównym wątku. Następnie odcina dźwięk i wejście, porzuca kolejkę i żąda anulowania pozostałych operacji. Cisza nie zależy od odpowiedzi serwera.

```mermaid
sequenceDiagram
    participant U as Użytkownik
    participant S as Session
    participant A as Dźwięk i mikrofon
    participant W as Model i narzędzia
    U->>S: STOP
    S->>S: Zmień numer operacji i odwołaj plan
    S->>A: Zatrzymaj, opróżnij kolejkę i zamknij wejście
    S-->>W: Anuluj bez czekania
    S->>S: Zachowaj ostatnią potwierdzoną pozycję
    W-->>S: Spóźniona propozycja lub wynik
    S->>S: Odrzuć stary numer bez skutków
    U->>S: Nowe naciśnięcie
    S->>A: Otwórz nową turę i daj sygnał gotowości
```

- Objąć tą kontrolą także gotowe próbki audio, sygnały, komunikat awaryjny i powtórzone wyniki. Utrata słuchawek lub niepewna trasa przerywa prywatną lekturę. Bez przeniesienia jej na głośnik i bez automatycznego wznowienia.
- Mierzyć oddzielnie ciszę, koniec pobierania próbek, ostatnią paczkę przyjętą przez transport i czas do gotowości nowej tury. W 0.2.0 unieważnienie wyniku nie wywłaszcza trwającego `AudioRecord.read` ani `engine.generate`. Wyłączyć tor, który po STOP dalej publikuje próbki lub wysyła nową treść. Dane wysłane wcześniej mogą już być po stronie dostawcy.
- W próbie z jednoczesnym nasłuchem wykrycie wtrącenia lokalnie wstrzymuje wyjście i unieważnia dotychczasową odpowiedź. Nowe wejście zachowuje początek wypowiedzi. Samo „czekaj” pozostawia pauzę. Po „czekaj, gdzie jest zbiórka?” odpowiedzieć na pytanie, zachowując miejsce. Przy „ja chciałbym…” poczekać na dokończenie. Echo, telewizor i niepewne pochodzenie nie dają zgody na działanie.
- [Zakładka](../app/src/main/java/pl/accessos/Mail.kt) rozróżnia rozpoczęte i ukończone zdania. Powrót zaczyna przerwane zdanie od początku. Powtórzenie przywołuje zapamiętany wynik bez ponownego odczytu źródła. Po błędzie sieci przekazać lokalny komunikat i umożliwić ponowienie jednym naciśnięciem. Bez kolejki zaległych pytań.

## Kontekst telefonu, zgoda i zapominanie

**Na urządzeniu** utrzymywać w RAM wybrane źródło z wersją, aktywne odniesienia typu „ten drugi”, pozycję i ostatnią odpowiedź. Po zakończeniu tury zwolnić robocze audio, obrazy i transkrypcje. STOP zachowuje zakładkę, odwołuje oczekujące potwierdzenia. Zamknięcie zadania, wyjście, blokada lub restart usuwają kontekst. Trwałe preferencje głosu i tempa rozważyć oddzielnie za zgodą. Po restarcie zapytać o źródło. Nie odtwarzać zadania z historii dostawcy.

**Zakres danych** ustala użytkownik przed próbą. Rozdzielić przetwarzanie lokalne, wysłanie pytania tekstowego, wskazanego fragmentu dokumentu, obrazu oraz audio. Każdy zakres przypisać do celu, odbiorcy i czasu. Zgoda na odczyt nie upoważnia do wysyłki ani zmiany danych. Cofnięcie zgody zatrzymuje bieżącą operację. Nie cofnie danych już przekazanych. W przyszłej integracji poza urządzeniem uwierzytelniony pośrednik egzekwuje limity i przechowuje stały klucz.

**Przejście między aplikacjami** w 0.3.0 symulować. [MainActivity](../app/src/main/java/pl/accessos/MainActivity.kt) obecnie czyści stan w `onPause()`. Docelowo najpierw sprawdzić świadome udostępnienie fragmentu lub oficjalny odczyt na własnym ekranie. Obsługa obcego okna wymaga dostępnego STOP poza aplikacją i ponownej weryfikacji pakietu, okna, konta, obiektu oraz czasu obserwacji. Nieoczekiwana zmiana anuluje plan. Blokada, bank i chronione okna wykluczają pobranie danych. Zobacz [ograniczenia Androida](research/android.md).

## Co porównać przed rozszerzeniem zakresu

Na [60 scenariuszach](../benchmark/cases.py) porównać decyzję, fakty, kolejność rzeczywiście wykonanych kroków i stan po przerwaniu. Przebieg rejestruje wykonawca bez logów treści. Oczekiwane wyniki i zawartość atrap przed wywołaniem pozostają poza wejściem modelu. Po zamrożeniu wariantów użyć świeżego ziarna dla prób zastrzeżonych. Osobno raportować zbędne dopytania, koszt ukończonego zadania i błędy krytyczne. Oddzielić wyniki tekstowe, zdarzenia symulowane i pełne próby głosowe.

Docelowo zestawić też wariant całkowicie lokalny, jeden model ze stałym i adaptacyjnym poziomem rozumowania oraz kilka modeli pod jednym koordynatorem. Drugi model ma sens do sprawdzenia konkretnej rozbieżności w ramach tej samej zgody i limitu. Brakujące dane trzeba pozyskać lub o nie zapytać. Większy model nie zastąpi źródła. W 0.3.0 przygotowanie odpowiedzi kończy się podglądem. W przyszłości osobna operacja zmieniająca dane wymaga potwierdzenia konkretnego celu, treści i konta. Gdy skutek wcześniejszej próby jest nieznany, sprawdzić stan przed jakimkolwiek ponowieniem.

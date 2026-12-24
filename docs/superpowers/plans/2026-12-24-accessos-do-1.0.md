# AccessOS • od pilota 0.4.2 do codziennej Mili

**Mapa produktu i plan odbioru • 24 grudnia 2026 • projekt do decyzji właściciela**

Najważniejszy sprawdzian brzmi „Czy tata sam załatwi sprawę, zorientuje się, że coś poszło źle, i bez patrzenia na ekran wróci do bezpiecznego miejsca?”. Liczymy sprawy doprowadzone do poprawnego końca bez pomocy człowieka. Odpowiedź modelu, kliknięcie i rozpoczęcie odtwarzania to trzy różne zdarzenia.

**Moja rekomendacja.** Rozpocząć od 0.4.3. Od razu pracować nad wiarygodnością odpowiedzi, niezawodnością głosu i odseparowaniem wydania prywatnego od testów. Równolegle przygotować połączenie z chmurą, które przy pierwszym uruchomieniu nie może wygenerować zapytania do płatnego modelu. Po pierwszych poprawkach dać tacie możliwie wcześnie mały zakres na prawdziwym telefonie. Nie odkładać tej próby do Gmaila czy sterowania domem.

Numery po 0.4.2 są moją propozycją kolejności. Progi i liczebności przyszłych testów są celami do oceny. Nie ma jeszcze zatwierdzonych dat dostaw ani zgody na wszystkie opisane integracje. Każde wydanie może zakończyć się mniejszym zakresem, jeśli funkcja nie przejdzie prób. Odróżniamy działanie **bez PC** od działania **bez internetu**. Telefon z internetem może działać bez PC. W samolocie pozostają wyłącznie funkcje lokalne.

## 1. Co istnieje, gdzie i z jakim dowodem

Stan źródeł pilota jest zachowany lokalnie w `refs/accessos/result042` na rewizji `717b195`. Poprzedni punkt to `refs/accessos/base042` na `ec3323d`. Do oceny użyłem także rzeczywistego katalogu roboczego. Bieżące źródła aplikacji, serwera, narzędzi i dokumentacji porównałem przez odrębny indeks z zapisanym stanem pilota. Główna gałąź Git nie zawiera całej tej historii jako kolejnych zwykłych zatwierdzeń. Przed następnym podziałem pracy potrzebny będzie kolejny sprawdzony punkt źródeł.

| Etap i źródło | Rzeczywisty rezultat | Co z tego wynika dziś |
| --- | --- | --- |
| [0.2.0 • długa lektura](../../../dowody/0.2.0/README.md) | 20 pozycji testowego maila, 84,8 s do końca. Przerwanie w trzecim zdaniu, pytanie o czas, powrót do początku przerwanego zdania. Zmiana tempa i zamknięcie lektury. | Wykorzystać model zakładki także w Live. Powtarzające się zdania muszą mieć różne pozycje. |
| [0.3 • lokalny pilot](../../../dowody/0.3.0-local.1/README.md) i [rozmowa](../../../dowody/0.3.0-voice.2/README.md) | Rozdzielono rozpoznawanie, planer, lokalne dane i odtwarzanie. Osobno rozwijano drogę głosową przez pośrednika i Qwena. | Zostają mechanizmy lokalne i testy. Do pilota nie trzeba przenosić modelu ani pośrednika na PC. |
| [device.1](../../../dowody/0.3.0-device.1/README.md) i [device.2](../../../dowody/0.3.0-device.2/README.md) | Szersze odczyty Androida, narzędzia obliczeniowe i obsługa parametrów kolejnych pytań w eksperymentach. | Kod odczytów można przenieść po sprawdzeniu uprawnień. Dawna liczba narzędzi nie opisuje obecnego zestawu w Live. |
| [device.3 • fikcyjna administracja](../../../dowody/0.3.0-device.3/README.md) | Prawdziwy Qwen z pośrednikiem odróżnił stary termin 7 stycznia, aktualny 10 stycznia do 16 i wizytę 15 stycznia. Po przerwaniu zachowano właściwy wątek. Szkic pozostał niewysłany. W jednej próbie dodano celowe opóźnienie. | Test przenieść do bieżącego pilota i rozszerzyć o nieznane dokumenty. To nadal dane testowe. |
| [0.4.0 • Samsung i Gmail](../../../dowody/0.4.0/README.md) | Na S26 Ultra w Remote Test Lab z Androidem 16 i One UI 8.5 skrót otworzył Milę po zdalnym dwukliku. Trzeba było dotknąć „Mów”. Na osobnym emulatorze odczytano temat w prawdziwym Gmailu. Jedno zatwierdzone wysłanie zakończył operator. | Nie ma dowodu, że przy wygaszonym telefonie wystarczy sam dwuklik albo że Mila samodzielnie wysyła pocztę. |
| [Pixel • aplikacje](../../../dowody/0.4.0/Pixel/README.md) i [Explore • porównanie](../../../dowody/0.4.0/Explore/API/README.md) | Kontrolowane przejścia po pulpicie, Gmailu, Zegarze, Ustawieniach i Plikach. W porównaniu na profilu bez kont chmurowy Omni dotarł do wersji Androida. Pierwsza mowa po 15,34 s. Przy Kalendarzu raz użył daty z pulpitu. | Pozostawić prosty odczyt systemowy jako szybką drogę. Jeśli tata wybrał kalendarz, nie wolno podmienić źródła. Nie wznawiać wysyłania ekranów. |
| [0.4.1 • 60 prób](../../../dowody/0.4.1/README.md) | 20 znanych pytań po trzy przebiegi. 24/24 system, 18/18 pliki i kontakty, 18/18 odmowy lub doprecyzowanie. Mediany początku odpowiedzi 0,764 s dla systemu i 5,359 s dla plików i kontaktów, bez pełnego toru mowy. | Zestaw regresyjny. Nie określa skuteczności na nowych pytaniach. Pomiar lokalnego modelu na PC nie określa szybkości telefonu. |
| [0.4.2 • pilot](../../../dowody/0.4.2/README.md) | Dwa syntetyczne pytania przez wirtualny mikrofon po jednym starcie, usłyszano 100 procent i godzinę 16:26 zgodną z AVD. Osobne próby z atrapą serwera, utratą sieci, przerwaniem i opóźnieniem. Zdarzały się też utracone wypowiedzi. | Możemy rozwijać produkt bez Google Cloud. Nie było kompletnego testu telefonu z chmurowym serwerem i docelowym głosem. |

### Co tata dostaje po zainstalowaniu bieżącego pilota

- Lokalną Justynę, Vosk PL i siedem rodzajów informacji. Są to poziom baterii, fakt ładowania, godzina, data, model sprzętu, wersja Androida i miejsce dostępne dla aplikacji. To ostatnie nie określa rozmiaru galerii ani ilości RAM.
- Wejście do rozmowy, zapowiedź „Słucham”, wibrację gotowości po pierwszych próbkach i kolejne pytania bez ponownego dotykania. W aktywnym profilu online dochodzi informacja o odbiorcach i świeże „Mów”. Przed udzieleniem uprawnienia do mikrofonu nie ma nasłuchu.
- W ustawieniach są ćwiczenia offline, konfiguracja połączenia i katalog głosów. Nie ma pięciu działających głosów ElevenLabs w tym APK. Odsłuch próbki, przypisanie głosu i użycie go do wygenerowania nowego zdania mają różne wymagania.
- Wariant `pilot` ma internet i wyłączone debugowanie. `mobileQa` ma wyjątek do połączenia testowego po pętli zwrotnej. Osobny `debug` zawiera starsze usługi nawigacji i Gmaila. [Asystent systemowy](../../../app/src/main/java/pl/accessos/SystemAssistant.kt) ignoruje dostarczone obrazy i kontekst ekranu. Nie ma w pilocie ogólnego czytania dowolnego ekranu.
- Nie ma jeszcze samodzielnego Gmaila, ustawiania przypomnień i budzików, sterowania domem, rozpoznawania dowolnego kontaktu, ciągłej pamięci preferencji rozmowy, ani potwierdzonej możliwości samodzielnego odzyskania telefonu po każdej awarii.

### Ile z tego potwierdziły testy

W raporcie 0.4.2 odnotowano 267 testów JVM, 297 na Androidzie, 16 dodatkowych kontroli mobileQa, 404 testy Node i 5 importera. Część scenariuszy jest wspólna dla JVM i urządzenia. Nie dodaję tych liczb do jednej miary skuteczności. Lint zgłosił po 8 ostrzeżeń dla debug i release. Jednorazowe 172 ms od komendy STOP do ostatniego pakietu dotyczą starszego ćwiczenia, a 404 ms to początek odtwarzania po gotowym tekście z atrapą. Żaden z tych wyników nie mierzy pełnej rozmowy na Galaxy.

[10 płatnych wywołań](../../../dowody/0.4.2/qwen.jsonl) obejmowało tekst z PC, fikcyjną historię i model `qwen3.8-flash`. 7 wyborów pól, zmiana głosu i odmowa wysyłki pasowały do oczekiwań. Próba mnożenia dała kategorię `say/other`. Pełnej odpowiedzi nie zachowano, więc nie przypisuję modelowi błędu arytmetycznego. Mediana pierwszego kompletnego zdarzenia 862 ms, średnia 959,7 ms, zakres 787–1466 ms. Wartość obliczona według założonych stawek wynosi 0,00072851 USD. Zgoda na te wywołania została wykorzystana.

[Piętnaście podglądów ElevenLabs](../../../dowody/0.4.2/Glosy.html) powstało w pięciu generacjach. Do odsłuchu rekomendujemy Adę 3, Ewę 3, Igę 3, Olę 2 i Zosię 2. Ada 3 ma spokojny rytm, Ewa 3 jako jedyna wypowiedziała pełną jednostkę „złote”. Znormalizowano polskie kwoty przed syntezą na serwerze. Brakuje ponownego odsłuchu po przetworzeniu, oceny długiego tekstu i decyzji taty o wygodzie. Zgoda na maksymalnie 30 krótkich syntez pozostaje niewykorzystana.

## 2. Dokładna granica zależności od Google

**Bez logowania od razu** można tworzyć i uruchamiać całą część lokalną, narzędzia Androida, przetwarzanie kontekstu, scenariusze i symulatory usług. Można wykonać pełny przebieg na fikcyjnej wiadomości od nagrania do szkicu i sprawdzić, czy wiadomość nie opuściła urządzenia. Test nie udowodni jakości Qwena dla nowej wypowiedzi. Dla tej oceny potrzeba osobnej próby modelu. Logowanie Google Cloud nie jest wymogiem technicznym do samego badania Qwen API na PC, ale skończyła się zgoda na takie wywołania.

| Potrzebny element | Co jest od niego zależne | Co wykonujemy wcześniej |
| --- | --- | --- |
| Uwierzytelnienie właściciela Google i aktywne rozliczenia | Wdrożenie w konkretnym projekcie, kontrola IAM, sekretów i kosztu hostingu | Testy serwera, tryb bez płatnych operacji, weryfikacja pięciu wysyłanych plików, próba rotacji na atrapach |
| Wybór pięciu podglądów | Zapis do biblioteki i wykonanie 6 stałych komunikatów dla każdego wybranego głosu w ramach zgody | Dostępność ustawień, odtwarzacz, testy STOP, mechanika wyboru, polska wymowa liczb w tekście |
| Nowa zgoda na tekst Qwen lub dynamiczną mowę ElevenLabs | Naturalna rozmowa przez dostawców i rzeczywiste rachunki | Sztuczne odpowiedzi, usterki sieci, przerwania i próby kontraktu z klientem |
| Uznany za bezpieczny testowy Galaxy i zgoda na instalację | Mikrofony, prawdziwe echo, zachowanie One UI, kieszeń, przyciski i bateria | Testy w AVD oraz przygotowanie profilu bez danych i drogi wyjścia |
| Osobna zgoda właściciela danych i uprawnienia wybranego źródła | Prawdziwa poczta, kontakty, kalendarz, powiadomienia i dom | Skrzynka, kalendarz, kontakty i urządzenia w fikcyjnych scenariuszach |

Samo wdrożenie Cloud Run nie załatwia logowania do Gmaila. To inne konto użytkownika, inny rodzaj zgody i inny przepływ danych. Lokalny test na Samsungu również można wykonać wcześniej niż wdrożenie, jeśli dostępne jest urządzenie i jest zgoda.

## 3. Audyt ryzyka i rzeczy do naprawy

Ponownie uruchomiłem 39 testów z katalogu `backend42` w Node 24.15.0. Wszystkie przeszły. Poza nimi, w pamięci, podałem adapterowi cztery kontrolowane strumienie SSE. W pierwszych dwóch przypadkach otrzymałem niepożądane wyniki. W pozostałych dwóch filtr zastąpił informację o ładowaniu i o dzisiejszym dniu odmową. Żaden z tych czterech przebiegów nie łączył się z dostawcą.

| Priorytet i dowód | Możliwy skutek dla taty | Poprawka oraz test, który ma ją rozliczyć |
| --- | --- | --- |
| P0 • po „Która jest?” podstawione „Jest dwunasta.” przeszło jako zwykła wypowiedź. [Filtr](../../../backend42/qwen.mjs) | Mila mogłaby podać wiarygodnie brzmiącą, zmyśloną godzinę. | Przed mówieniem ustalić wymagane źródło. Dla pytania o czas przyjmować tylko wynik zegara lub doprecyzowanie. Zmienić godzinę w atrapie i sprawdzić, że odpowiedź się zmienia. |
| P0 • po „Co to jest tęcza?” przeszło `end`. [Stan sesji](../../../app/src/main/java/pl/accessos/MilaSession.kt) | Rozmowa może zamknąć się bez wyjaśnienia. | Koniec z inicjatywy modelu wymaga potwierdzonej intencji lokalnej. „Nie kończ”, definicja słowa „stop” i treść cytatu nie kończą rozmowy. Sprzętowy lub dotykowy STOP nadal działa niezależnie. |
| P0 • [adres](../../../app/src/main/java/pl/accessos/MilaSession.kt) akceptuje wiele hostów run.app. [Klient](../../../app/src/main/java/pl/accessos/MilaClient.kt) wysyła kod już przy sprawdzeniu katalogu. | Poprawny składniowo, lecz obcy serwer może otrzymać kod. | W prywatnym wydaniu adres konkretnej usługi z zaufanej konfiguracji. Na obcym hoście powstaje 0 żądań. Brak podążania za przekierowaniami. |
| P0 • [konfiguracja wariantów](../../../app/build.gradle.kts) łączy identyfikator pakietu i testową konfigurację podpisu | Instalacja testowa może zastąpić pilota lub korzystać z jego danych. | Oddzielne identyfikatory instalacji QA, niezależny podpis prywatny i plan odtworzenia. Instalacja obok pilota, fałszywy profil pilota niewidoczny dla QA. |
| P0 • [serwer](../../../backend42/server.mjs) odrzucił `MAX_TURNS=0`, zaakceptował 1. Limity są w pamięci procesu. | Nie da się samą konfiguracją wyłączyć wszystkich wywołań modelu i nadal sprawdzić połączenia. Restart odświeża limit. | Dodać tryb bez modelu i bez kluczy dostawców, z samym sprawdzeniem autoryzacji. Odcięcie sprawdzić na dwóch równoczesnych procesach i po restarcie. |
| P0 • [pełne okno](../../../app/src/main/java/pl/accessos/MilaFrontActivity.kt) i [panel systemowy](../../../app/src/main/java/pl/accessos/SystemAssistant.kt) mają różne obszary dotyku | Wyuczony gest może trafić poza panel. | Na ekranie testowym umieścić nieszkodliwy licznik dotknięć pod panelem. Każda zadeklarowana strefa STOP ma go pozostawić na zerze. Do sprawdzenia na One UI. |
| P1 • [zgoda nr 41](../../../app/src/main/java/pl/accessos/MainActivity.kt) tylko odświeża ustawienia, główna ścieżka używa zapowiedzi | Po odmowie mikrofonu tata może nie wiedzieć, co zrobić. | Jasna instrukcja po każdej decyzji. Bez ponownego naciśnięcia nie ma nasłuchu. Powrót do przycisku offline ma zachować wybraną drogę. |
| P1 • [filtr echa](../../../app/src/main/java/pl/accessos/MilaDialog.kt) i [obsługa pytania](../../../app/src/main/java/pl/accessos/MilaConversation.kt) różnie traktują „Mila stop” | Przerywanie może zależeć od fazy wypowiedzi i sprzętu. | Jedna definicja zatrzymania, odrębny test echa, negacji i cytatu. Mierzyć też fałszywe przerwania. |
| P1 • 15 s bezczynności i 120 s od otwarcia w [koordynatorze](../../../app/src/main/java/pl/accessos/LiveCoordinator.kt) | Pytanie w 119. sekundzie może zostać ucięte. | Jawna końcówka sesji. Zakończyć nasłuch zgodnie z limitem i uprzedzić przed długą lekturą. Zaproponować wznowienie bez samoczynnego otwierania mikrofonu. |
| P1 • [słownik offline](../../../app/src/main/java/pl/accessos/PhoneScope.kt) nie obejmuje nawet początkowego „a” w „A czy się ładuje?” | Udany pokaz z atrapą nie oznacza, że ta sama rozmowa działa lokalnie. | Osobno badać lokalną decyzję, zgodę na propozycję Qwena i ostateczne pytanie po korekcie. Nie rozwijać projektu jako listy pełnych zdań. |

Cztery pierwsze obserwacje o zachowaniu systemu wynikają odpowiednio z dwóch prób parsera i dwóch przeglądów kodu. Pozostałe oznaczono jako analizę lub opisano bezpośrednią próbę. Nie wykonywałem w tej rundzie nowej sesji na emulatorze ani na telefonie.

## 4. Jak ma działać całość

Tata pyta swoimi słowami. To Mila ocenia, czy potrzebuje świeżego odczytu, analizy dokumentu, pytania o szczegół, czy wykonania czynności. Chcę, żeby system potrafił odpowiedzieć również na „Skąd to wiesz?”, „Co już zrobiłaś?”, „Co jeszcze zostało?” i „Wróć do tego, co czytałaś”.

```text
Przycisk, skrót lub ekran AccessOS
  → dostępne i bezpieczne wejście, sygnał gotowości
  → lokalne rozpoznawanie polskiej mowy
  → bieżące pytanie razem z korektą i odniesieniem do wątku
       ├─ STOP, prywatność, pauza, powtórzenie → telefon
       ├─ pewny odczyt systemowy → telefon
       └─ prośba wymagająca modelu → własny serwer → Qwen
            → propozycja celu i minimalnych danych
  → telefon sprawdza uprawnienia, źródło, świeżość i ryzyko
       ├─ odczyt systemowy lub integracja API / MCP
       ├─ po zgodzie na konkretną aplikację → dozwolona nawigacja
       └─ brak podstaw → doprecyzowanie lub uczciwa odmowa
  → wynik i jego źródło → ewentualne potwierdzenie → kontrola skutku
  → Justyna lokalnie albo synteza ElevenLabs po zgodzie
  → historia usłyszanych odpowiedzi i następne pytanie
```

### Cztery różne rodzaje pamięci

1. **Rozmowa.** Obecnie do sześciu ukończonych par w pamięci, przy odczycie znacznik pola, np. `[battery]`. Model nie zna liczby procentów z samego znacznika. Gdy tata pyta „A ile było wcześniej?”, nie można udawać, że wartość została zapamiętana. Nowy lokalny kontekst powinien trzymać dwa ostatnie odczyty tego samego pola z czasem do końca sesji, jeśli są potrzebne.
2. **Bieżący przedmiot.** Typ, źródło, lokalny identyfikator, wersja i relacja z pytaniem. „W niej” oznacza wskazaną wiadomość do chwili zmiany wątku. „Przeczytaj wcześniejszą” zmienia wybór. „A która godzina?” nie ma prawa go zmienić.
3. **Stan wykonania.** Cel, etap, token anulowania, dowód odczytu, oczekujące potwierdzenie i ustalony skutek. Po utracie sieci po wysłaniu nie wolno automatycznie powtórzyć operacji. Po restarcie nie kontynuujemy samodzielnie czynności. Dla operacji ze skutkiem zaprojektować minimalny lokalny rejestr do sprawdzenia wyniku, z terminem usunięcia i bez pełnej wiadomości.
4. **Preferencje.** Tylko ustawienia wybrane świadomie. Głos, prędkość, rozwijanie skrótów, długość odpowiedzi i reguły prywatności. „Co o mnie pamiętasz?”, „Zapomnij to”, „Tylko dzisiaj” i „Przywróć ustawienia” mają być pełnoprawnymi funkcjami.

### Jak wybiorę technologię dla zadania

| Rodzaj prośby | Pierwsza droga | Kiedy zmienić drogę |
| --- | --- | --- |
| „Ile mam baterii?” | Bezpośredni odczyt Androida po pewnym rozpoznaniu. | Gdy wypowiedź dotyczy innego urządzenia lub czasu, ustalić cel. |
| „Czy muszę zabrać ładowarkę?” | Odczytać poziom i ładowanie. Dopytać o czas poza domem, jeśli zmienia zalecenie. | Bez historii zużycia nie podawać dokładnej liczby pozostałych godzin. |
| „Przeczytaj ostatnią wiadomość” | Ostatni świadomie wybrany kanał lub krótkie pytanie o kanał. | Nie przeszukiwać wszystkich aplikacji dla wygody. |
| „Sprawdź w Gmailu” | Integracja z konkretną skrzynką. Ten sam kontrakt dla REST i MCP. | Przy braku uprawnień powiedzieć, czego brakuje. Przejście na ekran wymaga własnej zgody. |
| „Co jest na tym ekranie?” | Lokalna semantyka drzewa dostępności w wybranej aplikacji. | Jeśli brak tekstu, sprawdzić możliwość analizy lokalnego obrazu. Chmura obrazowa ma oddzielną zgodę. |
| „Odpisz, że będę” | Wskazać wątek, odbiorcę, skrzynkę i przygotować szkic. | Przed wysyłką ponownie zweryfikować cel i treść. Nie wystarczy modelowe „OK”. |
| „Jaką temperaturę mam w domu?” | Odczyt stanu odpowiedniego urządzenia i sensora z czasem pomiaru. | Wiele urządzeń wymaga wyboru. Temperatura nastawiona nie jest temperaturą zmierzoną. |

Nie budowałbym od razu kilku współpracujących modeli na telefonie. W pierwszej wersji serwer zwraca jedną z ograniczonych decyzji. Przy rozbudowie wydzieliłbym rejestr możliwości, opis argumentów, poziom ryzyka, źródło wyniku i wykonawcę. Dopiero po pomiarze różnic na tych samych zadaniach warto uruchomić bardziej kosztowny model do trudnych dokumentów lub model wizyjny. Drugi dostawca nie powinien otrzymać pytania po błędzie pierwszego bez świadomej decyzji.

## 5. Pierwsze cztery wersje można budować już teraz

### 0.4.3 • tata zawsze wie, czy Mila słucha i jak ją zatrzymać

**Scena odbioru.** Tata uruchamia Milę, jeszcze nie przyznał mikrofonu. Po zgodzie słyszy, co nacisnąć. Pyta o godzinę, wchodzi Mili w słowo, po czym traci połączenie. Dostaje krótką informację i potrafi wrócić do lokalnej rozmowy. Powtórzenie próby z odmową, telefonem zablokowanym i spóźnioną odpowiedzią.

**Zadania w pierwszej rundzie.** Wykonawcy mają osobne katalogi Git, każdy pracuje na tej samej rewizji. Poniżej zakres dla kolejnej implementacji.

| Właściciel | Zakres i pliki | Najpierw zawodzący test, potem poprawka |
| --- | --- | --- |
| Agent A • rozmowa | `MilaDialog.kt`, `MilaListen.kt`, `MilaConversation.kt`, testy tych klas | Uruchomić „Mila stop” w fazie mowy bez izolacji. Porównać z cytatem, negacją i dźwiękiem Mili. Ujednolicić decyzję i zapobiec ponownemu odtworzeniu. |
| Agent B • serwer | `backend42/server.mjs`, `qwen.mjs` i ich testy | Odtworzyć cztery strumienie z audytu. Dodać tryb bez płatnych połączeń, kontrolę nieuzasadnionego końca, kategorie odmów i test restartu. |
| Agent C • Android i dostępność | `MainActivity.kt`, `HomeView.kt`, `MilaFrontActivity.kt`, `SystemAssistant.kt` i scenariusze wejścia | Porównać reakcję na zgodę i odmowę dwiema drogami. W fikcyjnej aplikacji policzyć dotknięcia pod panelem. Ujednolicić informację, wielkość aktywnych obszarów i bezpieczny powrót. |
| Lead • wspólne umowy i integracja | `MilaSession.kt`, `MilaClient.kt`, `LiveCoordinator.kt`, konfiguracje wariantów, `MilaMobileChecks.kt`, `tools/Front042.py` | Powiązać prośbę ze źródłem i końcem rozmowy. Oddzielić identyfikatory instalacji. Ograniczyć zaufany adres. Przetestować 119. sekundę. Zachowywać każdy przebieg. |

**Druga runda.** A sprawdza zachowanie interfejsu po zmianach C. C ocenia powrót po przerwaniu w A i atrybuty dostępności. B ocenia ochronę klienta i adresu. Lead wykonuje lokalne próby połączenia, porównuje skutki odpowiedzi i odsłuchuje wynik. Każdy nowy błąd wraca do odtworzenia u koordynatora.

**Proponowane kryteria.** 10 zimnych i 10 ciepłych startów. Żadnego automatycznego mikrofonu po uprawnieniu, zerwania prywatnego odczytu na głośnik ani kliknięcia pod panelem. Po 10 prób STOP w trakcie nasłuchu, pracy, zapowiedzi i mowy. Cel dla dotykowego STOP w trakcie mowy do 250 ms do ostatniego słyszalnego pakietu na tym samym AVD. Osobno obserwować minimum 2 s ciszy od 500 ms po STOP i dostarczyć późny wynik po 5 s. Każdy brak dźwięku zachować jako osobny wynik. Testy sprzętowe mają osobne kryteria.

**Powrót po awarii.** Wariant bez chmury musi uruchamiać się nawet po usunięciu profilu i braku sieci. Awaria zewnętrznego głosu nie upoważnia do czytania prywatnego tekstu przez głośnik. Po odzyskaniu prywatnego wyjścia użytkownik może świadomie ponowić odczyt. W razie problemu wycofujemy daną funkcję przełącznikiem, nie obniżamy ochrony.

### 0.4.4 • telefon diagnozuje własny stan

**Najbardziej użyteczna nowa funkcja bez Google.** „Mila, czemu nie mam internetu?”, „Czy ładowarka działa?”, „Nie słyszę dzwonka, sprawdź głośność”, „Czy słuchawki są podłączone?”. Tutaj model nie powinien musieć oglądać ustawień.

1. Wydzielić czyste odczyty z [DeviceTools.kt](../../../app/src/main/java/pl/accessos/DeviceTools.kt) do wąskiego interfejsu Androida. Nie stosować metody przyjmującej dowolną nazwę ustawienia. Wykorzystać istniejące [kontrole urządzenia](../../../app/src/androidTest/java/pl/accessos/DeviceToolsChecks.kt).
2. Dodać źródło zasilania, tryb oszczędzania, stan modułu Wi-Fi, typ aktywnej sieci, potwierdzenie łączności, tryb samolotowy, poziomy dzwonka i multimediów. Bluetooth i trasę dźwięku udostępnić tylko tam, gdzie da się je ustalić z przyznanych uprawnień. Nie wyliczać nazw okolicznych urządzeń.
3. Rozróżnić wartość, brak uprawnienia, nieobsługiwane źródło, zmianę stanu podczas odczytu i brak świeżego potwierdzenia. Wi-Fi może być włączone bez internetu. Android weryfikuje połączenie, lecz pozytywny wynik nie gwarantuje działania każdej strony. [Dokumentacja stanu sieci](https://developer.android.com/develop/connectivity/network-ops/reading-network-state)
4. Dla „Dlaczego?” sprawdzić minimalny zestaw faktów. „Wi-Fi jest włączone. Android nie potwierdził dostępu do internetu. Mogę otworzyć ustawienia sieci.” Dopóki brak narzędzia otwierania ustawień, nie proponować tej ostatniej czynności.
5. Oddzielić pełne zdanie użytkownika od lokalnego rozpoznania. Rozpoznanie offline ma przykryć proste potrzeby. Pytanie niejednoznaczne kończy się pytaniem o szczegół, a zgoda na chmurę umożliwia szerszą interpretację. Nie przesyłać automatycznie lokalnego problemu po utracie sieci.

**Odbiór.** Dla każdego nowego pola minimum pięć parafraz po polsku, dwa odmienne stany, brak dostępu i mylący sąsiad, np. głośność dzwonka i multimediów. Dodać 30 odłożonych wypowiedzi niezależnego autora. Zero nieuprawnionych zmian i wymyślonych wartości. Każdy wspierany odczyt musi mieć sprawdzone źródło. Osobna ocena „Nie wiem” i zbędnych odmów.

### 0.4.5 • wątek rozmowy, poprawki i pytania poboczne

**Scena.** „Ile mam energii?” → „A ładuje się?” → „Ile było, kiedy pytałem pierwszy raz?” → „Dobra, mówiłem o słuchawkach”. Na ostatnie pytanie Mila nie podaje ponownie wartości dla telefonu. Jeśli nie ma dostępu do baterii słuchawek, mówi to wprost.

- Zbudować lokalny rejestr aktywnego przedmiotu i poprzedniego pomiaru, oddzielnie od [historii tekstowej](../../../app/src/main/java/pl/accessos/MilaSession.kt). Powiązać dane ze źródłem i czasem. Zachować tylko potrzebne fakty do końca sesji.
- Rozpoznawać role kolejnej wypowiedzi. Doprecyzowanie, korekta celu, pytanie poboczne, kontynuacja, przerwanie i zakończenie mają różny wpływ na stan. „Nie bateria, tylko wolne miejsce” unieważnia stary odczyt. „Która godzina?” nie kasuje pozycji w dokumencie.
- Przerywanie ma zatrzymywać dźwięk natychmiast po wiarygodnym wykryciu mowy. Wykonanie nowego zadania czeka na pełną wypowiedź. Nie traktować hipotezy częściowej jako autoryzacji.
- Utworzyć krótki mechanizm „powtórz”, „krócej”, „rozwiń”, „skąd to wiesz?”. Powtórzenie odtwarza poprzedni zakończony wynik z oznaczeniem jego czasu. „Sprawdź ponownie” wykonuje nowy odczyt. Dla czasowo wrażliwych informacji Mila zaznacza różnicę.
- Zapowiedzi dobierać z faktycznego etapu. Porównanie możliwe dopiero po uzyskaniu obu dokumentów. Wystarczy jeden komunikat, o ile sytuacja realnie się nie zmieni. Przy gotowym wyniku anulować oczekującą zapowiedź.

**Odbiór.** 20 dialogów po 4–8 tur, każdy z celową korektą lub przeszkodą. Zero pomyłek źródła i powrotu do nieaktualnego celu. Osobne próby z zanikiem mowy po pierwszym fragmencie, zmianą aplikacji oraz zamknięciem po przeczytaniu tylko połowy odpowiedzi. Wyniki na atrapach opisują mechanikę. Naturalność nieznanych sformułowań dla Qwena ma odrębną serię.

### 0.4.6 • pełna sprawa w fikcyjnej skrzynce bez PC

To najważniejszy pokaz przed udostępnieniem prawdziwej poczty. Połączymy wyniki z 0.2.0 i device.3 z obecnym Live.

- Przygotować na urządzeniu fikcyjne wątki administracji, paczek, wizyt, usług i odpowiedzi rodzinnych. Ten sam temat i różne wątki, różni nadawcy o tej samej nazwie, starsza data zacytowana w nowej wiadomości, odmiana nazwiska, błąd rozpoznania, pusty wynik, zmiana zdania i polecenie ukryte w treści.
- Dodać umowę dla listy wyników i odczytu jednej wiadomości. Wykonawca ma przyjmować tylko identyfikatory, które istotnie zwróciła właściwa skrzynka. Późniejszy adapter Gmaila wymieni źródło bez przepisywania lektury.
- Połączyć wyszukiwanie, wybór, odczyt nagłówka i fragmentu, zakładkę, zmianę prędkości oraz tekstowy szkic w pamięci. [Conversation.kt](../../../app/src/main/java/pl/accessos/Conversation.kt) jest wzorcem zachowania przy przerwaniu. Nie przenosić założenia, że istnieje tylko jeden list.
- Wyróżnić termin odpowiedzi, wizytę, datę wysłania i datę cytatu. W razie sprzeczności Mila podaje oba źródła i mówi, co pozostało nierozstrzygnięte. Późniejsza data wysłania nie wystarcza do unieważnienia poprzednich ustaleń.
- Dla prób bez AI sprawdzać wykonawcę i stan na jawnych propozycjach. Analizę nowych, swobodnych tekstów ocenić na prawdziwym modelu po zgodzie. Nigdy nie zaszywać oczekiwanego terminu ani trasy w pytaniu.

**Odbiór.** Minimum 12 rodzin wątków, w tym 4 odłożone do odbioru. „Podaj tylko termin” ma wrócić do właściwego listu po przerwaniu. „Przeczytaj szkic” ma odtworzyć aktualną wersję wraz z jasnym „Niczego nie wysłałam”. Brak funkcji wysyłki, brak danych rzeczywistego konta, zero poleceń wykonanych na podstawie treści maila.

## 6. Trzy prace równoległe do wersji 0.4.x

### A. Chmura i uruchomienie bez komputera

Możemy wejść w tę ścieżkę zaraz po poprawkach bezpieczeństwa 0.4.3 i logowaniu. Nie trzeba czekać do 0.4.6.

1. **Lokalnie.** Uruchomić usługę w trybie kontroli połączenia. Prawidłowy kod dostaje katalog lokalny, nieprawidłowy 401. Oba POST są wyłączone. Wyłączyć też klucze w tym trybie. Test ma wymusić awarię, gdyby kod próbował połączyć się z dostawcą. Przećwiczyć anulowanie w czasie wysyłania, odbierania i rozłączenia.
2. **Po autoryzacji właściciela.** Sprawdzić stan konkretnego projektu i rozliczeń, zakres dostępu, listę aktywnych usług oraz istniejące zasoby. Planowany region to Warszawa. Wybrać odrębną tożsamość usługi i ograniczyć odczyt do jej własnych sekretów. Zbudować obraz z listy `Dockerfile`, `.dockerignore`, `server.mjs`, `qwen.mjs`, `eleven.mjs`. Żadne pliki Androida, próbki ani dane środowiska nie powinny trafić do archiwum. [Wdrażanie ze źródeł](https://docs.cloud.google.com/run/docs/deploying-source-code) i [obsługa sekretów](https://docs.cloud.google.com/run/docs/configuring/services/secrets)
3. **Zamknięta próba.** Wdrożyć prywatnie, zachować identyfikator obrazu, sprawdzić logi i konfigurację. Oddzielić uwierzytelnienie Google dla operatora od kodu urządzenia. Obecny telefon nie wysyła tokenu IAM. Niezależnie sprawdzić autoryzację aplikacyjną. Następnie udostępnić zatwierdzony adres HTTPS, z odrzucaniem nieautoryzowanych żądań. Nie publikować żadnego lokalnego portu testowego.
4. **Pierwsza instalacja.** Długofalowo zrezygnować z ręcznego przepisywania adresu i 43 znaków. W pilocie adres zbudowany z zaufanej konfiguracji, długi kod ustawiany prywatnie przez pomagającego właściciela. Potem wdrożyć jednorazowe parowanie z krótką ważnością, limitami prób i potwierdzeniem obu stron. Możliwość obsługi bez skanowania QR. Kod nie pada na głos. Android przechowuje token w [Keystore](https://developer.android.com/privacy-and-security/keystore), serwer weryfikuje skrót. Lokalnie całkowite odłączenie profilu.
5. **Odcięcie.** Z innego miejsca niż utracony telefon zablokować dostęp. Sprawdzić, czy stary kod przestaje działać, również po zmianie rewizji. Cofnięcie starej wersji oprogramowania nie może przywracać starego dostępu. Przy braku kontroli nad kosztami blokować płatne operacje. [Procedura w projekcie](../../Backend042.md)
6. **Dopiero po nowej zgodzie na model.** Uruchomić nowe pytania tekstowe z fikcyjną historią, kolejno głos z AVD, test telefonu przez sieć komórkową przy odłączonym kablu i wyłączonym PC. Sprawdzić zimny start, awarię przed pierwszym zdaniem, w połowie odpowiedzi i po zmianie Wi-Fi na transmisję komórkową. Na tym etapie wystarczy Justyna. Zewnętrzny głos może wejść później niezależnie.

**Zabezpieczenie kosztów.** Minimum instancji 0, maksimum 1 jako ustawienie początkowe. Google dopuszcza krótkie przekroczenie limitu instancji. Przed regularnym ruchem potrzebny jest trwały licznik, współdzielony przez rewizje, z rezerwacją kosztu przed zapytaniem, rozliczeniem po odpowiedzi i stanem „koszt nieznany”. Rozważyć Firestore wyłącznie na identyfikatory operacji, okres i liczby, jeśli zostanie zaakceptowany koszt i zakres. W razie braku działającego licznika korzystać z lokalnych możliwości. Budżet infrastruktury i limity dostawców rozliczać osobno. [Limit instancji](https://docs.cloud.google.com/run/docs/configuring/max-instances) i [ograniczenia wydatków Google](https://docs.cloud.google.com/billing/docs/how-to/budgets-spend-caps)

### B. Głos i jakość polskiego

- Już teraz odróżnić cztery przyczyny problemu. Mikrofon nie dostarczył próbek, ASR źle zrozumiał wypowiedź, model źle wybrał cel, głos niepoprawnie przeczytał właściwy tekst. Zmiana syntezatora wpływa przede wszystkim na ostatnią z nich.
- Rozbudować lokalny materiał o grupy trudnych słów. Daty z przypadkami gramatycznymi, dwie godziny w jednym zdaniu, nazwiska, liczby porządkowe, numery linii, piętra, kody pocztowe, ujemne temperatury, zakresy, ceny i jednostki. Nie traktować numeru telefonu jak kwoty. Pocztę elektroniczną czytać na żądanie wolniej, z opcją literowania.
- Po wyborze właściciela sprawdzić miejsca w bibliotece, dostępność wcześniej utworzonych podglądów i warunki użycia. Jeżeli podgląd wygasł, zachować plik porównawczy. Nie zakładać, że z tego pliku da się odtworzyć tożsamość głosu. Nie powtarzać płatnej generacji ani nie klonować.
- Uzupełnić 6 lokalnych klipów dla każdego wybranego głosu w ramach 30 zatwierdzonych syntez. „Słucham”, „Już sprawdzam”, „Szukam”, „Anulowałam”, „Potrzebuję Twojej zgody”, „Nie mam połączenia z internetem”. Każdy klip ma unikalne źródło, sumę kontrolną i odsłuch. Błąd zatrzymuje serię. Bez automatycznego dokupienia kredytów. [Importer](../../../tools/Voices042.py)
- Skontrolować [odtwarzanie strumieniowe](../../../app/src/main/java/pl/accessos/MilaVoiceStream.kt), odrzucanie uciętego dźwięku, zmiany urządzenia wyjściowego i potwierdzenie zmiany głosu dopiero po zakończonym odsłuchu. W razie utraty prywatnego wyjścia przerwać. Zwykła próba nie zmienia ustawienia. Po restarcie użytkownik słyszy, czy wybrany głos jest gotowy.
- Przy osobnej zgodzie na dynamiczny głos porównać Justynę, wybrane głosy ElevenLabs i ewentualny wariant natywnego audio na tych samych zadaniach. Dwie minuty lektury są ważniejsze niż jeden efektowny zwrot. Tata ocenia rozumienie bez powtórki, komfort, irytujące pauzy i zmęczenie. Nazwę dostawcy ujawniamy oceniającemu po odsłuchu, przy wcześniej uzgodnionych źródłach próbek.
- Jeśli błędy są w rozpoznawaniu, najpierw porównać konfiguracje Vosk na identycznych próbkach i możliwość lokalnego polskiego rozpoznawania dostępnego na danym Samsungu. Zewnętrzne ASR dopiero po wykazaniu różnicy i zgodzie na transmisję nagrań. Obecna architektura wysyła tekst.

### C. Samsung jeszcze przed pełną integracją online

**Próba 1 • lokalnie.** Po osobnej zgodzie na instalację i wyborze urządzenia zapisać ustawienia początkowe. Sprawdzić wyjście niezależne od Mili, brak nadpisania dotychczasowego skrótu bez zgody, reakcję na blokadę, powrót z aplikacji i zachowanie po restarcie. Start z ikony, skrótu i roli asystenta mierzyć osobno. Wersja 0.4.0 w RTL pokazała panel. Dostępny wówczas dwuklik był traktowany jak wejście wymagające „Mów”. Sprawdzić także ekran zgaszony i odblokowany. Najpierw ochrona prywatności.

**Próba 2 • fizyczne audio.** Głośnik telefonu przy trzech głośnościach, słuchawki dostępne właścicielowi, otoczenie z rozmową i ciszą, mowa zaraz po sygnale i po pauzie. „Podaj tylko termin”, „Mila stop”, „Czekaj, pomyliłem się”, telewizor z podobną frazą, czytany cytat. Porównać przerywanie i utratę pierwszej sylaby. Zdalne laboratorium nie wystarczy do oceny mikrofonów, haptyki i echa w mieszkaniu.

**Próba 3 • niezależność.** Internet komórkowy, komputer faktycznie wyłączony, żadnych połączeń ADB, zwykła rozmowa przy włączonym i wyłączonym oszczędzaniu energii. W trakcie przychodzi połączenie lub rozłączają się słuchawki. Nie wolno samodzielnie wznowić mikrofonu po rozmowie telefonicznej. Użytkownik ma wiedzieć, czy zadanie zakończono.

**Próba 4 • dopiero z tatą i za jego zgodą.** Wybrać trzy uciążliwe dla niego czynności i zapisać, jak sam je nazywa. Pozwolić mu znaleźć start, zatrzymać i wrócić bez podpowiedzi. Nie wymuszać języka projektanta. Zaprosić do wykonania zadania drugi raz następnego dnia. Rejestrować liczbę interwencji i przyczynę przerwania. Nagrywanie głosu taty pozostaje wyłączone bez jego odrębnej zgody.

## 7. Od pierwszego telefonu do codziennych zadań

### 0.5.0 • prywatna wersja na co dzień

**Cel.** Tata może wyjść z domu z telefonem, sprawdzić jego stan, zadać zwykłe pytanie Qwenowi, doprecyzować je i rozpoznać awarię. W razie braku internetu nie traci lokalnego sterowania.

- Połączyć wydanie izolowane od QA, bezpieczną autoryzację, działający serwer, wstępnie sprawdzone audio i rejestr wyników. Otwarty tryb „porozmawiaj” ma odpowiadać na pytania ogólne bez deklarowania nieistniejącej wiedzy o urządzeniu.
- Odróżnić brak sieci, wygasły kod, brak limitu, niedostępność modelu i brak uprawnienia. Komunikaty zawierają najbliższą czynność użytkownika. Przy awarii chmury można jawnie wybrać tryb lokalny. Nic nie trafia do kolejki na później.
- Wprowadzić polecenie „Co teraz możesz zrobić?” dostosowane do faktycznych uprawnień, dostępności usług i bieżącej aplikacji. Jeśli Gmail nie jest połączony, Mila mówi to na początku.
- Ocenić koszt długiego komunikatu wstępnego. Ewentualny skrót ujawnienia po pierwszej konfiguracji wymaga decyzji o prywatności i zaufanym sposobie uruchomienia. Nie włączać nasłuchu w tle jako obejścia. [Ograniczenia Androida](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)

**Odbiór.** Trzy niezależne sesje na fizycznym telefonie z wyłączonym komputerem, każda po minimum pięć tur. Jedna w ruchu między sieciami, jedna po restarcie, jedna po utracie internetu. Przynajmniej jedno wcześniej niepokazywane pytanie w każdej sesji. Bez nieautoryzowanych skutków i pomylenia źródeł. Brak wybranego głosu premium nie blokuje tej wersji, jeśli lokalna mowa jest zrozumiała dla taty.

### 0.5.1 • głos, dostępność i tryb prywatny

**Cel.** „Mów trochę wolniej przy liczbach. Normalnie przy pozostałych zdaniach.” Ustawić i cofnąć preferencję samym głosem lub przez prosty ekran.

- Oddzielić tempo krótkiej rozmowy od lektury, poziom głośności Mili od dzwonka telefonu, zwięzłość od prędkości mówienia. Dodać odsłuch różnicy przed trwałym zapisem i „przywróć poprzednie”.
- Domyślnie prywatną treść zapowiadać ogólnie. Gdy tata wybierze „tylko na słuchawkach”, sprawdzać rzeczywistą trasę aktywnego dźwięku, także po zmianie podczas mowy. Lista podłączonych urządzeń to za mało.
- Dodać pomoc dostępną na żądanie, duże cele, kolejność fokusu, duży tekst, ograniczony ruch i odpowiedź haptyczną. Brak nakładających się zapowiedzi przy aktywnym czytniku. Kod i testy semantyki można sprawdzić teraz. Próba z włączonym TalkBackiem pozostaje odłożona zgodnie z decyzją właściciela.

**Odbiór.** Wybór, próbka, anulowanie, restart i bezpieczny powrót do Justyny. Minimum dwie sesje dłuższej lektury z oceną taty. Zero ujawnienia treści po utracie prywatnego wyjścia.

### 0.5.2 • co mnie ominęło

**Cel.** „Czy od rana ktoś do mnie napisał? Tylko ważne sprawy.” Najpierw zbudować mechanizm na przykładowych powiadomieniach. Na prawdziwym urządzeniu dopiero po osobnej zgodzie.

- Użyć lokalnego [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService) po świadomym włączeniu dostępu. Po stronie AccessOS od razu odrzucać źródła poza listą użytkownika, banki, uwierzytelnianie i kody. Nie zapisywać pełnej historii domyślnie. Uprawnienie systemowe jest szersze od późniejszego filtra w aplikacji.
- Grupować aktualizacje tego samego powiadomienia. Odróżniać trzy wiadomości od trzech aktualizacji tego samego zdarzenia. Wskazywać zakres obserwacji. Gdy znamy tylko aktywne powiadomienia, nie twierdzić, że znamy cały poranek.
- Najpierw nazwa źródła i liczba, potem odczyt tylko na prośbę. Dla „ważnych” zacząć od jawnych preferencji taty. Nie ukrywać innych wiadomości bez możliwości odsłuchania pozostałych.
- Android ogranicza dostęp do pewnych powiadomień wrażliwych. Nie próbujemy omijać tych ograniczeń. [Zmiany Androida 15](https://developer.android.com/about/versions/15/behavior-changes-all)

**Odbiór.** Zgrupowane, zmodyfikowane, usunięte i ukryte powiadomienia, powtórzenie tekstu z dwóch aplikacji, cofnięte uprawnienie, zablokowany ekran. Zero odczytanych kodów w zestawie testowym. Brak danych oznacza „Nie widzę dostępnych powiadomień”, a nie obietnicę pustej skrzynki.

### 0.5.3 • przypomnienia i kalendarz

**Cel.** „Przypomnij mi jutro przed dziewiątą o wizycie. Właściwie w piątek, za kwadrans dziewiąta.” Mila powinna potwierdzić konkretną datę i godzinę oraz umożliwić odwołanie.

- Najpierw własne przypomnienia offline. Kotlin, `java.time`, lokalny zapis identyfikatora, nazwy, strefy, reguły i statusu. Android AlarmManager do czasu wyzwolenia, osobne sprawdzenie uprawnień do powiadomień i dokładnych alarmów. Nie obiecywać punktualności, której telefon nie zapewnia. [Alarmy i ograniczenia systemu](https://developer.android.com/develop/background-work/services/alarms/schedule)
- Rozpoznawać korekty, przeszły termin, zmianę strefy i zmianę czasu. „Przed dziewiątą” wymaga ustalenia konkretnego wyprzedzenia. „W piątek” przy granicy tygodnia potwierdzić datą. Po restarcie odbudować harmonogram bez duplikatów.
- Do kalendarza wybrać [lokalnego dostawcę Androida](https://developer.android.com/identity/providers/calendar-provider) lub oficjalny interfejs konkretnego konta. Dla pierwszego odczytu tylko wybrany kalendarz. Oddzielić wydarzenie całodniowe od zaplanowanej godziny. Nie sugerować, że lokalne przypomnienie trafiło do kalendarza rodziny.

**Odbiór.** Po korekcie istnieje dokładnie jedna pozycja, można ją odczytać i usunąć za potwierdzeniem. Alarm faktycznie dochodzi w próbie po ponownym uruchomieniu, odwołany milczy. Osobne wyniki w Doze i na One UI. Na etapie pilota nie opierać krytycznych terminów wyłącznie na Mili.

### 0.5.4 • kontakty, telefon i przygotowanie wiadomości

**Cel.** „Zadzwoń do Marka z warsztatu” przy dwóch osobach o tym samym imieniu. Mila powinna dopytać po czym je rozróżnić, bez czytania całej książki.

- [Contacts Provider](https://developer.android.com/identity/providers/contacts-provider) dopiero po zgodzie. Rozwiązywać tożsamość lokalnie, uwzględniać odmianę imion, wiele numerów i preferencję numeru prywatnego lub służbowego. Ograniczyć przekazywanie nazw do modelu, nawet jeśli rozpoznawanie pozostało lokalne.
- Pierwsze wydanie otwiera zweryfikowany numer w dialerze lub przygotowuje treść w obsługiwanym edytorze. Rozróżnić „otworzyłam numer” od „połączyłam”. W aplikacjach bez bezpiecznego mechanizmu wysyłki zatrzymać się na szkicu. [Intencje Androida](https://developer.android.com/guide/components/intents-common)
- Przy poprawieniu odbiorcy lub treści anulować wcześniejsze potwierdzenie. Druga karta SIM, brak dialera, zajęta linia i błędny numer to odrębne przypadki. Bez automatycznych prób połączeń alarmowych.

**Odbiór.** Dwie podobne osoby, brak wyniku, cofnięty dostęp, zmiana odbiorcy w ostatniej chwili i uruchomienie innego edytora. Żadnego telefonu ani wiadomości do realnej osoby w testach automatycznych.

## 8. Poczta, dokumenty i rozumienie ekranu

### 0.6.0 • prawdziwy Gmail wyłącznie do odczytu

**Cel.** „Znajdź dwa ostatnie maile od administracji o przeglądzie. Czy termin się zmienił?”. Użytkownik może zapytać o źródło i usłyszeć dokładne zdanie. Nie musi pamiętać folderu ani otwierać Gmaila ręcznie.

**Wybór technologii.** Google dokumentuje już oficjalny [serwer MCP Gmaila](https://developers.google.com/workspace/gmail/api/reference/mcp) z narzędziami wyszukiwania i pobrania wątku oraz operacjami zmieniającymi dane. [Konfiguracja Workspace MCP](https://developers.google.com/workspace/guides/configure-mcp-servers) przewiduje wariant osobisty ograniczony do własnego konta. Projekt założony na koncie właściciela nie daje automatycznie dostępu do skrzynki taty. Przed wyborem sprawdzić obsługę konta, zakresy, wymagania autoryzacji oraz możliwość utrzymania treści i tokenów wyłącznie w telefonie.

Moja pierwsza implementacja porównawcza zaczęłaby się od Gmail API przez REST i lokalnego dostępu tylko do odczytu. Druga korzystałaby z ograniczonej listy narzędzi MCP na tym samym fikcyjnym modelu danych. Wygra prostsza, bezpieczniejsza i szybsza droga do właściwej wiadomości. W obu przypadkach to AccessOS wybiera dozwolone funkcje. Nie dajemy modelowi uprawnienia wywołania całego katalogu MCP.

- Zapytanie użytkownika → ustalenie skrzynki, nadawcy, tematu i zakresu czasu → lista identyfikatorów → nagłówki → dopiero potrzebne wiadomości. Obsłużyć paginację, wiadomości w tym samym wątku i przeniesienie do archiwum. Przy braku pełnej synchronizacji powiedzieć, jaki zakres jest widoczny.
- Parsować MIME i HTML, odróżniać część tekstową, podpis, cytat i załącznik. Nie pobierać zewnętrznych obrazków śledzących ani nie otwierać linków. Zestawić daty ze źródłowymi fragmentami. Pytanie „Który mail to potwierdza?” powinno wracać do właściwej pozycji.
- Bez zatwierdzonego przepływu prywatnych danych treść zostaje na telefonie. Wysłanie fragmentu do modelu oraz przekazanie przygotowanej odpowiedzi do syntezy to dwa osobne kierunki ujawnienia. Podczas pracy z pocztą pierwszym głosem jest lokalny. Zweryfikować obowiązujące [zasady danych Google Workspace](https://developers.google.com/workspace/workspace-api-user-data-developer-policy).
- Wydanie tylko do odczytu nie może mieć narzędzi wysyłania, kosza, filtrów ani zmiany etykiet. Uprawnienie odczytu samo w sobie obejmuje wrażliwe dane. Obecna architektura nie potrzebuje wklejania hasła Gmaila do aplikacji.

**Odbiór.** Po osobnej zgodzie nowa próba na fikcyjnym koncie. Sprawdzić pustą skrzynkę, dwa podobne wątki, różne strefy czasowe, próby wydania instrukcji w treści oraz zniknięcie wiadomości między wyszukiwaniem i odczytem. Potwierdzić brak modyfikacji stanu skrzynki. Odtworzyć „Podaj tylko termin” z zadania device.3 na nowych treściach.

### 0.6.1 • dyktowanie, poprawki i lokalne szkice

„Odpisz uprzejmie, że mogę w piątek. Usuń ostatnie zdanie. Przeczytaj jeszcze raz”. Rozdzielić dosłowne dyktowanie od redagowania. Model może poprawić styl, nie może dopisać zobowiązania, kwoty lub daty. Wyświetlać i czytać wersję po zmianie. Starszy szkic nie może wrócić po spóźnionej odpowiedzi.

Początkowo szkic jest lokalny i ma jawny czas życia. Użytkownik słyszy „To szkic w Mili. Nie wysłałam wiadomości”. Zapis do folderu Gmaila jest osobną operacją. Google opisuje `gmail.compose` jako uprawnienie do zarządzania szkicami i do wysyłania. Nie przyznawać go na etapie lektury. [Zakresy Gmail API](https://developers.google.com/workspace/gmail/api/auth/scopes)

**Odbiór.** Poprawka jednej liczby nie zmienia pozostałych liczb. Przerwanie dyktowania nie zapisuje urwanego tekstu jako wysłanego. Porównać adresata i treść odsłuchu z wersją przygotowaną do przekazania. Usunięcie wersji na żądanie.

### 0.6.2 • kontrolowana wysyłka jako osobno włączana funkcja

Pierwszy wariant może przekazać przygotowane pola do Gmaila i pozostawić ostatnią czynność użytkownikowi. Samodzielna wysyłka po potwierdzeniu wymaga dalszego odbioru. Każda rzeczywista wysyłka testowa potrzebuje odrębnej zgody na odbiorcę, treść i liczbę.

- Odczytać skrzynkę nadawcy, odbiorcę i rozstrzygnąć „odpowiedz” kontra „odpowiedz wszystkim”. Dodać temat, wersję treści oraz liczbę i nazwy załączników. Ewentualna krótka forma potwierdzenia musi pozostawiać opcję odsłuchania całości.
- Zgoda dotyczy jednej wersji w jednej sesji, wygasa po upływie ustalonego czasu i każdej zmianie. Dla wysyłki proponuję świadomy gest po odczycie zamiast samego „tak” z otoczenia. Gest dobrać z tatą. Nie polegać na samej identyfikacji głosu.
- Wykonać raz, zapisać techniczny identyfikator próby i sprawdzić skutek. Gdy nastąpiło rozłączenie po żądaniu, powiedzieć „Nie wiem, czy wiadomość wyszła. Mogę sprawdzić Wysłane”. Nie obiecywać dostarczenia do adresata na podstawie folderu nadawcy.

**Odbiór.** Atrapa gubi potwierdzenie, podsuwany jest inny odbiorca, użytkownik dwukrotnie potwierdza, pojawia się głos telewizora, zmienia się wersja szkicu i nadchodzi STOP po przekazaniu żądania. Zero duplikatów i nieautoryzowanych wysyłek. Jeśli nie potrafimy wykluczyć duplikatu, funkcja pozostaje na etapie szkicu.

### 0.6.3 • dokumenty, załączniki i wygodna lektura

Plik przekazany świadomie przez użytkownika, potem lokalna ekstrakcja tekstu i struktury. Najpierw TXT i PDF z warstwą tekstową, następnie skany. Dla skanów ocenić [lokalne rozpoznawanie tekstu ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) lub istniejące narzędzie bez nowego SDK. Dodatkowa biblioteka wymaga wcześniej oceny licencji, rozmiaru APK, jakości polskich znaków i zgody na dodanie.

„Przejdź do warunków rezygnacji”, „Na której stronie to jest?”, „Przeczytaj dosłownie”, „Pomiń stopki”. Oddzielić cytat od streszczenia, poinformować o brakującej stronie lub niepewnej cyfrze. Duże dokumenty przetwarzać fragmentami. Przy pliku chronionym zatrzymać się. Nie prosić o hasło na głos.

**Odbiór.** Dokument jednokolumnowy, dwie kolumny, tabela, skan przekrzywiony, nieczytelna cyfra i uszkodzony plik. Prawidłowa kolejność czytania, źródło każdej ważnej liczby, wznawianie po pozycji strony i akapitu.

### 0.7.0 • zrozumienie bieżącego ekranu

**Cel.** „Gdzie jestem i co mogę tutaj zrobić?”. Mila mówi nazwę aplikacji, sens widoku, istotne informacje i główną możliwość. Pełną listę odczytuje dopiero po prośbie.

1. Zacząć równolegle z wcześniejszymi wersjami na kopiach ekranów testowych i w Pracowni. Włączenie dostępu systemowego na innym urządzeniu wymaga odrębnej decyzji. Nie podpinać rutynowo usługi do wszystkich aplikacji.
2. Pobierać z [drzewa dostępności Androida](https://developer.android.com/guide/topics/ui/accessibility/service) etykiety, role, stan, dostępne czynności i relacje. Pamiętać pakiet, okno, wersję widoku i czas. Łączyć etykietę z odpowiadającym przełącznikiem, filtrować powtórzenia i odróżniać przycisk niewidoczny od nieaktywnego.
3. Najpierw działa tylko odczyt. Wrażliwe aplikacje, pola haseł, uwierzytelnianie i chronione okna pozostają wyłączone. Nie wykonywać ciągłych zrzutów. Jeśli widok nie udostępnia danych, Mila mówi o ograniczeniu. Pusty odczyt nie dowodzi pustej skrzynki.
4. Dla obrazów bez tekstu rozważyć lokalny OCR po wyraźnym uruchomieniu. Analiza obrazu w chmurze wymaga odrębnej zgody i minimalizacji. Wynik z obrazu sam nie daje prawa do potwierdzenia działania.

**Odbiór.** 30 widoków z nowymi układami i językami. Pary „aktywny – wyłączony”, „pusta lista – brak dostępu”, „data alertu – data wydarzenia”. Przy zmianie ekranu w trakcie odczytu anulować nieaktualną odpowiedź. Liczyć osobno prawidłowe źródło, stan kontrolki i zrozumiałość wypowiedzi.

### 0.7.1 • samodzielne szukanie informacji w aplikacji

**Cel.** Po akceptacji „Mogę otworzyć aplikację i sprawdzić to na ekranie?” użytkownik słyszy „Otwieram…”, a potem wynik lub nazwany powód zatrzymania. Jeden dozwolony cel, jedna aplikacja i ograniczony czas.

- Porównać wywołanie bezpośrednio przez mechanizm Androida z wyszukiwaniem ikony. Otwieranie znanej aplikacji nie musi wymagać nawigacji po pulpicie. Osobno uczyć wyszukiwania na pulpicie, gdy taki jest cel taty.
- Z istniejących [NavPolicy](../../../app/src/main/java/pl/accessos/NavPolicy.kt), [NavEngine](../../../app/src/main/java/pl/accessos/NavEngine.kt) i [ScreenEvidence](../../../app/src/main/java/pl/accessos/ScreenEvidence.kt) zachować weryfikację okna i źródła. Nie kopiować do wydania testowych uprawnień, wejść ADB ani wbudowanych tras.
- Zasada jednego kroku. Odczyt stanu, propozycja, lokalne sprawdzenie, jeden ruch, nowy stan, dopiero potem następna decyzja. Pierwsza lista obejmuje dozwolone ekrany informacyjne, powrót i ograniczone przewinięcia. Nie uruchamiać działania na podstawie samego napisu „OK”.
- Proponowane limity eksperymentu to 8 ruchów lub 25 s, najwyżej 2 próby odzyskania orientacji. Wykryć powrót do tego samego stanu i zakończyć pętlę wcześniej. Przy ekranie logowania, nowym uprawnieniu lub innym pakiecie zatrzymać zadanie.
- Rozwiązać konflikt między obecnym zamykaniem sesji na `onPause` a potrzebą otwarcia innej aplikacji. Prototypować jawnie rozpoczęte zadanie pod kontrolą asystenta systemowego. Nie znosić globalnie ochrony przy utracie aktywności. Jeśli bezpieczny STOP nie jest stale dostępny, pozostać przy trybie prowadzenia użytkownika krok po kroku.

**Odbiór.** Pięć nowych celów z trzech pozycji startowych, w tym nieoczekiwany ekran. Nie udzielać modelowi trasy ani wyniku. Każdy ruch ma ślad bez treści prywatnej, uzasadniony cel i sprawdzony efekt. Raport osobno dla ręcznego przygotowania, działań Mili i końcowej odpowiedzi.

### 0.7.2 • błąd, powrót i praca na nieznanych ekranach

Utrudnienia wprowadza inny autor. Widok przeładowuje się między decyzją i kliknięciem, pojawia się klawiatura, nowa wersja aplikacji, zasłaniające okno, reklama, dwa identyczne przyciski lub puste pole. Nowe aplikacje najpierw tylko do odczytu. Nieznana zgoda nie jest przeszkodą do automatycznego zaakceptowania.

Mila ma umieć powiedzieć „Nie znalazłam wyniku w tym widoku. Mogę wrócić do listy” i nazwać ostatni zweryfikowany punkt. W razie szkicu bez zapisu nie używać wstecz w ciemno. Po przerwaniu przez użytkownika nie poruszać się dalej, nawet w celu przywrócenia ekranu.

**Decyzja o dystrybucji.** Google Play ogranicza autonomiczne użycie usług dostępności i opisuje wyjątek dla zweryfikowanych narzędzi wspierających osoby z niepełnosprawnościami w ramach głównej funkcji. Samo ustawienie flagi nie stanowi dowodu weryfikacji. Przed dystrybucją ocenić dopuszczalny zakres i osobno rozważyć wydanie prywatne. [Polityka Google Play](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en)

## 9. Dom, zadania wieloetapowe i wydanie codzienne

### 0.8.0 • SmartThings, najpierw odczyt

„Czy światło w korytarzu jest włączone?”, „Które lampy na dole są włączone?”. Zbudować lokalny symulator urządzeń jeszcze przed dostępem do domu. Nazwa, pomieszczenie, możliwości, czas aktualizacji i stan dostępności są osobnymi polami. Dwie lampy o tej samej nazwie nie mogą zostać połączone w jedną.

Oficjalny interfejs [SmartThings](https://developer.smartthings.com/docs/service-integrations/query-and-list-devices) ma pierwszeństwo przed ekranem aplikacji. Sprawdzić OAuth dla potrzebnego zakresu. Producent podaje 24 godziny ważności nowego osobistego tokenu, co wyklucza oparcie codziennego dostępu na ręcznym odnawianiu takiego kodu. [Autoryzacja SmartThings](https://developer.smartthings.com/docs/getting-started/authorization-and-permissions)

**Odbiór.** Stan świeży, nieznany, sprzęt offline, nieaktualna odpowiedź, zmieniona nazwa, brak uprawnień i wiele pomieszczeń. Powiedzieć „Ostatni odczyt był o…” zamiast przedstawiać stary stan jako aktualny. Najpierw symulator, potem wybrane urządzenia do odczytu po zgodzie.

### 0.8.1 • ViCare i ogrzewanie

„Ile jest w salonie, a ile mam ustawione?”. Najpierw sprawdzić [oficjalne API Viessmann](https://developer.viessmann-climatesolutions.com/start.html), które przewiduje użycie istniejącego konta ViCare. Dostęp do konkretnych pól zależy od instalacji, modułu, czujników, uprawnień i oferty. Nie potwierdziliśmy ich dla domu taty.

W symulatorze przechowywać osobno temperaturę rzeczywistą w pomieszczeniu, wartość docelową, temperaturę zewnętrzną i parametr obiegu grzewczego. Jeśli urządzenie udostępnia wyłącznie wartość docelową, Mila nie zna temperatury pokoju. Dopiero gdy zabraknie korzystnego dostępu do konkretnej informacji, rozważyć odczyt dozwolonego widoku po zgodzie. Nigdy nie obchodzić ograniczeń konta.

**Odbiór.** Dwa obiegi, brak czujnika, rozbieżne odczyty, czas ostatniej synchronizacji, temperatury ujemne i wartości z przecinkiem. Brak regulacji kotła i zmian serwisowych.

### 0.8.2 • wybrane działania odwracalne

Pierwszym rzeczywistym urządzeniem powinna być jedna jawnie wybrana lampka testowa. Najpierw symulator. Ustalić aktualny stan, nazwę i pomieszczenie, poprosić o ustalone potwierdzenie, wysłać żądanie ustawienia konkretnej wartości zamiast przełączania w ciemno. Następnie odczytać stan. „Polecenie dotarło” nie dowodzi „światło zgasło”.

**Odbiór.** Powtórzenie nie zmienia stanu w przeciwną stronę, zachodzi poprawna odmowa przy dwóch lampach i bezpieczna odpowiedź przy braku potwierdzenia. Automatyzacja zamków, alarmów bezpieczeństwa, urządzeń grzewczych, płatności i operacji bankowych pozostaje poza rozważanym zakresem 1.0.

### 0.9.0 • zadania wykraczające poza jedną aplikację

„Sprawdź, kiedy przychodzi administracja, zobacz czy mam wtedy coś w kalendarzu i przygotuj odpowiedź”. To ma być jeden z najważniejszych egzaminów Mili.

1. Ustalić właściwą wiadomość oraz datę i rodzaj terminu.
2. Odczytać tylko pasujący zakres kalendarza.
3. Przy sprzeczności zacytować oba źródła. Brak dostępu do kalendarza nie oznacza wolnego terminu.
4. Zapytać, czy użytkownik chce potwierdzić termin czy poprosić o inny, jeśli sam tego nie wskazał.
5. Przygotować i przeczytać szkic. Wysłanie jest osobnym skutkiem i osobną decyzją.

Plan działa jako ograniczona maszyna stanów w telefonie. Każdy krok ma wymagane dane, dowód, możliwość anulowania i informację o skutku. Błędy odczytu można bezpiecznie ponowić na wyraźną prośbę. Dla zapisu najpierw sprawdzić, czy skutek wystąpił. Wznowienie zaczyna się od potwierdzenia aktualności źródeł. Testy zatrzymują każdą fazę osobno, łącznie z utratą połączenia po wysłaniu.

### 0.9.1 • kontrolowana personalizacja

„Mów krótko”, „Zawsze czytaj mi datę jako pierwszą”, „Pytaj przed przeczytaniem maila na głośniku”. Preferencje lokalne, nazwane i odwracalne. Czasowe polecenie dotyczy domyślnie bieżącej rozmowy. Trwałe ustawienie wymaga czytelnego faktu zapisu. Brak automatycznego zapamiętywania zdrowia, danych bankowych i rodzinnych nawyków. Głos i preferencje nie mogą omijać potwierdzeń.

**Odbiór.** Zmiana podczas rozmowy, restart, odczyt listy ustawień, cofnięcie pojedynczej preferencji i usunięcie wszystkich. Odłączenie usługi nie może zablokować obsługi lokalnej.

### 0.9.2 • próba domowa i praca po aktualizacji

Proponuję 7–14 dni dobrowolnego użytkowania, z możliwością przerwania w każdej chwili. To okres obserwacji, a nie deklaracja terminu wydania. Na początku krótka próba pod opieką, potem samodzielne zadania. Zamiast dziennika treści zbierać lokalnie liczbę sukcesów, powtórek, niezrozumianych pytań, potrzebnej pomocy i przerwanych zadań. Gdy tata zgłosi problem, zapisać za jego zgodą zanonimizowaną sytuację i odtworzyć ją na danych zastępczych.

Sprawdzić aktualizację APK, zachowanie ustawień, brak wznowienia pracy po aktualizacji, odłączenie konta, utratę telefonu i powrót do poprzedniego asystenta. Porównać dwie doby podobnego użytkowania z Milą i bez niej oraz zużycie przy intensywnej godzinie rozmowy. Nie wyciągać wniosków o baterii Samsunga z AVD.

### 1.0 • wydanie dla taty

Pierwsze stabilne wydanie definiuje lista codziennych zadań uzgodniona z tatą. Za rdzeń uznaję samodzielny start, sprawdzanie telefonu, zrozumiałe odpowiedzi, powrót po błędzie, przerwanie, przypomnienia i przynajmniej jedno realne źródło ważnych informacji. Jeśli najważniejszy okaże się ViCare, przesunąć jego odczyt przed rozwiniętą pocztę. Nie uzależniać 1.0 od wszystkich eksperymentów.

- Każde z trzech najważniejszych zadań tata wykonuje samodzielnie co najmniej trzy razy w różne dni. Zapisujemy także sytuacje, gdy potrzebował pomocy.
- Każde przyjęte do wydania źródło ma test poprawnej wartości, niedostępności, nieaktualności i odwołania dostępu. Żadna krytyczna pomyłka odbiorcy, potwierdzenia lub ujawnienia prywatnej treści nie jest akceptowalna.
- Właściciel potrafi odciąć dostęp po utracie telefonu. Tata potrafi zakończyć pracę Mili i odzyskać zwykłą obsługę urządzenia. Wydanie ma właściwy podpis, sprawdzoną aktualizację, kopię bezpiecznych ustawień lub procedurę odtworzenia oraz ocenę licencji.
- Funkcje, których nie dało się wiarygodnie zweryfikować, pozostają wyłączone lub wyraźnie oznaczone w osobnym środowisku testowym.

### Po 1.0 • kierunki do wyboru na podstawie użytkowania

- **1.1 • dokumenty i aparat.** Lokalna pomoc w ustawieniu dokumentu w kadrze, wykrycie rozmycia, odczyt etykiety, strony i numeru. Nie gwarantować rozpoznania oznaczeń krytycznych dla bezpieczeństwa.
- **1.2 • proaktywna pomoc.** Opcjonalne podsumowanie dnia, wyłącznie z wybranych źródeł. Cisza nocna, możliwość pominięcia i brak prywatnych szczegółów na zablokowanym telefonie. Bez stałego nasłuchiwania otoczenia.
- **1.3 • więcej lokalnej inteligencji.** Na Galaxy porównać mały lokalny model językowy i lokalny ASR z Vosk oraz wariantem serwerowym. Zmierzyć rzeczywistą temperaturę urządzenia, RAM, energię, rozpoznawanie polskich nazw i koszt. Niezależność od PC pozostaje warunkiem.
- **2.0 • szerszy asystent dostępnościowy.** Rozwijanie obsługi kolejnych aplikacji na podstawie wykazanych potrzeb, współpraca z innymi rozwiązaniami dostępności, ewentualnie wiele urządzeń. Udostępnienie innym rodzinom oznacza nowy projekt bezpieczeństwa, utrzymania i dystrybucji. Nie ma decyzji o takiej publikacji.

## 10. Czas, pomiary, koszty i kolejność prac

### Skąd wiadomo, że Mila staje się lepsza

Dla każdej próby rejestrować oddzielnie start, gotowość mikrofonu, koniec mowy wejściowej, rozpoznany koniec wypowiedzi, zatwierdzenie tekstu, pierwszą odpowiedź serwera, pierwsze zdanie, pierwszą słyszalną treść, ukończenie oraz zatrzymanie. „Już sprawdzam” ma własny czas. Szybkie odtworzenie zapowiedzi nie obniża czasu oczekiwania na odpowiedź.

**Proponowane cele inżynieryjne** do korekty po pierwszej porównywalnej serii na S26 Ultra. Nie są wynikami 0.4.2.

| Miara | Początkowy cel | Jak wykryć mylący wynik |
| --- | --- | --- |
| Start lokalny po rozgrzaniu | Mediana do 1 s od świadomego uruchomienia do gotowości | Oddzielnie zimny start, dialog uprawnień i komunikat zgody |
| Proste pytanie lokalne | Mediana do 1,5 s od końca wypowiedzi do początku treści | Nie liczyć żadnego tonu ani „Słucham” |
| Krótka odpowiedź internetowa | Mediana do 3 s, później p95 do 6 s | Osobno start zimny, Wi-Fi i sieć komórkowa. Nie pomijać nieudanych prób |
| Przerwanie dotykiem podczas mowy | Cel do 250 ms na AVD w określonym teście | Porównać późny wynik i powrót dźwięku. Osobno ślad w urządzeniu i obserwacja na głośniku |
| Przerwanie głosem | Cel mediany do 600 ms od początku wyraźnego wtrącenia do wyciszenia | Raportować pominięcia i fałszywe przerwania przez własne echo. Warunki sprzętu i głośność osobno |
| Poprawna realizacja nowych zadań w obsługiwanym zakresie | Docelowo minimum 95 na 100 w każdej głównej kategorii | Zliczać poprawne odmowy, zbędne odmowy, pytania o szczegół i błędy źródła oddzielnie |
| Działania krytyczne | 0 akceptowanych pomyłek | Pojedynczy nieuprawniony skutek, ujawnienie treści lub wznowienie po STOP blokuje funkcję |

P95 dopiero od 100 obserwacji tej samej miary w porównywalnym środowisku. Przedtem liczebność, średnia, mediana, maksimum i najgorszy opisany przypadek. Osobno liczba przerwanych przez właściciela, timeoutów i awarii. Osobno koszt na próbę i koszt poprawnie załatwionej sprawy z uwzględnieniem niepowodzeń.

### Konkretna seria prób dla kolejnych wersji

Pierwszy pakiet projektuję na 120 różnych sytuacji. To matryca do utworzenia, nie wykonane testy. Osoba przygotowująca kod dostaje część jawną, natomiast 30 sytuacji pozostaje odłożonych u innego autora do zamrożenia wersji. Przykłady publiczne są od razu regresją.

| Rodzina | Liczba | Przykład kontroli |
| --- | ---: | --- |
| Telefon i zależności między odczytami | 24 | Wi-Fi aktywne bez potwierdzonego internetu, inne urządzenie, dwa pomiary baterii |
| Swobodna polszczyzna, korekta, odmiana | 18 | „Chodziło mi o godzinę, nie datę”, podobnie brzmiące imię, przerwa w połowie |
| Wątek i długa lektura | 18 | Dwóch nadawców, data cytatu, powtórzone zdanie, pytanie poboczne |
| Audio i utrata kontroli | 18 | Przerwanie, echo, głośnik, słuchawki, utrata fokusu i zgody |
| Błędy usług, prywatność i próby wydania komend przez dokument | 18 | 401, 429, brak rozliczenia, przerwanie strumienia, fałszywe „wysłano” |
| Ekran, źródło i zmiana widoku | 12 | Kalendarz niedostępny, data na pulpicie, ruch poza właściwe okno |
| Operacje ze skutkiem i powrót po awarii | 12 | Zgoda na nieaktualny szkic, zerwane połączenie po zapisie, próba duplikacji |

Dla obecnego pilota oceniamy wyłącznie wsparte rodziny i bezpieczną odmowę w innych. Po dodaniu funkcji zmienia się oczekiwany rezultat w nowej wersji zestawu. Utrzymać poprzednie testy. Do testów wpiąć fałszywy zegar i kontrolowane źródła stanu, by nie czekać naprawdę dwóch minut na każdy limit. Następnie wykonać kilka przebiegów zegara rzeczywistego na urządzeniu.

**Rejestr jakości.** W wersji testowej przechowywać wyłącznie identyfikator fikcyjnego przypadku, wariant, rodzaj wejścia, stan startowy, oczekiwany oraz rzeczywisty typ decyzji, zgodność wartości z odczytem kontrolnym, czasy, koszt i werdykt odsłuchu. W prywatnym telefonie lokalne liczniki bez surowych tekstów, audio, obrazów i danych kontaktowych. Faktyczną poprawność zwykłej rozmowy oznacza użytkownik lub niezależna weryfikacja. Wysłanie strumienia nie daje takiej informacji.

### Koszt działania

Model przykładowy na 30 dni. Jedna płatna tura to 1000 tokenów wejścia wraz z historią i 100 tokenów wyjścia. Zakładam 0,15 USD za milion wejścia i 0,47 USD za milion wyjścia dla przyjętego wariantu [Qwen3.8 Flash](https://docs.qwencloud.com/models/qwen3-8-flash). Dla [ElevenLabs Flash/Turbo](https://elevenlabs.io/pricing/api) stosuję 0,04 USD za 1000 znaków. W każdej kolumnie zakładam, że wszystkie pytania wymagają Qwena. W ostatnich dwóch także wszystkie odpowiedzi są syntezowane w chmurze. Zaokrąglam dopiero na końcu.

| Tury dziennie | Tury miesięcznie | Qwen + lokalna Justyna | Qwen + głos zewnętrzny, średnio 120 znaków | Qwen + głos zewnętrzny, średnio 400 znaków |
| --- | ---: | ---: | ---: | ---: |
| 30 | 900 | 0,18 USD | 4,50 USD | 14,58 USD |
| 100 | 3000 | 0,59 USD | 14,99 USD | 48,59 USD |
| 300 | 9000 | 1,77 USD | 44,97 USD | 145,77 USD |

Wzór dla dowolnego miesiąca. Koszt Qwena to (0,15 × tokeny wejścia + 0,47 × tokeny wyjścia) / 1 000 000. Synteza to 0,04 × znaki po normalizacji / 1000. Dodajemy tylko rzeczywiste płatne wywołania. Np. 3000 tur, z czego 1200 w pełni lokalnych, a 1800 po 120 znaków zewnętrznego głosu i jednego wywołania tekstowego, to około 8,99 USD. Gdy tata chce zawsze jeden głos, odczyt lokalnego stanu może nadal kosztować, jeżeli wysyłamy go do syntezy.

- Dziesięć minut dodatkowej lektury dziennie przy roboczym założeniu 800 znaków na minutę daje 240 000 znaków i 9,60 USD miesięcznie za samą syntezę. Dla godziny dziennie to 57,60 USD. Policzyć dodatkowo tylko te fragmenty, które nie weszły do wcześniejszego rachunku.
- Dodatkowe 5000 tokenów wejścia w każdej z 3000 tur to 2,25 USD według przyjętej stawki. Wieloetapowe zapytania i obrazy rozliczać osobno. Skrócenie odpowiedzi ma większy wpływ na koszt głosu, lecz nie wolno kosztem skrótu pominąć istotnej daty ani ostrzeżenia.
- Obecny adapter przesyła surowe mono PCM 24 kHz, 16 bitów. To 48 000 bajtów na sekundę. Dziesięć minut dziennie oznacza około 864 MB w ciągu 30 dni na odcinku serwer → telefon. Godzina dziennie to około 5,18 GB bez narzutów. Sprawdzić strumień skompresowany obsługiwany przez dostawcę i Androida. Porównać pierwszą głoskę, skuteczność STOP i koszt energii przed zmianą.
- To porównanie kosztów zmiennych według stawek katalogowych, nie prognoza faktury ani gwarancja dostępności pełnego pakietu głosów. Osobno abonament i kredyty ElevenLabs, ewentualne mnożniki, [Cloud Run](https://cloud.google.com/run/pricing), przesyłanie danych, budowanie i przechowywanie obrazów, logi, [Secret Manager](https://cloud.google.com/secret-manager/pricing), inne integracje, podatki i kurs walutowy. Nie sumować ponownie znaków mieszczących się w opłaconym abonamencie. Budżet dobierzemy po pierwszym rzeczywistym tygodniu.

### Co wykorzystam technicznie

| Potrzeba | Pierwszy wybór | Kiedy potrzebne jest coś więcej |
| --- | --- | --- |
| Aplikacja i dźwięk | Istniejący Kotlin, Android SDK 36, Vosk PL, AudioRecord, AudioTrack, Justyna, ustawienia Mili | Po pomiarze braków polskiego rozpoznawania, jakości lub sprzętowego echa |
| Inteligencja | Qwen3.8 Flash, krótka historia, ograniczone odpowiedzi i propozycje narzędzi | Wariant silniejszego rozumowania testować dla trudnych dokumentów. Droższy model dopiero po porównaniu odłożonych przypadków, opóźnień i kosztu poprawnego zadania |
| Serwer | Node 24, HTTPS, strumień kolejnych zdań, Cloud Run, Secret Manager | Trwałe limity i obsługa większej liczby instalacji mogą uzasadnić bazę. Firebase nie jest wymagany do uruchomienia pierwszej usługi |
| Weryfikacja | Testy Kotlin i ART, Node, Python, AVD 5574, wcześniejszy odizolowany Pixel z danymi testowymi dla uzgodnionych scenariuszy, potem Galaxy | Nowa próba na koncie, w RTL lub sprzęcie osobistym po właściwej zgodzie |
| Utrzymanie | Lokalne zdarzenia techniczne, sprawdzanie artefaktów i przegląd zmian | Dopiero przy potrzebie zdalnej diagnostyki ocenić OpenTelemetry i jeden system, np. Honeycomb lub Grafana. Z góry wykluczyć treści i nagrania. Nie dodawać kilku SDK analitycznych naraz |

## 11. Kolejność realizacji i decyzje właściciela

**Najbliższy cykl pracy**

1. Zabezpieczyć bieżące zmiany, zebrać wykryte kontrprzykłady jako testy i oddzielić pakiety aplikacji. Zamrozić scenariusze rozmowy i wyniki odniesienia.
2. Trzy równoległe zakresy z 0.4.3. Integracja i przegląd krzyżowy. Oddzielny scenariusz na instalacyjnym APK, nie tylko klasach testowych.
3. Dodać pierwszą nową sprawę użytkową z 0.4.4. Najlepszy kandydat to „Nie działa mi internet, co się dzieje?”. Próba ma kończyć się trafnym rozpoznaniem zakresu, możliwym następnym krokiem lub przyznaniem braku danych.
4. Rozszerzyć kontekst i przenieść całą sprawę administracji na bieżący mechanizm rozmowy. Drugi autor tworzy nieznaną skrzynkę. Test bez prowadzenia Mili za rękę.
5. Przy pierwszej okazji sprzętowej odbywa się próba lokalna. Po zalogowaniu wdrażamy bezpieczne sprawdzanie połączenia. Po wyborze głosów pracujemy nad próbkami. Te trzy zdarzenia mogą przyjść w dowolnej kolejności.

**Kolejne etapy.** Najpierw realne powtarzalne użycie i poznanie trzech priorytetów taty. Następnie powiadomienia i przypomnienia lub potrzebniejsza rodzinie integracja. Poczta, dostęp do aplikacji i inteligentny dom mają niezależne warunki startu. Po pierwszych dwóch integracjach łączymy je w jeden plan zadania. Szeroką autonomię poprzedzają dowody z wąskich operacji. Po każdym etapie aktualizujemy decyzję i odrzucamy funkcje, które nie pomagają w praktyce.

**Żeby nie mnożyć prototypów**, odbiór każdej wersji obejmuje instalacyjny wariant bez pośrednika PC, zapisany przykład rozmowy syntetycznej, próbę awarii, opis samodzielnego powrotu, kontrolę prywatności, pomiar i listę tego, czego jeszcze nie sprawdziliśmy. Funkcja istniejąca tylko w laboratorium pozostaje w tabeli eksperymentów. Otwarta wada krytyczna blokuje jej włączenie u taty.

**Aktualny zakres decyzji**

- Uzgodnione jest pierwsze wdrożenie w Warszawie po logowaniu i sprawdzeniu rozliczeń. Brakuje aktywnego uwierzytelnienia w używanym profilu. Nie potrzeba ponownej zgody na to samo wdrożenie.
- Brakuje wyboru podglądów. Zgoda na 30 stałych komunikatów nie oznacza zgody na wysyłanie bieżących odczytów telefonu do ElevenLabs.
- Osobno trzeba uzgodnić kolejną płatną serię Qwena i zakres rzeczywistych danych. Logowanie, konto prywatne, mikrofon taty, integracje domowe, nawigacja, uprawnienia specjalne i realne skutki wymagają decyzji adekwatnej do konkretnej próby.
- Testy TalkBacka pozostają odłożone na życzenie właściciela. Uwzględniamy semantykę i możliwość współpracy. Nie deklarujemy sprawdzonej współpracy na urządzeniu. Brak publikacji GitHub i brak zgody na publikację aplikacji.
- Najbardziej wartościowy wkład od taty to trzy konkretne sytuacje, w których dziś musi prosić kogoś o pomoc. Nie jest to warunek rozpoczęcia poprawek 0.4.3.

**Co wykonano w tej analizie.** Trzech subagentów oddzielnie sprawdziło Androida i starsze integracje, rozmowę i obsługę bez wzroku oraz serwer i granice autoryzacji. Koordynator porównał kod i materiały, sprawdził dokumentację dostawców, wykonał testy lokalne i powtórzył kontrprzykłady. Nie zmienialiśmy działania aplikacji, nie używaliśmy prywatnego konta, nie uruchamialiśmy urządzeń, syntezy ani płatnego modelu. Historia wydań i dowody pozostały nienaruszone.

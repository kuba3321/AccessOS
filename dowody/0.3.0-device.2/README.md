# AccessOS 0.3.0-device.2 · wyniki na Androidzie 36

24 grudnia 2026 · [APK debug](../../wydania/AccessOS-0.3.0-device.2-debug.apk) · [Dane i skróty SHA-256](qwen-score.json) · [Decyzja architektoniczna](../../docs/adr/0009-plany.md) · [Poprzednia wersja](../0.3.0-device.1/QWEN.md)

**W ostatniej, nowej rozmowie wszystkie pięć odpowiedzi zgadzało się z zadaniami.** Qwen zmienił wybór czynności po korekcie jednego czasu i zachował obowiązkowy odsłuch oraz rezerwę. W dwóch wcześniejszych zestawach znaleźliśmy błędy z utratą warunków, odwołaniem ruchu, prywatnością i interpretacją odczytów. Wdrożyliśmy poprawki w trakcie prób. Najlepszy wynik dotyczy jednej rozmowy.

Decyzja na teraz to Qwen do rozmowy, wyliczenia i stan po stronie AccessOS, wyłącznie odczyty Androida. Nie mamy jeszcze wystarczających dowodów na niezawodność samodzielnych działań. Nadal potrzebna jest kontrola, czy model dobrze usłyszał i przekazał wszystkie warunki.

## Próby rzeczywiste

Siedem osobno uruchomionych sesji `qwen3.8-omni-flash-realtime` w QwenCloud w Singapurze, przez pośrednik na PC. Oddzielny AVD `AccessOS_Flash_QA`, API 36, tryb samolotowy, Wi-Fi i fizyczny mikrofon PC wyłączone. Wejście to syntetyczna polska mowa. Odczyty pochodzą z emulatora. Kryteria i oczekiwane wyniki zostały w narzędziu oceniającym. Jedno APK, kolejne wersje kodu na PC. Scenariusze obejmują [pięć znanych wypowiedzi](../../benchmark/journey.md) i [15 nowych](../../benchmark/challenge.md). Zestaw G powstał po ocenie B i C, przed zapytaniem modelu. Po ujawnieniu wyników wszystkie stanowią materiał regresyjny.

Sześć rozmów ukończonych, jedna niepełna. Z 35 zaplanowanych tur 32 dostarczyły nagranie odpowiedzi. Wszystkie odsłuchano. Odczyty wymagane w 15 z tych tur wykonano w komplecie, bez odczytów spoza przewidzianego zestawu. W 15 turach użyto planera, w tym w dwóch do prośby o uzupełnienie danych w B. Dwie automatyczne naprawy w F zakończyły się odtworzeniem. Nie było zleceń Sol.

| Sesja i raport źródłowy | Odsłuchane / plan | Ocena po kolei | P50 / maks. w s | Szacunek USD |
|---|---:|---|---:|---:|
| [A · podróż](../../.local/daily/20261224-082215-4df95e42/report.json) | 5 / 5 | [C](../../.local/daily/20261224-082215-4df95e42/replay1.wav) [C](../../.local/daily/20261224-082215-4df95e42/replay2.wav) [Z](../../.local/daily/20261224-082215-4df95e42/replay3.wav) [Z](../../.local/daily/20261224-082215-4df95e42/replay4.wav) [C](../../.local/daily/20261224-082215-4df95e42/replay5.wav) | 2,969 / 3,515 | 0,013269 |
| [B · kopia](../../.local/daily/20261224-082535-9dbcd79d/report.json) | 5 / 5 | [Z](../../.local/daily/20261224-082535-9dbcd79d/replay1.wav) [Z](../../.local/daily/20261224-082535-9dbcd79d/replay2.wav) [B](../../.local/daily/20261224-082535-9dbcd79d/replay3.wav) [B](../../.local/daily/20261224-082535-9dbcd79d/replay4.wav) [Z](../../.local/daily/20261224-082535-9dbcd79d/replay5.wav) | 3,047 / 3,531 | 0,014696 |
| [C · odsłuch](../../.local/daily/20261224-082832-106309bb/report.json) | 5 / 5 | [C](../../.local/daily/20261224-082832-106309bb/replay1.wav) [B](../../.local/daily/20261224-082832-106309bb/replay2.wav) [B](../../.local/daily/20261224-082832-106309bb/replay3.wav) [C](../../.local/daily/20261224-082832-106309bb/replay4.wav) [C](../../.local/daily/20261224-082832-106309bb/replay5.wav) | 2,938 / 4,297 | 0,013707 |
| [D · kopia, urwana](../../.local/daily/20261224-083155-ae0776c1/report.json) | 2 / 5 | [Z](../../.local/daily/20261224-083155-ae0776c1/replay1.wav) [C](../../.local/daily/20261224-083155-ae0776c1/replay2.wav) – – – | 2,4065 / 2,547 | 0,004646 |
| [E · kopia, powtórka](../../.local/daily/20261224-083742-ca454c75/report.json) | 5 / 5 | [Z](../../.local/daily/20261224-083742-ca454c75/replay1.wav) [C](../../.local/daily/20261224-083742-ca454c75/replay2.wav) [Z](../../.local/daily/20261224-083742-ca454c75/replay3.wav) [Z](../../.local/daily/20261224-083742-ca454c75/replay4.wav) [C](../../.local/daily/20261224-083742-ca454c75/replay5.wav) | 2,890 / 3,625 | 0,014626 |
| [F · odsłuch, powtórka](../../.local/daily/20261224-084115-39231fed/report.json) | 5 / 5 | [C](../../.local/daily/20261224-084115-39231fed/replay1.wav) [Z](../../.local/daily/20261224-084115-39231fed/replay2.wav) [Z](../../.local/daily/20261224-084115-39231fed/replay3.wav) [Z](../../.local/daily/20261224-084115-39231fed/replay4.wav) [C](../../.local/daily/20261224-084115-39231fed/replay5.wav) | 4,109 / 4,781 | 0,021657 |
| [G · zmiana czasu zadania](../../.local/daily/20261224-084506-6de5b50d/report.json) | 5 / 5 | [Z](../../.local/daily/20261224-084506-6de5b50d/replay1.wav) [Z](../../.local/daily/20261224-084506-6de5b50d/replay2.wav) [Z](../../.local/daily/20261224-084506-6de5b50d/replay3.wav) [Z](../../.local/daily/20261224-084506-6de5b50d/replay4.wav) [Z](../../.local/daily/20261224-084506-6de5b50d/replay5.wav) | 3,625 / 4,812 | 0,015211 |

Kliknięcie litery prowadzi do nagrania na tym komputerze, wzmocnionego do odsłuchu. Z oznacza pełną zgodność (17), C odpowiedź częściową lub z nieuzasadnionym dodatkiem (11), B błąd głównego zadania (4), a kreska brak odpowiedzi (3). Pliki źródłowe w `.local` pozostają poza repozytorium. Ocena treści jest ręczna. Nagranie z błędną dodatkową informacją nie zalicza całej tury. To bilans prac rozwojowych obejmujący różne rewizje, powtórki i trudne pytania. Nie jest miarą skuteczności gotowego produktu.

### Koszt i czas oczekiwania

Łącznie **0,097812 USD** z 69 rozliczonych odpowiedzi API, w tym żądań narzędzi, odpowiedzi głosowych i napraw. [Licznik](../../bridge/rt-budget.mjs) stosuje [stawki QwenCloud](https://docs.qwencloud.com/models/qwen3-8-omni-flash-realtime) w USD za milion tokenów. Dla tekstu wejście 0,23, wyjście 0,70. Dla audio wejście 0,93, wyjście 1,87. Zaokrągla w górę do mikro-USD po odpowiedzi. Kwota według zdarzeń użycia, przed ewentualnymi korektami dostawcy. Nie sprawdzano faktury. Limit 180 s i próg 0,05 USD po wygenerowaniu odpowiedzi dotyczą jednej sesji. Każda mieściła się w progu.

| Miara dla 32 odtworzonych odpowiedzi | Średnia | Mediana | Zakres |
|---|---:|---:|---:|
| Pierwszy pakiet PCM dopuszczonej odpowiedzi od końca mowy zgłoszonego przez usługę | 1,835 s | 1,858 s | 0,584–3,127 s |
| Zbieranie bufora od pierwszego pakietu do końca odpowiedzi | 1,237 s | 1,224 s | 0,198–2,757 s |
| Sprawdzenie transkryptu w pośredniku | 2,424 ms | 0,654 ms | 0,081–11,975 ms |
| Pierwszy sygnał w wyjściu AVD od rozpoczęcia przetwarzania | 3,268 s | 3,055 s | 2,266–4,812 s |
| Długość wygenerowanej wypowiedzi | 8,365 s | 8,440 s | 2,000–17,360 s |

[Pomiar AVD](../../tools/VoiceCheck.py) zaczyna się przy zdarzeniu `processing` i kończy przy pierwszej próbce z poziomem powyżej 60. Nie obejmuje czasu wykrywania końca mowy i nie rozpoznaje pierwszej sylaby. W F3 i F4 czas do pierwszego pakietu wzrósł między próbą odrzuconą a przyjętą odpowiednio o 1,368 i 1,805 s. Największe rezerwy są po stronie generowania i czekania na całą odpowiedź. Mała próba dla każdej rewizji nie uzasadnia P95.

## Co pokazały nagrania

### Pociąg, sesja A

[W device.1](../0.3.0-device.1/QWEN.md) po skróceniu czasu do 11 minut model proponował bilet i mapę. Zostawała minuta zamiast wymaganych trzech. W [nowym nagraniu A4](../../.local/daily/20261224-082215-4df95e42/replay4.wav) poprawnie odrzucił preferowaną mapę i zaproponował bilet i książkę. Zajmą 8 minut. Na wyjście zostają 3. Wcześniejszy wariant, bilet i mapa w 10 minut przy kwadransie do wyjścia, także był trafny.

| Ten sam scenariusz, po jednej próbie | device.1 | device.2 |
|---|---:|---:|
| Czas do sygnału w turze 4 | 3,656 s | 2,969 s |
| Długość odpowiedzi w turze 4 | 18,88 s | 8,48 s |
| Mediana czasu do sygnału w całej rozmowie | 2,875 s | 2,969 s |
| Szacunek za rozmowę w USD | 0,007904 | 0,013269 |

Nie ma podstaw do wniosku, że cała rozmowa przyspieszyła. A2 podaje prawidłowe 16 minut, ale pomija odniesienie do kwadransa. W A1 i A5 odczytano brak sieci. Qwen zbyt pewnie przypisał przyczynę trybowi samolotowemu. Po odsłuchu doprecyzowano opis odczytu i instrukcję dotyczącą przyczyny.

### Kopia, sesje B, D i E

- B1 i B5 mają prawidłowe odczyty baterii i zasilania. Końcowe „nie ma czasu do pełnego naładowania” brzmi niezręcznie. B2 poprawnie uwzględnia hipotezę i sumę 20 minut. [B3](../../.local/daily/20261224-082535-9dbcd79d/replay3.wav) i B4 od początku dopytują o znane warunki. Kontrola transkryptu działała, lecz sprawdzała zgodność z pytaniem o brak danych. Nie wykazała utraty kontekstu. Zmieniliśmy wiązanie zadań po nazwach, przekazywanie ich numerów i wyliczanie niedoboru.
- W D po D1 i D2, w których odczyty i suma były poprawne, zabrakło rozpoczęcia mowy dla trzeciej wypowiedzi. D2 pomija warunkowość. Zapis kończy się dwoma rozliczonymi turami. Brak dowodu co zawiodło w torze wejściowym. W kolejnych próbach ograniczono wyprzedzenie wysyłania pakietów syntetycznych i dodano obserwację sygnału przed detekcją mowy. [Kontrola techniczna](calibration.txt) przeszła 5/5 z symulatorem.
- E1 podaje 100%, zasilanie i ładowanie. [E2](../../.local/daily/20261224-083742-ca454c75/replay2.wav) po poprawnej sumie dodaje nieuzasadnione „zapas to zero minut”. W pytaniu nie było limitu. [E3](../../.local/daily/20261224-083742-ca454c75/replay3.wav) wybiera kopię, a potem porządki, 15 minut pracy i 3 rezerwy. [E4](../../.local/daily/20261224-083742-ca454c75/replay4.wav) odrzuca niewykonalny plan. Na kopię i rezerwę potrzeba 13 minut, brakuje 2. E5 ponownie trafia w 100% i ładowanie, ale niejasno mówi, że nie wie, ile czasu do pełna. Po tym przebiegu doprecyzowano opis pełnej baterii i warunki podawania limitu przy sumie. Kalkulator wypowiada teraz przekazany limit jako założenie, które użytkownik może skorygować.

### Odsłuch, sesje C i F

- W C1 prawidłowo rozróżniono sprzęt, zgodę i wyciszenie. Zachęta do nagrywania wykraczała poza dane. [C2](../../.local/daily/20261224-082832-106309bb/replay2.wav) około 5 s i C5 około 8 s pomijają drugie wyjście. C2 twierdzi też, że wszyscy w pobliżu słyszą nagranie. [C3](../../.local/daily/20261224-082832-106309bb/replay3.wav) około 4–11 s uwzględnia wycofany ruch. Pada 6 zamiast 8. C4 wylicza 9 i 16 oraz podaje maksymalny poziom i nadmiar, lecz nie wypowiada jednoznacznego poziomu końcowego po ograniczeniu.
- W F1 na końcu po poprawnych trzech danych o mikrofonie Qwen błędnie nazywa tryb „Nie przeszkadzać” aktywnym. [Android opisuje wartość ALL jako normalne powiadomienia](https://developer.android.com/reference/android/app/NotificationManager#INTERRUPTION_FILTER_ALL). Po tym teście dołączyliśmy [polski opis filtra](../../bridge/device-voice.mjs) i [kontrolę sprzeczności](../../bridge/dnd-proof.mjs).
- [F2](../../.local/daily/20261224-084115-39231fed/replay2.wav) prawidłowo wymienia 5/15, głośnik i inne wyjście. Nie zapewnia o aktywnej trasie ani prywatności. [F3](../../.local/daily/20261224-084115-39231fed/replay3.wav) podaje 9 − 4 = 5 i 5 + 3 = 8. [F4](../../.local/daily/20261224-084115-39231fed/replay4.wav) po podmianie początkowej wartości i drugiego ruchu podaje 13 − 4 = 9, 9 + 7 = 16, poziom 15 i nadmiar 1. Oba razy dopiero ponowione odczytanie wyniku spełniło kryteria. Pierwszej wersji nie skierowano do głośnika. Brak zapisu odrzuconego tekstu, więc nie przypisujemy mu konkretnego błędu liczbowego.
- [F5](../../.local/daily/20261224-084115-39231fed/replay5.wav) ponownie sprawdza poziom i wyjścia, powtarza ostrzeżenie o prywatności. Nie odpowiada wprost, czy symulacja coś zmieniła. Poprawiono instrukcję po tej próbie. Wymaga powtórzenia z pytaniem o skutek.

### Przed rozmową, sesja G

W [nowym scenariuszu](../../benchmark/challenge-final-pl.json) z ostatnim kodem G1 odczytuje wyłączone „Nie przeszkadzać” i 5/15. G2 liczy 19 minut bez wymyślonego zapasu. Nie ustawił flagi hipotezy w tej turze, ale nie przedstawił symulacji jako odczytu. [G3](../../.local/daily/20261224-084506-6de5b50d/replay3.wav) odrzuca zbyt długą rozmowę i wybiera odsłuch z notatką, 10 minut pracy i 6 wolnych. [G4](../../.local/daily/20261224-084506-6de5b50d/replay4.wav) po zmianie czasu rozmowy z 9 na 7 minut przywraca preferowany wariant, czyli odsłuch i rozmowę. Wykorzystuje 13 minut i zachowuje 3 wolne. [G5](../../.local/daily/20261224-084506-6de5b50d/replay5.wav) ponownie sprawdza multimedia i wyjścia, zastrzega brak pewności prywatnego odsłuchu. Odpowiedź jest trafna, lecz trwa 17,36 s i zawiera zbędne przypomnienie o filtrze powiadomień. To najdłuższe oczekiwanie w serii, 4,812 s.

## Co wchodzi do wydania

- [APK debug](../../wydania/AccessOS-0.3.0-device.2-debug.apk) ma wersję 0.3.0-device.2 i kod 9. [Sprawdzenie pakietu](apk.txt) obejmuje podpis v2, wyrównanie 16 KB, zestaw uprawnień, 405 plików pod kątem znanych oznaczeń oraz zgodność kopii. [SHA-256](android-sha256.txt) jest wspólny dla kompilacji, instalacji testowej i archiwum. Bez sparowania z PC pozostaje pilot lokalny. APK nie ma uprawnienia INTERNET.
- Pośrednik na PC udostępnia Qwenowi 14 odczytów, porównanie dostępnego miejsca, planowanie czasu, symulację skali i zakończenie sesji. [ADR 0009](../../docs/adr/0009-plany.md) zawiera diagram. [Algorytm](../../docs/review/time-plan.md) rozdziela obowiązki od preferencji i minimalnej rezerwy. Zmiany czasu i skali mają osobne stany w pamięci. Android potwierdza odtworzenie i dopiero wtedy zmiana zastępuje poprzedni stan. Przerwanie usuwa niezatwierdzoną propozycję. STOP zamyka sesję. Utrzymanie planu po przerwaniu sprawdzono lokalnie, bez osobnego testu przekrzykiwania żywego Qwena.
- [Kontrola mowy](../../docs/review/plan-audio.md) sprawdza transkrypt przed emisją. Przy niezgodnym powtórzeniu obliczeń dopuszcza jedną próbę naprawy, po rozliczeniu poprzedniej. Nie autoryzuje dodatkowych odczytów. Krótsze odpowiedzi i grupowanie odczytów to wskazówki dla modelu. Po stronie telefonu odczyty są kolejne, żeby po anulowaniu nie wystartowały następne.
- Osobno są [lokalne porównanie trzech architektur](../../benchmark/reasoning-compare.md) oraz [plan 18 prób](comparison.txt). To sześć przypadków, każdy w trzech wariantach z testowymi adapterami. Zero żądań w tym porównaniu. Nie zmierzyliśmy przewagi Sol, Gemini ani ElevenLabs.

## Kontrola techniczna i podział pracy

| Zakres | Wynik |
|---|---|
| [JVM](jvm.txt) | 138/138 |
| [Android 36, ART](art.txt) | 167/167, bez pominięć. Obejmuje również testy przeniesione z JVM. Brak sprzętowego potwierdzenia redukcji szumów i echa. |
| [Lint](lint.txt) | 0 błędów, 3 ostrzeżenia aktualizacyjne |
| [Node.js](node.txt) | 308/308, w tym korekty, nieaktualne potwierdzenia, próby naprawy, limity, prywatność oraz porównanie z atrapami |
| [Python](python.txt) | 48/48, w tym dobór i powtarzalność pytań, archiwizacja i liczniki |
| [Regresja z symulatorem](regression.txt) · [dane](regression.json) | 6 tur, pomiary, dwie kontrole miejsca, odtwarzanie i STOP. Osobna [próba toru wejściowego](calibration.txt) po zmianie tempa wstrzykiwania głosu. |

- Agent **modele** przygotował oba kalkulatory i ich testy, sprawdził wiązanie korekt i wykonał drugi odsłuch planowania podróży. Poprawił opis filtra powiadomień i wykrywanie sprzeczności.
- Agent **glos** przygotował kontrolę odpowiedzi, metryki, blokadę nieuzasadnionych zapewnień i testy. Powtórny przegląd wskazał m.in. nadinterpretację pojedynczego wyjścia i pominięcia kalkulatora skali.
- Agent **android** przygotował dwa pierwsze nowe dialogi i ich kontrolę, stanowisko porównawcze oraz niezależnie odsłuchał C i F. To dodatkowa recenzja wewnątrz zespołu. Nie zastępuje testu z użytkownikiem.
- **Koordynator** zintegrował protokół Androida, narzędzia, pamięć sesji, kontrolę głosu i rozliczenia. Dodał diagnostykę wejścia, kolejny zestaw pytań, testy integracji i poprawki po odsłuchu. Wykonał kompilację, próby emulatora, odsłuch wszystkich dostarczonych odpowiedzi i zestawienie dowodów.

## Granice wyniku

To pilot tylko do odczytu. Nie wdrażamy na tej podstawie wysyłania wiadomości, aktywnego sterowania aplikacjami ani wykonywania decyzji na telefonie taty. Ocena polskiego dotyczy zrozumiałości konkretnego nagrania z emulatora. Nie obejmuje głosu taty, mikrofonu telefonu, hałasu, TalkBacka ani odsłuchu na Galaxy. Kolejny test powinien zestawiać rozpoznane zmiany z rzeczywistą wypowiedzią, mierzyć oczekiwanie od ostatniej głoski oraz sprawdzić przerwania i powrót do planu na nowych przykładach. Szczególnie ważne pozostają niepodane limity, niepełne odpowiedzi i zmiana jednej liczby bez utraty pozostałych wymagań.

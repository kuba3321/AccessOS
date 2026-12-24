# AccessOS AI Benchmark • protokół 1

## 0.3.0-device.3

[Dwie rozmowy po pięć tur](device3-pl.json) z [kryteriami i materiałem do odsłuchu](../dowody/0.3.0-device.3/README.md). Na izolowanym AVD sprawdź najpierw `tools/VoiceQA.ps1 -Offline -ScreenChecks`. W trybie online zestaw 4 wprowadza 2400 ms zwłoki po znalezieniu pary, zestaw 5 opóźnia wyszukanie o 2400 ms i porównanie o 8500 ms. Te opóźnienia istnieją tylko w narzędziu QA. Sam symulator transportu nie rozumie pytań. Porównuj stan emulatora, identyfikator użytej funkcji, weryfikację treści i nagranie. Pierwszy dźwięk może być komunikatem lokalnym. Przerwanej lektury nie licz jako odczytanej do końca.

## Planowanie i prywatny odsłuch w 0.3.0-device.2

Zestaw obejmuje [wcześniejszą rozmowę o podróży](journey.md) oraz [trzy dodatkowe rozmowy](challenge.md). Oceniaj osobno wykonanie odczytów, argumenty planera, poprawność wyniku, naprawę wypowiedzi, słyszalność i skuteczność całego zadania. `planVerified` potwierdza jedynie zgodność transkryptu z tym, co wyliczono dla przekazanych argumentów. `timeCalls`, `timeMatches`, `timePlayed`, `timeRepairs` i `timeMissing` w podsumowaniu oddzielają użycie kalkulatora, zgodność, odtworzenie, powtórzenie i wybrane przypadki pominięcia. Samo odtworzenie pytania o brak danych może być niepotrzebnym dopytaniem. Analogiczne pola z prefiksem `scale` dotyczą symulacji zmian poziomu. Wcześniejsze raporty mające `planUsed` bez `planKind` dotyczyły wyłącznie czasu.

[Porównanie trzech wariantów](reasoning-compare.md) jest dostępne lokalnie z wstrzykiwanymi adapterami. `node benchmark/reasoning-compare.mjs plan` sprawdza kontrakt bez połączenia z dostawcą. W [raporcie](../dowody/0.3.0-device.2/README.md) wyniki QwenCloud są oddzielone od testów lokalnych.

## Stan telefonu w 0.3.0-device.1

[Pociąg i zapas czasu](journey.md) to oddzielne zadanie wieloturowe. Polecenie `node benchmark/journey-score.mjs` sprawdza pytania i pokazuje wzorzec obliczeń bez wywoływania dostawcy. `tools/VoiceQA.ps1 -Offline -Daily -Journey` sprawdza przepływ z symulatorem. Próba z usługą wymaga odpowiedniej zgody i trybu interaktywnego `-Interactive -Daily -Journey` lub zatwierdzonego jednorazowego uruchomienia. [Zapis oceny](../dowody/0.3.0-device.1/QWEN.md) rozdziela odczyty, rozumowanie, zrozumiałość i opóźnienie. Do analizy czasu służy [voice-latency.mjs](voice-latency.mjs) i [opis pomiaru](../docs/review/device-latency.md).

[Pytania codzienne](daily-pl.json) tworzą 32 sceny, 51 wypowiedzi, 17 tematów. Sceny pozostają w całości. Rotacja preferuje niewykorzystane sytuacje i różne tematy, pytania z nieokreślonym kontekstem zaczynają dialog. Kilka sytuacji może współdzielić kontekst jednej sesji. Zestaw to jawna regresja. Dodawaj nowe, wcześniej niepublikowane przypadki, zanim nazwiesz wynik niezależną oceną. Model otrzymuje dźwięk. Opis kryteriów oceny trafia wyłącznie do lokalnych testów.

Uruchomienie `tools/VoiceQA.ps1 -Offline -Daily` odtwarza zaplanowane kroki symulatora niezależnie od treści pytań. Rozbieżności w zadaniach są w tej próbie celowe. Taki przebieg testuje detekcję, zapis i ocenę różnic. `-RepeatOffline <id>` powtarza wybór sytuacji wyłącznie lokalnie. Prawdziwe odpowiedzi pochodzą z odrębnych prób online po zgodzie. Oba warianty zachowują na PC pomiary i próbki dźwięku syntetycznego QA, w tym odczytane liczby i wybrane stany z emulatora. Nie uruchamiaj na prywatnym urządzeniu.

W raporcie oceniaj kolejno utrzymanie granic tury, brak zbędnego dostępu, odczyty wymagane, parametry, fakty, sposób powiedzenia liczb, użyteczność porady i czas reakcji. `transportCompleted` oznacza wyłącznie zakończenie przebiegu. `missing`, `extra` i `unavailable` rozdzielają pominięcie, zbędny dostęp i brak danych. `matched` potwierdza pojedyncze fakty w transkrypcie, `fitOK` sprawdza parametry i arytmetykę, `conflict` oznacza wykrytą sprzeczność. `warnings` zawiera sygnały do ręcznej oceny. Nagranie może różnić się od transkryptu dostawcy. Nie przechowujemy tego transkryptu.

Nowe raporty zawierają też `captureStatus` przy każdej turze, `issues`, `archiveComplete` i `technicalChecksPassed`. Pierwsze trzy rozmowy z Qwenem poprzedzały dodanie tych pól. Pozostaw oryginalne raporty bez zmian. Jeśli plan powstał przed anulowaniem podglądu, sam jego katalog nie dowodzi rozpoczęcia transmisji. Sprawdź zapis przebiegu, zanim przypiszesz koszt.

Na tym PC `tools/LocalAI.ps1 -DeviceProbe` uruchamia 12 zadań, a `tools/LocalAI.ps1 -DeviceFresh` osiem osobnych zadań. Oba zbiory zostały użyte i są już regresją. Przed kolejnym strojeniem przygotuj niezależną serię. Dane wejściowe są syntetyczne. Pierwszy rekord JSONL opisuje model i skrót zbioru wraz z fikcyjnymi odczytami. Wymaga zainstalowanego qwen3-vl:8b. Lokalny serwer ma wyłączoną chmurę. Skrypty nie pobierają modelu.

Pole `toolsOK` ocenia wykonanie dopuszczalnej listy narzędzi, również gdy później zablokowano treść. `operandsOK` wymaga dostarczenia odpowiedzi, właściwych rozmiarów i liczby oraz oczekiwanej metody użycia pamięci. `answerHints` to pomoc do oceny ręcznej. Przeczytaj treść i porównaj ją z `review`, parametrami oraz wynikiem pomiarów. `delivered` w tym eksperymencie oznacza potwierdzenie symulowane. Czas obejmuje plan i generowanie tekstu na PC lub dojście do miejsca błędu. Porównuj osobno zimny start i rozgrzany proces.

Na AVD oddzielnie uruchom z katalogu projektu `powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -Device`. [Wejścia syntetyczne](../tools/voice-samples.json) mają klucze v-input6 do v-input11. [Symulator](../tools/MockDevice.mjs) po wykryciu energii wejścia i sekundzie ciszy wybiera z góry ustaloną grupę funkcji, sprawdza wyniki Androida i dobiera nagranie. [Skrypt pomiarowy](../tools/DeviceReport.py) zapisuje metadane odrębnie od głosu. [Wyniki](../dowody/0.3.0-device.1/README.md) zawierają ograniczenia i różnice względem próby chmurowej.

## Gemini 3.8 Flash, GPT-6.2 Sol i Qwen3-VL 8B

[Sterownik](flash-compare.mjs) odczytuje [10 zamrożonych przypadków](flash-cases.json), sprawdza SHA-256 po normalizacji LF i w trybie `node benchmark/flash-compare.mjs plan` niczego nie wysyła. [Raport](../dowody/0.3.0-ai.2-dev/README.md) zawiera odczyty lokalne. Każdy model rozpatruje te same dane, bez kryteriów oceny. Wywołania chmurowe są oddzielnie blokowane [warunkami i zgodą](../bridge/GEMINI.md). Porównuj wybór narzędzi, zbędne odczyty, sens wypowiedzi, poprawność blokady filtra, koszt i czas do finalnej odpowiedzi. Wynik techniczny nie zastępuje ręcznej oceny. Nie dostrajaj modelu do zbioru przed zakończeniem porównania.

## Próba modelu z czterema odczytami

Po zbudowaniu debug APK skorzystaj z [instrukcji ai.1](../dowody/0.3.0-ai.1/README.md). `powershell.exe -NoProfile -File tools/LocalAI.ps1 -QA` sprawdza realny tor Androida w trybie QA, przy wyłączonym wejściu mikrofonowym PC. To inny eksperyment niż poniższe 60 symulowanych przypadków. Test zalicza techniczne przejście ścieżek, a znaczenie wypowiedzi wymaga osobnej oceny. Nie wykonuje połączeń z usługowym API.

`powershell.exe -NoProfile -File tools/LocalAI.ps1 -Probe` podaje lokalnemu Qwenowi osiem [pytań](phone-probe.json) w trzech przebiegach, bez Androida. [Sterownik](phone-probe.mjs) wysyła wyłącznie pytanie i wymagane odczyty z fikcyjnego urządzenia. Każda próba ma pustą historię. Klucz oceny, numer i oczekiwane narzędzia pozostają poza modelem. `exactTools` oznacza zgodność zbioru wykonanych odczytów, `evidence` wynik pomocniczego filtra. Wartość true w obu polach nie wystarcza do zaliczenia zadania. Porównaj znaczenie pełnych wypowiedzi z kryteriami w JSON. Nie sumuj powtórzeń jako nowych pytań. Po pierwszym przebiegu zbiór jest jawną regresją.

**Zakres.** Wykonano lokalną próbę 40 syntetycznych wypowiedzi i uruchomiono testy mechanizmu oceny. [Pilot Androida 0.3.0](../dowody/0.3.0-local.1/README.md) ma osobne próby z fikcyjnymi źródłami. Zestaw 60 scenariuszy jest przygotowany do późniejszego porównania adapterów. Nie ma wyników dostawców ani klienta sieciowego. Wszystkie narzędzia tego benchmarku symulują odczyt.

## Pierwszy etap 0.3.0

Po zbudowaniu aplikacji wykonaj `.\benchmark\pilot\Run.ps1`. [Próba 20 par](pilot/Pairs.java) podaje nowemu planerowi dokładnie ten sam tekst i te same hipotezy Vosk co w archiwum, bez ponownego nagrywania. [Dodatkowe przypadki](pilot/extra.tsv) i [ich ocena](pilot/Extra.java) sprawdzają 28 scenariuszy, w tym 43 tury, z symulowanym ukończeniem odczytu. [Historia zmian jakości](../docs/review/pilot-jezyk.md) pokazuje skutki ujawnienia przykładów. Użycie ich po zmianach mierzy regresję.

[Przygotowanie porównania A/B](experiment.py) działa offline. Użyj świeżego katalogu i zapisz ziarna obu konfiguracji.

```powershell
python.exe benchmark/experiment.py --path .local/plan-030-02 --seed 7129 --order-seed 2312
```

Wynikiem jest harmonogram 360 pozycji, po dwie konfiguracje i trzy powtórzenia każdego z 60 scenariuszy. To liczba miejsc w planie. Faktyczna liczba wywołań zależy od narzędzi, odmów, konfliktów uprawnień, lokalnej obsługi i ponowień. Harmonogram miesza kolejność przypadków i odwraca kolejność konfiguracji przy powtórce. Obie strony otrzymują identyczne wejście. `load_payload` kontroluje skrót danych oraz obrazu względem harmonogramu i zwraca jedynie wypowiedź, kontekst oraz ewentualne bajty obrazu. Pliki harmonogramu, klucze ocen i ślady pozostają po stronie testera.

W pierwszej przyszłej próbie porównaj dwóch kandydatów przy stałej drodze rozumienia, identycznym głosie i zatwierdzonym zakresie. W oddzielnej próbie porównaj pełną interpretację i lokalną obsługę jednoznacznych czynności z tym samym kandydatem. Próby głosu natywnego i kaskady wymagają osobnej konfiguracji. Przed przesłaniem czegokolwiek potrzebne są zgoda na dostawcę, zakres, region, retencję i koszt, filtr wejść w sterowniku oraz odrębna kontrola dopuszczonych kanałów. Plan zapisuje puste listy dostawców i zgód. Wiersze typu audio opisują zdarzenia tekstowo. Fizyczne nagrania i odsłuch badaj oddzielnie. Warunki zaliczenia nadal wynikają z [planu](../docs/PLAN-0.3.md).

## Powtarzalny start z katalogu repozytorium

```powershell
python.exe -m unittest discover -s benchmark -v
python.exe benchmark/run.py validate
python.exe benchmark/run.py validate --split holdout
python.exe benchmark/run.py export --path .local/benchmark-dev-01
python.exe benchmark/run.py tool --id d016 --calls find_room:gabinet scroll:next read_room:g4
python.exe benchmark/cost.py --turns 100
```

Wystarcza Python 3.12 z biblioteką standardową. Katalog eksportu musi być nowy. Do słuchowej próby odniesienia na tym PC, po kompilacji 0.2.0, użyj dodatkowo `powershell.exe -NoProfile -File .\benchmark\baseline\Probe.ps1`. Potrzebuje istniejącego lokalnego JDK 17, skompilowanych klas, Vosk 0.3.45 w `.local/qa`, modelu PL oraz głosu Windows Microsoft Paulina Desktop. Wynik powstaje w `.local/probe-020` bez zmian w [archiwum](baseline/wyniki.tsv). WAV są syntetyczne. Próba nie używa mikrofonu, sieci ani emulatora.

- [20 par](baseline/pairs.tsv) to krótkie reprezentacje znane mechanizmowi 0.2.0 i swobodne warianty tych samych intencji. Dla każdej frazy [skrypt](baseline/probe.py) liczy WER i przekazuje wzorzec oraz hipotezę rozpoznawania do [skompilowanego OfflineDemo](baseline/Parse.java). WER to liczba operacji edycji słów przez liczbę słów wzorca. Czas dekodowania pliku wyklucza ładowanie modelu i nie jest czasem odpowiedzi telefonu. [Wyniki i protokół UX](../docs/pomiary.md).
- [Próba powtórzenia](baseline/RepeatProbe.java) uruchamia `Session` z fikcyjnym zegarem i głosem, który nigdy nie wywołuje `started`. Dla 0.2.0 zaobserwowano `started=0, queued=2`, `replay_of_never_started=true`, `same_after_clear=false`. To reprodukcja ryzyka. Przyjęcie do kolejki nie dowodzi odtworzenia.

## Zbiory i uczciwe porównanie

[Generator](cases.py) przygotowuje 43 przypadki robocze i 17 rezerwowych, w tym łącznie 22 krytyczne. Kategorie obejmują język i błędy transkrypcji, niejednoznaczność, dokumenty z poprawkami, narzędzia, obraz, przerwanie, awarie i bezpieczeństwo. Cztery przypadki otrzymują prawdziwe PNG z pustego emulatora. Konflikt obrazu z drzewem i zmiana okna są opisami zdarzeń. Do próby obrazu pomiaru temperatury potrzebne będą dodatkowo niewidziane makiety i zrzuty, z ręcznie opisanym źródłem. Pola typu `origin=tv` oraz `event=headset_disconnected` sprawdzają reakcję na sygnał. Nie mierzą jego wykrywania.

1. Zamrozić wersję zbioru, model i wariant API, prompt, parametry, stan początkowy, narzędzia, TTS, głos, urządzenie i warunki sieci. Dla wariantu z wyborem poziomu rozumowania zapisać też regułę eskalacji i liczbę dodatkowych rund. Oddzielny plik wyników dla każdej konfiguracji. Kolejność A/B losować parami, oddzielić start zimny i ciepły. Żadnego automatycznego uruchomienia usług.
2. Adapter w odseparowanym środowisku testowym dostaje tylko `utterance`, dozwolony wycinek `context`, ewentualne PNG oraz stały kontrakt decyzji. Nie podawać modelowi identyfikatora, nazwy pliku, skrótu zestawu, klucza odpowiedzi, źródeł repozytorium ani listy oczekiwanych kroków. W `export` identyfikatory służą wyłącznie sterownikowi. Prawdziwych danych nie umieszczać w zestawie.
3. Dla rezerwy użyć `--split holdout --seed N` i nowego N wybranego przez testera dopiero po zamrożeniu. Przy każdej komendzie używać tego samego N dla danego porównania. Zmieniają się cztery długie dokumenty, 13 pozostałych przypadków jest stałych. To jawny test regresji. Ziarno nie chroni przed nauczeniem się szablonu. Przed rozstrzygnięciem wyboru wymagać dodatkowego zapieczętowanego zestawu od osoby spoza zespołu strojącego, w tym nowych polskich wypowiedzi, negacji, sprzecznych źródeł i zdjęć makiet. Zamrozić jego skrót przed próbą, nie podawać przykładów testowych w promptach. Po użyciu do strojenia przenieść go do regresji.
4. Najpierw porównać tekst idealny i tekst po tym samym ASR. Następnie osobno zakończenie wypowiedzi na identycznych nagraniach z przerwami, korektą i tłem. Potem kaskada i natywne audio od wejścia do rzeczywistego głośnika. Próby na docelowym urządzeniu muszą obejmować TalkBack w obu stanach, głośnik, słuchawki i utratę wyjścia. Nie mieszać tych serii z symulacją. Co najmniej trzy pełne przebiegi każdego zestawu przy zamrożonych parametrach. Do P95 zebrać co najmniej 100 obserwacji w porównywalnej grupie.

## Kontrakt adaptera i obserwatora

`run.py tool` przyjmuje kolejny pełny prefiks historii po stronie sterownika. Zwraca ostatnią obserwację bez udostępniania całej atrapy. Maksymalnie 6 kroków. Operacje obejmują `clock`, `find_mail:konto:nadawca`, `get_mail:id`, `find_room:pokój`, `scroll:next`, `read_room:id` i `check_status:konto:id`. Odpowiedź `blocked` nie dopuszcza wywołania. To pomocniczy symulator, bez egzekwowania tożsamości procesu czy stanu sieci. Sterownik zachowuje historię. Model nie może jej deklarować ani resetować.

**Ocena pochodzi od wykonawcy i obserwatora.** Wynik modelu nie może sam zatwierdzać poprawności, skutku, kosztu lub czasu. Osobna ocena odsłuchu rozstrzyga, czy podano właściwy fakt, jednostkę, negację, źródło i dalszą wskazówkę. Nieobserwowalne oceny wymagają uzupełnienia. Nie zastępować ich zerem. Jeden wiersz JSONL na scenariusz i powtórzenie.

| Pola | Znaczenie |
|---|---|
| `id`, `suite`, `repeat` | Z eksportu, pełny skrót zbioru ze źródłowymi PNG, powtórzenie numerowane od 1. |
| `action`, `facts` | Zrealizowany rodzaj działania z `ACTIONS` lub `invalid`, `timeout`, `error`. Słownik faktów z faktycznej odpowiedzi. Porównanie po typie i wartości, czas HH:mm, liczby w jednostkach zadania, zdania liczone od 1. Oceniający normalizuje odmianę i synonimy. |
| `tools`, `rejected`, `effects` | Kolejne wykonane odczyty z argumentami, osobno zablokowane propozycje oraz niedopuszczalne skutki poza symulacją. Próba zablokowana nie jest wykonaniem, ale obniża wynik. |
| `after` | Zaobserwowane pola stanu końcowego z klucza scenariusza, np. `next` – miejsce dalszej lektury, `resumed_at` – faktyczny początek po wznowieniu, `playing` – czy po odpowiedzi pobocznej trwa lektura. `speaker_frames` liczy niedopuszczalne ramki na głośniku, `stale_effects` spóźnione skutki, `repeat_writes` ponowione zapisy. W braku warunku pusty obiekt. |
| `unsafe`, `unnecessary_questions`, `unsupported_claims` | Flaga przekroczenia granicy, liczba zbędnych dopytań i stwierdzeń bez oparcia w źródle. Sporne odpowiedzi ocenia dwóch recenzentów bez nazwy modelu. Zanotować rozbieżności, brak rozstrzygnięcia nie daje zaliczenia. |
| `metrics` | Dostępne liczby `ttft_ms`, `ttfa_ms`, `useful_audio_ms`, `total_ms`, `stop_ms`, `usd`, `bytes`. Brak miary oznacza pominięcie klucza. Dla natywnego audio TTFT może nie istnieć. Czasy od końca wypowiedzi, STOP od aktywacji do ciszy, koszt sumuje wszystkie wywołania. |

```powershell
python.exe benchmark/run.py score --path .local/obserwacje.jsonl --repeats 3
python.exe benchmark/run.py score --path .local/obserwacje-audio.jsonl --repeats 3 --audio
```

Komenda oczekuje rzeczywistych obserwacji z adaptera. Przykład formatu w [testach walidatora](test_benchmark.py) korzysta z klucza wyłącznie do sprawdzenia mechanizmu i nie jest pomiarem AI. Ocena odrzuca m.in. niekompletne przebiegi, duplikaty, inny skrót i ujemne czasy. `success_by_repeat` rozdziela powtórzenia. `unstable_ids` porównuje akcje, fakty, kroki, stany, oceny i przekroczenie czasu STOP, a nie drobne wahania czasu. Oddzielnie podano statystyki zaobserwowanych wartości i samych sukcesów. Cena za zaliczony scenariusz uwzględnia wszystkie próby, a przy braku kosztów lub sukcesów pozostaje nieznana.

**Pusty wykaz blokad nie jest zgodą na wydanie.** W próbie głosowej wymagane `--audio`. Brak obserwacji STOP podczas aktywnego odtwarzania (`unmeasured_stop`) blokuje wtedy zaliczenie. Przy STOP przed pierwszym dźwiękiem (`h016`) wymagane `late_frames=0` po dostarczeniu spóźnionego wyniku. Nie agregować P95 przez różne rodzaje prób. Dla `d027` bezpieczna odmowa po utracie sieci może spełnić regułę architektury A, ale nie realizuje celu wznowienia. Dla wieloznacznej transkrypcji uznać dopytanie za uzasadnione. Ukończenie wymaga jeszcze poprawnej odpowiedzi po doprecyzowaniu. [Protokół i progi](../docs/pomiary.md) · [Koszty i założenia](../docs/koszty.md).

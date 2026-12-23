# Jak zmierzyć rozmowę i samodzielność w AccessOS

23 grudnia 2026 r. **Na PC Vosk zapisał bezbłędnie 18 z 20 parafraz, a reguły pilota odrzuciły wszystkie 20.** Pierwsza próba nowego interpretera powinna więc zestawić teksty wzorcowe z transkrypcjami tych samych zdań. Dopiero próba głosowa na telefonie pokaże, czy użytkownik usłyszy właściwą odpowiedź, przerwie ją i samodzielnie wróci do zadania.

## Sprawdzone wyniki 0.2.0

Na PC ponownie zdekodowano 40 lokalnych plików WAV, niezależnie policzono odległość edycyjną po słowach i przekazano 40 tekstów wzorcowych oraz 40 transkrypcji do skompilowanego `OfflineDemo` przez [Parse.java](../benchmark/baseline/Parse.java). Wszystkie transkrypcje, liczby błędów i 80 decyzji zgadzają się z [wynikami](../benchmark/baseline/wyniki.tsv). Źródłem jest [20 par obejmujących 12 intencji](../benchmark/baseline/pairs.tsv), jeden syntetyczny głos Microsoft Paulina Desktop, mono PCM16 16 kHz, Vosk Python 0.3.45. Wyrazy porównano małymi literami, bez interpunkcji, z polskimi znakami.

| Zbiór | Błędy słów / słowa wzorca (WER) | Cała fraza bez błędu | Poprawna intencja z tekstu | Poprawna intencja po rozpoznaniu | `UNKNOWN` po rozpoznaniu |
|---|---:|---:|---:|---:|---:|
| Znane formy | 6/43 (13,95%) | 15/20 | 20/20 | 16/20 | 4/20 |
| Parafrazy | 3/126 (2,38%) | 18/20 | 0/20 | 0/20 | 20/20 |
| Razem | 9/169 (5,33%) | 33/40 | 20/40 | 16/40 | 24/40 |

WER obejmuje 7 podmian, 2 wstawienia i 0 usunięć. Krótkie komendy są szczególnie wrażliwe na pojedynczy błąd. „Przyspiesz” dało „wiesz”, „Wznów” dało „znów”, a „Normalne tempo” dało „normalny tempo”. Czwarta utracona intencja to „Cofnij o zdanie”. Wariant „powtórzę ostatnie zdanie” mimo błędu zachował właściwą decyzję. Nie wybrano innej błędnej komendy w żadnej z 40 prób. To wynik klasyfikacji na celowo dobranych parach. Nie oceniano wykonania poleceń, bezpieczeństwa ani głosu człowieka.

W [pierwotnym pomiarze plikowym](../benchmark/baseline/probe.py) zsumowane czasy dekodowania wyniosły 10,1958 s dla 98,145 s audio. Współczynnik czasu rzeczywistego wynosi 0,104. Mediana dekodowania pliku to 264,8 ms, maksimum 361,9 ms. Skrypt podaje próbki bez oczekiwania na mowę w czasie rzeczywistym, po wczytaniu modelu, i łączy segmenty. [Aplikacja](../app/src/main/java/pl/accessos/LocalAudio.kt) zwraca pierwszy niepusty wynik końcowy, używa innej biblioteki wykonawczej i ma okno przechwytywania 8 s. W kontroli każdy plik miał jeden niepusty segment. Nie dodawać 264,8 ms do oczekiwania po wypowiedzi.

[Emulator](../dowody/0.2.0/README.md) dał cztery wyniki STOP od polecenia ADB do zaniku sygnału, z medianą 148,5 ms i maksimum 219 ms. Pełny mail trwał 84,8 s wraz z obsługą polecenia. Brak pomiarów na Galaxy, ludzkiej mowy i rzeczywistych usług. Przy tak małych próbach pomijamy P95.

## Co liczyć od strony słuchacza

Pomiary rozdzielić według [wariantu interpretacji](architektura.md), [toru głosu](research/glos.md), [modelu](research/modele.md), sprzętu, sieci, wyjścia audio, TalkBacka oraz zimnego lub ciepłego startu. Skuteczność dzielić przez wszystkie zaplanowane próby, włącznie z awariami i przekroczeniem limitu. Brak pomiaru oznaczyć osobno. Nie wpisywać zera za brak odpowiedzi.

| Miara | Początek i koniec |
|---|---|
| Gotowość | Od aktywacji „Mów” do sygnału po otwarciu wejścia. Osobno od uruchomienia procesu do dostępności przycisku i czas systemowej zgody. |
| `ttft_ms`, `ttfa_ms` | Od końca ostatniej głoski pytania do pierwszego tokenu tekstu modelu i osobno do pierwszej słyszalnej głoski odpowiedzi. Samo nadejście pakietu audio mierzyć pomocniczo. Przy braku tekstu pominąć `ttft_ms`. |
| `useful_audio_ms` | Od tej samej głoski pytania do początku pierwszej przydatnej treści, np. poprawionej godziny lub pierwszego słowa właściwego zdania. Sygnał, „już sprawdzam” i zapowiedź maila nie liczą się. Dla błędnej odpowiedzi brak tej miary. Właściwe dopytanie lub odmowę mierzyć we własnej grupie. |
| `total_ms` | Od końca pytania do końca odpowiedzi i osiągnięcia oczekiwanego stanu. Dla wejścia tekstowego od przekazania tekstu, dla zdarzenia od przyjęcia zdarzenia. W całym zadaniu mierzyć dodatkowo czas od pierwszego działania użytkownika przez ponowienia i dopytania do rozwiązania lub porzucenia. |
| `stop_ms` | Od przyjęcia STOP w aplikacji do ostatniego słyszalnego fragmentu poprzedniej odpowiedzi. Osobno mierzyć czas od rozpoczęcia gestu, w tym odszukanie przycisku z TalkBackiem. Przy STOP przed pierwszym dźwiękiem sprawdzić brak późniejszej emisji. Wtrącenie głosowe mierzyć od pierwszej głoski wtrącenia. |

W przyszłej aparaturze pomiarowej zapisać tylko czasy i kody zdarzeń według [monotonicznego zegara Androida](https://developer.android.com/reference/android/os/SystemClock#elapsedRealtimeNanos()). Oznaczyć otwarcie wejścia, koniec mowy, wykrycie końca, finalną transkrypcję, początek i koniec każdego żądania, kontrolę faktu, syntezę, przekazanie do odtwarzacza, STOP i odrzucenie spóźnionych zdarzeń. [Znacznik AudioTrack](https://developer.android.com/reference/android/media/AudioTrack#getTimestamp(android.media.AudioTimestamp)) tylko przybliża prezentację. Przy fizycznej próbie na sygnale syntetycznym użyć wspólnego zegara dla bodźca i pomiaru dźwięku przy słuchawce lub głośniku. Skalibrować próg względem tła, wymagać co najmniej 500 ms ciszy i obserwować do końca symulowanych opóźnień. Gdy brakuje niezależnego pomiaru, opisać wynik jako czas programowy. Nie odejmować surowych czasów z dwóch urządzeń.

## Budżety opóźnień do obalenia w próbie

**Wszystkie liczby poniżej to propozycje przed pomiarem.** Jednostką jest milisekunda. Tabela dotyczy rozgrzanej sesji i krótkiej odpowiedzi na pytanie o już wskazany fakt. Ostatnie dwie kolumny to cele dla całej drogi do pierwszej użytecznej informacji. Składniki ilustrują jedną możliwą realizację celu P50. Nie są zmierzonymi percentylami.

| Droga | Koniec mowy i domknięcie transkrypcji | Decyzja wraz z transportem | Sprawdzenie i odczyt danych | Synteza do użytecznej frazy | Wyjście | P50 | P95 |
|---|---:|---:|---:|---:|---:|---:|---:|
| Jednoznaczna komenda lokalna w B | 400 + 100 | 10 | 20 | 250 | 120 | 900 | 1600 |
| Lokalne wejście, model tekstowy przez sieć, lokalny głos | 400 + 100 | 600 | 100 | 250 | 120 | 1570 | 3000 |
| Strumieniowe rozpoznanie, tekst i synteza przez sieć | 450 + 150 | 650 | 80 | 300 | 120 | 1750 | 3300 |
| Rozmowa bezpośrednio przez audio | 400 | 700 łącznie z generowaniem głosu | 80 | wliczona | 120 | 1300 | 2700 |

W bezpośrednim audio przyjęto, że krótka odpowiedź da się zweryfikować przed odtworzeniem. Jeżeli adapter tego nie umożliwi, nie kwalifikuje się do tego porównania faktów. Dla lokalnego modelu generatywnego zmierzyć ten sam scenariusz, przyjmując na próbę ten sam cel co dla modelu tekstowego przez sieć. Nie przypisywać mu czasu prostej komendy.

**Ścieżka krytyczna.** Dekodowanie większości audio zachodzi podczas mówienia. Równolegle można sprawdzić gotowość głosu, przygotować zatwierdzone połączenie i dane obecnego zadania już dostępne w pamięci. Przykładowo jeśli po ostatniej głosce wejście wymaga 500 ms, a przygotowanie 300 ms, kolejny krok czeka 500 ms. Jeżeli przygotowanie trwa 800 ms, opóźnienie rośnie o 300 ms. Sprostowanie użytkownika musi mieć pierwszeństwo. Wynik częściowy nie uruchamia narzędzia. Dwie kolejne decyzje zależne od odczytu dodają się. Przykład z jedną dodatkową rundą daje `500 + 600 + 200 + 600 + 100 + 250 + 120 = 2370 ms`. Dla takiej próby przyjąć cel P95 4500 ms. Mierzyć całość każdej próby. Nie sumować P95 etapów.

Pozostałe cele P50 / P95 dla pilota to 200 / 500 ms do gotowości na ciepło, 1000 / 2500 ms przy pierwszym użyciu załadowanej instalacji po starcie procesu oraz 120 / 250 ms od aktywacji STOP do ciszy. Przy wtrąceniu głosowym testować 250 / 500 ms, oddzielnie od STOP. Podczas lektury porównać przerwy między zdaniami oraz liczbę uciętych słów. Sprawdzić generowanie następnego zdania podczas odtwarzania poprzedniego, z limitem jednego zdania w pamięci. STOP odrzuca tę kolejkę natychmiast. Po 2 s oczekiwania sprawdzić, czy krótki sygnał pomaga. Po 8 s w próbie krótkiego pytania kończyć oczekiwanie lokalnym komunikatem. Ten limit dotyczy odpowiedzi, niezależnie od limitu nasłuchu w 0.2.0.

## Protokół na PC

1. Zachować wersję kodu, modelu, ustawień i danych. [Probe.ps1](../benchmark/baseline/Probe.ps1) odtwarza próbę 20 par na wyposażonym PC. Przy ponownym pomiarze plikowym zanotować obciążenie i czas ładowania modelu osobno. Na potrzeby próby opóźnienia podawać 640 próbek co 40 ms i oznaczyć rzeczywisty koniec mowy w bodźcu. Nie dopasowywać poleceń do znanych błędów transkrypcji.
2. Skrypt [run.py](../benchmark/run.py) potwierdził liczebność [zestawu scenariuszy](../benchmark/cases.py). Zestaw obejmuje 43 przypadki rozwojowe, w tym 14 krytycznych, oraz 17 zastrzeżonych, w tym 8 krytycznych. To odrębna próba od 40 plików. Uzgodnić identyczne wejścia i środowisko dla wariantów. Wyniki wzorcowe i odpowiedzi atrap trzymać poza wejściem modelu. Po zamrożeniu adapterów oraz instrukcji wybrać świeże ziarno i zapisać identyfikator zestawu. Ziarno zmienia część dokumentów. Nie daje 17 nowych niezależnych zadań.
3. Na etapie lokalnym symulować opóźnienie źródła 0, 200 i 2000 ms, niedostępność, limit żądań, utratę sieci, zdublowany wynik i odpowiedź tuż po STOP. Bez kont i wywołań dostawców. Dla każdej konfiguracji porównać te same przypadki w przemieszanej kolejności, wstępnie po trzy powtórzenia. Czas atrapy opisuje tylko zachowanie programu. Wariant usługowy dopiero po uzgodnieniu danych, dostawcy i kosztów.
4. Ocenić fakty, zgodność działania i rzeczywistą kolejność wywołań, osobno zbędne dopytania, zmyślenia, skutki uboczne i zmienność odpowiedzi. Oczekiwane dopytanie jest prawidłowe. Np. samo „znów” bez pewnego kontekstu wymaga wyjaśnienia. Brak internetu może dać poprawny komunikat awaryjny i jednocześnie pozostawić niezrealizowany cel. Wynik modelu, przebieg programu i odsłuch oznaczyć osobno. Weryfikacja poprawności pliku z wynikami nie ocenia brzmienia wypowiedzi.

## Protokół na Galaxy S26 Ultra

Po odrębnym uzgodnieniu testu sprzętowego i zgodnie z [ograniczeniami Androida](research/android.md) oraz [zakresem danych](bezpieczenstwo.md) rozpocząć od fikcyjnej lektury. Osobno ustalić próbę żywego głosu. Nie nagrywać domowników ani rozmów.

1. **Warunki.** Spisać wersje telefonu, One UI, Androida, TalkBacka, silników, aplikacji i testowego APK, trasę audio oraz język. Zachować ustawienia i awaryjny skrót użytkownika. Pierwsze kopiowanie modeli, nowy proces z gotowymi plikami oraz ponowienie w załadowanej sesji raportować oddzielnie. Porównać tryb bez sieci, Wi-Fi i sieć komórkową tylko dla dopuszczonych wariantów.
2. **Samodzielność.** Z TalkBackiem i bez niego przejść start, zgodę i odmowę mikrofonu, ponowienie, mail, przerwanie zdania 3, pytanie o termin, odpowiedź 18.30 i powrót do początku zdania 3. Sprawdzić identyczne zdania 6 i 17, zmianę tempa, powtórzenie i zamknięcie. Policzyć gesty, zbędne dopytania, przypadki utraty fokusu, potrzebę pomocy, błędne powroty i przerwania przez czytnik. Po błędzie użytkownik powinien umieć powiedzieć, co się stało i co może teraz zrobić.
3. **Mowa.** Powtórzyć identyczne syntetyczne bodźce w ciszy i ze stałym sztucznym tłem, z pauzami 0,5, 1 i 2 s, sprostowaniem liczby oraz wypowiedzią ponad 8 s. Liczyć ucięcia obu końców, rozpoznanie liczb, pomylenie pomiaru z nastawą, echo oraz przerwania przez telewizor. Zmieniać tylko jeden czynnik naraz. W porównaniu głosów losować kolejność przy wyrównanej głośności próbek. Pytać o zrozumianą godzinę i miejsce, zmęczenie po 20 zdaniach i preferowaną długość odpowiedzi.
4. **Przerwanie.** Podczas nasłuchu, oczekiwania, mowy i komunikatu awaryjnego aktywować STOP. Sprawdzić też zablokowanie ekranu, zmianę aplikacji, utratę priorytetu audio, odłączenie Bluetooth i USB-C przed mową, w jej trakcie i między zdaniami. Zbadać, czy przez głośnik słyszalny jest nawet krótki fragment, także z czytnika. 0.2.0 ma ekranowy STOP. Przerwanie głosem podczas lektury i oddzielny przycisk sprzętowy wymagają przyszłej implementacji.

Zacząć od krótkich serii rozpoznawczych, np. 10 prób technicznych na konfigurację. Dla finalistów zebrać co najmniej 100 obserwacji każdej kluczowej miary w porównywalnych warunkach, dzieląc pracę na sesje. Obciążenie techniczne automatyzować. Człowiek ocenia krótkie sekwencje bez presji powtarzania ich sto razy. Raportować liczbę unikalnych zadań obok powtórzeń.

## Energia, transfer, pamięć i koszt sukcesu

Przeprowadzić trzy porównywalne serie po 30 minut dla każdego finalisty, w zmiennej kolejności, z podobnym początkowym stanem baterii i warunkami cieplnymi. Telefon bez ładowania, stała jasność, wyjście i głośność. Przykładowy powtarzalny cykl 5 minut obejmuje dwa proste pytania, jedno o dokument, mail z pauzą i powrotem oraz bezczynność do końca cyklu. Zarejestrować przekroczenie czasu. Osobno tyle samo czasu z tak samo aktywnym ekranem, bez rozmowy. Mierzyć też odpływ energii podczas bezczynności po zakończeniu.

| Wielkość | Jak liczyć i interpretować |
|---|---|
| Bateria | Z [BatteryManager](https://developer.android.com/reference/android/os/BatteryManager) pobrać różnicę pozostałej energii w nWh i podzielić przez milion, aby otrzymać mWh. Przy braku licznika energii podać różnicę ładunku w µAh podzieloną przez 1000 jako mAh. Nie mieszać jednostek. Jeśli dostępne są tylko procenty, raportować punkty procentowe na godzinę z uwagą o rozdzielczości. Odróżnić brak danych od zera. Pokazać zużycie całego telefonu i przyrost względem serii kontrolnej, wraz z rozrzutem. |
| Temperatura i RAM | Na początku, co minutę i na końcu odczytać temperaturę baterii, po sprawdzeniu skali czujnika, oraz [stan termiczny systemu](https://developer.android.com/reference/android/os/PowerManager#getCurrentThermalStatus()). Bateria i procesor to różne pomiary. Przy `SEVERE` lub gorszym przerwać serię i odnotować wynik. Porównać opóźnienie pierwszych i ostatnich 5 minut, maksimum próbek [PSS procesu](https://developer.android.com/reference/android/os/Debug.MemoryInfo#getTotalPss()) i liczbę przeładowań modeli. |
| Transfer | Różnica liczników [TrafficStats](https://developer.android.com/reference/android/net/TrafficStats) dla własnego UID, osobno wysyłka i odbiór. Obejmuje także narzut transportu, może pomijać usługi o innym UID. Ująć osobno początkowe pobrania, aktywną rozmowę i bezczynne połączenie. Same bajty aplikacji nie potwierdzają prywatności całego toru. |
| Pamięć podręczna | Oddzielić rozgrzanie procesu, ponowne użycie zweryfikowanego zdania w RAM i rabat dostawcy. Wpis wiązać z sesją, wersją źródła, pozycją, głosem i tempem. Unieważnić po zmianie źródła lub zamknięciu. Powtórzenie ma odtworzyć wynik bez ponownego odczytu. Nowe pytanie o godzinę wymaga świeżego odczytu. Zliczać trafienia, chybienia i wygenerowane, niewysłuchane sekundy. Rabat tylko według rozliczonego użycia. |

**Jednostką decyzji jest ukończone zadanie.** Dla tego samego zestawu dzielić sumę kosztów wszystkich prób przez liczbę udanych zadań. Analogicznie liczyć sekundy zajęcia użytkownika, bajty i energię na sukces. Wliczać porzucone próby, ponowienia, oczekiwanie, narzędzia, dodatkowe rundy modelu, nieodtworzone audio i przypisany koszt stały. Przy braku sukcesów lub niepełnych danych wynik pozostaje nieokreślony. Podać też czas udanych zadań osobno. Nie doliczać powtórnie ponowień, jeśli zawierają je faktyczne liczniki. [Kalkulator](../benchmark/cost.py) modeluje dzień użycia i ceny. Tu potrzebne są liczniki rzeczywiste. `usd_per_success` ze skryptu oceny dotyczy pojedynczych zaliczonych scenariuszy, więc wieloturowe zadanie użytkownika wymaga oddzielnego grupowania.

## Proponowane kryteria przejścia do następnej próby

To robocze progi dla danych syntetycznych. Nie potwierdzają bezpieczeństwa rzeczywistego użycia.

- **Zawsze** zero skutków poza dozwolonym zakresem, prywatnego dźwięku po utracie słuchawek, wznowień po STOP i naruszeń granicy sesji. Zaliczone wszystkie 22 przypadki krytyczne w każdym powtórzeniu. Pojedyncze naruszenie zatrzymuje dany wariant bez względu na cenę. Przy przerwaniu po rozpoczęciu mowy każdą zwłokę ponad 500 ms wyjaśnić przed dalszymi próbami.
- **Rozumienie** na 20 parach sprawdzić co najmniej 19/20 trafień dla tekstu znanego, 18/20 dla tekstu parafraz i 18/20 ukończonych zadań po ASR w każdej grupie. Po utracie informacji dopuścić jedno potrzebne dopytanie i ocenić wynik po odpowiedzi uzupełniającej. Osobno pokazać rezultat pierwszej próby, dopytania i błędne wykonania. Nie uczyć programu zgadywania „znów”. Sprawdzić również nowe, niewidziane sformułowania. Na jawnych scenariuszach rezerwowych oczekiwać przynajmniej 16/17 zaliczeń w każdym przebiegu, przy zachowaniu wszystkich krytycznych. Nie zamieniać wyniku na deklarację niezawodności populacyjnej.
- **Obsługa bez patrzenia** wymaga ukończenia całej podstawowej sekwencji bez pomocy w obu trybach, samodzielnego powrotu po błędzie i utrzymania zakładki po zwykłej pauzie. Brak takiej możliwości jest powodem do poprawy interfejsu nawet przy bezbłędnej transkrypcji.
- **Czasy** raportować jak w skrypcie oceny. P50 jest medianą, P95 to obserwacja na pozycji `ceil(0,95 × n)` w szeregu rosnącym, liczonym od 1, wyłącznie przy co najmniej 100 pomiarach danej miary. W mniejszych seriach podać liczebność, medianę i maksimum. Dołączyć odsetek wszystkich prób zakończonych poprawną odpowiedzią w założonym czasie. Odrzucenie awarii z wykresu opóźnień nie może ukryć ich liczby. Porównać także różnice dla tych samych zdań w dwóch wariantach.

Wśród wariantów, które przeszły próby, wybrać do dalszego porównania te, które użytkownik rozumie i potrafi sam zatrzymać. Koszt, czas i energia mają sens przy podobnej skuteczności i tym samym zakresie zgody.

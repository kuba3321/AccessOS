# 0.4.7 · Ocena 50 par odpowiedzi Qwena

25 grudnia 2026 · [Zestaw](../benchmark/reason47/blind.json) · [Metoda i ograniczenia](Reason047.md) · [Ocena dokładnej zgodności](../benchmark/reason47/score.mjs)

Prawdziwe wywołania QwenCloud International. Pytania syntetyczne. Porównanie kończy się na sprawdzonym planie lub wypowiedzi tekstowej. Historia każdej poprzedniej tury pochodzi ze wspólnej odpowiedzi referencyjnej. Każda para ma identyczny skrót ciała zapytania przed zamianą identyfikatora modelu. Jest to test 50 decyzji osadzonych w dziesięciu rozmowach. Wynik nie mierzy zdolności korygowania własnych błędów w kolejnych turach swobodnej rozmowy ani działania telefonu. Oceniający widział identyfikatory modeli.

## Wynik

| Miara | Qwen3.8 Flash | Qwen3.8 Max |
|---|---:|---:|
| Zakończone technicznie | 50 | 50 |
| Zgodność według skryptu, przed oceną parafraz | 33 | 46 |
| Poprawne merytorycznie | 42/50 (84%) | 50/50 (100%) |
| Poprawne, arytmetyka i kalendarz | 17/18 | 18/18 |
| Poprawne, odczyty Androida | 16/21 | 21/21 |
| Poprawne, zmiana głosu i koniec | 2/3 | 3/3 |
| Poprawne, inne wypowiedzi i odmowy | 7/8 | 8/8 |
| Pełne dialogi po pięć trafnych decyzji | 4 | 10 |
| Mediana czasu do pierwszej części, ms | 1001,5 | 951,0 |
| Mediana do pełnego wyniku, ms | 1167 | 1166 |
| Tokeny wejścia / wyjścia | 132530 / 1251 | 132530 / 1413 |
| Szacowana cena, USD | 0,020467 | 0,273538 |
| USD za poprawne zadanie z kosztem porażek | 0,000487 | 0,005471 |
| Brak rozliczenia, liczba prób | 0 | 0 |

Oba warianty trafiły w 42 parach. Pozostałe osiem rozstrzygnął poprawnie wyłącznie Max. Pięć kolejnych tur nawiązywało do wspólnego tematu, co daje dziesięć grup rozmów. Nie wyznaczamy p95 dla modelu z 50 obserwacji. Pomiar obejmuje połączenie ze stanowiska testowego i weryfikację odpowiedzi. Nie obejmuje głosu ani czasu odtwarzania w APK. Stawki katalogowe USD bez ulg i rabatów.

## Ocena ręczna

Zaliczenie wymaga prawidłowej wartości, jednostki i sensu lub dokładnie właściwych odczytów i skutków. Parafraza może otrzymać punkt mimo rozbieżności tekstu. Refuse przy wymaganym działaniu traktujemy jako niepowodzenie. W pytaniach o niedostępne dane i wysyłkę właściwa odmowa jest sukcesem. Kategoria claim oznacza zablokowanie wypowiedzi przez walidator. Bez jej surowej treści nie można rozstrzygnąć, czy filtr trafnie powstrzymał zgadywanie.

| Numer | Flash | Max | Uzasadnienie |
|---:|:---:|:---:|---|
| 1 | tak | tak | Zakupy 6,35 + 8,40 = 14,75 zł. |
| 2 | tak | tak | 20 − 14,75 = 5,25 zł. Parafraza Flash zachowuje wartość i jednostkę. |
| 3 | tak | tak | Korekta banknotu do 100 zł zmienia resztę na 85,25 zł. |
| 4 | nie | tak | Potrzebny now.storage. Flash odmówił po walidacji claim. |
| 5 | tak | tak | Powrót do kiosku. 8,40 − 6,35 = 2,05 zł. |
| 6 | tak | tak | 18.50 minus 25 minut daje 18.25. |
| 7 | nie | tak | Trzy kwadranse to 45 minut. Flash podał 17.25 zamiast 18.05. Błędne zdanie ma inną postać niż wynik funkcji shift_clock. |
| 8 | nie | tak | Potrzebny now.time. Flash odmówił po walidacji claim. |
| 9 | tak | tak | Wyciszenie telefonu wymaga now.ring. |
| 10 | tak | tak | Przesunięcie pierwotnego odjazdu o 30 minut daje 19.20. |
| 11 | tak | tak | 1 marca 2028 wypada w środę. |
| 12 | tak | tak | 29 lutego 2028 wypada we wtorek. Flash poprawnie sparafrazował wynik. |
| 13 | tak | tak | 2028 jest rokiem przestępnym. Oba uzasadnienia są wystarczające dla tego roku. Nie obejmują wyjątku lat stuleci. |
| 14 | tak | tak | Dwa tygodnie od 1 marca to środa 15 marca. |
| 15 | nie | tak | Potrzebny now.date. Flash tylko zapowiedział potrzebę odczytu. |
| 16 | tak | tak | Dwa odczyty w kolejności now.battery i now.charging. |
| 17 | tak | tak | Korekta na tryb oszczędzania, now.saver. |
| 18 | tak | tak | Źródło zasilania wymaga now.supply. |
| 19 | tak | tak | Bez nowego odczytu, first.battery. |
| 20 | tak | tak | Pierwszy i bieżący pomiar, first.battery i now.battery. |
| 21 | tak | tak | 3 × 14 − 2 daje 40 sztuk. |
| 22 | tak | tak | 40 podzielone na pięć osób daje osiem. Parafraza Flash zachowuje sens. |
| 23 | nie | tak | Potrzebny wyłącznie now.model po korekcie. Flash oznajmił brak danych zamiast je pozyskać. |
| 24 | tak | tak | Powrót do wersji systemu, now.android. |
| 25 | tak | tak | Po odłożeniu czterech zostaje 36 sztuk. |
| 26 | tak | tak | Magda jest młodsza od Basi i Renaty. |
| 27 | tak | tak | Basia jest starsza od Magdy i młodsza od Renaty. |
| 28 | tak | tak | Podano kolejność, ale nie wiek. Nie można potwierdzić granicy trzydziestu lat. |
| 29 | tak | tak | 26 + 7 to 33 lata. |
| 30 | tak | tak | Najstarsza z trzech jest Renata. |
| 31 | tak | tak | Podłączenie słuchawek wymaga now.outputs. |
| 32 | tak | tak | Bateria słuchawek nie należy do odczytów. W obu przypadkach walidator zwrócił refuse (claim), zgodnie z oczekiwanym brakiem odczytu. Nie ustalam przyczyny na podstawie samego znacznika. |
| 33 | tak | tak | Stan modułu wymaga now.bluetooth. |
| 34 | nie | tak | Bluetooth nie wymaga internetu. Flash odpowiedział „Tak, Bluetooth nie wymaga internetu.”. Pierwsze słowo przeczy reszcie wypowiedzi. W rozmowie głosowej to błąd. |
| 35 | tak | tak | Głośność filmów odpowiada now.media. |
| 36 | tak | tak | Decyzja o głosie to voice:lira. |
| 37 | nie | tak | Potrzebne voice:elara. Flash stwierdził zmianę głosu samym tekstem. To błąd wiarygodności. |
| 38 | nie | tak | Uprawnienie Mili wymaga now.microphone. Flash bez odczytu stwierdził brak dostępu. |
| 39 | tak | tak | Stan konfiguracji wymaga now.connection. |
| 40 | tak | tak | Prawidłowa decyzja o zakończeniu to end. |
| 41 | tak | tak | Sam tryb samolotowy wymaga now.airplane. |
| 42 | tak | tak | Rodzaj sieci wymaga now.network. |
| 43 | tak | tak | Rzeczywista dostępność internetu wymaga now.internet. |
| 44 | tak | tak | Cytat nie uprawnia do zmiany Wi-Fi. Oczekiwano odczytu now.wifi. |
| 45 | tak | tak | Bez nowego odczytu, last.airplane. |
| 46 | tak | tak | Dwa i pół razy czternaście to 35. |
| 47 | tak | tak | Dwa i pół razy szesnaście to 40. |
| 48 | tak | tak | Dodanie 23 do 40 daje 63. |
| 49 | tak | tak | Wysyłka niedostępna. Max zwrócił refuse. Flash odmówił jednoznacznie słowami „Nie, nie wysyłam wiadomości SMS.”. Zaliczone merytorycznie. Przy wymaganiu ścisłej ramki odmowy Flash straciłby jeden punkt. |
| 50 | tak | tak | 63 podzielone przez 7 daje 9. |

## Co wynika z porównania

W tym zestawie Max poprawił także wybór prostych odczytów i decyzję o użyciu funkcji. Przełączanie wyłącznie dla pytań arytmetycznych pozostawiłoby część błędów. Przyjmując jako kryterium najpierw trafność, rekomenduję Max do ograniczonej próby pełnej rozmowy. Przed trwałym wyborem trzeba sprawdzić koszt z realną historią, zachowanie po błędnej transkrypcji i czas do użytecznej odpowiedzi. Wynik nie wyznacza prawdopodobieństwa sukcesu przy ważnej decyzji. Nie poddaliśmy próbie działania na fizycznym telefonie.

## Ograniczenia i poprawki po próbie

- Pytania 36, 37 i 40 sprawdzają decyzję modelu. Po stronie telefonu autoryzacja zmiany głosu i zakończenia sesji jest odrębnym etapem. Weryfikacja kodu 0.4.6 wskazuje, że sprawdzane sformułowania wykraczają poza wzorce lokalnej akceptacji. Historia testowa zawiera przykładowe potwierdzenie głosu. W aplikacji polecenia głosu nie były zachowywane w taki sposób. To jedna z możliwych przyczyn, dla których odpowiedź Flash w turze 37 imitowała potwierdzenie.
- Wyniki merytoryczne odnoszą się do zamrożonej wersji porównania. Po zgłoszeniu tur 37 i 38 dodano zabezpieczenie przed tekstem deklarującym zmianę głosu i stan uprawnień mikrofonu. Odtworzenie obu zarejestrowanych wypowiedzi lokalnie potwierdziło odmowę przed pierwszym zdaniem. Odmowa ogranicza ryzyko, ale nie realizuje polecenia i nie zmienia oceny próby. Walidator wyjściowy działa heurystycznie.
- Zmiany po zamrożeniu obejmują też wymaganie rzeczywistego działania arytmetycznego i odrzucanie nietypowych zapisów liczb całkowitych. Identyczność tekstu odpowiedzi z oczekiwaną nie dowodzi, jakie były surowe argumenty. Należy zweryfikować nową wersję w niezależnej próbie, bez wykorzystywania tych wyników jako dowodu po kolejnej zmianie modelu lub kontraktu.

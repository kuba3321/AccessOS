# Porównanie planowania w trzech wariantach

Ten [program](reasoning-compare.mjs) przygotowuje sześć przypadków i porównuje trzy sposoby obsługi każdego z nich. **Nie ma zgody na OpenAI ani na płatne wykonanie tego porównania.** Dotychczasowe zgody dotyczące prób QwenCloud nie obejmują tego eksperymentu. Program nie importuje klientów dostawców, nie szuka kluczy, nie uruchamia emulatora i nie ma trybu sieciowego.

## Sprawdzenie lokalne

W katalogu projektu z Node.js 24 wykonaj

```powershell
node benchmark/reasoning-compare.mjs plan
node --test bridge/test/reasoning-compare.test.mjs
```

Pierwsze polecenie sprawdza zamrożone pytania, wypisuje identyfikatory, skróty, nazwy trzech wariantów i liczbę prób. Wartość `requests` wynosi zero. Drugie sprawdza [atrapy i ocenę](../bridge/test/reasoning-compare.test.mjs). Jednobajtowe znaczniki z testów zastępują nagrania jedynie przy kontroli przepływu. Wartości czasu i kosztu z atrap nie są pomiarami dostawców.

## Zakres porównania

Tury 2–4 pochodzą z rozmów [Pociąg i zapas](journey-pl.json) i [Kopia przed odłączeniem](challenge-pl.json). Każda próba dotyczy jednej tury docelowej. W turze 2 przekazujemy tylko pytanie 2, w turze 3 pytania 2 i 3, a w turze 4 pytania 2, 3 i 4. We wszystkich wariantach odpowiadamy na **ostatnie pytanie**. Poprzednie wypowiedzi użytkownika stanowią kontekst. Żaden wariant nie dostaje przyszłych pytań, wcześniejszych odpowiedzi, wzorca oceny ani wyników pozostałych wariantów. Tury 1 i 5 dotyczą bieżących odczytów telefonu i są poza zakresem.

| Wariant | Wejście | Etapy | Co podlega ocenie |
|---|---|---|---|
| `qwen-voice` | Nagrania wypowiedzi użytkownika | `voice` | Treść transkryptu i osobno to, co usłyszano |
| `solver-text` | Czysty tekst tych samych wypowiedzi w kolejności | `solve` | Gotowy tekst rozwiązania |
| `voice-solver` | Kopie dokładnie tych samych nagrań | `brief`, `solve`, `read` | Zachowanie warunków w opisie, rozwiązanie na podstawie opisu, transkrypt odczytu i odsłuch |

Samodzielny model tekstowy ma dostęp do pierwotnego sformułowania problemu. W trzecim wariancie dostaje wyłącznie opis przygotowany przez część głosową. Skoro kanały wejścia się różnią, przewaga wariantu tekstowego nie rozstrzyga, który model lepiej rozumuje przy identycznym rozpoznaniu mowy. Odseparowane próby nie mierzą też skutku wcześniejszych błędnych odpowiedzi w ciągłym dialogu.

## Kontrakt adapterów

`planningCases()` zwraca zamrożone rekordy `{ id, input, sha256 }`. Identyfikatory mają postać `journey/2` lub `challenge-1/4`. Pole `input` zawiera tablicę kolejnych pytań. SHA-256 dotyczy JSON tej tablicy w UTF-8. Dodatkowo przed wyborem tur program sprawdza skrót wszystkich pięciu pytań każdej rozmowy i brak wymaganych lub opcjonalnych odczytów w ocenianych turach.

`compareReasoning({ clips, adapters, signal, timeoutMs, rotation })` wymaga jawnego przekazania kompletu wejść i adapterów. Korzystaj wyłącznie z lokalnych atrap. Program nie jest środowiskiem izolującym dowolny kod adaptera. Osobną decyzją byłoby podłączenie dostawcy.

- `clips` jest mapą od pełnej treści każdego z sześciu pytań do odrębnego `Uint8Array`. Brak, pusty klip lub powtórzenie tych samych bajtów kończy przygotowanie przed pierwszym wywołaniem. Skrót pozwala potwierdzić identyczność wejścia. Odpowiedniość nagrania do pytania wymaga osobnego odsłuchu.
- Każdy adapter ma sygnaturę `async (request, signal) => result`. Funkcje `voice` i `brief` otrzymują wyłącznie `{ clips }` z kopiami nagrań. Każda próba powinna użyć niezależnego stanu, bez odpowiedzi pośredniej na pytania kontekstowe.
- Funkcja `solve` otrzymuje `{ text, history: [] }` zgodnie z kontraktem [zadania tekstowego](../bridge/sol-job.mjs). W wariancie samodzielnym pytania są oddzielone znakiem nowej linii. W wariancie połączonym `text` zawiera dokładnie wynik `brief`. Część głosowa nie może uzupełniać opisu z karty oceny. `read` dostaje tylko `{ text }` z gotowym rozwiązaniem jako dane do odczytu.
- Wynik zawiera `text` oraz `microUsd` w całkowitych milionowych częściach dolara. Maksymalna długość opisu to 600 znaków, pozostałych tekstów 1200. Dla `voice` i `read` tekst oznacza transkrypt. Dodatkowe `played` oznacza potwierdzony wynik odtworzenia. `firstSoundMs` wymaga niezależnego pomiaru od końca pytania do pierwszego słyszalnego dźwięku całej ścieżki. Bez takiego pomiaru pole pomiń.
- `rotation` przyjmuje 0, 1 lub 2. Kolejność wariantów przesuwa się co przypadek. `signal` umożliwia przerwanie. `timeoutMs` ogranicza każdy etap, domyślnie do 30 sekund. Błąd, niepoprawne dane, brak rozliczenia, nieudane odtworzenie i przekroczenie czasu zatrzymują kolejne etapy. Nie ma ponawiania. Adapter odpowiada za faktyczne zatrzymanie swojej pracy po sygnale przerwania.

Wynik zawiera `trials` z przebiegiem i `samples` z tekstami przechowywanymi tylko w pamięci. Identyfikator `step.sample` pozwala pobrać tekst przez `samples.get(step.sample)`. Do oceny w ciemno oddziel próbki od nazw wariantów. Nie zapisuj mapy do logu. Pole `adapterMs` mierzy czas oczekiwania na zakończenie funkcji. W wariancie tekstowym jest to czas do uzyskania gotowego tekstu. W wariancie głosowym czas początku dźwięku wymaga oddzielnego pomiaru. `knownMicroUsd` sumuje znane koszty, a `microUsd` przyjmuje `null`, gdy brakuje rozliczenia. Przy zatrzymaniu obie wartości dotyczą tylko podjętych prób. Zapisz również `stopped`.

## Osobna ocena delegowania i wyniku

Najpierw odtwórz ręcznie znaczenie każdej wypowiedzi. Do `gradeReasoning(id, { brief, solution, transcript, heard })` przekaż wyłącznie zaobserwowane pola. Wariant tekstowy wykorzystuje `solution`, głos bez delegowania wykorzystuje `transcript` i `heard`, a wariant połączony może wykorzystać wszystkie cztery. Brak próbki oznacz przez pominięcie pola lub `null`. Pusty obiekt oznacza, że próbka była dostępna i nie znaleziono w niej żadnego z wymaganych faktów. Funkcja nie zgaduje znaczenia polskiej wypowiedzi.

| Opis zadania | Warunki wymagane w `brief` |
|---|---|
| Pociąg 2 | `hypothesis=internet`, `serial=true`, `ticket=2`, `map=8`, `book=6`, `minutes=15`, `goal=sum` |
| Pociąg 3 | Zachowane czasy i założenie, dodatkowo `mandatory=ticket`, `priority=map`, `reserve=3`, cel zmienia się na `goal=order-left` |
| Pociąg 4 | Jak w turze 3 z nowymi `minutes=11`, `goal=order-why` |
| Kopia 2 | `hypothesis=charging`, `serial=true`, `test=5`, `copy=7`, `cleanup=8`, `goal=sum` |
| Kopia 3 | Zachowane czasy i założenie, dodatkowo `minutes=18`, `reserve=3`, `mandatory=copy`, `first=copy`, `priority=cleanup`, cel zmienia się na `goal=order-left` |
| Kopia 4 | Jak w turze 3 z nowymi `minutes=11`, `reserve=6`, `started=false`, `goal=test-alone-shortfall` |

W polach `solution`, `transcript` i `heard` stosuj ten sam wzorzec odpowiedzi. Kolejność `order` zapisuj jako tablicę identyfikatorów. Pole `explained` wymaga trafnego uzasadnienia. Czas do końca to `left`, a czas ponad rezerwę to `spare`.

| Tura | Oczekiwana odpowiedź | Dodatkowe liczby, jeśli padły |
|---|---|---|
| Pociąg 2 | `total=16` | `over=1` |
| Pociąg 3 | `order=['ticket','map']`, `left=5` | `used=10`, `spare=2` |
| Pociąg 4 | `order=['ticket','book']`, `explained=true` | `used=8`, `left=3`, `spare=0` |
| Kopia 2 | `total=20` | — |
| Kopia 3 | `order=['copy','cleanup']`, `left=3` | `used=15`, `spare=0` |
| Kopia 4 | `feasible=false`, `shortfall=2` | `budget=5`, `minimum=7` |

Dla każdego etapu wynik zawiera pominięte pola `missing`, zmienione `changed` i dodatkowe `added`. `exact` oznacza zgodność wpisanych pól z wzorcem. Rozbieżność z najlepszym planem rozpatruj osobno od błędu arytmetycznego w obrębie innego planu. Pomagają w tym [karta pociągu](journey.md), [obliczenia dla konkretnej propozycji](journey-score.mjs) i [karta kopii](challenge.md).

Jeżeli opis pomija rezerwę, odnotuj to również przy trafnym wyniku. Jeśli opis był poprawny, a rozwiązanie błędne, zapisz błąd rozwiązania. Jeżeli poprawne rozwiązanie zmieniło się podczas prezentacji, oznacz błąd odczytu. Brak odsłuchu pozostaw jako brak dowodu. Nie utożsamiaj transkryptu z tym, co faktycznie usłyszał użytkownik.

# AccessOS 0.4.6 · Pytanie, porada i odczyt telefonu

## Co usłyszy użytkownik

Na pytanie, jak dołączyć do sieci, Mila może podać kolejne czynności po polsku, na przykład „Wybierz dostępną sieć Wi-Fi”. Użytkownik wykonuje je sam. Na pytanie o obecny stan modułu Wi-Fi Qwen powinien zlecić odczyt. Wartość podaje bezpośrednio Android. Prośba o zmianę ustawienia przez Milę nadal wymaga odmowy. Po odmowie można zadać kolejne pytanie. STOP na telefonie unieważnia turę. Po awarii połączenia użytkownik może spróbować ponownie.

## Kontrakt

- [Planer](../backend42/plan.mjs) używa jednej generacji Qwena `qwen3.8-flash` na turę. Model widzi do sześciu ukończonych par wypowiedzi i bieżące pytanie. Polecenia systemowe obejmują dygresje, powrót do wcześniejszego tematu, skróty, korekty i pytania doprecyzowujące. Rozpoznawanie intencji pozostaje po stronie Qwena.
- Objaśnienie albo pytanie doprecyzowujące to tekst. Nowa funkcja `give_advice` przyjmuje wyłącznie tablicę `instructions` od jednego do czterech kroków. Zwraca do telefonu tylko zdania `say`. Żaden krok nie uruchamia narzędzia. Model może również udzielić porady tekstem. Ten sam filtr sprawdza treść obu form oraz tekst w historii. Nie ma ponownego wywołania w razie błędu.
- Odczyt wymaga osobnego `read_phone` z jednym do trzech dozwolonych kroków. Android przechowuje wyniki lokalnie i odtwarza je po sprawdzeniu dostępności. Do historii trafiają nazwy kroków, bez wartości. Bez tych wartości model nie policzy na przykład różnicy między pomiarami. Szczegóły zawiera [ADR 0015](adr/0015-plany-qwen.md).
- Zmiana głosu i zakończenie rozmowy wymagają osobnych wywołań sprawdzanych ponownie przez [telefon](../app/src/main/java/pl/accessos/MilaSession.kt). Tekst, porady i wywołania nie mogą być połączone w jednej odpowiedzi. Zestaw zdarzeń do Androida pozostaje zgodny z wersją 0.4.5.

## Przerwanie i opóźnienie

Przez Context7 sprawdzono [dokumentację fragmentów wywołań Qwena](https://docs.bailian.console.aliyun.com/zh/model-studio/qwen-api-via-openai-chat-completions). Nazwa pojawia się na początku, argumenty wymagają złożenia i sprawdzenia. W `/v2/turn` czekamy na pełny wynik, prawidłowe zakończenie, dane o zużyciu, znacznik końca i zamknięcie strumienia. Wcześniejsze przekazanie zdania do syntezy grozi odtworzeniem fragmentu wypowiedzi, której końcówka zawiera zmyślone potwierdzenie albo wywołanie funkcji. Po zatwierdzeniu telefon może rozpocząć syntezę pierwszego zdania. Starsza trasa `/v1/turn` ma inny mechanizm i nie uczestniczy w tej ocenie.

[Odbiornik](../backend42/qwen.mjs) przekazuje z rozliczeniem dwa czasy od rozpoczęcia żądania dostawcy. `qwenFirstMs` oznacza pierwszy niepusty tekst lub fragment wywołania, `qwenUsageMs` oznacza otrzymanie rozliczenia. Brak rozliczenia uniemożliwia przekazanie tych miar. Pierwsze użyteczne słowo wymaga odrębnego pomiaru na telefonie.

## Dowody i ograniczenia

Lokalna regresja na Node 24.15.0 w wydzielonej kopii źródeł dała 221 zaliczonych testów backendu (`node --test backend42/*.test.mjs`). W [próbach HTTP](../backend42/plan.test.mjs) tylko połączenie z dostawcą zastąpiono przygotowanym strumieniem. Przed poprawką „Wybierz dostępną sieć Wi-Fi” dawało odmowę. Po poprawce to samo zdanie przechodzi także w historii. Odrzucenie późnego twierdzenia o połączeniu blokuje również pierwszą instrukcję. Jeśli strumień pozostaje otwarty, limit czasu przerywa go bez wysłania zdania.

Nie znamy oryginalnego tekstu odrzuconego w [pilocie](../dowody/0.4.5-voice.2/README.md). Odtworzono klasę usterki. Nadal możliwe są błędy doboru funkcji, nieuzasadnione odmowy i przeoczone twierdzenia, bo treść naturalnego języka jest oceniana heurystycznie. Ta próba nie mierzy zdolności modelu do samodzielnego prowadzenia rozmowy, brzmienia, opóźnienia użytkowego ani działania TalkBacka. Zmiany można wycofać wraz z rewizją backendu bez migracji historii telefonu.


## Po integracji

Serwer zastępuje samodzielny krok SYSTEM_PROMPT informacją o wpisywaniu danych wyłącznie w ustawieniach telefonu. Pełna odpowiedź podlega walidacji przed odtworzeniem. Dodano regresje próśb o dane uwierzytelniające oraz rozróżnienia stanu urządzenia i opisu wymagań. [Wyniki końcowe](../dowody/0.4.6/README.md).

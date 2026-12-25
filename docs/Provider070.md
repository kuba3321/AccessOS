# Wymienne adaptery modeli w AccessOS 0.7.0

## Co zmienia się dla użytkownika

Osoba niewidoma nadal określa cel po polsku i słyszy odpowiedź Mili albo wynik zweryfikowany przez telefon. Adapter przekazuje propozycję do walidatora [planu](../backend42/plan.mjs). Sam nie wykonuje gestów ani odczytów. Przy błędzie telefon odzyskuje sterowanie i może zakomunikować brak wyniku. Ponowienie wymaga osobnego działania użytkownika. Lokalny STOP unieważnia zadanie, a serwer anuluje oczekiwanie na odpowiedź. Gesty i fokus pozostają bez zmian. [Negocjacja rozszerzeń 70](Uruchomienie070.md) zachowuje działanie poprzedniego protokołu.

## Granice wymiany

- [Rejestr](../backend42/providers.mjs) tworzy dwa niezależne profile `fast` i opcjonalny `advanced`. Jedynie domyślny Fast może odziedziczyć `QWEN_API_KEY`. Pozostaje nim Qwen3.8 Flash w dotychczasowym regionie i z dotychczasowymi ustawieniami. Advanced domyślnie pozostaje wyłączony.
- [Transport](../backend42/adapter70.mjs) sprawdza ofertę narzędzi, obsługę obrazu, odpowiedzi ze schematem, limit kontekstu i koszt. `provider.supports(body)` przeprowadza lokalną kontrolę bez połączenia. Kontrola powtarza się przed wysyłką. Brak możliwości kończy wywołanie bez usuwania zdjęcia, narzędzi lub schematu.
- Wbudowane kodeki `qwen` i `compatible` obsługują strumień SSE. Drugi pomija parametr `enable_thinking`. [Wejście dla starszych klientów](../backend42/qwen.mjs) zachowuje `qwenChunks` jako alias `modelChunks`. Żądanie starszego protokołu przygotowuje `turnPayload`.
- Kodek wskazuje wyłącznie zaufany kod serwera przez `providers(env, registry)`. Dodatkowy wpis rejestru ma ustaloną ścieżkę `path`, metodę `auth` (`bearer` lub `x-api-key`), flagi `tools`, `vision`, `structured`, `streaming` oraz dwie synchroniczne funkcje opisane niżej. Kodek nie dostaje klucza ani adresu. Wpis rejestru nie może zastąpić wbudowanego kodeka. Rejestr produkcyjny nie zawiera adaptera testowego.

| Funkcja | Kontrakt |
| --- | --- |
| `encode(request)` | Zwraca dane do serializacji JSON. Otrzymuje `model`, `temperature`, `maxOutput`, `messages`, `tools`, `toolChoice` i ewentualny `schema`. Wiadomość zawiera `role`, `content` oraz opcjonalne `call`, `responseTo` lub `jpeg`. W obrazie pozostaje sam ładunek base64. Deklaracje funkcji zawierają nazwy, opisy i schematy argumentów. |
| `decode(packet)` | Zwraca tekst `text` lub jedno wywołanie `call` z polami `id`, `name`, `arguments`. Argumenty pozostają surowym tekstem JSON dla walidatora duplikatów. Zakończenie `finish` ma wartość `text` albo `tool`. Zużycie `usage` obejmuje całkowite `input`, `output` i ich sumę `total`. |

Pojedynczy dokument JSON zawiera wynik, zakończenie i zużycie. SSE może przekazywać kolejne fragmenty argumentów jednego wywołania. Po zakończeniu wymaga osobnego pakietu zużycia, znacznika `[DONE]` i końca strumienia. Limit odpowiedzi wynosi 512 KiB, a linii SSE 16 384 jednostki tekstu. Serwer odrzuca złą postać, funkcję spoza bieżącej oferty oraz niespójny rachunek. Anulowanie zatrzymuje odczyt także po ostatniej ramce. Diagnostyka używa zamkniętego zestawu etapów, bez treści żądań, odpowiedzi i kluczy. Transport nie ponawia wywołania.

## Konfiguracja i koszt

Prefiks każdej zmiennej to `FAST_` albo `ADVANCED_`. Poza domyślnym Fast wymagane są odrębne `MODEL`, `API_KEY`, `ENDPOINT`, `APPROVED_ORIGIN`, `INPUT_NANO` i `OUTPUT_NANO`. Nazwę kodeka wybiera `PROVIDER`, domyślnie `qwen`. Wymagany jest HTTPS z dokładną zgodnością zatwierdzonego źródła i ścieżki kodeka, bez przekierowań, danych logowania w adresie, parametrów i fragmentu. Wbudowane profile wymagają ścieżki kończącej się na `/chat/completions`. Zmiana odbiorcy lub zakresu wysyłanych danych wymaga osobnej zgody.

- `TOOLS`, `STRUCTURED` i `VISION` dopuszczają wartości `true` lub `false` w granicach możliwości kodeka. Dla każdego profilu poza domyślnym Fast obraz wymaga jawnego włączenia. Zgody, kontrola okna i ograniczenia [obrazu na telefonie](Vision063.md) nadal obowiązują.
- `MAX_INPUT` ogranicza wejście do 32 768 tokenów, `MAX_OUTPUT` do 96–384, `CONTEXT` obejmuje oba kierunki. Wbudowane profile zachowują dodatkowy margines rozliczenia dziesięciu tokenów wyjścia. `TEMPERATURE_PERCENT` działa w przedziale 0–100. Żądania z temperaturą zero zachowują zero.
- Przed wysyłką jeden bajt UTF-8 opisu żądania zajmuje jedną jednostkę szacowanego wejścia. Jeden JPEG zamiast długości jego base64 zajmuje 4096 jednostek. To lokalny szacunek. Nie gwarantuje zgodności z tokenizatorem ani wyceną obrazu u dostawcy. Może odrzucić rozbudowaną obserwację. Inny cennik lub sposób rozliczeń wymaga ponownego sprawdzenia przed użyciem.
- `provider.reserve` to górna granica **akceptowanego** kosztu w nanodolarach przy skonfigurowanych stawkach za token. Jest sumą maksymalnych kosztów wejścia i wyjścia. Serwer przyjmuje wyłącznie pełne, zgodne z limitami rozliczenie. Brak poprawnego rachunku pozostawia rezerwację w [liczniku](../backend42/ledger.mjs).

## Włączenie profilu i granica zgody

W serwerze rejestr trafia do `settings(env, registry)`. Samo zdefiniowanie profilu Advanced nie włącza wywołań. Potrzeba jeszcze `ADVANCED_ENABLED=true`, kompletnego profilu z `ADVANCED_MODEL` i trwałego licznika `USAGE_BUCKET`. Model lub punkt końcowy musi różnić się od Fast. Automatyczna eskalacja wymaga zgodności rodzaju adaptera i źródła HTTPS. Poza domyślnym odbiorcą Qwen w Singapurze wymagane są `AI_RECIPIENT`, `AI_REGION`, rozliczanie i nowe parowanie. Klient użyje wtedy chronionej ścieżki `/v2/agent`. Rozszerzenie nie zmienia odbiorcy dźwięku.

## Dowód lokalny i powrót

[Testy adaptera](../backend42/provider70.test.mjs) korzysta z syntetycznych danych i przechwyconego transportu. Adapter o innym formacie używa pojedynczego JSON, własnego nagłówka i innych nazw pól. Plan zachowuje powiązanie z wcześniejszym odczytem i zwraca prawidłowe zdarzenie dla telefonu. Testy obejmują też odmowę przed wysyłką, błędną konfigurację, STOP, niepełny rachunek i funkcję spoza oferty. Powtórzenie lokalne przez `node --test backend42/provider70.test.mjs`.

Środowisko testowe korzysta z Node.js 24.15.0. Sprawdzono dokumentację [anulowania odczytu](https://nodejs.org/docs/latest-v24.x/api/webstreams.html), [AbortSignal](https://nodejs.org/docs/latest-v24.x/api/globals.html) i [URL.parse](https://nodejs.org/docs/latest-v24.x/api/url.html). Bez uruchamiania usług AI, sprawdzania cen, próby na telefonie, TalkBacka ani wdrożenia. Powrót do pojedynczego profilu wymaga wyłączenia Advanced i przywrócenia zatwierdzonej konfiguracji Fast. Nie usuwać danych licznika ani nierozliczonych rezerwacji.

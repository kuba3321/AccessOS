# Mila 0.4.5 · rozmowa i plan odczytów

Osoba niewidoma może zapytać o kilka spraw po polsku, poprawić pytanie i wrócić do wcześniejszego pomiaru w tej samej rozmowie. Na przykład po „Ile mam baterii i czy się ładuje?” telefon ma powiedzieć procent i stan ładowania. Przy „A ile było na początku?” ma podać pierwszy odtworzony wynik. Jeśli go brakuje, ma o tym powiedzieć. Bieżący pomiar nie zastępuje brakującego.

STOP na telefonie ma natychmiast unieważnić turę i zatrzymać odtwarzanie. Po błędzie użytkownik powinien usłyszeć, czy ponowić pytanie, sprawdzić konfigurację czy wybrać rozmowę bez internetu. Serwer nigdy sam nie ponawia wywołania. Próby serwera opisane tutaj nie sprawdzają działania przycisku, głosu, fokusu ani gestów TalkBacka.

## Granica urządzenia

[Serwer](../backend42/server.mjs) przyjmuje autoryzowany POST `/v2/turn` z takim samym obiektem jak [wersja pierwsza](Backend042.md). Pytanie ma do 500 znaków, historia do sześciu par pytanie–odpowiedź, każda odpowiedź do 900 znaków. Obowiązuje limit 65 536 bajtów UTF-8. Lista głosów po przecięciu z katalogiem serwera musi być niepusta. W starszej wersji pozostają osobne trasy `/v1/turn`, `/v1/voices` i `/v1/speech`.

Przykład kolejnej tury po odtworzeniu obu wyników

```json
{
  "text": "A ile było na początku?",
  "history": [
    {
      "user": "Ile mam baterii i czy się ładuje?",
      "answer": "[plan:now.battery,now.charging]"
    }
  ],
  "voices": ["local"]
}
```

Przykładowa odpowiedź NDJSON, po jednej ramce w wierszu

```jsonl
{"type":"plan","steps":"first.battery"}
{"type":"done"}
```

| Decyzja | Znaczenie |
|---|---|
| `plan` z `steps` | Od jednego do trzech różnych kroków w zadanej kolejności, oddzielonych przecinkiem bez spacji. Ten sam pomiar z różnymi oznaczeniami czasu jest dozwolony. |
| `say` z `text` | Rozmowa, objaśnienie lub pytanie doprecyzowujące. Od jednego do czterech fragmentów, po maksymalnie 450 znaków. |
| `voice` z `id` | Propozycja dostępnego głosu, dodatkowo sprawdzana na telefonie. |
| `end` lub `refuse` | Propozycja zakończenia rozmowy lub odmowa. Telefon sprawdza polecenie zakończenia i sam wypowiada komunikat odmowy. |

Każda poprawna tura kończy się `done`. Nie wolno łączyć tekstu z planem lub inną decyzją. `now` oznacza świeży odczyt, `first` pierwszy odtworzony wynik, `last` ostatni. Przy porównaniu telefon bierze wcześniejsze wartości sprzed bieżącej tury. Dozwolone nazwy to

- `battery`, `charging`, `supply`, `saver`, `storage`, `model`, `android`, `date`, `time`,
- `wifi`, `network`, `internet`, `airplane`, `bluetooth`,
- `ring`, `media`, `outputs`, `microphone`, `connection`.

Odczyty wykonuje telefon po otrzymaniu kompletnego planu. Ich wartości pozostają w pamięci rozmowy na urządzeniu, do lokalnego odtworzenia. Do modelu wracają **tekst pytania oraz nazwy kroków** po zakończonym odtworzeniu, również dla diagnostyki. To rozszerzenie metadanych względem 0.4.4. Wymaga objęcia bieżącą zgodą przed uruchomieniem z danymi użytkownika. Sam tekst pytania może zawierać prywatne dane lub wartości wypowiedziane przez użytkownika. W rozmowie ogólnej w historii mieści się też tekst odpowiedzi. Serwer nie utrzymuje odrębnej historii sesji.

## Jak działa wywołanie

[Adapter](../backend42/plan.mjs) wysyła jedną turę do [qwen3.8-flash](https://docs.qwencloud.com/models/qwen3-8-flash). Model dostaje całą ostatnią wypowiedź z korektami i wybraną historię. Sam rozstrzyga, czy odpowiedzieć, dopytać, czy wywołać funkcję. Wersja druga pomija reguły rozpoznawania pytań z wersji pierwszej. Telefon nie odsyła wyników pomiaru do modelu.

Dla każdego prawidłowego znacznika `[plan:…]` w historii adapter odtwarza poprzednią propozycję jako `assistant.tool_calls` z nazwą `read_phone` i tablicą kroków. Dodaje wiadomość `tool` z pasującym `tool_call_id` oraz informacją, że telefon odczytał wynik użytkownikowi. Te identyfikatory służą wyłącznie powiązaniu wiadomości w obrębie jednego żądania. Model nie dostaje znacznika w roli przykładowej wypowiedzi asystenta. Nie wykonujemy ponownie historycznych odczytów.

W [Chat Completions](https://docs.qwencloud.com/api-reference/chat/openai-chat) ustawiamy `tool_choice: "auto"`, `parallel_tool_calls: false`, `enable_thinking: false` i `max_completion_tokens: 384`. QwenCloud [nie gwarantuje wywołania funkcji przy required](https://docs.qwencloud.com/developer-guides/tool-calling/function-calling). Rozmowa może być zwykłym tekstem. Serwer odrzuca wiele wywołań, mieszanie tekstu z funkcją i obce argumenty. Dostępne są cztery funkcje

- `read_phone` z tablicą `steps`, zamienianą po walidacji na pojedynczą ramkę planu,
- `choose_voice` z identyfikatorem `id` należącym do dostępnej listy,
- `end_conversation` i `refuse` z pustym obiektem argumentów.

Instrukcja modelu rozróżnia polecenia, cytaty i historię. Funkcje nie udostępniają zmian ustawień Androida, wysyłania, kont, płatności, narzędzi sieciowych ani dowolnego kodu. Kontrola tekstu odpowiedzi i historii wykrywa część zmyślonych potwierdzeń oraz odczytów. Może odrzucić poprawne wyjaśnienie lub przepuścić błędne zdanie. Poprawny składniowo plan może nadal być nietrafny, również po wstrzyknięciu polecenia. Sprawdzaj sens pytania, kolejność i faktyczne odtworzenie na telefonie.

Model ma mówić jednym lub dwoma krótkimi zdaniami. Zwykłe odstępy, tabulatory i końce wierszy w odpowiedzi modelu zamieniamy na pojedyncze spacje przed podziałem na fragmenty. Dla poprawnie zakończonego strumienia wadliwy tekst, w tym tekstowa imitacja funkcji, powoduje odmowę bez przerwania rozmowy. W metrykach `format` oznacza taką odmowę, `claim` podejrzane twierdzenie, a `model` odmowę wybraną przez model. Żadna z tych kategorii nie zapisuje treści.

[Wspólny odbiornik SSE](../backend42/qwen.mjs) ogranicza odpowiedź do 512 KiB. Adapter v2 scala fragmenty argumentów i czeka na powód zakończenia zgodny z typem wyniku, rozliczenie, `[DONE]` i koniec strumienia HTTP. Dopiero wtedy wydaje wynik. Zmniejsza to ryzyko odczytu po urwanej generacji, ale opóźnia pierwsze zdanie. Brak rozliczenia, dodatkowe dane po zakończeniu strumienia lub wadliwe wywołanie funkcji powodują HTTP 502. Limit czasu serwera wynosi 20 sekund. Po jego przekroczeniu serwer przerywa strumień i zwraca 504, jeżeli może jeszcze wysłać nagłówek. Gdy serwer wykryje rozłączenie telefonu, anuluje pracę. Nie oznacza to cofnięcia kosztu. Wpływ pośredników sieciowych wymaga osobnego pomiaru.

## Region, koszt i wycofanie

Adres to `https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1/chat/completions`. [Singapur przyjmuje żądania i jest regionem zapisu](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information). W International obliczenia mogą odbywać się także poza Singapurem, z wyłączeniem Chin kontynentalnych. Ten sam adres obsługuje Global. Sprawdź zakres rzeczywistego klucza po stronie dostawcy. [QwenCloud opisuje automatyczną moderację](https://docs.qwencloud.com/developer-guides/security-compliance/data-security) i [14 dni przechowywania metadanych rozliczanych wywołań](https://docs.qwencloud.com/developer-guides/security-compliance/audit-logs). Wskazane logi nie obejmują treści, nagłówków ani odpowiedzi. Dokumenty te nie potwierdzają zerowej retencji treści w całej usłudze.

[Stawka katalogowa International](https://docs.qwencloud.com/developer-guides/getting-started/model-prices) wynosi 0,15 USD za milion tokenów wejścia i 0,47 USD za milion wyjścia. Koszt uwzględnia instrukcję, definicje funkcji i historię w każdej turze. Przykładowe 1000 tokenów wejścia i 100 wyjścia daje 0,000197 USD za model. To ilustracja, bez uwzględnienia infrastruktury, głosu, zniżek, darmowej puli czy podatków. Brak rozliczenia w odpowiedzi nie oznacza zerowego kosztu.

Obie wersje rozmowy dzielą jeden limit `MAX_TURNS`, jedną aktywną turę i pułap 12 rozpoczętych tur na minutę. Liczniki działają w jednym procesie i odnawiają się po restarcie. Również nieudana rozpoczęta próba zużywa przydział. Statystyki czasu do pierwszego pakietu są oddzielne dla `turn`, `plan` i `speech`. Nie mierzą pierwszego dźwięku.

Tryb kontroli `MAX_TURNS=0`, `MAX_SPEECH_CHARS=0` działa bez kluczy dostawców. Obie trasy rozmowy zwracają wtedy 403 po uwierzytelnieniu. Aby wycofać uruchomioną usługę, najpierw ogranicz dostęp, przywróć tryb kontroli bez kluczy i sprawdź brak dostępu do starych rewizji według [procedury](Backend042.md#odwołanie-i-wycofanie). Po stronie telefonu wybierz rozmowę bez internetu. Starsza usługa z samym v1 wymaga zgodnego klienta. Klient v2 nie powinien automatycznie ponawiać żądania w v1.

Względem 0.4.4 [Dockerfile](../backend42/Dockerfile) oraz [lista wysyłki](../backend42/.gcloudignore) i [lista obrazu](../backend42/.dockerignore) uwzględniają dodatkowy moduł `plan.mjs`. Atrapę, testy i narzędzia operatora pozostaw poza obrazem.

## Powtórzenie bez kosztu dostawcy

W katalogu projektu uruchom `node --test backend42/*.test.mjs`. [Testy funkcji](../backend42/plan.test.mjs) używają rzeczywistego lokalnego HTTP i podmieniają wyłącznie odpowiedzi dostawcy. Sprawdzają m.in. argumenty rozbite na fragmenty, korektę, historię doprecyzowania, fałszywe potwierdzenie, wiele funkcji, brak końca strumienia, koszt i anulowanie. [Testy serwera](../backend42/server.test.mjs) sprawdzają dostęp, wspólny limit v1 i v2 oraz przerwanie podczas oczekiwania. To nie jest pomiar trafności modelu ani odbiór urządzenia.

Do sprawdzenia klienta w izolowanym QA użyj [atrapy](../backend42/stub.mjs) uruchamianej przez `node backend42/stub.mjs 8042` wyłącznie na pętli zwrotnej. Zakończ ją Ctrl+C. [Próby atrapy](../backend42/stub.test.mjs) obejmują pytania o baterię z ładowaniem, powrót do początku, pytanie o połączenie z doprecyzowaniem „O internet”, ładowarkę i Wi-Fi. „Wolna próba” opóźnia odpowiedź, a „Przerwij połączenie” urywa ją po pierwszej ramce tekstowej. Są to umówione odpowiedzi do ćwiczenia transportu.

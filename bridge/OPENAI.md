# Adapter Responses API w pilocie AccessOS

Stan na 23 grudnia 2026 r. [Adapter](openai.mjs) i [testy](test/openai.test.mjs) działają na Node.js 24 bez zewnętrznych pakietów. Sprawdzono lokalne odpowiedzi atrapy. Nie wykonano zapytania do OpenAI ani testu kwalifikacji konta. Model domyślny jest kandydatem technicznym. Uruchomienie usługi i przekazanie nawet fikcyjnych danych wymaga odrębnej decyzji właściciela.

Test bez klucza, ADB i połączenia z API, z katalogu projektu

```powershell
node --test bridge/test/openai.test.mjs
```

## Co otrzymałaby usługa

Każde żądanie zawiera instrukcję serwera, definicje czterech narzędzi, bieżące pytanie po polsku i najwyżej cztery przekazane pary pytanie–odpowiedź. Kolejny krok w obrębie tej samej tury zawiera również wcześniejsze elementy odpowiedzi modelu i odczyty udostępnione przez [serwer](server.mjs). Odczyty obejmują baterię, ilość miejsca, zegar lub dane urządzenia. Jedna tura dopuszcza co najwyżej jeden odczyt każdego rodzaju, jeden na żądanie. Nawet przy fikcyjnym pytaniu wynik z urządzenia może zawierać jego rzeczywiste parametry. Adapter nie przyjmuje dźwięku, ekranu ani załączników. Nie nadaje prawa do sterowania telefonem.

[Responses API](https://developers.openai.com/api/reference/resources/responses/methods/create) otrzymuje `store: false`. Przekazujemy zaszyfrowane elementy [rozumowania](https://developers.openai.com/api/docs/guides/reasoning#preserve-reasoning-without-stored-responses) wraz z wywołaniem funkcji i powiązanym wynikiem wyłącznie w obrębie jednej tury. Nie używamy `previous_response_id`. Tryb [explicit bez punktów zapisu](https://developers.openai.com/api/docs/guides/prompt-caching) wyłącza podręczną pamięć prefiksów. [Logi monitorowania nadużyć](https://developers.openai.com/api/docs/guides/your-data) nadal mogą zawierać treści, zwykle do 30 dni z wyjątkami. Endpoint globalny nie gwarantuje przetwarzania wyłącznie w UE.

## Zakończenie, awarie i koszt

- [Deklaracja funkcji](https://developers.openai.com/api/docs/guides/tools-programmatic-tool-calling) zezwala tylko na wywołania bezpośrednie. Adapter odrzuca zewnętrzne przestrzenie nazw, tryb asynchroniczny i wywołania przez program. Pole `caller` może być nieobecne, puste (`null`) lub wskazywać wyłącznie `direct`. Opcjonalne `created_by` w [typie wyniku SDK](https://github.com/openai/openai-node/blob/master/src/resources/responses/responses.ts) jest tekstową metadaną autora. Pomijamy ją przy odtwarzaniu historii. W pilocie identyfikatory dopuszczają od 1 do 200 znaków ASCII spośród liter, cyfr, kropki, myślnika, podkreślenia i dwukropka.
- Fragmenty [strumienia SSE](https://developers.openai.com/api/docs/guides/streaming-responses) służą do oceny postępu. Dopiero `response.completed` z poprawnym wynikiem i zużyciem dopuszcza odpowiedź lub [ścisłe wywołanie funkcji](https://developers.openai.com/api/docs/guides/function-calling#strict-mode). Nie wykonujemy równoległych operacji. Niejednoznaczny wynik, uszkodzony strumień lub brak danych o użyciu kończy turę błędem.
- Najwyżej 5 żądań w 25 s. Każde ma limit 64 KiB treści wejścia, 256 KiB strumienia i 1024 tokenów wyjściowych łącznie z rozumowaniem. Pytanie do 600, odpowiedź do 1200 jednostek UTF-16. STOP anuluje oczekiwanie lokalnie. Brak ponowień, przekierowań i przełączenia na inny model. Anulowanie nie gwarantuje cofnięcia wydatku po stronie usługi.
- Jedna instancja adaptera rozlicza wspólny budżet w mikro-USD w pamięci procesu. Ponowne uruchomienie tworzy nowy budżet. **Budżet procesu nie gwarantuje maksymalnego rachunku.** Nie obejmuje innych procesów, podatków, przewalutowania ani zmian cennika. Przed każdą próbą rezerwujemy liczbę bajtów UTF-8 całego żądania powiększoną o 2048 na formatowanie, po stawce zapisu na 30 minut, oraz maksymalne wyjście. To konserwatywny szacunek bez tokenizera. Przed odczytem telefonu sprawdzamy też, czy wystarczy na kolejne żądanie z pustym wynikiem.
- Po zakończeniu wymagamy pełnego [ResponseUsage](https://developers.openai.com/api/reference/resources/responses/methods/create), także liczby odczytów i zapisów w pamięci podręcznej, tokenów rozumowania oraz sumy tokenów. Rozumowanie wlicza się już w wyjście. Koszt pojedynczego żądania zaokrąglamy w górę do mikro-USD. Brak wiarygodnego rozliczenia pozostawia rezerwę zajętą. Przekroczenie oszacowanej liczby tokenów lub zgłoszenie niezamówionego zapisu na 12 godzin blokuje następne żądania w tej instancji. Udane tury sumują wszystkie swoje kroki. Nie wyliczaj kosztu całej sesji wyłącznie z udanych tur.

Stawki standardowe krótkiego kontekstu w USD za milion tokenów. Wszystkie cztery warianty używają `reasoning.effort = low`. Usługa może wymagać płatnego konta i weryfikacji. Przed próbą potwierdź dostęp i stawki na kartach modeli.

| Model | Wejście | Odczyt | Zapis 30 min | Wyjście |
|---|---:|---:|---:|---:|
| [gpt-6.2-sol](https://developers.openai.com/api/docs/models/gpt-6.2-sol) | 2 | 0,10 | 2,50 | 10 |
| [gpt-6.1-terra](https://developers.openai.com/api/docs/models/gpt-6.1-terra) | 1 | 0,05 | 1,25 | 5 |
| [gpt-6-luna](https://developers.openai.com/api/docs/models/gpt-6-luna) | 0,10 | 0,01 | 0,125 | 0,50 |
| [gpt-6.3-astra](https://developers.openai.com/api/docs/models/gpt-6.3-astra) | 8 | 0,40 | 10 | 40 |

# Budżet zależy od sposobu rozmowy

23.12.2026 · Hipotezy zużycia dla jednej osoby, 30 dni. Bez aktywowania usług. **Nie ma wybranego dostawcy ani ustalonego pułapu wydatków.** Wyniki są kosztami porównywalnych konfiguracji. Nie mierzą jakości. Kwoty w PLN przed podatkiem przy [kursie 4,1542 za USD, tabela A NBP 249/2026](https://nbp.pl/statystyka-i-sprawozdawczosc/kursy/tabela-a/).

## Cztery warianty i dwie kontrole

Każda kwota w tabeli zawiera **20 zł hipotetycznej miesięcznej rezerwy** na pośrednika, logi techniczne bez treści i transfer w ramach pakietu. To parametr, nie oferta hostingu. Jeśli koszt krańcowy jest zerowy, odjąć 20 zł. Jeśli utrzymanie kosztuje więcej, podstawić realny koszt. Sam telefon, istniejący internet i praca programistyczna nie są tu zakupami. Brak płatnych integracji, wyszukiwarki i wideo. Płatne narzędzia dolicza się osobno.

| Profil i hipoteza do testu | 30 dziennie | 100 dziennie | 300 dziennie | Z czego składa się 100 dziennie, bez rezerwy |
|---|---:|---:|---:|---|
| E · Ekonomiczny. Lokalna mowa, GPT-6 Luna | 21,37 | 24,55 | 33,66 | 4,55 model. Mały koszt, ryzyko nieporozumień przy korektach i odniesieniach. |
| B · Zbalansowany. Lokalna mowa, GPT-6.2 Sol | 47,32 | 111,08 | 293,23 | 91,08 model. Próba, czy większy model lepiej planuje. Zostaje ryzyko błędów transkrypcji. |
| P · Premium. Scribe, Sol, Eleven Flash do odpowiedzi | 72,32 | 194,39 | 543,17 | 91,08 model + 83,31 głos. Możliwa poprawa rozpoznawania i wymowy, dodatkowa ekspozycja treści i sieć. |
| M · Eksperyment maksymalnej jakości. GPT-Live 1.2 i własne delegowanie do GPT-6.3 Astra | 155,52 | 471,72 | 1375,16 | 255,43 zaplecze + 196,29 sesje. Test pełnego dupleksu i złożonych zadań. Ryzyko opóźnionego skutku i niezweryfikowanej mowy. |
| Kontrola. Jeden GPT-Realtime-2.1 mini | 45,71 | 105,71 | 277,12 | 25,51 tekst i obrazy + 60,19 audio. Szansa na prostszy tor, do zmierzenia obsługa pauz. |
| Kontrola. Jeden GPT-Realtime-2.1 | 136,42 | 408,07 | 1184,21 | 195,45 tekst i obrazy + 192,62 audio. Ta sama próba, wyższa stawka. |

Bezpośredni model audio nie musi spełnić warunku kontroli faktów przed odtworzeniem. Niedopuszczalny wariant pozostaje tylko próbą laboratoryjną. We wszystkich wariantach lokalna wierna lektura. M jest testem, czy w ogóle wystąpi istotna korzyść. Najdroższa konfiguracja nie ma pierwszeństwa. Równie ważny jest kontrolny wariant lokalny z Gemini Nano lub modelem otwartym na docelowym telefonie, bez opłat API i pośrednika. Wtedy mierzymy zużycie energii, pamięć, nagrzewanie, koszt pobrania i zakres zadań.

## Jak odtworzyć rachunek

W tabeli założyliśmy obciążenie głosu dla wszystkich krótkich odpowiedzi, aby porównać taryfy bez zgadywania, jaki odsetek będzie dotyczył źródeł. Po [recenzji](review/architektura.md) odpowiedzi oparte na sprawdzonych wartościach mają być odczytywane lokalnie. Jeśli 40% znaków P zostanie na urządzeniu, przy 100 interakcjach dziennie koszt maleje o ok. 31,41 zł przed podatkiem. W M trzeba faktycznie skrócić płatną sesję, żeby zaoszczędzić czas rozliczeniowy.

[Skrypt](../benchmark/cost.py) liczy scenariusze bez sieci. [Testy](../benchmark/test_cost.py) sprawdzają jednostki i sumy. Interakcja to wypowiedź użytkownika z odpowiedzią. W cenie są też modelowe ponowienia, narzędzia i ich rezultaty. STOP dotykiem nie stanowi interakcji. Przyjęto przekazywanie całej rozmowy do wybranego toru, bez założonych oszczędności z lokalnego rozpoznania prostych zamiarów.

- Średnio na próbę 1500 tokenów wejścia obejmujących instrukcje, kontekst i treść. 220 tokenów wyjścia łącznie z rozumowaniem. Średnio 0,4 wywołania własnego narzędzia, każde dodaje rundę z tym kontekstem, 300 tokenami wyniku i 60 tokenami decyzji. Modelujemy 5% prób z jednym obrazem po 800 tokenów. Łącznie średnio 2260 wejścia i 244 wyjścia. Rzeczywista tokenizacja zależy od adaptera. Obraz jest opcją przyszłą na danych fikcyjnych.
- 5% dodatkowych pełnych prób. Dla 100 interakcji dziennie to 3150 prób i około 1260 operacji w miesiącu. Udział ponowień nie daje podstaw do automatycznego powtarzania operacji zmieniającej dane.
- 6 s wejścia z pauzami, 10 s odpowiedzi po 15 znaków/s i 2 s oczekiwania na turę. Dla 100 dziennie to miesięcznie 315 min wejścia, 525 min wyjścia, 472 500 znaków odpowiedzi i 945 min aktywnych sesji w M. Przyjmujemy sesje powyżej 15 s, zamykane przed lekturą. W M przyjęto delegację 60% tur oraz wszystkie operacje narzędziowe i obrazy na zapleczu. Własne delegowanie to [wariant architektoniczny](https://developers.openai.com/api/docs/guides/live). Liczbę delegacji trzeba odczytać z testu.
- W kontrolach Realtime liczymy nowy dźwięk i ograniczoną historię tekstową w ramach kontekstu. Brak osobnego płatnego STT i ponownego naliczania historycznego audio w bazie. To optymistyczna symulacja krótkich sesji. Dodatkowe 500 niebuforowanych wejściowych tokenów audio na próbę zwiększa 105,71 do 171,13 zł w mini i 408,07 do 617,44 zł w pełnym RT. Do rozliczeń używać rzeczywistego `usage` z każdej rundy. Cache, cisza i przejście na tekst zmieniają wynik.
- Pełne odczyty lokalne nie generują opłat za syntezę. Dwie lektury na 100 prób po 1382 znaki dałyby w Flash dodatkowo 4,34 / 14,47 / 43,40 zł dla trzech kolumn. Przy pozostawieniu sesji Live aktywnej przez dodatkową godzinę dziennie doliczyć 373,88 zł, a przy faktycznym standby WebRTC 149,55 zł. Samo wyciszenie nie zamyka sesji.

## Jak bardzo zmienia się cena przy 100 interakcjach dziennie

Krótki profil M grupuje wypowiedzi w sesje dłuższe niż 15 s. Gdyby na każdą turę 9 s otwierać osobne WebRTC z domyślną inicjalizacją za 15 s, koszt wzrósłby z 211,31 do **276,74 zł**. Przełącznik `--separate-webrtc 1` symuluje ten wariant dla równych czasów tur. W dłuższych sesjach nie dodawać kolejnych 15 s. Do rzeczywistej wyceny sumować indywidualnie każdą sesję. Kalkulator celowo ogranicza budżet kontekstu, obrazu, historycznego audio, wyniku i wyjścia do 16 tys. tokenów łącznie. Dłuższy kontekst i taryfy progowe wymagają oddzielnej kalkulacji według dostawcy.

| Profil | Wejście i odpowiedź min/dzień z ponowieniami | E | B | P | M |
|---|---|---:|---:|---:|---:|
| Krótki, 700/100 tokenów, 0,1 narzędzia, 3/5/1 s | 5,25 i 8,75 | 21,79 | 55,85 | 97,51 | 211,31 |
| Podstawowy | 10,5 i 17,5 | 24,55 | 111,08 | 194,39 | 471,72 |
| Wzrasta tylko kontekst do 5000 tokenów | 10,5 i 17,5 | 30,97 | 239,32 | 322,63 | 838,12 |
| Wzrasta tylko liczba operacji do 1,4 | 10,5 i 17,5 | 27,30 | 166,04 | 249,35 | 691,56 |
| Długi, 5000/500 tokenów, 1,2 narzędzia, 12/25/3 s | 21 i 43,75 | 38,66 | 393,21 | 599,09 | 1634,95 |

```powershell
python.exe benchmark/cost.py --turns 30
python.exe benchmark/cost.py --turns 100 --fixed-pln 0
python.exe benchmark/cost.py --turns 300
python.exe benchmark/cost.py --context 700 --output 100 --tools 0.1 --mic-sec 3 --reply-sec 5 --wait-sec 1
python.exe benchmark/cost.py --context 5000 --output 500 --tools 1.2 --mic-sec 12 --reply-sec 25 --wait-sec 3
```

## Porównanie cenników i granice estymacji

W tej samej kaskadzie z lokalną mową, dla 100 dziennie, sam koszt modelu wynosi według tych założeń 4,55 zł dla Luny lub Haiku 5.5, 16,85 zł dla Gemini 3.5 Flash-Lite, 27,41 zł dla Mistral Large 4, 45,54 zł dla Terry, 68,31 zł dla Helium, 91,08 zł dla Sol lub Sonnet 5.6 i 182,15 zł dla Opus 5.6. Ten sam budżet tokenów u różnych dostawców jest ułatwieniem porównania. Różnice słownika i rozumowania należy zmierzyć. [Tabele modeli z cennikami i identyfikatorami](research/modele.md). Klient prywatny w Polsce wymaga osobnego sprawdzenia warunków, w szczególności Google, Mistral i Anthropic. [Ograniczenia i zgody](bezpieczenstwo.md).

[OpenAI, cennik standardowy](https://developers.openai.com/api/docs/pricing) i [rozliczanie głosu](https://developers.openai.com/api/docs/guides/voice-latency-cost) — 0,05 USD/min aktywnej sesji w M, 0,02 standby. RT mini 10/20 i RT 32/64 USD za milion tokenów audio, ok. 600/1200 na minutę wejścia/wyjścia. [ElevenAPI](https://elevenlabs.io/pricing/api) — Scribe 0,22 USD/h przesłanej mowy, Flash 0,04 USD/1000 znaków. Inne mechanizmy rozliczeń w [porównaniu głosu](research/glos.md).

Nie zakładamy darmowych limitów, rabatów cache, dopłat regionalnych, wykupienia głosu premium ani stawek promocyjnych. Sprawdzić zapisy do cache i ponowne naliczenia historii, podatki i przewalutowanie, minimalne doładowania oraz faktyczną taryfę transferu. Zastąpić rezerwę ostatecznym kosztem stałym, z uwzględnieniem tego, czy abonament zawiera kredyty. Nie doliczać tych samych kredytów dwa razy. Parametry `--fixed-pln`, `--tool-usd`, `--vat` i `--usd-pln` są do scenariuszy, bez żadnego zakupu. Ostatecznie liczyć sumę faktur i nieudanych prób podzieloną przez liczbę poprawnie zakończonych zadań. Osobno rejestrować liczbę zadań z pomocą drugiej osoby.

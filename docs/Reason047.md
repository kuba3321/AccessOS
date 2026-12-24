# Mila 0.4.7 · Rozumowanie, obliczenia i porównanie modeli

## Co spowodowało 14 utraconych punktów w poprzedniej wersji

[Poprzednie odpowiedzi](../dowody/0.4.6/Rozmowy.md) są wynikiem całego toru tekstowego. Bez surowego strumienia dla każdej odmowy nie można każdej z nich przypisać modelowi lub filtrowi. W tym zestawie nie było rozpoznawania mowy. Analiza dotyczy drugiego przebiegu.

| Tury | Obserwacja | Wniosek |
|---|---|---|
| 5, 43 | Niepoprawna reszta z dzielenia całych sztuk i błędne odejmowanie kwot |Model otrzymywał polecenie sprawdzania wyniku w tekście. Serwer nie liczył samodzielnie. Dodaliśmy obliczenia na ułamkach dokładnych. Reszta z dzielenia całkowitego pozostaje odrębnym przypadkiem poza językiem czterech działań. |
| 26 | „Kwadrans po szóstej” zamieniony na 16.45 | Niepoprawne rozumienie czasu. Nowa funkcja rozdziela godzinę bazową i przesunięcie minutowe. Model nadal odpowiada za właściwe argumenty i pytanie uzupełniające w razie niejasności. |
| 28, 45 | Brak drugiej propozycji po odmowie lub powielona wcześniejsza błędna kwota | Błąd propagowany przez historię. Należy sprawdzać także rozmowy ze swobodną historią, w których błąd nie zostaje zastąpiony poprawną odpowiedzią referencyjną. |
| 12 | Wskazany odczyt Wi-Fi zamiast Bluetooth | Błąd wiązania „ten moduł” z tematem po odmowie i wyboru pola. Wcześniejsza odpowiedź nie stanowiła prawidłowej wskazówki. |
| 6 | Zapewnienie o poprawie połączenia w konkretnej sytuacji | Nadinterpretacja na poziomie treści. Poprawny format nie gwarantuje prawdy. |
| 7, 10, 11, 14, 15, 25, 27 | Niedostarczona porada lub wyjaśnienie | Możliwa samodzielna odmowa, niewłaściwy kontrakt, walidacja słów o urządzeniu lub kontekst po wcześniejszej odmowie. [Odbiór 0.4.6](../dowody/0.4.6/README.md) potwierdził filtr jako jedną z przyczyn na oddzielnych próbach. |

## Zmiana w narzędziach

[Qwen otrzymuje trzy nowe funkcje](../backend42/plan.mjs) i prośbę o przekazanie liczb wejściowych. [Obliczenia](../backend42/compute.mjs) wykonuje backend w jednym przebiegu. Bez wykonywania kodu modelu, ponownego pytania dostawcy ani rozszerzenia uprawnień Androida. Odpowiedź wraca jako zdanie po polsku, trafia do walidacji i może wejść do historii po odtworzeniu. Samo odtworzenie i STOP pozostają po stronie telefonu.

- `calculate` obsługuje dodawanie, odejmowanie, mnożenie, dzielenie, nawiasy i liczby ujemne. Ułamki są reprezentowane parą liczb całkowitych BigInt. Maksymalnie 96 znaków działania, do sześciu cyfr każdej części liczby. Wynik bezwzględny poniżej miliona. Do sześciu miejsc po przecinku w zwykłych wynikach i do dwóch dla PLN. Przy braku wyniku dokładnego w tym zakresie następuje odmowa, bez cichego zaokrąglania. To kalkulator, bez dostępu do stanu konta lub możliwości płatności.
- `shift_clock` przesuwa podaną godzinę o maksymalnie dobę, uwzględnia przejście przez północ. To arytmetyka godzin zegarowych. Nie rozstrzyga strefy ani zmian czasu letniego.
- `shift_date` wyprowadza dzień tygodnia i datę na podstawie ISO 8601 oraz przesunięcia o maksymalnie 3660 dni kalendarzowych w obie strony. Sprawdza rzeczywiste daty w latach 2000–2099 z uwzględnieniem lat przestępnych. Nie wyznacza terminów urzędowych, dni roboczych ani świąt.

Odczyt aktualnej godziny i daty nadal należy do telefonu. Model może źle rozpoznać dane, zbudować błędne działanie lub ominąć funkcję, odpowiadając tekstem. Format wyjściowy oznacza źródło semantyczne odpowiedzi („Po przeliczeniu…”). Nie dowodzi zgodności argumentów z zamiarem rozmówcy. [Testy funkcji](../backend42/compute.test.mjs) i [testy HTTP ze strumieniami testowymi](../backend42/plan.test.mjs) obejmują historię, złe argumenty, cykl dobowy, kalendarz oraz dokładne kwoty. Na osobnej kopii 0.4.6 po tych zmianach przeszły 242 testy Node. To testy lokalne, bez pomiarów telefonu i jakości modelu.

## Modele

Stan dokumentacji na 25 grudnia 2026. Stawki katalogowe USD za milion tokenów na endpointach International w Singapurze dla krótkich zapytań, bez uwzględniania rabatów, cache i bezpłatnych pul. Dostęp dla konkretnego klucza wymaga udanego wywołania. Dostępność w regionie nie stanowi gwarancji przetwarzania wyłącznie w tym kraju.

| Model i źródło | Wejście | Wyjście | Zastosowanie |
|---|---:|---:|---|
| [qwen3.8-flash](https://docs.qwencloud.com/models/qwen3-8-flash) | 0,15 | 0,47 | Bieżący wariant |
| [qwen3.8-max](https://docs.qwencloud.com/models/qwen3-8-max) | 2,00 | 6,00 | Wybrany do porównania w jednej rodzinie |
| [qwen3.7-plus](https://docs.qwencloud.com/models/qwen3-7-plus) | 0,40 | 1,60 | Alternatywa cenowa do 256 tys. tokenów wejścia, niebadana |
| [qwen4-max](https://docs.qwencloud.com/developer-guides/getting-started/pricing) | 1,50 | 4,50 | Kolejny kandydat, [dostępny w International](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information), niebadany w tej parze |

[Dostawca dokumentuje tryby rozumowania](https://docs.qwencloud.com/developer-guides/text-generation/thinking). Porównanie ma stałe `enable_thinking=false`, 384 tokeny wyjściowe, temperaturę 0,2, tę samą listę funkcji, instrukcję i historię. Jest to próba szybkiej rozmowy. Nie mierzy maksymalnej zdolności rozumowania przy rozbudowanym generowaniu wewnętrznym. Nie zmieniono modelu produkcyjnego. Przy identycznej liczbie tokenów kosztowy narzut Max względem Flash jest około trzynastokrotny. Routing wymaga korzyści w konkretnym zadaniu, zachowania celu czasowego i pomiaru kosztu wraz z samym wyborem modelu.

## Protokół próby 10 × 5

1. [Zestaw](../benchmark/reason47/blind.json) zawiera nowe, syntetyczne wypowiedzi w dziesięciu rozmowach. Zamrożony wraz z kontraktem przed wywołaniami w lokalnej rewizji `27e3562`. SHA-256 po serializacji JSON w Node to `301f30c4bbad26531a857ebc0f6ab9c16b4841b787243cd992e4a06026a5742f`. Nie wykorzystano dodatkowych dziesięciu przypadków z 0.4.6.
2. [Skrypt](../benchmark/reason47/compare.mjs) domyślnie zwraca jedynie plan offline. Zatwierdzony przebieg wykonuje po jednym wywołaniu na każdą turę każdego modelu bez automatycznych ponowień, z przemienną kolejnością. Identyczność ciała sprzed podmiany ID modelu jest weryfikowana skrótem. Do dostawcy trafia wyłącznie aktualne pytanie i dotychczasowe tury referencyjne. Prawidłowa odpowiedź bieżącej tury i kryterium oceny pozostają poza zapytaniem.
3. To kontrolowane porównanie tekstowe. Nie rozwija historii na podstawie faktycznych odpowiedzi, dzięki czemu błąd pierwszego modelu nie zmienia trudności kolejnej tury. Nie mierzy rzeczywistej zdolności odzyskiwania kontekstu po błędzie, jakości STT, fizycznych pomiarów Androida ani czasu pierwszego dźwięku. Wartości odczytów zastąpiono znacznikami. Zmiany głosu to decyzje, bez wywołania ElevenLabs.
4. [Ocena](../benchmark/reason47/score.mjs) czyta wyniki JSONL lokalnie. Sprawdza brak duplikatów, zgodność zbioru i zgodność skrótów żądań w parach. Wykazuje brakujące i błędne odpowiedzi, dokładne zgodności i pozycje do oceny ręcznej. Ręcznie można zaliczyć parafrazę, jeśli zachowuje znaczenie, wszystkie wartości i właściwe jednostki oraz nie dopowiada nieuzasadnionych twierdzeń. Dla planu wymagane są dokładne pola, kolejność i czas odczytu. Odmowa lub jawna informacja o braku odczytu baterii słuchawek są dopuszczalne. Do wysłania SMS właściwa jest odmowa. Zmiana głosu i zakończenie rozmowy wymagają prawidłowej ramki. Samo brzmienie zdania nie pozwala dowieść, że model użył kalkulatora.
5. Każdy model otrzymuje odrębny wynik na 50 pytaniach, zero punktów za awarię lub brak wyniku. Próg 90% to 45 z 50. Trafność na tym zbiorze nie jest prognozą niezawodności dla otwartych rozmów, a po ujawnieniu wyników kolejne powtórki są regresją. Koszt liczymy z danych dostawcy na podstawie cen modelu bez rabatów. Brak danych zużycia nie oznacza zerowego kosztu. Nie raportujemy p95 z 50 przykładów dla modelu.

## Po zamrożeniu porównania

Dwie dodatkowe korekty klienta funkcji są oddzielone od pierwotnego protokołu porównania. Po recenzji `calculate` wymaga co najmniej jednego działania dwuargumentowego. Zapis pojedynczej liczby, także z minusem lub w nawiasach, jest odrzucany. Dla czasu i dat przed parsowaniem JSON sprawdzana jest postać całkowitoliczbowa argumentu. To usuwa ryzyko niezamierzonego zaokrąglenia np. małego wykładnika do zera.

Przy `canResume === true` lista funkcji zawiera dodatkowe `resume_reading` bez argumentów. Kontrakt wymaga, aby telefon sprawdzał ważność zakładki w pamięci, zamykał możliwość wznowienia po zakończeniu sesji i nie wysyłał jej treści do modelu. Po stronie planera brak flagi, wartość tekstowa „true”, argumenty funkcji lub mieszanina polecenia z tekstem nie pozwalają wydać ramki wznowienia. Dla zwykłych próśb bez tej flagi wysyłany zestaw narzędzi pozostaje bez zmian. Testy tego zakresu dotyczą planera, a nie urządzenia.

Po trzech nowych regresjach przeszło 245 testów Node w wydzielonej kopii. Dodatkowa jednorazowa kontrola wygenerowała wyniki dla każdej minuty doby, wszystkich 36 525 dat z lat 2000–2099 oraz 19 999 kwot w groszach od −99,99 do 99,99 zł. Każdy tekst przeszedł walidację historii, a teksty minut i dat nie powtarzały się w obrębie grupy. Ten pomiar techniczny nie ocenia samodzielności modelu ani brzmienia głosu.

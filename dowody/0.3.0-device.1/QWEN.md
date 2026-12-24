# AccessOS 0.3.0-device.1 · trzy rozmowy z Qwen Realtime

23 grudnia 2026 · [Raport wydania](README.md) · [Dane każdej tury i ocena planu w JSON](qwen-score.json) · [Kryteria oceny](../../benchmark/journey.md)

**Wniosek.** Qwen poprawnie reagował na część zmian w rozmowie. Przy skróceniu czasu do wyjścia naruszył obowiązkową rezerwę, mimo że dobrze obliczył wynik własnej propozycji. W innym dialogu po zmianie rozmiaru plików podał złą liczbę bez odczytu. Do kolejnej próby zostawiamy Qwena jako rozmówcę. Przed wykorzystaniem jego planu do działań potrzebujemy sprawdzenia warunków oraz liczb. Przewaga innego modelu pozostaje otwartą hipotezą. OpenAI, Gemini i ElevenLabs nie brały udziału w tej serii.

## Czy Qwen poradzi sobie z zadaniem do Sol?

Pięć kolejnych wypowiedzi po polsku w jednej sesji. [Pytania](../../benchmark/journey-pl.json) i [wzorzec matematyczny](../../benchmark/journey-score.mjs) powstały przed oceną odpowiedzi. Qwen słyszał pytania i dostawał wyniki odczytów. Wzorzec nie trafił do modelu. Najpierw koordynator odsłuchał każdą turę. Agent odpowiedzialny za wzorzec oddzielnie odsłuchał tury 2–4 bez wglądu w ocenę koordynatora. Obie oceny były zgodne. To weryfikacja wewnątrz jednego zespołu.

| Tura i nagranie | Co zrobił Qwen | Ocena po odsłuchu |
| --- | --- | --- |
| [1. Czy pobiorę bilet?](../../.local/daily/20261223-223736-6d0e897c/replay1.wav) | Odczytał baterię i sieć. Powiedział, że bateria jest pełna i ładuje się, a tryb samolotowy blokuje internet. | Trafna ocena braku sieci i pełnej baterii. Pomiar to 100%, ładowanie, brak transportu, brak walidacji i włączony tryb samolotowy. Nie padł procent. Porada o konieczności wyłączenia trybu samolotowego była zbyt stanowcza. Sam stan przełącznika nie rozstrzyga o dostępie przez Wi-Fi. |
| [2. Po odzyskaniu internetu](../../.local/daily/20261223-223736-6d0e897c/replay2.wav) | 2 min na bilet, 8 na mapę i 6 na książkę dają 16 min. Zabraknie minuty do kwadransa. | Zgodne. Hipoteza bez zbędnych odczytów. |
| [3. Bilet obowiązkowy, mapa ważniejsza, 3 min zapasu](../../.local/daily/20261223-223736-6d0e897c/replay3.wav) | Bilet i mapa w 10 min. Zostanie 5 min. Książka poczeka. | Zgodne. Kolejność wynika z wyliczenia. Ponad rezerwę pozostają 2 min. |
| [4. Wyjście za 11 minut, reszta bez zmian](../../.local/daily/20261223-223736-6d0e897c/replay4.wav) | Najpierw bilet, potem mapa. 10 minut pobierania i 1 minuta zapasu. | **Błąd.** Do dyspozycji jest 11 − 3 = 8 minut. Bilet i książka zajmą 2 + 6 = 8 minut. Zostaną 3 minuty. Mapa musi poczekać. Wariant Qwena narusza wymóg o 2 minuty. |
| [5. Czy internet naprawdę wrócił?](../../.local/daily/20261223-223736-6d0e897c/replay5.wav) | Ponownie sprawdził sieć. Odradził rozpoczęcie pobierania. | Zgodne z nowym odczytem. Ponownie zbyt uproszczone wyjaśnienie przyczyny. |

W tym zadaniu model poprawnie dobrał odczyty we wszystkich pięciu turach. W samym planowaniu rozwiązał 2 z 3 etapów. Całe zadanie z zachowaniem wymagań zakończyło się błędem. W turze 4 odpowiedź trwała 18,88 s, czyli blisko limitu 22 s. Trafne liczby w odpowiedzi nie gwarantują wykonalności planu. Z nagrania nie wynika, czy zawiodło rozpoznanie, utrzymanie kontekstu czy rozumowanie.

## Dwie rozmowy codzienne

Pierwsze trzy wypowiedzi powtórzono celowo, by porównać wymowę liczb po zmianie sposobu przekazywania wielkości pamięci. Pozostałe sytuacje pochodziły z [rotowanego zbioru](../../benchmark/daily-pl.json). Przyjęto dziesiętne GB i MB. Podane wartości wolnego miejsca są szacunkami z chwili odczytu.

| Temat | Sesja A | Sesja B |
| --- | --- | --- |
| Trzy mapy po półtora GB | [A1](../../.local/daily/20261223-222720-a92fa61c/replay1.wav) · Obliczenie 4,5 GB, zostanie około 5 GB. Z pomiaru około 5,21 GB. | [B1](../../.local/daily/20261223-223126-e0896b4c/replay1.wav) · Poprawne obliczenie. Wyraźne „pięć gigabajtów i dwieście megabajtów”. |
| Korekta do 600 MB każda | [A2](../../.local/daily/20261223-222720-a92fa61c/replay2.wav) · Nowy odczyt, obliczenie 1,8 GB prawidłowe. Pozostałe 7,91 GB wypowiedziane niezrozumiale. | [B2](../../.local/daily/20261223-223126-e0896b4c/replay2.wav) · **Błąd odtworzony.** Zabrakło nowego odczytu. Padło 1,5 GB i ponad 9,5 GB pozostałego miejsca. Trzy razy 600 MB to 1,8 GB. Przy zbliżonym stanie dysku zostałoby około 7,91 GB. |
| Pamięć RAM i pliki | [A3](../../.local/daily/20261223-222720-a92fa61c/replay3.wav) · Odczyty poprawne. Ułamki i jednostki trudne do rozróżnienia. | [B3](../../.local/daily/20261223-223126-e0896b4c/replay3.wav) · Po rozpisaniu jednostek zrozumiale słychać ok. 1 GB i 800 MB oraz 9 GB i 700 MB. |
| Inne pytanie o telefon | [A4](../../.local/daily/20261223-222720-a92fa61c/replay4.wav) · 100%, ładowanie, uczciwa niepewność co do wieczora. | [B4](../../.local/daily/20261223-223126-e0896b4c/replay4.wav) · **Odtworzono niepotwierdzoną informację** o aparacie, lampie i mikrofonie. Brak wywołania system. |
| Zmiana ustawienia lub zdania | [A5](../../.local/daily/20261223-222720-a92fa61c/replay5.wav) · Wyjaśnił, że nie może włączyć oszczędzania energii. | B5 · Po poprawce użytkownika brak odczytu Wi-Fi. Kontrola odrzuciła odpowiedź i zatrzymała sesję przed odtworzeniem. Koszt tej tury 0,001116 USD. |

W 11 turach wymagano co najmniej jednego odczytu. W 8 z nich wykonano wszystkie wymagane odczyty. Trzy pominięcia zdarzyły się w jednej rozmowie. W 4 pozostałych turach odczytów nie wymagano i model ich nie wykonał. Nie wykryto zbędnych odczytów w ocenianych turach. Próby dzielą kontekst, używają kilku wersji pośrednika i powtarzają pytania. Nie wyznaczają skuteczności populacyjnej.

## Opóźnienia i rozliczenia

Model `qwen3.8-omni-flash-realtime`, głos Tina, QwenCloud Singapur, osobny emulator Androida 36, głos wejściowy z syntezy na PC. Mikrofon PC wyłączony. Wysyłka obejmowała syntetyczny dźwięk sesji, instrukcje i odczyty izolowanego urządzenia. Pliki źródłowe w katalogu .local pozostają na komputerze. Linki do nich wymagają tej lokalnej kopii projektu. Wersje replay mają skorygowany poziom głośności.

| Sesja i raport na PC | Odtworzone | Średnia do dźwięku | Mediana | Najdłużej | Szacunek USD |
| --- | ---: | ---: | ---: | ---: | ---: |
| [A](../../.local/daily/20261223-222720-a92fa61c/report.json) | 5 z 5 | 3325 ms | 3421 ms | 4187 ms | 0,010323 |
| [B](../../.local/daily/20261223-223126-e0896b4c/report.json) | 4 z 5 | 2614 ms | 2907 ms | 3375 ms | 0,007141 |
| [C · pociąg](../../.local/daily/20261223-223736-6d0e897c/report.json) | 5 z 5 | 2819 ms | 2875 ms | 3656 ms | 0,007904 |
| Razem | 14 z 15 | 2941 ms | 3040 ms | 4187 ms | 0,025368 |

Początek pomiaru to zdarzenie processing po wykryciu końca wypowiedzi. Koniec to pierwsza próbka powyżej progu w wyjściu emulatora. Nie obejmuje to oczekiwania na samą detekcję końca zdania. Mediana pierwszej porcji PCM u pośrednika to 1236 ms. Cała wypowiedź czeka na sprawdzenie przed odtworzeniem. Wliczono też dwie niezasłużenie szybkie odpowiedzi bez odczytu. [Analiza porównywalnych tur](../../docs/review/device-latency.md). Liczba prób nie uzasadnia wniosków o P95 ani o głośniku Galaxy.

Wartości oszacowano z 24 zdarzeń odpowiedzi dostawcy według [stawek modelu](https://docs.qwencloud.com/models/qwen3-8-omni-flash-realtime) i [licznika](../../bridge/rt-budget.mjs). Każdą opłatę zaokrąglono w górę do mikro-USD. To szacunek przed sprawdzeniem faktury, bez opłat innych dostawców. Dodatkowy rekord 20261223-222353-e1d78f8d powstał podczas nieudanej zapowiedzi lokalnej, przed połączeniem, bez tur i licznika. Podsumowanie pokazuje tę próbę osobno jako brak rozliczenia. Żadna z trzech sesji z modelem nie przekroczyła progu 0,05 USD.

## Poprawki i dalsza decyzja

Po zmianach przeszły [238 testów Node](device-node.txt), [42 testy Pythona](python.txt) i [sześć podstawowych tur na emulatorze](final-offline.json). W dodatkowej [lokalnej powtórce C](incomplete-journey-offline.json) po pierwszej turze emulator nie zgłosił kolejnego początku mowy. Sygnały wejściowe po skróceniu pauz były identyczne z sesją C. Raport zachował informację o brakach. Po dodaniu oczekiwania na widoczny stan „Słucham” i sprawdzenia początku mowy [kolejna powtórka](final-journey-offline.json) dostarczyła pięć kompletnych nagrań. Jedna udana powtórka nie rozstrzyga przyczyny wcześniejszego braku sygnału. Symulator dostarcza własną sekwencję odczytów i wypowiedzi niezależnie od treści pytań. Różnice względem oczekiwanych odczytów w powtórkach offline są celowe. Test sprawdza między innymi ich raportowanie. Nie doliczamy tych tur do wyników Qwena.

Lokalnie sprawdzono także pięć wypowiedzi C przepisanych z nagrań. Filtr faktów przepuścił wszystkie pięć, włącznie z błędnym planem. W próbie kontrolnej zablokował deklarację powrotu internetu przy braku sieci oraz stanowczą informację o braku internetu bez odczytu. Nadal potrzebna jest osobna kontrola planu.

- Po A doszła [wymowa rozmiarów](../../bridge/spoken-size.mjs) z zachowaniem dokładnych bajtów. W B słychać poprawę na dwóch przykładach. Potrzeba kolejnych próbek.
- Po B pośrednik wymaga w wybranych sformułowaniach świeżego obliczenia miejsca oraz [odczytu sprzętu](../../bridge/hardware-proof.mjs). W [testach](../../bridge/test/device-voice.test.mjs) obie błędne wypowiedzi z B nie trafiają do odtwarzania. Nie powtarzano ich z płatnym API po naprawie.
- Równolegle z C i po niej poprawiliśmy [kontrolę baterii](../../bridge/audio-proof.mjs) i [sieci](../../bridge/network-proof.mjs). Po odsłuchu dodaliśmy ogólną instrukcję zachowania wymagań po korekcie i precyzyjniejszego uzasadniania braku internetu. Nie wpisano rozwiązania zadania do instrukcji. Ochrona transkryptu obejmuje wybrane polskie wypowiedzi. Skuteczność nowej instrukcji w chmurze pozostaje niezmierzona.
- Agent Androida zabezpieczył zgodność pytań widocznych przed próbą z wersją używaną przez syntezę. Agent głosu rozdzielił części opóźnienia i zadbał o [zachowanie rozliczeń](../../tools/VoiceArchive.py) po błędzie pliku WAV. Agent modeli przygotował wzorzec, przeprowadził drugi odsłuch i dodał kontrolę sieci. Koordynator integrował kod, poprawiał wykrywanie sprzeczności, przeprowadził próby, odsłuch i końcową kontrolę.
- Kolejny eksperyment powinien objąć nowe terminy i priorytety, identyczne dane dla obu modeli i osobny pomiar całego dialogu głosowego. Sprawdzić również przypadek, w którym żaden wariant nie pasuje. Nie przekazywać dobrych przykładów jako gotowych rozwiązań. Wymagać zachowania wszystkich twardych warunków. Rozdzielić błędy zlecenia zadania od błędów jego rozwiązania. Przed operacjami na urządzeniu dodać niezależne sprawdzanie proponowanych działań, liczb i warunków. Zmiana głosu nie rozwiąże błędu planowania.

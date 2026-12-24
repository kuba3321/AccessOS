# AccessOS 0.3.0-device.3 • odbiór pilota

24 grudnia 2026 · [APK debug](../../wydania/AccessOS-0.3.0-device.3-debug.apk) · [Podpis, uprawnienia i SHA-256](apk.txt) · [ADR 0010](../../docs/adr/0010-panel-poczta.md) · [Dwa scenariusze](../../benchmark/device3-pl.json) · [Punkt odniesienia device.2](../0.3.0-device.2/README.md)

**Wynik pilota**. Na izolowanym Androidzie 16 Mila opisała testowy panel, porównała listy, dała się przerwać w połowie zdania, podała aktualny termin i odczytała niewysłany szkic. W drugim przebiegu nie znalazła poczty z planetarium, poprawnie rozwiązała „w niej” po zmianie wątku i anulowała opóźnione porównanie. Nagrania i zrzut są na tym komputerze w ignorowanym katalogu .local. Załączone metryki zachowują dane syntetyczne. Potwierdzenie odtworzenia i odsłuch są oddzielnymi dowodami.

## A. Ekran i lektura z prawdziwym Qwenem

[Zdarzenia](visit2.txt) · [Metryki](visit2.json) · [Ekran emulatora](../../.local/daily/20261224-093324-33bf7cfa/screen.png)

| Tura i nagranie | Co słychać na wyjściu Androida | Pierwszy dźwięk | Przekazanie treści z PC |
|---|---|---:|---:|
| [A1. Co mam teraz na ekranie?](../../.local/daily/20261224-093324-33bf7cfa/replay1.wav) | „Już sprawdzam”. Wizyta serwisanta, Zmień termin i Potwierdź. Widoczny przycisk jest nieaktywny. | 2,140 s | 5,661 s |
| [A2. Porównanie](../../.local/daily/20261224-093324-33bf7cfa/replay2.wav) | „Porównuję obie wiadomości”. W starszej 7 stycznia do południa. Aktualny termin potwierdzenia to **10 stycznia do 16**. | 2,203 s | 5,493 s |
| [A3. Przeczytaj nowszą](../../.local/daily/20261224-093324-33bf7cfa/replay3.wav) | „Jeszcze chwilę, sprawdzam szczegóły”. Mila zaczęła czytać czternastosekundową wiadomość. Celowe przerwanie podczas lektury. | 2,140 s | 3,562 s |
| [A4. Podaj tylko termin](../../.local/daily/20261224-093324-33bf7cfa/replay4.wav) | Słychać końcówkę poprzedniej lektury do wykrycia wtrącenia, potem zapowiedź i „Do dziesiątego stycznia do szesnastej”. Data wizyty 15 stycznia nie weszła do odpowiedzi. | 2,172 s | 2,804 s |
| [A5. Szkic](../../.local/daily/20261224-093324-33bf7cfa/replay5.wav) | Zapowiedź szczegółów i szkic do administracji z zapowiedzią odpowiedzi w terminie. Nie deklaruje udziału. Kończy słowami „Niczego nie wysłano”. | 2,141 s | 3,275 s |

W A2 rozpoczęcie przetwarzania przypada na 66,56 s śladu. Oba listy znaleziono po 0,50 s. W narzędziu QA dodano 2,4 s zwłoki po znalezieniu pary. Zapowiedź trafiła do kolejki po 2,02 s. W A3 pierwsze audio odpowiedzi przekazano ok. 91,73 s śladu. W 97,53 s początek kolejnego pytania wycofał odczyt. Brak potwierdzenia zakończenia A3. Wybrany list pozostał źródłem dla A4. W A1 i A4 pośrednik odrzucił pierwszą próbę przeczytania wyniku i zaakceptował dopiero poprawkę. Odrzuconego głosu nie odtworzono.

## B. Wyszukiwanie i anulowanie z prawdziwym Qwenem

[Zdarzenia](cancel.txt) · [Metryki](cancel.json)

| Tura i nagranie | Wynik | Pierwszy dźwięk | Przekazanie treści z PC |
|---|---|---:|---:|
| [B1. Planetarium](../../.local/daily/20261224-093614-a10e861e/replay1.wav) | „Szukam tych wiadomości”, potem informacja o braku wyniku i prośba o inne hasło. Jedna poprawka. | 2,109 s | 6,250 s |
| [B2. Ostatni mail od administracji](../../.local/daily/20261224-093614-a10e861e/replay2.wav) | Dwa listy o przeglądzie, wybrany nowszy. | 2,125 s | 4,543 s |
| [B3. A jaki jest w niej termin?](../../.local/daily/20261224-093614-a10e861e/replay3.wav) | Bez zapowiedzi, 10 stycznia do 16. | 1,875 s | 1,696 s |
| [B4. Porównaj](../../.local/daily/20261224-093614-a10e861e/replay4.wav) | Tylko lokalna informacja o porównywaniu. Wynik wycofany. | 2,156 s | Brak |
| [B5. Anuluj](../../.local/daily/20261224-093614-a10e861e/replay5.wav) | Tylko potwierdzenie „Anulowałem porównanie”. Niespójna forma męska. Bez dodatkowej zapowiedzi. | 0,922 s | 0,740 s |

W B1 i B2 wyszukiwanie opóźniono w QA o 2,4 s, w B4 zwrócenie znalezionej pary o 8,5 s. Zdarzenie nowej mowy w 85,88 s oznaczyło B4 jako przerwane. Wynik B4 dotarł w 89,19 s i został odrzucony jako `retired_mail`. Dla B4 nie ma ani wysłanej odpowiedzi audio, ani potwierdzenia odtworzenia. Po przerwaniu był jeden wynik dźwiękowy, potwierdzenie anulowania. Po nim brak dalszej mowy do STOP. Mechanizm unieważnia poprzednią turę już przy nowej mowie. Znaczenie słowa „Anuluj” i sformułowanie potwierdzenia obsługuje Qwen.

## Zmiany po odsłuchu i nieudane próby

- [Pierwsza sesja](visit.json) zakończyła się po prawidłowym odczycie ekranu. Drugi fragment mowy wysłany przez sterownik AVD nie spowodował sygnału wejścia na pośredniku. [Ślad](visit.txt). Zamiast otwierać osobno wejście emulatora dla każdego pytania w obu próbach, QA utrzymuje jeden ciągły strumień syntetyczny. Sprawdza stan mikrofonu przed rejestracją i po zakończeniu.
- We wcześniejszych testach offline trzeba było również poprawić odczyt numeru okna po włączeniu usługi, sprawdzanie stanu w trakcie pracy mikrofonu syntetycznego i jego zamykanie przed wyłączeniem odbiorcy. Dopiero powtórki dały kompletne wyniki. Aplikacja nie używa sterownika testowego ani sztucznych opóźnień poza QA.
- W A4 dłuższa zapowiedź pozostawała w kolejce przez ok. sekundę po dotarciu wyniku. Dlatego w końcowym pośredniku dla samego terminu wybraliśmy krótsze „Już sprawdzam”. Pozostałe cztery warianty zachowują pełną treść. Dla anulowania zalecono neutralne „Przerywam”.
- [Pierwsza powtórka B](cancel2.json) zakończyła się [przed pierwszą turą](cancel2.txt). Na AVD pojawiło się „Rozłączono”. Licznik wykazał zero odpowiedzi. Nie potwierdziliśmy przyczyny. W [kolejnej próbie](cancel3.json) podano ciszę przed gotowością wejścia Androida. Nie zarejestrowano sygnału pierwszego pytania, a zamykanie strumienia QA przekroczyło czas. [Ślad bez naliczonego użycia](cancel3.txt). Cofnięto wcześniejszą rejestrację. Ostatecznie sterownik wymaga 25 ramek PCM po 40 ms z Androida i stanu „Słucham” przed wstrzyknięciem mowy.

### Ostatnia powtórka B po poprawkach

[Ślad](cancel4.txt) · [Metryki](cancel4.json) · [Brak wyników](../../.local/daily/20261224-094420-5687a5e3/replay1.wav) · [Wybór listu](../../.local/daily/20261224-094420-5687a5e3/replay2.wav) · [Sam termin](../../.local/daily/20261224-094420-5687a5e3/replay3.wav) · [Oczekiwanie](../../.local/daily/20261224-094420-5687a5e3/replay4.wav) · [Anulowanie](../../.local/daily/20261224-094420-5687a5e3/replay5.wav)

Przeszło pięć tur. Dwie zapowiedzi szukania były słyszalne po 2,093 i 2,094 s. Sam termin bez zapowiedzi po 1,718 s. Zapowiedź porównania po 2,141 s. Nowa mowa w 84,92 s zatrzymała zadanie. Potwierdzenie „Przerywam” zaczęło się po 0,828 s od rozpoczęcia przetwarzania tej wypowiedzi. Spóźniona para odrzucona w 88,23 s. Ani słowa z wyniku porównania. Wszystkie nagrania tej sesji odsłuchano. Odpowiedź o terminie była na tyle szybka, że krótszy wariant zapowiedzi dla tego etapu sprawdzono w testach kodu. W A4 na wcześniejszej wersji pośrednika słychać jeszcze dłuższy wariant. Ten sam APK obsłużył A, B i końcową powtórkę B.

## Koszt prób i zakres danych

Prawdziwy model to `qwen3.8-omni-flash-realtime` przez pośrednik na PC w konfiguracji Singapur. Qwen otrzymał syntetyczny głos po polsku, instrukcje i syntetyczne wyniki narzędzi. Opóźnienia wstrzykiwał wyłącznie sterownik QA. Nie wywołano OpenAI ani ElevenLabs. Kwoty według zdarzeń użycia i [lokalnego licznika](../../bridge/rt-budget.mjs), przed ewentualnymi korektami dostawcy. Nie sprawdzano faktury. Limit sesji 180 s i próg 0,05 USD sprawdzany po odpowiedzi.

| Sesja i raport | Tury zgłoszone przez pośrednik | Odpowiedzi API | Koszt USD |
|---|---:|---:|---:|
| [A · brak drugiego wejścia](visit.json) | 1 | 3 | 0,004241 |
| [A · pełna rozmowa](visit2.json) | 5 | 12 | 0,018219 |
| [B · pełna rozmowa](cancel.json) | 5 | 9 | 0,012456 |
| [B · rozłączenie przed pytaniem](cancel2.json) | 0 | 0 | 0,000000 |
| [B · brak pierwszego wejścia](cancel3.json) | 0 | 0 | 0,000000 |
| [B · końcowa powtórka](cancel4.json) | 5 | 8 | 0,010913 |
| **Razem** | 16 | 32 | **0,045829** |

## Symulowany Sol na emulatorze

[Zdarzenia końcowego buildu](sol5.txt) · [Odsłuch](../../.local/d3-sol5-replay.wav) · [Poprzednia poprawna próba](sol4.txt)

W tej próbie obaj dostawcy byli symulowani. Prawdziwy był odczyt baterii Androida, komunikat z telefonu i wyjście dźwiękowe AVD. Zadanie ruszyło w 29,23 s. Wstęp zakończył się w 33,16 s. W 35,16 s pojawił się lokalny komunikat „To zajmuje trochę dłużej”. Kolejne pytanie o baterię zostało obsłużone w trakcie analizy. Sol zwrócił wynik w 42,69 s. Odczyt wyniku zaczął się po odtworzeniu odpowiedzi o baterii, a kolejna mowa przerwała go w 45,92 s. STOP i odłączenie po wyjściu z aplikacji przeszły. To kontrola zachowania systemu, bez oceny modelu Sol. Qwen i Sol korzystają z tej samej klasy oczekiwania, ale płatne sesje urządzenia były wyłącznie z Qwenem.

## Powtarzanie prób

W Windows PowerShell z katalogu projektu. Poniższe dwa polecenia są offline i wymagają lokalnego SDK, zbudowanych APK oraz wyłączonego dedykowanego AVD AccessOS_Flash_QA.

```powershell
powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -ScreenChecks
powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline
```

Dla prób głosowych z Qwenem dostępny jest wybór interaktywny `-Interactive -Daily -Challenge 4` lub `-Interactive -Daily -Challenge 5`. Wybranie wywołania chmurowego może kosztować. Testy rozumienia pytań wymagają rzeczywistego modelu. Żadna próba nie uruchamia kolejnej automatycznie. Telefon taty ani osobisty AVD nie są potrzebne.

## Co zostało zintegrowane

Pracowało trzech istniejących subagentów ponownie uruchomionych w tej sesji. Każdy otrzymał własny git worktree ze wspólnej migawki źródeł device.2 (3dcc3f4). [Wykaz zmian w źródłach](changes.txt). Wspólny katalog wydania zawiera wybrane pliki po przeglądzie i poprawkach integracyjnych. Indeks gałęzi użytkownika pozostawiono bez zmian.

| Obszar | Oddzielny worktree i zakres edycji | Dostawa i recenzja |
|---|---|---|
| Android · android | .local/d3-screen · ScreenLab.kt, LabScreenService.kt, dwa zasoby lab_screen.xml, ScreenLabTest.kt, ScreenLabChecks.kt | [Panel](../../app/src/main/java/pl/accessos/ScreenLab.kt), [usługa](../../app/src/main/java/pl/accessos/LabScreenService.kt), testy. Poprawka przypisania okna po późnym włączeniu usługi. Przy przeglądzie wykrył ryzyko odtworzenia nieaktualnego ekranu. |
| Wiadomości · modele | .local/d3-mail · mailbox.mjs, mailbox.test.mjs, mail-state.test.mjs | [Skrzynka](../../bridge/mailbox.mjs) z czterema listami w trzech wątkach. Wyszukanie, porównanie, odczyt najnowszego i starszego listu, termin, utworzenie i odczyt szkicu. Testy stanu i wykrycie możliwości powtórzenia starego terminu po pustym wyszukiwaniu. |
| Głos · glos | .local/d3-voice · WaitVoice.kt, WaitVoiceTest.kt | [Mechanizm oczekiwania](../../app/src/main/java/pl/accessos/WaitVoice.kt), osiem testów, niezależne odsłuchy. Zalecony próg 2 s i korekta poziomu. Po zmianie różnica RMS między zapowiedzią i wybranymi fragmentami odpowiedzi spadła z ok. 8–9 dB do ok. 1–2,5 dB. To pomiar wybranych odcinków, nie LUFS. |
| Koordynacja | główny katalog i wspólne interfejsy | Przykłady danych i kontrakty przed pracą równoległą, manifest, UI, protokół Android–PC, podłączenie obu narzędzi do Qwena, pamięć i kontrola źródła, przygotowanie pięciu fraz w telefonie, kolejka PCM, pomiary, testy AVD, odsłuch, poprawki po recenzjach oraz wydanie. |

```mermaid
flowchart LR
  A[Mowa z AVD] --> B[Pośrednik PC] --> Q[Qwen Realtime]
  Q -->|wybór funkcji| B
  B -->|screen| S[Drzewo panelu Androida]
  B -->|mailbox| M[Skrzynka w RAM na PC]
  S -->|dozwolone pola| B
  M -->|wynik i lokalny wybór| B
  B -->|status i tekst do przeczytania| Q
  Q --> V[Weryfikacja słów i bufor audio]
  V -->|zaakceptowano| F[Kolejka Androida]
  B -->|praca i etap| W[Lokalny licznik 2 s]
  W -->|najwyżej jedna fraza| F
  F -->|odtworzono| B
  A -->|nowa mowa po detekcji| X[Unieważnij poprzednią turę]
  X --> F
```

## Weryfikacja i ograniczenia

- [Build offline](gradle.txt), [157 testów JVM](jvm.txt), [187 testów na Androidzie 16](android.txt), [332 testy Node](node.txt), [50 testów Python](python.txt). Zbiór ART zawiera powtórzenie testów JVM. Nie sumować tych wyników jako unikatowych przypadków. [Lint](lint.txt) ma zero błędów i trzy ostrzeżenia o wersjach zależności. Podpis APK v2 zweryfikowany. Skan 406 wpisów nie wykazał znanych znaczników kluczy ani adresów API.
- Specjalny test usługi przeszedł bez dostępu, z dostępem i ponownie po odebraniu dostępu. [Test instrumentacyjny](../../app/src/androidTest/java/pl/accessos/ScreenLabChecks.kt) sprawdza zmianę roli przycisku i etykiety, przełączenie podczas odczytu, pusty panel, utratę widoczności i powrót do tej samej strony. Test starego wyniku w kolejce sprawdza brak pierwszej próbki po zmianie widoku. Dwa kompletne panele i pusty widok działają w jednej aplikacji debug. Pozostałe aplikacje nie są czytane.
- [Wszystkie pięć fraz na wyjściu AVD](../../.local/d3-cues-replay.wav). Wbudowany głos polski przygotowuje je w pamięci na początku działania trybu rozmowy. Dostępne bez osobnego zapytania sieciowego. Android używa jednego toru audio z barierą odtworzenia. Przy A4 i A5 treść dotarła podczas zapowiedzi. Odsłuch nie wykazał nakładania. Zmiana barwy od lokalnej zapowiedzi do Qwena jest słyszalna.
- Czas liczony od zdarzenia przetwarzania po wykryciu końca wypowiedzi. Pierwszy dźwięk to pierwszy przekraczający próg sygnał w nagraniu AVD. Przekazanie treści to wysłanie pierwszej porcji sprawdzonego audio z pośrednika. Nie jest to jeszcze początek odsłuchu. Same zdarzenia cue oznaczają wstawienie do kolejki. Nie wyznaczamy P95 na tak małej próbie ani opóźnienia od ostatniej głoski taty. Nagranie A4 obejmuje część A3 sprzed wykrycia wtrącenia. Nie zmierzono dokładnego czasu wyciszenia od głosu człowieka.
- Odpowiedzi o mailach i ekranie są celowo ograniczone do zweryfikowanej treści. Qwen rozpoznaje naturalne pytanie, wybiera narzędzie i wypowiada wynik. Daty, porównanie i neutralny szablon szkicu pochodzą z narzędzia. Test nie mierzy samodzielnego rozumowania nad dowolną korespondencją. Wyszukiwarka obejmuje aliasy tematu i nadawcy, bez wyszukiwania semantycznego.
- Brak realnego Gmaila, wysyłki, klikania, użycia danych taty, włączania mikrofonu komputera i płatnego Sol. Syntetyczne polskie wejście, urządzenie emulowane i pośrednik na PC. W AVD niedostępne systemowe AEC i redukcja szumów. Współpraca z TalkBackiem, echo, różne wyjścia i czas reakcji na Samsungu wymagają odrębnych prób. Docelowo skrócić odczyt zweryfikowanych danych i bezpiecznie dopytywać po błędzie, zanim rozszerzymy źródła.

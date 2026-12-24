# AccessOS 0.3.0-ai.1 • wyniki pilota AI

23 grudnia 2026 r. · Android 16 AOSP API 36 · AccessOS_API36 x86_64 · bez TalkBacka, w trybie samolotowym z wyłączonym Wi-Fi · Windows i lokalny Qwen3-VL 8B w Ollama 0.34.4 · Node.js 24.15.0 · bez płatnych wywołań.

**Decyzja.** Można samodzielnie wypróbować lokalny prototyp na przygotowanym PC. Wykazano swobodny dobór odczytów, kontekst krótkiej rozmowy oraz pracę Vosk i Justyny z prawdziwym modelem. Za wcześnie na samodzielne użytkowanie przez tatę. Pierwsze przebiegi ujawniły błędne twierdzenia o stanie i działaniach. [Jak uruchomić](../../README.md) · [ADR 0005](../../docs/adr/0005-ai.md) · [Ustawienia i ograniczenia adaptera OpenAI](../../bridge/OPENAI.md).

## Dowody z telefonu wirtualnego

[Widok startowy](ai-start.png) · [tekst końcowej próby z metrykami](ai-final.txt) · [skrypt](../../tools/AiCheck.py). Sprawdzamy działanie całej drogi, w tym odczyty urządzenia, generowanie mowy i powrót do bezczynności. Skrypt nie jest sędzią prawdziwości odpowiedzi. Wyniki porównujemy oddzielnie. Pytania wpisane przez ADB są bez polskich znaków. W próbie głosowej nagranie Pauliny trafiło przez gRPC do wirtualnego mikrofonu AVD. Pliki WAV są nagraniami wyjścia emulatora, wraz z ciszą i sygnałami interfejsu.

| Sprawdzian | Obserwacja |
|---|---|
| Jeden plik 8 GB | [Ekran](ai-one.png) i [głos](ai-one.wav). Aktualny wynik zgadza się z odrębnym odczytem df na partycji danych. Dostępne ok. 9,578 GB, po zapisaniu zostałoby ok. 1,578 GB. |
| „A dwa takie same filmy” | [Ekran](ai-two.png) i [głos](ai-two.wav). Model odtworzył rozmiar z rozmowy, dobrał odczyt i ustalił liczbę egzemplarzy. Werdykt dla 16 GB wyliczył pomocnik na PC. |
| Głosowe „Ile mam procent baterii?” | [Syntetyczne wejście](phonePower.wav), [odpowiedź](ai-power.wav) i [ekran](ai-power.png). Bateria 100% według odrębnego dumpsys. |
| Ponowne pytanie po zmianie poziomu | [Głos](ai-refresh.wav) i [ekran](ai-refresh.png). Odczyt zmienił się na 37% zgodnie z wymuszonym stanem wirtualnej baterii. Kontrola odtworzenia początkowej pojemności w finally. |
| Dwa źródła | [Głos](ai-multi.wav) i [ekran](ai-multi.png). Zegar z AVD i wersja Androida, porównane z czasem systemowym i getprop. |
| Wiedza ogólna | [Głos o trybie samolotowym](ai-general.wav). Poprawnie nie wykonano odczytu. Ocena treści częściowo negatywna. Opis wyłączania Wi-Fi i Bluetooth pomija możliwość zachowania wcześniejszych ustawień. |
| Nieobsługiwana usługa | [Odmowa odczytu poczty](ai-no-mail.wav). Bez dostępu do Gmaila i bez narzędzi związanych z pocztą. |
| STOP podczas generowania | Anulowanie w logu serwera. Brak spóźnionej odpowiedzi w dwóch odczytach widoku, następnie [udany odczyt miejsca](ai-recovery.png). Nie mierzono czasu fizycznego naciśnięcia do ciszy. |
| Utrata pośrednika | Po zakończeniu wcześniejszej sesji pośrednika pytanie o czas dało [jawny błąd połączenia](ai-lost.png). Brak ukrytego powrotu do gramatyki lub wysyłki do innego dostawcy. |

### Pomiary ostatniej sesji

Jedno załadowanie modelu na PC przed powitaniem trwało 7084 ms. [Dziennik](ai-final.txt) zawiera osiem zakończonych odpowiedzi i jedno anulowanie. Pomiar zaczyna się na PC przy wejściu do adaptera i obejmuje generowanie oraz ewentualne odczyty z AVD. Nie obejmuje rozpoznawania mowy, przygotowania i odtworzenia głosu ani czasu od gestu użytkownika. Pierwszy fragment tekstu służy wyłącznie do pomiaru postępu. Aplikacja czeka na sprawdzenie pełnej odpowiedzi, zanim ją przeczyta.

| Miara | Prób | Średnia | P50 | Zakres |
|---|---:|---:|---:|---:|
| Zakończenie pracy adaptera | 8 | 804 ms | 749 ms | 606–1355 ms |
| Pierwszy fragment tekstu odpowiedzi | 6 | 601 ms | 588 ms | 535–702 ms |

Przy obu porównaniach miejsca werdykt przygotował kalkulator, więc czas pierwszego fragmentu modelu jest pusty. Anulowanie pominięto w obu miarach. Zbyt mało obserwacji dla P95. Koszt wywołań płatnych API wyniósł 0 zł. Nie mierzono energii zużytej przez PC.

## Kontrola jakości i naprawy

1. Pierwsza próba natywnego wywoływania funkcji lokalnego modelu nie ukończyła części odpowiedzi do limitu generacji. Rozdzielono plan i odpowiedź, wymuszając schemat JSON. W próbach z odczytami fikcyjnymi model podał 75% i 14:30 bez odczytów. Wprowadzono osobną kontrolę niektórych twierdzeń liczbowych i niezależną głosową informację, z czego skorzystano. Weryfikacja obejmuje m.in. formaty procentów i godzin, a nie wszystkie sposoby podawania faktów. Dla GB filtr sprawdza samo użycie źródła.
2. Model mylił GiB i GB. Pośrednik podaje GB dziesiętne z obcięciem do 0,001 GB oraz oryginalne bajty. W [kolejnym przebiegu](ai-qa3.txt) model poprawnie policzył dodatnią różnicę, ale odpowiedział „Nie”. Dawny test sprawdził obecność liczb i pominął tę sprzeczność. Po zmianie w [kalkulatorze](../../bridge/capacity.mjs) test wymaga także prawidłowych werdyktów w obie strony. Nadal można błędnie zinterpretować wielkość lub jednostkę. W OpenAI oraz pytaniach łączących różne odczyty nie użyto jeszcze tego kalkulatora.
3. [Próba na PC](../../benchmark/phone-probe.json) powstała po zamrożeniu pierwszego wariantu. Osiem nowych pytań po trzy powtórzenia z czystą historią, stałym urządzeniem fikcyjnym i bez podawania modelowi oczekiwanych narzędzi lub kryteriów. SHA-256 zestawu `5807ce4a0d5f3e6f4be03c4d5961035065da2629f5cda7e93012c7068b791b0d`. [Przed poprawką](ai-initial-probe.jsonl) zestawy narzędzi poprawne 24/24, znaczenie odpowiedzi według kryteriów 21/24. Trzy razy model nieprawdziwie potwierdził zakupy na liście. Żadna funkcja zapisu nie istnieje. Dodano klasyfikację zamiaru zapisu przed wykonaniem odczytów w Qwenie oraz sprawdzanie typowych potwierdzeń w obu adapterach. [Po poprawkach](ai-probe-final.jsonl) w ocenie koordynatora 24/24 według tych samych kryteriów. To regresja na ośmiu znanych pytaniach. Potrzebny nowy zestaw do wyboru modelu. Trzy powtórzenia tego samego pytania nie są niezależnymi przypadkami.
4. [Próba z opisem trybu samolotowego](ai-qa2.txt) przeszła kontrolę techniczną, ale model błędnie wskazał zwykłe telefonowanie i wiadomości jako dostępne funkcje. Inne odpowiedzi były zbyt kategoryczne. [Pomoc Google](https://support.google.com/pixelphone/answer/12639358?hl=pl) opisuje m.in. zachowanie Wi-Fi i Bluetooth po zmianach użytkownika. Nie używamy przykładu jako reguły w aplikacji. Problem jakości odpowiedzi ogólnych pozostaje otwarty.
5. Przy przeglądzie usunięto możliwość pominięcia komunikatu o chmurze po STOP, opóźnione zapisy ramek po anulowaniu w testowanych momentach, utratę miejsca na przycisk po długiej odpowiedzi i dziedziczenie klucza przez ADB. Zlikwidowano też pozostawianie procesów GPU po normalnym zakończeniu skryptu w Windows PowerShell. Zamykanie całej konsoli na siłę może pominąć sprzątanie.

6. Próba [Uruchom-AI.cmd](../../Uruchom-AI.cmd) przy wyłączonym AVD wykryła zbyt wczesną instalację. Skrypt startu Androida odziedziczył zmienną gotowości procesu Ollama z zakresu PowerShella. Po rozdzieleniu zmiennych i ponownym zamknięciu AVD sprawdziłem start od zera. Instalacja przeszła, system potwierdził ukończenie rozruchu, kanał pojawił się w ADB, a ekran pokazał „AI na PC” i „Gotowe”. W tej próbie interaktywnej nie naciskałem Mów.

## Testy powtarzalne

| Obszar | Wynik |
|---|---|
| Kompilacja offline i JVM | 101 testów w 10 klasach. 0 błędów lint, trzy ostrzeżenia aktualizacyjne AGP, Gradle i JNA. |
| [Android ART](ai-art.txt) | 115/115, czyli te same 101 i 14 testów odczytów i protokołu, dodatkowo spóźniona aktywacja STOP na prawdziwym widoku. |
| [Pośrednik i adaptery](ai-node.txt) | 53/53 testy na Node, w tym 23 testy adaptera Responses z atrapą, rozłączenia, budżet, kontrola danych, niespójny strumień i granice miejsca z dokładnością do bajtu. |
| [Infrastruktura oceny](ai-python.txt) | 28/28. |
| [Regresja czytnika](ai-long.txt) | W pierwszej kompilacji tej rundy 20 kolejnych zdań w 84,3 s w teście bez parowania. [Regresja językowa](ai-pilot.txt) na końcowych klasach nadal 27/28 scenariuszy i 42/43 tury. W e07 prośba o doprecyzowanie zamiast bezpośredniego wznowienia. |

APK w lokalnym archiwum `wydania/AccessOS-0.3.0-ai.1-debug.apk` ma numer 4 i ABI arm64-v8a oraz x86_64. Podpis v2 zweryfikowany, zipalign 16 KB bez błędów. SHA-256 kompilacji, kopii i wersji z emulatora `9974c09dd952c50f796a892cf97a1beeb59a8885ba3a7624a2f128f12c2e49ac`. Jedynie RECORD_AUDIO i VIBRATE. Brak uprawnienia INTERNET w APK nie wyklucza wysyłania danych przez pośrednika na PC w oddzielnym trybie. Archiwa 0.2.0 i 0.3.0-local.1 zachowały sumy.

## Zespół i odtworzenie

Pracował koordynator i trzech rzeczywistych subagentów z tego samego środowiska. Była to recenzja krzyżowa. A przygotował adapter OpenAI i testy, zweryfikował wspólny protokół i uzupełnił przypadki rozliczenia. B przygotował narzędzia Androida, testy odczytów i przewodu, odłożony zestaw pytań oraz recenzję interfejsu i cyklu życia. C zbudował serwer, walidację, kontrolę wybranych faktów i testy, próbował podważyć adaptery oraz uruchamianie. Koordynator odpowiada za kontrakt, lokalny model i jego plan, połączenie z AVD, ekran, głos, stan i anulowanie, kalkulator, integrację, skrypty, przegląd, wykonanie testów i ocenę wyników.

Z katalogu repozytorium po zamknięciu zwykłego AVD, na przygotowanym PC. Wymagania środowiska w [AGENTS.md](../../AGENTS.md). Model musi już być dostępny lokalnie. Poniższe polecenia nie wybierają OpenAI.

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline :app:testDebugUnitTest --rerun :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
node --test bridge/test/*.test.mjs
.\.local\qa\Scripts\python.exe -B -m unittest discover -s benchmark
.\benchmark\pilot\Run.ps1
.\tools\Start.ps1 -QA
.\tools\LocalChecks.ps1
powershell.exe -NoProfile -File tools/AudioCheck.ps1 -SamplesOnly
powershell.exe -NoProfile -File tools/LocalAI.ps1 -QA
powershell.exe -NoProfile -File tools/LocalAI.ps1 -Probe
```

Przed korzystaniem interaktywnym zamknąć ukryty AVD QA i uruchomić [Uruchom-AI.cmd](../../Uruchom-AI.cmd). Mikrofon człowieka, TalkBack, fizyczny S26 Ultra, skrót One UI, usługi prywatne, dwukierunkowa rozmowa w czasie rzeczywistym i opłacane API nie były przedmiotem tych prób.

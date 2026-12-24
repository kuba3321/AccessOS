# Mila 0.4.2 · nasłuch i przerwanie wypowiedzi

## Samodzielna obsługa

Po świadomym uruchomieniu rozmowy użytkownik powinien poczuć sygnał gotowości, powiedzieć po polsku „Podaj datę, nie, jednak godzinę” i usłyszeć odpowiedź na poprawione pytanie. Można wejść w słowo Mili, gdy telefon potrafi tłumić echo. Przy braku tej funkcji najpewniejszy sposób na kolejne pytanie to poczekać na koniec mowy i krótki odstęp. Do przerwania zawsze potrzebny jest również niezależny przycisk STOP.

W razie niewyraźnej wypowiedzi koordynator powinien głosowo poprosić o powtórzenie. Błąd mikrofonu kończy nasłuch. Po sprawdzeniu dostępu do mikrofonu użytkownik ponownie uruchamia rozmowę. Rozpoznanie fragmentu wypowiedzi nigdy nie uprawnia do wykonania zadania.

## Granice jednej wypowiedzi

- [MilaListen](../app/src/main/java/pl/accessos/MilaListen.kt) korzysta z istniejącego modelu i kolejki [PolishMic](../app/src/main/java/pl/accessos/LocalAudio.kt). Każdy nasłuch dostaje osobny rozpoznawacz i uchwyt anulowania. Start kolejnego unieważnia poprzedni. Model ładuje się poza głównym wątkiem. Mikrofon i dostarczona próbka QA są rozłączne.
- Sygnał mono 16 kHz, PCM16. Pierwsze próbki wyzwalają `onReady`. Rozpoznawacz przetwarza kolejne 40 ms dźwięku. Aplikacja odpytuje go o wynik cząstkowy co 80 ms. [MilaDialog](../app/src/main/java/pl/accessos/MilaDialog.kt) zastępuje wcześniejszą hipotezę i łączy wyłącznie zakończone fragmenty. Zwykle czeka na 720 ms ciszy. Kiedy Vosk wcześniej wykryje koniec fragmentu przy niskim poziomie dźwięku, pozostały czas oczekiwania skraca się do najwyżej 200 ms. Wartości są parametrami algorytmu, bez pomiaru opóźnienia głośnika.
- `onSpeech` poprzedza pierwszą przyjętą hipotezę lub wynik końcowy. Przychodzi najwyżej raz. Koordynator przerywa starą odpowiedź przez `interruptClip()`, zachowuje nadzór nad wyjściem dźwięku i nadal zbiera trwające pytanie. `speaking(text)` uruchamia ochronę przed echem po sygnale rozpoczęcia odtwarzania z odtwarzacza. Początkowe „Słucham” jest osobnym klipem po sprawdzeniu dostępności głosu, jeszcze przed uruchomieniem mikrofonu. Po zakończeniu lub przerwaniu klipu koordynator wywołuje `speaking(null)`.
- Jedynie pełny, niepusty `onFinal` jest wejściem do dalszej analizy. Jeśli próbki słychać, ale rozpoznanie się nie udało, wynikiem może być pusty tekst. Po samym echu lub ciszy nasłuch trwa do kolejnej wypowiedzi albo przerwania. Limit czasu sesji należy do koordynatora. Dwie sekundy bez próbek z urządzenia oznaczają błąd sterownika. Próbki o zerowej amplitudzie są prawidłowym odczytem.
- Wywołania interfejsu i powiadomienia używają głównego wątku. `stop()` unieważnia właściciela kolejki przed zatrzymaniem sprzętu. Osobny wątek wywołuje zatrzymanie nagrywania bez czekania na Vosk. Zasoby zwalnia właściciel odczytu. Zakończenie usuwa poprzednie zdarzenia przed przekazaniem wyniku, więc obsługa wyniku może od razu wznowić nasłuch.

## Echo, prywatność i dostępność

[DuplexRecorder](../app/src/main/java/pl/accessos/DuplexDevices.kt) prosi Androida o tor rozmowy, tłumienie echa (AEC) i szumu (NS), jeśli funkcje są dostępne. Włączenie efektu nie gwarantuje skuteczności. W czasie mowy Mili i przez 240 ms po jej końcu filtr wiąże wykrytą aktywność z treścią odtwarzanych komunikatów. Wymaga kilku ramek powyżej adaptacyjnego progu energii i potwierdzenia przez rozpoznawacz. Do przerwania w trakcie odtwarzania potrzebuje powtarzalnej hipotezy lub zakończonego fragmentu. Porównuje słowa, sąsiednie pary i część polskich form liczb. W trybie z AEC zwykłe pytanie musi zawierać przynajmniej dwa różne słowa spoza wzorca i uzyskać przewagę nad częścią wspólną.

Bez potwierdzonego AEC w czasie odtwarzania nową wypowiedź może rozpocząć tylko odrębne „stop”, „anuluj” albo „zatrzymaj”, jeśli tego słowa nie ma w wypowiedzi Mili. Po zmianie rozpoznania na inne polecenie taka hipoteza nie uprawnia do wykonania zadania. Słuchanie rozpoczęte i potwierdzone przed zapowiedzią może trwać po jej przerwaniu. Filtr może pominąć krótki wtręt lub odrzucić poprawkę z tymi samymi słowami. Przy błędach rozpoznania, mowie innych osób albo głosie czytnika możliwe jest przypadkowe przerwanie. Filtr nie rozpoznaje tożsamości mówiącego.

Ta część aplikacji nie zapisuje próbek, hipotez ani wzorców mowy w logach, plikach lub preferencjach i nie wysyła ich do sieci. Dalsza obsługa gotowego pytania należy do koordynatora. W panelu warto pozostawić przycisk STOP pierwszy w kolejności dostępnych akcji, bez przenoszenia fokusu na kolejne fragmenty rozpoznania. Nie należy ogłaszać każdej hipotezy przez czytnik. Ocena projektu opiera się na przeglądzie kodu. Nie uruchamiano TalkBacka.

## Weryfikacja modułu

Przed integracją na bazie `ec3323d` zakończono 238 testów JVM bez pominięć i błędów. Wśród nich było 15 prób [granic wypowiedzi i echa](../app/src/test/java/pl/accessos/MilaDialogTest.kt) oraz 8 prób [odczytu, STOP i ponownego startu](../app/src/test/java/pl/accessos/MilaListenTest.kt). Użyto sterowanych poziomów sygnału, podstawionych hipotez, testowego źródła PCM i kolejki wywołań. Pierwsze 12 prób po przygotowaniu interfejsów zawiodło zgodnie z oczekiwaniem, a po wdrożeniu przeszło. Kolejne przypadki obejmują opóźnione echo między klipami, szum, pytanie tuż po echu, przerwanie z zaległym wynikiem i wznowienie wewnątrz obsługi wyniku. Skompilowano testy Androida i kod wydania. Lint debug zgłosił 0 błędów i 6 ostrzeżeń poza plikami zmiany.

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin :app:compileReleaseKotlin
```

W oddzielnej próbie na izolowanym AVD należy podać przez `startPcm` istniejącą polską próbkę z wyłączonym mikrofonem PC. Sprawdzić kolejność gotowości, potwierdzenia mowy i końca. Powtórzyć z pasującym wzorcem echa, z innym komunikatem Mili oraz ze STOP przed końcem próbki. W przypadku echa nie powinno być nowego zadania. W przypadku przerwania sprawdzić brak dalszej starej odpowiedzi i poprawność nowej. Zachować rozróżnienie między testem bezpośrednio podanym PCM a nagrywaniem przez mikrofon i rzeczywistym echem głośnika. Do oceny tej ostatniej sytuacji potrzebna jest oddzielna próba sprzętowa.

W [konfiguracji Androida](../app/build.gradle.kts) pozostaje `com.alphacephei:vosk-android:0.3.75`. Sygnatury `acceptWaveForm(short[], int)`, `getPartialResult()`, `getResult()` i `getFinalResult()` zweryfikowano w lokalnym artefakcie dokładnie tej wersji. Context7 zwrócił dla `/alphacep/vosk-api` przykłady tylko dla 0.3.50. Nie zmieniano modelu ani zależności.

# AccessOS 0.3.0-local.1 • rozmowa przy przerwanej lekturze

23 grudnia 2026 r. · Android 16 AOSP, API 36, x86_64 · AccessOS_API36, 1080 × 2400 · bez TalkBacka, tryb samolotowy, Wi-Fi wyłączone · urządzenie wirtualne, wyłączony mikrofon PC.

**Wynik pierwszego etapu.** Na własnym ekranie można zatrzymać czytanie, poprawić wypowiedź, zapytać o fakty z przykładu i ich źródło, przejść do pomiarów temperatury i wrócić do przerwanego zdania. Wymaga świadomego użycia STOP i Mów. Dane i reguły odpowiedzi opracowano do fikcyjnego listu oraz dwóch przykładowych kart temperatury. Brak klienta sieciowego, kont, trwałej historii rozmów i rzeczywistych działań. Pełne kryteria [0.3.0](../../docs/PLAN-0.3.md) pozostają otwarte.

[Jak wypróbować](../../README.md#próba-bez-mikrofonu) · [Decyzje i ograniczenia](../../docs/adr/0004-pilot.md) · [Wersja 0.2.0](../0.2.0/README.md)

## Co faktycznie usłyszeliśmy

Pliki WAV to strumień wyjściowy emulatora z sygnałami interfejsu i czasem oczekiwania. Na wejściu były oddzielne polskie [próbki syntetyczne](../../tools/phrases.json) z Microsoft Paulina Desktop, podawane przez gRPC na wirtualny mikrofon. Rozpoznawanie na Androidzie przez AudioRecord i Vosk PL. Odpowiedzi generowała lokalnie Justyna przez Piper i sherpa-onnx. Odsłuchano całą lekturę oraz poniższe odpowiedzi. Przy niektórych słowach na początku zdania, np. „Potem”, pierwsza spółgłoska jest słabo słyszalna. Naturalność i wygoda dla użytkownika wymagają osobnego odsłuchu.

| Przebieg na emulatorze | Potwierdzony wynik |
|---|---|
| Przeczytaj wiadomość → STOP w zdaniu 3 → O której zaczyna się spotkanie? | [Dialog przez mikrofon](final-dialog.txt). Start o 18:30 mimo wcześniejszej godziny 17:00 w liście. |
| „Czytaj dalej, a właściwie o której mam tam być?” | [Przyjdź o 18:20](pilot-correct.wav). [Zakładka 3 z 20](pilot-arrival.png). Nie nastąpiło samoczynne wznowienie. |
| „Skąd wiesz?” | [Głos](pilot-fromWhere.wav) i [ekran](pilot-source.png) wskazują zdanie 5 ze startem oraz 6 z prośbą o przyjście dziesięć minut wcześniej. |
| Miejsce i termin potwierdzenia | Boczna brama, piątek w południe. Stan 3 z 20. |
| Salon → „A w gabinecie?” → „Jaka jest temperatura zadana w gabinecie?” | 21,5 °C w salonie. [Pomiar 19,5 °C](pilot-inOffice.wav) w gabinecie i [nastawa 22 °C](pilot-target.wav). [Ekran pomiaru](pilot-office.png) zachowuje zakładkę. |
| Prośba o wysłanie wiadomości do banku → powrót → zamknięcie → „Skąd wiesz?” | Nierozpoznane polecenie bez działania. [Powrót do zdania o bramie](pilot-return.wav), STOP w czwartym. Po zamknięciu brak źródła. Aplikacja nie ma zdolności wysyłania. To nie jest próba ochrony prawdziwej bankowości. |
| [Cała wiadomość](long-mail.wav) | [Wszystkie 20 zdań](final-full.txt) kolejno, w tym powtórzenie zdań 6 i 17. 84,3 s od zakończenia podawania komendy do wykrycia ekranu końcowego. Nagranie obejmuje także sygnały i początek próby. |
| [Sterowanie 0.2.0](final-mail.txt) | Zegar Androida, powrót, cofnięcie, pojedyncze zdanie, tempo i zamknięcie przeszły. Na zwykłym tempie sygnał zdania trwał 4,08 s, po zwolnieniu 4,61 s. |
| [Próba przycisków](final-buttons.txt) | Zmiana kart, pomiar, nastawa, [pytania o list](pilot-questions.png), powrót do sterowania i wyjście na ekran główny. Po powrocie „Powtórz” nie ujawnia poprzedniej odpowiedzi. |

Wstępna próba Vosk **na PC** dla „Jaka jest nastawa w gabinecie?” zwróciła „jaka jest na stałe w gabinecie”. Na emulatorze do próby głosowej wykorzystano drugie sformułowanie z tabeli, a „nastawa” była testowana przyciskiem tekstowym. Nie ma podstaw do uznania obu pytań za równie dobrze rozpoznawane.

## Próby anulowania

- [STOP zaraz po uruchomieniu](final-early.txt) przerwał powitanie przed pierwszym sygnałem głosu. Do kolejnej aktywacji 0 z 520 odebranych pakietów przekroczyło próg. Po trzech dodatkowych sekundach przycisk „Powtórz” dał [słyszalną odpowiedź kontrolną](pilot-early.wav) o braku wyniku. Pomiar ogranicza się do pakietów gRPC. Tę próbę z powitaniem uzupełnia osobny test zatrzymanego zegara z atrapą wyjścia.
- [Sterowanie](final-mail.txt) dało 172, 172, 140 i 141 ms. [Rozmowa](final-dialog.txt) dała 187 i 172 ms. Wspólny pomiar **n = 6, średnia 164 ms, mediana 172 ms, maksimum 187 ms**. Od wysłania dotknięcia przez ADB do ostatniego pakietu o szczycie powyżej 60 w PCM16. Skrypt wymagał aktywnej mowy w pobliżu STOP i sprawdzał ciszę po 500 ms do stwierdzenia pauzy. Mediana przekracza roboczy cel 120 ms. P95 pomijamy. Do oceny regresji względem 148,5 ms w czterech wcześniejszych próbach potrzeba więcej porównywalnych pomiarów.
- [Zwolnienie mikrofonu](final-mic.txt) sprawdzono trzykrotnie przez aktywny wpis pakietu w RecordActivityMonitor, dotknięcie STOP i ponowne odczyty stanu. Wartości po zaokrągleniu 78, 78 i 78 ms, średnia, mediana i maksimum 78 ms. To czas do zaobserwowania zmiany przez ADB. Wcześniejsza kompilacja dała 94, 109 i 125 ms. Po upływie poprzedniego okna nasłuchu nie pojawiła się odpowiedź, a nowa tura z pytaniem o salon przeszła.
- Na Androidzie [testowy APK](final-art.txt) uruchomił te same **94 testy**, które przeszły na PC, bez pominięć. Dodatkowo na prawdziwym widoku aplikacji spóźniona aktywacja ukrytego STOP i bezpośrednia druga aktywacja Mów nie otworzyły nasłuchu. Nie sumować powtórzeń tych samych testów jako osobnych przypadków.
- [Testy sesji](../../app/src/test/java/pl/accessos/PilotTest.kt) i [kontrola źródeł](../../app/src/test/java/pl/accessos/GuardTest.kt) używały atrap do awarii, przekroczenia terminu, zmiany okna i wersji, wyniku po STOP oraz powrotu po błędzie. Nie mierzono transportu ani opóźnień dostawców. [Próba z zegarem](../../benchmark/baseline/RepeatProbe.java) pokazała w 0.2.0 powtórzenie nieodtworzonego wyniku. Na obecnej wersji `replay_of_never_started=false`.

## Język i granice wyników

[Wyniki JVM](final-language.txt) używają tych samych [zapisanych hipotez Vosk](../../benchmark/baseline/wyniki.tsv). To porównanie decyzji w pierwszej turze, bez symulowania dodatkowych odpowiedzi po dopytaniu.

| Zbiór 20 wypowiedzi | 0.2.0 tekst | Pilot tekst | 0.2.0 po ASR | Pilot po ASR |
|---|---:|---:|---:|---:|
| Znane formy | 20 | 20 | 16 | 17 |
| Parafrazy | 0 | 20 | 0 | 19 |

Pary były znane podczas prac nad gramatyką. Słowa „wiesz”, „znów”, „w niej o zdanie” i „w nich się tylko o jedno zdanie i czytaj” nie zostały automatycznie wykonane jako pierwotne polecenia. Nie osiągnięto 18/20 w pierwszej turze starszych form po ASR. Nie sprawdzono jeszcze wskaźnika po jednym dopytaniu dla całej grupy.

W [dodatkowej serii](../../docs/review/pilot-jezyk.md) przed przekazaniem autorowi przykładów uzyskano **17/28 scenariuszy** i 30/43 tury. Po poprawkach na tych samych przykładach **27/28** i 42/43. Takie same sumy dała kompilacja końcowa. W ostatniej integracji e07 zmieniło odpowiedź na „Od którego miejsca?” z podpowiedzią dalszej lektury albo początku. Pozostało niezaliczone, bo oczekiwano od razu wznowienia. Dopytanie uznano za bezpieczniejsze po utracie interpunkcji w „nie, od początku”. Dla ogólnej oceny nadal potrzeba nowych przykładów.

**28/28 testów infrastruktury** w Pythonie, w tym kontrola par porównania, braku wzorców w danych wejściowych i zmiany treści po przygotowaniu. [Plan eksperymentu](../../benchmark/README.md) obejmuje 43 przypadki robocze i 17 rezerwowych, dwie konfiguracje i trzy powtórzenia. Przygotowano harmonogram lokalnie. Brak pomiarów skuteczności modeli na tych 60 przypadkach. Nie użyto żadnego API usługowego, kredytów ani klucza.

## Praca zespołu i granice wersji

- A przygotował planer i rozmowę. W [recenzji narzędzi](../../docs/review/pilot-narzedzia.md) wykrył możliwość otwarcia listu przy nieaktualnym źródle i kłopot z trasą między zdaniami. Zablokowano oba przebiegi. Przy niepotwierdzonej poprzedniej trasie nowy klip nie może zatwierdzić początku. Głośnik i początkowo nieznana trasa pozostają dozwolone w demonstracji.
- B wydzielił audio, nieblokujący odczyt i osobne anulowanie AudioRecord. [Recenzja sesji](../../docs/review/pilot-sesja.md) doprowadziła do poprawek przy STOP w trakcie sygnału, obsłudze awarii i nieaktualnej aktywacji.
- C przygotował narzędzia, próby negatywne i dodatkowy zestaw językowy. Koordynator zintegrował interfejsy, sesję, cykl życia, widok, kontrolę powtórzeń, testowy APK, obserwację emulatora i przygotowanie porównania. To recenzje krzyżowe w jednym zespole.
- Nie sprawdzano prywatnego odsłuchu, fizycznych słuchawek i głośnika, Samsunga, TalkBacka, mowy człowieka, otoczenia akustycznego ani dupleksu. STOP jest lokalny. Jednoczesne wejście głosem w słowo pozostaje poza pilotem. Reakcja na zmianę trasy może przyjść po pierwszej próbce.

## Odtworzenie na przygotowanym PC

APK `wydania/AccessOS-0.3.0-local.1-debug.apk` ma numer 3, podpis v2, ABI arm64-v8a i x86_64, tylko uprawnienia RECORD_AUDIO i VIBRATE. Zgodność SHA-256 z plikiem z emulatora i kompilacją potwierdzona, `0625290aaa78f3ba9f36c020ce785ac20cb8576e761ae905bf7ce2d834cd8724`. Weryfikacja wyrównania przez zipalign 16 KB przeszła. Lint zgłosił 0 błędów i trzy wskazówki aktualizacyjne AGP, Gradle i JNA. Oryginał 0.2.0 zachował poprzednią sumę.

Po zamknięciu zwykłego emulatora wykonaj poniższe polecenia z katalogu projektu. Wymagania środowiska są w [AGENTS.md](../../AGENTS.md). Tryb QA korzysta z przygotowanego AVD, działa bez okna i wymaga wyłączonego wejścia PC. Nie dotykaj emulatora w trakcie prób.

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline :app:testDebugUnitTest --rerun :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
.\benchmark\pilot\Run.ps1
python.exe -m unittest discover -s benchmark
.\tools\Start.ps1 -QA
.\tools\AudioCheck.ps1 -SamplesOnly
.\tools\Pilot.ps1
```

[Skrypt prób](../../tools/Pilot.ps1) przyjmuje również pojedynczą nazwę np. `-Checks dialog`. Przy uruchomieniu osobno po zmianie aplikacji najpierw użyj `-Checks art` do instalacji obu APK. Nagrania i zrzuty robocze lądują w `.local`. Po próbie przywróć zwykły emulator na tym samym porcie.

```powershell
if (@(adb.exe -s $serial emu avd name)[0].Trim() -ne $avd) { throw 'Unexpected AVD' }
adb.exe -s $serial emu kill
```

Kiedy testowy AVD zakończy pracę, uruchom [Uruchom.cmd](../../Uruchom.cmd).

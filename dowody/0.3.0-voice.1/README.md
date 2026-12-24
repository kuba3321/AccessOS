# AccessOS 0.3.0-voice.1 · próba rozmowy

23 grudnia 2026 r. · Android 16, API 36, AOSP x86_64, osobny emulator AccessOS_Flash_QA, Node 24.15.0. **Wynik lokalny pozytywny. Próba z usługami nadal otwarta.** Do dostawców modeli nie wysłano próbek ani żądań. Brak zużycia płatnych API. Mikrofon PC wyłączony. Włączony tryb samolotowy i wyłączone Wi-Fi w Androidzie. Kanał do komputera prowadzi przez ADB.

[Architektura i ograniczenia](../../docs/adr/0007-rozmowa.md) · [rejestr zdarzeń](voice-launcher.txt) · [nagranie wyjścia emulatora](voice-demo.wav) · [wynik kontroli APK](apk.txt)

## Co faktycznie zadziałało

Pojedyncze naciśnięcie Mów otwiera sesję po zapowiedzi. Pytanie o porównanie dysku z chmurą inicjuje dłuższą analizę. Podczas pracy pada drugie pytanie, o baterię. Android odczytuje stan z BatteryManager. Przygotowana odpowiedź kontrolna potwierdza odczyt, nie wypowiada wartości procentowej. Wynik analizy czeka na zakończenie odpowiedzi o baterii. Kolejna wypowiedź przerywa prezentację wyniku i słychać krótszą odpowiedź. Przycisk STOP zamyka kanał i mikrofon. Druga sesja bada STOP podczas jednoczesnego odtwarzania i oczekiwania na analizę. Kolejne próby sprawdzają wyjście do ekranu głównego i rozłączenie po ciszy.

- **Rzeczywiste elementy** obejmują nagrywanie przez AudioRecord, odtwarzanie przez AudioTrack, przesyłanie PCM w obie strony, parowanie, odczyt baterii, zdarzenia w aplikacji, sprawdzanie odpowiedzi, rozliczanie przykładowego zużycia, obsługę przerwań i zamykanie kanału.
- **Symulacja** obejmuje wykrycie mowy według poziomu sygnału, propozycje narzędzi, decyzję o delegowaniu, opóźnienie wyniku Sol, serwerowe zdarzenia WebSocket i strumień Responses API. [Scenariusz](../../tools/MockVoice.mjs) odtwarza kolejność, nie interpretuje słów. [Próbki wejścia i odpowiedzi](../../tools/voice-samples.json) wygenerowała lokalna Microsoft Paulina. W nagraniu wyjścia słychać tylko stronę asystenta. Cisza obejmuje czas podawania pytań. Nagranie nie jest próbką Tiny.
- **Dostępność** obejmuje głosową zapowiedź odbiorców, wibracje, sygnał po pierwszych próbkach mikrofonu, oddzielne węzły Mów i STOP oraz odsłuch, zmianę i reset preferencji. Zmienione wartości przetrwały restart aplikacji. Nie przeprowadzano testu z tatą, TalkBackiem, fizycznym mikrofonem PC ani na Galaxy. Brak systemowych efektów AEC i NS na tym AVD. Nie oceniono echa w pomieszczeniu.

[Ekran startowy](voice-home.png) · [nasłuch](voice-listen.png) · [analiza w tle](voice-battery.png) · [wynik](voice-analysis.png) · [po STOP](voice-stopped.png) · [zmienione preferencje](voice-style.png)

## Pomiary i kontrole

| Próba | Wynik | Dowód |
|---|---|---|
| Android na JVM | 125 z 125, 13 klas | [raport JVM](jvm.txt) |
| ART na emulatorze | 142 z 142, zero pominięć, dodatkowo test opóźnionego STOP | [raport ART](voice-art.txt) |
| Node | 131 z 131, w tym adaptery, bezpieczeństwo, przerwania i dostęp jednosesyjny | [raport Node](voice-node.txt) |
| Python | 28 z 28 testów infrastruktury benchmarku | [raport Python](python.txt) |
| Lint | 0 błędów, 3 ostrzeżenia o wersjach AGP, Gradle i JNA | [raport lint](lint.txt) |
| Android APK | Podpis debug v2, wyrównanie 16 KiB, zgodne SHA-256 kompilacji, kopii i pakietu na AVD. Uprawnienia RECORD_AUDIO i VIBRATE | [kontrola 405 wpisów](apk.txt) |
| Rozmowa i anulowanie | Przebieg wieloturowy, kontrola stanu po restarcie i przerwanie podczas analizy | [zdarzenia](voice-launcher.txt) i [STOP](voice-abort.wav) |
| Błędne sparowanie | Klient voice odrzucony przez serwer voice-test, bez otwarcia usługi ani nadawania PCM. Po przerwaniu trzeba było ponownie odsłuchać całe ujawnienie | [rejestr](voice-gate.txt), [zapowiedź](voice-cloud-notice.wav), [komunikat błędu](voice-disconnect.wav) |

ART powtarza 125 testów JVM i dodaje 17 specyficznych dla Androida. Liczb nie sumujemy jako odrębnych scenariuszy. Weryfikacja markerów w APK wykrywa znane wzorce, nie dowodzi braku wszystkich możliwych sekretów.

W [zarejestrowanym przebiegu](voice-launcher.txt) momenty na osi obserwatora PC podano w sekundach od startu skryptu. Analiza ruszyła w 77,31 s. Odczyt baterii wrócił w 83,61 s. Wynik pojawił się w 86,14 s. Android potwierdził odtworzenie odpowiedzi o baterii w 87,22 s i dopiero wtedy rozpoczęła się prezentacja wyniku. Przerwanie wystąpiło w 89,39 s. To weryfikacja kolejności, bez wniosków o szybkości modeli. Przy odrębnej próbie STOP od 450 ms po rozpoczęciu polecenia dotknięcia żadna obserwowana próbka wyjścia nie przekroczyła amplitudy 60 w PCM16. To próg kontrolny. Brak pomiaru akustycznego i percentyli.

## Co wykryto i naprawiono

- Zbyt wczesny sygnał mikrofonu, spóźniony alarm startowy i możliwość wznowienia pracy po STOP. Gotowość teraz zależy od PCM, a sesja i alarm mają własne identyfikatory.
- Niechciana możliwość odczytu lub kolejnego zadania podczas automatycznego powrotu z wynikiem. W tej turze dozwolone jest wyłącznie get_analysis. Wynik pozostaje dostępny po przerwaniu i można o niego dopytać.
- Pomijanie odpowiedzi osiągającej próg w liczniku odpowiedzi, utrata statystyk po STOP i niepełna blokada nowych żądań po wykryciu niezgodnego rozliczenia OpenAI. Regresje uruchomiono ponownie.
- Po szybkim zamknięciu AVD flaga dostępu do mikrofonu była przy kolejnym uruchomieniu włączona. Przywrócono ją do stanu wyłączonego. Po cofnięciu tymczasowego uprawnienia skrypt czeka teraz na utrwalenie zmiany i kontroluje wynik. [Próba odmowy](voice-gate.txt) i [powtórka po ponownym uruchomieniu AVD](voice-quick.txt) potwierdziły cofnięcie.

## Jak odtworzyć bez kosztów

Na przygotowanym komputerze w katalogu projektu [Testuj-Rozmowe.cmd](../../Testuj-Rozmowe.cmd) i wybór **OFFLINE** uruchamiają krótką próbę. Pełny przebieg można uruchomić poniższymi poleceniami. Wymaga istniejącego środowiska z JDK 17, SDK 36, AVD AccessOS_Flash_QA w .local/flash-qa-avd, wygenerowanego klienta gRPC, Node 24 oraz polskiej syntezy Microsoft Paulina. Skrypt nie tworzy brakującego emulatora i nie przejmuje zajętego portu.

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
node.exe --test bridge/test/*.test.mjs
.\.local\qa\Scripts\python.exe -B -m unittest discover -s benchmark
powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -Full
```

Dodatkową próbę odmowy wykonuje `.\.local\qa\Scripts\python.exe -I -B -u -X utf8 tools/VoiceCheck.py --reject-live` na oddzielnie uruchomionym, odizolowanym AVD 5578 z gRPC 8560 i zainstalowanym pakietem. Skrypt wymaga wyłączonego mikrofonu hosta. Po zakończeniu czyści plik parowania i własne przekierowanie ADB. Tryb bez parowania nadal uruchamia dotychczasowe demo. APK debug jest na tym PC w `wydania/AccessOS-0.3.0-voice.1-debug.apk` i nie trafia do Git.

## Pierwsza próba z usługami

1. Potrzebne są osobne uprawnienia do [Qwen3.8 Omni Flash Realtime](https://docs.qwencloud.com/models/qwen3-8-omni-flash-realtime) w Singapurze i [GPT-6.2 Sol](https://developers.openai.com/api/docs/models/gpt-6.2-sol) w OpenAI. Koszty i dostępność na konkretnym koncie nie były sprawdzane. Nie przesyłaj kluczy w rozmowie. Skrypt nie przechowuje ich w plikach. Klucze są dostępne w pamięci lokalnych procesów testowych. ADB i emulator uruchamiają się bez nich.
2. Przed potwierdzeniem przeczytaj [zakres regionalny QwenCloud](https://docs.qwencloud.com/developer-guides/getting-started/singapore-regional-access-information), [zasady przetwarzania QwenCloud](https://docs.qwencloud.com/developer-guides/security-compliance/data-security) i [zasady OpenAI](https://developers.openai.com/api/docs/guides/your-data). Singapur jest punktem odbioru danych. Zakres obliczeń zależy od projektu. Brak potwierdzenia czasu retencji QwenCloud dla konta. OpenAI ma ustawione store=false, ale standardowe logi ochronne mogą zawierać treści do 30 dni z wyjątkami. Brak gwarancji regionu UE.
3. [Testuj-Rozmowe.cmd](../../Testuj-Rozmowe.cmd) i wybór **API** pokazują warunki. Enter przerywa. Wpisanie **TEST QWEN SOL** oznacza zgodę na opisany zakres, oba serwisy i możliwe wydatki. Dopiero po tym pojawiają się dwa maskowane pola lokalne. Zaplanowano jedną sesję do 180 s. Lokalne progi wynoszą 0,05 USD na Qwena i 0,05 USD na OpenAI. Są ustawieniami próby, nie gwarantują maksymalnej opłaty. Połączenie lub przerwanie może kosztować nawet przy braku odpowiedzi. Porównaj faktyczne rozliczenie obu dostawców.
4. Skrypt podaje dwa syntetyczne pytania o porównanie kopii zdjęć i o baterię. Qwen otrzymuje dźwięk, ustawienia, ewentualne odczyty i wynik Sol. Do Sol może trafić tekst przygotowany przez Qwena. Wariant online nie ładuje scenariusza symulacji. Warunkiem zaliczenia integracji jest zlecenie analizy, zwrot wyniku, użycie odczytu baterii i potwierdzenie odtworzenia. Jeśli model nie wybierze tych narzędzi, zapisujemy nieudaną próbę bez automatycznego ponowienia.
5. Odsłuchaj lokalny plik `.local/voice-live.wav`. Sprawdź sens wypowiedzi i liczbę wobec wskazania AVD w konsoli, polską wymowę, tempo i zgodność odpowiedzi na oba pytania. To konieczne nawet po pozytywnym teście protokołu. Dalsza próba z fizycznym mikrofonem, prywatnymi danymi lub na urządzeniu rodziny wymaga osobnego uzgodnienia.

## Podział pracy

Trzech subagentów pracowało równolegle. Agent Android przygotował tor audio, testy urządzeń i recenzję cyklu życia. Agent głosu przygotował WebSocket Qwena, próbki protokołu, symulator oraz sprawdził specyfikację. Agent modeli przygotował obsługę Sol, rozliczenia i testy kontrprzykładów dla koordynatora. Prowadzący zintegrował Androida, ekran i pamięć preferencji, sterowanie rozmową, zabezpieczenia parowania, próby emulatora oraz poprawki po recenzjach. Recenzję krzyżową wykonali ci sami subagenci. Niezależna ocena rzeczywistych usług pozostaje do wykonania.

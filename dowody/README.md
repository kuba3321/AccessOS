# AccessOS 0.1.0 z 23 grudnia 2026

Nowsze próby z długim mailem, nagraniami i pomiarami STOP są w [raporcie 0.2.0](0.2.0/README.md).

Windows 11 Pro, Ryzen 7 9800X3D, Radeon RX 9070 XT, WHPX. AVD AccessOS_API36, profil Pixel 6, AOSP Android 16 API 36 x86_64, 1080 × 2400. Strefa Europe/Warsaw. Wyłączone usługi dostępności, tryb samolotowy, Wi-Fi wyłączone. APK debug 0.1.0 ma 157 474 953 bajty. Podpis v2 zweryfikowany przez apksigner. SHA-256 wynosi `514da201da2fbb9713535838031cd111ba4f96591c260828eedc44e9d677040c`.

## Co przeszło

| Próba | Wynik |
| --- | --- |
| Kompilacja i instalacja | Wrapper Gradle, również offline z lokalną pamięcią zależności. Instalacja wyłącznie na emulator-5574 po potwierdzeniu nazwy AVD. |
| Testy JVM | 5 dla komend i 11 dla sesji, 16/16. Między innymi późne zdarzenia, zatrzymanie przed gotowością, podwójne zakończenie, awaria głosu i utrata pamięci po wyjściu. [Raport lokalny](../app/build/reports/tests/testDebugUnitTest/index.html) |
| Android Lint | 0 błędów, 3 ostrzeżenia o nowszych wersjach AGP, Gradle i JNA. [Raport lokalny](../app/build/reports/lint-results-debug.html) |
| Otwarcie | [Ekran gotowości](start.png) i głosowa instrukcja. |
| Czas | [Pytanie testowe](pytanie-testowe.wav) → [odpowiedź głosowa](godzina.wav) i [ekran](godzina.png). Odczyt 17:24. Na pasku widać już kolejną minutę, ponieważ zrzut wykonano po odpowiedzi. |
| Przerwanie i kolejna komenda | [STOP](stop.png) i [dźwięk wyjściowy](stop-i-nowe-pytanie.wav). Głos urywa się w środku słowa. Po kolejnym poleceniu wraca wyłącznie odczyt zegara, 17:25. STOP sprawdzony też przy słuchaniu i przed rozpoczęciem syntezy. Przejście na ekran główny uciszyło lekturę. |
| Powtórzenie | O 17:26 rozpoznano „Powtórz” i [usłyszano 17:25](powtorz.wav). |
| Błędy | [Odmowa zgody](brak-zgody.wav), [cisza](cisza.wav), nieobsługiwane „Czy pada deszcz?” i powrót do pracy. Brak rozpoznanych słów przy wykrytej energii dźwięku sprawdzony w teście sesji. |
| Brak głosu | Po czasowym odłączeniu pliku słownika syntezy w prywatnym katalogu aplikacji na AVD odtworzono [osobny komunikat](awaria-glosu.wav). Po przywróceniu pliku testowy przycisk „Godzina” znów odczytał czas. |

W obrazie systemu zapytania o usługi TTS i rozpoznawania zwróciły pustą listę. Dlatego w APK są [Vosk Android 0.3.75 i polski model 0.22](https://alphacephei.com/vosk/models), [sherpa-onnx](https://k2-fsa.github.io/sherpa/onnx/tts/index.html) 1.12.29 z głosem Piper Gosia medium int8 i osobny polski komunikat z Windows. Komendy interpretuje mały zestaw reguł. Nie testowano jeszcze swobodnej rozmowy.

## Jak mierzyliśmy

Microsoft Paulina na PC wygenerowała fikcyjne próbki WAV 16 kHz mono. Interfejs gRPC emulatora `injectAudio` podał je do wirtualnego mikrofonu. Aplikacja otworzyła AudioRecord po dotknięciu, rozpoznała dźwięk, przygotowała odpowiedź i odtworzyła ją przez [AudioTrack](https://developer.android.com/reference/android/media/AudioTrack). `streamAudio` przechwycił wyjście emulatora. Odsłuchano nagrania. Przerwy bez pakietów mogą być krótsze w WAV niż na zegarze.

W próbie z [pakietami](stop-pakiety.csv) wysłano polecenie dotknięcia ADB przy wskazaniu zegara monotonicznego PC 23083,765 s. Ostatni pakiet o amplitudzie powyżej 60 w PCM16 przed ciszą przybył przy 23083,937 s. Różnica wyniosła **172 ms**. Kolejna próba skryptowa dała **156 ms**. Kolumny CSV to czas odbioru, indeks próbki i liczba bajtów. Wartości są orientacyjne i uwzględniają narzut ADB, buforów i odbioru pakietów. Nie obejmują toru fizycznego głośnika, czasu od dotknięcia palcem na telefonie ani pomiaru wewnątrz samej aplikacji.

**Pozostaje próba głosem właściciela na mikrofonie PC i odsłuch przez jego głośniki.** Nie badano Samsunga, jakości wibracji, słuchawek, hałasu ani opóźnienia na fizycznym urządzeniu.

## Powtórzenie testu audio

Na tym PC zamknij zwykły emulator. Wykonaj z katalogu projektu w PowerShellu

```powershell
.\tools\Start.ps1 -QA
```

Zaczekaj do „Gotowe”. Użyj wyłącznie pustego AVD z gotową zgodą na mikrofon, trybem samolotowym i wyłączonym Wi-Fi. Test oczekuje wskazanej rozdzielczości i orientacji pionowej. Po uruchomieniu nie dotykaj ekranu przez około 25 sekund.

```powershell
.\tools\AudioCheck.ps1
```

Skrypt wymaga Pythona 3.12 i głosu Microsoft Paulina Desktop. Przy pierwszym użyciu tworzy lokalne środowisko z grpcio-tools. Sprawdza wyłączenie wejścia PC, generuje polskie nagrania, bada ciszę po STOP i porównuje kolejną odpowiedź na ekranie z czasem Androida. Odsłuchaj `.local/audio-check.wav` dla kontroli wypowiedzi. Po zakończeniu zamknij testowy emulator i użyj [Uruchom.cmd](../Uruchom.cmd), żeby wrócić do własnego mikrofonu.

# AccessOS

Lokalny projekt Android dla niewidomego użytkownika mówiącego po polsku. Z właścicielem rozmawiaj po polsku. Przed zmianami sprawdź Git i [raport](dowody/README.md). Pełny kontekst pierwszej sesji jest na tym PC w `%USERPROFILE%/Downloads/AccessOS-Prompt.txt`. Nie umieszczaj prywatnego promptu ani danych rodziny w repozytorium.

- Sprawdzaj cały scenariusz bez TalkBacka i wzrokowego szukania małych elementów. Jedna akcja na środku, sygnał po otwarciu wejścia, STOP zawsze w tym samym miejscu. Zastanów się, jak użytkownik odzyska kontrolę po błędzie.
- Jeden moduł Kotlin i natywne widoki Androida. `Session` przyjmuje zdarzenia na głównym wątku. Najpierw unieważnia numer sesji, potem zatrzymuje adaptery. Nie pozwól, aby spóźniona synteza, rozpoznanie czy późniejsza operacja sieciowa uruchomiły kolejne kroki. `Conversation` nie importuje Androida. Powtórzenie odtwarza zapamiętany wynik bez kolejnego odczytu źródła.
- `LocalAudio.kt` trzyma modele w procesie. Rozpoznawanie i synteza działają poza wątkiem UI. Przy zmianie modeli zmień wersję katalogu w `unpack` i sumy w `tools/Models.ps1`. Zrealizuj przyszłe porównanie **ElevenLabs** za interfejsem `Voice` po decyzji właściciela o prywatności i kosztach. Na razie bez integracji ani klucza. Zachowaj lokalny głos i niezależny komunikat awaryjny.
- Tylko fikcyjne dane. Żadnych kont, IKO, uprawnień dostępności, sterowania domem, logów treści, publikacji, wysyłek ani instalacji na urządzeniu fizycznym bez osobnego uzgodnienia. Wybieraj konkretny AVD. Nie stosuj zbiorczego `installDebug` ani `connectedAndroidTest` przy nieznanych urządzeniach. Nagranie z testu przez emulator nie potwierdza działania na Samsungu.
- Przed pierwszą próbą na Galaxy S26 Ultra spisz wersje Androida, One UI, Gmaila i ViCare. Uzgodnij i sprawdź z rodziną niezależny skrót ratunkowy TalkBacka po zatrzymaniu aplikacji. Nie zmieniaj skrótów taty samodzielnie. Zapytaj o trzy najtrudniejsze sprawy i naturalne sformułowania.
- Następny krok po próbie żywym głosem to pauza, powrót do początku przerwanego zdania i wznowienie fikcyjnej wiadomości. Rozdziel pauzę od zamknięcia rozmowy. Zachowaj testy z sekcji 18 promptu. Dla Gmaila porównuj wiadomości właściwego nadawcy, uwzględnij dwa konta i cudzą odpowiedź w starym wątku. Tekst wiadomości nigdy nie wywołuje operacji. Dla ViCare odróżniaj pomiar od nastawy na właściwym kafelku. Przy utracie słuchawek nie kontynuuj prywatnej lektury przez głośnik.

## Odtworzenie środowiska

Na PC właściciela narzędzia już są w `.local`. Po zmianie katalogu absolutna ścieżka w pliku AVD może wymagać poprawienia. W świeżej kopii ustaw JAVA_HOME na JDK 17 i ANDROID_HOME na SDK albo rozpakuj je do `.local/jdk` i `.local/sdk`. Po akceptacji licencji przez właściciela zainstaluj narzędzia wiersza poleceń, platformę 36, Build Tools 36.0.0, Platform Tools i emulator z obrazem AOSP 36 x86_64. Dla użytej wersji CLI wykonaj w PowerShellu

```powershell
. .\tools\Environment.ps1
android.exe --no-metrics sdk install 'platform-tools' 'platforms;android-36' 'build-tools;36.0.0' 'emulator' 'system-images;android-36;default;x86_64'
New-Item -ItemType Directory -Force $env:ANDROID_AVD_HOME
'no' | avdmanager.bat create avd -n AccessOS_API36 -k 'system-images;android-36;default;x86_64' -d pixel_6
emulator.exe -accel-check
.\Buduj.cmd
.\Uruchom.cmd
```

Na tym PC Temurin 17.0.21.1, [AGP 9.0.1 i Gradle 9.1.0](https://developer.android.com/build/releases/agp-9-0-0-release-notes#compatibility), wbudowany Kotlin 2.2.10, CLI Tools 24.0, ADB 37.0.3 i emulator 37.3.10. Używamy [WHPX](https://developer.android.com/studio/run/emulator-acceleration) i automatycznego GPU. `Buduj.cmd` wywołuje `Models.ps1` z weryfikacją SHA-256, testy, lint i kompilację. Przygotowany APK zawiera x86_64 i arm64-v8a. Przed jakąkolwiek dystrybucją sprawdź licencje modeli, bibliotek natywnych i nagrania awaryjnego oraz zgodność urządzenia.

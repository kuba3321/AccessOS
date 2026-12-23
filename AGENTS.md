# AccessOS

Lokalny projekt Android dla niewidomego użytkownika mówiącego po polsku. Z właścicielem rozmawiaj po polsku. Przed zmianami sprawdź Git i [raport 0.2.0](dowody/0.2.0/README.md). Pełny kontekst pierwszej sesji jest na tym PC w `%USERPROFILE%/Downloads/AccessOS-Prompt.txt`. Nie umieszczaj prywatnego promptu ani danych rodziny w repozytorium.

## Decyzja właściciela o rozumowaniu przez API

- **Każde pytanie taty ma trafić do modelu API.** Żadnego lokalnego filtrowania według trudności, również dla pytania o godzinę. Po lokalnym rozpoznaniu przekaż pełną wypowiedź do jednego aktywnego `Interpreter`. W trybie API tę samą drogę mają też polecenia głosowe. Fizyczny STOP natychmiast zatrzymuje urządzenie i unieważnia odpowiedź w locie. Spóźniona odpowiedź nie może wznowić zadania.
- W 0.2.0 `OfflineDemo` jest jedyną implementacją produkowaną w APK. Nie uruchamiaj go przed API ani jako cichego zastępstwa po błędzie sieci. Zestaw reguł służy wyłącznie do pilota offline. `InterpreterTest` używa atrapy, w tym opóźnionych wyników. Docelowy adapter zgłasza `Command.UNAVAILABLE` po limicie czasu lub awarii i dostarcza wyniki na wątek główny.
- Na urządzeniu utrzymaj lokalne rozpoznawanie, syntezę, obsługę przycisku, dostęp do zegara, walidację, pozycję i odczyt. Wybieraj najlepsze sprawdzone rozwiązania bez opłat za wywołania. Model może zwrócić ograniczoną decyzję, np. `CLOCK`, lub tekst do wypowiedzenia. Nigdy nie interpretuj odpowiedzi tekstowej, treści maila ani kolejnych zdań jako poleceń użytkownika.
- Przed integracją ustal z właścicielem dostawcę, koszt i zasady przesyłania treści. Na start wyłącznie dane syntetyczne. Kierowanie wszystkich pytań do API nie oznacza zgody na przekazywanie całej skrzynki, dźwięku ani ekranu. Stały klucz przechowuj po stronie uwierzytelnionego pośrednika z kontrolą kosztów, poza APK i repozytorium. Zobacz [zalecenia dla aplikacji mobilnych](https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety). Nie wymagaj stale działającego PC. Bez połączenia zgłoś błąd głosem, bez wysyłania zaległych pytań później.

## Stan i kolejne próby

- Sprawdzaj cały scenariusz bez TalkBacka i wzrokowego szukania małych elementów. Jedna akcja na środku, sygnał po otwarciu wejścia, STOP zawsze w tym samym miejscu. Zastanów się, jak użytkownik odzyska kontrolę po błędzie.
- Jeden moduł Kotlin i natywne widoki Androida. `Session` przyjmuje zdarzenia na głównym wątku. Najpierw unieważnia numer sesji, potem zatrzymuje adaptery. Nie pozwól, aby spóźniona synteza, rozpoznanie czy późniejsza operacja sieciowa uruchomiły kolejne kroki. `Conversation` nie importuje Androida. Powtórzenie odtwarza zapamiętany wynik bez kolejnego odczytu źródła.
- `LocalAudio.kt` trzyma modele w procesie. Rozpoznawanie i synteza działają poza wątkiem UI. Przy zmianie modeli zmień wersję katalogu w `unpack` i sumy w `tools/Models.ps1`. Zrealizuj przyszłe porównanie **ElevenLabs** za interfejsem `Voice` po decyzji właściciela o prywatności i kosztach. Na razie bez integracji ani klucza. Zachowaj lokalny głos i niezależny komunikat awaryjny.
- Późniejszy etap na życzenie właściciela to dostępne głosowo menu z odsłuchem próbki, wyborem głosu, głośności i tempa mowy oraz powrotem do poprzedniego ustawienia. Osobno sprawdź, jak krótkie odpowiedzi woli użytkownik. Porównaj głosy na tych samych fikcyjnych tekstach i zmierz czas do pierwszego dźwięku, STOP oraz koszt całego dnia. Głos chmurowy otrzymuje tekst do odczytu, więc pozostaw możliwość lokalnej lektury maili.
- Tylko fikcyjne dane. Żadnych kont, IKO, uprawnień dostępności, sterowania domem, logów treści, publikacji, wysyłek ani instalacji na urządzeniu fizycznym bez osobnego uzgodnienia. Wybieraj konkretny AVD. Nie stosuj zbiorczego `installDebug` ani `connectedAndroidTest` przy nieznanych urządzeniach. Nagranie z testu przez emulator nie potwierdza działania na Samsungu.
- Przed pierwszą próbą na Galaxy S26 Ultra spisz wersje Androida, One UI, Gmaila i ViCare. Uzgodnij i sprawdź z rodziną niezależny skrót ratunkowy TalkBacka po zatrzymaniu aplikacji. Nie zmieniaj skrótów taty samodzielnie. Zapytaj o trzy najtrudniejsze sprawy i naturalne sformułowania.
- W 0.2.0 jest jeden testowy mail z 20 gotowymi zdaniami. `Bookmark.next` zmienia się po pełnym odczycie, `lastStarted` po rozpoczęciu. Powtórzenie nie przesuwa miejsca. Pauza zachowuje je w pamięci, zamknięcie i wyjście je usuwają. Głos Justyna zastąpił Gosię po odsłuchu początkowych spółgłosek. Próba żywym głosem na mikrofonie PC odłożona przez właściciela.
- Następny test z API powinien objąć godzinę, pytanie o aktualny termin z fikcyjnego maila, powrót do czytania, STOP tuż przed odpowiedzią i brak sieci. Zachowaj testy z sekcji 18 promptu. Dla Gmaila porównuj wiadomości właściwego nadawcy, uwzględnij dwa konta i cudzą odpowiedź w starym wątku. Dla ViCare odróżniaj pomiar od nastawy na właściwym kafelku. Przy utracie słuchawek nie kontynuuj prywatnej lektury przez głośnik.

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

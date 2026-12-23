# AccessOS 0.1.0

Pierwsza rozmowa po polsku na Androidzie. Aplikacja działa na pierwszym planie, bez konta i bez TalkBacka. Zna pytanie o godzinę, powtórzenie i odczyt fikcyjnej wiadomości.

## Próba na tym PC

1. Otwórz [Uruchom.cmd](Uruchom.cmd) dwuklikiem. Poczekaj na głos powitalny. Skrypt otwiera emulator AccessOS_API36, instaluje lokalny APK i restartuje aplikację. Jeśli emulator już działa, używa tego samego urządzenia.
2. Naciśnij **Mów** na środku ekranu. Przy pierwszym pytaniu systemu zezwól na mikrofon podczas używania aplikacji (*While using the app*). Ten krok może wymagać pomocy osoby widzącej. Na przygotowanym emulatorze jest już wykonany.
3. Pierwszy krótki dźwięk oznacza przyjęcie dotknięcia. Po **podwójnym sygnale** powiedz „Która jest godzina?”. Usłyszysz czas ustawiony w Androidzie. Przy pierwszej próbie przygotowanie mikrofonu trwa dłużej.
4. Po odpowiedzi znowu naciśnij **Mów**, poczekaj na sygnał i powiedz „Powtórz”. Nawet po zmianie minuty usłyszysz poprzednią odpowiedź.
5. Tak samo powiedz „Przeczytaj długi tekst”. W połowie zdania naciśnij ten sam przycisk, teraz **STOP**. Po zatrzymaniu możesz od razu zadać następne pytanie.

STOP działa też w czasie uruchamiania, słuchania i przygotowywania odpowiedzi. Mikrofon nie słucha podczas mówienia aplikacji. Głosowe „stop”, pauza i „czytaj dalej” są jeszcze przed nami. „Powtórz” po przerwaniu lektury zaczyna ją od początku. Przejście do innej aplikacji czyści pamięć rozmowy.

**Jeśli jest cisza**, spróbuj przycisku „Godzina” w sekcji „Test bez mikrofonu”. Gdy głos działa, sprawdź w emulatorze **⋯ → Microphone → Enable Host Microphone Access** oraz domyślne wejście i zgodę dla aplikacji klasycznych w Windows. Zobacz [instrukcję emulatora](https://developer.android.com/studio/run/emulator-extended-controls#microphone). Jeśli nie słychać nawet powitania, sprawdź wyjście dźwięku Windows i głośność multimediów Androida. Po odmowie uprawnienia dostępny jest przycisk „Otwórz uprawnienia”. Przy awarii syntezy aplikacja korzysta z osobnego nagrania. Awaria głośnika lub wyciszone multimedia uniemożliwią także odsłuch tego nagrania.

## Prywatność

Przyznane uprawnienie mikrofonu pozostaje dostępne do cofnięcia w ustawieniach Androida, w zakładce Aplikacje → AccessOS → Uprawnienia. Aplikacja uruchamia pojedynczy nasłuch po dotknięciu, do 8 sekund od otwarcia wejścia. Nie zapisuje nagrań ani transkrypcji. Podczas testu dostęp do mikrofonu PC można wyłączyć w emulatorze. Skrót uruchamia nowy emulator z włączonym przekazywaniem mikrofonu.

APK deklaruje tylko mikrofon i wibracje. Nie ma uprawnienia do internetu, dostępu do ekranu, poczty ani sterowania telefonem. Oba modele są w APK. Pobrania zależności dotyczą kompilacji na PC. Materiały w [dowodach](dowody/README.md) to oddzielne zapisy prób na syntetycznej mowie.

## Kompilacja

Na tym komputerze uruchom [Buduj.cmd](Buduj.cmd), a potem [Uruchom.cmd](Uruchom.cmd). Wynik to [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk). Zmiana kodu wymaga ponownego zbudowania. Narzędzia i modele są w ignorowanym katalogu `.local`. Nie zmieniaj globalnej Javy. Na tym PC po pierwszym pobraniu można też wykonać w PowerShellu

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline testDebugUnitTest lintDebug assembleDebug
```

[Raport testów i odtworzenie próby audio](dowody/README.md) · [Dalsza praca i środowisko](AGENTS.md)

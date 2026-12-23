# AccessOS 0.3.0-local.1

Lokalna próba rozmowy po polsku. Działa na pierwszym planie bez konta i dostępu do sieci. Możesz przerwać lekturę, dopytać o szczegóły i wrócić do zdania. Dostępne są **jeden fikcyjny list o spacerze w ogrodzie** i **dwie przykładowe karty temperatury**. Obsługę języka zapewnia ograniczona gramatyka. Aplikacja nie pobiera poczty i nie sprawdza rzeczywistej temperatury.

[Wyniki, nagrania i granice próby](dowody/0.3.0-local.1/README.md) · [Plan 0.3.0](docs/PLAN-0.3.md) · [Stabilny punkt odniesienia 0.2.0](dowody/0.2.0/README.md)

## Próba bez mikrofonu

Otwórz [Uruchom.cmd](Uruchom.cmd) dwuklikiem. Poczekaj na koniec powitania albo przerwij je przyciskiem STOP. Dół ekranu zawiera przyciski **Test bez mikrofonu** korzystające z tych samych poleceń co mowa.

1. Wybierz **Czytaj mail**. Przy zdaniu „Spotkamy się przy bocznej bramie…” dotknij czerwonego **STOP** na środku ekranu. Widać pauzę na zdaniu 3 z 20.
2. Wybierz **Pytania**. Sprawdź **Start** (18:30), **Na którą?** (18:20) i **Skąd wiesz?**. Odczekaj do końca każdej odpowiedzi. Pozycja pozostaje na zdaniu 3. Wybierz **Sterowanie**, następnie **Godzina**, a po odpowiedzi **Dalej**. Usłyszysz trzecie zdanie od początku. Zatrzymaj lekturę w czwartym zdaniu.
3. Wybierz **Cofnij**. Znowu usłyszysz zdanie o bramie. Zatrzymaj je, a potem wybierz **Powtórz**. Jedno zdanie skończy się pauzą.
4. Wybierz **Zwolnij**. Usłyszysz potwierdzenie i lekturę w wolniejszym tempie. Naciśnij **STOP**, a potem **Zakończ**. Zniknie miejsce w wiadomości.
5. Gdy wiadomość jest zamknięta, wybierz **Pytania**, potem **Salon**, **A gabinet?** i **Nastawa**. W przykładzie czujnik w gabinecie pokazuje 19,5 °C, termostat jest ustawiony na 22 °C.

## Próba głosem

Przy pierwszym pytaniu systemu zezwól na mikrofon podczas używania aplikacji (*While using the app*). Po komunikacie o zgodzie trzeba nacisnąć **Mów** jeszcze raz. Ten krok może wymagać pomocy osoby widzącej. Na przygotowanym emulatorze zgoda jest już przyznana. Skrypt uruchamia AVD AccessOS_API36, instaluje lokalny APK i restartuje aplikację.

**Każde polecenie** zacznij przyciskiem **Mów** na środku ekranu. Po dotknięciu słychać pojedynczy dźwięk. Zacznij mówić po **podwójnym sygnale**. Pierwsze otwarcie mikrofonu może potrwać dłużej.

Podczas odtwarzania mikrofon jest wyłączony. Aby wydać polecenie w połowie zdania, najpierw naciśnij **STOP**, potem **Mów**. Odczyt zatrzymuje się bez dodatkowego komunikatu. Poczekaj na krótką wibrację i daj sobie pół sekundy przed następnym dotknięciem. Przypadkowe drugie dotknięcie w ciągu 320 ms jest ignorowane.

| Powiedz | Co usłyszysz |
| --- | --- |
| „Przeczytaj wiadomość” | Przykładowy mail od początku, w zwykłym tempie |
| „Czytaj dalej” | Lekturę od początku przerwanego zdania. Jeśli pauza wypadła pomiędzy zdaniami, zacznie się następne. |
| „Wróć o jedno zdanie” | Poprzednie zdanie i dalszy ciąg. Na początku pozostaniesz przy pierwszym zdaniu. |
| „Powtórz ostatnie zdanie” | Ostatnie rozpoczęte zdanie, tylko raz. Miejsce wznowienia pozostaje bez zmian. |
| „Zwolnij”, „Czytaj szybciej”, „Normalne tempo” | Krótkie potwierdzenie i dalszą lekturę od zapamiętanego miejsca |
| „Która jest godzina?” | Czas z Androida. Nie tracisz miejsca w wiadomości. |
| „Powtórz” | Ostatnią odpowiedź odtworzoną do końca albo pojedyncze rozpoczęte zdanie maila |
| „O której zaczyna się spotkanie?” | Obowiązujący termin spaceru w otwartym liście |
| „Czytaj dalej, a właściwie o której mam tam być?” | Proponowaną godzinę przybycia. Lektura pozostaje w pauzie. |
| „Skąd wiesz?” | Uzasadnienie ostatniej informacji z listu albo przykładowego termostatu |
| „Gdzie się spotykamy?”, „Do kiedy mam potwierdzić?” | Miejsce albo termin potwierdzenia. Można również pytać o załącznik i termin zgłoszenia pomocy. |
| „Jaka jest temperatura w salonie?”, potem „A w gabinecie?” | Kolejno dwa przykładowe pomiary. Po pytaniu bez pokoju wystarczy dopowiedzieć „Salon”. |
| „Jaka jest temperatura zadana w gabinecie?” | Ustawienie termostatu. Jeśli Vosk zniekształca słowo „nastawa”, użyj określenia „temperatura zadana”. |
| „Czytaj od początku” | Otwarty mail od pierwszego zdania, z zachowaniem tempa |
| „Pomoc” | Dostępne polecenia |
| „Zakończ” | Potwierdzenie zamknięcia. Późniejsze „Czytaj dalej” nie uruchomi lektury. |

Wyjście z aplikacji lub utrata fokusu dźwięku także usuwa pozycję, tempo i ostatnią odpowiedź. Po powrocie można od nowa otworzyć przykład. Gdy mail jest otwarty, przycisk **Powtórz** na karcie sterowania dotyczy ostatniego zdania. Na karcie pytań odpowiada głosowemu „Powtórz”.

**Jeśli jest cisza**, spróbuj przycisku „Godzina” w sekcji „Test bez mikrofonu”. Gdy głos działa, sprawdź w emulatorze **⋯ → Microphone → Enable Host Microphone Access** oraz domyślne wejście i zgodę dla aplikacji klasycznych w Windows. Zobacz [instrukcję emulatora](https://developer.android.com/studio/run/emulator-extended-controls#microphone). Jeśli nie słychać nawet powitania, sprawdź wyjście dźwięku Windows i głośność multimediów Androida. Po odmowie uprawnienia dostępny jest przycisk „Otwórz uprawnienia”. Przy awarii syntezy aplikacja korzysta z osobnego nagrania. Awaria głośnika lub wyciszone multimedia uniemożliwią także odsłuch tego nagrania.

## Kierunek 0.3.0

Docelowo AccessOS ma pomagać obsługiwać telefon głosem po polsku, z TalkBackiem i bez niego. W pierwszej próbie 0.3.0 sterowanie i odczyty są lokalne. Testy z atrapą modelu sprawdzają kierowanie wypowiedzi i anulowanie oczekiwania. Nie wybraliśmy jeszcze modelu, dostawcy głosu ani budżetu. Przycisk STOP działa na telefonie. Po osobnej zgodzie porównamy pełne przekazywanie wypowiedzi do modelu z rozumieniem części sterowania na urządzeniu, a także dwie drogi obsługi głosu.

[Raport i plan 0.3.0](docs/PLAN-0.3.md) · [Benchmark](benchmark/README.md) · [Warianty kosztów](docs/koszty.md) · [Projekt architektury](docs/architektura.md)

## Prywatność

Przyznane uprawnienie mikrofonu pozostaje dostępne do cofnięcia w ustawieniach Androida, w zakładce Aplikacje → AccessOS → Uprawnienia. Aplikacja uruchamia pojedynczy nasłuch po dotknięciu, do 8 sekund od otwarcia wejścia. Nie zapisuje nagrań ani transkrypcji. Podczas testu dostęp do mikrofonu PC można wyłączyć w emulatorze. Skrót uruchamia nowy emulator z włączonym przekazywaniem mikrofonu.

APK deklaruje tylko mikrofon i wibracje. Nie ma uprawnienia do internetu, dostępu do ekranu, poczty ani sterowania telefonem. Oba modele są w APK. Pobrania zależności dotyczą kompilacji na PC. Materiały w [dowodach](dowody/0.2.0/README.md) to oddzielne zapisy prób na syntetycznej mowie.

## Kompilacja

Na tym komputerze uruchom [Buduj.cmd](Buduj.cmd), a potem [Uruchom.cmd](Uruchom.cmd). Wynik to [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk). Zmiana kodu wymaga ponownego zbudowania. Narzędzia i modele są w ignorowanym katalogu `.local`. Nie zmieniaj globalnej Javy. Na tym PC po pierwszym pobraniu można też wykonać w PowerShellu

```powershell
. .\tools\Environment.ps1
.\gradlew.bat --offline testDebugUnitTest lintDebug assembleDebug
```

[Próby 0.2.0 i nagrania](dowody/0.2.0/README.md) · [Próby 0.1.0](dowody/README.md) · [Dalsza praca i środowisko](AGENTS.md)

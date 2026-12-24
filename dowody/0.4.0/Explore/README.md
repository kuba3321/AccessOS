# Mila Explore · odczyt nowych ekranów

[Porównanie z QwenCloud na tych samych zadaniach, nagrania i koszt](API/README.md)

24 grudnia 2026. Pixel z Google Play, Android 16, AVD AccessOS_Play_QA (5580) offline, bez kont. Lokalny Qwen3-VL 8B na PC. Oddzielny wariant debug. Nie było logowania, zdalnego API ani testu mikrofonu.

| Pytanie przekazane tekstowo | Obserwacja |
|---|---|
| „Ile mam zapisanych kontaktów?” | [Kontakty](Kontakty.mp4) · [kroki](Kontakty.txt). Po wcześniejszej pomyłce została otwarta karta Organize. W nowej próbie model sam wrócił na kartę Contacts i wybrał „No contacts yet”. Mila powiedziała po polsku, że lista jest pusta. Około 32 s. |
| „Czy w aplikacji Pliki mam coś w Pobranych?” | [Pliki](Pliki.mp4) · [kroki](Pliki.txt). Poprawny odczyt pustego folderu. |
| „Jak nazywa się dokument w folderze Pobrane?” | [Plik o nowej nazwie](Dokument.mp4) · [kroki](Dokument.txt). Operator przed próbą umieścił w pustym folderze plik z losowym numerem. Qwen wybrał prawidłowy wiersz Notatka-3263.txt. Odczyt objął również rozmiar i godzinę. |
| „Który dziś dzień według Kalendarza?” | Brak odpowiedzi. Google Calendar na tym AVD uruchomił ekran błędu usług Google przy dodawaniu konta. Usługa zatrzymała się na oknie spoza zakresu, bez powrotu do zadania. |
| „Jaki dziś dzień tygodnia i data?” | [Data](Data.mp4) · [kroki](Data.txt). Osobna próba na pulpicie. Etykieta „Thu, Dec 24” zgodna z zegarem Androida. Polska synteza wymaga lepszej odmiany liczebników. |
| „Jaką mam wersję Androida?” i „Jaki jest model mojego telefonu?” | [Wczesna próba na samych etykietach](Android.mp4) · [kroki](Android.txt). Ustawienia pamiętały przewiniętą listę. Mila otworzyła informacje o urządzeniu, następnie szczegóły Androida i odczytała wersję 16. Wróciła na poprzedni ekran i otworzyła Model. Drugi odczyt się nie udał. |

[Inna próba z błędem](Model.mp4) · [kroki](Model.txt). Z zapamiętanej strony Model poprawnie odczytano identyfikator emulatora, ale na kolejne pytanie o wersję Androida padła ta sama odpowiedź. W ostatnim przebiegu z obrazem próba odczytu modelu zakończyła się bez odpowiedzi.

Weryfikacja poza modelem dała Androida 16 i identyfikator sdk_gphone64_x86_64. W innych próbach z samym tekstem model mylił wersję z nazwą modelu i z opcją wyświetlacza. Pętla przewijania została zatrzymana. W próbach wizualnych zdarzały się rezygnacje oraz wyczerpanie limitu generacji. Przykłady wybrane spośród powtórzeń, po zmianach w kodzie i pytaniach. Nie wyliczamy z nich skuteczności.

## Zakres samodzielności

Operator przed próbami przygotowywał AVD i stan początkowy. W trakcie nagrania brak ręcznych kroków. W modelu brak przykładowej ścieżki, współrzędnych i odpowiedzi. Telefon daje do wyboru ograniczone działania dla czterech aplikacji oraz launchera. Dozwolone nazwy kontrolek są częścią kodu. [Usługa](../../../app/src/debug/java/pl/accessos/WalkService.kt) ponownie sprawdza ekran i odczytuje wskazany tekst. Wybrane angielskie etykiety oraz datę lokalizuje na telefonie. Nie wypowiada dowolnego tekstu wygenerowanego przez model.

[Tryb wizualny](../../../bridge/explore.mjs) używa obrazu emulatora przez ADB i drzewa dostępności. Obraz analizuje lokalny Qwen. Przy wyborze aplikacji używa też listy akcji bez obrazu. Nagrania są ciągłe, wzmocniono dźwięk. Zawierają dane emulatora, przechowywać lokalnie. Puste odpowiedzi bez dźwięku nie zawsze dają plik z audio.

Odtwarzanie eksperymentu wymaga `-PexploreQa=true`, usługi Mila Explore obok testowej NavService, `tools/AccessLive.ps1 -Mode explore` i `tools/PixelJourney.ps1 -Explore -Name <nazwa> -Questions <lista>`. Tylko na czystym QA bez kont. Po sesji zatrzymaj most i wyłącz Mila Explore. Nie używaj na telefonie osobistym.

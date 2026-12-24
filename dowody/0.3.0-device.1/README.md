# AccessOS 0.3.0-device.1 · raport z 23 grudnia 2026

**Aktualizacja po próbach z usługą** · [Qwen Realtime na emulatorze, trudna rozmowa i wykryte błędy](QWEN.md). Poniżej opisano także wcześniejsze próby lokalne.

**Stan wydania** — działający pilot odczytów i zabezpieczeń na Androidzie 36. APK debug wymaga sparowania z pośrednikiem na tym PC, żeby używać nowej ścieżki. Tag v0.2.0 i historyczne pakiety pozostały na miejscu. Wartości poniżej dotyczą opisanych prób. [ADR 0008 z diagramami i źródłami](../../docs/adr/0008-odczyty.md).

## Co można sprawdzić

Po podziale zapowiedzi i integracji zabezpieczeń ponownie wykonano [sześć prób na gotowym APK](final-offline.json). Symulator potwierdził 6 odtworzeń, 16 odczytów 14 rodzajów, dwa obliczenia, STOP i zakończenie sesji. Cofnięcie tymczasowego dostępu do mikrofonu przeszło kontrolę. Poniższe wcześniejsze czasy i zrzuty pozostawiono do porównania.

| Pytanie lub potrzeba | Zakres |
| --- | --- |
| Wyjście z domu | Stan baterii i ładowania, zewnętrzne zasilanie, oszczędzanie energii, zegar, data i strefa |
| Połączenie | Domyślna sieć, walidacja Androida, taryfowość, tryb samolotowy, przełączniki Wi-Fi i Bluetooth |
| Brak muzyki | Poziomy multimediów, alarmów i dzwonka, wyciszenia, tryb dzwonka, Nie przeszkadzać, dostępne rodzaje wyjść |
| Pamięć | RAM, sygnał niskiej pamięci oraz oddzielnie wolne miejsce na pliki, dodawanie sztuk i zmiana łącznej liczby |
| Telefon i aplikacje | Model, system, wybrane funkcje sprzętowe, widoczność Gmaila, Map, YouTube, Chrome i Sklepu Play oraz uprawnienia samego AccessOS |

Zakres rozszerzyłem z 13 do **14** odczytów, wydzielając własne uprawnienia aplikacji. Łącznie z obliczeniami i zakończeniem rozmowy wykorzystuje to 16 deklaracji. Nie ma uprawnienia INTERNET w APK. Po sparowaniu dźwięk i odczyty mogą opuścić emulator przez pośrednika na PC. Nie ma dostępu do zawartości aplikacji, kont, nazw akcesoriów i listy sieci. Test nie zmienia ustawień w imieniu użytkownika.

## Co sprawdziliśmy na Androidzie

[Test sześciu pytań](device-launcher.txt) na osobnym AccessOS_Flash_QA z wyłączonym mikrofonem PC, Wi-Fi i włączonym trybem samolotowym. Syntetyczną mowę podano przez gRPC do rzeczywistej ścieżki mikrofonu emulatora. Odpowiedzi to gotowe próbki Pauliny. [Symulator](../../tools/MockDevice.mjs) wybierał narzędzia według scenariusza. Sprawdziliśmy 16 fizycznych pomiarów obejmujących wszystkie 14 rodzajów odczytu, sześć potwierdzonych odtworzeń, zatrzymanie i cofnięcie tymczasowego uprawnienia do mikrofonu. Model nie podejmował tu decyzji.

| Tura | Odczyty i wynik techniczny | Pierwszy dźwięk w AVD |
| --- | --- | ---: |
| 1 | [Przed wyjazdem](device-offline-1.png) — bateria, pliki, sieć, druga grupa z zasilaniem | 234 ms |
| 2 | [Muzyka](device-offline-2.png) — głośność, wyjścia i Bluetooth | 234 ms |
| 3 | 1 × 6,5 GB, aktualny pomiar potwierdził miejsce | 203 ms |
| 4 | [Jeszcze dwie sztuki](device-offline-4.png) — nowy pomiar, 3 × 6,5 GB, zabrakło miejsca | 188 ms |
| 5 | Model, funkcje systemu, RAM i widoczność pięciu aplikacji | 234 ms |
| 6 | Zegar, stan Wi-Fi i własne uprawnienia przy aktywnym mikrofonie | 218 ms |

[Pomiary](device-offline.json) liczone od zdarzenia końca wypowiedzi po stronie symulatora do pierwszej próbki w pakiecie AVD przekraczającej próg 60 w PCM16. Średnio 218,5 ms, P50 226 ms, zakres 188–234 ms. Detektor symulatora wcześniej czeka na sekundę ciszy. Ten pomiar nie zawiera tej sekundy ani czasu wnioskowania rzeczywistego dostawcy. Nie wyznaczamy P95 na sześciu obserwacjach. Czas od zlecenia pojedynczego odczytu do odebrania wyniku średnio 3,56 ms, zakres 1–17 ms. Zegary ramek gRPC i raporty końca odtwarzania mają ograniczoną dokładność.

Wynikowy szczyt dźwięku był o około 26,5 dB niższy od próbki źródłowej we wszystkich sześciu turach. Występuje to także z syntezą lokalną. Nie ustaliliśmy, który element toru odpowiada za spadek, ani jak zachowa się Galaxy. [Oryginał](device-offline.wav) oraz [kopia do odsłuchu](device-offline-replay.wav) o skorygowanym poziomie. Bez zmian głośności systemu.

[Próba sprzeczności](device-evidence.txt) wstrzyknęła fałszywy procent po świeżym odczycie. Pośrednik nie zwolnił bufora. Android rozłączył sesję i [podał ostrzeżenie](device-evidence.png). Odsłuchałem [komunikat lokalny](device-evidence-replay.wav). W [próbie ujawnienia odbiorcy](device-notice.txt) przerwano informację, ponowiono ją od początku i sprawdzono odrzucenie niewłaściwego parowania przed otwarciem dostawcy.

## Rzeczywisty model lokalny

Na komputerze uruchomiłem qwen3-vl:8b przez lokalną Ollamę, bez dostępu do chmury. Plan i odpowiedź tekstowa powstawały w dwóch wywołaniach, na fikcyjnych danych. Użyto wspólnego kontrolera, symulowanego potwierdzenia audio i odrębnych schematów odpowiedzi dla Ollamy. To inny model i interfejs niż Qwen Realtime.

| Przebieg | Zgodny dobór narzędzi | Interpretacja |
| --- | ---: | --- |
| [Pierwszy](device-local.jsonl) | 7/12 | Przy dodatkowych filmach model podał narzędziu trzy sztuki po 1 GB, a użytkownikowi 13 GB. Obie wartości były nieprawidłowe. |
| [Po dodaniu przyrostu](device-retest.jsonl) | 10/12 | Model próbował podać przyrost i rozmiar jednocześnie. Walidacja odrzuciła próbę. |
| [Pierwsza dodatkowa seria](device-fresh.jsonl) | 8/8 | Niewłaściwe parametry rozmiaru i liczby plików pomimo właściwego wyboru funkcji. |
| [Wersja końcowa, zestaw podstawowy](device-final.jsonl) | 10/12 | Dwie blokady odpowiedzi, jedna odmowa przy rozmiarze zero. Pytanie o dodatkowe dwa filmy dało poprawne 19,5 GB oraz 7,5 GB niedoboru przy fikcyjnych 12 GB. Model ponownie podał rozmiar, więc nie spełnił ścisłego kryterium użycia pamięci. |
| [Wersja końcowa, zestaw dodatkowy](device-extra.jsonl) | 8/8 | Poprawny dobór narzędzi współistnieje z błędną datą, wnioskiem o braku sieci przy aktywnym Wi-Fi oraz zaprzeczeniem podłączeniu kabla mimo zasilania USB. |

W końcowych dwóch przebiegach **18/20 dotyczy wyboru narzędzi**. W pierwszym z nich odpowiedzi o Wi-Fi i Bluetooth zatrzymał filtr. W drugim błędy merytoryczne przeszły. Znane próby służą teraz do regresji. Zmieniały się zarówno instrukcje, jak i format dostępnych parametrów oraz kontrola zwracanej treści. Nie jest to ślepe porównanie. Czas całej próby na jedno pytanie z błędami i pierwszym uruchomieniem wyniósł średnio 2050 ms i 2569 ms, P50 1354 ms i 1602 ms. Pierwsze zadania trwały odpowiednio 10,22 s i 9,87 s. Nie rekomenduję modelu lokalnego do samodzielnych odpowiedzi dla taty.

## Weryfikacja wydania i recenzje

- [JVM](jvm.txt) — 137 testów. [ART](device-art.txt) — 166 testów, w tym 137 powtórzonych i 29 instrumentacyjnych. Żadnego pominięcia. Emulator zgłosił brak dostępnych systemowych efektów AEC i redukcji szumów.
- [Node](device-node.txt) i [Python](python.txt) obejmują testy kontraktów, granic zaufania i pomiarów. [Lint](lint.txt) ma zero błędów i trzy ostrzeżenia aktualizacyjne. [Kontrola APK](apk.txt) obejmuje podpis, wyrównanie 16 KB, sprawdzenie 405 wpisów i identyczny SHA-256 pakietu kompilacji, instalacji AVD oraz kopii w wydaniach.
- Na wcześniejszej kompilacji tego etapu przeszły też [stary wariant Qwen](device-old-qwen.txt) i [hybryda z atrapami](device-old-hybrid.txt), w tym przerwanie podczas analizy, powrót z wynikiem, stop, tło i cisza. Ich próby poprzedzały dodanie odczytu własnych uprawnień.
- Agent Android dodał dziewięć odczytów, manifest, testy i później zabezpieczył kolejność żądań po przeglądzie integracji. Agent modeli opracował rejestr, porównania miejsca, pamięć i lokalny benchmark. Wskazał ryzyko odtwarzania przed rozliczeniem i przypisywania opłat do złej tury. Agent głosu wdrożył kontrolę sprzeczności, uzgadnianie transkryptów i testy granic. Wskazał ryzyko wygaśnięcia starego odczytu podczas nowego pytania.
- Jako koordynator połączyłem Androida, pośrednik, tryby zgody, kontrolę odtwarzania i czasu, dodałem odczyt uprawnień, wejście w GB, rozszerzenie testów, przygotowanie nagrań, pomiary, uruchomienie i weryfikację. Zespół przeprowadził recenzje krzyżowe. Nie jest to niezależny audyt zewnętrzny.

## Granice wydania

Uruchomienie mechanizmu przez klawisz boczny, działanie na fizycznym Galaxy, TalkBack, ludzką mowę, hałas i sterowanie aplikacjami trzeba zweryfikować osobno. Pośrednik może zaakceptować zbędny dozwolony odczyt. Wąska kontrola sprzeczności nie dowodzi poprawności całej wypowiedzi. Błędne argumenty modelu mogą dać poprawną arytmetykę dla złego zadania. Nie ma jeszcze zgody na prywatne dane ani operacje na telefonie taty.

## Rozszerzenie o regularną ocenę modelu

Po zmianie priorytetu w trakcie prac zespół dodał osobną serię prób. Agent modeli przygotował [32 sceny po polsku](../../benchmark/daily-pl.json), agent głosu [weryfikację faktów](../../tools/DailyJudge.mjs), a agent Androida [zapis i usuwanie klucza przez Windows DPAPI](../../tools/QwenCredential.ps1). Sprawdził działanie skryptów i zabezpieczeń na fikcyjnym kluczu w osobnym profilu testowym. Ja połączyłem rotację, podawanie pytań przez mikrofon AVD, oceny z bieżących odczytów, archiwizację nagrań osobno dla każdego pytania i podsumowanie sesji. Zestaw ma 51 wypowiedzi. Obejmuje zmiany zdania, doprecyzowania, próby niedozwolonych działań i pytania wymagające rezygnacji z odczytu. Synteza na PC ogranicza reprezentatywność tej próby dla taty.

Pierwszy przebieg offline wykazał fałszywy koniec wypowiedzi po długiej pauzie syntetycznego głosu. Pozostawienie do 440 ms bardzo cichego sygnału wewnątrz jednej nagranej kwestii pozwoliło ukończyć powtórkę wszystkich pięciu tur. [Zapis testowy](daily-offline.txt). Symulator celowo odpowiada tu według osobnego scenariusza, dzięki czemu widać wykrywanie błędów doboru narzędzi. W pierwszej próbie uruchomienia wersji online zawiodła lokalna zapowiedź z limitem 20 s na fragment. Nie doszło do otwarcia usługi. Podzieliłem informację na zdania i ponowiłem test blokady przed mikrofonem. Ostateczny APK zawiera tę zmianę. Sześć podstawowych prób i test sprzeczności dotyczyły wydania sprzed podziału tej zapowiedzi.

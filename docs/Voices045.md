# Głosy Mili w prywatnym pilocie 0.4.5

**0.4.5-voice.2** · [Wdrożenie i próby](../dowody/0.4.5-voice.2/README.md). Pilot z Cloud Run w Warszawie, Qwen International i ElevenLabs Flash v2.5. Dostępne głosy to Elara, Hekate i Lira. Starsze opisy pracy lokalnej i oczekiwania na wdrożenie dotyczą wcześniejszych buildów. Nie zmieniaj abonamentu ani nie wysyłaj prywatnych danych w testach.

## Aktualizacja 0.4.5-voice.1

Właściciel wybrał pozostanie przy trzech głosach bez zmiany planu. W bibliotece ElevenLabs potwierdzono Elarę (Ada 3), Hekate (Ewa 3) i Lirę (Iga 1). Czwarty zapis został odrzucony z powodu limitu 3/3. Nie usuwaj głosów ani nie kupuj miejsc. Wszystkie 15 nagrań pozostaje w APK. Lokalny odtwarzacz `wydania/Mila.html` zawiera samodzielny zestaw 15 nagrań i sześć nowych wariantów „Słucham.”. Oba zestawy są prywatne, wyłączone z Git.

- Na koncie ElevenLabs wykonano trzy generacje Flash v2.5 po dwa warianty, z raportowanym kosztem po cztery kredyty za wariant. Przeprowadzono odsłuch. Chrome uruchomił i zatrzymał 21 nagrań. Nie przekazano żadnych wypowiedzi użytkownika ani danych telefonu.
- Na izolowanym Androidzie 16 sprawdzono odczyt podzielonej listy, odsłuch trzech próbek i STOP. Usłyszano koniec listy, choć Justyna niewyraźnie zapowiada m.in. Reę. W prywatnym APK bez adresu serwera głosem rozmowy pozostaje Justyna. Nie sprawdzono zdalnej rozmowy na urządzeniu ani TalkBacka.
- Weryfikacja offline objęła 193 testy serwera, 371 testów JVM i kontrolę sum 15 nagrań w podpisanym APK. Próba Mobile042 na emulatorze z atrapą serwera zakończyła się z 28 wpisami PASS, w tym voice_catalog dla pełnej listy 21 pozycji, listy trzech głosów z Justyną oraz odrzucenia duplikatów, błędnych wpisów i braku Justyny. Test strumienia na komputerze wykorzystał zapisane nagrania trzech głosów podzielone na pakiety. Nie był połączeniem z dostawcą.
- Po wdrożeniu [serwera](Backend042.md) użyj dla aktualnego klienta trasy `/v2/turn` do zmiany głosu, `/v1/voices` do potwierdzenia listy i `/v1/speech` do syntezy. Lokalny plik `.local/voices046/voices.env` zawiera wyłącznie powiązania ELEVENLABS_VOICE_ELARA, ELEVENLABS_VOICE_HEKATE i ELEVENLABS_VOICE_LIRA z identyfikatorami biblioteki. Nie jest kluczem. Nie dodawaj go do Git ani obrazu. Klucz tylko jako sekret serwera. Konto, region, retencja, limity znaków i przekazywanie odpowiedzi wymagają konfiguracji przed uruchomieniem. Nie uruchamiaj usług płatnych w ramach zgody na pozostanie przy trzech głosach.
- W sparowanym APK z dostępem do ElevenLabs i udzieloną zgodą wybierz **Głos Mili**, **Sprawdź głosy na serwerze**, imię, a po rozpoczęciu nagrania **Wybierz do rozmowy**. Przykładowa prośba w rozmowie to „Zmień głos na Elarę”. Przy braku potwierdzenia głosu aplikacja odrzuci zmianę. Odczyty danych telefonu nadal pozostają lokalne. Przed odbiorem sprawdź każdy głos na żywo, powrót do Justyny, STOP, ponowne otwarcie i cofnięcie zgody.

## Jak porównać nagrania bez internetu

1. Otwórz **Głos Mili**. Przycisk **Odczytaj głosy i moje wybory** odczyta głos rozmowy i imiona wybranych próbek. Jeśli niczego jeszcze nie zapisano, wymieni dostępne próbki. Możesz też posłuchać Justyny, która czyta odpowiedzi lokalnie.
2. Przewiń do **Próbki ElevenLabs**. Naciśnij imię, na przykład **Luna**. Justyna zapowie imię, po czym usłyszysz oryginalną próbkę. Gdy działa eksploracja dotykiem, przycisk ma etykietę „Posłuchaj. Luna”, a aplikacja pomija własną zapowiedź.
3. **STOP** w nagłówku przerywa zarówno zapowiedź, jak i nagranie. Ponowne naciśnięcie imienia zaczyna odsłuch od początku. Możesz od razu przejść do innego głosu. Po utracie wyjścia audio lub przejściu do innej aplikacji odsłuch się zatrzymuje. Sprawdź słuchawki i ponownie naciśnij wybrane imię.
4. Po rozpoczęciu nagrania naciśnij **Zapamiętaj głos Luna**. Usłyszysz potwierdzenie lub otrzymasz komunikat dla czytnika ekranu. Aby zmienić wybór, odtwórz inną próbkę z tej grupy i zapamiętaj ją. **Cofnij wybór głosu Luna** usuwa preferencję. Możesz zachować po jednej próbce z każdej grupy. Jeśli po zapisaniu Luny przerwiesz zapowiedź Seleny, nadal możesz cofnąć wybór Luny. Przycisk **Wróć** zamyka ekran.
5. Przy braku nagrań aplikacja wskazuje, że w tym wydaniu nie ma próbek do porównania. Wybór można cofnąć również po zmianie wersji aplikacji. Jeśli dźwięk jest zajęty lub plik nie daje się odtworzyć, sprawdź komunikat na ekranie. Po błędzie odtwarzania aplikacja nie uruchamia automatycznie kolejnego dźwięku.

**Zapamiętanie próbki pozostawia głos rozmowy bez zmian.** Nagrania pozwalają ocenić brzmienie pięciu projektów. Nie umożliwiają syntezy nowych odpowiedzi. Wybór pozostaje w telefonie. Nie tworzy głosu w bibliotece ElevenLabs i nie przyznaje dostępu do serwera.

## Piętnaście imion i te same nagrania

Imiona służą do porównywania próbek na telefonie. Kolejność odpowiada numerom z wcześniejszej galerii. Pliki oraz zapisane wybory zachowują dotychczasowe klucze.

| Grupa | Klucz | 1 | 2 | 3 |
|---|---|---|---|---|
| Ciepłe i spokojne | `ada` | Luna | Selena | Elara |
| Dojrzałe i głębokie | `ewa` | Diana | Kalisto | Hekate |
| Jasne i energiczne | `iga` | Lira | Wega | Astra |
| Miękkie i pogodne | `ola` | Leda | Miranda | Rea |
| Neutralne i wyraźne | `zosia` | Talasa | Dione | Asteria |

Przy powiększeniu pisma powyżej 110% lub na ekranie węższym niż 380 dp aplikacja układa pełne imiona pionowo. Na emulatorze Androida 16 z [czcionką 160 procent](../dowody/0.4.5/PionGlosy.png) sprawdzono ułożenie trzech imion i dostęp do STOP.

## Co sprawdziliśmy

[Odtwarzacz 0.4.5](../dowody/0.4.5/Glosy.html) używa tych samych plików co [galeria 0.4.2](../dowody/0.4.2/Glosy.html). W Chrome sprawdzono rozpoczęcie i przerwanie 15 rzeczywistych plików z lokalnego dysku. Weryfikacja obejmowała dwa niezależne źródła.

- Bezpłatny odczyt ElevenLabs `creative_get_voice_design_previews` zwrócił 10 pozycji przy zapytaniu o 15. Odczyt w dwóch partiach 10 i 5 potwierdził obecność wszystkich 15 identyfikatorów podglądów i adresów odsłuchu. W odpowiedzi nie było języka ani długości. Nie pobierano ponownie plików, nie zapisywano głosów na koncie i nie wykonywano nowych generacji.
- Lokalnie 15 różnych plików WAV zawiera mono PCM16, 24 kHz. Czas wynosi od 12,67 do 14,68 s. [Importer](../tools/Voices045.py) sprawdza każdą ścieżkę i sumę SHA-256 samych próbek PCM. Te sumy wykrywają podmianę względem lokalnej galerii. Nie dowodzą zgodności treści z tekstem ani tożsamości z nagraniem po stronie dostawcy. Pozostają aktualne [uwagi z wcześniejszego odsłuchu](Voices042.md), w tym pominięcia jednostki „złote”. Nie stosuj tych próbek do potwierdzeń finansowych.

W [ekranie głosu](../app/src/main/java/pl/accessos/MilaVoiceActivity.kt) i [katalogu](../app/src/main/java/pl/accessos/MilaVoices.kt) wybory próbek korzystają z odrębnych prywatnych preferencji `mila_previews`. Kluczem jest jeden z pięciu aliasów, a wartością liczba od 1 do 3. Wersja Android SDK projektu to 36, minimum 28. Odczyt Context7 wskazał [SharedPreferences.Editor](https://developer.android.com/reference/android/content/SharedPreferences.Editor), z dokumentacją bieżącą bez gwarancji zgodności wersji. Zapis przez `apply()` jest asynchroniczny i nie zwraca potwierdzenia zapisu na nośniku.

Otwieranie ekranu, porównanie i zapis ulubionego wariantu działają bez wysyłania treści i bez mikrofonu. W wersji ze skonfigurowanym, dozwolonym połączeniem oraz zatwierdzonymi próbkami rozmowy jest osobny przycisk **Sprawdź głosy na serwerze**. Uwierzytelnione `GET /v1/voices` sprawdza aliasy obsługiwane przez serwer. STOP anuluje oczekiwanie. Rozmowa głosem zewnętrznym wymaga osobnego mapowania biblioteki, zatwierdzonego pliku `mila42/<alias>/preview.pcm`, potwierdzenia serwera i zgody na przekazanie tekstu odpowiedzi. Numery ani pliki porównawcze `mila45` nie spełniają tych warunków.

## Przygotowanie zasobów prywatnych

Python 3.12. Wejście to wyłącznie `.local/voices042/compare/<alias><numer>.wav`. Narzędzie niczego nie wysyła. Nie wymaga pliku z identyfikatorami, klucza API, syntezy ani pobierania danych. Z katalogu głównego projektu wykonaj kolejno poniższe polecenia. Po błędzie zatrzymaj przygotowanie.

```powershell
python tools/Voices045.py check
python tools/Voices045.py install
```

Pierwszy krok sprawdza pliki źródłowe. Drugi przygotowuje `.local/voices045/assets/mila45/<alias>/<numer>.pcm`. Powtórzenie sprawdza gotowy katalog. Przy niezgodności lub obcych plikach narzędzie odmawia nadpisania. Zachowaj istniejący katalog poza drzewem zasobów i sprawdź źródło rozbieżności.

Opcja Gradle `-PvoicePreviews=true` włącza ten zestaw tylko dla wariantu `pilot`. Właściciel może użyć przełącznika `-VoicePreviews` w [lokalnym skrypcie pilota](../tools/PrivatePilot.ps1). Po kompilacji sprawdź katalog `assets/mila45/` w prywatnym APK.

```powershell
python tools/Voices045.py verify app/build/outputs/apk/pilot/app-pilot.apk
```

Bez tego przełącznika kompilacja pomija zestaw porównawczy. W ten sposób można wycofać materiały. Nie publikuj APK i nie włączaj nagrań do repozytorium.

## Próby do powtórzenia

- Przed zmianą w 0.4.4 katalog obsługiwał jedynie pojedynczy zatwierdzony plik na głos. Strona HTML po odświeżeniu przywracała domyślne propozycje. To wynik przeglądu źródeł.
- [Testy JVM](../app/src/test/java/pl/accessos/MilaVoiceTest.kt) sprawdzają wczytywanie próbek, odrębność preferencji, zmianę i cofnięcie, ponowne otwarcie z tym samym magazynem w pamięci, brak pliku, zmianę wyjścia i STOP na atrapie. [Testy importera](../tools/Voices045_test.py) obejmują oryginalny układ 15 pozycji z tymczasowymi bajtami, podmianę, dodatkowy plik i kontrolę archiwum. Te próby nie sprawdzają fizycznego odsłuchu.
- W oddzielnej próbie na izolowanym 5574 bez kont i sieci porównaj dwa głosy, przerwij w zapowiedzi i w środku nazwiska, zapamiętaj próbkę, zamknij aplikację i ponownie odczytaj wybory. Sprawdź cofnięcie i lokalną Justynę. Zmierz osobno czas do zapowiedzi, do pierwszego słowa oryginalnego nagrania i do ciszy po STOP. Porównaj nagranie z tekstem i stanem ekranu. Nie uruchamiaj testu TalkBacka bez nowego zlecenia.

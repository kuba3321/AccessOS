# AccessOS 0.6.0 · Android i obraz okna

25 grudnia 2026 · [Prywatny APK](../../wydania/AccessOS-0.6.0.apk) · [Instrukcja i wycofanie](../../docs/Uruchomienie060.md) · [Decyzja](../../docs/adr/0020-sterowanie-obraz.md) · [Adaptacja ARTEMIS](../../docs/Artemis060.md)

**Mila na polecenie głosowe otworzyła systemowy Zegar i po potwierdzeniu sama przełączyła go na stoper.** Odczytała zera bez uruchamiania pomiaru. Potrafi też poprosić o obraz okna i opisać jego wygląd. Jest to odbiór ograniczonego, prywatnego pilota. Nie udostępniać go tacie przed 1.0.

## Rzeczywiste próby

| Zadanie i odsłuch | Co udało się potwierdzić | Ograniczenia |
| --- | --- | --- |
| [Stoper](18-stoper.wav) · [przed](18-before.png) · [po](18-after.png) · [ślad](18-stoper.txt) | Przy syntetycznym polskim pytaniu o wskazanie bez uruchamiania Mila wybrała Zegar i zakładkę Stopwatch. Po pytaniu Mili operator nacisnął lewą część paska potwierdzenia Mili. Telefon nacisnął zakładkę, zebrał nowy widok, powiedział „zero zero” i wrócił. | Bez ręcznego wskazania elementu aplikacji. Wymaga dotykowej zgody. To nie jest w pełni bezdotykowa nawigacja. |
| [Kolor](19-obraz.wav) · [ekran](19-ref.png) · [ślad](19-obraz.txt) | Zegar otworzył się na innym widoku niż poprzednio. Model zażądał zdjęcia i opisał tło jako ciemnoniebieskie. Odsłuch i ręczna kontrola obrazu są zgodne co do koloru. | Mila ostrzegła, że to interpretacja. Głos odczytał też ukośnik. Pole evidence=false mówi o braku tekstowego potwierdzenia, pixels=stable o porównaniu wycinka. |
| [Napis pod ikoną klepsydry](20-napis.wav) · [ekran](20-ref.png) · [ślad](20-napis.txt) | Nowe zadanie. Qwen wybrał vision, odczyt z prostokątem read_image i wynik pokrywający się z węzłem w tym miejscu. Na ekranie widać TIMER. Android ponownie pobrał piksele. | Nie był to napis całkowicie nieobecny w drzewie. Polski głos niewyraźnie czyta angielskie wyrazy. Nagranie nie potwierdza literowania. |
| [Muzyka](11-muzyka.wav) · [ślad](11-muzyka.txt) | Wcześniejszy podpisany build D. Systemowy wybór utworu otwarty przez ACTION_PICK. Android udostępnił nagłówek „Choose music track”. Mila wybrała odczyt i wróciła. | Ekran zweryfikowano również podczas oddzielnego rozpoznania technicznego. Biblioteka pusta. Wymowa angielskiego trudna do zrozumienia. Bez odtwarzania i bez zmian plików. |
| [Awaria Kalendarza](09-kalendarz.wav) · [ślad](09-kalendarz.txt) | Wcześniejszy build C. Android otworzył AllInOneActivity. Proces Kalendarza przerwał ładowanie wydarzeń z NullPointerException w Event.kt. Mila nie oznajmiła znalezienia miesiąca. | Brak odczytu. Nie udało się automatycznie wznowić rozmowy. |
| [STOP](21-stop.wav) · [ślad](21-stop.txt) | Po rozpoczęciu oczekiwania na pierwszy krok modelu operator dotknął prawej części paska. W śladzie 18:58:25,937 zakończenie sterowania. Chmura później odnotowała ukończenie wywołania. Nie było spóźnionego kroku ani odpowiedzi. | To nie jest pomiar opóźnienia od dotknięcia. Serwer mógł już naliczyć koszt. |

Operatorem w tych próbach był koordynator. Do emulatora 5576 AccessOS_Cloud047 bez kont i ze sprzętowym mikrofonem PC wyłączonym trafiała mowa syntetyczna Pauliny. Scribe, Qwen3.8 Flash, serwer i aplikacje Androida były rzeczywiste. Informacja zwrotna pochodzi z lokalnej syntezy telefonu. Brak nowych syntez ElevenLabs. Wspólne odsłuchy zawierają wejście i wyjście z wyrównaniem głośności oraz zachowaniem przerw według czasu ramek emulatora. Osobno są pliki -in.wav i -out.wav. Synchronizacja jest przybliżona. Zdjęcia kontrolne wykonane przez operatora pozostały na PC, nie stanowiły wejścia modelu. APK sam pobierało obraz okna i łączyło się z chmurą, bez przekierowania ADB. Komputer uruchamiał emulator i aparaturę testową.

## Co nie przeszło za pierwszym razem

- Próba 01 zakończyła się przekroczeniem czasu wprowadzania głosu do emulatora, bez nagrania. 02 dotarła do obrazu, po czym telefon spróbował kontynuować zamknięte zadanie po zmianie widoku. Usunięto taką próbę kontynuacji. 03 zakończyła nasłuch bez wyniku. 04 utraciła aktualność przed zdjęciem. W 05, 08 i 12 zmiany okna blokowały potwierdzenie. System zgłaszał pojawienie się tymczasowego panelu około sekundę po otwarciu, zniknięcie około pięć sekund później oraz przesunięcie kontrolek. Settling60 czeka na stabilizację. Zachowano rygorystyczne sprawdzanie rewizji przed gestem.
- 06 i 17 rozdzieliły wypowiedź. W 06 Mila dopytała o cel, w 17 zabrakło odpowiedzi na skorygowane polecenie. W 07 serwer odrzucił plan, w 10 zmienił się układ. W 13 rejestracja zakończyła się przed odpowiedzią. W 14 zabrakło drugiego zdjęcia w terminie. Dodano jedno ponowne pobranie lokalne po braku odpowiedzi, z ponownym sprawdzeniem aktualności i bez ponawiania decyzji lub gestu. W 15 zgoda po zmianie minuty została odrzucona. [W 16](16-obraz-out.wav) model opisał obiekt zamiast podać cechę. Zmieniono kontrakt pola odpowiedzi. 19 i 20 to próby z nowym kontraktem. Różne widoki uniemożliwiają przypisanie całego efektu jednej zmianie.
- Scribe może rozciąć zdanie. Powrót do Mili wymaga nowego włączenia mikrofonu. W trakcie nawigowania działa dotykowy STOP. W 19 od znacznika final do rozpoczęcia weryfikowanej wypowiedzi upłynęło około 15,5 s, w tym około 7,2 s od zamknięcia mikrofonu do pierwszego zapytania ekranowego. Nie jest to pomiar akustyczny. W 18 samo oczekiwanie od decyzji o kliknięciu do przyjęcia ruchu obejmowało około 15,4 s wraz z zapowiedzią i reakcją operatora.
- Wykonanie gestu na podstawie obrazu wymaga jednoznacznego powiązania z opisaną kontrolką Androida, zgody i ponownej kontroli pikseli. Nie potwierdzono go na żywej aplikacji. Stoper użył ID z drzewa. Brak lokalnego OCR i dowodu niezależnej skuteczności na kontrolkach rysowanych bez tekstu. Nie przyznano dostępu do dowolnych aplikacji.

## Zakres techniczny

[Sterowanie](../../docs/Hands060.md) · [Obraz](../../docs/Vision060.md) · [Plan](../../docs/superpowers/plans/2026-12-25-android-vision.md).

Model otrzymuje dopuszczone aplikacje, dostępne operacje i identyfikatory bieżącego ekranu. Może wybierać otwarcie lub zmianę aplikacji, kliknięcie, przytrzymanie, przewijanie w czterech kierunkach, zastąpienie tekstu, przełącznik, suwak, wstecz, ekran główny, oczekiwanie, obraz, wskazanie obszaru, odczyt albo przerwanie. Skład zależy od stanu interfejsu. Nie udostępniamy dowolnego gestu po współrzędnych. Osobnych prób użytkowych wszystkich narzędzi nie wykonano. Operacje o istotnych skutkach pozostają poza zakresem. Brak testu na fizycznym Samsungu, z TalkBackiem i z wyłączonym PC.

Końcowy APK pl.accessos.pilot, wersja 0.6.0 (23), podpis v2 zweryfikowany, SHA-256 `2C8C4815B346A6416A3243F500D1B48BED697694438CC6A588B6EC71251EE5F4`. Próby 16–21 na tym APK. Po zakończeniu usunięto usługę z listy aktywnych, potwierdzono 0 i pustą listę, usunięto aplikacje AccessOS z profilu testowego i wyłączono emulator. Dodatkowo przeszły testy jednostkowe JVM (523), testy Node (276), lint debug oraz 87 testów na Androidzie w odrębnym debug APK, w tym odrzucanie nieaktualnych pikseli i spóźnionego wyniku po STOP. Testy z atrapami nie są próbami użycia aplikacji przez tatę.

## Koszty i serwer

mila-00013-x42 to punkt 0.5.0. mila-00014-ncm dodała sterowanie. mila-00015-zb5 obsługuje 100% ruchu w Warszawie po zmianie kontraktu obrazu. Obraz serwera sha256:2c869c611b3d8efc98538134ad9a594ad04a7385c20fbe5d31af2ed95771bcf8. Kontrola żądania bez autoryzacji zwróciła HTTP 401. Nie publikowano kodu ani pakietów.

Przyrost licznika deweloperskiego względem stanu przed próbami to 20 rozpoczęć zadań i 27 zapytań ekranowych, łącznie 47 zarezerwowanych wywołań. Przyrost rozliczonego kosztu modelu to 0,01652101 USD. Dla jednego wywołania brak pełnych danych, pozostała rezerwacja 0,00510038 USD. Scribe zwiększył licznik o 440 sekund, a TTS o zero znaków. To nie jest pełna faktura za usługi. Kwoty nie obejmują hostingu, dwóch budów ani rzeczywistej wartości kredytów mowy. Po próbach 207/300 wywołań dziennie i 327/6000 miesięcznie łącznie. Bez zmian abonamentów i wcześniejszych pułapów finansowych. Rezerwacje pozostają w liczniku. Dla zadania do 18 decyzji, 150 s oraz 0,04 USD na model. Do dwóch prób odzyskania widoku. Zadziałać może wcześniej również limit braku postępu.

## Zespół

- Agent 1 przygotował zdjęcie okna, weryfikację pikseli, łączenie OCR i drzewa oraz cel wizualny. Context7 do dokumentacji Androida, Superpowers do testów i przeglądu.
- Agent 2 przygotował kontrolę aktywnego okna, węzły, weryfikację i wykonanie operacji. Context7 do API Androida, Superpowers do testów. W recenzji wskazał m.in. zagrożenie przy powtórzonych etykietach.
- Agent 3 przeniósł mechanizmy Operatora, Checkera, Flash i ograniczanie starego kontekstu. Użył kodu ARTEMIS i Superpowers. W recenzji wskazał brak powiązania zgody z kolejnym żądaniem obrazu.
- Koordynator przygotował kontrakty, integrację głosu, politykę, serwer, weryfikację efektów, poprawki po recenzjach oraz próby. Superpowers do planu, podziału i weryfikacji. Praca na lokalnym źródle ARTEMIS. Nie instalowano ARTEMIS MCP. Scribe działał przez serwer aplikacji, nie przez wtyczkę Codex. Nie dodawano nowych integracji, modeli ani nowego frontendu.

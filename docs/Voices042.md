# Próbki i głos Mili w 0.4.2

## Pięć głosów do odsłuchu

[15 rzeczywistych nagrań w lokalnej galerii](../dowody/0.4.2/Glosy.html) powstało w pięciu zatwierdzonych generacjach [Voice Design](https://elevenlabs.io/docs/api-reference/text-to-voice/design) w modelu `eleven_ttv_v4`. Nazwiska i adres w próbkach są fikcyjne. Użyliśmy następujących opisów. Nie klonowaliśmy osób.

| Profil | Opis | Wybór zespołu |
| --- | --- | --- |
| ada | Polski głos kobiecy Mili. Ciepła, średnio niska barwa, spokojna intonacja. Naturalna polska wymowa nazwisk, dat, godzin, kwot i skrótów. | 3 |
| ewa | Polski głos kobiecy Mili. Dojrzała, głęboka barwa, precyzyjny sposób wypowiadania zdań. Naturalna polska wymowa nazwisk, dat, godzin, kwot i skrótów. | 3 |
| iga | Polski głos kobiecy Mili. Jasna barwa, energiczna intonacja i sposób wypowiadania zdań. Naturalna polska wymowa nazwisk, dat, godzin, kwot i skrótów. | 3 |
| ola | Polski głos kobiecy Mili. Miękka barwa i pogodna intonacja. Naturalna polska wymowa nazwisk, dat, godzin, kwot i skrótów. | 2 |
| zosia | Polski głos kobiecy Mili. Wyraźny, neutralny, lektorski sposób wypowiadania zdań. Naturalna polska wymowa nazwisk, dat, godzin, kwot i skrótów. | 2 |

Proponujemy Adę 3 do codziennej rozmowy ze względu na barwę i tempo. Ewa 3 jako jedyna wypowiedziała słowo „złote” przed groszami. Pozostałe 14 próbek ominęło tę jednostkę. To obserwacja z pojedynczego tekstu, nie miara niezawodności. Po odsłuchu dodaliśmy rozwijanie typowych polskich kwot do słów w adapterze syntezy, wraz z kontrolą budżetu po rozwinięciu. Normalizacja nie modyfikuje zapisanych podglądów. Wymaga odsłuchu na docelowych głosach. Nie stosować do potwierdzeń finansowych.

właściciel odłożył wybór wariantów. Bez wyboru nie zapisuj ich w bibliotece i nie dołączaj do APK. Po wyborze zgoda obejmuje maksymalnie 30 syntez poniższych tekstów z dostępnych kredytów, bez dokupowania. Nie obejmuje dowolnych wypowiedzi. Do tej pory 0 z 30. Próbki i identyfikatory podglądów są lokalnie, poza Git.

Wspólne wejście dla wszystkich wariantów

> Dzień dobry, tu Mila. Pan Grzegorz Brzęczek potwierdził spotkanie 12 maja o 15:30 przy ul. Łąkowej 8. Kwota wynosi 123,45 zł. Czy mam powtórzyć?

Podczas odsłuchu sprawdź brzmienie „Grzegorz Brzęczek”, „dwunastego maja”, „o piętnastej trzydzieści”, „przy ulicy Łąkowej osiem” i „sto dwadzieścia trzy złote czterdzieści pięć groszy”. Zaliczenie wymaga poprawnego znaczenia, a dopuszczalne są naturalne warianty gramatyczne. Osobno oceń nagranie z Voice Design i odczyt wykonany w docelowym modelu do rozmowy, bo ich brzmienie może się różnić.

## Lokalny import

[Importer](../tools/Voices042.py) wymaga Pythona 3.12. Nie pobiera próbek i nie inicjuje syntezy. Po zgodzie na wykorzystanie materiałów w lokalnym APK umieść zatwierdzone pliki w `.local/voices042/in/<id>/`. Dla każdego głosu wymagany jest jeden `preview`. Pozostałe pliki można uzupełniać przy kolejnych importach. Podaj jedno rozszerzenie dla każdej pozycji. Obsługiwane są `.pcm` bez nagłówka i `.wav` w formacie mono PCM16 little endian 24 kHz. Dla `.mp3` podaj w obu krokach `--ffmpeg` z bezwzględną ścieżką do zaufanego lokalnego FFmpeg. Program dekoduje wtedy materiał do tego samego PCM. Nie instalujemy dodatkowych narzędzi.

| Nazwa pliku bez rozszerzenia | Dokładny tekst |
| --- | --- |
| `preview` | Wspólny tekst powyżej |
| `listen` | Słucham. |
| `wait` | Już sprawdzam. |
| `search` | Szukam. |
| `cancel` | Anulowałam. |
| `confirm` | Potrzebuję Twojej zgody. |
| `offline` | Nie mam połączenia z internetem. |

1. Uruchom `python tools/Voices042.py review`. W `.local/voices042/review.json` powstanie spis plików, tekstów, sum źródeł i sum PCM. Próbki mają do 60 sekund, krótkie komunikaty do 10 sekund. Importer odrzuca m.in. te same bajty PCM przypisane do kilku pozycji, niewłaściwy format WAV i brak wyraźnego sygnału.
2. Dla każdego wpisu potwierdź zgodność z oryginalnym głosem ElevenLabs, zgodę na lokalny użytek, zgodność mapowania na serwerze i treść całego odsłuchu. Dopiero wtedy ustaw w nim `verified` na `true`. Suma kontrolna wykrywa zmianę po weryfikacji. Sama nie poświadcza pochodzenia ani znaczenia nagrania.
3. Uruchom `python tools/Voices042.py install`. Importer porówna wszystkie pliki z zatwierdzonymi danymi. Gotowy katalog `.local/voices042/assets/mila42/` zawiera wyłącznie zatwierdzone pliki PCM. Dopiero następna kompilacja z dołączonym źródłem zasobów `.local/voices042/assets` osadzi je w APK. Traktuj wynikowy APK jako prywatny.
4. Importer nie nadpisuje poprzedniego przeglądu ani pakietu. Przy kolejnej wersji zachowaj poprzednie `review.json` i katalog `assets` poza katalogiem zasobów, aby móc przywrócić poprzedni stan. Aby wycofać materiały, wyłącz mapowanie, przywróć lokalny głos i przygotuj nowy APK bez zasobów głosów.

## Odtwarzanie i wybór

[Ekran](../app/src/main/java/pl/accessos/MilaVoiceActivity.kt) zachowuje przycisk STOP w stałym nagłówku obok powrotu do ustawień. Dalej są aktualny wybór, odczyt listy, lokalna Justyna, profile z osobnymi przyciskami odtwarzania i wyboru oraz wspólny tekst. Odsłuch nie uruchamia mikrofonu. Wybór sygnalizuje informacja na ekranie, dotykowa odpowiedź systemu i lokalna zapowiedź. Przy aktywnej eksploracji dotykiem komunikat pozostaje w regionie aktualizacji dla czytnika. Utrata fokusu dźwięku, wyjście z ekranu i odłączenie słuchawek przerywają próbkę. Ponowienie wymaga działania użytkownika.

[Katalog](../app/src/main/java/pl/accessos/MilaVoices.kt) trwale pamięta tylko identyfikator wyboru. Po ponownym uruchomieniu czeka na aktualne potwierdzenie serwera. Brak pliku blokuje odsłuch i wybór danego głosu. Przy samej próbce można już jej słuchać. Wybór do rozmowy wymaga jeszcze wpisu w uwierzytelnionej odpowiedzi `GET /v1/voices`. Lokalna Justyna jest dostępna niezależnie od tej listy. Zapisany głos nie zmienia się sam przy utracie połączenia. Bez pliku krótkiego komunikatu metoda `clip` zwraca brak danych.

[Odtwarzacz](../app/src/main/java/pl/accessos/MilaVoiceStream.kt) używa Android SDK 36, minimum 28 i [AudioTrack](https://developer.android.com/reference/android/media/AudioTrack). Odbiera mono PCM16 little endian 24 kHz na jednym wątku producenta. Bufor jest ograniczony. STOP porzuca kolejkę i unieważnia zdarzenia oczekujące na wątku interfejsu. Wątek audio wywołuje pauzę i opróżnia bufor bez czekania na sieć. Odtwarzacz obserwuje wyjście również między pakietami. Początek oznacza przejście wskaźnika za pierwszą próbkę ponad ustalonym progiem, a koniec oznacza minięcie ostatniej ramki. Żadna z tych miar nie dowodzi fizycznego odsłuchu.

## Serwer i ograniczenia

[Adapter](../backend42/eleven.mjs) używa natywnego HTTP w Node 24, bez nowego SDK. Obsługuje [strumień mowy v1](https://elevenlabs.io/docs/api-reference/text-to-speech/stream) z modelem [eleven_flash_v2_5 dla języka polskiego](https://elevenlabs.io/docs/overview/capabilities/text-to-speech), `language_code=pl`, `output_format=pcm_24000` i wybranym głosem. Do dostawcy trafia tekst odpowiedzi. Adapter nie dokłada historii, nagrań ani zawartości ekranów. Limit to 450 jednostek UTF-16 w tekście, 60 sekund dźwięku i 60 sekund czasu żądania. Dalsza kontrola zgód, treści i kosztów leży po stronie hosta. Brak automatycznej ponownej próby i przełączania na inny model.

Wyłącznie serwer korzysta z następujących zmiennych. Brak kompletnej konfiguracji oznacza pustą listę głosów zewnętrznych. Klucza i identyfikatorów dostawcy nie wpisuj do Git ani do APK.

- `ELEVENLABS_API_KEY` jest sekretem dostawcy.
- `ELEVENLABS_VOICE_ADA`, `ELEVENLABS_VOICE_EWA`, `ELEVENLABS_VOICE_IGA`, `ELEVENLABS_VOICE_OLA` i `ELEVENLABS_VOICE_ZOSIA` wskazują różne zapisane głosy. Identyfikator jednorazowego podglądu nie służy do rozmowy. Adapter dopuszcza wyłącznie 20 znaków alfanumerycznych i odrzuca powtórzone mapowania.
- `ELEVENLABS_REGION` wymaga jawnego `global` dla zwykłego API z domyślnym przechowywaniem w USA albo `eu` dla izolowanego środowiska Enterprise w UE. [Rezydencja](https://elevenlabs.io/docs/overview/administration/data-residency) nie gwarantuje przetwarzania wyłącznie w tym obszarze.
- `ELEVENLABS_RETENTION` wymaga jawnego `standard` z włączonym zapisem u dostawcy albo `zero` z wyłączonym zapisem dla danego żądania, jeśli kontrakt to obsługuje. [Zero Retention Mode](https://elevenlabs.io/docs/eleven-api/resources/zero-retention-mode) wymaga potwierdzenia uprawnień Enterprise. Nie zakładamy takiej umowy ani okresu przechowywania. Nie przenosimy warunków syntezy na Voice Design.

[Cennik API](https://elevenlabs.io/pricing/api) w dniu weryfikacji 24 grudnia 2026 wskazywał dla Flash 0,04 USD za tysiąc znaków. Same krótkie komunikaty obejmują 96 znaków na głos. Dla pięciu głosów daje to 480 znaków i szacunkowe 0,0192 USD według stawki katalogowej. Odrębna synteza całego zestawu wraz z tekstem porównawczym to 1420 znaków i 0,0568 USD po rozwinięciu kwoty. To kwoty orientacyjne bez projektowania głosów, abonamentu, potencjalnych mnożników i podatków. Koszt Voice Design oraz warunki konta pozostają niepotwierdzone. [Nagłówek character-cost](https://elevenlabs.io/docs/api-reference/introduction/) informuje o rozliczanych znakach. Przy jego braku adapter zgłasza nieznany koszt. Anulowanie nie gwarantuje cofnięcia kosztu już rozpoczętej operacji.

## Dowody lokalne

- [Testy serwera](../backend42/eleven.test.mjs) uruchamia się przez `node --test backend42/eleven.test.mjs`. Wszystkie żądania są przechwytywane przez atrapy.
- [Testy importera](../tools/Voices042_test.py) uruchamia się przez `python tools/Voices042_test.py`. Operują wyłącznie na tymczasowych bajtach testowych. Nie odtwarzają mowy ani nie wywołują dostawcy.
- [Testy JVM](../app/src/test/java/pl/accessos/MilaVoiceTest.kt) uruchamia się po przygotowaniu środowiska projektu przez `.\gradlew.bat --offline :app:testDebugUnitTest --tests pl.accessos.MilaVoiceTest`. Atrapa wyjścia pozwala kontrolować moment odtworzenia sygnału i usterek. Ekran, prawdziwa trasa dźwięku i jakość mowy wymagają osobnego odbioru.

W pierwszej fazie, przed wygenerowaniem próbek, odczytano bezpłatny katalog instrukcji ElevenLabs oraz dokumentację dostawcy za pośrednictwem Context7 (`/websites/elevenlabs_io`). Dokumentację Androida sprawdzono u producenta. Nie sprawdzano kluczy, praw zapisu, syntezy, ścieżki dekodowania MP3 ani odsłuchu na urządzeniu.

## Scenariusz odbioru zaplanowany przed zmianą

Na początku wersja 0.4.1 ma lokalną Justynę i ustawienia tempa, ale nie ma listy pięciu oryginalnych próbek ani trwałego wyboru jednej z nich. To wynik przeglądu źródeł. Próbę należy powtórzyć po rejestracji ekranu przez koordynatora na izolowanym urządzeniu QA bez kont.

1. Otwórz głosy bez nagrań. Sprawdź, czy interfejs wymienia pięć profili, uczciwie zgłasza brak próbek i pozwala pozostać przy Justynie.
2. Przy lokalnych plikach i braku informacji z serwera odsłuchaj próbkę. Porównaj każde słowo, nazwisko, datę, godzinę, adres i kwotę z tekstem widocznym na ekranie. Odsłuch nie zmienia wyboru. Dla każdej próbki zmierz czas od dotknięcia do pierwszego słyszalnego słowa.
3. Przerwij w połowie nazwiska przyciskiem STOP, po czym powtórz od początku. Zmień wyjście, ukryj aplikację i odbierz jej fokus audio. Sprawdź ciszę i brak samoczynnego wznowienia w każdym przypadku.
4. Przy potwierdzonej mapie głosów wybierz jeden i ponownie otwórz ustawienia. Wybór powinien pozostać. Odłącz serwer. Brak gotowości musi być jawny. Przywróć lokalną Justynę i sprawdź, czy można ponownie wybrać głos po przywróceniu mapy.
5. Przy uszkodzonej próbce sprawdź komunikat błędu i możliwość powrotu do Justyny. Przy dużej czcionce sprawdź możliwość przewijania i dostępność STOP. Ocena etykiet i kolejności w kodzie nie zastępuje testu TalkBacka, którego nie uruchamiamy.

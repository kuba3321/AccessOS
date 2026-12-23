# 0.3.0-local · Kontrola źródła i potwierdzenia odtwarzania

23 grudnia 2026 r. W pierwszej migawce przeszło 30/30 testów [DemoToolsTest](../../app/src/test/java/pl/accessos/DemoToolsTest.kt), [GuardTest](../../app/src/test/java/pl/accessos/GuardTest.kt) i [VoiceEngineTest](../../app/src/test/java/pl/accessos/VoiceEngineTest.kt) na JVM 17 z Kotlinem 2.2.10. Dodatkowe próby poniżej opierają się na atrapach. Nie uruchamiano urządzenia.

| Priorytet i próba | Wynik pierwszej próby | Zalecenie |
|---|---|---|
| P1. W trakcie zdania nr 1 zmienić revision z 1 na 2, zakończyć klip i komunikat błędu. Bez przywracania źródła ponownie otworzyć list, przerwać, zapytać o start. | [Session](../../app/src/main/java/pl/accessos/Session.kt) wyczyściła zakładkę i zgłosiła „Zmiana źródła”. Ponowne otwarcie przekazało do głosu zdanie 0 z poprzedniego przykładu. [DemoTools](../../app/src/main/java/pl/accessos/DemoTools.kt) odrzuciło pytanie, do atrapy głosu trafił komunikat „Brak danych”. | Zastosować tę samą kontrolę wersji przed otwarciem i przy pytaniu. Zmiana numeru jest wymuszona w teście, wbudowany przykład ma stałą wersję. |
| P1 przed prywatną lekturą. W [ClipPlayback](../../app/src/main/java/pl/accessos/VoiceEngine.kt) podać trasę {5}, zakończyć klip, utworzyć kolejny i podać {9}. Osobno zmienić trasę w tym samym klipie. | Zmianę wykryto wyłącznie w jednym aktywnym klipie. Po znaczniku końca zdarzenie o nowej trasie też było ignorowane. | Porównywać trasę przez całą lekturę, w tym między klipami. Sprawdzić kolejność zmiany trasy i znacznika końca. Scenariusz zakłada brak osobnego powiadomienia systemowego o utracie słuchawek. |

[PolishVoice](../../app/src/main/java/pl/accessos/LocalAudio.kt) wykrywa pierwszą próbkę PCM powyżej progu bezwzględnego 60 i obserwuje postęp głowicy odtwarzania. Jeżeli znacznik końca przyjdzie pierwszy, kod przekazuje rozmiar klipu jako pozycję. Początek i koniec mogą wtedy zostać zgłoszone podczas jednego wywołania. To dowód postępu zgłoszonego przez odtwarzacz. Do oceny faktycznej słyszalności, utraty słuchawek i czasu do ciszy po STOP potrzeba osobnego pomiaru na wyjściu.

## Ponowna próba po poprawce źródła

[Conversation](../../app/src/main/java/pl/accessos/Conversation.kt) sprawdza teraz `DemoTools.permits` także przy otwieraniu. W tej samej próbie z wersją 2 głos nie dostał zdania z poprzedniej wersji, zakładka pozostała pusta, a pytanie o termin dało „Brak wiadomości”. Przeszło 31/31 testów trzech klas, w tym nowa regresja okna i wersji oraz powrót do właściwego źródła dopiero po jawnym otwarciu.

## Ponowna próba po poprawce trasy

Po wprowadzeniu wspólnego `TurnRoute` na czas tury przeszło 34/34 testów wymienionych klas. Przy wyjściu {5} w pierwszym zdaniu i {9} w następnym próba JVM wykazała zmianę. Gdy {5} zmieniło się na {9} podczas kontroli na znaczniku końca, anulowany klip nie zgłosił ani początku, ani sukcesu.

**Granica przed użyciem prywatnym.** Po znanej trasie {5} zasymulowano nowy klip zgłaszający wyłącznie pusty zbiór urządzeń, również przy znaczniku końca. Przy braku innych sygnałów o odłączeniu wynik to `started` i `done(true)`. Nowy odtwarzacz może przejściowo nie znać trasy, ale przed lekturą prywatną trzeba wymagać potwierdzonego bezpiecznego wyjścia. Samo sprawdzenie po uruchomieniu odtwarzania nie wyklucza ujawnienia jego początku.

**Po integracji.** [Regresja w PilotTest](../../app/src/test/java/pl/accessos/PilotTest.kt) wymaga potwierdzenia poprzednio ustalonej trasy przy sygnale i znaczniku. Poprawka nie gwarantuje prywatności pierwszej próbki ani początkowej trasy wyjścia. Zakres wciąż obejmuje tylko fikcyjne dane.

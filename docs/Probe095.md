# AccessOS 0.9.5 · Sprawdzenie okna i ustawienie kursora

Po wyłączeniu mikrofonu użytkownik może poprosić o sprawdzenie okna lub osobno o ustawienie kursora w pustym polu nazwy użytkownika. Samodzielnie obsługuje logowanie. Mila nie przyjmuje hasła ani kodu. STOP w panelu powrotu anuluje oczekiwanie. Przy braku potwierdzenia nie ma kolejnej próby ustawienia kursora bez nowej prośby.

## Granice odczytu

[Hands60.probe95](../app/src/main/java/pl/accessos/Hands60.kt) działa od Androida 14 przy aktywnej blokadzie nagrywania. Wywołujący musi potwierdzić zwolnienie nagrywarek, aktualny bilet, profil, zakres zgody, instalację i podpis. Kontrola obowiązuje też bezpośrednio przed akcją. Wymagane są odblokowany telefon, wyłączona pamięć podręczna usługi i jedno aktywne, pełne okno wskazanego pakietu bez nakładek. Bierne paski systemowe poza obszarem aplikacji są pomijane.

[Sprawdzenie](../app/src/main/java/pl/accessos/ReturnProbe95.kt) porównuje dwa bieżące odczyty struktury, ponieważ w czasie blokady zdarzenia nie zwiększają zwykłej rewizji widoku. Wykorzystuje klasy, identyfikatory zasobów, geometrię, hierarchię i flagi Androida. Nie pobiera wartości pól, opisów, brzmienia podpowiedzi, tytułów, błędów ani obrazu. Android sam dostarcza obiekty węzłów, które mogą zawierać te dane. Obiekty pozostają w obrębie wywołania. Kontrola odrzuca m.in. dialogi, WebView, nieznane klasy, klawisze wprowadzania danych, pola wrażliwe i niepełne drzewa.

- `WAIT` oznacza brak gotowego okna lub zmianę struktury przed akcją. Oczekiwanie ogranicza wywołujący.
- `BLOCKED` oznacza, że struktura nie spełnia warunków.
- `PUBLIC` oznacza kandydaturę do osobnego, świeżego odczytu z paskiem STOP i pełną kontrolą treści. Nie potwierdza logowania ani wykonania poprzedniej czynności.
- `FOCUSED` wymaga udanej akcji i potwierdzenia fokusu wejściowego po odświeżeniu pola. Nie oznacza otwarcia klawiatury, zmiany fokusu TalkBacka ani wpisania danych.
- `UNAVAILABLE` obejmuje też niepewny wynik po akcji. Po wysłaniu akcji kod nigdy nie zwraca `WAIT`.

## Ograniczony wybór pola

W lokalnym SDK 36 klasa [AccessibilityNodeInfo](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo) nie udostępnia metody `getAutofillHints`. Dlatego obsługiwany jest wyłącznie pojedynczy widoczny, aktywny `android.widget.EditText` z dokładnym identyfikatorem `<pakiet>:id/username`, zwykłym typem tekstowym i flagą [isShowingHintText](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#isShowingHintText()). To techniczna wskazówka pustego pola zależna od implementacji aplikacji. Inny edytor, także pole hasła lub kodu, powoduje odmowę. Jedyna akcja to [ACTION_FOCUS](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction#ACTION_FOCUS). Dokumentacja Android Developers dostępna również w Context7, bez potwierdzenia wersji indeksu.

[Testy JVM](../app/src/test/java/pl/accessos/Probe95Test.kt) obejmują decyzje na syntetycznej strukturze, zmianę okna, cofnięcie zgody i niepewny skutek. Pozostaje sprawdzenie zachowania samego Androida, odsłuchu i czasu reakcji na izolowanym urządzeniu za osobną zgodą. Błędne metadane aplikacji i zmiana widoku między kontrolą a akcją mogą pozostać niewykryte. W razie problemu wyłącz opcję ustawiania kursora i pozostaw obsługę użytkownikowi.

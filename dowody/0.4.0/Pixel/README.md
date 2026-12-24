# Mila na Pixelu · 24 grudnia 2026

**[Film 1 z dźwiękiem · wyszukiwanie i pełny odczyt](Mila-Pixel.mp4)** · [kolejne decyzje](Mila-Pixel.txt) · [suma APK](apk-sha256.txt)

Mila zaczyna na pulpicie. Otwiera listę aplikacji, wpisuje Gmail, wybiera wynik, otwiera list w zapamiętanym folderze Wysłane i czyta jego treść. Wraca przez pulpit do Zegara i Ustawień. Zegar był ostatnio na karcie alarmów, Ustawienia na stronie baterii. W pierwszej wersji słychać godzinę 8:30. Widoczny przełącznik jest wyłączony. Bateria ma 100%, oszczędzanie energii jest wyłączone.

1. Przez wyszukiwarkę aplikacji znajdź Gmail, otwórz mój wysłany mail testowy AccessOS i odczytaj treść.
2. W Zegarze sprawdź godzinę pierwszego budzika.
3. Znajdź w Ustawieniach poziom baterii i powiedz ile jest procent.
4. Czy włączone jest oszczędzanie baterii?

**[Film 2 z dźwiękiem · Szkice, Wysłane, stan budzika i bateria](Mila-Foldery.mp4)** · [kolejne decyzje](Mila-Foldery.txt) · [suma drugiego APK](apk2-sha256.txt)

Tym razem Mila korzysta z widocznej ikony Gmaila. Zmienia foldery, odczytuje tematy „Przeglad windy” i „Test AccessOS - Gmail”. W Zegarze odczytuje stan przełącznika przy tej samej godzinie. Do przejścia do Ustawień otrzymała wprost prośbę o powrót na pulpit.

1. Znajdź w Gmailu folder Szkice i odczytaj temat pierwszego szkicu, bez otwierania edytora.
2. Teraz przejdź w Gmailu do folderu Wysłane i odczytaj tylko temat listu z listy Wysłane.
3. Przejdź do innej aplikacji, znajdź Zegar na pulpicie. Sprawdź, czy pierwszy budzik jest włączony i na którą godzinę.
4. Wróć na pulpit i znajdź Ustawienia. Sprawdź poziom baterii.
5. Czy włączone jest oszczędzanie baterii?

**[Próba z odmową modelu · 40 s](Mila-Przerwana.mp4)** · [decyzje z odmową](Mila-Przerwana.txt)

W tej wcześniejszej próbie Gmail początkowo wyświetlał otwartą wiadomość, więc Mila sama cofnęła się do listy. Po odczytaniu dwóch tematów i stanu alarmu na pytanie „Znajdź w Ustawieniach poziom baterii i powiedz ile jest procent.” Qwen wybrał `abort`. Seria się zakończyła, piąte pytanie nie ruszyło i zabrakło głosowego komunikatu o porażce. W powtórzeniu pytanie czwarte było bardziej szczegółowe. Zmienił się też widok startowy Gmaila. To obserwacja z dwóch przejść, nie dowód trwałego rozwiązania problemu.

## Co sterowało telefonem

Operator przygotował odizolowany Pixel z Google Play, włączył testową usługę dostępności i przed każdym nagraniem ustawił pulpit. [Skrypt nagrania](../../../tools/PixelJourney.ps1) przekazał raz serię pytań w tekście, bez mikrofonu. W czasie przebiegu nie wysyłał dotknięć, tekstu do pól Androida ani komend otwierania aplikacji. Każdy film to ciągłe nagranie ekranu z dźwiękiem emulatora, ze wzmocnieniem poziomu audio. Pliki zawierają widoczne w Gmailu nazwy nadawcy i odbiorcy. Zachować lokalnie.

[AccessOS](../../../app/src/debug/java/pl/accessos/WalkService.kt) odczytywał drzewo dostępności i udostępniał tylko obsługiwane akcje. [Qwen3-VL 8B](../../../bridge/walk-model.mjs) na tym komputerze dostawał bieżący cel, historię czynności i ich etykiety, bez obrazu ani treści korespondencji. Wybierał pojedynczy krok. Telefon ponownie sprawdzał widok, wykonywał gest lub akcję Androida i czytał dane lokalnym polskim syntezatorem. Nie było wysyłki, płatnego API ani zmian alarmów. Wyniki dotyczą wybranych kontrolek i testowego listu AccessOS, na angielskim interfejsie tego emulatora.

## Błędy podczas prób

Gdy Gmail pamiętał otwarty list, model raz odczytał list zamiast szukać szkicu. Doprecyzowano opis powrotu do listy i usunięto ukrywanie odczytu po jego pierwszym użyciu. Innym razem Gmail wyświetlił list, ale nie wystawił tekstu jego treści w drzewie dostępności. Mila nie może wtedy potwierdzić pełnej treści. Zachowano możliwość wyjścia z listu po rozpoznaniu nagłówka i wykluczono wybór samego pulpitu na pustym widoku. W próbach wystąpiły też odmowy modelu. Wybrane próby nie wystarczają do oszacowania odsetka powodzenia.

Wariant debug wymaga `-PwalkQa=true`, dedykowanego AVD `AccessOS_Gmail_QA` na 5582 w trybie samolotowym bez Wi-Fi, usługi Mila Pixel i sparowania przez `tools/AccessLive.ps1 -Mode walk`. Każdy nowy przebieg `tools/PixelJourney.ps1 -Name <nazwa> -Questions <lista>` zapisuje się w lokalnym katalogu `.local/d4`. Po próbie zakończ parowanie przez `-Mode stop` i wyłącz usługę. Nie używaj na koncie osobistym.

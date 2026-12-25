# Mila 0.4.8 · przerwanie i prywatny odczyt

W [próbie 0.4.7](../dowody/0.4.7/README.md) „Poczekaj” przerwało głos po około 1,46 s od początku polecenia. To pojedyncza obserwacja. Nowy kod ma dwie wcześniejsze drogi wyciszenia zwykłej odpowiedzi przy aktywnym Scribe.

1. Po pierwszym rozpoznaniu telefon może załadować w tle używany już model Vosk PL. Gdy zaczyna się wypowiedź podczas odtwarzania, lokalny dekoder korzysta z tych samych ramek co Scribe. Dwie zgodne hipotezy o całym poleceniu przerwania mogą wyciszyć Milę przed odpowiedzią Scribe. Wymagane są potwierdzona energia głosu i brak czasownika w wypowiedzi Mili. Impuls, zwykłe pytanie i echo znanego polecenia nie wystarczą. Hipoteza z chmury ma pierwszeństwo. Przepełnienie kolejki 12 ramek kończy lokalne wykrywanie dla tej wypowiedzi. Lokalny dekoder nie ma dostępu do wykonania zadania.
2. Pełne polecenie przerwania w pojedynczej hipotezie Scribe może wyciszyć odpowiedź po 160 ms ciszy. Zmiana tekstu albo wznowienie mowy wycofuje oczekującą hipotezę. Tylko końcowy wynik Scribe może zakończyć rozmowę, wstrzymać ją lub stać się pytaniem. Przy niewyraźnym wyniku można usłyszeć prośbę o powtórzenie.

Telefon domyka wypowiedź po 400 ms ciszy przy 3–15 głośnych ramkach, 560 ms przy 16–23 i 840 ms od 24 ramek. Ramka trwa 40 ms. Krótkie polecenie zyskało 160 ms w detektorze. Przy dłuższym pytaniu zwiększono czas na poprawkę po 800 ms zawahania. To koszt dodatkowych 80–280 ms względem wcześniejszej wersji. Rzeczywisty czas całej odpowiedzi wymaga pomiaru.

## Prywatność i obsługa

Przy stanie „Odczytuję lokalnie” użytkownik może wybrać „Zakończ rozmowę”. STOP pozostaje pierwszy w kolejności dostępności. Na niskim ekranie instrukcja jest częścią opisu nagłówka. Znak po przejściu jest nieruchomy i nie reaguje na poziom dźwięku. Ograniczony ruch wyłącza też przejście. Użytkownik może ponownie rozpocząć rozmowę po powrocie do menu.

Osłona całkowicie pomija ramki podczas prywatnego odczytu i przez co najmniej 600 ms po nim. Nie trafiają też do dodatkowego dekodera. Po zmianie generacji osłony telefon odrzuca stare wyniki i rozpoczyna świeże nagrywanie przed kolejną transmisją. Po dotykowym STOP nie wznawia przechwytywania. Nie dodano logowania nagrań ani tekstu.

## Weryfikacja

Na bazie e493b37 testy najpierw ujawniły opóźnienie krótkiego polecenia, przedwczesne zakończenie dłuższego pytania, reakcję grafiki przy prywatnym odczycie oraz oczekiwanie na kolejny wynik rozpoznania. Po zmianie 402/402 testy JVM przeszły bez pominięć, w tym [8 nowych](../app/src/test/java/pl/accessos/Voice48Test.kt). Polecenie w oddzielnym katalogu roboczym z lokalnymi zależnościami to `gradlew.bat --offline -x checkSpeechModels testDebugUnitTest`. Przypadki używają syntetycznych poziomów i tekstów. Nie uruchamiają modeli, głośnika, usług, TalkBacka ani Samsunga.

Przed odbiorem porównać w tych samych warunkach „Poczekaj” podczas zwykłej odpowiedzi, cytat z tym słowem, samą odpowiedź bez użytkownika, poprawkę po pauzie, dotykowy STOP podczas lektury i ponowny start. Zmierzyć ostatnią słyszalną ramkę od początku i końca polecenia. Sprawdzić również opóźnioną odpowiedź po STOP i brak transmisji podczas odczytu. Fałszywa hipoteza Vosk, echo zniekształcające słowa lub przeciążenie telefonu mogą zmienić wynik.

# Limity i kontynuacje w 0.7.1

## Koszt jednego zadania

Advanced pozostaje wyłączony domyślnie. Po osobnym włączeniu obowiązują [warunki wyboru odbiorcy i modelu](Provider070.md). [Licznik](../backend42/ledger.mjs) dopuszcza domyślnie dwie rezerwacje Advanced na zadanie. Zmienna środowiska `TASK_ADVANCED` ustawia `taskAdvanced`. Parametr przyjmuje liczby całkowite od 0 do 24. Zero blokuje obie drogi do Advanced.

Bezpośredni wybór Advanced i dodatkowa ocena po Fast zużywają ten sam limit. Licznik `advancedCalls` obejmuje oba przypadki, `reviews` wyłącznie dodatkowe oceny. Każde wywołanie zużywa osobną turę i rezerwację kosztu. Rozliczenie Fast i rezerwacja dodatkowej oceny następują w jednym zapisie. Limit zadania obowiązuje także po ponownym uruchomieniu serwera i zmianie okresu rozliczeniowego. Nadal obowiązują wcześniejsze ograniczenia czasu, liczby kroków, kosztu, częstotliwości i parowania.

[Router](../backend42/runtime70.mjs) wybiera profil dla każdej decyzji. Jeśli przed wysłaniem serwer odmówi rezerwacji bezpośrednio wybranego Advanced, może spróbować rezerwacji Fast obsługującego pełne wejście. Odmowa dodatkowej oceny zatrzymuje decyzję. Utrata potwierdzenia zapisu lub nieznany koszt wykluczają automatyczny zwrot i powtórzenie.

## Kontynuacja bez ekranu

Telefon może odpowiedzieć na jedno pytanie (`ask`) i zgłosić jedną przeszkodę w wykonaniu planu (`flow`). Plan może też powstać bez pytania. Po zgłoszeniu przeszkody kolejna decyzja zamyka tę ścieżkę. Sygnał braku postępu dopuszcza bezpośredni wybór zgodnego Advanced. W kontynuacjach druga ocena jest wyłączona.

Serwer wymaga tego samego urządzenia, identyfikatora zadania, celu i pełnej listy narzędzi w oryginalnej kolejności. Sprawdza kolejny numer kroku, rodzaj kontynuacji i dokładną treść wcześniejszego pytania lub planu do 1024 jednostek UTF-16. W liczniku zapisuje wyłącznie skróty tych danych związane z zadaniem. Jednorazowe uprawnienie do następnego kroku wygasa razem z zadaniem. Licznik `continuationCalls` odróżnia takie tury od obserwacji ekranu. Nie wolno zamienić kontynuacji na sterowanie ekranem lub mikrofonem.

Telefon zachowuje STOP, lokalne wyniki i decyzję o wykonaniu. Po błędzie lub wygaśnięciu użytkownik powinien usłyszeć, czy udało się potwierdzić wynik. Kolejną próbę rozpoczyna samodzielnie.

## Weryfikacja i powrót

[Testy licznika i decyzji](../backend42/budget71.test.mjs) wykorzystują fikcyjne dane i lokalny zegar. Polecenie z katalogu projektu to `node --test backend42/budget71.test.mjs backend42/ledger.test.mjs backend42/runtime70.test.mjs`. Próby te nie oceniają modelu ani zachowania telefonu.

Przed powrotem do 0.7.0 wyłączyć Advanced, zatrzymać przyjmowanie nowych zadań i odczekać do wygaśnięcia aktywnych zadań. Starsza wersja nie egzekwuje wspólnego limitu Advanced. Zachować stan rozliczeń i wszystkie nierozliczone rezerwacje.

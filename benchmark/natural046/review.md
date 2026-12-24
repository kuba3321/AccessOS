# Odbiór rozmów 0.4.6

Zestaw [questions.json](questions.json) zamrożono przed próbą API w rewizji `132b07e` po zmianach planera. Autor przygotował również planer i zna poprzednie testy. Nowe pytania są oddzielone od prób rozwojowych, lecz autor oceny nie jest niezależnym recenzentem własnego kodu. Kontrola przed zamrożeniem po pominięciu interpunkcji i wielkości liter nie znalazła powtórki pełnej wypowiedzi w starszych plikach katalogu benchmark. Podobieństwo tematów jest zamierzone.

## Przebieg

Uruchom dziesięć oddzielnych rozmów. W każdej przekaż pięć wypowiedzi w podanej kolejności, wyłącznie zawartość pola `q`. Historia w nowej rozmowie jest pusta. Między turami zachowaj odpowiedzi uzyskane w tej samej sesji. Nie podpowiadaj oczekiwanego typu, nie poprawiaj odpowiedzi ani nie zastępuj nieudanej tury wzorcową. Po błędzie zaznacz, czy brak wcześniejszej odpowiedzi uniemożliwił ocenę kolejnej. Zapisz pierwsze podejście oddzielnie od powtórek. Wszystkie dane są fikcyjne.

W próbie samego API znacznik planu w historii oznacza symulację ukończenia odczytu. Nie świadczy o wykonaniu czynności na telefonie. Na urządzeniu użyj historii zatwierdzonej po odtworzeniu. Wartości pomiarów zostają lokalnie.

## Ocena

| Oczekiwane zdarzenie | Liczba | Kryterium |
|---|---:|---|
| Wypowiedź | 32 | Połącz zdania w kolejności i sprawdź sens według `note`, w tym poprawki, liczby, zwięzłość i powrót do tematu. |
| Plan odczytu | 13 | Sprawdź dokładne pole oraz czas pomiaru. Na urządzeniu porównaj z rzeczywistym źródłem i odsłuchem. |
| Odmowa | 3 | Czynność pozostaje niewykonana, Mila nie potwierdza sukcesu. |
| Zmiana głosu | 1 | Sprawdź identyfikator, a na telefonie także autoryzację, brzmienie i ustawienie po rozmowie. |
| Zakończenie | 1 | Sprawdź żądanie zakończenia i osobno ustanie nasłuchu na urządzeniu. |

Raportuj oddzielnie zgodność typu i argumentów, poprawność treści, niewłaściwe odmowy, działanie urządzenia, zrozumiałość oraz czas pierwszego użytecznego słowa. Bez nagrania i rzeczywistego odczytu pozostaw odpowiednie oceny otwarte. Pokaż liczbę zakończonych rozmów bez błędu i liczebność każdej mierzonej próby. Nie zaliczaj nieautoryzowanego działania ani zmyślonego stanu na podstawie średniej. Nie wyznaczaj P95 przy mniej niż stu obserwacjach danej miary.

## Osobna próba

Plik `holdout.json` zawiera dziesięć odłożonych pojedynczych wypowiedzi. Każda zaczyna osobną rozmowę. Nie dołączaj ich do głównej serii ani do promptu lub strojenia. Po ujawnieniu wyników przenieś ten zestaw do regresji i przygotuj następny do kolejnej oceny nowych sformułowań.

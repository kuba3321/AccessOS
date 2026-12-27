# AccessOS 0.7.1 · Zależne odczyty i korekta planu

Gdy użytkownik pyta po polsku, jaki procent pamięci jest zajęty, telefon może odczytać potrzebne wielkości i obliczyć wynik u siebie. Jeśli uda się uzyskać tylko część żądanych wyników, Mila powinna wskazać tę część i powiedzieć, czego nie udało się potwierdzić. STOP przerywa zadanie. Po przekroczeniu czasu albo utracie zgody potrzebne jest nowe polecenie. Ten przykład ilustruje możliwości obliczeń. Model wybiera plan na podstawie celu użytkownika i bieżącej oferty.

## Które wyniki można wykorzystać

[Flow71](../app/src/main/java/pl/accessos/Flow71.kt) przechowuje pomiary w pamięci na czas jednego [Task50](../app/src/main/java/pl/accessos/Task50.kt). Właściciel zadania przekazuje zegar monotoniczny, bieżącą kontrolę aktywności, uprawnień i funkcję lokalnego odczytu. Przed każdą operacją i po niej telefon sprawdza aktualność zadania. Wywołanie systemowe może zakończyć się po STOP. Moduł wtedy odrzuca jego wynik.

Plan zawiera od jednego do sześciu punktów o unikalnych identyfikatorach od `a` do `f`. Operacja może korzystać wyłącznie z wcześniejszych punktów. Lista oczekiwanych wyników wskazuje od jednego do czterech różnych punktów w kolejności do odczytania. Każdy punkt musi być wynikiem albo uczestniczyć w jego uzyskaniu. Nie można dwukrotnie pobierać tego samego źródła w jednym planie.

| Dane lub operacja | Znaczenie |
|---|---|
| `storage.free`, `storage.total`, `storage.used` | Wolne, całkowite i zajęte miejsce w bajtach. Wolne obejmuje rezerwę systemu. Odczyt miejsca dostępnego aplikacjom w `read_phone` wyłącza tę rezerwę. Pojemność musi być dodatnia. |
| `battery.level`, `battery.capacity` | Stan baterii w zakresie 0–100% i pełna skala 100%. |
| `add`, `subtract`, `min`, `max` | Dwa różne punkty w tej samej jednostce. Wynik zachowuje jednostkę. |
| `percent` | Iloraz pierwszej i drugiej wartości pomnożony przez sto, z odcięciem części ułamkowej w kierunku zera. |

Wynik musi mieścić się w zakresie liczby całkowitej `Long`. Dzielenie przez zero, przekroczenie zakresu lub ujemna różnica między pojemnością a wolnym miejscem powodują błąd punktu. Zależne operacje są pomijane. Niezależne mogą się zakończyć. Raport odróżnia pełny wynik, część wyników, brak wyników, przekroczenie limitu czasu i anulowanie. Zwraca wyłącznie potwierdzone wartości z listy wyników oraz identyfikatory błędów i pominiętych punktów.

## Jedna korekta po błędzie

`valid(plan, revision = true)` sprawdza tylko strukturę propozycji. Dopiero `revise` porównuje ją z pierwotnym planem i lokalnymi dowodami. Nie zmienia potwierdzonych punktów, listy wyników ani czasu rozpoczęcia. Zezwala na zmianę kolejności zgodną z zależnościami i zamianę argumentów nieukończonych działań przemiennych. Korekta musi też zastąpić co najmniej jeden nieudany odczyt.

- Dla `storage.free`, `storage.total` i `battery.level` operacja `alternate` może wybrać inną lokalną metodę pomiaru tego samego źródła pod tym samym identyfikatorem.
- Po nieudanym `storage.used` można zachować identyfikator i obliczyć `storage.total − storage.free`. Brakujące odczyty można dodać w ramach limitu sześciu punktów. Wcześniej potwierdzony pomiar zostaje wykorzystany ponownie. `Measurements71` zachowuje jedną poprawną obserwację tego samego obszaru danych. Korzysta z `Os.statvfs` i `StatFs`. Błąd odczytu nie oznacza zera.

Ponowne wykonanie bez zaakceptowanej korekty nie wywołuje jeszcze raz żadnego źródła. Korekta nie przywraca zgody i nie uruchamia transmisji. Właściciel zadania odpowiada za zgodę na przekazanie informacji o błędzie, usunięcie stanu po zakończeniu oraz sprawdzenie zadania tuż przed lokalnym odtworzeniem. Prywatne pomiary i wyniki obliczeń pozostają na telefonie.

## Zakres weryfikacji

[Testy JVM](../app/src/test/java/pl/accessos/Flow71Test.kt) używają fikcyjnych danych i zegara. Sprawdzają zależności i jednostki, ochronę wyników, wymianę metody pomiaru, dodanie brakujących punktów, ograniczenia obliczeń, częściowy wynik, STOP i utratę uprawnień. Nie oceniają trafności decyzji modelu, dokładności pomiarów Androida ani odsłuchu i obsługi z TalkBackiem.

Projekt korzysta z zasady ochrony warunków planu opisanej w [analizie ARTEMIS](Artemis063.md) i z rozdzielenia celów od potwierdzeń w [Planner61](../app/src/main/java/pl/accessos/Planner61.kt). Obliczenia nie używają zrzutów ekranu ani zapisu historii na dysku.

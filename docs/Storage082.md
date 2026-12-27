# Magazyn doświadczeń i spraw w 0.8.2–0.8.3

[Zasady ochrony 0.8.0](MemoryDisk080.md) nadal obejmują całą paczkę. Nowe dane są w tym samym szyfrogramie. Nie powstają dodatkowe pliki, klucze ani indeksy. Limit 256 KiB dotyczy całej zawartości przed zaszyfrowaniem.

## Co można zapisać

| Dane | Limit | Warunek dostępu |
| --- | --- | --- |
| Wiedza aplikacji | 12 zakresów, każdy do 8192 bajtów | Włączone uczenie i zgoda dla tego zakresu |
| Procedury | Łącznie 8192 bajty | Włączone uczenie i zgoda dla każdej używanej aplikacji |
| Zapisane sprawy | Łącznie 16 384 bajty | Włączona pamięć osobista |
| Wpisy osobiste | 64 wpisy, po 4 aliasy i do 4 powiązań | Włączona pamięć osobista |

[Operacje magazynu](../app/src/main/java/pl/accessos/MemoryContract80.kt) rozdzielają zgodę i dane. Klucz zakresu składa się z 64 małych cyfr szesnastkowych. Obecność klucza oznacza zgodę na uczenie w tym zakresie. Początkowa wartość ma zero bajtów. Sam zapis doświadczenia nie może utworzyć zakresu. Wyłączenie funkcji ukrywa dane i zatrzymuje ich zapis. Ponowne włączenie nie odnawia uprawnień Androida ani zgody na wykonanie czynności.

`Allow(scope, false)` usuwa zakres razem z jego danymi i wszystkimi procedurami, także po wyłączeniu uczenia. Dzięki temu w procedurach nie zostają odwołania do usuniętej wiedzy. `ClearPaths` usuwa wszystkie zakresy, ich dane i procedury. `ClearCases` usuwa wszystkie zapisane sprawy. Oba polecenia działają niezależnie od przełączników. Pełne usunięcie pamięci nadal usuwa również jej klucz.

## Transakcja i zakres odpowiedzialności

[Memory80](../app/src/main/java/pl/accessos/Memory80.kt) odczytuje pełny stan do każdej zmiany i sprawdza jego rewizję. `Experience` zastępuje dane jednego lub kilku zakresów oraz opcjonalnie procedury w tym samym zapisie. Brak któregokolwiek zakresu blokuje całą zmianę. Opuszczenie procedur w tej operacji zachowuje ich poprzednią wartość. Sprawa wymaga osobnego zapisu. Po STOP, zmianie rewizji lub blokadzie nie należy ponawiać operacji na podstawie starego wyniku. Po błędzie zapisu należy ponownie odczytać stan przed ogłoszeniem wyniku.

[Core80](../app/src/main/java/pl/accessos/Core80.kt) sprawdza wielkość i kształt paczki. Poszczególne bloki mają własne formaty. Magazyn sprawdza obecność co najmniej jednej zgody dla procedur. Moduł obsługujący procedury musi dodatkowo sprawdzić każdą wskazaną aplikację, wersję, podpis i zgodę. Moduły obsługujące treść odpowiadają za ważność, usuwanie przeterminowanych danych oraz zakaz zapisu niedozwolonych informacji. Opis sprawy może być dostępny do siedmiu dni od zapisu. Nie daje prawa do wznowienia wykonania.

Przed przekazaniem wyniku do panelu powstaje osobna kopia dozwolonych bloków. Magazyn zeruje bufory robocze przy przekazaniu wyniku. Odbiorca może wyzerować własne bufory metodą `clearBuffers()` po zakończeniu użytkowania. Zwykła metoda `copy()` współdzieli tablice. Nie ma gwarancji usunięcia wszystkich kopii z pamięci procesu.

## Zgodność i wycofanie

Wewnętrzny format 80 nadal obowiązuje, gdy brak zakresów, procedur i spraw. Odczyt starego pliku nie udziela zgód dla żadnej aplikacji. Format 83 zachowuje pola osobiste w tej samej kolejności, a następnie zawiera liczbę zakresów, pary klucz i dane, blok spraw i blok procedur. Długość każdego bloku zajmuje dwa bajty bez znaku. Nieprawidłowa wersja, powtórzony klucz, obcięty blok lub dodatkowe bajty blokują odczyt.

Wydanie 0.8.1 nie odczyta formatu 83. Przed powrotem do starszego kodu należy świadomie usunąć wiedzę aplikacji i sprawy w nowszej wersji, a następnie sprawdzić ponowny odczyt. Pozostawienie paczki w formacie 83 wymaga powrotu do obsługującej ją wersji. Nie należy kasować danych w reakcji na sam błąd odczytu.

Podniesienie limitów wymaga wspólnej zmiany walidacji magazynu, wyszukiwarki i formularza oraz sprawdzenia najdłuższych pól i odsłuchu. Jednobajtowe liczniki pozwalają zwiększyć zakres w kolejnej wersji, ale stare czytniki odrzucą rozszerzone liczby. Przed zmianą trzeba ustalić wersję zapisu i drogę wycofania bez obcinania aliasów.

[Testy JVM](../app/src/test/java/pl/accessos/Memory82Test.kt) obejmują oba formaty, zgody, zapis łączny, ukrywanie i kasowanie, limity oraz błędne dane. Odbiór po restarcie i blokadzie telefonu, odsłuch i działanie STOP na urządzeniu pozostają osobnymi próbami.

# Poznawanie kart aplikacji w 0.8.3

Na wyraźne polecenie użytkownik może usłyszeć, jakie karty rozpoznano w dozwolonej aplikacji bez uprawnienia do internetu, ile zmian udało się potwierdzić i która karta jest teraz aktywna. Opis obejmuje najwyżej pięć krótkich nazw i aktualną kartę. Nazwy pochodzą z interfejsu aplikacji. Nie potwierdzają działania funkcji w tych kartach. Po zakończeniu użytkownik pozostaje na ostatniej karcie. Nie ma samoczynnego powrotu.

## Granice wyboru

[Explore83](../app/src/main/java/pl/accessos/Explore83.kt) korzysta z [Hands60](../app/src/main/java/pl/accessos/Hands60.kt), [Guard60](../app/src/main/java/pl/accessos/Pilot60.kt) i [reguł dla kart zewnętrznych](../app/src/main/java/pl/accessos/PublicAccess62.kt). Sprawdza pojedynczy poziomy albo pionowy pasek od 2 do 16 kart, jedno zaznaczenie, rozłączne pola i odrębne nazwy. W przypisanych aplikacjach systemowych sprawdza oznaczenie `verifiedTab`. W pozostałych wymaga `externalTab` oraz osobnego zezwolenia `autoTabs`. Każdy proponowany ruch wymaga decyzji `AUTO`. Nie ma obsługi formularzy, okien dialogowych, widoków internetowych, przycisków, zapisu, potwierdzania ani przewijania. Błędne oznaczenia aplikacji mogą ograniczyć wiarygodność rozpoznania.

Jak w [Route63](../app/src/main/java/pl/accessos/Route63.kt) i [adaptacji ARTEMIS](Artemis063.md), rozważane są tylko dostępne ruchy, z pominięciem już odwiedzonych miejsc. Wskazówka z doświadczenia wskazuje mniej znaną kartę wyłącznie wśród obecnych możliwości. Identyfikatory dotyczą jednego widoku. Wybór kończy się najpóźniej po czterech zmianach. Każda zmiana wymaga świeżej obserwacji z oczekiwanym zaznaczeniem w tym samym oknie i na tym samym pasku. Samo przyjęcie polecenia przez Androida nie potwierdza przejścia.

## Umowa z kontrolerem

1. Utwórz jedną instancję na jedno świadome polecenie. Przed każdą obserwacją, wykonaniem i odsłuchem sprawdź odblokowanie, STOP, zgodę na poznawanie, aktualność aplikacji i jej zezwolenia oraz limit czasu.
2. Zbuduj ofertę przez `options`. Przekaż jej dopuszczoną część do `next` raz dla danego kroku. Przed wykonaniem ruchu sprawdź ponownie zgodność z bieżącym widokiem. Odrzucony lub niepewny ruch kończy próbę.
3. Po ruchu oceń `confirmed` na poprzedniej i świeżej obserwacji przed ewentualnym uwzględnieniem efektu w doświadczeniach. Ponowne `next` sprawdza stan także po ostatniej zmianie. Wynik pusty kończy wybór.
4. Odtwórz `summary` tylko lokalnie przy nadal aktualnych warunkach. Nie przekazuj nazw kart, treści stron ani wyników do chmury, trwałego magazynu lub logów. Filtry odrzucają rozpoznane dane chronione, lecz nie gwarantują rozpoznania każdej prywatnej nazwy.
5. Po STOP, zmianie zgody albo blokadzie porzuć obiekt i anuluj odsłuch. Po niepewnym przejściu sprawdź bieżący ekran. Kolejna próba wymaga nowego polecenia.

[Testy JVM](../app/src/test/java/pl/accessos/Explore83Test.kt) używają fikcyjnych widoków. Odsłuch, STOP w trakcie działania usługi i współpraca z TalkBackiem wymagają osobnego odbioru na urządzeniu.

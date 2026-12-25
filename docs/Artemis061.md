# ARTEMIS w AccessOS 0.6.1

Osoba niewidoma może zlecić kilka powiązanych odczytów. Mila ma powiedzieć po polsku, co odczytała po kolei, i wskazać brak potwierdzenia lub wynik częściowy. Użytkownik może użyć pauzy i wznowić ten sam podcel po ponownym sprawdzeniu okna i zgód. Lokalny STOP zamyka zadanie i usuwa jego wyniki z pamięci planisty. Po błędzie można sprawdzić aktualny stan i zlecić kolejną próbę. STOP nie cofa wykonanego gestu.

## Co przeniesiono z ARTEMIS

Punktem odniesienia jest [wersja źródłowa Google](https://github.com/google/artemis/tree/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis). [Informacja o zmianach](../app/src/main/assets/licenses/ARTEMIS061-NOTICE.txt) i [Apache 2.0](../app/src/main/assets/licenses/ARTEMIS-Apache-2.0.txt) uzupełniają [opis 0.6.0](Artemis060.md). Adaptacje działają w Kotlinie, bez procesu Pythona, skryptów ADB i plików planu na telefonie.

| Fragment oryginału | Działanie w AccessOS |
| --- | --- |
| Planner i walidacja formatu | Model może przekazać plan przy rozpoczęciu. Bez planu pozostaje pojedyncza pętla Flash, bez dodatkowego wywołania planisty. [Planner61](../app/src/main/java/pl/accessos/Planner61.kt) dopuszcza 1–6 podcelów. Każdy ma identyfikator, alias aplikacji, opis celu i zależności. Sprawdza cały graf przed startem. Odrzuca cykle, brakujące zależności, duplikaty oraz aplikacje spoza zgody. |
| Pro, convergence_gate i checkpoints | Kolejność zależy od gotowości poprzedników. Przy remisie obowiązuje kolejność propozycji modelu. Po pierwszym odczycie model nie może wykreślić wymagań. Żaden podcel nie przechodzi dalej bez wpisu z dowodem. Każda kolejna decyzja nadal dotyczy pojedynczej operacji. |
| Checker i ocena końcowa | Dowodem może być unikalny węzeł w ponownie odczytanym oknie. Odczyt nie poświadcza wykonania zapisu. Brak dowodu pozostawia etap otwarty. Raport odróżnia pełną listę odczytów, wynik częściowy i brak potwierdzenia. Odczyty opisują wcześniejsze obserwacje i mogą stracić aktualność. Dopasowanie odczytu do sensu pytania należy do modelu. |
| Explorer, wyszukanie strukturalne | Po porównaniu pikseli przez kontroler plan wymaga jeszcze jednej pasującej etykiety Androida w danym obszarze. Sam tekst z interpretacji obrazu pozostaje niepewny. Wiele dopasowań, sama warstwa OCR lub odczyt spoza obszaru nie zwalniają zależności. |
| Historia i kontrola pętli | [Runtime60](../app/src/main/java/pl/accessos/Runtime60.kt) zachowuje osiem ostatnich opisów przejść do 160 znaków bez pakietu, obrazów, starych indeksów i wpisanych wartości. Dwie odrzucone propozycje powtórki w zadaniu mogą wrócić do modelu z prośbą o inny krok. Każda zużywa decyzję. Ograniczenia liczby kroków i czasu obowiązują również po pauzie. |

## Granice sterowania

Kontekst planisty jest osobny od historii ruchów. Pierwszy wpis podaje bieżący cel. Kolejnych może być do pięciu, każdy do 160 znaków. Zawierają odczyty wyłącznie bezpośrednich zależności. To niezaufane dane. Kontroler musi ponownie sprawdzić zgody na ich użycie. Nie ma trwałego zapisu historii, uczenia trasy ani ponowienia gestu przy nieznanym skutku. Po wznowieniu poprzedni obraz i decyzja tracą ważność. Po wyczerpaniu limitu kontroler powinien zakończyć próbę.

[Testy planisty](../app/src/test/java/pl/accessos/Planner61Test.kt) i [testy wykonania](../app/src/test/java/pl/accessos/RuntimePlanner61Test.kt) działają na fikcyjnych obserwacjach i sterowanym zegarze JVM. Nie sprawdzają urządzenia, skuteczności samego modelu, odsłuchu ani TalkBacka.

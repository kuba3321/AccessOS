# AccessOS 0.6.3 • Powrót do podcelu i wybór kolejnej drogi

Gdy Mila trafi do niewłaściwego widoku, może wrócić do wcześniejszego rozgałęzienia i sprawdzić inną drogę do odczytu. Model wybiera po jednym kroku. Po każdym ruchu musi ponownie ocenić ekran. Przycisk Wstecz może otworzyć inny widok, niż sugerowała historia. Nie cofa wykonanych zmian.

Użytkownik może wstrzymać zadanie. Po wznowieniu Mila powinna kontynuować niedokończony odczyt, zachowując wyniki wcześniejszych punktów. Po niepowodzeniu podaje po polsku wynik częściowy albo mówi, że nie potwierdziła odczytu. Wcześniejszy wynik mógł się zdezaktualizować. Lokalny STOP kończy zadanie. Po STOP, utracie uprawnień, przekroczeniu czasu lub utracie procesu potrzebne jest nowe polecenie.

## Od ruchu do wskazówki

1. [Runtime60](../app/src/main/java/pl/accessos/Runtime60.kt) blokuje ponowienie już na etapie propozycji. Osobno rejestruje przyjęcie przez Androida. Dotknięcie na obrazie może zostać wykonane jako zwykłe kliknięcie dokładnie przypisanego elementu. Brak potwierdzenia nie uruchamia kolejnej próby.
2. Dopiero kolejna obserwacja po przyjętym ruchu nawigacyjnym łączy dwa widoki w [Route63](../app/src/main/java/pl/accessos/Route63.kt). To powiązanie czasowe. Zmiana drzewa może pochodzić od aplikacji, a brak zmiany drzewa może ukrywać nową treść obrazu. Historia nie dowodzi wykonania zadania. Pauza przerywa oczekiwanie na połączenie widoków.
3. Graf zapamiętuje dostępne wyjścia i usuwa wykorzystane z listy podpowiedzi. Przy powrocie do wcześniejszego widoku skraca przebytą gałąź. Jeśli w poprzednim widoku pozostała inna możliwość, może zasugerować jeden krok `back` w stronę najbliższego takiego rozgałęzienia. Wymaga dostępności tej operacji. Po niespodziewanym powrocie do nieznanego widoku przestaje zakładać ciągłość gałęzi.
4. Do `runtime.history()` trafia krótka wskazówka z najwyżej trzema opcjami bieżącej oferty. Obejmuje zwykłe kliknięcia i przewijanie. Każdy identyfikator pochodzi z bieżącej obserwacji. Telefon nadal sprawdza ofertę, zakres, aktualność, zgodę i STOP. Ten sam limit ośmiu wpisów po 160 znaków obejmuje historię, wznowienie i bieżącą zakładkę.

Graf dotyczy jednego podcelu. Przy odroczeniu telefon odkłada też jego graf. Potwierdzony odczyt niezależny przywraca wcześniejszy podcel i jego graf. Przy przejściu do kolejnego zwykłego podcelu graf zaczyna się od nowa. Blokady powtórek, zegar i limit decyzji pozostają wspólne dla całego zadania zgodnie z [0.6.2](Artemis062.md).

## Co zachowuje pauza

[Planner61](../app/src/main/java/pl/accessos/Planner61.kt) zachowuje potwierdzone odczyty w pamięci zadania. [Resume63](../app/src/main/java/pl/accessos/Resume63.kt) zawiera jedynie numery punktów oczekujących, potwierdzonych i odłożonego. Wznowienie sprawdza kolejność, przypisaną aplikację oraz zależności. Do czasu nowej obserwacji planista blokuje kontekst dla operatora, odroczenie i uznanie odczytu.

[Scope61](../app/src/main/java/pl/accessos/Scope61.kt) wiąże wznowienie z pierwszą nową obserwacją właściwej aplikacji. Kontroler odpowiada za ponowną kontrolę uprawnień i widocznego okna, unieważnienie opóźnionych odpowiedzi oraz rozbieżność z zamkniętym już etapem po stronie serwera. Widok może wyglądać tak samo jak przed pauzą. Nie wolno użyć starego obrazu ani poprzedniej zgody na operację. Wykres odczytany przez `read_chart` nie odblokowuje zależności planu. Powtórzenie `drag_slider` na tym samym widoku i obszarze pozostaje zablokowane także po zmianie opisu.

## Granica App Learning

[Learning63](../app/src/main/java/pl/accessos/Learning63.kt) otrzymuje kopię połączeń, numery widoków i dostępne ruchy z numerami pozycji w obrębie widoku. W tym interfejsie nie ma etykiet, identyfikatorów aplikacji, treści poleceń, obrazów, współrzędnych ani skrótów ekranów. Lokalna implementacja porządkuje opcje według liczby wcześniejszych prób tego rodzaju bez zmiany drzewa. Wynik może zmienić tylko kolejność podpowiedzi. Obce pozycje są pomijane. Awarie porządkowania pozostawiają kolejność oferty.

To miejsce na wymianę mechanizmu w 0.8. Obecna wersja nie trenuje modelu, nie zapisuje doświadczeń między zadaniami i nie uruchamia dodatkowego procesu ani dodatkowego wywołania modelu. Po STOP znikają odniesienia do grafów, punktu wznowienia i dowodów planisty.

## Źródła i granice weryfikacji

Podstawą jest adaptacja Google ARTEMIS z wersji `351ca8422f7b5b54e80a9c1ce03a222e02415b6b`. Lokalnie sprawdzono [wskazówkę o wcześniejszym stanie](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/operator/prompts.py#L980) i [ograniczenie napraw bieżącego podcelu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/graph/checkpoints.py#L915). Graf przejść, wymienne porządkowanie i powiązanie wznowienia z oknem są rozwiązaniami AccessOS w Kotlinie. [Informacja o adaptacji](../app/src/main/assets/licenses/ARTEMIS061-NOTICE.txt) i [licencja](../app/src/main/assets/licenses/ARTEMIS-Apache-2.0.txt).

[Testy JVM](../app/src/test/java/pl/accessos/Route63Test.kt) używają fikcyjnych widoków i symulują potwierdzenie przyjęcia ruchu. Obejmują powrót z dwóch poziomów, brak postępu, odmowę wskazania ukrytej pozycji, odroczenie z pauzą, zmianę aplikacji, ochronę przed powtórkami, obraz oraz podmianę mechanizmu porządkowania. Pozostaje osobna weryfikacja rzeczywistych aplikacji, trafności decyzji modelu, urządzenia, głosu i TalkBacka.

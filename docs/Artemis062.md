# ARTEMIS w AccessOS 0.6.2

Gdy Mila trafi do niewłaściwego widoku, może poszukać innej drogi do tego samego odczytu. Jeżeli nie widzi bezpiecznej drogi, może zrobić jeden niezależny odczyt i wrócić do odłożonego podcelu. W podsumowaniu użytkownik powinien usłyszeć po polsku potwierdzone odczyty w kolejności pierwotnego planu, z numerami punktów po zmianie kolejności pracy. Jeśli planu nie udało się dokończyć, Mila podaje wynik częściowy albo mówi o braku potwierdzenia. Wcześniejsze wyniki mogą się zdezaktualizować.

Pauza unieważnia bieżącą propozycję i obraz. Wznowienie wymaga ponownego sprawdzenia zgód i okna. Jeśli w czasie pauzy serwer zamknął krok albo zmienił przypisaną aplikację, kontroler powinien przerwać próbę. Użytkownik może wtedy podać nowe polecenie. Lokalny STOP kończy zadanie i usuwa historię oraz dowody z pamięci planisty. Wykonanych operacji nie cofa. Przed kolejną próbą po niepewnym geście należy sprawdzić aktualny stan.

## Co się zmienia w planie

[Planner61](../app/src/main/java/pl/accessos/Planner61.kt) zachowuje opis, aplikację i zależności każdego podcelu. Kolejność początkowa i warunki uznania odczytu pozostają zgodne z [0.6.1](Artemis061.md). [Scope61](../app/src/main/java/pl/accessos/Scope61.kt) pobiera licznik wyników i następną aplikację z aktualnego planu.

1. Przy każdej decyzji telefon podaje w `phase.context` bieżący podcel i najwyżej pięć odczytów jego bezpośrednich poprzedników. Krótka korekta głosowa mieści się razem z podcelem w pierwszym wpisie. Cały wpis ma limit 160 znaków. Zbyt długą lub wrażliwą korektę kontroler powinien odrzucić. Po zmianie podcelu kontroler usuwa korektę.
2. `phase.next` wskazuje aplikację po potwierdzeniu bieżącego odczytu. Opcjonalne `phase.defer` wskazuje aplikację pierwszego innego podcelu, którego wszystkie zależności mają już dowody. Może to być ta sama aplikacja. Przy aktywnej korekcie, otwartym dialogu, niewystarczającym budżecie lub braku gotowej alternatywy pole jest pomijane.
3. Model może wybrać `defer` bez argumentów. Telefon wymaga zgodności z ofertą z tej obserwacji. Odkłada aktualny cel i przesuwa wybrany gotowy cel na początek kolejki. Po odroczeniu trzeba ponownie sprawdzić okno, nawet jeśli aplikacja się nie zmieniła. Samo odroczenie nie daje dowodu ani zgody na gest.
4. Dopiero sprawdzony odczyt z niezależnego podcelu przywraca odłożony cel. Oba muszą zostać rozliczone przed następnym odroczeniem. Wcześniejszych dowodów nie można nadpisać. Ani deklaracja modelu, ani samo rozpoznanie tekstu z obrazu nie zwalniają zależności.

Przykładowo przy kolejności A, B, C i zależności B od A, po odroczeniu A telefon wybierze gotowy C. Potem wróci do A. B pozostanie zablokowany do sprawdzenia A. Jeśli C też się nie powiedzie, próba kończy się z dotychczasowymi odczytami.

## Zgodność z chmurą

[Serwer](../backend42/server.mjs) sygnalizuje obsługę przez nagłówek `X-Mila-Control: 62` w odpowiedzi na pierwszą turę zadania. Bez niego [klient](../app/src/main/java/pl/accessos/MilaClient.kt) pomija `phase.defer`. [Protokół](../backend42/capabilities.mjs) przyjmuje wyłącznie odroczenie bez argumentów. Serwer wyznacza pole `advance` z oferty telefonu i wiąże kolejny ekran z aplikacją w istniejącym rejestrze zadania. Telefon sprawdza zgodność odpowiedzi z wysłaną listą działań dla danego elementu i zgłoszonym następnym etapem. Po pauzie na granicy dwóch aplikacji próba zostanie przerwana, jeśli strony mogły już przejść do różnych etapów.

## Próby i koszty

[Runtime60](../app/src/main/java/pl/accessos/Runtime60.kt) utrzymuje jeden zegar i jedną listę prób dla całego zadania. Dla planu obowiązuje 18 decyzji i 150 sekund, dla pojedynczego odczytu 12 decyzji i 110 sekund. Odrzucone powtórki zwracane modelowi i odroczenia mają wspólny limit dwóch na zadanie. Odroczenie kosztuje jedną decyzję. W chwili wyboru musi zostać przynajmniej jedna decyzja na każdy niezakończony odczyt. Kolejne przejścia i pauza w trakcie żądania zużywają ten sam budżet. Nie ma dodatkowego wywołania osobnego planisty.

Po powrocie do wcześniejszego drzewa lub przy braku zmiany model otrzymuje krótką wskazówkę i listę dostępnych działań. Po zmianie podcelu opisy poprzedniej drogi znikają z przesyłanej historii. Lokalna lista prób pozostaje. W tej samej aplikacji dodatkowe porównanie roli, skrótu etykiety i położenia zwykłej kontrolki blokuje powtórne naciśnięcie mimo zmiany numeru węzła lub fokusu. Obejmuje także dotknięcie przypisane do tej kontrolki. Osobne zasady dotyczą potwierdzonych zakładek.

Porównanie może zablokować dwa różne przyciski wyglądające tak samo lub nie rozpoznać elementu po zmianie położenia i etykiety. Służy wyłącznie do odmowy. Kontroler nadal odpowiada za sprawdzenie uprawnień, okna, pojedynczej zgody i efektu operacji. Po niepewnym wykonaniu przerywa zadanie. O trafności odczytu wobec pytania nadal decyduje model.

## Pochodzenie i weryfikacja

Źródłem adaptacji jest lokalnie sprawdzona wersja Google ARTEMIS `351ca8422f7b5b54e80a9c1ce03a222e02415b6b`. [Ochrona planu i warunek zakończenia](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/graph/graph.py#L515), [ograniczenie napraw i sprawdzanie dowodów](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/graph/checkpoints.py#L915), [porównywanie bieżącej obserwacji z historią](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/operator/prompts.py#L980) i [skracanie kontekstu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/flash/context_compressor.py#L65) pozostają częścią jednej pętli w Kotlinie. Reguła pojedynczego odroczenia i porównanie drzewa Androida są rozwiązaniami AccessOS. [Informacja o adaptacji](../app/src/main/assets/licenses/ARTEMIS061-NOTICE.txt) oraz [licencja](../app/src/main/assets/licenses/ARTEMIS-Apache-2.0.txt).

[Testy JVM](../app/src/test/java/pl/accessos/Recovery62Test.kt) korzystają z fikcyjnych danych i sterowanego zegara. Sprawdzają kolejność i zależności, brak potwierdzenia na starym widoku, korektę, historię, pauzę, STOP, limity i odrzucanie powtórek. Oceniają lokalny plan i ofertę dla kontrolera. Pozostawiają do osobnej weryfikacji transport, wykonanie na telefonie, działanie modelu, głos, dostępność z TalkBackiem i zachowanie w rzeczywistych aplikacjach.
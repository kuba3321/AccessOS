# ADR 0020 · Sterowanie Androidem i obraz okna

25 grudnia 2026 · prywatny pilot 0.6.0 · [zakres dowodów](../../dowody/0.6.0/README.md)

## Problem

W 0.5.0 Mila obsługiwała własną Pracownię. Potrzebuje narzędzi do pracy z nieznanym widokiem systemowej aplikacji, w tym wtedy, gdy treść jest tylko na obrazie. Odpowiedź i STOP muszą być dostępne bez wzroku. W chwili oddania sterowania ekran może być już inny.

## Wybór i źródła

Zachowujemy Kotlin, usługę dostępności, istniejący serwer Node w Warszawie, Qwena i Scribe. Po polskim poleceniu serwer wybiera aplikację z aktualnej oferty telefonu. Kolejne wywołania wybierają po jednym kroku. Działania i weryfikacja pozostają na telefonie. Powrót do Mili wymaga oddzielnej zgody na kolejne włączenie mikrofonu. W czasie nawigacji użytkownik słyszy komunikaty lokalne i ma dotykowy STOP.

[Porównanie z kodem ARTEMIS](../Artemis060.md) · [Sterowanie](../Hands060.md) · [Obraz](../Vision060.md). Adaptujemy rozdzielenie obserwacji i Actuator, cel Operatora, reguły Explorera i Screen Index, sprawdzanie dowodu, rozpoznawanie powrotu do widoku, skracanie kontekstu i budżet Flash. Decyzję o kolejnym kroku podejmuje model. Brak rozpoznawania wzorcowych wypowiedzi i odtwarzania zaprogramowanych tras.

## Alternatywy

- Pełny proces Python z ARTEMIS i ADB byłby użyteczny w laboratorium. Oryginalny sterownik, narzędzia hosta i zdalne sekwencje kliknięć są niezgodne z lokalną weryfikacją każdego ruchu.
- Można podłączyć osobny proces Python do Cloud Run i zastąpić Actuator. Sama podmiana wykonawcy nie przenosi obsługi zrzutów, historii, sesji i obserwacji. Planner Pro i walidator używają kontekstu ARTEMIS oraz gramatyki planu. W tym zakresie koszt kolejnego procesu, dwukierunkowej synchronizacji i anulowania byłby większy niż port małych algorytmów. Wrócić do tego przy trwałych podcelach lub gdy utrzymanie portu zacznie kosztować więcej niż adapter.
- Stałe wysyłanie obrazu zwiększa koszt i ekspozycję danych. Najpierw wysyłamy ograniczone drzewo. Jeden JPEG bieżącego okna może trafić do modelu tylko po wyraźnej decyzji vision. Drugi służy wyłącznie lokalnemu porównaniu. Brak widocznej kontrolki o jednoznacznym znaczeniu blokuje gest graficzny. Stabilność pikseli potwierdza zgodność fragmentu, nie prawdziwość opisu.

## Granice

Tylko urządzenie testowe bez danych prywatnych i połączenie deweloperskie. Zakres określa przecięcie lokalnej zgody, ograniczonego katalogu systemowych aplikacji, dostępności w Androidzie i zgłoszonych funkcji. Backend wiąże kolejność, cel, aplikację i decyzję o zdjęciu z bieżącym zadaniem. Dziennik kosztów zachowuje rezerwację w razie braku rozliczenia. Nigdy nie rozszerzać tego dostępu na zwykłe parowanie jako sposób obejścia ograniczenia.

Przed dopuszczeniem prywatnych aplikacji potrzebne są niezależna kwalifikacja treści graficznej przed transmisją, ocena skutków dla konkretnej operacji, pewna identyfikacja celu w zbiorze podobnych rekordów, ścieżka odzyskania kontroli po awarii i test na fizycznym Samsungu. Filtr napisów nie chroni tajemnicy widocznej tylko na grafice. Nie włączamy TalkBacka ani ciągłego mikrofonu.

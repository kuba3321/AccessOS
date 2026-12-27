# Poznawanie publicznych ekranów w pilocie 0.9.4

W odizolowanym pilocie bez kont właściciel może poprosić Milę o sprawdzenie kart albo jednego przewinięcia zwykłej listy. Dotyczy to również wybranych natywnych aplikacji z uprawnieniem do internetu. Sama aplikacja może korzystać z sieci podczas otwierania widoku lub przewijania. Nie ma gwarancji, że zewnętrzna aplikacja prawidłowo oznacza elementy i ich działanie. Filtry nie potwierdzają braku konta. Izolację trzeba zapewnić przed próbą.

## Decyzja użytkownika

1. Właściciel osobno przyznaje istniejący dostęp do nawigacji, włącza uczenie i wybiera aplikację. [Grant61](../app/src/main/java/pl/accessos/Grant61.kt) i [PublicAccess62](../app/src/main/java/pl/accessos/PublicAccess62.kt) nadal weryfikują tryb, pakiet, wersję, podpis, uprawnienia i dostęp do kart. Aplikacja sieciowa wymaga trybu NAV. Automatyczna obsługa jej kart wymaga dodatkowego uprawnienia.
2. [Wizyta](../app/src/main/java/pl/accessos/Experience82.kt) w aplikacji sieciowej wymaga zgody na jedno rozpoznanie. Zwykła rozmowa i dawne doświadczenie nie włączają tej funkcji. Przed otwarciem aplikacji nadal obowiązują zasady aktualnego profilu dla przekazania polecenia głosowego i wyboru aplikacji. Po otwarciu kontroler wybiera ruch lokalnie. Podczas tej wizyty nie przekazuje modelowi treści widoku ani podpowiedzi z pamięci.
3. Po rozpoznaniu kart w aplikacji internetowej Mila podaje liczbę kart i potwierdzonych przejść. Przy liście mówi lokalnie, czy potwierdziła jedno przewinięcie w dół. Nie czyta treści listy. Użytkownik pozostaje w ostatnim widoku. STOP kończy próbę. Gdy zabraknie potwierdzenia, trzeba sprawdzić aktualny ekran. Nie ma automatycznego ponowienia ani ruchu wstecz.

## Co wolno rozpoznać

[PublicLearning94](../app/src/main/java/pl/accessos/PublicLearning94.kt) wyklucza między innymi przeglądarki internetowe w aplikacji, nieznane kontrolki, formularze, logowanie, komunikaty o koncie, obszary chronione, dialogi i kontrolki zmieniające stan. Przy publicznej wizycie dopuszcza krótkie etykiety literowe. Używa ich wyłącznie w bieżącym porównaniu na telefonie. Nie ma zdjęć, OCR, wpisywania tekstu ani wyboru pozycji listy.

[Explore83](../app/src/main/java/pl/accessos/Explore83.kt) korzysta z dwóch oddzielnych trybów. W trybie kart nadal obowiązują [zasady kompletnego paska](Explore083.md) i najwyżej cztery zmiany. Przy wizycie sieciowej potwierdzenie wymaga także tej samej geometrii zakładek. Tryb listy dopuszcza jeden ruch `down` na pojedynczym ListView lub RecyclerView z 3–32 widocznymi, rozłącznymi i jednoznacznymi wierszami tekstu bez własnych działań. Inne układy są pomijane. Do potwierdzenia potrzebna jest nowsza obserwacja tego samego okna z tym samym obszarem listy. Końcowy fragment poprzedniego widoku musi być początkiem nowego. Przynajmniej dwa wiersze muszą przesunąć się w górę o tę samą odległość, a u dołu musi pojawić się nowa pozycja. Dynamiczne listy i przewinięcie całej strony mogą pozostać bez potwierdzenia.

Jak w [adaptacji ARTEMIS](Artemis063.md), oferta pochodzi z bieżącej obserwacji, a [Route63](../app/src/main/java/pl/accessos/Route63.kt) i [Runtime60](../app/src/main/java/pl/accessos/Runtime60.kt) ograniczają powtórki w zadaniu. Historia może wskazać mniej znaną kartę wśród dopuszczonych propozycji. Potwierdzenie Androida oznacza przyjęcie ruchu. Dopiero nowy odczyt pozwala ocenić skutek. Po zmianie ekranu, blokadzie, cofnięciu zgody lub STOP kontroler ma odrzucić spóźnioną decyzję.

## Dane i cofnięcie zgody

[Paths82](../app/src/main/java/pl/accessos/Paths82.kt) tworzy oddzielny zakres publiczny, związany z generacją parowania i uprawnień, pakietem, wersją, podpisem oraz trybem. W [szyfrowanej pamięci](Storage094.md) zapisuje wyłącznie skróty hierarchii ról, rozpoznanego ruchu i układu końcowego oraz metadane potwierdzenia i czasu. Do kluczy strukturalnych nie wchodzą teksty, ich skróty, położenie, identyfikatory kontrolek, pełna oferta działań ani numer zaznaczonej karty. Identyczny układ kilku kart może uniemożliwić jednoznaczne zapamiętanie ruchu mimo potwierdzenia jego efektu. W czasie wizyty sieciowej pomijane są procedury i podpowiedzi dla modelu.

Obowiązują [ograniczenia pojemności i czasu](Paths082.md), w tym 30 pozycji na zakres i 30 dni dla potwierdzonego sukcesu. Wizyta sieciowa pomija niepowodzenia. Zmiana parowania lub dostępu odcina stary zakres. W pamięci można usunąć naukę i zgodę dla aplikacji albo wszystkie zakresy. Pełne usunięcie pamięci obejmuje klucz i strony. Powrót do wcześniejszego kodu wymaga uwzględnienia [wersji magazynu](Storage094.md).

[Testy JVM](../app/src/test/java/pl/accessos/PublicLearning94Test.kt) korzystają z fikcyjnych widoków i uprawnień. Nie sprawdzono rzeczywistych aplikacji, izolacji urządzenia, odczytu głosowego, gestów ani TalkBacka.

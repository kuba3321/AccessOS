# ADR 0014 • prywatny pilot i odczyty Androida

24 grudnia 2026. Przyjęto w lokalnych 0.4.3 i 0.4.4. Wdrożenie usługi pozostaje oddzielnym etapem.

## Problem i kryteria

Osoba niewidoma chce wiedzieć, czy Mila słucha, dlaczego nie działa internet, czy telefon dostaje zasilanie i czy dzwonek jest słyszalny. Musi móc przerwać w dowolnej chwili. Przy braku sieci, nieudzielonym mikrofonie albo utracie połączenia ma mieć dostępną użyteczną ścieżkę. Odpowiedź o bieżącym stanie wymaga źródła, ograniczenia zakresu i odporności na późny wynik. Ważne są też niezależność od komputera, brak kosztów bez zgody i przewidywalne odtworzenie.

## Wybór

- Oddzielne identyfikatory instalacji dla laboratorium, testów mobilnych i prywatnego pilota. Własny podpis lokalny pilota. Bez adresu wpisanego podczas budowy nie można skonfigurować połączenia z dowolnym hostem. Porównujemy dokładne źródło HTTPS w domenie Cloud Run. Nie jest to przypinanie certyfikatu TLS.
- Pierwsze uruchomienie usługi ma sprawdzić dostęp przy zerowym limicie tur i syntezy, bez kluczy dostawców. Nagłówek odpowiedzi pozwala zachować dotychczasowe ustawienia klienta. Konkretne kroki zawiera [instrukcja](../Backend042.md).
- W aktywnej rozmowie lokalna obsługa pauzy i STOP wyprzedza każde inne działanie. Pojedyncza, jawna prośba o jeden spośród 12 odczytów przechodzi przez ten sam zamknięty zbiór uprawnień przed wykonaniem. Niejednoznaczność może wywołać pytanie pomocnicze. Kolejne pytanie musi wskazać przedmiot, dopóki brak pełnego mechanizmu prowadzenia wątku. Wszystkie funkcje jedynie odczytują stan.
- Android dostarcza fakty. Wypowiedź tworzy lokalnie PhoneDiagnostics. Zwraca też informacje o braku dostępu, sprzeczności i braku informacji. Odczyty wykonujemy w tle z końcowym terminem 4 s. STOP od razu unieważnia wynik nawet wtedy, gdy system kończy obsługę później. Odtwarzanie lokalne omija zewnętrzną syntezę i nie dodaje tych tur do historii następnego żądania.
- Wariant menu działa także bez dostępu do mikrofonu. Cała droga przez rozmowę pozostaje dostępna przy nadanym mikrofonie. Środek ekranu lub Wstecz przerywa operację. Nie dokładamy kolejnego dostawcy ani nowego uprawnienia.
- Głos lokalny przygotowuje wcześniej tylko stałe „Słucham”. Wstępne ładowanie modelu na odblokowanym ekranie nie tworzy nagrania. Po przerwaniu starszy komunikat lub wynik nie może odebrać głosu kolejnej turze.

## Rozważane alternatywy

| Opcja | Ocena |
|---|---|
| Przesyłanie całej diagnostyki do Qwena | Może rozpoznać więcej parafraz. Przy awarii sieci nie pomoże zdiagnozować połączenia. Niepotrzebnie przenosi dane o urządzeniu. Zachowujemy opcję szerszego rozumienia po skonfigurowaniu usługi i zgodzie. |
| Otwieranie ustawień i analiza ekranu | Do tych odczytów wystarczają interfejsy systemowe. Analiza ekranu objęłaby zbędne treści i zależałaby od układu One UI. |
| Wspólne APK laboratorium i pilota | Utrudnia sprawdzenie uprawnień, wejść testowych oraz danych zapisanych przez inne próby. Oddzielna instalacja upraszcza powrót do poprzedniego środowiska. |
| Automatyczny start mikrofonu po pozwoleniu | Brakuje jednoznacznego sygnału, że użytkownik jest gotowy. Mila informuje o kolejnym kroku i oczekuje świeżego działania. |
| Dowolny host wpisany na telefonie | Literówka lub podsunięty adres mogłyby przekazać kod niewłaściwej stronie. Kosztem wyboru jest konieczność nowej kompilacji dla pierwszego adresu. |

## Dowody i ograniczenia

[0.4.3](../../dowody/0.4.3/README.md) oraz [0.4.4](../../dowody/0.4.4/README.md). Odczyty systemowe wynikają z [DeviceTools](../../app/src/main/java/pl/accessos/DeviceTools.kt) oraz [testów urządzenia](../../app/src/androidTest/java/pl/accessos/DeviceToolsChecks.kt). Wpływ błędów rozpoznania należy badać oddzielnie od dopasowania tekstu. Filtr treści serwera nie dowodzi prawdziwości dowolnej wypowiedzi. Limity w pojedynczym procesie nie gwarantują pułapu wydatków po restarcie. Profil połączenia nie dowodzi osiągalności serwera. Dostępne wyjścia audio nie dowodzą, którędy w danej chwili płynie dźwięk. Natychmiastowość i jakość polskiego głosu na Samsungu pozostają do pomiaru.

## Powrót do decyzji

Ponowny przegląd przy nowej kategorii danych, zmianie hosta lub modelu, dołączeniu zewnętrznej syntezy, dopuszczeniu pierwszego zapisu, kolejnej fałszywej deklaracji albo niepowtarzalności na urządzeniu docelowym. Przerwać użycie zdalnego trybu przez wybór rozmowy lokalnej i cofnięcie kodu po stronie usługi. Do cofnięcia wydania zbudować zweryfikowany punkt źródeł z właściwym podpisem i wyższym numerem kodu. Nie usuwać danych użytkownika dla wymuszenia instalacji starszego APK.

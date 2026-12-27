# AccessOS 0.8.3 · Poznawanie kart i powrót do sprawy

**Lokalny pilot.** Serwer w Warszawie obsługuje [0.8.1](../../docs/Deploy081.md). Dalsze zmiany serwera pozostają lokalne. [Decyzja i dalszy kierunek](../../docs/adr/0027-learning-083.md) · [Uczenie 0.8.2](../0.8.2/README.md) · [Eksploracja](../../docs/Explore083.md).

## Co można zrobić w kodzie pilota

1. W Pamięci Mili włączyć uczenie i przyznać je dla konkretnej dozwolonej aplikacji bez uprawnienia do internetu. Potrzebny jest odblokowany profil, parowanie deweloperskie, odpowiednie zezwolenie na sterowanie i aktywna usługa dostępności. Do nowych trybów potrzebna jest obsługa 81, włączony kontekst selektywny i 71. Starsze parowanie nie otrzymuje tych praw automatycznie.
2. Wybrać „Poznaj karty”, odsłuchać zakres, zatwierdzić jedno zadanie i poprosić Milę o otwarcie aplikacji. Prośba jest przetwarzana w chmurze. Samo poznawanie paska odbywa się na telefonie. Mila wybiera mniej znane bezpieczne karty, sprawdza każdą zmianę, odczytuje do pięciu nazw, liczbę potwierdzonych przejść i bieżący wybór. Do czterech zmian. Nie przywraca poprzedniej karty. Nie bada całej aplikacji ani funkcji, które wymagają zmiany danych.
3. Po włączeniu pamięci osobistej otworzyć „Sprawy i postęp odczytów”. Zatwierdzić własną krótką nazwę i poprosić o odczyt. W tym trybie model może otrzymać nową prośbę i dozwolone dane aktualnej struktury ekranu. Zdjęcia, gesty na obrazie, dialogi i operacje zmiany danych są zablokowane. Wybór rozpoznawania chmurowego oznacza też przekazanie bieżącej mowy do Scribe. Zapis nazwy i postępu jest lokalny.
4. Przez siedem dni można odsłuchać, które etapy odczytano, usunąć sprawę albo poprosić o nowy odczyt dla aplikacji pozostałych etapów. Należy ponownie podać cel. Tworzona jest osobna sprawa. Nie wracają stare odpowiedzi, trwające operacje ani zgody. STOP przerywa bieżącą pracę. Niepewny zapis nie pozwala przejść dalej. Jeśli ekran został zablokowany lub dostęp cofnięty, dopuszczalne jest zakończenie bez wypowiedzenia informacji prywatnej.

Wiedza o powtarzalnych etapach pozostaje wskazówką. Wersja serwera 81 nie obsługuje przekazywania wskazówek. Wersja 82 wymaga osobnego uzgodnienia z serwerem i wyboru jednej aplikacji na jedno zadanie. Brak podpowiedzi dla modelu z historii kilku aplikacji. Wyniki pamięci osobistej nie są wysyłane. Zakres nowych funkcji nie zapewnia jeszcze pełnej obsługi głosem bez dotyku.

## Integracja i bezpieczeństwo

- Trzy niezależne katalogi robocze. Agent routes82 dostarczył Paths82, Cases83 i recenzję blokady obrazu. Agent persist82 rozszerzył magazyn oraz przygotował opcjonalny protokół 82 i lokalne testy zgodności. Agent explore83 przygotował eksplorację kart, walidację, opis i recenzję uprawnień, mowy i końcowej zgody.
- Koordynator przeprowadził wdrożenie 81, połączył pamięć z panelem, sesją głosową, obserwacjami, planem, kontrolą uprawnień i zapisem postępu. Po recenzji ograniczono obsługę fałszywych kart, zablokowano żądanie obrazu również po pauzie, dodano odróżnialne etykiety spraw, powtórną kontrolę przy odsłuchu i obsługę niepewnego zapisu. Sprawy i eksploracja odrzucają zwykłe odpowiedzi modelu przed otwarciem aplikacji. Odsłuch jest lokalny.
- Weryfikacja obejmuje kompilację debug, kodu testów Androida i podpisanego wariantu pilot. Kontrole JVM na danych fikcyjnych obejmują zmianę wersji zapisu, potwierdzanie przejść, podobne elementy, uprawnienia, wygaszanie, zależności, brak rozszerzenia zakresu i odmowę kolejnych działań po błędzie zapisu. Lokalne testy Node z atrapami obejmują zgody, bieżące możliwości i izolację starszych profili. Nie przeprowadzano prób urządzenia, TalkBacka, rozmów z modelem ani wdrożenia 82.
- Do późniejszego odbioru pozostaje rzeczywisty mikrofon i STOP, odczyt przy zmianach stanu, kilka aplikacji z różnymi oznaczeniami kart, wpływ doświadczeń na wybór drogi, dostępność bez dotyku, restart telefonu, blokada i cofnięcie uprawnień podczas zapisu. Brak odbioru Galaxy S26 Ultra.
- Repozytorium i APK pozostały lokalne. Narzędzia obejmowały Git, Gradle, narzędzia Android SDK, Node i Google Cloud CLI. Adaptacja wybranych mechanizmów ARTEMIS bez uruchamiania jego serwera.

## Pakiet prywatny

Wydanie lokalne `wydania/AccessOS-0.8.3.apk`, pakiet `pl.accessos.pilot`, versionCode 32. Potwierdzono poprawność podpisu v2 i zgodność certyfikatu z zachowanym 0.8.1. SHA-256 `9D333949615BB5D7606A2DA97F99D2E27033D77CEBB0FE08554A07BFDA014618`. Źródła w lokalnych punktach `refs/accessos/control081`, `refs/accessos/control082` i `refs/accessos/control083`. Przed cofnięciem wersji uwzględnić [format danych](../../docs/Storage082.md). Nie instalować jako wydania do codziennego użytku.

## Czy budżet wystarczy

Według [przeliczników serwera](../../docs/Backend081.md) przy jednym wywołaniu z 2000 tokenów wejścia i 100 wyjścia miesięczne 0,60 USD to około 1729 takich wywołań przed uwzględnieniem rezerwacji i kosztów innych zadań. To mniej niż techniczne 6000. Przy 100 takich wywołaniach dziennie przez 30 dni potrzeba około 1,041 USD samego limitu modelu. Zadanie wieloetapowe może wymagać kilku wywołań.

Wspólne 0,4600032 USD na głos wystarcza w przybliżeniu na 11 500 znaków samej syntezy albo 125 minut samego rozpoznawania. Przykładowa tura z 20 sekundami rozpoznawania i 100 znakami syntezy zużywa 0,00522224 USD. Daje to około 88 tur miesięcznie z pełnego limitu lub około 58 z pozostałej części w chwili wdrożenia. Lokalne odczyty nie zużywają puli syntezy. To rachunek według wewnętrznego licznika. Rzeczywista dostępność zależy również od abonamentu, pul i rezerwacji. Nie zmieniono żadnego limitu, modelu ani planu. Przed codziennym użyciem zaplanować osobną decyzję finansową na podstawie zagregowanego zużycia bez treści rozmów.

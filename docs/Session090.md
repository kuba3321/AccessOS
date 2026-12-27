# Rozłączenie telefonu w AccessOS 0.9.0

Kontrakt [serwera](../backend42/server.mjs) wdrożono w [Warszawie w 0.9.6](Deploy096.md). Wcześniejsza [0.8.1](Deploy081.md) nie miała tego kontraktu. Autoryzacja dotyczy połączenia telefonu z Milą. Nie daje dostępu do kont w innych aplikacjach.

## Telefon i właściciel

- Udane `POST /v1/pair` z `X-Mila-Identity-Client: 90` potwierdza obsługę przez `X-Mila-Identity: 90`. Treść z tokenem i niezależne warunki 81 i 82 pozostają bez zmian. Starsze poświadczenie może zakończyć własne połączenie. Nie dostaje nowych praw do danych.
- `POST /v1/disconnect` wymaga bieżącego `Authorization: Bearer` telefonu lub profilu próbnego. Żądanie bez ciała, kompresji i kodowania fragmentowego. Tylko 204 potwierdza zapis. Brak lub nieaktualne poświadczenie daje 401, klucz właściciela daje 403. Serwer odrzuca ciało kodem 400. Nadal obowiązuje istniejące ograniczenie prób. Przy 429, 503, utracie odpowiedzi lub braku obsługi klient nie może potwierdzić cofnięcia na serwerze. Także 401 po utracie 204 nie dowodzi wykonania konkretnego polecenia.
- Tylko właściciel może pobrać `GET /v1/sessions`. Pola `paired` i `development` zawierają odrębne oznaczenia generacji lub `null`. Oznaczenie powstaje ze skrótu z dodatkowym prefiksem i rolą. Nie jest poświadczeniem. `POST /v1/revoke` wymaga klucza właściciela i JSON z dokładnie dwoma polami `profile` oraz `generation`. Wybór dotyczy jednej odczytanej generacji. Sukces daje 204, brak dopasowania 409. Nie ponawiać z nową generacją bez nowej decyzji. Nie utrwalać nagłówków autoryzacji ani odpowiedzi właściciela.
- STOP w telefonie musi działać lokalnie także bez łączności. Telefon powinien przerwać głos i zadanie, wycofać lokalne uprawnienia, odrzucić spóźnione odpowiedzi i głosowo rozróżnić odłączenie lokalne od potwierdzenia serwera. Przy braku potwierdzenia właściciel może osobno sprawdzić profil. Nie wznawiać sesji ani nie ponawiać działania w tle.

## Trwałość, czas i koszty

[Rejestr](../backend42/ledger.mjs) przy każdym konflikcie zapisu ponownie porównuje uprawnienie. Zmiana telefonu lub cofnięcie usuwa jego poświadczenie i powiązane zgody. Nowe zadania mają oznaczenie roli `profile90`. Unieważnienie wygasza kontynuacje i sterowanie głosem tylko tej roli. Starsze zadania pozostają związane z usuniętym poświadczeniem. Nowe parowanie nie może ich kontynuować. Zaproszenie jest odrębnym, pięciominutowym uprawnieniem właściciela. Profil próbny zachowuje godzinny termin, zwykłe parowanie działa do wymiany lub cofnięcia. Termin zadania pozostaje niezależny.

Zachowujemy liczniki i dane potrzebne do rozliczenia trwającej pracy. Spóźniony potwierdzony koszt można rozliczyć bez oddania wyniku. Nieznany koszt pozostaje zarezerwowany. Nie zwracamy wysłanych bloków mikrofonu. W tym samym procesie zapis lub niepewny wynik zapisu od razu zatrzymuje stare strumienie. W innym procesie serwer sprawdza aktualny stan przed zleceniem pracy i przekazaniem kolejnego wyniku, także po rozliczeniu. [Scribe](../backend42/asr.mjs) sprawdza otwarcie, wznowienie, porcje ramek i odpowiedzi. Kolejki są ograniczone. W bezczynności sprawdzenie startuje po sekundzie, do tego dochodzi czas odczytu. Błąd odczytu zatrzymuje pracę. Nie da się wycofać już przekazanych danych ani zagwarantować równoczesnego odcięcia różnych procesów między ostatnim odczytem a operacją.

Dodatkowe odczyty rejestru przy transmisji mogą zwiększyć opóźnienie i koszt magazynu. Nie zmieniono limitów. Przed osobną decyzją o wdrożeniu potrzeba pomiaru opóźnień i oceny kosztu. Przy powrocie najpierw zakończyć aktywne sesje, zachować aktualny rejestr i jego nierozliczone kwoty. Nie przywracać kopii sprzed rozłączenia. Starszy serwer nie obsługuje cofania ani kontroli strumieni w tej postaci.

## Sprawdzenie lokalne

[Testy](../backend42/session90.test.mjs) używają pamięciowego rejestru ze współbieżnym zapisem, pętli zwrotnej i syntetycznych transportów. Obejmują konflikt wymiany, utratę potwierdzenia, terminy, izolację ról, odwołanie podczas rozpoznawania, generowania i syntezy oraz rozliczenie po unieważnieniu. Nie sprawdzają Cloud Run, rzeczywistego magazynu, dostawców, Androida ani TalkBacka.

```powershell
node --test backend42/session90.test.mjs backend42/asr.test.mjs backend42/ledger.test.mjs backend42/runtime70.test.mjs backend42/paths82.test.mjs backend42/budget71.test.mjs backend42/eleven.test.mjs
```

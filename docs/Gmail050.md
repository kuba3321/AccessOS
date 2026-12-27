# Odczyt wątku Gmaila w AccessOS 0.5.0

## Jak skorzystać

Połącz tylko wyznaczoną skrzynkę testową. Google udziela szerokiego dostępu do odczytu. Telefon sprawdza konto i dopuszcza wyłącznie wiadomości ze słowem AccessOS w temacie. Znacznik nie potwierdza tożsamości nadawcy. Nie traktuj cytowanych próśb jako poleceń Mili.

1. Wyszukaj wiadomości. Wpisz zwykłą frazę, np. „kurs języka”, albo zostaw puste pole dla odebranych. Google otrzyma frazę. Mila wymieni maksymalnie pięć wyników z numerami, nadawcami i tematami.
2. Wybierz numer od 1 do 5 i odczytaj wiadomość lub jej wątek. Przy braku numeru moduł użyje poprzedniego wyboru, a jeśli go nie ma, pierwszej pozycji na liście. Odczyt wątku wymaga wcześniejszej listy albo odczytu pojedynczej wiadomości.
3. Mila zapowie pozycję z listy. Przed każdym listem usłyszysz jego miejsce w wątku, nadawcę i temat. Przy ponad pięciu wiadomościach usłyszysz zakres obejmujący wybrany list i do czterech kolejnych. Gdy kolejnych jest mniej, zakres obejmie również wcześniejsze listy. Każda treść ma osobny limit 2500 znaków i zapowiedź skrócenia. Cytaty z wcześniejszych listów mogą się powtarzać.
4. Użyj pauzy, by przerwać mowę. Wznowienie korzysta z przygotowanych fragmentów. Po STOP rozpocznij ponownie od wyszukania. Po utracie aktywności, zablokowaniu telefonu lub odłączeniu nie wznawiaj lektury z pamięci poprzedniej sesji.
5. Dokładnej frazy możesz szukać lokalnie w wybranej pojedynczej wiadomości, również poza limitem głośnego odczytu. Mila czyta do trzech pasujących fragmentów. Po odczycie wątku zachowuje do tego pierwotnie wybrany list.

Analiza poczty jest wyłączona. Moduł nie zgaduje terminu, nie streszcza i nie porównuje listów. Zamiast tego proponuje odczyt albo znalezienie frazy. Pole odpowiedzi w menu pozwala odsłuchać własny tekst. Bez zapisu szkicu, wysyłki i generowania propozycji.

## Co sprawdza telefon

- OAuth Android i porównanie profilu z kontem testowym pozostają w [DailyAccess](../app/src/main/java/pl/accessos/DailyAccess.kt). Zakres [gmail.readonly](https://developers.google.com/workspace/gmail/api/auth/scopes) obejmuje całą skrzynkę. Filtr jest dodatkowym ograniczeniem aplikacji.
- [Historyczny klient OkHttp 4.12.0, obecnie tylko w testach](../app/src/test/java/pl/accessos/Mail48Http.kt) korzysta z GET w Gmail REST v1 na stałym hoście Google. [Lista wiadomości](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/list) ma stałe `maxResults=5` i zapytanie `subject:AccessOS in:inbox` lub `subject:AccessOS "fraza"`. Obowiązuje limit 160 znaków. Każde słowo zaczyna się literą lub cyfrą. Później dopuszczalne są również znaki łączące, kropka, podkreślenie, @, plus i łącznik. Operatory, cudzysłowy i znaki sterujące są odrzucane. Puste wyniki lub odrzucone wyszukiwanie usuwają poprzedni wybór.
- [Nagłówki wiadomości](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/get) zawierają m.in. temat i identyfikator wątku. Najpierw dekodujemy nagłówek w formacie B lub Q według [RFC 2047](https://www.rfc-editor.org/rfc/rfc2047). Następnie sprawdzamy osobne słowo AccessOS. Pomijamy szkice, spam i kosz. Brak wymaganego pola, sprzeczne nagłówki albo nieprawidłowy temat zatrzymują daną operację.
- [Wyszukiwanie w API](https://developers.google.com/workspace/gmail/api/guides/filtering) dopasowuje wiadomości. [Odczyt wątku](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.threads/get) pobiera wyłącznie metadane `threads/{id}` po wyborze z listy. Telefon sprawdza identyfikatory, tematy i etykiety wszystkich zwróconych wiadomości oraz obecność wybranej pozycji. Dopiero potem pobiera osobno treść do pięciu sprawdzonych wiadomości w [kolejności Gmaila](https://developers.google.com/workspace/gmail/api/guides/threads). Zmiana tożsamości lub tematu w odpowiedzi zatrzymuje cały odczyt. Wyszukanie wymaga do sześciu żądań. Odczyt wątku z gotowej listy wymaga do sześciu kolejnych.
- Ograniczenia na żądanie obejmują 6 sekund, 8 KiB dla listy, 32 KiB dla metadanych wiadomości lub wątku i 768 KiB dla pojedynczej pełnej wiadomości. Klient nie podąża za przekierowaniami. Odczytuje pierwszą dostępną część tekstową, w drugiej kolejności tekst HTML. Nie pobiera osobno załączników. Pełna odpowiedź może zawierać dane załączników.
- [Sesja](../app/src/main/java/pl/accessos/Mail48.kt) przechowuje listę wyników i pojedynczy wybór w pamięci. `cancel()` unieważnia stan bez oczekiwania na pracownika i przerywa bieżące żądanie. Po błędzie lub STOP nie jest zwracany częściowy tekst. Nie zapisujemy treści wyjątków, adresów zapytań, odpowiedzi ani tokenów w logach.

Przy odmowie dostępu sprawdź połączenie konta. Przy błędzie sieci sprawdź połączenie i wyszukaj ponownie. Przy braku listu powtórz wyszukiwanie. Limit lub awaria serwera oznaczają przerwę. Błędy parametrów, niepełne dane, kodowanie i temat spoza testu mają oddzielne wskazówki. Można odłączyć konto w aplikacji i oddzielnie cofnąć dostęp w Google.

## Zasady Google i dostęp przez AI

Stan dokumentacji na 25 grudnia 2026 r. Weryfikacja obejmuje Gmail REST v1, dokumentację Google bezpośrednio i indeks Context7 `/websites/developers_google_workspace_gmail_api`. Indeks nie potwierdził wersji, dlatego kontrakt opiera się na odsyłaczach do REST v1 powyżej.

[Zasady Google Workspace](https://developers.google.com/workspace/workspace-api-user-data-developer-policy) uwzględniają streszczanie przez AI wśród zastosowań poczty. Przekazanie danych wykonawcy na potrzeby funkcji wymaga uzasadnionego, widocznego dla użytkownika celu i jego zgody. Obowiązują zasady Limited Use, ich ujawnienie użytkownikowi oraz ograniczenia dotyczące wykonawców i dostępu ludzi. Niedopuszczalne jest użycie tych danych do ulepszania wspólnego modelu. Google klasyfikuje dostęp jako ograniczony i wskazuje [wymóg oceny bezpieczeństwa przy transmisji lub przechowywaniu na serwerach](https://developers.google.com/workspace/gmail/api/auth/scopes). Samo udzielenie OAuth nie stanowi zgody na przekazanie listów zewnętrznemu modelowi.

W tym pilocie wyniki i korespondencja pozostają na telefonie po pobraniu z Gmaila. Nie przekazujemy ich do modelu, historii dostawcy ani zdalnej syntezy. Pytanie użytkownika w rozmowie online może trafić do usługi głosu i planisty. Nie cytuj w nim prywatnej wiadomości. Wyszukanie z menu pozwala ominąć planowanie zdalne.

Według [warunków Google Workspace](https://developers.google.com/workspace/terms) od 1 lutego 2027 r. obowiązuje [Workspace AI Tools Addendum](https://workspace.google.com/terms/ai-tools/). Wymóg użycia Google MCP obejmuje także narzędzia sterowane przez model. Wyjątek wewnętrzny wymaga poświadczenia administratora Workspace. Dodatek ogranicza przetwarzanie do aktywnych, autoryzowanych zadań i zakazuje m.in. trenowania, dostrajania oraz tworzenia zestawów ewaluacji z tych danych. Odłączenie lub cofnięcie dostępu wymaga usunięcia danych objętych warunkami.

**Wniosek projektowy.** Nawet lokalny odczyt uruchamiany przez plan modelu należy objąć tym wymaganiem. Przed terminem trzeba wyłączyć zlecanie odczytów REST przez model, jeżeli nie powstanie uzgodniona, zgodna integracja. Ręczne odczyty bez AI należy zachować odrębnie. [Google opisuje wymagania klienta OAuth i Google MCP](https://developers.google.com/workspace/gmail/release-notes). [Narzędzie get_thread](https://developers.google.com/workspace/gmail/api/reference/mcp/tools_list/get_thread) wymaga osobnego sprawdzenia zakresów, przepływu danych i limitów. Nie skonfigurowano tej usługi w tym module.

## Sprawdzenie i wycofanie

[Testy sesji](../app/src/test/java/pl/accessos/Mail48Test.kt), [żądań](../app/src/test/java/pl/accessos/Mail48HttpTest.kt) i [wątku](../app/src/test/java/pl/accessos/Mail50ThreadTest.kt) używają fikcyjnych danych. [Próby HTTP na Androidzie](../app/src/androidTest/java/pl/accessos/Mail50HttpTest.kt) podstawiają odpowiedzi przed siecią. Obejmują pustą listę, kodowany temat, wybór i niezgodne metadane. Nie zastępują próby OAuth i odczytu na autoryzowanym koncie.

Próba odbiorowa na zatwierdzonym środowisku testowym wymaga listy z dwiema fikcyjnymi wiadomościami w jednym wątku. W 0.4.8 brakowało takiej operacji. Po zmianie należy sprawdzić kolejność, pauzę w drugim liście, wznowienie od przerwanego fragmentu i STOP przy pobieraniu. Po STOP nie wolno usłyszeć spóźnionej treści. Po błędzie trzeba odzyskać kontrolę przez nowe wyszukanie. Bez zrzutów, nagrań, zapisywania korespondencji i uruchamiania TalkBacka.

Wycofanie funkcji wymaga odłączenia odczytu wątku w menu i w planach rozmowy oraz spójnego wycofania obsługi `thread`. Zachowaj ochronę wyszukiwania i blokadę wysyłki. [Plan i zakres prób](superpowers/plans/2026-12-25-gmail.md).

## Po integracji

[Odbiór na emulatorach, zakres prób i pozostałe ograniczenia](../dowody/0.5.0/README.md).

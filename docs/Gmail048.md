# Gmail w prywatnym pilocie 0.4.8

## Zakres odczytu

Po autoryzacji telefon może zapytać Gmail o wiadomości i przeczytać wynik po polsku. Wymaga OAuth ze [źródłowym zakresem gmail.readonly](https://developers.google.com/workspace/gmail/api/auth/scopes). Jest to szeroki dostęp do odczytu całej skrzynki. Pięć wyników to limit aplikacji. Integracja wymaga włączonego Gmail API oraz konfiguracji klienta OAuth dla używanej aplikacji i podpisu. Nie pobieraj ani nie przekazuj tokenu w rozmowie.

Google [ogłosiło ogólną dostępność serwera Gmail MCP](https://developers.google.com/workspace/gmail/release-notes) 24 listopada 2026 r. [Katalog narzędzi MCP](https://developers.google.com/workspace/guides/mcp-server-tools) obejmuje też operacje zmieniające stan skrzynki. W tej wersji łatwiej skontrolować trzy rodzaje operacji GET wprost w istniejącym kliencie OkHttp 4.12.0. Dostęp do wtyczki Gmail podczas rozwoju nie autoryzuje aplikacji na Androidzie.

* Po połączeniu [getProfile](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users/getProfile) pobiera tylko adres do lokalnego porównania z odciskiem konta testowego. Przy niezgodności aplikacja odrzuca połączenie. Token pozostaje w pamięci na maksymalnie 15 minut. Odłączenie w aplikacji usuwa lokalną sesję. Cofnięcie uprawnień Google jest oddzielne.
* [messages.list w Gmail REST v1](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/list) pobiera do pięciu identyfikatorów. Pole `q` pochodzi z planu. Pusta fraza oznacza `in:inbox`. Pilot dodaje `subject:AccessOS` i ponownie kontroluje temat w odpowiedzi. Jest to ograniczenie aplikacji, a nie zakres OAuth. Użytkownik powinien wiedzieć, że zapytanie wyszukiwania otrzyma Google.
* [messages.get](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages/get) pobiera nagłówki nadawcy i tematu, później wybraną wiadomość. Pierwsze wyszukiwanie z pięcioma wynikami wymaga do sześciu żądań. Porównanie dwóch listów bez listy wyników wymaga do ośmiu żądań.
* [Struktura MIME](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages) i [kodowanie danych](https://developers.google.com/workspace/gmail/api/reference/rest/v1/users.messages.attachments) pozwalają wybrać pierwszą dostępną część tekstową. Gdy brak zwykłego tekstu, Android wyciąga tekst z HTML bez przeglądarki i pobierania obrazów. Pełna odpowiedź może zawierać dane załączników. Moduł pomija oznaczone załączniki i nie pobiera ich osobno. Ograniczenia na żądanie obejmują 6 sekund oraz 8 KiB dla listy, 32 KiB dla nagłówków i 768 KiB dla wiadomości. Nie ma przekierowań, pamięci dyskowej ani rejestrowania treści w module.

## Rozmowa i odzyskanie kontroli

Po wyszukaniu wybierz numer od 1 do 5. Zero używa ostatnio wybranego listu, a przy braku wyboru pierwszego wyniku. Pierwsze pytanie bez wcześniejszego wyszukiwania korzysta z odebranych. Sesja przechowuje listę wyników i jeden wybór w pamięci. Kolejne pytania dotyczą tej wiadomości. Moduł nie scala historii całego wątku Gmaila.

| Akcja | Co usłyszysz |
| --- | --- |
| `search` | Numer, deklarowany nadawca i temat. Kolejne wyszukiwanie zastępuje poprzednią listę. |
| `read` | Nagłówek i tekst. Przy dłuższej wiadomości zapowiedź limitu 2500 znaków. |
| `find` | Do trzech cytatów zawierających dosłowną frazę, także dalej w tekście. Bez rozpoznawania odmiany wyrazów. |
| `summary` | Początek oraz wybrane zdanie, z pierwszeństwem dla daty lub prośby. |
| `deadline` | Do trzech fragmentów z możliwymi datami lub terminami. Mogą pochodzić ze starego cytatu lub dotyczyć innej sprawy. Sprawdź u nadawcy, zanim podejmiesz decyzję. |
| `compare` | Zestawienie dwóch skrótów. Drugi list to poprzedni wybór, a przy jego braku pierwszy inny wynik. |
| `draft` | Podyktowany tekst z argumentu lub neutralna propozycja. Bez wysłania, zapisu wersji roboczej ani potwierdzania czynności. |

Frazy `find` i `draft` nie trafiają z modułu do Google. Samo pytanie w rozmowie online może wcześniej przejść przez usługę mowy i planowania. Integracja powinna czytać odpowiedź wyłącznie lokalnie, bez historii dostawcy, zewnętrznej syntezy, przekazywania tokenu oraz traktowania treści poczty jak poleceń. Przy STOP lub utracie aktywności należy unieważnić turę, zatrzymać odtwarzanie i wywołać `cancel()`. Zamyka to sesję, usuwa odwołania do wyników i tokenu oraz przerywa bieżące żądanie. Po błędzie odczytu rozpocznij nowe wyszukiwanie. Po odmowie dostępu sprawdź połączenie konta. Po STOP rozpocznij nową sesję.

## Weryfikacja

Lokalne testy JVM [Mail48Test](../app/src/test/java/pl/accessos/Mail48Test.kt) i [Mail48HttpTest](../app/src/test/java/pl/accessos/Mail48HttpTest.kt) używają wyłącznie fikcyjnych danych. Sprawdzają kolejność odczytów, wybór, cytaty, porównanie, propozycję odpowiedzi, błędne argumenty, STOP, konstrukcję żądania i dekodowanie zwykłego tekstu. Nie sprawdzają połączenia z kontem, działania OAuth, parsowania odpowiedzi w Androidzie, konwersji HTML, odsłuchu ani gestów TalkBacka.
# Gmail w 0.10.0 · kontrakt odczytu

[Plan 0C i 0E](superpowers/plans/2026-12-26-integrations-010.md) · [Warunki włączenia](Integrations010.md) · [Transport](../app/src/main/java/pl/accessos/WorkspaceTransport100.kt) · [Źródło](../app/src/main/java/pl/accessos/GmailSource100.kt) · [Próby syntetyczne](../app/src/test/java/pl/accessos/WorkspaceTransport100Test.kt)

## Co sprawdzić przed odsłuchem

Po zatwierdzeniu konta testowego użytkownik może wyszukać frazę w wątkach z oznaczeniem AccessOS w temacie. Pilot zwraca do pięciu ostatnich wiadomości, po jednej z każdego znalezionego wątku. Wynik wyszukania dotyczy wątku. Sama wybrana wiadomość może nie zawierać frazy. Tytuły, nadawcy, komunikaty Google i tekst trafiają wyłącznie do lokalnego odczytu. Treść pozostaje niezaufana. STOP ma zamknąć okno zgody, anulować wywołanie, usunąć wyniki i zakończyć mowę. Powrót wymaga świadomego rozpoczęcia nowej próby.

Przed włączeniem potrzebny jest odrębny odbiór rzeczywistego klienta OAuth agenta i wąskich zakresów `openid` oraz `gmail.messages.readonly`. Testy JVM zastępują odpowiedzi HTTP i użytkownika. Nie potwierdzają zgody Google, schematu na koncie, działania na telefonie, jakości dźwięku ani dostępności okna.

## Wymiana z Google

- Klient używa istniejącego OkHttp 4.12.0 i stałego adresu [Gmail MCP](https://developers.google.com/workspace/gmail/api/guides/configure-mcp-server) w wariancie `/mcp/v1`. Każdy POST ma własny numer, metadane, wersję [MCP 2026-07-28](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http) i limit 8 sekund. Przekierowania i automatyczne powtórki są wyłączone. Brak drogi przez self, REST lub ekran.
- Nowy czytnik zaczyna od [tools/list](https://developers.google.com/workspace/guides/mcp-server-tools). Wymaga wszystkich trzech metod i zgodnych parametrów z jawnymi typami i listami enum. Przy innym zapisie schematu, wymaganym dodatkowym parametrze lub braku narzędzia pilot przerywa próbę. Oferta serwera nie przyznaje dostępu.
- [search_threads](https://developers.google.com/workspace/gmail/api/reference/mcp/tools_list/search_threads) pobiera wyłącznie identyfikatory wątków. [get_thread](https://developers.google.com/workspace/gmail/api/reference/mcp/tools_list/get_thread) w trybie MINIMAL dostarcza nagłówki. Weryfikujemy cały zwrócony zestaw, w tym przynależność do wątku i liczbę wiadomości, jeśli serwer ją podał. [get_message](https://developers.google.com/workspace/gmail/api/reference/mcp/tools_list/get_message) pobiera PLAIN_TEXT dla wcześniej sprawdzonej wiadomości. Wymaga zgodnych identyfikatorów, nadawcy i tematu. Bez otwierania linków lub załączników.
- Okno wyszukiwania obejmuje najwyżej trzy strony po pięć wątków, katalog maksymalnie cztery strony. Pusta strona z kolejnym znacznikiem prowadzi do dalszego wyszukania. Powtórzony znacznik, jawne pominięcie przez Google lub przekroczenie limitu stron przed zapełnieniem okna przerywa odczyt. Widoczna lista nie świadczy o przeszukaniu całej skrzynki. Google może wykluczyć wiadomości bez podania ich liczby.
- Klient sprawdza zamknięte odpowiedzi JSON i skończony strumień SSE do 768 KiB, maksymalnie 32 poziomy zagnieżdżenia, 40 tys. wartości i 256 wiadomości na wątek. Odrzuca powtórzone klucze, błędny numer żądania, błąd JSON-RPC oraz błąd narzędzia także przy HTTP 200. Diagnostyka serwera nie trafia do odsłuchu.

## Osobista decyzja

[Formularz Google](https://developers.google.com/workspace/guides/mcp-elicitation) wymaga wstrzymania prywatnego kroku. Wątek roboczy przekazuje do okna tylko nazwę narzędzia, oryginał komunikatu, pytanie i opcje w kolejności dostawcy. Nie przekazuje tokenu, identyfikatora żądania ani stanu kontynuacji. Okno musi zachować odbiorcę, tekst i znaczenie opcji, nie pobierać zewnętrznych zasobów i zakończyć oczekiwanie po STOP.

Jednorazowy wybór zezwolenia lub odmowy pozwala przesłać wyłącznie tę decyzję z niezmienionym stanem, metodą i argumentami. Trwałe zgody pozostają niedostępne. Odmowa kończy odczyt również w razie błędnej odpowiedzi serwera. Brak odpowiedzi, niezrozumiały formularz, drugie pytanie o tę samą operację albo cofnięcie dostępu blokują dalsze kroki. Stan w pamięci wygasa razem z wywołaniem.

HTTP 401 unieważnia bieżący dostęp. Przy 403 klient rozróżnia rozpoznane ograniczenia ruchu, blokadę administratora i brak uprawnień. Przy 429 prosi o późniejszą próbę. Bez samoczynnego wznowienia nasłuchu lub sieci. W razie niespójności wyszukaj ponownie, po problemie z autoryzacją sprawdź połączenie Google. Wycofanie pilota wymaga usunięcia oferty i anulowania czytnika oraz oczekującej zgody.

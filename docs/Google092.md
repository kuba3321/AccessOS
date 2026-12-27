# Gmail i autoryzacja w 0.9.2

Lokalny pilot, jedna testowa skrzynka, bez rozszerzenia zgód. W [DailyActivity](../app/src/main/java/pl/accessos/DailyActivity.kt) użytkownik przechodzi przez Moje sprawy → Integracje i sterowanie → Gmail testowy. Konto ma pochodzić z izolowanego urządzenia do prób poczty, oddzielnego od sterowania Androidem. Program korzysta z play-services-auth 22.0.0. Nie autoryzowano konta w tym etapie.

## Co usłyszy użytkownik

Mila lokalnie wyjaśnia zakres odczytu. Po potwierdzeniu zwolnienia nagrywarek mówi, że mikrofon Mili jest wyłączony. Użytkownik może powtórzyć instrukcję, zrezygnować lub samodzielnie wybrać konto i odpowiedzieć Google. Powrót do Mili uwidacznia wybór sprawdzenia konta albo anulowania. Samo otwarcie widoku nie jest potwierdzeniem autoryzacji.

Każda próba ma osobny numer lokalny, sesję i maksymalnie dwie minuty do zatwierdzenia po powrocie. Wynik nie przechodzi przez zapisany stan Androida. STOP, zmiana profilu, utrata procesu czy blokada unieważniają próbę. Sam powrót nie uruchamia mikrofonu. W oknie Google działa jego własna nawigacja, w tym Wstecz.

## Dostęp w pilocie

- [AuthorizationClient](https://developer.android.com/identity/authorization) uzyskuje zgodę na dostęp do danych. [AuthorizationRequest.Builder](https://developers.google.com/android/reference/com/google/android/gms/auth/api/identity/AuthorizationRequest.Builder) służy do jawnego wyboru konta i pomijania wcześniej przyznanych zakresów. Telefon przyjmuje wyłącznie gmail.readonly. To zastrzeżony [zakres Google](https://developers.google.com/workspace/gmail/api/auth/scopes) umożliwiający odczyt skrzynki. Lokalny test zawęża odczyt do korespondencji AccessOS.
- [DailyAccess](../app/src/main/java/pl/accessos/DailyAccess.kt) sprawdza oznaczenie konta bezpośrednio u dostawcy. Poprzedni odcisk adresu identyfikuje skrzynkę testową. Nie jest mechanizmem logowania właściciela. Token pozostaje w pamięci procesu do 15 minut. Kolejka odczytu sprawdza uprawnienie także po pauzie.
- Odłączenie w Mili nie usuwa zgód na koncie Google. Zmiana konta kończy poprzednią sesję. Po odmowie 401 lub 403 dostęp lokalny wygasa. Odmowa 403 może dotyczyć również limitów. Przy osobnej decyzji o zarządzaniu uprawnieniami Mila otwiera oficjalną stronę połączeń po wyłączeniu mikrofonu. Właściciel sam sprawdza konto i cofa dostęp. Aplikacja nie deklaruje wykonania tej czynności. Bez obietnicy wykrywania wszystkich wylogowań w obcej aplikacji w czasie rzeczywistym.

## Przejście na oficjalny serwer MCP

[Warunki Workspace](https://developers.google.com/workspace/terms) wskazują wejście [Workspace AI Tools Addendum](https://workspace.google.com/terms/ai-tools/) w życie 1 lutego 2027. Przyjmujemy, że AccessOS podlega wymogowi korzystania z Google MCP. Nie zakładamy wyjątku dla certyfikowanej integracji wewnętrznej. Konserwatywnie od północy czasu warszawskiego [Workspace92](../app/src/main/java/pl/accessos/Workspace92.kt) blokuje też ręczny odczyt i nowe łączenie dawnego klienta REST w tej aplikacji. Zależy to od poprawnego czasu urządzenia. Należy wycofać stare wydania przed terminem.

Kontrakt rozpoznaje wyłącznie oficjalny adres https://gmailmcp.googleapis.com/mcp/v1 i zamknięty katalog operacji search_threads oraz get_thread. Nie mapujemy odczytu na narzędzia zapisu. Brak odrębnej autoryzacji prowadzi do odmowy. W 0.9.4 nie ma klienta sieciowego MCP ani zgody na przekazywanie korespondencji AI.

Przed włączeniem 0.10.x wymagane są sprawdzenie [aktualnej konfiguracji Google](https://developers.google.com/workspace/gmail/api/guides/configure-mcp-server), oddzielny klient OAuth typu AI agent i obsługiwany sposób autoryzacji na urządzeniu, ocena zasad użycia i usuwania danych, minimalne uprawnienia, walidacja tożsamości i zakresu po każdej zmianie konta, ponowna zgoda oraz kontrola rozłączenia. Nie używać sekretu klienta w APK, nie przekazywać modelowi tokenu i nie stosować nawigacji po interfejsie jako obejścia.

# AccessOS 0.9.4 · Secure Identity

**Prywatny pilot lokalny, 26 grudnia 2026.** Kod telefonu i serwera z etapów 0.9.0–0.9.4. Brak wdrożenia. Ostatnie potwierdzone wydanie w Warszawie to [0.8.1](../../docs/Deploy081.md). Brak nowego odczytu konfiguracji chmury. Bez udostępniania tacie przed 1.0.

## Telefon i zgody

W aplikacji otwórz Moje sprawy → Integracje i sterowanie → Bezpieczeństwo i aktywne sesje. Możesz przerwać dostęp lokalny także bez sieci. Mila rozróżnia ten wynik od potwierdzonego odłączenia na serwerze. W razie braku potwierdzenia nie zakładaj wygaśnięcia poświadczenia na serwerze. Po aktualizacji sprawdź ponownie uprawnienia. Po wylogowaniu z Mili osobno sprawdź zgody u dostawcy konta.

| Etap | Co jest w kodzie | Granica działania |
|---|---|---|
| 0.9.0 | [Sesja urządzenia](../../docs/Session090.md), rozdzielenie kolejnych parowań, odrzucanie spóźnionych odpowiedzi | Zdalne odwołanie wymaga zgodnego serwera. [Poprawka dla 0.8.1](../../docs/Release090.md) czeka na zgodę |
| 0.9.1 | [Prywatny krok](../../docs/Handoff091.md). Mila zwalnia nagrywarki przed autoryzacją. Brak potwierdzenia zatrzymuje przejście. Użytkownik może anulować albo poprosić o świeże sprawdzenie | Nie wznawia mikrofonu ani czynności automatycznie. Wysłanego dźwięku nie można wycofać |
| 0.9.2 | [Gmail testowy](../../docs/Google092.md). Wybór konta, zakres tylko do odczytu, sesja do 15 minut w RAM. Rozdzielone odłączenie w Mili i cofnięcie zgody w Google | Brak prób z kontem. Nie ma połączenia z MCP. Stara ścieżka blokowana od 1 lutego 2027 |
| 0.9.3 | [R0–R4](../../docs/adr/0028-identity-09.md). Nawigacja po dozwolonych kartach i przewijanie bez dodatkowej zgody tam, gdzie pozwala lokalna polityka. Wrażliwe usuwanie z pamięci po jednorazowym uwierzytelnieniu systemowym | Wyłącznie wskazane operacje. Autoryzacja bankowa pozostaje u użytkownika. [Kontekst jednego pytania](../../docs/Context093.md) wymaga nowego parowania i serwera 93. Model może poznać rodzaj wpisu albo preferowane tempo. Treść wpisu pozostaje lokalna |
| 0.9.4 | [Migracja i edycja pamięci](../../docs/Storage094.md) oraz [poznawanie publicznych ekranów](../../docs/Paths094.md). W aplikacji z internetem osobna zgoda na wizytę, karty lub pojedyncze przewinięcie zwykłej listy | Tylko izolowany pilot bez kont, bez WebView i rozpoznawania prywatnych widoków. Brak próby rzeczywistej aplikacji internetowej |

## Pakiet i powrót

- Prywatny plik poza Git `wydania/AccessOS-0.9.4.apk`, pakiet pl.accessos.pilot, versionCode 37. Zweryfikowany podpis v2, ten sam certyfikat co w 0.8.3. SHA-256 `EB55C3A2DF8BB9F9EF91C98C66447FC180AB7B2F9D711677E9434224BCAC85B0`.
- Poprzedni APK zachowany. SHA-256 `9D333949615BB5D7606A2DA97F99D2E27033D77CEBB0FE08554A07BFDA014618`. Po pierwszym odczycie i migracji do formatu 94 stara aplikacja nie odczyta pamięci. Zachowanie danych wymaga kodu zgodnego z 94. Nie czyść danych w ramach zwykłego powrotu.
- Lokalne punkty Git refs/accessos/control083, refs/accessos/control090 oraz refs/accessos/control094. Odrębny refs/accessos/revoke081 zawiera tylko poprawkę sesji dla starszego serwera. Nie wdrażaj bez zgody. Zachowaj najnowszy rejestr odwołań i rozliczeń.

## Zakres sprawdzenia

- [Próba Androida](../../app/src/androidTest/java/pl/accessos/Identity94OfflineTest.kt) w izolowanym AVD Secure094 z Androidem 16, bez kont, w trybie samolotowym i bez uprawnienia mikrofonu. Wariant debug. Potwierdzono szyfrowanie kluczem Android Keystore, migrację syntetycznego magazynu 83 do 94, ponowne otwarcie i odmowę odczytu oraz zapisu po cofnięciu lokalnego dostępu. Sprawdzono zamknięcie sesji, blokadę uzyskania nowego pozwolenia na nagrywanie w prywatnym kroku i brak możliwości użycia wcześniejszego pozwolenia. Nagrywarka nie była aktywna. Pakiety debug usunięto i emulator wyłączono.
- Lokalnie 57 wybranych przypadków JVM w ośmiu klasach obejmujących sesję, kontekst, zgodę, powrót, sprawy, pamięć, publiczne widoki i Workspace. Osobno w trakcie prac kontrolowano format i integralność danych. W warsztacie głosu agent wykonał również pełny zestaw JVM debug. W trakcie integracji poprawiono obsługę opcjonalnego profilu, termin ważności i walidację starego formatu. Po ostatnich poprawkach edytora i komunikatu odłączenia zbudowano prywatny pakiet. Bez powtórki próby urządzenia.
- Serwer lokalny, 52 przypadki w session90, server, context93 i paths82. Oddzielny pakiet poprawki dla 0.8.1 przeszedł 41 przypadków na tej samej podstawie testowej. Wyniki częściowo się pokrywają. Próby na pętli zwrotnej z atrapami dostawców. Nie potwierdzają transmisji w chmurze.
- Do odbioru pozostają faktyczne odcięcie strumienia z aktywnego mikrofonu i opóźnienie odwołania w chmurze, biometryka i kod urządzenia, autoryzacja Google, aplikacja sieciowa, obsługa bez wzroku, powrót po restarcie i przy braku miejsca oraz fizyczny Samsung. Nie uruchamiano TalkBacka ani płatnych prób. Bez zmian modeli, limitów i abonamentów.

## Zespół

Trzy równoległe warsztaty Git. Agent server90 przygotował odwołanie na serwerze, protokół 93 i recenzję połączenia z aplikacją. Agent handoff91 zajął się zatrzymaniem dźwięku i powrotem do nawigacji. Agent vault94 wdrożył migrację, pamięć oraz rozpoznawanie publicznych struktur. Lead zintegrował zmiany, sesję, ekrany i obsługę odmowy, autoryzację Google i Androida, zgodę na kontekst, wydzielił poprawkę chmurową i sprawdził wydanie. Użyto instrukcji Superpowers do równoległej pracy, TDD i weryfikacji, narzędzi Android SDK, Git i oficjalnej dokumentacji Google. Zachowano dotychczasowe mechanizmy kontroli stanu i weryfikacji inspirowane ARTEMIS. Nie dodano drugiego środowiska wykonawczego.

[Plan i warunki techniczne](../../docs/superpowers/plans/2026-12-26-secure-identity.md) · [Decyzja architektoniczna](../../docs/adr/0028-identity-09.md)

# AccessOS 0.9.5 · Assisted Sign-In & Task Continuity

Lokalny pilot 26 grudnia 2026. Zakończenie implementacji Secure Identity. [Instrukcja dla operatora](../../docs/Help095.md) · [Decyzja](../../docs/adr/0029-assisted-095.md) · [Plan](../../docs/superpowers/plans/2026-12-26-assisted-095.md).

## Co zmienia się dla użytkownika

Po poleceniu dotyczącym osobno dopuszczonej aplikacji Mila przerywa rozmowę i czeka na zwolnienie mikrofonu przed jej otwarciem. Aplikacja może mieć aktywną sesję. Jeśli wyświetli logowanie, konto lub klucz dostępu wybiera użytkownik w interfejsie aplikacji i systemu. Mila podaje lokalną instrukcję, w tym alternatywę w razie braku podpowiedzi.

Ten sam skrót asystenta prowadzi do panelu powrotu. STOP i Wstecz anulują. Dostępne opcje zależą od zgód i parowania. Czas na pomoc wynosi 1, 2 albo 5 minut. Wcześniejsza autoryzacja wygasa niezależnie. Użytkownik może zezwolić na zachowanie krótkiego polecenia w RAM do lokalnego przypomnienia, bez zgody na kolejny odczyt chmurowy.

[Pomoc z kursorem](../../docs/Probe095.md) obejmuje tylko jednoznaczne, puste pole nazwy użytkownika. Nie gwarantuje wyświetlenia podpowiedzi. Przy haśle, kodzie, oknie systemowym, klawiaturze lub nieznanym układzie kontrola odmawia działania. [Nowy odczyt](../../docs/Read095.md) wymaga poprawki sesji po stronie serwera, nowego parowania deweloperskiego i odrębnych zgód. Wybiera pojedynczy pasywny tekst z aktualnego widoku. Brak potwierdzenia tożsamości konta. Bez ponawiania operacji i podawania sekretów.

## Zakres odbioru

- Trzy lokalne drzewa pracy. Agent focus95 przygotował sprawdzanie struktury i ustawianie kursora. Agent return95 przygotował panel, skrót oraz ustawienia. Agent goal95 przygotował ograniczony odczyt i sprawdził format żądań na lokalnej kopii kodu serwera. Korzystali m.in. z Android SDK, dokumentacji Androida i Context7 przy weryfikacji interfejsów. Superpowers wspierał koordynację, pracę w osobnych drzewach, TDD i weryfikację.
- Lead połączył ścieżki, uprawnienia, ograniczone zapamiętywanie celu i sterowanie sesją. Po recenzji poprawiono informację o dwóch żądaniach, odrzucanie zmienionej zgody, wejście po zamknięciu rozmowy i sprawdzanie widoku bezpośrednio przed wysyłką. Potwierdzenie struktury nie wznawia sterowania.
- W osobnym drzewie agenta szersze uruchomienie JVM ujawniło rozbieżność komunikatu Gmail po HTTP 401. Wynik wynosił 775/776. Doprecyzowano komunikat odmowy dostępu, bez zmiany uprawnień. Po integracji uruchomiono tylko potrzebne klasy. Login95Test, Read95Test, Assistance95Test, Probe95Test, Handoff91Test, Hands60Test, Mail48HttpTest i PublicLearning94Test dały 61 zaliczonych przypadków bez pominięć. Transport modelu i struktura okien w tych próbach były syntetyczne. Pełnego zestawu po poprawce nie powtarzano.
- Zbudowano pilot offline. Weryfikacja podpisu APK v2, ten sam certyfikat co 0.9.4. Pakiet pl.accessos.pilot, wersja 0.9.5, kod 38. Zgodność 15 wcześniejszych próbek głosu z galerią. Nie wykonywano nowych generacji.
- Bez wdrożenia, wywołań modeli, urządzeń, prób z kontami i TalkBackiem. Odbiór skrótu na Samsungu, rzeczywistych formularzy, dostępności, wyłączania mikrofonu na sprzęcie, powrotu do zadania po uwierzytelnieniu oraz transmisji po aktualizacji serwera pozostaje otwarty. Nie udostępniać tacie przed 1.0.

## Punkty powrotu

- Prywatny plik wydania poza Git w wydania/AccessOS-0.9.5.apk. SHA-256 `2D27918804100F67CE8E94A1BCEC59781AC1BB6B71F9AB48C63846B4EADB84C8`.
- Poprzedni pilot wydania/AccessOS-0.9.4.apk zachowany. SHA-256 `EB55C3A2DF8BB9F9EF91C98C66447FC180AB7B2F9D711677E9434224BCAC85B0`. Źródła refs/accessos/control094. Aktualny punkt refs/accessos/control095. Preferowane wyłączenie funkcji i cofnięcie uprawnień. Nie wymuszać obniżenia wersji na telefonie z danymi. Zachowano [format 94](../../docs/Storage094.md).
- [Ostatnie potwierdzone wdrożenie](../../docs/Deploy081.md) to 0.8.1. Nie sprawdzano stanu chmury w tej iteracji. Do zatwierdzenia przed użyciem kont pozostaje osobne wdrożenie [poprawki sesji](../../docs/Release090.md) z refs/accessos/revoke081. Nie wysyłać bieżącego katalogu do chmury.

# 0.3.0-local · Recenzja krzyżowa sesji

23 grudnia 2026 r. Autor adapterów audio sprawdził integrację innego autora. Próby na PC wykonano na JVM 17 z Kotlinem 2.2.10 i JUnit 4.13.2. Androida oceniono tu wyłącznie z kodu. Próby nie mierzą czasu do ciszy, stanu sprzętowego mikrofonu ani głośności na wyjściu.

## Wyniki prób JVM

W niezależnej kompilacji poleceniem Kotlin CLI przeszło **91/91 testów** z migawki około 19.36. Wcześniejsze przebiegi ujawniły błędy rozpoznawania formy „podać” (75/76) i ponownego otwierania listu po zmianie źródła (77/78). Po poprawkach oba testy przeszły. Liczba prób rosła podczas integracji.

W JShell wywoływałem [Session](../../app/src/main/java/pl/accessos/Session.kt) z atrapami przechowującymi funkcje `ready`, `result`, `started` i `done`. Scenariusze można powtórzyć w [PilotTest](../../app/src/test/java/pl/accessos/PilotTest.kt) i [GuardTest](../../app/src/test/java/pl/accessos/GuardTest.kt). STOP wewnątrz `render` to wymuszone zdarzenie graniczne. Obecny widok sam go nie wysyła.

| Przebieg | Wynik |
|---|---|
| START, STOP wewnątrz sygnału PRESS lub podczas rysowania STARTING | Przed poprawką atrapa otwierała mikrofon po anulowaniu, w drugim przypadku przy ekranie IDLE. Po poprawce zero wywołań `listen`, oba przebiegi kończą się w IDLE. STOP podczas rysowania LISTENING blokuje też późny READY. |
| Mikrofon otwarty, `voice.stop()` rzuca wyjątek | Przed poprawką zero wywołań `mic.cancel()`. Po poprawce jedno, potem ekran IDLE. |
| Wyjątek wewnątrz `listen` po otwarciu wejścia, oddzielnie STOP w trakcie rysowania błędu głosu | Poprzednio mikrofon pozostawał otwarty, w drugiej próbie po STOP przychodził FAULT. Po poprawkach wejście zostaje anulowane, a przerwanie blokuje awaryjne odtwarzanie. |
| STOP, nowa tura, stare `started`, `done(true)`, `done(false)` lub wynik mikrofonu | Stare wywołania nie uruchomiły następnego zdania ani nie przerwały nowego wejścia. Po błędzie głosu dało się ponownie wejść w LISTENING. |
| Ręczne wywołanie alarmu ustawionego na 8000 ms, potem decyzja OPEN | Jedna odpowiedź o błędzie, bez otwarcia listu. Stary alarm i decyzja wywołane podczas kolejnej tury nie zakłóciły jej wyniku. Nie mierzono czasu pracy zegara. |
| `stop(true)`, potem decyzja z poprzedniej tury | Przed korektą [Trace](../../app/src/main/java/pl/accessos/Turn.kt) wracał wpis STALE bez treści. Po korekcie historia pozostała pusta. W obu próbach bez dźwięku i zakładki. |
| Odczyt do końca jednozdaniowej atrapy, „cofnij o zdanie”, zakończenie wskazówki | Pierwotnie odczyt indeksu 1 przy rozmiarze 1 kończył się wyjątkiem. Po poprawce w [Conversation](../../app/src/main/java/pl/accessos/Conversation.kt) odtwarza się zdanie 0. Wbudowany list ma 20 zdań. |

## Sterowanie i dźwięk w Androidzie

[HomeView](../../app/src/main/java/pl/accessos/HomeView.kt) rozdziela STOP i Mów na dwa widoki. STOP działa od naciśnięcia. Ukryty widok odrzuca opóźnione kliknięcie. Po zakończeniu użytkownik ma 320 ms ochrony przed ponownym otwarciem mikrofonu. To wartość w kodzie. Sprawdzić również przytrzymanie przez koniec odtwarzania i drugie dotknięcie przed upływem ochrony.

W [MainActivity](../../app/src/main/java/pl/accessos/MainActivity.kt) awaryjne nagranie przy błędzie mowy pierwotnie pozostawiało przycisk Mów. Nieudane utworzenie odtwarzacza mogło pozostawić zajęty fokus audio. Po zmianie podczas nagrania widoczny jest STOP. Ścieżki pustego wyniku, wyjątku przy starcie i błędu odtwarzania zwalniają fokus. Wynik zgody na mikrofon wywołuje jedynie komunikat. Potrzeba kolejnego świadomego naciśnięcia.

Po uwadze z równoległej recenzji uzupełniłem [adapter](../../app/src/main/java/pl/accessos/LocalAudio.kt) o obserwację usunięcia urządzenia między zdaniami. [Testy logiki](../../app/src/test/java/pl/accessos/VoiceEngineTest.kt) obejmują zmianę wyjścia między klipami i zablokowanie zakończenia zdania po utracie trasy przy znaczniku. Telefon może zacząć grać przed otrzymaniem informacji o zmianie. **Nie potwierdzono prywatności odsłuchu.** Przed dopuszczeniem prywatnych danych potrzebny jest pomiar wycieku na głośnik także podczas syntezy kolejnego zdania.

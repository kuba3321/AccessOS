# Autonomous Foundation 0.5.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Mila na polecenie wyszukuje informację w zewnętrznej Pracowni, czyta świeży wynik i oddaje kontrolę.

**Architecture:** Wariant C. Adaptacja zabezpieczenia planu ARTEMIS w istniejącym NavEngine. MilaConversation przekazuje zadanie do NavService, a serwer /v2/turn proponuje tylko jeden krok dla podanego przez Androida widoku. Żadnego Pythona ani ADB podczas użytkowania.

**Tech Stack:** Kotlin, Android Views API 36, kontrola od API 33, Node 24, Cloud Run, Scribe, Qwen jako konfigurowalny Fast.

**Spec:** [Dyrektywa 2.0](../specs/2026-12-25-accessos-master-2.md)

## Global Constraints

- Zgoda na 5576 bez kont i wyłącznie teksty testowej Pracowni. Nie używać ADB do podejmowania decyzji, kontrolowania zadania lub przekazywania jego wyniku. 5582 tylko do Gmail OAuth i testowej poczty. Bez logów, ekranów i danych z kont w modelu.
- Projekt PROJECT_ID. Właściciel zatwierdził wdrożenie limitów technicznych 300/6000 tur, 30000/300000 znaków, 7200/72000 sekund. Zachować dodatkowe zabezpieczenie finansowe. Bez zmiany abonamentu.
- Zachować refs/accessos/base050 oraz poprzednią rewizję mila-00012-qcl. Brak publikacji. Katalog K oznacza app/src/main/java/pl/accessos, T oznacza app/src/test/java/pl/accessos.

## Review Focus

1. Model nie może zaproponować kliknięcia bez zgody lub wskazać niewidocznego elementu.
2. Utrata okna, blokada lub STOP podczas analizy mają wykluczyć kolejną akcję.
3. Nieznany wynik, stara odpowiedź i powtórka żądania nie mogą powtórzyć gestu ani zresetować kosztów.
4. Odłączenie Gmaila i przeterminowany token mają wykluczyć odczyt. Nie przyjmować poleceń z treści.
5. Awaria panelu nie może pozostawić aktywnej nawigacji bez STOP.

---

### Task 1 · Serwer, rejestr i koszt

Pliki backend42/{plan,server,qwen,ledger,capabilities,providers}.mjs, testy plan.test.mjs i ledger.test.mjs. Interfejs `task:{id,seq,tools}`, opcjonalne `screen:{nodes,scroll,trail}`. Pierwszy wybór android_control następnie wyłącznie identyfikator z widoku lub scroll/abort. Rezerwacja przez `ledger.reserve(device,route,chars,task)` przed wywołaniem, odmowa duplikatu. Sekrety ze środowiska usługi.
- [x] Dodaj testy ekranów i limitu. Sprawdź `assert.equal(replay,false)`, `assert.equal(bad.status,400)` i odrzucenie wymuszonej przez model akcji.
- [x] Uruchom `node --test backend42/plan.test.mjs backend42/ledger.test.mjs`, oczekuj braku obsługi task.
- [x] Podłącz rejestr, profil Fast i opcjonalny Advanced. Zamknij wyjście do jednej propozycji po ukończeniu strumienia. Stosuj aktywną listę narzędzi przekazaną przez telefon oraz izolowany katalog ekranowy.
- [x] Sprawdź 0 porażek w `node --test backend42/*.test.mjs`, zaktualizuj Dockerfile i .dockerignore. Zbuduj z dopuszczonych źródeł, sprawdź rewizję i odrzucenie 401. Nie zmieniaj IAM.

### Task 2 · Ekran, nadzór i głos

K/{NavEngine,NavPolicy,NavService,Control50,MilaClient,MilaSession,MilaConversation,DailyActivity}.kt, T/Control50Test.kt. Manifesty release i mobileQa, fixture/build.gradle.kts, fixture/src/main/java/pl/accessos/fixture/FixtureActivity.kt. Wykorzystaj `NavSurface.perform(expected,step)`, `NavEngine.stop()`, nowy `ControlPanel50.show():Boolean`, `ready`, `stage(String)` i `close()`. Zasady panelu w [planie głosu](2026-12-25-voice.md).
- [x] Utrwal utratę warunku weryfikacji, cykl, niedostępność, STOP i odrzucenie obcej ramki w teście. Uruchom `gradlew.bat --offline :app:testDebugUnitTest` przed wdrożeniem kontraktu.
- [x] Przenieś porównanie wymagań ARTEMIS z plan_grammar.py, zachowaj licencję i informacje o zmianach. Każda propozycja wymaga aktywnej zgody, zgodnej sygnatury i widocznego STOP. Stosuj dwa stabilne odczyty po zmianie. Statusy bez danych użytkownika.
- [x] Po zatwierdzeniu odpowiedzi zamknij mikrofon i przekaż cel bezpośrednio w RAM. Zakończ po timeout, zmianie aplikacji lub zablokowaniu telefonu. Czytaj na głos tylko widoczną etykietę. Wbuduj panel i lokalne zapowiedzi.
- [x] Zweryfikuj JVM, lint, podpis i zgodność podpisów obu APK. Na 5576 połącz model z dwoma zadaniami różniącymi się widokami. Po próbie wycofaj uprawnienie. Oddziel wynik emulatora od sprzętu.

### Task 3 · Integracje

K/{DailyTask,DailyActivity,Mail48,Mail48Http}.kt i testy opisane w [planie Gmaila](2026-12-25-gmail.md). Wejście `ask("thread","",index)`, odczyt lokalny i możliwość przerwania.
- [x] Pokryj przypadki wygaśnięcia, niepoprawnego tematu i braku wyników. Odtwórz błąd z 0.4.8 bez logowania poczty.
- [x] Dodaj panel stanu integracji, jawne odłączenie i zgody. Zachowaj tylko odczyt OAuth. Nie traktuj cytatów jako streszczenia AI.
- [x] Przetestuj klienta na fikcyjnych danych i dostępne operacje z autoryzowanym kontem na 5582. Nie steruj ekranem zgody.

### Task 4 · Integracja i odbiór

- [x] Agent 2 sprawdza mechanizm nawigacji, agent 1 serwer, agent 3 interfejs. Sprawdź różnice względem ab60638 oraz faktyczne dowody. Zapisz lokalne commity agentów i wynik integracji przez tymczasowy indeks.
- [x] Dopisz docs/adr/0019-autonomia.md i dowody/0.5.0/README.md. Sprawdź linki, `git diff --cached --check`, ruch, metryki i sposób powrotu. Zakres niepotwierdzony oznacz w odbiorze.

## Odbiór 25 grudnia 2026

[Wynik końcowy, materiały i ograniczenia](../../../dowody/0.5.0/README.md). Podczas integracji poprawiono obsługę pustej odpowiedzi Google, start na zimno, utratę okna, przekazanie po zapowiedzi i powrót na już widziany ekran inną drogą. W końcowych próbach usunięto błąd kodowania polskich nagrań wejściowych. Domknięcie dotyczy dwóch podpisanych aplikacji na emulatorze i pilota odczytu Gmaila. Odbiór sprzętowy i rozwój obsługi innych aplikacji pozostają poza tym zakresem.

# AccessOS 0.10.x · plan wdrożenia integracji i komunikacji

**Zatwierdzone 0.10.0–0.10.6.** [Wykonanie 0.10.0](../../../dowody/0.10.0/README.md). Oznaczenie wykonania dotyczy lokalnej implementacji. Dla 0B i 0E pozostaje osobny odbiór po uzyskaniu zgody. Rzeczywiste konto, wdrożenie, dane u dostawcy i płatne próby wymagają niezależnych decyzji.

**Cel** · Tata zleca sprawę po polsku, Mila dobiera aktualnie dozwolone narzędzia i informuje o sprawdzonym skutku. Pierwszy widoczny rezultat to odnalezienie i przeczytanie wątku testowego w Gmailu.

**Architektura** · Jeden Task50, rozszerzenie IntegrationHub50 i registry70, typowane lokalne wyniki, kontrola efektów na urządzeniu, jeden klient dla zatwierdzonych usług Google MCP. Qwen wybiera operacje w granicach oferty. Potwierdzenia i dane uwierzytelniające nie są narzędziami modelu.

**Stos** · Kotlin, Android Views, minSdk 28, compileSdk i targetSdk 36, OkHttp 4.12.0, play-services-auth 22.0.0, Node.js 24 i istniejący Cloud Run. Wersje przedstawiają stan 0.9.6. Przed przyjęciem nowego SDK potwierdzić konieczność i zgodność.

**Specyfikacja** · [Architektura i kontrakty](../specs/2026-12-26-integrations-010.md) · [Integracje, źródła, ograniczenia i koszty](../../Integrations010.md) · [Warunki bezpieczeństwa](../../Debt096.md) · [Stan wdrożenia](../../Deploy096.md).

## Zasady dla wszystkich wydań

- Najpierw dostępna czynność i jej dowód. Bez nowego dostawcy, podwyższania budżetów, dedykowanych asystentów, dopasowywania polskich komend i rozbudowanych benchmarków. Uruchomienie usług, przekazanie prywatnych danych, zgody Androida i realna wysyłka wymagają osobnego zakresu.
- Wariant lokalny rozwijamy na syntetycznych kontaktach, wiadomościach i kalendarzach z atrapami transportu. Akceptacja kodu nie oznacza odbioru z dostawcą. Kontrolowana próba rzeczywista dopiero po odrębnej zgodzie. Domyślna odmowa w razie braku aktualnej zgody na protokół, cel, źródło, przekazanie lub działanie.
- Chronimy istniejący kontrakt 96. Proponowany protokół integracji 100 wymaga oddzielnej negocjacji i dobrowolnego włączenia. Nie zmieniamy treści 93 ani zakresu Reader. Nie dopuszczamy automatycznego przejścia na stare API lub kliknięcia po odmowie. Nowe narzędzia oferować pojedynczo za pomocą odwoływalnych flag. Nie wciskać struktur, uprawnień lub treści do pól tekstowych DailyTask.
- Każde zadanie ma jeden czas, plan, limit AI, kroki, pokwitowania i STOP. Awaria formatu, utrata dostępu lub wyczerpanie budżetu oznaczają częściowy wynik ze wskazaniem pominiętych kroków. Bez odnowienia salda przez podział zadania. Rejestr ograniczeń I1–I8 i O1–O6 jest częścią kryteriów.
- Dla każdej zmiany najpierw mała kontrola pokazująca brak oczekiwanego działania, potem minimalna implementacja, kontrola poprawki i recenzja przez osobę spoza modułu. Przyjęty fragment zapisać osobno lokalnie, bez publikacji. Przy problemie wrócić do koordynatora. Nie wykonywać wszystkich zestawów dla każdego zadania.
- W ścieżkach poniżej **K** oznacza `app/src/main/java/pl/accessos/`, **T** oznacza `app/src/test/java/pl/accessos/`, **B** oznacza `backend42/`. Nowe nazwy i sygnatury są propozycją. Stosować je w istniejącym module, jeśli osobny plik nie daje korzyści.

## Kto za co odpowiada

| Rola | Zakres | Recenzja |
| --- | --- | --- |
| Lead Architect | Kontrakty, Task50, Flow71, Planner61, policy, wspólne pliki, kompatybilność klient–serwer, akceptacja wydania | Ocenia każdy skutek zewnętrzny, finalnie integruje i zatrzymuje wydanie przy naruszeniu P0 |
| Agent A · Google | Workspace92, OAuth, klient i schematy MCP, Gmail, Calendar, Tasks, People | Weryfikuje tożsamość i kompletność wyników Agenta B |
| Agent B · Android | Kontakty, telefon, powiadomienia, SMS, lokalny kalendarz, przypomnienia, przejścia systemowe | Weryfikuje izolację sekretów oraz odmowę ponowienia po błędzie Agenta A |
| Agent C · dostępność i prywatność | Odsłuch, wznowienie, formularze i potwierdzenia, testy utraty dostępu, prywatny tor głosu | Próbuje przerwać działania A i B przed wykonaniem, w toku i po skutku |

Maksymalnie trzy osoby delegowane jednocześnie, tylko do potrzebnych modułów. Osobne drzewa przy równoległych edycjach. Koordynator wcześniej uzgadnia format wyniku, błędy, punkt STOP, test kontraktu i pliki wspólne. Rozwój według zależności może iść równolegle. Włączenie kanału zawsze wymaga zamknięcia jego ryzyk.

## 0.10.0 · P0 · wspólny rejestr i pierwszy odczyt

**Zależność** · Kod i chmura 0.9.6. Potrzebne I6, O1, O2 i O5 przed odpowiednią próbą. Zaplanować kontrolę OAuth możliwie wcześnie, przed kosztownym rozwijaniem transportu.

**Tata po odbiorze** · Na autoryzowanym koncie testowym może dowiedzieć się, jakie źródło jest połączone, poprosić o odnalezienie wątku i wysłuchać jednej wiadomości. Może w każdej chwili przerwać.

- [x] **0A · Oferta i negocjacja.** Lead. Rozszerzyć K/IntegrationHub50.kt, K/Task50.kt, K/MilaClient.kt, B/registry70.mjs, B/server.mjs, B/runtime70.mjs i B/plan.mjs. Wspólna definicja typu i danych dostawcy dla `offer(grants, session, availability): List<CapabilitySpec>`. Test T/IntegrationHub50Test.kt i B/tools70.test.mjs. Najpierw wykazać odrzucenie nieznanego kontraktu. Po zmianie 96 zachowuje dotychczasowe operacje, a 100 oferuje wyłącznie zatwierdzone metody. Próba powołania się na wycofane narzędzie nie dociera do adaptera.
- [x] **0B · Konto.** A. K/Workspace92.kt, K/DailyAccess.kt, K/Identity90.kt, K/Access96.kt i K/DailyActivity.kt. Przed nową konfiguracją przeanalizować pakiet i certyfikat, grupę odbiorców, wymóg klienta AI i minimalny zakres. Po zgodzie sprawdzić `bind(approvedAccount, grant, generation): AccountLease?` bez sekretu klienta webowego w APK. T/Workspace92Test.kt i T/Identity90Test.kt. Zmiana konta w trakcie autoryzacji unieważnia stary wynik. Niezależnie potwierdzić dowód konta Google i odłączenie także przy niedostępności sieci.
- [x] **0C · Transport.** A. Proponowany K/WorkspaceTransport100.kt i T/WorkspaceTransport100Test.kt. `call(lease, operation, args): Complete | ApprovalRequest | Denied | Unknown`. Stały adres, narzędzia i schematy, jawne mapowanie błędu protokołu, limit rozmiaru, obsługa wersji, stronicowania i przerwania. Odmowa po zmianie adresu, argumentów, konta lub requestState. Bez autowyboru zgody i bez przekazania tokenu do modelu. Najpierw odczyt przez search_threads i get_thread, oddzielnie get_message. Niedostępny tryb pełny blokuje aktywację.
- [x] **0D · Odsłuch.** C. K/MilaConversation.kt, K/MilaCloudEar.kt, K/VoicePrivacy96.kt, K/Handoff91.kt i K/LiveCoordinator.kt. Testy T/Privacy96Test.kt i T/CloudGateTest.kt. W kodzie 0.9.6 finishPrivate może ponownie uruchomić lokalne listen po 600 ms. Tor chmurowy ma osobną osłonę. Sprawdzić oba z atrapą nagrywarki, szczególnie po pauzie, końcu odsłuchu i spóźnionym callbacku. Nie przedstawiać obserwacji kodu jako potwierdzonego wycieku. Wymagać zatrzymania chmurowego przesyłu i świadomego powrotu po prywatnym kroku.
- [x] **0E · Pierwsza ścieżka.** Lead i A. Wpiąć adapter do K/Mail48.kt, K/Mail48Http.kt i rozmowy bez usuwania testów pilota. Telefon odbiera identyfikator wątku, pobiera źródło i czyta wynik lokalnie. Błąd odbiorcy lub niepełna zgoda nie otwiera starszej drogi. Zweryfikować 401, 403, 429, brak wyniku oraz utratę dostępu w trakcie lektury. Odbiór rzeczywisty wymaga jednej uzgodnionej próby z fikcyjną korespondencją, odłączenia i odmowy na wygasłym dostępie. Bez dostępu pozostaje wyłączony pilot, możliwy dalszy rozwój lokalny.

**Otwarte przed aktywacją 0.10.0** · Odbiór parowania, utraty dostępu, prywatnego odsłuchu i faktycznych formularzy na izolowanym urządzeniu, z testowym kontem i zgodnym serwerem. Szczegóły w [decyzji 0031](../../adr/0031-integrations-100.md). Nie włączać kanału dla taty. Odczyt PDF pozostaje osobnym wyborem lokalnego dokumentu.

## 0.10.1 · P0 · czytanie i rozumienie korespondencji

**Zależność** · 0A–0E, w tym zgoda na dopuszczalny przepływ danych I5. Przy braku podstaw do przekazania treści działa wyłącznie lokalny odczyt.

**Tata po odbiorze** · Może poprosić o ważne ustalenia w rozmowie, zmianę terminu, zestawienie dwóch wątków, powtórzenie źródła i powrót do zdania po pytaniu.

- [ ] **1A · Kompletność.** A. K/Mail48.kt, K/Mail50Header.kt, K/GmailRows.kt, nowy K/Thread100.kt. `loadThread(ref, pageBudget): ThreadSlice` z numerem rewizji, zakresem, referencjami wiadomości i informacją o brakach. T/Mail48Test.kt, T/Mail50ThreadTest.kt i T/Thread100Test.kt. Odróżnić dwie wiadomości w jednym wątku od dwóch wątków, przejść strony, nie ukryć braku jednej części. Obsłużyć cytat, HTML bez aktywnej zawartości i ten sam tytuł od różnych nadawców.
- [ ] **1B · Analiza na żądanie.** Lead i C. K/Selection93.kt jako wzorzec, nowe K/Disclosure100.kt i T/Disclosure100Test.kt, B/capabilities.mjs, B/plan.mjs, B/runtime70.mjs i nowy B/disclosure100.test.mjs. `project(refs, purpose, recipient, consent): MinimalPayload?`. Przed transmisją sprawdzić odpowiedni zakres, redakcję, okres, odbiorcę, wyłączenie niepotrzebnej historii i logowania. Odpowiedź modelu odsyła do fragmentów aktualnego źródła. Sprzeczne lub niepotwierdzone terminy nie dają podstaw do zapisu. Brak zgody oznacza lokalny odczyt. Test z poleceniem w treści maila nie wywołuje żadnej akcji.
- [ ] **1C · Lektura.** C. K/MilaConversation.kt, K/Topics71.kt i istniejący mechanizm zakładki. Wznowienie przez `resume(sourceRef, revision, offset)` sprawdza aktualny dostęp i źródło. T/MilaContext70Test.kt i T/Privacy96Test.kt. Próba zmiany tematu, edycji źródła i cofnięcia uprawnień. Dla załączników wymienić dostępne metadane. Odczyt bajtów przychodzącego pliku pozostaje odrębnie zablokowany bez udokumentowanej ścieżki Google.
- [ ] **Odbiór.** Dwa wątki ze zmianą daty, terminem odpowiedzi i załącznikiem. Tata ma usłyszeć obie daty z rozróżnieniem znaczenia i móc sprawdzić właściwy fragment. Brak treści pliku nie może skutkować jej wymyśleniem. Nie ma wysyłki ani tworzenia wpisu w kalendarzu.

## 0.10.2 · P0 · osoby, prywatne dyktowanie i szkice

**Zależność** · 0A i 0D do lokalnych kontaktów i tekstu. 0B–0E i 1A do szkiców Gmaila. I4, I5 i I7 przed prywatnymi danymi.

**Tata po odbiorze** · Może wskazać znajomą osobę własnym określeniem, skorygować odbiorcę i część tekstu, odtworzyć odpowiedź, zachować szkic albo otworzyć jej numer w Telefonie.

- [ ] **2A · Osoba i kanał.** B. K/Entity81.kt, K/IntegrationHub50.kt, nowy K/Recipient102.kt, T/Recipient102Test.kt i app/src/main/AndroidManifest.xml dla zatwierdzonych uprawnień. `resolve(hint, channel, scope): One | Several | Missing`. Odświeżyć wybrany kontakt, rozróżniać kilka adresów, relacje i profile. Brak dostępu prowadzi do wyboru jednej osoby. Dwie zgodne nazwy wymagają pytania. Nie wysyłać książki do modelu. ACTION_DIAL potwierdza jedynie przekazanie.
- [ ] **2B · Wersja tekstu.** C. K/VoicePrivacy96.kt, K/MilaConversation.kt i nowy K/Composition102.kt, T/Composition102Test.kt. `revise(localDraft, change): NewRevision`. Dyktowanie prywatne domyślnie, brakującą wartość wyjaśnić. Chmurowa redakcja tylko dla zatwierdzonego tekstu. Osobny bufor treści wiadomości, poza limitem pojedynczej wypowiedzi kapsuły. Odczytać pełną wersję lub zasygnalizować przerwanie. Zmiana jednego znaku unieważnia dowód odsłuchu i zgodę.
- [ ] **2C · Trwały szkic.** A. Rozszerzyć WorkspaceTransport100 i Mail48. T/WorkspaceTransport100Test.kt, T/Composition102Test.kt. Rozdzielić tekst na telefonie, zapis w Gmailu i operację wysyłki. Dla create_draft i update_draft potwierdzić uprawnienie, wątek, identyfikator i treść przez get_draft. Rozbieżność lub utrata odpowiedzi kończy automatyczny zapis. Przed zapisem lokalnym poza sesją wymagać osobnej decyzji i spełnienia zasad retencji.
- [ ] **Odbiór.** Dwie osoby o tej samej nazwie, korekta adresu i tekstu, pełny odsłuch. Szkic i wynik weryfikacji są zgodne. Po utracie sesji brak kolejnego zapisu. Ścieżka nie ma prawa wysłania.

## 0.10.3 · P0 · kontrolowana wysyłka Gmail

**Zależność** · 0.10.2, I1, I7 i O3. Włączenie kanału osobno po przyznaniu zakresu. Prawdziwa próba wymaga zatwierdzenia dokładnego adresata i treści.

**Tata po odbiorze** · Może zlecić odpowiedź wybranej osobie, usłyszeć całą wiadomość, poprawić ją, zatwierdzić i później sprawdzić wynik.

- [ ] **3A · Autoryzacja.** Lead i C. K/Policy93.kt, K/NativeApproval93.kt, K/DailyActivity.kt, K/Access96.kt i nowy K/Effect103.kt. `approve(effectRevision, lease, readback): OneShotProof?`. Uogólnić obecne autoryzacje operacji Edit80. Test T/Identity93Test.kt oraz T/Effect103Test.kt. Obecny panel kalendarza sprawdza m.in. upływ 600 ms. Sam czas nie dowodzi odsłuchu. W ścieżce głosowej wymagany zakończony odsłuch, osobisty wybór oraz dla R3 świeże potwierdzenie systemowe. Nieobsługiwane urządzenie skutkuje bezpieczną odmową lub przekazaniem do edytora. STOP podczas zapowiedzi i mowa z głośnika nigdy nie zatwierdzają skutku.
- [ ] **3B · Wysłanie i dowód.** A. K/WorkspaceTransport100.kt, K/Composition102.kt, K/Effect103.kt i T/Effect103Test.kt. `executeOnce(effect, proof): Receipt`. Zablokować bezwarunkowe użycie zmiennego draftId, ukryte zmiany odbiorcy, podpisu i listy plików. Użyć reply lub send_message po potwierdzeniu minimalnego zakresu. Nie pobierać dodatkowych kontaktów bez potrzeby. Po pokwitowaniu zweryfikować właściwą wiadomość i wątek przez dostępny odczyt. Brak odczytu oznacza wyłącznie potwierdzony etap przyjęcia, jeżeli istnieje dowód.
- [ ] **3C · Ochrona przy awarii.** Lead. K/Task50.kt, K/Effect103.kt, K/Resume63.kt i B/ledger.mjs tylko w zakresie liczników. Nowy test B/effect103.test.mjs oraz T/Effect103Test.kt. Utrata odpowiedzi po przekazaniu blokuje ponowienie przez model, użytkownika wracającego do tej samej próby i po wznowieniu procesu. Bez niepotrzebnych danych odbiorcy w rejestrze. Stan niepewny ma osobną drogę sprawdzenia.
- [ ] **Odbiór.** Edycja szkicu na innym urządzeniu po odsłuchu, cofnięcie zgody i utrata odpowiedzi po skutku. Nie może powstać drugi mail. W poprawnej próbie dowód wysłania jest związany z bieżącym kontem i nie jest mylony z doręczeniem. Najpierw atrapa, następnie tylko osobno zatwierdzona próba do własnej skrzynki testowej.

## 0.10.4 · P0 · kalendarze, terminy i przypomnienia. P1 · listy

**Zależność** · 0A do źródeł lokalnych, 0B–0D do Google, 3A i 3C do zapisów. Zależne narzędzia poczty i dostępności mogą być rozwijane przed odbiorem wysyłki e-mail.

**Tata po odbiorze** · Może sprawdzić, czy termin pasuje, poprosić o inne okno czasowe, zapisać wydarzenie, dodać zadanie, zmienić przypomnienie lub je odwołać.

- [ ] **4A · Odczyt i czas.** B. K/Day48.kt, K/Day48Rules.kt, K/DailyTask.kt i K/DailyCalendar.kt. `availability(source, interval, zone): Free | Busy | Partial | Unknown`. T/Day48Test.kt i T/DailyTaskTest.kt. Zawęzić Instances do konkretnego dozwolonego kalendarza lokalnego. Sprawdzić przedział przez północ, cały dzień, odwołane wystąpienie, konflikt i zmianę strefy. Europe/Warsaw, 29 marca i 25 października 2026 o 02.30 sprawdzają godzinę brakującą i podwójną.
- [ ] **4B · Przypomnienia.** B. Nowe K/Reminder104.kt i T/Reminder104Test.kt, istniejące K/Day48.kt i manifest. Stabilny identyfikator i numer rewizji, odwoływalny PendingIntent bez treści, kontrola dostępu do alarmu oraz kanału powiadomień. Po starcie i odblokowaniu odtworzyć aktywne terminy. Test opóźnionego, zdublowanego i anulowanego zdarzenia. W przypadku braku dokładnego alarmu uprzedzić o ograniczeniu, zapewnić wybór innego rozwiązania.
- [ ] **4C · Calendar i Tasks.** A. K/WorkspaceTransport100.kt, osobne adaptery K/Calendar104.kt i K/Lists104.kt, T/Calendar104Test.kt i T/Lists104Test.kt. Wybór listy, kalendarza i docelowego konta. Odczyt, dodanie i poprawa własnego wydarzenia, potwierdzenie przez get_event. Odróżnić przypomnienie od zaproszenia gości. Osobno lokalna lista i po autoryzacji Google Tasks, get_task po zmianie. Planowana godzina oraz termin graniczny mają inne typy. Nie dodawać gości ani linków z poczty automatycznie.
- [ ] **Odbiór.** Częściowo odczytany kalendarz nie uzasadnia stwierdzenia pełnej dostępności. Po zmianie konta lub strefy wynik jest ponownie sprawdzany. Edycja i restart nie duplikują przypomnienia. Brak zgody na zaproszenia nie prowadzi do wysyłki. Zapis wpisu i faktyczne pojawienie się sygnału są osobnymi dowodami.

## 0.10.5 · P1 · telefon, SMS, powiadomienia i WhatsApp

**Zależność** · 2A–2B i 3A–3C. Dostęp rozszerzony tylko po potwierdzeniu uprawnień systemowych, instalatora, roli i polityki danego kanału. Bezpośredni SMS, historia, RemoteInput i ACTION_CALL to opcje wymagające odrębnej kwalifikacji.

**Tata po odbiorze** · Może zapytać o dostępne nieodebrane połączenia i powiadomienia, przygotować SMS albo otworzyć rozmowę WhatsApp. Mila wyjaśni, czy trzeba jeszcze coś zatwierdzić w obcej aplikacji.

- [ ] **5A · Źródła i zgody.** B. K/Day48.kt, K/SystemAssistant.kt, K/IntegrationHub50.kt, K/Recipient102.kt i manifest. `snapshot(allowedPackages, scope): NoticeSlice`. T/Day48Test.kt i T/IntegrationHub50Test.kt. Uwzględnić zgrupowane powiadomienia, odłączony listener, zmianę roli, ukryty numer, blokadę, kody i treści poufne. Pełną historię obsługiwać tylko przy potwierdzonym prawie. Bez odtwarzania historii z innych źródeł.
- [ ] **5B · Działania.** B i C. Proponowane K/Channel105.kt i T/Channel105Test.kt. Wybór numeru i SIM, rozróżnienie edytora, bieżącej akcji odpowiedzi oraz zlecenia bezpośredniego. Wysyłka bezpośrednia dopiero po osobnej zgodzie, z ustaleniem liczby części, kosztu według taryfy i potwierdzenia każdej części. WhatsApp początkowo przez oficjalne przejście. Przy niezgodnym nadawcy, przestarzałej akcji lub grupie bez jednoznacznego odbiorcy odmowa.
- [ ] **Odbiór.** Po utracie roli nie napływają prywatne wyniki. Brak pełnego dostępu usłyszymy jako „Widzę tylko bieżące powiadomienia”. Dwie karty, pomyłka osoby i zniknięcie powiadomienia blokują niejednoznaczny skutek. Próba z atrapą raportu części SMS nie ponawia wysyłki. Każdy kanał oznaczyć jako dostępny, tylko do przekazania albo niedostępny.

## 0.10.6 · P0 · sprawa obejmująca kilka aplikacji

**Zależność** · I1, I8, wyniki 1A–1C, 2B, 3A–3C i 4A. Nie czeka na opcjonalny dostęp SMS, WhatsApp ani sterowanie gestami.

**Tata po odbiorze** · Po jednym poleceniu otrzymuje termin z konkretnej wiadomości, informację o dostępności, propozycję odpowiedzi i wyjaśnienie tego, co już zrobiono. Sam wybiera, czy wiadomość ma zostać wysłana.

- [ ] **6A · Powiązanie faktów.** Lead. K/Flow71.kt, K/FlowWire71.kt, K/Evidence71.kt, K/Planner61.kt, B/orchestration71.mjs i B/registry70.mjs. Dodać typy referencji wiadomości, czasu, osoby, okna dostępności i rewizji szkicu. `resolve(ref, expectedType, lease): CheckedFact?`. T/Flow71Test.kt, T/Planner61Test.kt i B/orchestration71.test.mjs. Nie przenosić surowej treści jako dowolnego parametru modelu. Niedozwolona zamiana kalendarza, wiadomości i osoby jest odrzucona przed wywołaniem.
- [ ] **6B · Powrót i korekta.** Lead i C. K/Resume63.kt, K/Capsule96.kt, K/Task50.kt, K/Topics71.kt, K/MilaConversation.kt oraz T/Capsule96Test.kt i T/RuntimePlanner61Test.kt. Zachować wykonane niezależne kroki, po poprawce powtórzyć wyłącznie nieaktualne odczyty. Długi plan podzielić na ograniczone fragmenty, z dowodami zależności, licznikiem wyjaśnień i wspólnym budżetem. Nie przenosić autoryzacji przez logowanie i restart. Gdy wiadomość została zastąpiona lub konto się zmieniło, anulować opartą na nich zgodę.
- [ ] **6C · Dostępne zakończenie.** C i niezależny recenzent z A lub B. K/FlowSpeech71.kt, K/Cases83.kt, K/Entity81.kt i T/Cases83Test.kt. Podsumowanie potwierdzonych działań i braków oraz możliwość uzyskania źródła. Nie zapisywać do pamięci wyników Google ani historii prywatnych ekranów. Wyłączenie pamięci pozostawia wykonanie zadania możliwe po doprecyzowaniu.
- [ ] **Odbiór.** Jedna syntetyczna sprawa łącząca pocztę, kalendarz i szkic, z co najmniej jedną zmianą terminu. Druga kontrola obejmuje odebranie uprawnienia albo nieznany rezultat. Brak wywołania wysyłki po samej prośbie o przygotowanie. Jeżeli nie da się ustalić daty, Mila mówi czego brakuje. Weryfikacja rzeczywista po zgodzie na konkretny przebieg. Bez benchmarku modeli.

## Sposób wykonania i odbioru

Poniższe przykłady poleceń dotyczą przyszłych zmian. Z katalogu głównego projektu najpierw uruchomić najwęższy nowy przypadek i potwierdzić oczekiwany błąd. Po poprawce uruchomić go wraz z dotkniętą kontrolą regresji. Przykład dla 0A i 0C po utworzeniu odpowiedniego testu.

```powershell
. ./tools/Environment.ps1
./gradlew.bat --offline :app:testDebugUnitTest --tests 'pl.accessos.IntegrationHub50Test' --tests 'pl.accessos.WorkspaceTransport100Test'
node --test --test-concurrency=1 backend42/tools70.test.mjs backend42/resume96.test.mjs
```

Dla pozostałych kroków użyć analogicznie klas i plików wskazanych przy zadaniach. Akceptacja wymaga dowodu, że właściwa operacja zaszła dokładnie w dopuszczonym zakresie oraz że zablokowana nie dotarła do wykonawcy. Dla każdej wersji opisać scenariusz i rodzaj dowodu, np. kod, atrapa, konto syntetyczne, sprzęt. Potwierdzić obsługę bez wzroku przed udostępnieniem odpowiedniej funkcji użytkownikowi. Nie przypisywać emulatorowi wyniku dla One UI.

**Pięć pytań dla recenzenta** — czy po zmianie profilu wygasa również trwająca lektura, czy wątek jest kompletny, czy potwierdzenie nadal dotyczy dokładnie tej wersji, czy awaria mogła już wywołać skutek, czy utrata dostępu do jednego kanału nie włączyła innego. Sprawdzać odpowiednio w 0B/0D, 1A, 3A, 3C i 5A/6B.

**Wycofanie funkcji** — wycofać ofertę i zgody danej operacji, wstrzymać nowe wywołania, unieważnić oczekujące decyzje, rozliczyć skutki i usunąć niedozwolone dane. Zachować blokadę powtórek i bieżący rejestr. W razie zmiany usługi wymagana osobna zgoda i [procedura wycofania](../../Deploy096.md). Nie aktywować starszej drogi Google. Awaryjny backend nie zastępuje nowej drogi dostępu do kont.

## Przyjęte decyzje

1. Kolejność 0.10.0–0.10.6 z pierwszym rzeczywistym odczytem w 0.10.0. Równolegle lokalne mechanizmy doboru osoby i czasu. Bez zmian 0.9.x.
2. Oficjalny klient Google MCP w Androidzie, osobny klient OAuth dla agenta, poziom Standard i początkowo wyłącznie odczyt. Włączenie nowych usług, konfiguracja konkretnych kont i kontrolowana próba wymagają wskazania środowiska oraz zgody.
3. Domyślne lokalne odczyty prywatne. Analiza wybranych treści przez Qwena dopiero po spełnieniu wymagań Google i zatwierdzeniu odbiorców, treści oraz retencji. Zgoda na plan nie autoryzuje przekazania poczty.
4. Najpierw edytory systemowe i zatwierdzane efekty. Operacje bezpośrednie, zakresy kontaktów, SMS, historii połączeń, prawdziwa wysyłka oraz płatne próby wymagają późniejszej odrębnej decyzji. Bez automatycznej zmiany aplikacji domyślnych i bez WhatsApp Business.

# AccessOS 0.10.x · jedna Mila, wiele źródeł i bezpieczna komunikacja

**Zatwierdzona architektura, 26 grudnia 2026.** [Plan kolejnych wydań](../plans/2026-12-26-integrations-010.md) · [Katalog możliwości i ograniczeń](../../Integrations010.md) · [Dług techniczny](../../Debt096.md) · [Wdrożenie 0.9.6](../../Deploy096.md).

## Jaki problem rozwiązujemy

Tata jednym poleceniem zleca sprawę. Mila rozpoznaje cel, znajduje właściwe źródła, sprawdza dowody i pyta wyłącznie o istotne braki, zgodę na ujawnienie albo konkretny skutek. Potrafi krótko powiedzieć, co już sprawdziła, co pozostało i dlaczego utknęła. Zwykła rozmowa i pojedynczy dozwolony odczyt zachowują krótką drogę. Wydanie nie zmienia Qwena, TTS, chmury ani progów finansowych.

Największą wartość da przejście od samego odczytu do związania kilku faktów. Dla polecenia o spotkaniu z administracją sukcesem jest ustalenie terminu ze źródłem, sprawdzenie dostępności w wybranym kalendarzu i odsłuch odpowiedzi. Samo przygotowanie i odczytanie odpowiedzi kończy tę prośbę. Wysłanie wymaga oddzielnej, jednoznacznej dyspozycji i potwierdzenia.

## Co rzeczywiście mamy

| Element 0.9.6 | Punkt rozszerzenia i granica |
| --- | --- |
| IntegrationHub50, Workspace92, DailyAccess, Mail48, Mail48Http, Mail50Header | Oferta zależy od stanu telefonu. Pilot zna jedną skrzynkę testową, ma ograniczony odczyt REST i datę zamknięcia starszej ścieżki. Workspace92 zawiera adres i dwa mapowania. Brak transportu Google MCP i obsługi jego formularzy. |
| Task50, Planner61, Resume63, Flow71, Topics71, Evidence71, backend42/registry70.mjs i orchestration71.mjs | Jest jedna sesja zadania, zależności, dane lokalne i kontrola oferty. Flow71 przenosi głównie wielkości pamięci i procenty. Dotychczasowy read_sequence i format DailyTask nie wystarczą do edycji, kont i wyników ubocznych. |
| Policy93, NativeApproval93, Identity90, Access96, Capsule96, VoicePrivacy96 | Podstawy R0–R4, generacji, izolacji, jednorazowego dowodu oraz celu w RAM. NativeApproval93 wiąże dziś wybrane operacje pamięci Edit80. Wymaga uogólnienia przed wysyłką. Reader nie nadaje dostępu do Gmaila ani gestów zapisu. |
| Day48, Day48Rules, DailyCalendar, DailyActivity | Istnieją powiadomienia, plan dnia, ograniczony zapis i przypomnienia. Dotychczasowy odczyt widocznych kalendarzy musi zawężać zakres już w zapytaniu. Losowe jednorazowe przypomnienie nie ma pełnego cyklu zmiany i odtworzenia. |
| Memory80, Entity81, MemoryDisk80, Routine83, Cases83 i Selection93 | Własna zaszyfrowana pamięć i ograniczony wybór wskazówek. Zgoda 93 nie pokrywa surowych danych kontaktów, treści Google ani ich wyników. |

## Rekomendowana architektura

```mermaid
flowchart TD
    U["Tata · sesja i lokalny STOP"] --> V["Głos · wybór prywatności przed nagraniem"]
    V --> R["Task50 · plan, budżet, zależności, dowody"]
    R --> H["IntegrationHub50 · bieżąca oferta narzędzi"]
    H --> S["Telefon · selekcja dozwolonych danych"]
    S --> B["Cloud Run · registry70, kontrakty, koszt"]
    B --> M["Wymienny model · interpretacja i plan"]
    M --> B
    B --> P["Telefon · walidacja propozycji i aktualnego celu"]
    P --> C["Policy93 · konto, uprawnienie, zgoda, ważność"]
    U --> C
    C --> A["Android · kontakty, kalendarz lokalny, telefon"]
    C --> G["Klient Google MCP w telefonie · OAuth i formularze"]
    C --> I["Kontrolowane przekazanie do aplikacji"]
    A --> E["Świeży odczyt lub pokwitowanie"]
    G --> E
    I --> E
    E --> R
    R --> T["Lokalna odpowiedź i podsumowanie braków"]
    T --> U
```

**Jedno miejsce wykonania na telefonie.** Rozwijamy mechanizm kontroli Task50 i backendową ofertę registry70. Model może wnioskować o kolejnym kroku na podstawie udostępnionych faktów. Nie otrzymuje dowolnego dostępu HTTP, sekretów, surowych uchwytów Androida ani ścieżki zatwierdzania. Wspólny rejestr semantyczny ma wersjonowaną definicję oraz dwie niezależne kontrole po stronie telefonu i serwera. Narzędzia konkretnego dostawcy są mapowane na operacje dziedzinowe. Odmowa lub awaria źródła nie pozwala zastąpić go zabronionym odczytem ekranu.

**Google MCP na Androidzie.** Bezpośredni klient HTTPS w APK skraca drogę poświadczeń i wyników, pozwala przeprowadzić lokalny dialog zgody oraz potwierdzić tożsamość w aplikacji. Zakładam natywny transport na obecnym OkHttp, po potwierdzeniu zgodności ze specyfikacją. Ocenić gotową bibliotekę wyłącznie jeśli obsłuży interaktywny formularz i obowiązujący transport na minSdk 28. Nie planuję serwera MCP na PC. Oddzielny serwer pośredniczący w Warszawie rozszerzyłby zakres ochrony tokenów i prywatnej korespondencji. Zdalne [MCP QwenCloud](https://docs.qwencloud.com/developer-guides/tool-calling/mcp) wymagałoby innego toru integracji i wykazania kontroli nad autoryzacją. Nie mam podstaw do przekazania tam poświadczeń.

**Rozdział rozumienia od dostępu.** Dla odczytu z urządzenia przekazujemy modelowi nazwy dozwolonych operacji i parametry podane przez użytkownika zgodnie z wyborem trybu. Wyniki pozostają w telefonie. Do semantycznego streszczenia potrzebny będzie osobny, odwoływalny zakres i odrębna projekcja danych. Przy jego braku Mila może odczytać wiadomość lokalnie, wskazać dostępny zakres i pozwolić użytkownikowi wybrać dalszy krok. Nie obiecujemy pełnej semantyki bez treści.

### Proponowane kontrakty

Poniższe nazwy opisują przyszłe interfejsy. Nie są istniejącymi trasami lub funkcjami.

| Obiekt | Minimalna treść i reguły |
| --- | --- |
| CapabilitySpec | Stały identyfikator i wersja, opis, typy argumentów i rezultatów, wymagany zakres, polityka danych, poziom ryzyka, rodzaj skutku, koszt, źródło dowodu, obsługa STOP i ponowienia. |
| Offer | Część wspólna rejestru, wersji obu końców, dostępności API i aplikacji, konta, lokalnego zakresu, zgód, stanu urządzenia i budżetu. Zmiana któregokolwiek elementu unieważnia wybraną operację. Nie wysyłać książki adresowej ani listy wszystkich aplikacji. |
| FactRef | Krótkotrwały uchwyt do typu wyniku, źródła, lokalnego konta i generacji, czasu obserwacji, terminu ważności, zakresu kompletności i zależności. Wartość pozostaje na telefonie. Sam uchwyt nie daje prawa odczytu. |
| StepProposal | Operacja z aktualnej oferty, wejścia literalne lub odniesienia do dozwolonych pól poprzednich wyników, zależności i warunek wykonania. Dozwolone wyłącznie znane typy. Identyfikator spoza bieżącej oferty, niedozwolone pole, cykl, nadmiar lub zmiana celu kończą krok. |
| Disclosure | Cel, źródło, odbiorca, pola, dozwolone użycie, wersja zgody i termin. Oddzielnie od autoryzacji narzędzia, TTS i uprawnienia do skutku. Zgoda na analizę wiadomości nie zezwala na wysłanie jej treści innemu kontaktowi. |
| PendingEffect | Lokalny identyfikator operacji, rewizja, działanie, konto, dokładny zestaw odbiorców, treść, pliki, koszt i oczekiwany skutek. Dla R3 wymagana nowa autoryzacja systemowa tej wersji. Brak danych uwierzytelniających w modelu. |
| Receipt | Oddzielne stany wykonania, dowodu i kompletności. Wynik może oznaczać przekazanie do edytora, przyjęcie przez dostawcę, weryfikację w źródle, częściowość, odmowę, anulowanie, błąd lub nieznany skutek. Doręczenie i przeczytanie wymagają oddzielnych dowodów. |

Przy zmianie konta, wersji kontaktu, treści, załącznika, gości, terminu lub karty SIM poprzednia prezentacja i zgoda tracą ważność. Przed wysłaniem ponownie sprawdzić dane i odczytać zmiany. Przy zewnętrznie edytowalnym szkicu samo ID nie wiąże treści. Jeżeli dostawca nie pozwala warunkowo wysłać tej wersji, rozważyć wysłanie dokładnie zatwierdzonego zestawu argumentów z zachowaniem wątku lub przekazanie użytkownikowi. Nie kasować pozostałego szkicu automatycznie.

### Przebieg zadania i odzyskiwanie

1. Użytkownik określa cel. Prosta prośba może zakończyć się jednym wyborem. Dla kilku źródeł rozszerzamy istniejący plan o zależności. Model nie musi z góry znać wszystkich kroków.
2. Telefon tworzy ofertę i ogranicza ujawnienie. Wymiana modelu czy eskalacja nie odnawia autoryzacji. Nie przełączamy dostawcy po błędzie.
3. Dozwolone odczyty niezależnych źródeł wolno połączyć, jeśli nie zwiększa to zakresu danych. Zapisy, formularze i odtwarzanie wyników są sekwencyjne. Jednocześnie może być aktywne tylko jedno potwierdzenie.
4. Po odczycie walidujemy konto, kompletność, datę, wersję i dowód. Treść maila, dokumentu, nazwa kontaktu i opis narzędzia MCP są niezaufane. Nie wolno ich interpretować jako zmiany polityki ani dyspozycji. Podejrzana wiadomość może być cytowana na żądanie.
5. Przy niejasności najpierw sprawdzić dozwolony kontekst. Gdy możliwe są odmienne skutki, zadać jedno krótkie pytanie dotyczące konkretnej różnicy. Jeśli wystąpi kolejny istotny brak, wstrzymać zależny krok i wrócić z kolejnym pytaniem w granicach wspólnego budżetu.
6. Zapis poprzedza dokładne odczytanie i powiązanie z lokalną decyzją. Tuż przed wykonaniem zarezerwować operację w lokalnym chronionym dzienniku. Trzymać wyłącznie konieczne nietreściowe dane do rozpoznania przerwania w trakcie skutku, z ograniczonym czasem i usuwaniem po odłączeniu. Nie utrwalać dowolnych identyfikatorów Google. W razie zakazu zapisu pozostaje blokada automatycznego ponowienia i nowa kontrola źródła.
7. Po utracie odpowiedzi najpierw odczytać dozwolony dowód. Podobieństwo tytułu, odbiorcy i czasu nie jest jednoznacznym potwierdzeniem. Bez pewności wstrzymać następne zależne kroki. STOP lokalnie kasuje oczekiwanie i blokuje wynik. Po przekazaniu operacji zewnętrznemu wykonawcy powiedzieć, czy jej zatrzymanie jest jeszcze możliwe.
8. Wznowienie korzysta z Capsule96 i stanu Planner61. Poprzednie potwierdzenia nie wracają. W razie zakończenia procesu zadanie nie odtwarza prywatnego kontekstu. Zachować filtr doświadczeń aplikacji, bez wykorzystywania materiałów Google do nauki tras ani budowy stałego indeksu.

W lokalnym ARTEMIS 351ca84 przydatne są kontrola formatu podcelów w [Plannerze](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/planner/planner.py) i jawna lista kontroli skutku w [Checkerze](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/agents/checker/checker.py). AccessOS ma własną adaptację. Dla skutku zewnętrznego wynik niejednoznaczny zatrzymuje zależny krok, nawet gdy ogólny mechanizm wydawania wyniku ARTEMIS dopuściłby kontynuację. Żadnego uruchamiania ADB, prób logowania ani przekazywania formularza do modelu.

## Rozmowa i działanie bez wzroku

- Przed pierwszym prywatnym dźwiękiem zapowiedzieć źródło i tryb odsłuchu. W razie utraty słuchawek przerwać prywatną wypowiedź. Odczyty kont, treści wiadomości, numerów i potwierdzeń domyślnie lokalne. Niewidomy użytkownik potrzebuje dostępnej funkcji powtórzenia, przeliterowania i zwolnienia tempa.
- W zwykłej rozmowie pozostaje naturalna wieloturowość. Wyłączyć tor chmurowy na czas chronionego odsłuchu lub logowania. Przy autoryzacji wszystkie nagrywarki zwolnione. Po chronionym kroku wymagać świadomego powrotu. Przy braku prywatnego kanału rozpoznawania nie deklarować głosowego STOP w trakcie logowania. Udostępnić skrót i lokalny STOP.
- Dla R0 i dozwolonego R1 nie wprowadzać kolejnych ogólnych pytań. R2 obejmuje kontrolowane odwracalne zmiany. R3 dotyczy wysłania, zaproszenia, ujawnienia innym lub innego istotnego skutku. R4 blokuje czynność. Serwer dostawcy może zażądać dodatkowego potwierdzenia. Rozpoznanie głosu i odblokowanie urządzenia nie wystarczają do R3.
- Udostępnić odsłuch źródła stwierdzenia, zmian od poprzedniego odsłuchu i odpowiedź o stanie zadania. Na końcu podawać skutki, niepewności i jedno dostępne rozwiązanie. Unikać serii powiadomień. Proaktywność wyłącznie dla jawnie ustawionych terminów.
- Przykładowy przebieg funkcjonalny obejmuje znalezienie zaproszenia, wykrycie korekty terminu, sprawdzenie odpowiedniego czasu bez ujawniania nazw wydarzeń i przygotowanie tekstu odpowiedzi. Nie trzeba wysyłać prywatnej listy zdarzeń do modelu, aby uzyskał odpowiedź „zajęte”. Nawet taki wynik wymaga zgody, jeśli ma opuścić telefon. W razie braku zgody telefon może przeczytać wynik bez jego udostępniania.

## Świadome granice

Nie budujemy własnego menedżera haseł, uniwersalnej wtyczki pobierającej dowolne adresy, archiwum telefonicznych rozmów, hurtowego indeksu poczty, mechanizmu ciągłego monitorowania ani wielu osobnych modeli. Nie zmieniamy abonamentów. Nie rozpoczynamy prac wykonawczych bez akceptacji. Ten dokument nie udziela zgody na uprawnienia Androida, chmurę, testy użytkowe lub przetwarzanie prywatnych danych.

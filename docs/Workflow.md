# AccessOS · dostęp do pluginów deweloperskich

Stałe zasady doboru narzędzi, delegowania i odbioru są w [AGENTS.md](../AGENTS.md). Poniższe wyniki dotyczą sesji 24 grudnia 2026. Przy kolejnych zadaniach ponownie sprawdź potrzebne możliwości. Użycie pluginu deweloperskiego nie oznacza wyboru dostawcy dla telefonu.

## Ponowny audyt · 24 grudnia 2026, 14:08 CET

Koordynator i każdy z trzech subagentów ponownie sprawdzili własny wykaz narzędzi. Liczby pokazują widoczne funkcje, nie liczbę wywołań. Wyniki odczytów dotyczą koordynatora, chyba że podano inaczej.

| Plugin | Koordynator | android | glos | modele | Sprawdzone możliwości i ograniczenia |
|---|---:|---:|---:|---:|---|
| Context7 | 2 | 2 | 2 | 2 | Wyszukanie Kotlin zwróciło /jetbrains/kotlin. Widoczne jest też pobieranie fragmentów dokumentacji. |
| Superpowers | 0 | 0 | 0 | 0 | Pakiet instrukcji 7.1.0, 15 lokalnych plików SKILL.md. Wszyscy czworo odczytali nazwę using-superpowers. Brak automatycznej rejestracji w wykazie umiejętności tej sesji. Można czytać instrukcje bezpośrednio. |
| ElevenLabs | 281 | 281 | 281 | 281 | Koordynator i glos pobrali katalog przewodników. Bez generacji i wydawania kredytów. |
| OpenAI Developers | 9 | 9 | 9 | 9 | Według oznaczenia pluginu w opisach narzędzi są to 3 funkcje Platform, 3 promocji kredytów i 3 potwierdzeń. Koordynator odczytał lokalną instrukcję agents spośród 7 plików pakietu 1.3.16. Nie sprawdzano płatnego API ani kluczy. |
| Firebase | 19 | 19 | 19 | 19 | Odczyt listy zasobów Firebase zwrócił przewodniki. Android odczytał instrukcję firebase-basics. Nie sprawdzano uprawnień do projektów. |
| Mobbin | 8 | 8 | 8 | 8 | Widoczne wyszukiwanie ekranów, ścieżek i sekcji oraz obsługa kolekcji. Odczytano instrukcje lokalne. Zgodnie z instrukcją sprawdzania połączenia nie wykonywano wyszukiwania ani odczytu prywatnych kolekcji. |
| Figma | 62 | 62 | 62 | 62 | whoami potwierdziło działające połączenie z kontem. Bez otwierania plików i testowania zapisu. |

Katalogi umiejętności subagentów różniły się zakresem. Sprawdzaj je u wykonawcy. Jeśli Superpowers brak na liście, sprawdź aktualną wersję w `~/.codex/plugins/cache/openai-curated-remote/superpowers/<wersja>/skills/` i odczytaj właściwy SKILL.md. Samo odczytanie instrukcji nie jest dowodem wykonania procesu. Nie uruchamiano usług płatnych ani nie zmieniano uprawnień.

## Pierwszy audyt koordynatora i subagentów · wynik historyczny

Koordynator i każdy z trzech subagentów osobno sprawdzili listę narzędzi swojej sesji i udostępnione umiejętności. Liczby w tabeli dotyczą widocznych narzędzi. Wiersz Superpowers obejmuje również sprawdzenie umiejętności, ponieważ taki pakiet może działać bez narzędzi MCP.

| Plugin | Koordynator | android | glos | modele | Co potwierdzono |
|---|---:|---:|---:|---:|---|
| Context7 | 0 | 0 | 0 | 0 | Katalog wskazuje instalację, ustawienia pokazują połączenie. Brak wywołania dokumentacji. |
| Superpowers | 0 | 0 | 0 | 0 | Manifest potwierdza instalację i włączenie. Brak załadowanych umiejętności pakietu we wszystkich czterech kontekstach. |
| ElevenLabs | 281 | 281 | 281 | 281 | Koordynator otrzymał jeden wynik dla języka pl przez creative_list_voices. Każdy subagent uzyskał listę przewodników przez creative_get_guide. Widoczne 42 umiejętności. Brak próby generacji, zapisu czy płatności. |
| OpenAI Developers | 3 | 3 | 3 | 3 | Częściowy dostęp przez openai_platform. Manifest OpenAI Developers wskazuje tę zależność. Widoczny panel i dwa narzędzia konfiguracji klucza. Brak bezpośredniego wyszukiwania dokumentacji w tym zestawie. Nie otwierano panelu i nie tworzono kluczy. |
| Firebase | 0 | 0 | 0 | 0 | Manifest potwierdza instalację i włączenie. Brak narzędzi i umiejętności w sesji. W pilocie brak uzasadnienia dla dołączania backendu lub SDK. |
| Mobbin | 0 | 0 | 0 | 0 | Katalog i konfiguracja połączenia potwierdzone. Nie można wykonać wyszukiwania ekranów tym pluginem w sesji. |
| Figma | 0 | 0 | 0 | 0 | Katalog i konfiguracja połączenia potwierdzone. Nie potwierdzono dostępu do plików, prototypów ani edycji. |

Dwa audyty agentów wskazywały zero narzędzi pod dokładną nazwą OpenAI Developers i trzy pod OpenAI Platform. Przypisanie w tabeli oparto na zależności z manifestu. Systemowy openai-docs jest odrębną umiejętnością. Kontrola uprawnień według nazw pakietów Superpowers, Firebase i OpenAI Developers nie rozpoznała ich jako samodzielnych połączeń aplikacji. Stan instalacji sprawdzono więc w katalogu i manifestach. Pomocnicza komenda codex plugin list nie zwróciła listy i została zatrzymana. Nie użyto jej jako dowodu.

## Obieg zadania i każdej poprawki

```mermaid
flowchart TD
    A["Lead Architect • analiza celu, źródeł i przyczyny błędu"] --> B["Plan i kryteria odbioru"]
    B --> C["Lead Architect • weryfikacja dostępu do potrzebnych pluginów"]
    C --> D["Lead Architect • przydział odpowiedzialności"]
    D --> E["Agenci • realizacja i testy"]
    E -->|Testy przeszły| F["Recenzja przez inną osobę"]
    F -->|Zaakceptowano| G["Lead Architect • integracja i ponowna próba"]
    G -->|Kryteria spełnione| H["Odbiór i raport"]
    E -->|Nieoczekiwany błąd| I["Dowody i opis odtworzenia do Lead Architecta"]
    F -->|Wymagana poprawka| I
    G -->|Błąd lub niespełnione kryterium| I
    I --> A
```

W każdej rundzie Lead Architect sprawdza, czy problem leży w założeniach, kodzie, teście lub środowisku. Porównuje wynik oczekiwany z rzeczywistym i aktualizuje plan przed ponownym sprawdzeniem pluginów i delegowaniem. Może zmienić wykonawcę i recenzenta. Zachowuje limit trzech równoległych subagentów. Po poprawce zespół ponawia testy i recenzję, a Lead Architect odpowiada za integrację i końcową weryfikację. Jeśli dalszą pracę uniemożliwia blokada, dokumentuje ją i pozostawia zadanie otwarte.

## Sprawdzanie dostępu w każdej rundzie

1. Przed przydziałem zadań koordynator weryfikuje potrzebne możliwości. Po przydziale każdy wykonawca sprawdza własny wykaz narzędzi i umiejętności pod nazwą pakietu oraz jego zależności. Rozbieżności zgłasza koordynatorowi przed rozpoczęciem pracy.
2. Przy braku potrzebnej funkcji porównaj wykaz z katalogiem pluginów, manifestem i stanem połączenia. Po zmianie dostępności sprawdź nową sesję. Nie powtarzaj instalacji działającego połączenia ani nie rozszerzaj uprawnień na próbę. Brak integracji omijaj metodą wskazaną w AGENTS.md.
3. Jeżeli narzędzie jest widoczne i jego użycie potrzebne, potwierdź zakres bezpiecznym odczytem. Dla Context7 wystarczy wyszukanie używanej biblioteki. Dla Superpowers odczyt właściwej instrukcji. Dla Mobbin dostęp do wzorca, dla Figmy odczyt wskazanego projektu. Firebase sprawdzaj na danych testowych dopiero przy uzasadnionej potrzebie. Nie testuj dostępności przez opłaty, tworzenie kluczy, udostępnianie materiałów ani zmianę danych.
4. Raport wykonawcy powinien zawierać cel, faktycznie użyty plugin i operację, wynik lub brak dostępu, metodę zastępczą, zmienione pliki oraz dowód odbioru. Oznacz, czy wykonano przegląd kodu, test z atrapą, próbę na emulatorze czy pomiar na urządzeniu. Pomiń sekrety i dane użytkownika.

## Odbiór zmiany dotyczącej Mili

- Użytkownik może rozpocząć, przerwać i wznowić zadanie bez patrzenia na ekran. Polski komunikat odróżnia sukces od braku wyniku i błędu. Potwierdzenie skutku jest dostępne głosowo.
- Sprawdź semantykę dla TalkBacka, powrót fokusu i możliwe konflikty gestów lub dźwięku. Osobno zaznacz brak testu działającego TalkBacka, gdy obowiązuje decyzja właściciela o wstrzymaniu prób.
- Dla zmian czasowych porównaj czas do pierwszego dźwięku, do odpowiedzi i zatrzymania na tym samym profilu. Dla akcji sprawdź anulowanie, brak sieci i spóźniony wynik. Zachowaj przypadki błędne.
- Używaj minimalnego zakresu danych testowych. Zapisz, co opuszcza urządzenie i co pozostaje lokalne. Zamknij sesje próbne i przywróć ustawienia.

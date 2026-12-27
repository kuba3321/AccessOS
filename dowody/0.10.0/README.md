# AccessOS 0.10.0 · Integration Foundation & Gmail

26 grudnia 2026 · podpisany pilot lokalny. **Gmail nieaktywny.** Nie ma odbioru na koncie ani odbioru użytkowego. Nie udostępniać jako wersji codziennej.

## Co można sprawdzić

- W Moich sprawach opcja „Przeczytaj stronę z lokalnego PDF” na Androidzie 15+ zatrzymuje mikrofon Mili i prowadzi do wyboru jednego pliku z pamięci telefonu. Po odczycie strony można wybrać następną lub poprzednią, wstrzymać czytanie, wrócić do fragmentu, powtórzyć od początku albo zakończyć. W razie braku odczytu Mila nie zgaduje zawartości. Używać wyłącznie testowego PDF z warstwą tekstową.
- W Integracjach pozycja Gmail testowy wyjaśnia blokadę połączenia. Instalacja APK nie otwiera dostępu do Gmaila. Odczyt prywatny w rozmowie wymaga zwolnienia torów wejściowych. Po lekturze lub pauzie Mila wyjaśnia lokalnie, kto otrzyma następne pytanie. Do powrotu służy „Mów”. STOP unieważnia oczekujące działanie.
- W formularzach potwierdzania wydarzeń i przypomnień upływ czasu nie włącza akcji. Przed decyzją aplikacja wymaga informacji o zakończeniu pełnej zapowiedzi. Nie potwierdza to, że użytkownik fizycznie słyszał dźwięk. Pozostaje osobisty wybór.

## Wykonane w kodzie i na danych syntetycznych

[Decyzja 0031](../../docs/adr/0031-integrations-100.md) rozszerza istniejący rejestr oraz jedno zadanie na telefonie. Telefon wykonuje operacje MCP, poświadczenia Google nie są częścią żądania do backendu Mili. [Połączenie](../../docs/Google100.md) obejmuje wydzielone powiązanie testowe, profil Reader, nową negocjację 100, kontrolę odwołania, zgodę na konto i osobną na rozmowę. Telefon sprawdza aktualny dostęp przed otwarciem Google, po powrocie, przy każdym nowym poleceniu pocztowym i po formularzu. Zdalna kontrola nie jest ciągła. Zmiana konta, lokalna blokada, odłączenie lub STOP unieważniają trwającą pracę.

[Adapter Google MCP](../../docs/Transport100.md) ma zamknięty zestaw metod. Potrafi odszukać testowe wątki z oznaczeniem AccessOS w temacie, pobrać nagłówki, odczytać wybraną wiadomość lub okno wątku oraz wskazać wystąpienia podanej frazy. Do pięciu wyników i pięciu listów z wątku. Pojedynczy list do 12 000 jednostek UTF-16, w zestawieniu po 2500. Skrócenie jest zapowiadane. Nie ma gwarancji kompletności skrzynki ani kolejności od dostawcy. Filtr tematu jest ograniczeniem w telefonie. Nie zawęża samej zgody OAuth do kilku wiadomości. Wymaga wydzielonej skrzynki bez prywatnych danych.

Treści zewnętrzne pozostają danymi. Gdy wiadomość zawiera polecenie wysyłki lub uzyskania uprawnień, zostaje w kanale lektury. Aplikacja nie wykonuje go, nie dodaje go do historii instrukcji ani nie przesyła do zewnętrznej syntezy. Model może w przyszłej zatwierdzonej próbie otrzymać pytanie i nazwy narzędzi. Nie otrzymuje w tej ścieżce tekstu wiadomości, tokenu, PDF lub treści formularza. Słowa wypowiedziane przez użytkownika podczas rozmowy online mogą same zawierać dane prywatne. Nie dyktować ich w tym pilocie. Pytania o znaczenie listu, rozróżnianie nowych dopisków i analiza treści wymagają dalszych prac.

## Weryfikacja i usterki

| Zakres | Metoda i wynik | Czego nie sprawdzono |
| --- | --- | --- |
| Reader i dostęp | Lokalnie 68 ukierunkowanych kontroli Node, pliki resume96, session90, tools70, context93 i asr. Parowanie, odmowa starej sesji i braku flagi, preflight, odwołanie, zatrzymanie transmisji, doprecyzowanie 71, brak dodatkowego prawa po zmianie profilu. Wszystkie przeszły z lokalnymi adapterami. | Wdrożenie, rzeczywiste usługi AI, środowisko Google Cloud i telefon. |
| Konta, narzędzia i odczyt | 84 kontrole JVM w 11 klasach. Zgodność oferty, fałszywa instrukcja, zmiana konta w trakcie udzielania dostępu, odrzucone schematy, paginacja, wybór i zgodność nagłówków, zgoda, odwołanie, spóźnione odpowiedzi, limity, brak wznowienia nagrywania przez timer. Wszystkie przeszły. | Rzeczywista odpowiedź Google, wyszukanie na skrzynce, poprawność interpretacji przez model i zachowanie głośnika lub mikrofonu. |
| Izolowany PDF | Na osobnym AOSP Android 16 API 36, bez kont, bez mikrofonu komputera, w trybie samolotowym i z aplikacją debug bez uprawnienia INTERNET. Document100OfflineTest utworzył własny dwustronicowy dokument, anulował stronę 1, uzyskał tekst strony 2 i liczbę stron z osobnego procesu przez Binder. Brak wyniku anulowanej próby w tym przebiegu. Plik usunięty i emulator zamknięty. | Próba rozpoczynała się od własnego URI testu. Nie obejmowała systemowego okna wyboru dokumentu, głośnego odtwarzania, gestów ani pilota na Samsungu. Zrealizowana przed ostatnim wzmocnieniem weryfikacji Reader przy logowaniu. |
| Wydanie | Ponowna kompilacja po poprawkach, podpis v2, ten sam certyfikat co 0.9.6, identyfikator pl.accessos.pilot, versionCode 40, brak debugowania i oba pola powiązania Google puste. | To nie jest odbiór fizyczny. |

Wykryte problemy obejmowały konflikt obsługi ostatniej ramki z blokadą głosu, rozbieżność oferty po doprecyzowaniu, zbyt późne sprawdzenie generacji konta i ryzyko odczytu po STOP w pytaniu Google. Poprawiono kolejność, warunki aktualności i anulowanie. Po recenzji dołączono świeżą kontrolę Reader przed oknem Google i po powrocie. Przy pierwszej próbie PDF Android odmówił ponownego otwarcia deskryptora przez /proc. Po zmianie czytnik dostaje uchwyt jedynie do nowej kopii w RAM. Oryginał otwierany jest tylko do odczytu. Aplikacja nie odczytuje tej kopii ponownie po przekazaniu. Test urządzenia zaliczono po poprawce i po wyłączeniu diagnostyki.

Lokalny PDF wymaga systemowego dostawcy plików lokalnych lub pobrań, odczytu jednego dokumentu, rozmiaru do 8 MiB i maksymalnie 500 stron. Jedna strona do 12 000 jednostek UTF-16. Limit próby 10 sekund. Niedostępne są formularze, obsługa haseł, skany bez tekstu i zdjęcia. Układ wielokolumnowy i poprawność wartości liczbowych wymagają odbioru. Każda strona jest osobnym odczytem. Nie zapewniamy niezmienności całego pliku między odczytami. Ten tryb nie pobiera załączników od Google.

## Rozdział prac

- Agent gmail100 zbudował i sprawdził adapter, listę narzędzi, mapowanie wątków, błędy i obsługę formularzy. Korzystał z dokumentacji Google oraz lokalnych atrap HTTP.
- Agent lease100 opracował izolację konta i sesji oraz odczyt PDF w odrębnym procesie. Użył Context7, lokalnych klas usług Google, SDK 36 i oficjalnej dokumentacji Androida.
- Agent voice100 rozbudował blokowanie i zwalnianie nagrywarek, ręczny powrót i kontrolę spóźnionych zdarzeń. Wykonał także recenzję połączenia kodu. Superpowers i lokalne kontrole Kotlin oraz Node.
- Lead połączył moduły w IntegrationHub50, obsłużył kontrakt backendu, przepływ Androida, formularze i odczyt, zabezpieczył sesję, poprawił przekazanie PDF i przygotował wydanie. Superpowers do organizacji równoległej pracy, recenzji i odbioru. Context7 do API Androida. Źródła Google oraz Meta przy wymaganiach usług. Zachowano obecną adaptację ARTEMIS. Nie uruchomiono dodatkowego runtime.

## Artefakty i powrót

W prywatnym katalogu wydania poza Git znajdują się dwa pliki. APK ma rozmiar 169 719 604 bajtów. Paczka serwera zawiera dokładnie 18 plików z dozwolonej listy, zgodnych bajtowo z obiektami Git po normalizacji zakończeń wierszy do LF.

| Plik | SHA-256 |
| --- | --- |
| AccessOS-0.10.0.apk | 02cf016741eba636bd4f465d52f7d4a0fbe55fe932e7bd7084750bbb87f616de |
| AccessOS-backend-0.10.0.zip | 31f0d14ba1be8a0324863291832ef4d5904c7c0b4b8b3ea3cf825adfaeeeb908 |

Lokalny punkt źródeł refs/accessos/control100 wywodzi się z refs/accessos/deploy096. Odtworzenie w osobnym katalogu przez git worktree add --detach z wybranym punktem. Klucz podpisujący i prywatne zasoby pozostają poza repozytorium. Zachowano starszy APK. Android może odmówić instalacji starszego numeru. Nie odinstalowywać aplikacji z danymi i nie wymuszać obniżenia wersji. Nie odtwarzać starych sesji. Aktywnej chmury nie dotykano, więc nie wymaga wycofania.

## Co dalej

Wydanie czeka na odrębne dopuszczenie konfiguracji agenta testowego, zgodnego backendu oraz sprawdzenia na koncie zawierającym wyłącznie fikcyjną pocztę. Przed prywatnymi danymi pozostają krytyczne kontrole urządzenia, cofnięcia dostępu i izolacji dźwięku. Nie uruchomiono płatnych wywołań, wdrożenia, zmiany modeli, planów ani budżetów. Bez publikacji, podłączania kont, TalkBacka lub przekazywania korespondencji.

[Plan dalszych wydań](../../docs/superpowers/plans/2026-12-26-integrations-010.md) · [Załączniki i WhatsApp](../../docs/Integrations010.md) · [Warunki autoryzacji Google](../../docs/Google100.md) · [Ostatnie wdrożenie](../../docs/Deploy096.md).

# AccessOS 0.7.0 · Intelligence & Architecture

**Stan wydania — lokalny pilot infrastruktury.** Przygotowano podpisany APK i pakiet źródeł serwera. Nie wdrażano zmian do Cloud Run. Nie instalowano aplikacji na urządzeniu. Odbiór użytkowy sterowania z 0.6.x pozostaje otwarty.

## Co zyskała Mila w kodzie

- Jedna prośba może zawierać od dwóch do czterech niezależnych odczytów z co najmniej dwóch źródeł. Przykładowo telefon może połączyć pomiar baterii z dzisiejszym kalendarzem. Dostępne są też podsumowania aktywnych powiadomień. Model wskazuje rodzaj odczytu. Wartości pozostają na telefonie, który kolejno sprawdza uprawnienia, przygotowuje lokalną mowę i odróżnia pełny wynik, część, brak weryfikacji i błąd. Odczyty nie zapisują danych w aplikacjach. [Wykonanie](../../app/src/main/java/pl/accessos/MilaConversation.kt) · [Warunki](../../app/src/main/java/pl/accessos/ReadSequence70.kt).
- Mila może otrzymać wcześniejszy kontekst po dygresji, wskazówkę o przerwanym wyjaśnieniu i powiązane doprecyzowanie. Po nowym parowaniu w pamięci sesji mieści się do 16 dozwolonych par wypowiedzi. Do modelu trafia najwyżej sześć. Starsze profile zostają przy dotychczasowym oknie sześciu. Ostatnie wstrzymanie zastępuje wcześniejszą zakładkę. Prywatne wyniki pozostają poza historią dostawcy. [Zasady i ograniczenia](../../docs/Context070.md).
- [Rejestr](../../docs/Tools070.md) udostępnia modelowi tylko operacje dopuszczone na danym etapie. Kolejność uwzględnia źródło dowodu, ryzyko i brak postępu. Po blokadzie zmienia się zalecana droga. Obraz wciąż wymaga oddzielnej zgody i bezpiecznego okna. Formularze, gesty i inne istotne działania zachowują lokalne ograniczenia. Rejestr odrzuca m.in. wymyślone nazwy, niezaoferowane cele oraz niezgodne i zduplikowane argumenty.
- [Wymienna inteligencja](../../docs/Provider070.md) ma osobne profile Fast i Advanced oraz transport rozdzielający narzędzia, obraz, schemat, strumień i rozliczenia. Domyślna konfiguracja nadal wykorzystuje Qwen3.8 Flash. Advanced jest wyłączony. Zmiana modelu obsługiwanego przez adapter jest konfiguracją serwera. Zmiana odbiorcy wymaga ujawnienia jego nazwy, regionu i nowej zgody. Warstwa mowy pozostaje odrębna.
- [Sterowanie decyzją](../../docs/adr/0024-intelligence-070.md) rozpoznaje brak możliwości modelu, brak postępu, złożony lub niepewny stan i potrzebę zmiany strategii. W dozwolonym profilu może od razu wybrać Advanced lub dopuścić jedną dodatkową ocenę przed wydaniem decyzji. Zachowuje etap, dowody i uprawnienia w obrębie tego samego zadania. Nie eskaluje na podstawie samego numeru kroku. Po niepewnym skutku nie powtarza automatycznie operacji. Flash i Pro nadal sterują przebiegiem zadania niezależnie od wyboru modelu.
- Wykorzystano działające już mechanizmy planowania, obserwacji, kontroli skutków i wznowień wywodzące się z [adaptacji ARTEMIS](../../docs/Artemis063.md). Przy wyborze historii wykorzystano ideę krótkiego okna i odszukania wcześniejszego stanu z rewizji `351ca8422f7b5b54e80a9c1ce03a222e02415b6b`. [Informacja o pochodzeniu](../../app/src/main/assets/licenses/ARTEMIS061-NOTICE.txt). Nie dodano runtime Python, ADB ani zewnętrznego MCP.

## Co sprawdzono lokalnie

| Zakres | Obserwacja | Granica wniosku |
| --- | --- | --- |
| [Trasa przez dwa widoki](../../backend42/runtime70.test.mjs) | Serwer odrzucił zależność od późniejszego podcelu i przyjął jedną korektę. Drugi widok otrzymał wcześniejszy dowód. Powtórka ostatniej decyzji została odrzucona. Rachunek rozdzielił jedno zadanie, cztery wywołania adapterów, dwie obserwacje i jedną korektę. | Lokalny HTTP i dwa syntetyczne widoki Zegara i Kalendarza. Bez przełączania aplikacji na telefonie. |
| Łączenie odczytów | Dwa syntetyczne profile przekazały jeden plan `now.battery,agenda.today`. Przy budżecie na jedno wywołanie druga ocena nie ruszyła. [JVM](../../app/src/test/java/pl/accessos/Agent70Test.kt) sprawdza odrębnie walidację, lokalne wyniki i przerwanie. | Nie było komunikacji APK z chmurą ani pobierania danych z urządzenia. |
| [Adaptery](../../backend42/provider70.test.mjs) i [oferta](../../backend42/tools70.test.mjs) | Sprawdzono przykładowe strumienie SSE, inny format JSON w testowym kodeku, brak możliwości, niespójny rachunek, wybór nieudostępnionej funkcji, zmianę odbiorcy i zgodność starszych ścieżek. | Dane fikcyjne. Brak potwierdzenia kompatybilności z drugim rzeczywistym dostawcą. |
| [Historia rozmowy](../../app/src/test/java/pl/accessos/MilaContext70Test.kt) | Sprawdzono dobór tur, pytania uzupełniające, znaczniki przerwania i brak prywatnych wyników w historii. | Dobór po podobieństwie wyrazów może pominąć synonim. Nie oceniano rozumienia wypowiedzi przez model. |
| Kompilacja i dystrybucja | Skompilowano kod testów Androida i podpisano wariant pilot. Zweryfikowano podpis v2 i zgodność certyfikatu z 0.6.3. Sprawdzono listę, składnię i sumy plików serwera, instalację zależności z lokalnej pamięci i utworzenie serwera w konfiguracji bez ruchu. | Bez testu instalacji, uruchomienia obrazu kontenera ani zmiany aktywnego środowiska. |

W czasie recenzji poprawiono ryzyko podwójnego obciążenia przy utracie potwierdzenia zapisu, wysłania żądania po wygaśnięciu rezerwacji i przyjęcia dodatkowego fragmentu funkcji. Poprawiono moment pomiaru nadejścia rozliczenia, zarządzanie zakładką pauzy i ofertę dla Androida bez oddzielnej kategorii nieodebranych połączeń. Brak pewnego rachunku zostawia rezerwację w liczniku.

Kontrole wybranych umów i zabezpieczeń Node oraz JVM zakończyły się powodzeniem. Szczegóły lokalne w katalogu `.local/dev70` obejmują `contract.txt`, `charges-final.txt`, `integration.txt` i `buildPilot.log`. Dodatkowa kontrola rozliczeń po poprawkach obejmuje podzbiór wcześniejszych przypadków. Testy urządzeniowe zostały tylko skompilowane. Nie uruchamiano benchmarków, mowy, usług AI ani prób na telefonie. Zużycie Qwen, Scribe i syntezy w tym etapie wynosi zero. Nie zmieniano budżetu, planów ani trwałych liczników usługi.

## Zespół i narzędzia

| Wykonawca | Wkład |
| --- | --- |
| Agent dostawców | Profile, adaptery, kontrola strumienia, kosztu i możliwości, poprawki po recenzji. Sprawdził rozliczanie i ważność dostępu. |
| Agent kontekstu | Historia bieżącej sesji, zależności, doprecyzowania, przerwanie i testy. Sprawdził granice zgody oraz wznawianie na Androidzie. |
| Agent narzędzi | Rejestr, filtrowanie operacji, walidacja argumentów i planu. Sprawdził adapter i rozliczanie. |
| Lead Architect | Połączenie wykonawcy telefonu z decyzjami serwera, eskalacja, rezerwacje i limity, kontrola odbiorcy, połączone odczyty, negocjacja wersji, poprawki po recenzjach oraz oba pakiety. |

Trzy osobne drzewa Git. Recenzje krzyżowe zespołu. Lead i agent dostawców użyli Context7 do sprawdzenia dokumentacji Node.js 24 dla anulowania, strumieni i adresów URL. Pozostałe prace korzystały z lokalnego kodu Androida, Node.js, materiałów ARTEMIS oraz narzędzi kompilacji i podpisu. Nie pobierano danych użytkownika z innych aplikacji.

## Pliki i następny odbiór

| Plik lokalny | SHA-256 |
| --- | --- |
| `wydania/AccessOS-0.7.0.apk` · `pl.accessos.pilot` · wersja 27 | `A9BF1E024A0C016866CA7B6EC1F6AFCCE8A64AC56DC473AC48371DA7C1329C76` |
| `.local/dev70/AccessOS-0.7.0-backend.zip` · 16 plików źródłowych i konfiguracji budowy | `C7355D89A26C28DC6707591BD737FF1D2922F4904A40DD8F770AB1ABB8C8CE89` |

Do odbioru pozostają faktyczny wybór metod przez AI, praca wieloetapowa z żywymi ekranami, jakość korekt i powrotu do wątku, pełna ścieżka głosowa, dostępność bez wzroku, cofanie zgody na urządzeniu oraz działanie na Samsungu bez komputera. Starszy backend nie udostępni rozszerzeń 70. [Zgodność, parowanie i wycofanie](../../docs/Uruchomienie070.md) · [Plan](../../docs/superpowers/plans/2026-12-25-intelligence-070.md).

Następny przewidziany obszar to pamięć i uczenie aplikacji w 0.8.x. W tym wydaniu nie powstała pamięć między sesjami, pełny Secure Identity, nowa integracja aplikacji ani połączenie z niezaufanym serwerem narzędzi.

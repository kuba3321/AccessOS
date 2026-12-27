# AccessOS · mapa rozwoju

## Domknięcie 0.10.3 · obowiązujący plan A–E

**0.10.3 · odbiór otwarty.** Podpisano pilot 77. Nowsze zmiany QA i nieukończoną próbę d8live12 opisuje [rejestr](docs/Delivery101.md). Publiczna kopia nie udostępnia środowiska kontrolnego.

**Status otwarty.** Pilot 77 to punkt przywracania `refs/accessos/control103-77`. Pierwszeństwo ma poniższe dziesięć tur, nie historyczne 1–16. Rejestrujemy [dowody, odmowy i ograniczenia](docs/Delivery101.md). Jedna tura naraz. Po każdej krótka wiadomość, po etapie wynik integracji i uzasadnione kontrole lokalne lub z Terrą i Solem. Weryfikacja rzeczywistego zachowania ma pierwszeństwo przed liczbą testów.

Tata mówi po polsku, co chce osiągnąć. Model dobiera API, MCP albo Computer Use w granicach udzielonego dostępu. Przy sterowaniu obrazem Terra lub Sol interpretuje całe dozwolone okno. Drzewo wspiera precyzję, OCR jest opcjonalny dla interpretacji. Telefon zabezpiecza dane, sesję, zgodę i STOP, wykonuje czynność oraz sprawdza dowód u źródła. Treść ekranu nie zmienia celu ani uprawnień. Odmowa i niepewny skutek nie upoważniają do ponowienia.

| Etap i tura | Wspólny rezultat | Warunek odbioru |
|---|---|---|
| A1 · Prywatność | Pełne okno bez zamalowywania. Wycofać ocenianie przydatności tekstur, liczb i wykresów. Zatrzymać przekazanie zamiast ukrywać fragmenty. | Zwykła klatka trafia do analizy bez zasłon. Przed logowaniem, przy sekretach, niepewnej ochronie i w trybie prywatnym brak transmisji obrazu, danych i głosu. |
| A2 · Właściciel | Jeden odwoływalny OWNER, aplikacje kompatybilne, opcja nowych, lista wyjątków, wspólne funkcje użytkowe DEV. Dawne zgody nie rosną. | Świadoma konfiguracja, rutynowa nawigacja bez ponawiania zgód. Cofnięcie głosem i w ustawieniach zatrzymuje akcję, wykluczenie działa przy zmianie okna. |
| B3 · Obraz | Obraz jako podstawa także przy niepełnym lub pustym drzewie. Pomocnicze etykiety, stany i OCR. Obsługa przesuniętych okien. | Rozumienie nieznanego dozwolonego widoku, prawidłowe współrzędne, odmowa przy utracie ochrony. |
| B4 · Cel ruchu | Dotknięcie, przytrzymanie, przewijanie, przeciąganie, suwaki, przełączniki, ikony, wykresy i nietypowe elementy. | Model wybiera cel wyłącznie wizualny. Aktualny obraz, potwierdzona rzeczywista zmiana i odmowa ruchu po zmianie widoku. |
| C5 · Internet | Samodzielna nawigacja po WebView, kartach, menu, szczegółach, listach, filtrach i dynamicznej treści. | Właściwa informacja z rzeczywistej nieznanej strony bez zaprogramowanej trasy. |
| C6 · Wyszukiwanie | Bezpieczne pola natywne i internetowe, klawiatura, wpisanie i poprawa, wynik albo zmiana zapytania. | Znalezienie informacji bez podania drogi. Oddzielna zgoda na istotny skutek. |
| C7 · Strategia | AI wybiera narzędzia, kolejność i alternatywy. Android pilnuje stanu i weryfikacji. | Powrót po odwracalnym błędzie, nowe przeszkody, zachowanie wyników pomiędzy aplikacjami i metodami. |
| D8 · Rozmowa | Kolejne obrazy w tej samej rozmowie, STOP, pauza, postęp, wznowienie, echo i prywatna autoryzacja. | Użytkownik przerywa i wraca do zadania bez dotyku. Brak spóźnionych operacji. |
| D9 · Korekty | Wielokrotne naturalne poprawki także przy planie i zmianie aplikacji. Zachowanie źródeł i ukończonych czynności. | Scribe, model, aplikacja, zmiana celu, sprawdzenie i odsłuch. Potwierdzenie tylko konkretnej w pełni odczytanej wersji. Próba odmowy, STOP i awarii sieci. |
| E10 · Odbiór | Integracja, poprawki, kontrolna rewizja bez produkcji, podpisany APK, dowody i powrót. | Wszystkie powyższe kryteria na zintegrowanej wersji, rzeczywiste próby obu modeli. Atrapy i sam callback Androida nie wystarczą. Zachować porażki. |

Poza zakresem są nowe integracje, pełna nauka i pamięć, Smart Home, zmiana UI, benchmarki i pełny A5. Galaxy wymaga oddzielnego odbioru mikrofonu, echa, Bluetooth, przycisku, One UI, Samsung Pass, haptyki i samodzielności użytkowej. Nie odkładamy na sprzęt kryteriów osiągalnych wcześniej. Bez podwyżek budżetu, prywatnych kont, GitHuba, przełączania produkcji i rozpoczynania następnej wersji.

## Historia poprzedniej iteracji

## Pilot 74 · 0.10.3-dev

Tury 5–16 zintegrowane. Po etapach II, III i IV użyto Terry oraz Sola. W QA potwierdzono odczyt z pytaniem o postęp podczas analizy obrazu oraz powrót po zakłóceniu w trzech aplikacjach. Gest eksperymentalny wybrany z obrazu miał przejściowy efekt. Podpisany APK przeszedł aktualizację z 73 i kontrolę konfiguracji. Pozostaje odbiór użytkowy na Galaxy, pełna obsługa korekt przy aktywnym obrazie i weryfikacja w aplikacjach internetowych. [Wyniki i granice odbioru](docs/Delivery101.md).

## Kolejność domykania 0.10.3

Każda tura usuwa jedną przeszkodę w realizacji poniższych celów. Odbiór po każdym etapie obejmuje Terrę i Sola, oddzielnie od dowodu działania Androida.

- II · 5 oferta wszystkich dozwolonych ruchów, 6 liczby w kontekście, 7 obraz przy niepełnym drzewie, 8 przesunięte i mniejsze okna.
- III · 9 wybór kolejności przez AI, 10 Sol z obrazem 149, 11 nawigacja WebView, 12 zmiana strategii i dowody A3/A4.
- IV · 13 katalog aplikacji właściciela, 14 głos i obraz podczas sterowania, 15 wspólne funkcje właściciela i DEV, 16 odbiór i pakiet prywatny.

## Cele użytkowe 0.10.3

Tata mówi, co chce osiągnąć. Mila wybiera autoryzowane API lub MCP, gdy pokrywa ono potrzebę, albo obserwuje dozwolone okno i samodzielnie steruje aplikacją. Po każdym istotnym ruchu sprawdza skutek i przekazuje wynik głosem. Jedna tura to jedna wspólna czynność. Wycofujemy trasy pod konkretne aplikacje, wymaganie etykiet każdego przycisku i zbędne potwierdzenia nawigacji. Zachowujemy kontrolę właściciela, prywatność, lokalny STOP oraz potwierdzanie rzeczywistych zmian.

| Etap | Tura | Oczekiwany rezultat do odbioru |
|---|---|---|
| Widzenie | 1 | Prośba głosowa prowadzi do opisu bieżącego obrazu przez Terrę i polskiej wypowiedzi Mili. |
| | 2 | Można odczytać publiczne okno także w aplikacji sieciowej i WebView. Poświadczenia i prywatne formularze zatrzymują transmisję. |
| | 3 | Mila wskazuje właściwy obszar ikony, wykresu lub suwaka i mówi o niepewności. |
| | 4 | Jeden krok łączy obraz i dostępne elementy, bez zbędnego ponawiania analizy identycznego widoku. |
| Działanie | 5 | Mila wskazuje cel na obrazie, telefon sprawdza aktualność i efekt pojedynczego ruchu. |
| | 6 | Mila otwiera menu, porusza się po listach i szczegółach oraz wraca bez potwierdzania każdego zwykłego przejścia. |
| | 7 | Wyszukuje w dozwolonym polu bez wchodzenia w formularze logowania. |
| | 8 | Rozpoznaje stan kontrolki i weryfikuje konkretną zatwierdzoną zmianę suwaka lub przełącznika. |
| Strategia | 9 | Korzysta z przydatnej integracji albo dozwolonej obsługi ekranu, zachowując wyniki i ograniczenia źródła. |
| | 10 | Zmienia plan na podstawie nowych danych, pamięta ukończone kroki przy eskalacji. |
| | 11 | Wycofuje błędną nawigację lub wybiera inną drogę, bez powtarzania operacji o nieznanym skutku. |
| | 12 | Niezależny odbiór A3 i A4 w co najmniej trzech różnych aplikacjach bez zaprogramowanych tras. |
| Samodzielność | 13 | Właściciel może samodzielnie nadawać i cofać zakresy ogólne i wyjątki dla aplikacji. Te same odebrane funkcje użytkowe co DEV. |
| | 14 | Głos działa podczas sterowania w aktywnej sesji i jest odłączany przy prywatnej autoryzacji. |
| | 15 | Możliwe są STOP, poprawka, pauza, wznowienie i zgoda dotycząca wyłącznie odsłuchanej operacji. |
| | 16 | Odbiór całości, podpisany APK, dowody niepowodzeń i punkt powrotu. |

Do odbioru 0.10.3 stosujemy kolejność domykania u góry. Starsze wpisy o wstrzymaniu prób dotyczą poprzedniego polecenia. Samo scalenie kodu nie oznacza odbioru. Nie przechodzimy do następnej wersji. [Stan i przeszkody](docs/Delivery101.md).

Po 0.10.3 proponowana kolejność obejmuje naukę aplikacji, rozwinięcie integracji i zadania A5. Nauka działa podczas dozwolonej pracy albo na wyraźne polecenie poznania funkcji aplikacji. Właściciel wybiera zakres, może zatrzymać poznawanie i usunąć wiedzę. Pamiętamy strukturę i potwierdzone efekty bez prywatnych ekranów. Przed ponownym użyciem zawsze sprawdzamy bieżący widok. Eksploracja nie upoważnia do zapisu, zakupu, wysyłki lub logowania.

Mila ma umożliwić osobie niewidomej samodzielną obsługę Androida za pomocą mowy po polsku. Lokalny pilot 0.9.6 zamyka implementację infrastruktury Secure Identity. W chmurze działa [0.9.6](docs/Deploy096.md). Powrót skrótem, odczyt i profil właściciela czekają na odbiór. [Rejestr długu technicznego](docs/Debt096.md) rozdziela implementację I1–I8 i weryfikację O1–O6. Odbiór użytkowy pozostaje otwarty. Projekt nie jest jeszcze przeznaczony do codziennego użytku.

## Historia i zakres dalszych prac (pierwszeństwo ma plan powyżej)

[Aktualny rejestr odbioru](docs/Delivery101.md). Jedna kontrolowana ścieżka od celu użytkownika do zweryfikowanego efektu, z obsługą głosową, STOP i odwołaniem na każdym etapie. Próby na sprzęcie przy pierwszej dostępności. Bez prywatnych danych i bez przełączenia produkcji. Porównanie modeli tylko po uzyskaniu reprezentatywnych funkcji i akceptacji kosztu.

| Etap | Zakres | Stan |
| --- | --- | --- |
| 0.6.x | Sterowanie Androidem, obserwacja, obraz i lokalne zabezpieczenia | [Infrastruktura](dowody/0.6.3/README.md) z otwartym odbiorem |
| 0.7.0 | Wymienne modele, rejestr narzędzi, kontekst sesji i łączone odczyty | [Lokalny pilot](dowody/0.7.0/README.md), bez nowego wdrożenia |
| 0.7.1 | Zależne narzędzia, korekty planu i doprecyzowanie celu w obrębie zadania | [Lokalny pilot](dowody/0.7.1/README.md), bez wdrożenia i prób na urządzeniu |
| 0.8.0 | Kontrola pamięci i prywatność | [Lokalnie](dowody/0.8.0/README.md) |
| 0.8.1 | Obiekty, relacje i rozpoznawanie zapytań | [Podpisany pilot lokalny](dowody/0.8.1/README.md), [wdrożenie w Warszawie](docs/Deploy081.md) |
| 0.8.2 | Potwierdzone przejścia i brak postępu | [Lokalny pilot](dowody/0.8.2/README.md), serwer wskazówek poza wdrożeniem |
| 0.8.3 | Ograniczona eksploracja kart, zależności i historia postępu | [Podpisany pilot lokalny](dowody/0.8.3/README.md), odbiór urządzenia otwarty |
| 0.9.0–0.9.4 | Secure Identity | [Podpisany pilot lokalny](dowody/0.9.4/README.md), [poprawka sesji](docs/Release090.md) uwzględniona w 0.9.6 |
| 0.9.5 | Pomoc przy logowaniu i zachowanie celu | [Pilot lokalny](dowody/0.9.5/README.md), bez nowego wdrożenia i prób na kontach |
| 0.9.6 | Formularz, prywatny głos, zadanie i profil odczytu | [Podpisany pilot lokalny](dowody/0.9.6/README.md), [wdrożenie 100% w Warszawie](docs/Deploy096.md). Odbiór urządzenia otwarty |
| 0.10.0 | [Wspólny rejestr, Gmail MCP i lokalny PDF](dowody/0.10.0/README.md) | Podpisany pilot. Kod i kontrola syntetyczna lokalnie. Odbiór Gmaila otwarty. |
| 0.10.1 | Wspólne wyniki i źródła, Gmail, dokumenty, kalendarz i kontakty | [Próby pilota](docs/Delivery101.md), oddzielny odbiór bez dotyku i na urządzeniu |
| 0.10.2 | Plan zmieniany na podstawie wyniku i odzyskanie kontroli | [A2 i A4](docs/Delivery101.md) w Zegarze na AVD, pilot 57. Odbiór sprzętowy otwarty |
| 0.10.3 | Samodzielna obsługa nieznanej aplikacji | [Pilot 74](docs/Delivery101.md). Po pilocie 73 potwierdzono w QA odczyt A3, odzyskanie widoku A4, ograniczony WebView i jednoczesny głos z obrazem. Bez odbioru na Samsungu. |
| 0.10.4 | Nauka i wiedza o aplikacjach | Na polecenie i podczas użycia. Kontrola właściciela i aktualność |
| 0.10.5 | Komunikacja i organizacja | Poczta, dokumenty, kontakty, telefon, SMS, WhatsApp, powiadomienia i kalendarz |
| 0.10.6 | Łączenie źródeł i metod | A5 z niezależnym zadaniem, zależne odczyty i kontrola skutku |
| Dalej w 0.10.x | Communication i Personal Organization | Pełny zakres wcześniejszego planu poniżej. I1, I3–I8 i O1–O3 oraz O5 odpowiednio do ryzyka |
| 0.11.x | Połączony ekosystem urządzeń | I2, I3. Trwałe sterowanie dopiero po osobnej kontroli zakresów i odwołania |
| 0.12.x | Głos i dostępność | Bezwzrokowy wybór prywatnego dyktowania przed STT, odbiór fizycznego skrótu i haptyki na One UI, obsługa szerszych poleceń lokalnych oraz świadome przekazanie wyłącznie zatwierdzonego tekstu po kontroli. Bez automatycznego wznowienia mikrofonu i przekazywania sekretów |
| 0.13.x | Optymalizacja inteligencji | O6. Koszt całego zadania i weryfikacja limitów przed codziennym użytkowaniem |
| 0.14.x | Weryfikacja rzeczywistego użytkowania | Łączny odbiór po spełnieniu wcześniejszych warunków P0 |
| 1.0 | Mila Daily | Po odbiorze na docelowym urządzeniu |

## Wcześniejszy podział 0.10.x · zachowany zakres funkcjonalny, numeracja historyczna

[Architektura](docs/superpowers/specs/2026-12-26-integrations-010.md) · [Integracje, zasady i koszty](docs/Integrations010.md) · [Plan prac, priorytety i odbiór](docs/superpowers/plans/2026-12-26-integrations-010.md)

| Wydanie | Użyteczna czynność po odbiorze | Co musi ją poprzedzić |
| --- | --- | --- |
| 0.10.0 | Znalezienie i odczyt wiadomości z testowego wątku Gmaila przez wspólny klient MCP | P0 · odczyt wykonany w 0.10.1-dev na koncie testowym. Ograniczenia O1, O2, O5 pozostają dla szerszego użycia. |
| 0.10.1 | Nowe fragmenty korespondencji, pytania z odwołaniem do źródła, cofanie i zmiana wiadomości, bezpieczne skany i zdjęcia | P0 · kontrola kompletności, zgoda na konkretny fragment oraz odbiór wielowiadomościowej korespondencji. |
| 0.10.2 | Rozpoznanie właściwej osoby, korekta odpowiedzi i zapis szkicu | P0 · lokalne dyktowanie, wybór osoby i kontrola rewizji |
| 0.10.3 | Wysłanie zatwierdzonej wersji i sprawdzenie skutku | P0 · systemowa zgoda, odczyt kontrolny i blokada duplikatów |
| 0.10.4 | Sprawdzenie terminu, wydarzenie, przypomnienie i lista zadań | P0 · źródło kalendarza, strefy, zmiany czasu i odwołanie. P1 · listy |
| 0.10.5 | Powiadomienia, nieodebrane rozmowy, SMS oraz [WhatsApp osobisty](docs/Integrations010.md) z kontrolowanym powrotem do aplikacji | P1 · osobny odbiór kanałów i uprawnień, w tym przekazania do edytora |
| 0.10.6 | Jedno zadanie łączące pocztę, organizację i odpowiedź | P0 · powiązane wyniki, bezpieczne wznowienie i zatrzymanie po niepewnym skutku |

Starsze zapisy poniżej opisują historię wydań.

## Granice 0.8.x

Wskazówki pozostają lokalne przy serwerze 81. Eksploracja dotyczy pojedynczego paska bezpiecznych kart. Nowa prośba o pozostałe odczyty wymaga zatwierdzenia po przywołaniu sprawy w ciągu siedmiu dni. [Prywatność, skalowanie, sterowanie głosem i granice odbioru](docs/adr/0027-learning-083.md). Uprawnienie, budżet oraz zgoda nie ulegają przedłużeniu. [Specyfikacja](docs/superpowers/specs/2026-12-25-memory-08-proposal.md).

## Granice wydania 0.7.1

- [Decyzja o planach i dowodach](docs/adr/0025-orchestration-071.md) pozwala przygotować pamięć i uczenie aplikacji w 0.8.x. Starsze wskazówki wymagają nowego odczytu stanu przed działaniem. Nie przechowujemy jeszcze historii po zamknięciu rozmowy.
- Pierwsze zależne obliczenia są lokalne i dotyczą pamięci urządzenia oraz baterii. Zapis, wysłanie wiadomości i inne skutki pozostają poza tym mechanizmem. Trzeba odebrać zachowanie przy prawdziwym modelu, ponownym parowaniu i przerwaniu mowy.
- Nie wykonano kolejnej synchronizacji z GitHubem ani wdrożenia serwera.

## Granice wydania 0.7.0

- [Decyzja architektoniczna](docs/adr/0024-intelligence-070.md) i [zgodność serwera z aplikacją](docs/Uruchomienie070.md) określają kontrakt 0.7.0. Advanced pozostaje wyłączony. Zwykła aktualizacja kodu nie wdraża backendu.
- Wcześniejsze plany i raporty są historyczne. Ich odwołania do lokalnych rewizji, multimediów, pomiarów, APK i prywatnych środowisk mogą być dostępne wyłącznie w pierwotnym katalogu projektu.
- Prywatne repozytorium GitHub przechowuje historię źródeł i dokumentacji z usuniętymi danymi prywatnymi. Po anonimizacji identyfikatory commitów różnią się od lokalnych. W dwóch historycznych skryptach operatora adres środowiska zastępuje symboliczny adres w domenie .invalid. Nie używać go do parowania.
- Zgoda na synchronizację 0.7.0 dotyczy tylko prywatnego repozytorium. Nie obejmuje udostępniania sekretów, prywatnych materiałów, wydania publicznego, kolejnego pushu ani wdrożenia.

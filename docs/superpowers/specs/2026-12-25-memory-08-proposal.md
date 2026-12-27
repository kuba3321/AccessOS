# AccessOS 0.8.x · Pamięć i poznawanie aplikacji

**Zakres 0.8.0–0.8.3 zatwierdzony.** Zatrzymanie po 0.8.1 przed wdrożeniem. Korekty do poniższego projektu mają pierwszeństwo. Świadomy wybór tempa po włączeniu pamięci wystarcza do zapisu. Fakty wymagają odsłuchu i potwierdzenia. Uczenie dopiero za zgodą dla aplikacji, z osobną eksploracją dostępnych bezpiecznych funkcji na polecenie. W 0.8.3 opis sprawy do 7 dni od zapisu bez odnawiania uprawnień, czasu wykonania lub budżetu.

**Pierwotna propozycja.** Punktem odniesienia jest lokalna wersja [0.7.1](../../../dowody/0.7.1/README.md), rewizja `4491dd0`. Dokument opisuje zakres i dług techniczny. Nie zatwierdza implementacji, dostępu do danych, nowych wydatków ani wdrożenia. Podane okresy ważności i progi są propozycjami.

## Co powinien samodzielnie osiągnąć użytkownik

- Zapisać preferencję, usłyszeć jej dokładne znaczenie, wykorzystać ją po ponownym otwarciu Mili, poprawić ją i usunąć bez pomocy osoby widzącej.
- Używać własnych nazw osób i urządzeń. Przy niejednoznaczności usłyszeć krótkie rozróżnienie. Po zmianie tematu powrócić do wcześniej wskazanego obiektu.
- W dozwolonej aplikacji skorzystać ze wskazówki z poprzedniej próby. Gdy układ się zmieni, Mila powinna ponownie rozpoznać widok i obrać inną drogę.
- Na wyraźne polecenie powrócić do zapisanej sprawy po restarcie i usłyszeć, co udało się potwierdzić, co pozostało oraz czego nie można ustalić. Po STOP żadna operacja nie rusza samoczynnie.

## Wybór sposobu

| Wariant | Korzyść | Koszt lub ryzyko | Propozycja |
| --- | --- | --- | --- |
| Trwała historia po stronie dostawcy AI | Szybki start | Zmiana odbiorcy, trudniejsze usuwanie i zależność od dostawcy. Pełne rozmowy nie są potrzebne. | Odrzucić. |
| Wyłącznie wyszukiwanie tekstowe na telefonie | Przewidywalne, tanie i użyteczne przy dokładnych nazwach | Nie rozwiązuje samodzielnie parafraz, relacji i polskiej odmiany. | Zachować jako jeden sposób dopasowania. |
| Lokalne rekordy i powiązania, model w chmurze interpretuje pytanie, telefon ogranicza wynik | Umożliwia wymianę modelu, kontrolę dostępu i wyszukiwanie po znaczeniu dla opisanych obiektów | Wymaga kontraktu zapytania, zgód oraz obsługi braku i konfliktu. | Rekomendacja. |
| Dodatkowy lokalny indeks wektorowy | Może ułatwić dopasowanie swobodnego opisu | Kolejny model, rozmiar, energia, wrażliwy indeks, przebudowa po zmianie wersji. | Zostawić wymienny punkt rozszerzenia. Decyzja dopiero po ujawnieniu konkretnej luki. |

Pierwsze zastosowanie ma być możliwe nawet przy starej chmurze. Przykład to lokalna preferencja tempa czytania, z odrębnym ustawieniem dla lektury i krótkich odpowiedzi, o ile dany silnik obsługuje zmianę tempa. Przy niedostępnym parametrze wybrać istniejące ustawienie głosu. Przechowywać odwołanie do ustawienia i źródła jego zmiany, nie utrzymywać dwóch sprzecznych wartości. Bez nowej usługi, trenowania modeli lub uzależniania zapisu od konkretnego API.

## Miejsca w istniejącym kodzie

| Obserwacja z 0.7.1 | Znaczenie |
| --- | --- |
| [MilaMemory](../../../app/src/main/java/pl/accessos/MilaMemory.kt#L11) trzyma pierwszy i ostatni odczyt. [MilaContext70](../../../app/src/main/java/pl/accessos/MilaContext70.kt#L58) wybiera najwyżej sześć z szesnastu par. | Nadal pamięć bieżącej sesji. Bez automatycznego kopiowania rozmów lub pozycji historii do trwałej bazy. |
| [Evidence71](../../../app/src/main/java/pl/accessos/Evidence71.kt#L10) identyfikuje źródło, rewizję, konsumenta i termin. | Wykorzystać rozróżnienie informacji pomocniczej i pomiaru. Przed użyciem dodać porównanie z aktualną wersją wpisu i zgody. Kilka różnych obiektów na liście to kandydaci. Konflikt zachodzi przy sprzecznych danych o tym samym obiekcie w tym samym zakresie. |
| [Learning63](../../../app/src/main/java/pl/accessos/Learning63.kt#L10) porządkuje dostępne ruchy. [Route63](../../../app/src/main/java/pl/accessos/Route63.kt#L27) pomija podpowiedź na pierwszym ekranie bez krawędzi. | Zachować kontrolę dostępnych opcji. Dodać rozpoznanie znanej struktury już przy pierwszej obserwacji. Numery stron i pozycji są efemeryczne. |
| [Runtime60](../../../app/src/main/java/pl/accessos/Runtime60.kt#L240) dołącza podpowiedzi do historii. [Control60](../../../app/src/main/java/pl/accessos/Control60.kt#L399) i [Pilot60](../../../app/src/main/java/pl/accessos/Pilot60.kt#L173) składają żądanie z historią. | Nawet kolejność sugestii może ujawniać doświadczenie. Oddzielić lokalną ocenę od treści widocznej w chmurze. Stary profil i odmowa muszą pozostawić pola, kolejność i opisy oferty bez wpływu trwałej pamięci przy tym samym wejściu. |
| [Planner61](../../../app/src/main/java/pl/accessos/Planner61.kt#L99) sprawdza dowody. [Resume63](../../../app/src/main/java/pl/accessos/Resume63.kt#L3) przechowuje pozycje planu w RAM. | Zachować bieżące wznawianie. Po zamknięciu procesu wraca tylko osobno zapisana sprawa. Numer kroku nie wystarcza do ponownego wykonania. |
| [SecureIdentity62](../../../app/src/main/java/pl/accessos/SecureIdentity62.kt#L6) odcina uwierzytelnianie. [Grant61](../../../app/src/main/java/pl/accessos/Grant61.kt#L20) wiąże dostęp z aplikacją i wersją. | Pamięć nie przejmuje tożsamości ani uprawnień. Zmiana profilu, podpisu, wersji lub cofnięcie zgody blokuje ponowne użycie. |

## Jedna obsługa cyklu życia i różne rodzaje danych

Proponuję jeden magazyn pod kontrolą Androida. Dla małej liczby wpisów wystarczy lokalna baza z transakcjami, zaszyfrowanymi wartościami, relacjami i historią stanu operacji. Po odblokowaniu wczytywany jest wyłącznie potrzebny zakres. Indeks aliasów i powiązań może początkowo działać w RAM i być odbudowywany. Brak trwałego indeksu pełnotekstowego z jawnymi nazwami. Dane pochodne traktować tak samo jak źródłowe. Żadnej kopii całego magazynu na backendzie.

Wpis ma losowy identyfikator, właściciela lokalnego, rodzaj i zakres użycia, pochodzenie, wersję, datę zatwierdzenia, termin ponownej kontroli lub wygaśnięcia, stan i odwołania do zależnych wpisów. Związek ma własny zakres i ważność. Odebranie dostępu do jednego końca zamyka relację. Dane użytkownika, obserwacje aplikacji i stan przerwanej operacji mają osobne polityki.

| Grupa | Kiedy zapisać | Aktualizacja i wygaszenie |
| --- | --- | --- |
| Preferencje i fakty osobiste | Świadomy wybór ustawienia albo zatwierdzenie odczytanej propozycji. Wypowiedź jednorazowa nie staje się nawykiem. | Do zmiany albo wskazanej daty. Wyjątek jednorazowy ma pierwszeństwo, ale nie nadpisuje preferencji. |
| Osoby, urządzenia, miejsca i aliasy | Użytkownik potwierdza nazwę oraz powiązanie. Dopuszczalne dwa obiekty o tej samej nazwie. | Alias trwa do zmiany. Przed czynnością sprawdzić właściwy obiekt i aktualne źródło. Nie scalać na podstawie podobieństwa. |
| Wiedza o aplikacji | Po zgodzie dla konkretnej aplikacji i rzeczywistym użyciu pod kontrolą Mili. | Pierwsza obserwacja jest kandydatem. Po dwóch niezależnych potwierdzeniach można podnieść ranking. Proponowane wygaśnięcie po 30 dniach bez potwierdzenia. Sama sugestia nie przedłuża ważności. |
| Błędne drogi | Powtarzalny, sprawdzony brak oczekiwanego efektu w porównywalnym stanie. | Słaba wskazówka na 7 dni. Późniejszy sukces osłabia lub usuwa ostrzeżenie. Jednorazowy błąd sieci, STOP, odmowa i niepewność nie uczą porażki. |
| Procedury | Powtarzalny sukces kilku podcelów z dowodami. | Zapamiętać zależności oraz oczekiwane efekty. Zmiana któregokolwiek źródła wymaga ponownego sprawdzenia. |
| Zapisana sprawa | Polecenie użytkownika albo wcześniej włączona opcja zapisywania postępu dla danego zadania. | Propozycja 24 godzin na powrót do opisu. Termin nie przedłuża sesji wykonawczej. Nigdy nie wznawiać samoczynnie. |

Na zwykły wpis nie mogą wpływać bezpośrednio dokumenty, mail, ekran lub model. Mogą stanowić niezaufane źródło propozycji po poleceniu użytkownika. Nie utrwalać pełnego tekstu rozmowy, prywatnej korespondencji, nagrań, drzew ekranu, pikseli, kodów, haseł, tokenów, potwierdzeń, zawartości pól lub surowych argumentów operacji. Wyłączone na starcie pamięć osobista i uczenie aplikacji można uruchomić oddzielnie. Pamięć lokalna pozostaje oddzielona od możliwości użycia jej przez wskazanego odbiorcę w chmurze.

## Wyszukiwanie i prywatność

1. W normalnej rozmowie model może w ramach zwykłej decyzji poprosić o informację określonego rodzaju, wskazać powiązanie lub podać alternatywny opis. Bez zapytania do pamięci przy każdej wypowiedzi. Model interpretuje język. Telefon kontroluje dozwolony zakres, źródła i typy.
2. Telefon zawęża poszukiwanie do dozwolonego profilu i celu. Ocenia dokładny alias, odniesienie z aktywnego wątku, relacje, typ, cechy i bieżący kontekst. Podobieństwo porządkuje kandydatów. Nie ustala tożsamości. Przykładowo określenie urządzenia mierzącego temperaturę na piętrze może wskazać wcześniej zatwierdzony czujnik powiązany z miejscem. Sam opis nie mówi, jaka temperatura jest teraz.
3. Dla wystarczającego dopasowania telefon może zastosować lokalne ustawienie albo rozwiązać tymczasowe odwołanie bez wysłania rekordu. Przy kilku możliwościach odczytuje krótkie rozróżnienie. Jeśli nie wolno ujawnić nazw, wybór odbywa się lokalnie. Brak danych, konflikt i wygaśnięcie wymagają różnych komunikatów.
4. Jeśli odpowiedź wymaga interpretacji treści przez model, dopiero po uzgodnieniu możliwości serwera i zgody na odpowiedni zakres udostępnić najwyżej niezbędny wycinek, np. jedno ustawienie lub ograniczoną listę opisów. Tymczasowe identyfikatory wygasają z zadaniem. Nie wysyłać stałych identyfikatorów, tabeli relacji ani profilu w polu historii, zapytaniu o stan czy instrukcji systemowej. Stary serwer ma nie otrzymać tych danych nawet w pierwszym żądaniu. W trybie lokalnym nie przekazywać także pochodnych zmieniających ranking ani treści wyników do zdalnego TTS.
5. Używać każdej pozycji jako danych. Tuż przed użyciem sprawdzić, czy wersja, zakres zgody i źródło pozostają ważne. Osobna kontrola obowiązuje przed odtworzeniem i przed wykonaniem. Wskazówka nie stanowi dowodu, uprawnienia ani potwierdzenia.

Pierwsza wersja obejmuje semantykę dla opisanych typów i relacji. Nie obiecuje pełnej równoważności dowolnych parafraz. Przy zwykłej rozmowie dostawca STT może znać dźwięk, a model słowa przekazane przez użytkownika. Lokalność bazy nie cofa tej transmisji. Oddzielny dostęp do prywatnej pamięci musi być możliwy **przed** rozpoczęciem dyktowania. Wymaga zamknięcia toru chmurowego, sygnału gotowości oraz lokalnej obsługi głosowej lub dostępnych systemowo kontrolek i klawiatury. Brak dostępnego lokalnego rozpoznawania powinien skutkować jawną informacją i drogą alternatywną, bez przełączenia do chmury. Pełne dyktowanie offline trzeba dopiero zweryfikować.

## Ochrona i obsługa przez użytkownika

- Osobny klucz pamięci w [Android Keystore](https://developer.android.com/privacy-and-security/keystore), niezależny od klucza parowania. Użyć standardowego uwierzytelnionego szyfrowania. Wrażliwe dane także w indeksie, dziennikach transakcji i plikach tymczasowych mają być chronione. Nie zapisywać jawnej zawartości w diagnostyce, nazwach plików lub powiadomieniach.
- Magazyn w prywatnym katalogu wyłączonym z kopii. Zachować [reguły aplikacji](../../../app/src/main/res/xml/data_extraction_rules.xml) i sprawdzić objęcie bazy, dzienników i przenosin na urządzenie. Samo ustawienie manifestu nie wystarcza do zagwarantowania wyłączenia transferu u każdego producenta. [Kopie Androida](https://developer.android.com/identity/data/autobackup) · [Manifest](https://developer.android.com/guide/topics/manifest/application-element#allowbackup).
- Przed pierwszym odblokowaniem po restarcie magazyn pozostaje niedostępny. Późniejsze zablokowanie wymaga również kontroli w aplikacji, zatrzymania odczytu i usunięcia odszyfrowanych danych roboczych. [Direct Boot](https://developer.android.com/privacy-and-security/direct-boot). Zmiana zegara lub niepewny termin nie mogą przedłużać ważności dowodów. Po restarcie nie porównywać starych czasów monotonicznych z nowymi.
- Dostępny bez wzroku panel zawiera stan zapisu i użycia, przegląd według rodzaju i aplikacji, źródło, datę, zakres, poprawkę, usunięcie, wyłączenie, rozmowę bez pamięci i wyczyszczenie całości. Krótkie komunikaty po polsku, stały STOP, odsłuch, powtórzenie i anulowanie. Pytanie o powód wyboru wyjaśnia źródło wskazówki. Osobny tryb prywatny jest dostępny bez konta w chmurze. Bez automatycznego nasłuchiwania.
- Wyłączenie zatrzymuje zapis i odczyt danych przy zachowaniu możliwości ich usunięcia. Cofnięcie zgody na chmurę zatrzymuje dalsze wysyłanie do odbiorcy. Odłączenie lub ponowne sparowanie wygasza udostępnienia, również przy tym samym dostawcy. Nie kasuje po cichu lokalnej pamięci. Przy zmianie właściciela blokować ponowne przypisanie do czasu świadomej decyzji.
- Poprawienie lub skasowanie wpisu unieważnia poprzednią rewizję, pochodne, powiązania, indeks, aktywne odwołania, zakładki, kolejkę audio i wyniki w drodze. Kluczem zakładki jest odwołanie z wersją, bez gotowej treści do ponownego odtworzenia. Nie przechowywać historii skasowanych treści. Po potwierdzeniu usunięcia całości zniszczyć klucz pamięci i lokalne kopie, pozostawić klucz parowania i niezależne rozliczenia. Nie obiecywać usunięcia danych wcześniej przekazanych dostawcom. Utrata jedynego klucza oznacza brak możliwości odzyskania lokalnych wpisów. Kopia eksportowa wymaga odrębnej decyzji.

## Poznawanie aplikacji i ponowne użycie doświadczeń

Punktem zapisu jest sprawdzony efekt podcelu w aktywnym zadaniu. Poza sesją Mila nie obserwuje telefonu. Drugi tryb, poznawanie aplikacji na wyraźne polecenie, ma ograniczony zakres bez zapisu, potwierdzania dialogów, wpisywania tekstu i otwierania nieznanych obszarów ryzyka. STOP przerywa oba tryby. Nie ma nauki z ekranów logowania, zablokowanych widoków, kodów, wrażliwych formularzy ani niejednoznacznych źródeł.

Dla dozwolonej aplikacji zapamiętywać tylko lokalny zakres profilu, pakiet, podpis, wersję, schemat, bezpieczne role i relacje elementów, typ ruchu, warunek początkowy, oczekiwany efekt oraz zbiorcze potwierdzenia. Unikać tekstów, skrótów treści prywatnych, współrzędnych, obrazów i numerów pozycji. Jeśli same role nie odróżniają kontrolek, nie proponować ruchu z pamięci. Model może ponownie przeanalizować aktualną, dozwoloną obserwację. Zmiana podpisu lub profilu odcina wiedzę. Zmiana wersji lub istotna zmiana układu wstrzymuje podpowiedzi do nowej weryfikacji.

Udana droga to seria samodzielnie sprawdzalnych przejść. Przy każdym ruchu ponownie zbudować aktualną ofertę, sprawdzić okno, uprawnienia i STOP. Po przejściu sprawdzić efekt. Pamięć może zmienić kolejność dozwolonych propozycji w zakresie ujawnionej zgody. Nie może tworzyć nowych gestów ani omijać zasad. Procedura opisuje cel, warunki i kryterium osiągnięcia poszczególnych podcelów. Kontroler nie odtwarza dawnej listy dotknięć. Brak zmiany drzewa nie przesądza o porażce, a nowe drzewo nie dowodzi sukcesu.

W ARTEMIS z używanej rewizji `351ca842` warto adaptować [zależny od roli dobór kontekstu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/memory/context_policy.py#L73-L116), [oddzielenie obserwacji i werdyktu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/memory/transcript.py#L606-L640) i [wersjonowanie po późnym wyniku weryfikacji](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/memory/chunking.py#L1023-L1038). Po skasowaniu rekordu spóźniona ocena nie może go wskrzesić. Nie przenosić automatycznego archiwum, pełnej historii, treści obrazów ani dodatkowych wywołań modelu w tle. Zachować [wcześniejsze adaptacje](../../Artemis063.md).

## Ciągłość zadań i granice serwera

Rozdzielić powrót do informacji o sprawie i prawo do dalszego wykonania. Lokalny zapis obejmuje zatwierdzony krótki opis celu lub odwołanie, zależności, identyfikatory podcelów, statusy, wersje źródeł i czas. Nie zawiera surowej komendy, ekranów, pomiarów, haseł, odpowiedzi na pytanie o zgodę, dawnego uchwytu kontrolera ani gotowego działania do wysłania.

| Stan przed przerwaniem | Po powrocie na polecenie użytkownika |
| --- | --- |
| Czynność nie rozpoczęła się | Po ponownym sprawdzeniu warunków można wybrać aktualny sposób wykonania. |
| Osiągnięcie było potwierdzone | Odróżnić fakt historyczny od obecnego stanu. Potrzebne odczyty odświeżyć. Nie powtarzać osiągniętego skutku. |
| Wysłanie możliwe, brak potwierdzenia | Najpierw niezależnie sprawdzić skutek. Bez rozstrzygnięcia pozostawić stan niepewny. Nie wysyłać ponownie. |
| Oczekiwanie na zgodę lub doprecyzowanie | Stare oczekiwanie wygasa. Nowe pytanie tylko w aktualnym zakresie i budżecie. |
| STOP lub cofnięcie zgody | Nie wznawiać starego wykonania. Nowe zadanie wymaga nowej prośby. |

W przyszłych operacjach o skutku zewnętrznym potrzebny jest minimalny zapis zamiaru tuż przed wysłaniem i osobny zapis potwierdzonego wyniku. Nie wolno deklarować gwarancji dokładnie jednego wykonania, jeśli aplikacja zewnętrzna nie zapewnia rozpoznawania powtórzeń lub weryfikacji. Jeśli nie da się zachować minimalnego stanu zgodnie z polityką pamięci, nie udostępniać wznowienia takiej operacji.

Przyjęcie kontynuacji wymaga jawnego polecenia, odblokowania profilu, sprawdzenia wersji i uprawnień, świeżej obserwacji oraz zgodnego serwera. Serwer powinien atomowo przyjąć kolejną sekwencję tego samego aktywnego zadania, sprawdzić powiązanie z urządzeniem, celem i ofertą, zachować użyte próby, termin, koszty, rezerwacje i limit kroków. Przy nierozliczonej operacji zatrzymać wykonanie. [Licznik 0.7.1](../../../backend42/ledger.mjs#L141) usuwa wygasłe zadania. Ponowne użycie identyfikatora z numerem zero nie jest wznowieniem. Po terminie użytkownik może świadomie rozpocząć nową prośbę obejmującą pozostałą część sprawy. Nigdy nie tworzyć nowych budżetów automatycznie. Jeśli stary serwer nie obsługuje odpowiedniego uzgodnienia, pozostać przy lokalnym przeglądzie zapisanej sprawy.

## Dług techniczny i decyzje 0.7.1

| ID | Ograniczenie i wpływ | Postępowanie i warunek zamknięcia |
| --- | --- | --- |
| D1 | `Flow71` pozwala na zależne pomiary i obliczenia. Nie nadaje się do przesyłania dowolnego tekstu między narzędziami. Nie blokuje magazynu. | W 0.8.1 dodać w obecnym rejestrze ograniczone wyszukiwanie i rozwiązywanie odwołań. Pamięć nie jest wejściem arytmetycznym ani zgodą. Pełne łączenie zapisów i integracji rozpatrzyć przy 0.10.x. |
| D2 | `Evidence71` potrafi ocenić otrzymane dane. Brakuje doboru kandydatów i sprawdzenia najnowszej wersji w magazynie. Blokuje semantyczne korzystanie z pamięci. | Uzupełnić w 0.8.0–0.8.1. Po skasowaniu lub zmianie wpisu stara odpowiedź nie może wejść do kontekstu. Zewnętrzne źródła wiedzy, dokumenty i MCP pozostają długiem dla etapu integracji. |
| D3 | [Flow71](../../../app/src/main/java/pl/accessos/Flow71.kt#L34) obejmuje do sześciu operacji. [Planner61](../../../app/src/main/java/pl/accessos/Planner61.kt#L27) ma osobne podcele, [Scope61](../../../app/src/main/java/pl/accessos/Scope61.kt#L14) oddzielne ograniczenia ruchów i czasu. Jedno [dopytanie](../../../app/src/main/java/pl/accessos/Topics71.kt#L8) może nie wystarczyć przy wielu aliasach. | Pozostawić limity. Najpierw wykorzystać kontekst, jedno pytanie z wyborem lub lokalny dostępny selektor. Gdy nadal brakuje rozstrzygnięcia, przerwać. Dłuższe zadania projektować jako etapy wspólnego budżetu. Drugie pytanie dopiero gdy ujawni się konkretny problem i serwer obsłuży wspólny licznik. Decyzja przed 0.8.3. |
| D4 | Ostatnia potwierdzona przez właściciela chmura 0.6.1. Lokalny kod 0.6.1 nie obsługuje uzgodnień 70/71. Bieżącej rewizji online nie sprawdzano. To blokada działania nowych funkcji z chmurą, przy zachowanej możliwości pracy lokalnej. | W 0.8.0 przygotować lokalnie zgodny wstecz kontrakt. Przed wysyłką danych pamięci uzgodnić wersję, odbiorcę, dopuszczalne kategorie i zgodę. Przed odbiorem online osobno zatwierdzić i zweryfikować wdrożenie etapowe, zachowując możliwość powrotu do wcześniejszej rewizji i stan rozliczeń. Brak uzgodnienia pozostawia funkcje lokalne. |

## Proponowana kolejność i minimalny odbiór

| Wersja | Główny rezultat | Niezbędne kryterium weryfikacji po akceptacji |
| --- | --- | --- |
| 0.8.0 · Kontrola pamięci | Magazyn, ochrona i usuwanie, panel dostępności, jedna użyteczna preferencja, tryb bez pamięci. Kontrakt wersji i prywatności. | Po ponownym uruchomieniu zatwierdzony wpis jest lokalnie dostępny. Po zmianie, usunięciu lub STOP stary wynik nie wraca. Starszy profil nie dostaje nowych informacji. |
| 0.8.1 · Obiekty i znaczenie | Osoby, urządzenia, miejsca, aliasy, relacje, selektywne przypominanie, korekty oraz głosowe zarządzanie. | Właściwy obiekt można odnaleźć przez powiązanie. Dwa podobne obiekty nie prowadzą do samodzielnego wykonania ryzykownej czynności. Sprawdzenie z adapterem ocenia kontrakt. Trafność językowa czeka na odbiór. |
| 0.8.2 · Poznawanie aplikacji | Wskazówki z potwierdzonych przejść, ocena nieudanych strategii, pierwszy ekran i zmieniony układ. | Ranking nie może dodać czynności. Odmienny profil, wersja, podpis, niejednoznaczność i brak zgody blokują użycie zapisu. Brak wpływu na treść żądania starego profilu. |
| 0.8.3 · Procedury i ciągłość | Zależności podcelów, ograniczona eksploracja na polecenie, lokalne zapisanie sprawy i bezpieczne ponowne ustalenie stanu. | Po utracie procesu nie wraca zgoda i nie powtarza się operacja o niepewnym skutku. Brak nowego budżetu pod pozorem wznowienia. Pełny odbiór po restarcie i mową wymaga urządzenia oraz zgodnego serwera. |

Priorytetem jest możliwość cofnięcia skutków zapamiętywania i zachowanie samodzielności użytkownika. Nie ruszać 0.7.x. Bez treningu własnego modelu, nowych integracji, automatycznego monitorowania, wyboru modeli, benchmarków i migracji chmury w ramach samego zatwierdzenia zakresu.

## Podstawa oceny

Statyczna analiza kodu punktów `control071` i `control061`, istniejących raportów, wybranych źródeł ARTEMIS i dokumentacji Androida. Trzy odrębne przeglądy dotyczyły uczenia aplikacji, kontynuacji i rozliczeń oraz prywatności i głosu. Nie uruchamiano kompilacji, urządzeń, testów, API modeli ani środowiska produkcyjnego. Ostateczna decyzja właściciela dotyczy zakresu i domyślnych ustawień prywatności.

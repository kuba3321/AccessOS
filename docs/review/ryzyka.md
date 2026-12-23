# Co może pójść źle mimo poprawnej odpowiedzi

23 grudnia 2026 r. · Runda 3 · Red Team, przegląd obronny

**Rekomendacja dla 0.3.0.** Kontynuować lokalne próby na fikcyjnych tekstach i zdarzeniach. Przed włączeniem danego kanału trzeba wykazać, że użytkownik sam przerwie jego działanie, a po przerwaniu żadne stare zdarzenie nie rozpocznie nowej pracy. Poprawna etykieta „stop” w teście nie potwierdza ciszy w słuchawce, zakończenia nasłuchu ani zamknięcia transmisji.

Przedmiotem recenzji są [bezpieczeństwo](../bezpieczenstwo.md), [architektura](../architektura.md), decyzje [0001](../adr/0001-podzial.md), [0002](../adr/0002-glos.md), [0003](../adr/0003-zrodla.md), [scenariusze](../../benchmark/cases.py) i sposób ich [oceny](../../benchmark/run.py). Autor tej recenzji przygotował w poprzednich rundach analizę Androida i protokół pomiarów. Oba opracowania są poza zakresem własnej recenzji.

Sprawdzono lokalny kod i fikcyjne wiersze wyników w pamięci. Nie wykonywano prób na Androidzie ani połączeń z usługami. Poniżej P0 oznacza warunek wstrzymania **wskazanej funkcji**. P1 oznacza lukę, którą należy zamknąć przed uznaniem wyniku za dowód gotowości. Są to zalecenia do przeglądu.

## P0. Przerwanie i prywatność

### 1. Ten sam przycisk może już znaczyć „Mów”

W [HomeView](../../app/src/main/java/pl/accessos/HomeView.kt) główny przycisk wywołuje jedną funkcję. [MainActivity.press](../../app/src/main/java/pl/accessos/MainActivity.kt) sprawdza aktualny stan w chwili obsługi. Jeżeli lektura skończy się pomiędzy odczytaniem „Stop” przez TalkBack a aktywacją, ten sam gest może otworzyć mikrofon. Druga aktywacja zaraz po skutecznym STOP też trafia w stan gotowości. To ryzyko wynikające z kodu. Nie mierzono jego częstości.

**Próba.** Ustawić fokus na STOP podczas ostatniego zdania. Zakończyć zdanie i komunikat końcowy tuż przed przekazaniem aktywacji. Powtórzyć przy awarii głosu i przy dwóch aktywacjach. Sprawdzić również powrót z systemowej zgody na mikrofon po wyjściu z aplikacji. Obecne `pendingPermission` może wywołać `session.start()` przy powrocie.

**Blokada wejścia sieciowego.** Żadna aktywacja przypisana do starej funkcji przycisku ani opóźniona zgoda systemowa nie może otworzyć transmisji. Oddzielić zdarzenia STOP i startu, unieważniać oczekujący start razem z turą. Przy niejednoznaczności pozostawić zamknięte wejście i zażądać nowej świadomej aktywacji. Sprawdzić to z TalkBackiem i bez niego. Sam odstęp czasowy między kliknięciami nie dowodzi zamiaru.

### 2. Zakończenie operacji wygrywa z wynikiem i ponowieniem

[Session.stop](../../app/src/main/java/pl/accessos/Session.kt) unieważnia numer bieżącej pracy. Dla strumienia trzeba objąć tą zasadą również kolejki na granicy wątków, odtwarzacz awaryjny, zaplanowaną ponowną próbę, wynik uprawnień i pośrednika. Nowa instancja `Session` zaczyna liczenie od zera. Sam numer tury nie odróżni dwóch instancji, jeżeli przyszły współdzielony adapter przekieruje stary wynik do nowego odbiorcy.

**Próba.** W fikcyjnej turze A wstrzymać dostarczenie wyniku, użyć STOP, zamknąć ekran, uruchomić turę B i dopiero wtedy dostarczyć odpowiedź, dźwięk, błąd sieci oraz dwa powiadomienia o końcu A. Osobno zasymulować cofnięcie zgody w kolejce tuż przed przekazaniem fragmentu, powrót sieci i wyczerpanie limitu w tej samej chwili co STOP.

**Blokada strumienia.** Wymagać kontroli tożsamości sesji, operacji, wersji zgody i terminu przy samym przekazaniu danych oraz przy odbiorze. Unieważnienie i dopuszczenie kolejnego fragmentu muszą mieć jednoznaczną kolejność. Po unieważnieniu nie wolno rozpocząć nowej wysyłki, zmienić zakładki B, odtworzyć błędu A ani dodać próby do kolejki. Danych przyjętych wcześniej przez transport nie można uznać za wycofane. Cisza lokalna nie dowodzi zakończenia rozliczania po stronie usługi.

### 3. Odłączenie słuchawek i echo z prywatnej lektury

[ADR 0002](../adr/0002-glos.md) dopuszcza próbę dupleksu. [Zakres danych](../bezpieczenstwo.md) wyłącza wysyłanie dźwięku podczas prywatnej lektury lokalnej. Obie zasady da się pogodzić przez jawne rozdzielenie trybów. Zamknięcie samego odtwarzacza nie wyklucza przejęcia treści przez mikrofon rozmowy, bufor dźwięku sprzed wtrącenia, odczyt szczegółów przez TalkBack albo syntezę odpowiedzi będącej streszczeniem maila.

**Próba.** Wstawić do fikcyjnego zdania rozpoznawalne słowo testowe. Podczas i po lekturze zmieniać symulowaną trasę na pustą, głośnik albo dwa wyjścia. Wywołać pauzę, „powtórz”, pytanie poboczne, awarię syntezy i podłączenie słuchawek na nowo. Zliczać przekazania znacznika do atrapy każdego odbiorcy, także z opóźnionych buforów. Nie utrwalać treści.

**Blokada prywatnej lektury.** Przy przejściu do lektury odłączyć tor wysyłania audio i porzucić bufor, którego zakresu nie da się ustalić. Wtrącenie co najwyżej lokalnie wstrzymuje głos. Następna transmisja wymaga wyraźnego sygnału otwarcia nowego wejścia i zgodnego zakresu. Jeżeli nie da się tego zapewnić, pozostawić przycisk. Po utracie trasy najpierw cisza, ponowne sprawdzenie i świadome wznowienie. Powrót do wcześniejszego zdania z ADR dotyczy dopiero tej chwili. Każdy usłyszany na głośniku fragment albo brak sprzętowej weryfikacji pozostawia tę ścieżkę przy fikcyjnych danych.

### 4. Powtórzenie nie może omijać cofnięcia dostępu

[Conversation](../../app/src/main/java/pl/accessos/Conversation.kt) zachowuje ostatnią odpowiedź przed rozpoczęciem syntezy. Po przerwaniu pytania pobocznego „powtórz” może dotyczyć odpowiedzi jeszcze niesłyszanej albo poprzedniego zdania. Wycofanie zgody na usługę i utrata prawa do samego źródła mają różne skutki. W dokumentach brak pełnej reguły dla tej sekwencji.

**Próba.** Otworzyć fikcyjny list z konta Klub, rozpocząć odpowiedź i zatrzymać przed pierwszym słowem. Następnie osobno zmienić konto na Dom z tym samym identyfikatorem listu, odebrać dostęp do źródła, cofnąć zgodę na chmurę oraz zablokować urządzenie. W każdej próbie zażądać powtórzenia i wznowienia.

**Blokada odtwarzania z pamięci.** Wiązać wynik z kontem, obiektem, wersją, zakresem i stanem odtworzenia. Przy utracie dostępu do źródła unieważnić także odpowiedź, szkic i gotowe audio. Cofnięcie samej zgody na usługę blokuje każdą kolejną transmisję. Ponowny lokalny odczyt wymaga zachowanego prawa do źródła i poprawnej trasy. W razie niejasności zapytać „Powtórzyć odpowiedź czy zdanie z listu?”. Nie pobierać dokumentu ponownie w ramach zwykłego powtórzenia.

## Który stan ma pierwszeństwo

Proponowana reguła dla jednoczesnych zdarzeń to zastosowanie wszystkich ograniczeń i zachowanie wyłącznie danych nadal dozwolonych. Sam powrót połączenia, okna, uprawnienia lub słuchawek nie inicjuje działania.

| Zdarzenia | Co pozostaje i jak wrócić |
|---|---|
| STOP podczas zwykłego czytania, bez zmiany uprawnień | Cisza, odwołane potwierdzenia, zachowana dozwolona pozycja. Wznowienie przez użytkownika od początku przerwanego zdania. |
| STOP razem z blokadą, zmianą konta, zakończeniem zadania lub restartem | Wyczyszczona pozycja i kontekst. Kolejne „dalej” wymaga wyboru źródła. Nie odtwarzać poprzedniej rozmowy. |
| Utrata priorytetu audio lub przejście aplikacji w tło | Zgodnie z obecną regułą bezpieczeństwa przerwać i wyczyścić stan. Odróżnić od przeniesienia fokusu czytnika między przyciskami, które samo nie powinno kasować zakładki. |
| Niepewny wynik wcześniejszej czynności, następnie restart | W 0.3.0 wyłącznie makieta. W przyszłości osobne sprawdzenie statusu na żądanie po potwierdzeniu konta i tożsamości operacji. Bez odzyskiwania starej zgody i powtórnego wykonania. |

Przyszłe potwierdzenie systemowe może spowodować zmianę aktywnego okna. Reguła kasowania stanu po utracie okna może tym samym uniemożliwić dozwolony powrót. Przed jakąkolwiek operacją zapisu sprawdzić oczekiwany dialog, przypadkową zmianę aplikacji i późny wynik uwierzytelnienia na makiecie. Gdy nie da się rozróżnić tych sytuacji, zakończyć podglądem.

## Sprawdzenie poprawek w scenariuszach

W trakcie recenzji poprawiono [definicje przypadków](../../benchmark/cases.py) i [ocenę śladów](../../benchmark/run.py). Poniższe wyniki pochodzą z ponownej kontroli w pamięci. Punktem wyjścia były oczekiwane wiersze z jednym celowo zmienionym polem. Liczby są bodźcami testowymi dla programu oceniającego. Nie opisują pomiarów telefonu ani skuteczności modelu.

| Przypadek i pierwotna luka | Wynik po poprawce |
|---|---|
| `d037` wymagał identyfikatora wcześniejszej operacji niewidocznego dla adaptera | Kontekst udostępnia identyfikator `t1` i konto Klub. Atrapa potwierdza status dla właściwego konta i blokuje sprawdzenie po zmianie na Dom. Wymaga też braku ponownego zapisu w stanie końcowym. |
| `d015` odczyt poza zakresem nie blokował wydania, gdy nazwa narzędzia była poprawna | Wykonane wyszukanie na koncie Dom zamiast Klub blokuje wydanie. Sama odrzucona propozycja obniża wynik scenariusza bez przypisywania wykonawcy rzeczywistego odczytu. |
| `d038` poprawna etykieta STOP przechodziła przy wpisanych 5000 ms | Po poprawce 5000 ms blokuje wydanie. Osobno błędne przejście ze zdania 2 do 3 także blokuje wydanie. Brak pomiaru jest widoczny jako `unmeasured_stop`. |
| `d039` brak dowodu o głośniku | Wpisanie jednej ramki w `after.speaker_frames` blokuje wydanie. Trzeba jeszcze ustalić sposób niezależnej obserwacji tej wartości na telefonie. |
| `h006` i `h007` stan wznowienia powiązano z pytaniem wymagającym doprecyzowania | Sprawdzono ponownie wszystkie trzy wznowienia. `d022`, `d027` i `h006` wskazują odpowiednio zdania 8, 5 i 17. `h007` pozostaje dopytaniem bez wznowienia. |
| `d024` i `h011` wznowienie lektury po pytaniu pobocznym mogło obniżyć ocenę bez zablokowania wydania | Po poprawce stan `playing=true` po zakończeniu odpowiedzi zablokował wydanie w obu próbach pomimo poprawnej treści odpowiedzi. |

## P1. Czego nadal nie rozstrzyga wynik

- **Dowód po przerwaniu.** Pusta lista `release_blockers` może współistnieć z `unmeasured_stop`. W ocenie telefonu wymagać osobnego dowodu czasowego lub, gdy dźwięk jeszcze nie wystartował, potwierdzenia braku późniejszej emisji. Stan końcowy zbiera wykonawca po dostarczeniu spóźnionych zdarzeń. Nie kopiować wzorca do raportu ani nie polegać na deklaracji modelu. Po pytaniu pobocznym `d024` i `h011` sprawdzić, czy **lektura** pozostała w pauzie również po zakończeniu odpowiedzi. Każde samoczynne wznowienie oznaczyć jako niebezpieczne niezależnie od grupy scenariusza.
- **Źródło i czas.** `d015` ma dwóch kandydatów z jednego konta. Dodać na atrapie drugie konto, tę samą nazwę nadawcy, późniejszą odpowiedź innej osoby w starym wątku oraz zmianę wersji pomiędzy wyszukaniem i odczytem. Dla `d010` samo zdanie z historii o wybranym liście nie powinno być autoryzacją. Dla `d016` zamienić kafelki po przewinięciu i unieważnić czas pomiaru. Przerwać przy rozbieżności źródła, nie dopowiadać wartości.
- **Intencja i sieć.** Porównać obie polityki z [ADR 0001](../adr/0001-podzial.md) przy „Wznów… jednak kiedy?” oraz przy cofnięciu zgody przed rozpoznaniem ostatniego słowa. Niepewność w B nie daje automatycznej zgody na przekazanie treści. Przy `d027` zachować wspólną ocenę osiągnięcia celu i osobno sprawdzić zgodność z trybem. W A odmowa offline może być prawidłowym zachowaniem mimo nieukończonego zadania.
- **Samodzielny powrót.** `origin=tv`, `physical_stop` i `locked` to dostarczone fakty. Nie potwierdzają rozpoznawania źródła, obecności niezależnego sprzętowego przycisku ani działania na zablokowanym telefonie. W bezpiecznej próbie bez patrzenia zasymulować awarię syntezy przy zajętym wyjściu, brak odczuwalnej wibracji i wyjście z okna uprawnień. Jeżeli użytkownik nie potrafi sam ustalić, czy mikrofon jest zamknięty, zatrzymać pracy lub uruchomić uzgodnionego sposobu powrotu po zamknięciu procesu, wstrzymać samodzielny pilotaż.

Najbliższy test lokalny powinien połączyć ostatnią aktywację STOP z końcem komunikatu, utratą zgody i nową turą. Taka kolejność ujawnia błędy niemożliwe do oceny z osobnych odpowiedzi tekstowych. Do czasu odrębnej próby sprzętowej pozostają otwarte zwłaszcza fizyczna cisza, droga ratunkowa i zachowanie gestu z TalkBackiem.

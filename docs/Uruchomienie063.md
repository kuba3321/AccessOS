# AccessOS 0.6.3 · odbiór odłożony i powrót

W tej iteracji nie instaluj pilota na osobistym urządzeniu. Nie włączaj logowania, uprawnień, mikrofonu ani eksperymentów chmurowych na podstawie dokumentacji. [Stan](../dowody/0.6.3/README.md) dotyczy lokalnej wersji programistycznej.

## Zgodność

Serwer do późniejszego odbioru złożono w katalogu .local/dev63/backend. Zawiera wyłącznie dozwolone pliki backend42, bez danych parowania i kluczy. Kod modelu i liczniki należą do dotychczasowej usługi. Nie wdrażano serwera. Opisane w [ADR 0023](adr/0023-autonomia-063.md) nagłówki są sygnałem obsługi mechanizmu, a nie uprawnieniem. Stary klient nie oferuje nowych operacji. Stary serwer nie włącza ich w nowym APK. Bez nowego serwera pozostaje kontrola ekranów i pól w zakresie poprzedniego protokołu, lokalna maska i pauza. Bez protokołu 62 niedostępne jest też odroczenie podcelu. W razie zmiany rewizji podczas sesji trzeba rozpocząć nową.

## Przyszły krótki odbiór po wznowieniu prób

Przed próbami potwierdzić urządzenie bez kont, zakres zgód, koszty, izolację mikrofonu i właściwą rewizję obsługującą ruch. Właściciel uruchamia dotychczasowe [parowanie pilota](Uruchomienie061.md). Nie utrwalać kodu. Nie ma potrzeby prowadzenia rankingu modeli.

1. W dozwolonej aplikacji offline sprawdzić wypełnienie dwóch pól, zmianę układu po pierwszym wpisie i niewysłanie formularza. Sprawdzić niejednoznaczny suwak, zmianę obrazu podczas pytania, prosty wykres i odrzucenie obszaru chronionego.
2. Przy realnej aplikacji z internetem sprawdzić brak kanału obrazu, brak edycji i odmowę w WebView. Na widoku z kilkoma drogami sprawdzić powrót do rozgałęzienia, pauzę i świeży odczyt po zmianie aplikacji.
3. Po odrębnej zgodzie na korekty przerwać zapowiedź, wysłuchać propozycji i dopiero potem wznowić. Przerwane pytanie o zgodę nie uprawnia do gestu. Sprawdzić działanie STOP, echa i cofnięcia uprawnień. Głos urządzenia, opóźnienie i niezależność od komputera wymagają fizycznej próby.
4. Na koniec wycofać zgody i wyłączyć testową usługę. Nie włączać TalkBacka do prób bez zlecenia.

## Powrót

- Lokalnie pozostają refs/accessos/base063, refs/accessos/control062 i wydania/AccessOS-0.6.2.apk. Kod odtwarzać w osobnym worktree. Nie resetować katalogu właściciela.
- Po przyszłej instalacji wyłączyć dostęp i sesję. Android może wymagać odinstalowania nowszej wersji przed powrotem do starszej, z utratą lokalnych danych i zgód. Wymagane będzie ponowne parowanie.
- Nie wykonano operacji na aktywnym serwerze. Przed przyszłym wdrożeniem zapisać rewizję rzeczywiście obsługującą ruch. W razie błędu zatrzymać nowe sesje i skierować ruch do tego sprawdzonego wydania. Nie zerować liczników i nie odtwarzać starych, niedokończonych poleceń.
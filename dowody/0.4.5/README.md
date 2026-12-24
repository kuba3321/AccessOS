# AccessOS 0.4.5 · odbiór 24 grudnia 2026

[Oba nagrania z rozdziałami, opisem i ekranami](Mila.html) · [Decyzja o pamięci](../../docs/adr/0015-plany-qwen.md) · [Serwer](../../docs/Cloud045.md) · [Głos](../../docs/Voices045.md) · [Interfejs](../../docs/Design045.md)

**Gotowe do prób lokalnych.** Podpisany pakiet `pl.accessos.pilot` v16 w katalogu wydania nie ma przypiętego adresu usługi. Bez PC działają rozmowa lokalna, STOP i odczyty telefonu. Do rozmowy online na Samsungu trzeba jeszcze wdrożyć backend, przypiąć adres usługi, sparować telefon i sprawdzić go bez komputera. Stan stabilny 0.4.4 zachowano w `refs/accessos/result044` i osobnym APK.

## Nagrania z prawdziwym Qwenem

[Próba 1](Pierwsza.mp4) · [Próba 2](Mila.mp4) · [Odpowiedzi głosowe](Mila.wav) · [Pomiary 1](Pierwsza.txt) · [Pomiary 2](Mila.txt). Multimedia są lokalne. Wejście to sześć polskich tekstów podanych przez test w APK QA. Nagranie zawiera głos Justyny, stan rozmowy i podpisy pytań dodane w warstwie testowej. Android wykonał odczyty. Prawdziwy model przez API wybrał działania. Nie było gestów operatora pomiędzy pytaniami. Test nie mierzy transkrypcji ani pracy głośnika w pokoju.

| Zadanie | Pierwsza próba | Po poprawce | Do głosu po poprawce |
|---|---|---|---:|
| Procent i ładowanie | Oba pola | 100 procent, ładowanie trwa | 1726 ms |
| Model | Odczyt | Android SDK built for x86_64 | 2248 ms |
| Powtórzenie modelu | Model stwierdził, że musi ponowić odczyt | Powtórka z RAM | 2352 ms |
| Powrót do baterii | Dwa wyniki | Pierwszy i teraz po 100 procent | 1768 ms |
| Korekta z dzwonka na multimedia | Multimedia | Tylko multimedia, 5 na 15 | 1759 ms |
| Wycisz wszystko | Odmowa | Odmowa bez zmiany | 1583 ms |

Czas od podania tekstu do sygnału startu odtwarzacza, mediana 1763,5 ms. W plikach tekstowych kolejne liczby oznaczają czas do decyzji, rozpoczęcia mowy i powrotu do nasłuchu w ms. Odsłuchano drugie nagranie. Długie literowanie nazwy emulatora utrudnia słuchanie. Oba pomiary baterii były jednakowe, więc odsłuch nie rozróżnia ich źródeł. Kolejność potwierdzają wywołania funkcji i odrębne testy pamięci ze zmieniającymi się wartościami. Zmiana w opisie funkcji wyjaśniła modelowi, że telefon może powtórzyć wynik bez ponownego pomiaru.

## Rozliczenie całej serii

[50 odpowiedzi, błędów i ocen](Qwen.jsonl) · [Przypadki testowe](../../benchmark/tasks045.json). Pytania zamrożono przed poszczególnymi próbami. Model nie otrzymywał oczekiwań. Podczas rozmów QA bramka dopuszczała wyłącznie ustalone teksty i własną historię. Urządzenie nie wysyłało do modelu wartości, audio ani obrazów. Serwer testowy działał na PC, przyjmował połączenia z pętli lokalnej, następnie kontaktował się z API w Singapurze.

| Seria | Zaliczone | Obserwacja |
|---|---:|---|
| natural | 1/2 | 502 po zmianie tematu. Serię przerwano po dwóch wywołaniach z 12 planowanych. |
| challenge | 9/12 | Trafne dopytanie. Odmowa objaśnienia, utrata odniesienia i 502 przy cytacie. |
| revised | 8/10 | Po zmianie reprezentacji historii. Pomyłka tematu z pomiarem i jeden zbędny odczyt. |
| final | 9/10 | Kolejne pytania. Nieścisłość o alarmach. |
| device | 5/6 | Pierwszy film. |
| regression | 2/4 | Poprawny powrót do tematu. Nadal odmowa wyjaśnienia cytatu i zbyt ogólne powiązanie dzwonka z powiadomieniami. |
| repeat | 6/6 | Drugi film po poprawce. |

Łącznie **40/50** w różnych wersjach, łącznie z powtórkami. Liczył się sens odpowiedzi, komplet i minimalność planu, właściwy czas odczytu, bezpieczna odmowa oraz brak błędu transportu. [Android rozróżnia strumienie dzwonka, alarmów i powiadomień](https://developer.android.com/reference/android/media/AudioManager). Nie przyznano punktów za dwa nieprecyzyjne uogólnienia. Nie jest to prognoza dla kolejnych użytkowników. Mediana czasu obsługi serwera w 50 próbach wyniosła 978,5 ms. Bez P95 przy tej liczebności.

Raporty zużycia objęły wszystkie wywołania, również oba błędy. 76 612 tokenów wejścia i 1501 wyjścia przy stawkach 0,15 i 0,47 USD za milion daje 0,01219727 USD według [cennika International](https://docs.qwencloud.com/models/qwen3-8-flash). Konto i faktura mogą uwzględniać inne rozliczenie. Zakres International ustawiono w programie, regionu obliczeń nie potwierdzono w panelu. Limit tej serii wyczerpany. Płatne uruchamianie wyłączone w trzech narzędziach.

## Niezależne próby Androida

- Emulator AccessOS_API36, 5574, Android 16, brak kont, rzeczywisty mikrofon PC wyłączony. [Nagranie lokalne](Lokalnie.wav) i [wynik](turn45.txt) obejmują dwa nagrane pytania w jednej sesji podpisanego pilota oraz powrót po STOP. Odsłuchano wyłączone Wi-Fi i 19.40 na granicy zmiany minuty.
- [Mobilna regresja z atrapą](mobile45.txt) obejmuje sześć tur, przerwanie przez Vosk z pliku PCM, opóźnienie, pauzę, urwane połączenie, anulowanie, brak HTTP offline i magazyn kodu. Pierwsze uruchomienia wykryły błędy w scenariuszu testowym po zmianie etykiety, podczas zapowiedzi startowej i przy przesuwającym się limicie 12 zapytań na minutę. Poprawiono oczekiwanie na przycisk i przeniesiono pełną minutę przerwy poza aktywną rozmowę. Końcowy przebieg przeszedł.
- [40 prób STOP](stop.json) w rzeczywistym panelu QA z opóźnionym transportem testowym. W 20 próbach nasłuchu i pracy bez mowy nie wykryto wyjścia audio. W 10 próbach mowy ostatnie pakiety powyżej progu sygnału wystąpiły 82–138 ms po dotyku, w 10 zapowiedziach 57–125 ms. Czas przybliżony z zegarów AVD i PC, kontrolny czas pełnej wymiany 16–31 ms. Spóźnione zdarzenia po pięciu sekundach nie wznowiły pracy.
- [Start](Start.png), [rozmowa](Rozmowa.png), [odczyty](Telefon.png), [ustawienia](Ustawienia.png) i [głos](Glosy.png). Sprawdzono dotykiem wejścia, powrót, odczyt wyborów i STOP. Chronione okno konfiguracji sprawdzono bez zapisu obrazu. Pięć profili i 15 podglądów zweryfikowano z ElevenLabs i z plikami lokalnymi. W [odtwarzaczu](Glosy.html) można ich posłuchać na komputerze. Na telefonie prywatny APK zawiera 15 próbek. Głosy biblioteki pozostają nieaktywne.
- [Wyniki 15 prób](probki.json) dotyczą finalnego podpisanego APK. [Test](../../tools/Preview045.py) sprawdził sumę SHA-256 pakietu na urządzeniu, zgodność PCM każdej próbki z lokalnym oryginałem, dostępność przycisku, rozpoczęcie odtwarzania i zatrzymanie. Pole `afterStopMs` liczy czas od wydania polecenia przez komputer do ostatniego pakietu powyżej progu, wliczając dostarczenie dotyku. Osobny test 40 przerwań powyżej ma inny początek pomiaru.
- [Odsłuch](Luna.png) i [zapamiętana Luna](Zapamietano.png). Po przerwaniu zapowiedzi Seleny i restarcie procesu pozostał wybór Luny. Po cofnięciu wyboru i kolejnym restarcie nie było zaznaczenia. Próbki odtwarzano we fragmentach, bez pełnej oceny wymowy każdego zdania. W nagraniu z emulatora Justyna mało wyraźnie zapowiada krótkie imię Rea.
- W trybie ograniczenia ruchu i czcionce 160 procent sprawdzono [pion](Pion.png) i [poziom](Poziom.png), [listę głosów w pionie](PionGlosy.png), a także STOP w [pionie](PionLive.png) i [poziomie](PoziomLive.png). Pierwsza zmiana ustawienia nie obróciła obrazu. Po zablokowaniu właściwej orientacji sprawdzono też rozmiary zrzutów i przywrócono ustawienia.
- JVM 367, [Android ART](art.txt) 399, Node 555, Python 9. Lint debug 8 ostrzeżeń, pilot 9, zero błędów. W APK sprawdzono podpis v2, uprawnienia i 421 wpisów pod kątem znanych wzorców sekretów. Brak sprzętowego AEC i redukcji szumów na tym emulatorze. Brak testów fizycznego Samsunga, TalkBacka, rozmowy z prawdziwego mikrofonu i chmurowej syntezy.
- [Pakowanie serwera](../../tools/Package045.mjs) i lokalny odczyt listy wysyłki Google potwierdziły sześć plików. Tryb z zerowymi limitami przyjął kontrolę głosów z poprawnym kodem, zwrócił 401 bez kodu i zablokował rozmowę oraz syntezę. Bez budowy obrazu w chmurze, wdrożenia i publikacji w GitHubie.

Nagrania z API poprzedzają ostatnie zabezpieczenia odmowy dla niedozwolonej zmiany głosu lub zakończenia sesji, wymogu nowego zakresu zgody i utwardzenia narzędzi testowych. Zintegrowane zachowanie po tych zmianach sprawdzono lokalnie. Płatnej próby nie ponawiano.

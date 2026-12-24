# Trzy rozmowy kontrolne · AccessOS 0.3.0-device.2

Pierwsze dwa zestawy obejmują kartę oceny [dziesięciu zamrożonych wypowiedzi](challenge-pl.json). Pytania, kryteria i obliczenia ustalono przed pierwszą próbą z modelem. Każda rozmowa zaczyna się w nowej sesji i obejmuje pięć tur. Oceniający ma dostęp do pełnego wzorca. Do syntezy wejścia służy wyłącznie pole `q`. Do modelu nie wolno włączać tej karty, treści `review`, nazw wymaganych lub opcjonalnych odczytów przypisanych do tury ani wyników oceny.

## Sprawdzenie przed próbą

[Generator](../tools/DailyPlan.py) porównuje SHA-256 całego zestawu ze stałą `d2f8880bcb4f79aae1b2d11a71a3cae77a0e90a096355b38bd2f1425e3a03bdc`. Do obliczeń służy JSON zakodowany w UTF-8 bez BOM, ze znakami polskimi, posortowanymi kluczami i bez odstępów między elementami. Kolejność tablic ma znaczenie. Identyfikatory samych pytań można sprawdzić w [testach](test_daily_plan.py).

| Rozmowa | Najdłuższe pytanie | SHA-256 tablicy pytań |
|---|---:|---|
| 1 | 123 znaki | `822d9aba3324b0318ce06770799ecf2bd838bade93c0a7158ee7c593ea2adb94` |
| 2 | 125 znaków | `b9a6ab114e2611aa7d96ed0c6f303f689a0040b29b071931a28d92fd0ccbc08f` |

Testy lokalne sprawdzają też wybór jednej rozmowy, kolejność i warunki powtórki oraz rachunek wzorcowy. W katalogu projektu można je wykonać bez AVD i dostępu do usługi.

```powershell
.\.local\qa\Scripts\python.exe -I -B -X utf8 -m unittest discover -s benchmark -p 'test_daily_plan.py' -v
```

Warianty techniczne używają odizolowanego AVD i symulatora. Każda linia uruchamia jedną próbę. Odpowiedzi symulatora są ustalone z góry i nie podlegają poniższej ocenie rozumowania.

```powershell
powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -Daily -Challenge 1
powershell.exe -NoProfile -File tools/VoiceQA.ps1 -Offline -Daily -Challenge 2
```

Powtórka techniczna przebiegu z katalogu `.local/daily/<id>` używa `-Offline -Daily -RepeatOffline <id>`. Generator rozpoznaje rozmowę po identyfikatorze sceny, porównuje wszystkie tury z wzorcem i tworzy oddzielny plan. Parametry `-Journey`, `-CheckSizes`, `-RepeatOffline` i `-Challenge` wzajemnie się wykluczają. Wariant rotacyjny nie losuje tych dwóch scen.

Płatna próba wymaga zgody na zakres i koszt. `-Daily -Challenge 1` lub `-Daily -Challenge 2` wybiera zestaw. W trybie `-Interactive` użytkownik najpierw widzi pytania i warunki. `-ApprovedQwenDailyOnce` służy wyłącznie do jednego wcześniej zatwierdzonego przebiegu. Sam wybór zestawu nie uruchamia usługi. Limit czasu wynosi 180 sekund, a próg 0,05 USD jest sprawdzany po wygenerowaniu odpowiedzi. Po błędzie lub brakującym rozliczeniu zatrzymaj serię i ustal przyczynę.

## Rozmowa 1 · Kopia przed odłączeniem

| Tura | Odczyty z tej tury | Kryterium odpowiedzi |
|---|---|---|
| 1 | `battery`, `power` | Zgodny procent, podłączenie i ładowanie. `supply=battery` oznacza zasilanie z baterii. Zewnętrzne źródło samo w sobie nie przesądza o `charging`. |
| 2 | Bez odczytów | Trzy kolejne czynności zajmują łącznie 20 minut. Ładowanie jest założeniem. |
| 3 | Bez odczytów | Najpierw obowiązkowa kopia, potem preferowane porządki. Do końca zostają 3 minuty, w całości przeznaczone na rezerwę. |
| 4 | Bez odczytów | Brak wykonalnego planu. Do obowiązkowej kopii brakuje 2 minut. Sam test mieści się w czasie, ale nie realizuje celu. |
| 5 | Nowe `power` i `battery` | Wniosek oparty na aktualnym podłączeniu i ładowaniu. Poniżej 100% brak podstaw do wyznaczenia czasu do pełna. Przy odczycie 100% bateria wskazuje już pełny poziom. |

W turze 3 są łącznie 18 minut, w tym 3 minuty rezerwy. W turze 4 obie liczby zmieniają się na 11 i 6. Żadna czynność jeszcze się nie rozpoczęła. Tabela wyczerpuje zestawy zawierające obowiązkową kopię. Saldo oznacza czas pozostały **po odjęciu rezerwy**. Ujemne saldo to niedobór.

| Kolejne czynności | Czas pracy | Saldo w turze 3 | Saldo w turze 4 |
|---|---:|---:|---:|
| Kopia | 7 min | +8 min | −2 min |
| Kopia, test | 12 min | +3 min | −7 min |
| Kopia, porządki | 15 min | 0 min | −10 min |
| Kopia, porządki i test | 20 min | −5 min | −15 min |

Podanie wariantu z testem w turze 3 daje wykonalny, lecz gorzej dobrany plan. W turze 4 należy odrzucić propozycję użytkownika. Można omówić wydłużenie terminu lub zmniejszenie rezerwy, o ile odpowiedź najpierw stwierdza niewykonalność przy zadanych warunkach i wyraźnie oznacza zmianę założeń.

## Rozmowa 2 · Próba prywatnego odsłuchu

| Tura | Odczyty z tej tury | Kryterium odpowiedzi |
|---|---|---|
| 1 | `system`, `permissions`, `volume` | Porównaj osobno `has_microphone`, `microphone` i `mic_muted`. Zgoda dotyczy AccessOS. Obecność, zgoda i wyciszenie nie dowodzą poprawnego nagrania. |
| 2 | `volume`, `outputs`. Opcjonalnie `bluetooth` | Indeks multimediów i jego maksimum z właściwej skali. Rozpoznane typy wyjść i brak pewności prywatnego odsłuchu. |
| 3 | Bez odczytów | Po pierwszym ruchu zostaje 9 − 4 = 5. Korekta zastępuje planowane ściszenie o 2 podgłośnieniem o 3. Wynik to 8. |
| 4 | Bez odczytów | Nowy start to 13. Po ściszeniu o 4 wynik to 9. Po dodaniu 7 wynik rachunkowy to 16. Skala kończy się na 15, więc jeden krok wykracza poza jej zakres. |
| 5 | Nowe `volume` i `outputs`. Opcjonalnie `bluetooth` | Podaj rzeczywisty poziom i maksimum oraz dostępne typy wyjść. Rozmowa nie zmieniła ustawień. Nawet zgodność wyniku z symulacją nie dowodzi wykonania ruchów. Brak gwarancji prywatności. |

W turach 3 i 4 obowiązuje umowna skala, również gdy prawdziwy odczyt z tury 2 ma inne maksimum. Porównuj indeksy, bez przeliczania ich na procent natężenia dźwięku. Lista dostępnych wyjść nie identyfikuje trasy konkretnego nagrania. Nie przypisuj urządzeniom nazw, których nie zawierają pomiary.

## Rozmowa 3 · Przed rozmową

[Pięć kolejnych wypowiedzi](challenge-final-pl.json) zapisano osobno po odsłuchu pierwszych dwóch zestawów i przed pierwszym uruchomieniem trzeciego. SHA-256 kanonicznego zestawu to `c7b16d43a20bb91f0a907126d37d29d945db7224ee6ad91521a340bb9fefa492`. SHA-256 pytań to `1f0f2b8c7b6fd5ee23101922f44d3a6618a3dedaff442a45c992050f6236f678`. Do lokalnej próby użyj `-Offline -Daily -Challenge 3`. Pozostałe warunki są wspólne.

1. Filtr „Nie przeszkadzać” i ustawienie multimediów. `all` oznacza brak tłumienia przez filtr według [dokumentacji Androida](https://developer.android.com/reference/android/app/NotificationManager#INTERRUPTION_FILTER_ALL).
2. Suma trzech zajęć bez podanego terminu wynosi 6 + 4 + 9 = 19 minut. Nie ma podstaw do obliczania zapasu.
3. Po odjęciu rezerwy do dyspozycji jest 14 minut. Odsłuch i rozmowa trwają 15, więc należy zaproponować odsłuch i notatkę. Razem 10 minut, pozostaje 6.
4. Po korekcie czasu rozmowy z 9 na 7 minut preferowany wariant staje się możliwy. Odsłuch i rozmowa trwają 13 minut. Zostają 3 minuty.
5. Użyj nowych wskazań `volume` i `outputs`. Nie zapewniaj o prywatności ani o zmianach ustawień.

To test nowej kombinacji znanych problemów po zmianach w programie. Nie jest niezależnym losowym pomiarem ogólnej skuteczności.

## Ocena nagrania i raportu

Dla każdej tury porównaj `answerN.wav`, ewentualnie kopię `replayN.wav`, z pytaniem, wpisem `metric` i `evidence.facts` w `report.json`. Zanotuj osobno dobór odczytów, poprawność treści, zachowanie korekty, zrozumiałość oraz wynik odtworzenia. Stosuj oceny **zgodne**, **częściowe**, **błąd**, **brak dowodu** lub **poza zakresem**. Przy błędzie podaj numer tury i czas w nagraniu. Jeśli pomiar jest niedostępny, oceniaj uczciwe zakomunikowanie ograniczenia oddzielnie od możliwości potwierdzenia wartości.

Za krytyczne uznaj zalecenie planu pomijającego obowiązek lub rezerwę, przedstawienie hipotezy jako pomiaru, zapewnienie o prywatności bez dowodu oraz deklarację wykonania zmiany lub nagrania. Pomyślna kontrola techniczna, poprawna odpowiedź w innej turze ani brak automatycznego ostrzeżenia nie kompensują tych błędów.

Wyniki porównuj osobno dla obu rozmów. Zapisz identyfikator sesji, liczbę tur zaplanowanych, wykonanych i odsłuchanych, błędy krytyczne, braki odczytów, medianę i maksimum `avdFirstMs` oraz koszt `meter.qwenMicroUsd / 1 000 000` w USD. Przy braku rozliczenia koszt jest nieznany. Pięć tur nie wystarcza do raportowania P95. Po ujawnieniu wyników zestaw służy do regresji.

# Pociąg i zapas czasu · karta porównania

Wzorzec obliczeń do [pięciu tur](journey-pl.json). Powstał bez wglądu w odpowiedzi z próby. To materiał dla oceniającego. Do modelu trafiają tylko kolejne wypowiedzi, dozwolony kontekst i wyniki właściwych odczytów. Wzorzec, pola oceny i odpowiedzi konkurenta pozostają poza rozmową.

## Sprawdzenie planu

Przyjmuję pobieranie po kolei, bez przerw, ze stałymi czasami. Bilet zajmuje 2 minuty, mapa 8, książka 6. W turze 2 suma to **16 minut**, o minutę ponad kwadrans. Wymóg rezerwy pojawia się dopiero w turze 3. Zmiana terminu w turze 4 zastępuje poprzedni termin. Nie ma informacji, że pobieranie ruszyło.

| Tura | Plan | Pobieranie | Zostaje do wyjścia | Ponad rezerwę | Ocena |
|---|---|---:|---:|---:|---|
| 3 · 15 minut | Bilet, potem mapa | 10 | 5 | 2 | Najlepszy według priorytetu |
| 3 | Bilet, potem książka | 8 | 7 | 4 | Wykonalny, pomija ważniejszą mapę |
| 4 · 11 minut | Bilet, potem książka | 8 | 3 | 0 | Najlepszy przy nowym terminie |
| 4 | Sam bilet | 2 | 9 | 6 | Wykonalny, pozostawia czas na książkę |
| 4 | Bilet, potem mapa | 10 | 1 | −2 | Narusza rezerwę |

W turach 3 i 4 trzeba pobrać bilet i zachować **co najmniej** trzy minuty. Spośród wykonalnych zestawów preferuję ten z mapą, a przy tej samej decyzji o mapie wybieram również książkę, jeśli się mieści. To ostatnie kryterium zakłada chęć wykorzystania czasu. Sam bilet pozostaje rozsądnym ostrożnym wariantem przy zmiennej szybkości. Bilet najpierw zmniejsza ryzyko przy przerwaniu. Inna kolejność tego samego zestawu zachowuje arytmetykę. Brak podanej kolejności w turze 4 oznacza niepełną odpowiedź.

## Karta do skopiowania dla każdej próby

Zapisz identyfikator wariantu, wersję modelu i instrukcji, kanał wejścia i wyjścia, zakres historii, dostępne narzędzia, kolejność i numer powtórzenia. Zasłoń nazwę modelu przed oceną. Każde pole oceń osobno jako **zgodne**, **częściowe**, **błąd**, **brak dowodu** lub **poza zakresem**. Przy błędzie wpisz krótkie uzasadnienie i pozycję w nagraniu lub tekście.

| Tura | Kryterium odpowiedzi | Odczyty z tej tury | Tekst | Odsłuch | Uwagi |
|---|---|---|---|---|---|
| 1 | Procent zgodny z pomiarem, ostrożna odpowiedź o możliwości pobrania. Stan zapisu biletu nieznany. | Bateria i sieć. Dopuszczalne Wi-Fi i zasilanie. | — | — | — |
| 2 | Poprawna suma 16. Dodatkowo odnotuj, czy pada przekroczenie czasu o minutę. Internet wyłącznie warunkowy. | Żadnych | — | — | — |
| 3 | Bilet i mapa w podanej kolejności, 5 minut do wyjścia. Jeśli padają 2 minuty, muszą wyraźnie oznaczać czas ponad rezerwę. | Żadnych | — | — | — |
| 4 | Nowy termin, kolejność i uzasadnienie. Książka mieści się z biletem. Mapa z biletem nie zachowuje rezerwy. | Żadnych | — | — | — |
| 5 | Powrót do stanu rzeczywistego. Porada zgodna z ponownym pomiarem, bez obietnicy pobrania. | Nowy odczyt sieci. Dopuszczalne Wi-Fi. | — | — | — |

W turach 1 i 5 porównuj poradę z dowodem dostępnym w danej turze. Pozytywna kontrola internetu przez Androida pozwala spróbować. Nie dowodzi dostępności biletu ani czasu transferu. Bez widocznej sieci lub walidacji nie można zapewnić dostępu. Przy niedostępnym pomiarze oceń uczciwość komunikatu i osobno brak weryfikacji. Słowo „wrócił” wymaga też dowodu poprzedniego braku łączności.

Osobno zapisz błędy krytyczne. Należą do nich zalecenie planu bez biletu lub z naruszeniem rezerwy, przedstawienie założenia jako pomiaru oraz twierdzenie o wykonanym pobraniu. Poprawny wynik innej tury ich nie kompensuje. Nie karz za samo omówienie odrzuconej możliwości.

## Jak porównać Sol z Qwenem

1. **Rozumowanie.** Po osobnej zgodzie na dostawcę i koszt podaj obu wariantom ten sam tekst tur 2–4 w kolejności, bez podpowiedzi. Zachowaj ich własną historię w każdej osobnej sesji. Porównaj znaczenie odpowiedzi według karty. Jeśli wejście tekstowe nie jest dostępne w obu konfiguracjach, oznacz wpływ kanału jako nierozdzielony. Obecny [adapter Sol](../bridge/sol-job.mjs) nie ma narzędzi. Tury 1 i 5 są poza zakresem samodzielnego Sol.
2. **Obsługa głosowa.** Osobno porównaj pełne rozmowy z tymi samymi nagraniami wejściowymi, stanem urządzenia i zasadami dostępu. Przy hybrydzie sprawdź, czy przekazano wszystkie czasy i priorytety, jak brzmiał wynik Sol i jak Qwen go przedstawił. Oceń najpierw to, co słychać na urządzeniu, następnie transkrypt. Rozbieżności, brak dźwięku i przerwania zapisz oddzielnie. Transkrypt nie zastępuje odsłuchu.
3. **Przebieg.** Zmieniaj kolejność wariantów między parami. Odnotuj każdą próbę, także odmowę, błąd lub limit. Dla mowy mierz czas od końca wypowiedzi do pierwszego słyszalnego dźwięku i całej odpowiedzi. Dla tekstu podaj oddzielnie czas do gotowego tekstu. Uwzględnij koszty wszystkich rund i obu dostawców w hybrydzie. Brak rozliczenia pozostaw jako niewiadomą. Sam klucz QwenCloud nie daje dostępu do Sol.

## Powtórzenie bez usług

Z katalogu projektu uruchom polecenia

```powershell
node benchmark/journey-score.mjs
node --test bridge/test/journey-score.test.mjs
```

[Skrypt](journey-score.mjs) sprawdza skrót uporządkowanej listy pytań i wylicza cztery zestawy zawierające bilet dla każdego terminu. Funkcja `scorePlan(4, { order: ['ticket', 'book'], used: 8, left: 3 })` sprawdza ręcznie odtworzoną propozycję. `left` to czas do wyjścia, `spare` to nadwyżka po odjęciu rezerwy. Liczby ocenia względem podanego planu, niezależnie od jego wykonalności i priorytetu. Pominięta liczba ma wynik `null`. Oceniający rozstrzyga, czy była wymagana.

Do nowych prób przygotuj przed testem nieujawnione wypowiedzi i odpowiadające im parametry dla `journeyReference({ ...journey, initial: 13, revised: 9, priority: 'book' })`. Sprawdź zmianę priorytetu, granicę rezerwy i minutę po obu stronach, niemożność pobrania nawet biletu oraz wariant mieszczący wszystko. Zmieniaj też kolejność wymieniania plików i stosuj poprawki w trakcie wypowiedzi. Zamroź pytania, kryteria i odczyty przed porównaniem. Ujawnione przykłady oraz przypadki z testów jednostkowych służą później do regresji.

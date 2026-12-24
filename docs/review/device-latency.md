# Kiedy słychać odpowiedź

W dwóch zapisanych próbach Qwena na AVD najwięcej czasu po pierwszym pakiecie PCM zajęło oczekiwanie na resztę odpowiedzi i jej dopuszczenie. **Najpierw warto sprawdzić krótszą wypowiedź i grupowanie niezależnych odczytów.** Obie zmiany da się przetestować z pełną kontrolą przed odtworzeniem.

## Dwie sesje z 23 grudnia 2026

Raporty A i B podano kolejno w poleceniu poniżej. Mediany w ms dotyczą tur zakończonych `played`. Każdą kolumnę liczono osobno, więc mediany etapów mogą się nie sumować. Połówki wynikają z uśrednienia dwóch środkowych wartości.

| Sesja | Odtworzone | Pierwszy PCM | Od PCM do wysyłki | Do wysyłki | Różnica AVD | Pierwszy sygnał AVD | Długość PCM |
|---|---:|---:|---:|---:|---:|---:|---:|
| A | 5/5 | 1364 | 1813 | 3226 | 183 | 3421 | 12 240 |
| B | 4/5 | 1003,5 | 1704 | 2719,5 | 184 | 2906,5 | 11 560 |

- [Mostek](../../bridge/device-voice.mjs) mierzy `firstMs` od zdarzenia końca mowy do pierwszej porcji PCM końcowej odpowiedzi. Wlicza sieć, kolejne odpowiedzi dostawcy i narzędzia. Suma czasów odczytów w turach z odczytem wyniosła 2–4 ms. Brak osobnego pomiaru obliczeń Qwena oraz czasu od ostatniej głoski do wykrycia ciszy.
- `forwardMs − firstMs` obejmuje dalsze generowanie, odbiór, buforowanie, ocenę testową, sprawdzenie odpowiedzi i przygotowanie wysyłki. Sam koszt sprawdzenia pozostaje nieznany.
- `avdFirstMs − forwardMs` to przybliżenie pozostałego czasu. Dwa pomiary zaczynają się w różnych miejscach, przy sygnale przetwarzania w teście oraz końcu mowy w mostku. Różnica 166–195 ms obejmuje też przesył, ewentualną ciszę początkową i próg wykrycia. Nie mierzy fizycznego głośnika.

W A stan odczytów był zgodny z planem w 5 turach, w B w 2. [Ocena transkryptu](../../tools/DailyJudge.mjs) potwierdziła co najmniej jedno pole odpowiednio w 3 i 1 turze. Dla B po ograniczeniu do dwóch odtworzonych tur z pełnymi odczytami mediana pierwszego sygnału wynosi 3320,5 ms. W B dwukrotnie odtworzono odpowiedź bez wymaganego odczytu. Trzeci taki przypadek zatrzymano przed wysyłką.

Licznik Qwena wykazał **0,010323 USD** w A za 10 odpowiedzi modelu i **0,007141 USD** w B za 7, w tym 0,001116 USD za zablokowaną turę. Suma kosztów tur zgadza się z licznikiem sesji. Rachunku dostawcy nie sprawdzano.

## Wspólne pytania

Pierwsze trzy pozycje miały zgodne pytania i kryteria. Różnice liczono jako B minus A.

1. Pierwszy sygnał pojawił się 155 ms wcześniej. Z tego 34 ms przypada na czas do pierwszego PCM, 111 ms na dalsze oczekiwanie, 10 ms na pozostałą różnicę. To jedyna para ze wspólnym potwierdzonym polem i pełnymi odczytami wszystkich poprzednich tur.
2. Różnica −1234 ms wiązała się z pominięciem wymaganego pomiaru miejsca w B. Narzędzie wyklucza tę parę z porównania tur z pełnymi odczytami.
3. Różnica −812 ms wystąpiła przy dwóch odpowiedziach modelu zamiast trzech. Kontekst po drugiej turze był już różny. Żadna próba nie potwierdziła automatycznie podanych wartości pamięci.

Te dane nie wystarczają do przypisania różnic zmianie wersji ani oszacowania oszczędności.

## Następna próba

Powtórzyć te same nagrania z tym samym stanem początkowym w zmiennej kolejności wariantów. Osobno sprawdzić odpowiedź zawierającą wynik, jednostkę i konieczne zastrzeżenie oraz pojedynczą grupę niezależnych potrzebnych odczytów. Dodać znaczniki ostatniej ramki, końca odpowiedzi, końca sprawdzeń i pierwszej próbki na urządzeniu. Zachować kontrolę kosztu i całej odpowiedzi przed wysyłką, STOP oraz odrzucanie spóźnionych danych. Porównać opóźnienie razem z brakami, zbędnymi odczytami, blokadami, odsłuchem i kosztem. Osobno mierzyć [komunikat przed sesją](../../app/src/main/java/pl/accessos/Session.kt).

## Odtworzenie analizy lokalnie

```powershell
node benchmark/voice-latency.mjs .local/daily/20261223-222720-a92fa61c/report.json .local/daily/20261223-223126-e0896b4c/report.json
node --test bridge/test/voice-latency.test.mjs
```

[Narzędzie](../../benchmark/voice-latency.mjs) przyjmuje też jeden raport. `covered` wymaga odtworzenia, spójnych czasów i oceny bez braków, nadmiarowych lub niedostępnych odczytów, konfliktu czy błędu wymaganej kalkulacji. `checkedDelta` dodatkowo wymaga wspólnego potwierdzonego pola i pokrycia poprzednich tur. To nadal częściowa kontrola treści. Brak wyniku pozostaje `null`.

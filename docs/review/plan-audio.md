# Kontrola głosowego planu w 0.3.0-device.2

Zakres obejmuje [kontrolę tekstu](../../bridge/plan-proof.mjs), [bufor dźwięku](../../bridge/device-voice.mjs) i [kontroler sesji](../../bridge/hybrid.mjs). Poniższe obserwacje pochodzą z kodu i testów lokalnych.

## Warunki odtworzenia

Po wywołaniu `time_plan` model dostaje `status`, `summary` oraz `slots` z parą numer–nazwa dla każdego zapamiętanego zadania. `scale_plan` oddaje wyłącznie `status` i `summary`. W bieżącej turze wymagany jest cały tekst podsumowania, również założenie, powód odrzucenia wariantu lub pytanie o brakujące dane. Porównanie pomija wielkość liter, odstępy i typową interpunkcję. Cyfry przed jednostką minut lub skrótem „min” rozwija [ta sama funkcja](../../bridge/time-plan.mjs), która tworzy podsumowanie, w zakresie 0–5760. Zmiana kolejności słów, wyniku, nazwy czynności lub dodanie zdania powoduje odrzucenie próby.

Przy symulacji skali porównanie uwzględnia znaki liczb, wyniki częściowe i granice skali. Dopuszczamy znak minus ASCII i matematyczny. Osobne flagi `planMissing` i `scaleMissing` wykrywają tylko wybrane deklaracje bez wyliczenia. [Kontrola twierdzeń dotyczących dźwięku](../../bridge/private-audio-proof.mjs) odrzuca m.in. niektóre zapewnienia o prywatności, aktywnym wyjściu, wykonaniu nagrania i zmianie ustawień. Działa na transkrypcie. Przy innej składni może odrzucić poprawną odpowiedź lub przepuścić nieuzasadnioną.

Tylko przy niezgodnym powtórzeniu, spójnym transkrypcie, niezerowym sygnale i braku innego konfliktu mostek może po rozliczeniu poprosić raz o ponowne odczytanie podsumowania. Używa stałego polecenia. Odrzucony dźwięk nie przechodzi do nowego bufora. Po przyjęciu naprawy do oceny QA trafia wyłącznie końcowa próba. Kolejna pomyłka lub żądanie narzędzia podczas naprawy powoduje rozliczenie i zatrzymanie przed odtworzeniem. Nowa wypowiedź unieważnia naprawę.

**Zgodny tekst nie potwierdza poprawnego rozpoznania wymagań użytkownika.** Jeśli model przekaże błędne dane wejściowe, może dokładnie odczytać wynik innego zadania. Transkrypt i dźwięk pochodzą od tego samego dostawcy. Kontrola nie weryfikuje wymowy ani pauz. Dla „dwadzieścia dwie minuty” dopuszcza „22 minuty”. Odrzuca mieszany zapis „dwadzieścia, 2 minuty”, ponieważ granica liczby jest niejasna.

Przy braku wyniku narzędzia `planMissing` wykrywa wybrane sumy minut, kolejność z wynikiem czasowym oraz ocenę wykonalności przy podanym budżecie. Po poprawce [lokalne testy](../../bridge/test/plan-proof.test.mjs) blokują „Razem dwanaście minut”, sumę śniadania i spaceru z minutą zapasu oraz „Dysponujesz dziesięcioma minutami. Wystarczy na zakupy i kawę”. Dwa pierwsze przypadki sprawdzono również z kontrolerem. Odpowiedź pozostaje w liczniku, bez wysłania dźwięku i potwierdzenia odtworzenia. Porada „Tym razem najpierw wyłącz Wi-Fi, potem odczekaj dwie minuty” przechodzi.

To nadal heurystyka oparta na słowach odpowiedzi. Samo „Na te sprawy potrzebujesz czternastu minut” nie zawiera rozpoznawanej konstrukcji sumy. W drugą stronę, krótka odpowiedź „Razem dwanaście minut” bez informacji o temacie wywoła kontrolę również wtedy, gdy dotyczy długości nagrań. Zmiany po recenzji sprawdzono lokalnie. Proces uruchomiony przed zmianą korzysta z wcześniejszej wersji.

## Co mierzą znaczniki

| Pole | Znaczenie |
|---|---|
| `planUsed`, `planMissing` | Odebrano wynik planera w tej turze lub wykryto wypowiedź wymagającą brakującego wyniku. |
| `planVerified`, `planRepair` | Zgodność bieżącej próby z podsumowaniem, `null` bez oceny. Osobna flaga oznacza próbę naprawy. Sukces całego odtworzenia wymaga jeszcze `played`. |
| `firstAttemptMs`, `firstMs`, `lastPcmMs` | Od zdarzenia końca mowy do pierwszej porcji PCM pierwszej próby oraz do pierwszej i ostatniej porcji ostatniej próby z dźwiękiem. Znaczniki powstają po dekodowaniu i kontroli szczytu porcji w mostku. |
| `bufferMs` | Od pierwszej porcji tej próby do zdarzenia końca odpowiedzi. Obejmuje oczekiwanie na dalsze dane i zakończenie generacji. |
| `verifyMs` | Czas sprawdzenia tekstu i warunków dopuszczenia, bez oceny QA, łączenia PCM, rozliczenia i wysyłki. Kolejna próba nadpisuje ten pomiar. |
| `forwardMs`, `audioMs`, `peak` | Początek przekazywania od końca mowy, długość bufora przy PCM16 mono 24 kHz oraz największa bezwzględna próbka. Szczyt większy od zera może oznaczać sam szum. |

Żaden z tych czasów nie określa chwili usłyszenia pierwszego słowa. Opóźnienie wykrycia końca mowy, początkową ciszę i tor odtwarzania trzeba mierzyć oddzielnie. Próby bez połączenia uruchamia `node --test bridge/test/plan-proof.test.mjs bridge/test/device-voice.test.mjs`.

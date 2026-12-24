# ADR 0009 · Sprawdzanie planu w rozmowie z Qwenem

24 grudnia 2026 · Wdrożone w pilocie 0.3.0-device.2 · [Poprzednia decyzja](0008-odczyty.md)

## Problem i kryteria

W [poprzedniej próbie](../../dowody/0.3.0-device.1/QWEN.md) Qwen poprawnie zsumował czasy, ale zaproponował wariant naruszający minimalną rezerwę. Użytkownik może zmieniać warunki w trakcie rozmowy. Potrzebuje krótkiej odpowiedzi, możliwości przerwania i jasnej informacji o niewykonalności. Ocenie podlegają osobno zrozumienie warunków, matematyka, zgodność mowy z wynikiem, opóźnienie, koszt oraz prywatność.

## Rozważane podejścia

| Podejście | Decyzja i uzasadnienie |
|---|---|
| Sam model głosowy z instrukcją ponownego sprawdzenia | Zachowujemy swobodną rozmowę. Dla sum i planów sama instrukcja nie gwarantuje zachowania poprzednich warunków. |
| Przekazywanie wszystkich obliczeń do dodatkowego modelu | Do osobnego porównania. Więcej odbiorców i opóźnienia, brak zgody na OpenAI i wyników potwierdzających korzyść. |
| Sztywne rozpoznawanie polskich komend | Odrzucone. Ogranicza naturalny język i wymagałoby zakodowania nowych scenariuszy w aplikacji. |
| Narzędzie na PC z pamięcią sesji i kontrolą przed wypowiedzią | Wybrane dla maksymalnie trzech czynności, całych minut i wykonania po kolei. Można wyliczyć wszystkie warianty, zastosować ograniczenia i oddzielnie sprawdzić odpowiedź. |
| Natychmiastowe odtwarzanie każdej porcji audio | Odłożone. Po wypowiedzeniu błędnej liczby nie można już skutecznie wycofać informacji. Mierzymy koszt bufora i skracamy komunikaty. |

## Przepływ danych

```mermaid
sequenceDiagram
    participant A as Android
    participant B as Pośrednik na PC
    participant Q as Qwen Realtime
    participant P as Kalkulator na PC
    A->>B: Głos po zgodzie na sesję
    B->>Q: Dźwięk i dozwolone funkcje
    Q->>B: time_plan lub scale_plan ze zmianami warunków
    B->>P: Zmiany i ostatni odtworzony plan
    P-->>B: Proponowany stan oraz odpowiedź
    B-->>Q: Status, podsumowanie i przy czasie etykiety z numerami
    Q-->>B: PCM, transkrypt i rozliczenie
    opt Niezgodna treść i wystarczający budżet
        B->>Q: Jedna prośba o wierne powtórzenie
        Q-->>B: Nowa odpowiedź i rozliczenie
    end
    alt Zgodność potwierdzona
        B->>A: Sprawdzony bufor i identyfikator końca
        A-->>B: Odtworzenie zakończone
        B->>B: Zastąp poprzedni plan
    else Sprzeczność lub limit
        B->>A: Zakończ i odtwórz lokalny komunikat
    end
```

[Sesja](../../bridge/hybrid.mjs) przechowuje wyłącznie w RAM ostatni zatwierdzony stan planu i tymczasową propozycję. Przerwanie usuwa propozycję. Spóźnione potwierdzenie odtworzenia nie może zmienić stanu kolejnej tury. Wygaszenie sesji usuwa oba stany. Porównanie miejsca na dysku, czas oraz poziom na skali mają osobne stany. Dla czasu wskazówki `slots` przypominają modelowi numery i krótkie nazwy zadań, które sam już przesłał. Korekta może zmieniać kolejność priorytetów bez przenumerowania zadań. Oznaczenie hipotezy w planie nie może zastępować aktualnego odczytu telefonu. Podczas liczenia i naprawy nie dopuszczamy narzędzi Androida. Wiadomość planning zawiera tylko typ, bez treści planu. Nie uruchamia żadnej czynności.

Używamy [funkcji wywoływanych przez Qwen](https://docs.qwencloud.com/api-reference/real-time-multimodal/client-events). Pośrednik dopuszcza do 18 deklaracji w tej konfiguracji, w tym 14 odczytów, trzy kalkulatory i zakończenie rozmowy. To lokalny limit adaptera. Wspólne żądanie kilku odczytów ogranicza liczbę odpowiedzi dostawcy. Na Androidzie rozpoczynamy odczyty kolejno, aby przerwanie mogło zatrzymać resztę. Testy pokazały, że równoległe rozpoczęcie odczytów usuwa tę własność.

W [próbie odsłuchu](../../benchmark/challenge.md) model zsumował wycofany ruch z jego poprawką. Dołączyliśmy [symulację](../../bridge/scale-plan.mjs). To odrębny typ obliczenia bez dostępu do Androida. Obejmuje od jednego do trzech ruchów na skali całkowitej 0–N. Granicę stosujemy po każdym kroku. Po zastąpieniu ruchu liczymy całość od początku. Zwracamy również przekroczenia granic. Nie przeliczamy indeksu na poziom głośności akustycznej. Próby po zmianach to regresja, nie ślepa weryfikacja nowego modelu.

## Dowody i ograniczenia

- [Algorytm i kontrakt](../review/time-plan.md), [kontrola głosu i jej granice](../review/plan-audio.md), [integracja](../../bridge/test/timed-conversation.test.mjs), [próby na emulatorze](../../dowody/0.3.0-device.2/README.md).
- [Trzy nowe scenariusze](../../benchmark/challenge.md) zamrożono przed pierwszą próbą każdego z nich. Ocena odtworzenia wymaga odsłuchu. Prawidłowy transkrypt nie dowodzi poprawnej wymowy, a zgodność z wynikiem kalkulatora nie dowodzi rozpoznania właściwych warunków.
- Użytkownik może się przejęzyczyć, a model pominąć argument, zmienić znaczenie nazwy, nie wywołać funkcji lub zlecić wyliczenie innego planu. Kontrola pominięcia narzędzia obejmuje wybrane sformułowania. Na tym etapie nie wolno wykonywać planu w imieniu użytkownika.
- Wrócić do decyzji przy utrzymujących się błędach ekstrakcji, po porównaniu [trzech sposobów rozumowania](../../benchmark/reasoning-compare.md), przed obsługą równoległych robót, terminów kalendarzowych lub działań na prywatnym telefonie. Osobno zbadać potwierdzanie samych zmian w warunkach, sterowany odczyt liczb i odsłuch na fizycznym Galaxy.

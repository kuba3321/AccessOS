# Mila · Obsidian 0.4.7

[Plansza 12 ekranów](obsidian047/Obsidian047.svg) · [Źródło importu](obsidian047/code.js) · [Poprzedni projekt w Figmie](https://www.figma.com/design/KClG2mAp0M75JKFvE6uxqn?node-id=3-26)

## Cel i zachowanie

Użytkownik może rozpocząć rozmowę przyciskiem Mów, osobno potwierdzić rozpoczęcie po informacji głosowej i przerwać bieżącą sesję. Pełnoekranowy panel ma duży przycisk **Zakończ rozmowę** u dołu. Otrzymuje on opis „Stop. Zakończ rozmowę”. W zwykłej obsłudze dotykowej środek aktywnego panelu kończy rozmowę przy pierwszym kontakcie. Zdarzenie obsługuje LivePanel. Oczekujący na potwierdzenie przycisk Mów zachowuje własną obsługę i blokadę opóźnionego gestu. W ustawieniach głosu STOP pozostaje przy nagłówku, aby zatrzymać odtwarzanie bez przewijania. Błąd komunikujemy tekstem i dotychczasowym mechanizmem dźwiękowym. Powrót przez Zakończ rozmowę lub systemowe Wstecz.

Priorytet fokusu dla zakończenia, oznaczony nagłówek statusu, dekoracja bez węzła dostępności. Przy niskiej wysokości ekranu ukrywamy wizualizację, dodatkowy tekst i nagłówek. Po zmianie rozmiaru pisma trzeba sprawdzić etykiety, zgodę i wyjście także na fizycznym telefonie.

## Odtworzenie ruchu

Obejrzano lokalnie klatki z obu dostarczonych nagrań. W 235248 widać reakcję słupków, orbitę i ponowną zmianę na słupki. 235347 pokazuje rozmowę na grafitowym tle, srebrne słupki oraz stałą dolną akcję. Przyjęto siedem elementów jak w drugim nagraniu i orbitę jak w pierwszym. Nie przenoszono surowych nagrań ani klatek do narzędzi projektowych. [Kombai Gallery](https://kombai.com/gallery/mobile/audio-and-video-recorder/) posłużyła do sprawdzenia wzorców sterowania nagrywaniem i oddzielania zgody od normalnej obsługi. Prywatne narzędzie Kombai zwróciło brak aktywnej sesji.

Ta sama [geometria](../app/src/main/java/pl/accessos/ObsidianMotion.kt) stopniowo zmienia pozycję, wysokość i krycie elementów bez tworzenia nowej animacji w połowie przejścia.

| Stan | Zachowanie |
|---|---|
| Gotowość | Spokojna zmiana jasności, przy ograniczeniu ruchu nieruchomy znak |
| Nasłuch i odpowiedź | Poziom wejścia lub odtwarzanego wyjścia steruje wysokością. Stare próbki po 120 ms wygasają. |
| Analiza | Trzy środkowe punkty poruszają się po orbicie |
| Wykonanie | Trzy punkty poruszają się w pionie, pozostając w jednym rzędzie |
| Wstrzymanie | Dwie kreski po otrzymaniu statusu „Wstrzymano” lub „Przerwano” |
| Błąd | Nieruchome krótkie kreski i czytelna etykieta |
| Ograniczony ruch | Brak kolejnych klatek animacji i reakcji amplitudy. Nadal działa zmiana stanu. |

Interfejs nie rozpoznaje intencji użytkownika. Przy braku odrębnego komunikatu o wstrzymaniu stan może od razu przejść do nasłuchu. Pełny panel wykorzystuje Kotlin i Android Views. Nie dodano zależności UI. Tło #0D0D0F, jasne napisy #F8F8FA, opisy #BCBBC2 i koralowe wyjście #FFB7AE.

## Projekt i ograniczenia Figmy

Wtyczka Figma odczytała planszę 0.4.6, utworzyła [plik 0.4.7](https://www.figma.com/design/iLt6uI0Qh1wTDkw5MhBUfn) i sprawdziła bibliotekę. Nie znaleziono pasujących komponentów. Limit Starter zablokował późniejszą inspekcję czcionek oraz osobną próbę zapisu. Nowy plik pozostał pusty. Nie zwiększano abonamentu.

[Plansza SVG](obsidian047/Obsidian047.svg) to lokalna, statyczna wersja projektu z edytowalnymi tekstami i kształtami. Podsumowuje stany i kolejność działań. Pokazuje skrócone ustawienia, przykładową zgodę i podgląd głosów. Nie zastępuje komunikatów prywatności w aplikacji ani nagrania rzeczywistej animacji.

Do importu edytowalnych ramek można w aplikacji Figma Desktop utworzyć pustą wtyczkę deweloperską bez interfejsu. Zachować wygenerowane przez Figmę id, użyć [pozostałych pól manifestu](obsidian047/manifest.json) oraz [kodu](obsidian047/code.js). Uruchomić lokalnie na pustej stronie Design. Import wymaga dostępu do Roboto Regular i Medium, nie wykonuje żądań sieciowych i odmawia dodania drugiej planszy o identycznej nazwie na tej stronie. [Dokumentacja manifestu](https://developers.figma.com/docs/plugins/manifest/).

## Weryfikacja

W worktree 73c2e7f po dodaniu testu stary wygląd nie przeszedł sprawdzenia koloru tła. Po wdrożeniu 141 testów w klasach Mila*, Obsidian* i SessionTest przeszło przy wyłączonej kontroli plików modeli. Testy obejmują geometryczną ciągłość przejścia, nieruchome stany, reakcję na głos oraz ograniczenie ruchu. Sprawdzono składnię importera, układ na atrapie Figma, liczbę ekranów i zgodność XML. Eksport odtwarza polecenie `node docs/obsidian047/export.mjs`. W tym zakresie nie uruchamiano TalkBacka, emulatora, konta prywatnego ani usług mowy. Odbiór urządzenia prowadzi koordynator.

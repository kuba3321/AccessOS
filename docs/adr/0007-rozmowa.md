# ADR 0007 · Jedna rozmowa głosowa i analiza w tle

23 grudnia 2026 r. · Status przyjęty do pilota 0.3.0-voice.1. Udokumentowane interfejsy i wdrożona integracja. [Testy z symulatorami](../../dowody/0.3.0-voice.1/README.md) potwierdzają działanie lokalnego toru. Jakość i zgodność usług pozostają otwarte.

## Problem i kryteria

Po jednym naciśnięciu użytkownik powinien móc zadać własne pytanie, dopytać o coś innego w czasie analizy, przerwać głos oraz natychmiast wyłączyć nasłuch. Ważne są jeden polski głos, kontrola danych, prostota powrotu do rozmowy, brak uprawnień do zapisu i możliwość sprawdzenia, co rzeczywiście odtworzono. Decyzja właściciela obejmuje parę Qwen Realtime i GPT-6.2 Sol bez ElevenLabs w tym etapie.

## Wybór

W trybie głosowym pełny strumień trafia do Qwena. Model prowadzi rozmowę i decyduje, czy poprosić o głębszą analizę. Cztery odczyty udostępnia Android. PC oddziela model głosowy od urządzenia i od drugiego dostawcy. GPT otrzymuje samodzielny opis problemu do 600 jednostek UTF-16. Nie dołączamy historii, instrumentów telefonu ani dźwięku. Opis może jednak zawierać słowa użytkownika i liczby odczytane przez Qwena. Dostęp wyłącznie do syntetycznych prób. Wynik do 1200 jednostek wraca jako dane funkcji do tego samego głosu.

```mermaid
flowchart LR
  Person["Mów po zapowiedzi"] --> Audio["Android · AudioRecord"]
  Audio -->|"PCM 16 kHz · ADB"| PC["PC · sesja i reguły"]
  PC <-->|"WebSocket · dźwięk i funkcje"| Q["Qwen Realtime · Tina"]
  PC <-->|"jeden opis i odpowiedź tekstowa"| S["GPT-6.2 Sol"]
  PC <-->|"tylko zatwierdzone rodzaje odczytów"| Phone["Bateria · pamięć · czas · model"]
  PC -->|"PCM 24 kHz"| Play["Android · AudioTrack"]
  Play -->|"played po dojściu do końca bufora"| PC
  Stop["Lokalny STOP lub utrata aktywności"] --> Audio
  Stop --> Play
  Stop -->|"zamknięcie kanału"| PC
```

[LiveBridge](../../app/src/main/java/pl/accessos/LiveBridge.kt) wymienia krótkotrwały dowód parowania z serwerem na komputerze. APK debug nie ma uprawnienia INTERNET. [Serwer](../../bridge/voice-server.mjs) nasłuchuje na losowym porcie interfejsu lokalnego, wymaga zgodności trybu i tokenu oraz rezerwuje pojedynczą sesję online. Proces konsoli, pośrednik i narzędzia testowe działają na zaufanym PC. To rozwiązanie deweloperskie. Dostęp do debugowania, złośliwy proces lokalny lub skompromitowany komputer wykraczają poza tę ochronę.

## Kolejność i przerwanie

```mermaid
sequenceDiagram
  participant A as Android
  participant P as Koordynator PC
  participant Q as Qwen
  participant S as Sol
  A->>P: Dźwięk po uruchomieniu
  P->>Q: Pierwsza wypowiedź
  Q->>P: ask_sol z opisem
  P->>S: Zadanie tekstowe bez narzędzi
  P->>Q: Przyjęto
  Q->>P: Potwierdzenie głosowe
  P->>A: Odtwórz
  A->>P: Kolejne pytanie
  P->>Q: Strumień mowy
  Q->>P: battery
  P->>A: Odczytaj baterię
  A->>P: Procent i ładowanie
  P->>Q: Dane
  Q->>P: Odpowiedź głosowa
  P->>A: Odtwórz i potwierdź koniec
  S-->>P: Wynik czeka w pamięci
  A-->>P: played
  P->>Q: Stały sygnał dostępności wyniku
  Q->>P: get_analysis
  P->>Q: Wynik jako dane
  Q->>P: Odpowiedź tym samym głosem
  P->>A: Odtwórz
  A-->>P: played pozwala usunąć wynik
```

- [Koordynator](../../bridge/hybrid.mjs) sprawdza całą grupę propozycji przed pierwszym odczytem. Jeden rodzaj odczytu na turę, bez ścieżki do funkcji systemowych spoza listy. Zakończenie sesji musi być samodzielnym wywołaniem. Gotowy wynik nie wchodzi użytkownikowi w słowo. Automatyczna tura służy wyłącznie pobraniu wyniku. Nie wolno jej zainicjować kolejnego odczytu, analizy ani zakończenia sesji.
- Początek wypowiedzi według VAD przerywa odtwarzanie i unieważnia poprzednią generację. Czas reakcji głosem zależy od serwera i łącza. STOP na ekranie jest lokalny. Przerwanie głosem nie kasuje zleconej pracy. Przerwany wynik można pobrać ponownie. Nie narzucamy go w kolejnej odpowiedzi. Stare potwierdzenie odtwarzacza nie może zakończyć nowego komunikatu. Po STOP, błędzie lub wyjściu odrzucamy spóźnione zdarzenia. Wysłanego wcześniej zlecenia ani opłaty nie można w ten sposób wycofać.
- [DuplexAudio](../../app/src/main/java/pl/accessos/DuplexAudio.kt) prowadzi osobne wątki wejścia i wyjścia. Kolejka odtwarzania ma limit 24 s, wysyłka ma ograniczony bufor. Sygnał gotowości następuje dopiero po pierwszej porcji próbek. Potwierdzenie końca dotyczy pozycji odtwarzania, nie gwarantuje zrozumienia ani odbioru akustycznego.
- [Profil](../../app/src/main/java/pl/accessos/LiveDialogue.kt) przechowuje tylko dwie jawnie przełączane preferencje, długość odpowiedzi i formę zwracania się. Domyślnie standardowe odpowiedzi i forma na ty. Wartości można odsłuchać i usunąć. Model nie ma prawa do ich zmiany. Imię Mila, głos Tina, próg VAD 0,5 i pauza 800 ms są ustawieniami próbnymi. Brak zapisu rozmów przez aplikację. Skrypt QA osobno nagrywa wyłącznie testowe wyjście emulatora na PC.
- Ograniczenia pilota obejmują 15 s na start, 25 s ciszy w stanie bezczynności, 180 s na sesję, 20 wypowiedzi, 40 rozliczonych odpowiedzi i 3 analizy, w danym momencie jedną. Analiza ma 25 s i 1024 tokeny wyjściowe z rozumowaniem. Przy błędzie zadania model ma zgłosić brak wyniku. Nie następuje automatyczna zmiana dostawcy. Brak potwierdzenia kosztu po przerwaniu może zakończyć rozmowę.

## Rozważone warianty

| Podejście | Powód decyzji |
|---|---|
| Jeden Qwen Realtime | Prostsze utrzymanie i jeden odbiorca danych. Zachowujemy jako porównanie. Dopiero rzeczywiste próby ustalą, kiedy drugi model poprawia wynik. |
| Qwen i Sol w każdej turze | Dwa żądania także dla prostego pytania, szersza transmisja i dodatkowa zależność. Wybrane delegowanie przez model głosowy wymaga testu błędów kwalifikacji. |
| ASR, model tekstowy i osobny TTS | Umożliwia kontrolę tekstu przed wymówieniem liczb oraz precyzyjny powrót do zdania. Zachowujemy istniejący mechanizm lektury. Dodatkowy głos w bieżącej rozmowie odkładamy do odsłuchu polskiego Qwena. |
| Lokalny model z poprzedniej próby | Zachowany oddzielny tryb. Nie podstawiamy go po awarii sieci. Taka zmiana wymagałaby jawnego komunikatu, obsługi historii i nowych prób jakości. |

## Dowody i powody powrotu do decyzji

[Dokumentacja Qwena](../../bridge/QWEN.md) opisuje głos i kontrakt zdarzeń. [Karta QwenCloud](https://docs.qwencloud.com/models/qwen3-8-omni-flash-realtime) i [karta OpenAI](https://developers.openai.com/api/docs/models/gpt-6.2-sol) potwierdzają identyfikatory deweloperskie. Nie potwierdzają uprawnień konta, dobrej polskiej wymowy ani jakości wyboru narzędzi. [Rozliczenie](../../bridge/rt-budget.mjs) jest szacunkiem po zdarzeniu końcowym Qwena. [Adapter Sol](../../bridge/openai.mjs) rezerwuje koszt przed żądaniem i zatrzymuje dalsze próby po wykryciu niezgodnej taryfy lub modelu. Rzeczywisty koszt należy porównać z panelem obu usług.

Przed dostępem do prywatnych danych potrzebne są kontrola przekazywania opisu do Sol, ocena retencji, ochrona przed poleceniami z cytatów i sprawdzenie odpowiedzi liczbowych. Natywne audio może zostać odtworzone przed pełną weryfikacją treści. Nie stosować do operacji wrażliwych. Błędne liczby, utrata początku słowa, sprzężenie głośnika lub niepoprawne przerwanie są przesłankami do zmiany głosu, VAD lub powrotu do sprawdzalnej syntezy wybranych fragmentów. O przejściu do wersji na Galaxy zdecydują wyniki na rzeczywistych usługach, zgoda na dane, niezależny sposób przerwania i próba z TalkBackiem.

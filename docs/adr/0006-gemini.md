# ADR 0006 • Porównanie Gemini 3.8 Flash z Qwenem i GPT

23 grudnia 2026 · wdrożona obsługa w 0.3.0-ai.2-dev · ocena modelu Google pozostaje otwarta

**Problem.** właściciel chce przetestować także Gemini 3.8 Flash. Trzeba ocenić rozumienie polszczyzny, aktualność odczytów, korekty i ostrożność wobec cytatów. Nie ma decyzji o wyborze docelowej usługi.

**Kryteria i dowody.** Pierwszeństwo mają trafność, brak zbędnych odczytów, możliwość anulowania i sygnalizowanie dostawcy głosem. [Dokumentacja i warunki Google](../../bridge/GEMINI.md) oraz [dziennik prób](../../dowody/0.3.0-ai.2-dev/README.md) rozdzielają fakty o API, lokalne testy zgodności i wyniki Qwena. Zgoda na przygotowanie testu nie pokrywa kosztów lub użycia danych telefonu.

**Decyzja.** Do [istniejącej architektury](0005-ai.md) dodajemy osobny adapter Gemini Developer API w Node. Używamy stabilnego identyfikatora, strumienia REST i jawnych narzędzi. Wybór LOW to hipoteza dla krótkiej rozmowy. Cztery odczyty Androida, głos i reguły bezpieczeństwa pozostają wspólne. Głosowe powiadomienie zależy od sparowanego dostawcy. Pierwsze porównanie odbywa się na PC z osobnym zakresem zgody, stałymi odpowiedziami urządzenia i jednym przebiegiem na dostawcę. Tylko nazwy i opisy narzędzi, pytania, historia i zażądane wyniki trafiają do modelu wraz z instrukcją systemową.

**Alternatywy.** Dostęp przez warstwę zgodności z OpenAI utrudniałby walidację własnych sygnatur i kosztu Gemini. Interactions API upraszcza niektóre kroki, ale wymaga odrębnej obsługi stanu i retencji. Wybrany interfejs pozwala jawnie zachować kontekst jedynie w granicach kroku i sesji. Natywne audio wymaga oddzielnego modelu i zmieniłoby również warunki porównania głosu. Wariant Google Cloud z przetwarzaniem regionalnym trzeba ocenić przed ewentualnym wdrożeniem na danych prywatnych. Dziś testujemy wyłącznie wariant techniczny z fikcyjnymi informacjami.

**Ryzyko i warunki powrotu do decyzji.** Zgodność faktycznego strumienia, uprawnienia projektu, limity, jakość polskiego, opóźnienie i rachunek wymagają próby online. Sama zgodność nazw narzędzi nie chroni przed niepotrzebnym odczytem pod wpływem cytatu. Przed dostępem do prywatnych źródeł potrzebne jest egzekwowanie zakresu dostępu niezależnie od modelu. Po uzyskaniu danych ocenić ponownie wariant MEDIUM, dopuszczalność usługi dla użytkownika w EOG, warunki prywatności, koszty, mechanizmy odporności na manipulacje i możliwość powtórzenia prób na nowym zestawie. Krytyczna pomyłka w zaufaniu do treści blokuje szerszy dostęp.

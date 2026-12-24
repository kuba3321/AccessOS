# ADR 0015 · Plan odczytów i pamięć Mili

## Problem i decyzja

Od 0.4.5 w skonfigurowanej rozmowie online interpretację całej wypowiedzi, zmianę tematu i wybór kolejności odczytów powierzamy Qwenowi przez uwierzytelniony serwer. Android rozpoznaje polską mowę, obsługuje STOP i pauzę, sprawdza uprawnienia, wykonuje czynności i decyduje, które wyniki wolno zachować. To decyzja wdrożona w źródłach i zbadana w QA. Wdrożenie usługi w Google Cloud pozostaje otwarte.

## Kryteria i alternatywy

- Ręczne rozszerzanie klasyfikatora utrudniałoby korekty i powrót do wątku. Zachowujemy istniejące funkcje awaryjne oraz przyciski offline. Awaria online nie powoduje ponownego przesłania pytania ani cichej zmiany trybu.
- Przesłanie całych wyników narzędzi do modelu ułatwiłoby analizę semantyczną i naturalne podsumowania. Podniosłoby koszt i rozszerzyło zakres danych. W tym wydaniu Qwen zleca od jednego do trzech kroków, a telefon sam wypowiada wyniki. Porównanie polega na podaniu wartości w żądanej kolejności. Model nie obliczy tym sposobem różnicy ani nie rozstrzygnie, czy zmiana jest istotna.
- Osobny model do ustalania trasy oznaczałby dodatkowe oczekiwanie. Pojedyncze wywołanie Qwen3.8 Flash z funkcjami wystarczyło do zbadanych zadań odczytu. Nie rozszerzamy tej oceny na inne dziedziny.
- Pomiar przechodzi do pamięci po zakończeniu całej kolejki wypowiedzi. Telefon przechowuje wyłącznie w RAM pierwszy i ostatni taki wynik każdego pola. Koniec sesji unieważnia odczyty, zatrzymuje odtwarzanie i czyści historię. Sygnał odtwarzacza nie gwarantuje, że użytkownik usłyszał wynik.

## Dowody i ograniczenia

[Próby API i Androida](../../dowody/0.4.5/README.md) wykazały błąd po tekstowym znaczniku w historii, utratę wątku po odmowie i zbędne odczyty. Przejście na pary wiadomości narzędziowych oraz jawne opisanie odtwarzania z pamięci poprawiły wynik powtórki. Pierwotnej przyczyny 502 nie potwierdzono z surowej treści. Brak gwarancji trafności następnej wypowiedzi. Lokalny test mowy jest osobną próbą. Zamknięcie strumienia przed odtworzeniem ogranicza ryzyko niepełnej odpowiedzi kosztem opóźnienia.

## Powrót do decyzji

Ponowna ocena po testach głosu na urządzeniu, pomiarach opóźnienia z hostingu, odrzuceniu prawidłowych objaśnień lub potrzebie interpretowania wyników. Odczyty kont, treści ekranów i czynności zmieniające stan wymagają odrębnej decyzji. Przy wycofaniu zablokować dostęp usługi, odłączyć profil i skorzystać z trybu lokalnego. Źródła i podpisany APK 0.4.4 zachowano osobno. Android może odrzucić instalację niższego numeru wersji w miejsce wyższej. Nie kasować danych telefonu w celu obejścia odmowy.

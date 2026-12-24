# ADR 0012 · Źródło odpowiedzi Mili

24 grudnia 2026 · wdrożone do lokalnych prób 0.4.1

## Problem

W [próbie 0.4.0](../../dowody/0.4.0/Explore/API/README.md) data na pulpicie wystarczyła do odtworzenia wypowiedzi przy pytaniu o Kalendarz. Jeden identyfikator wiersza mógł zawierać nazwę dokumentu, rozmiar i godzinę. Czas nawigacji do wersji Androida sięgnął 15,34 s do rozpoczęcia mowy. Rośnie też ryzyko odczytu prywatnych danych przy analizie całego obrazu.

## Kryteria i alternatywy

1. Więcej przykładów w instrukcji modelu. Niedrogo, ale nie rozstrzyga konfliktu źródła i nie pozwala telefonowi odrzucić niewłaściwego pola.
2. Jeden uniwersalny model widzący pełny ekran. Wymaga decyzji o przesyłaniu obrazów, dokłada opóźnienie i nie zapewnia samodzielności offline.
3. Ścisłe rozdzielenie wyboru celu, lokalnego dowodu i odtworzenia. Więcej walidacji po stronie Androida i ograniczony zakres obsługiwanych pól. Wybrano ze względu na niezależny STOP, kontrolę danych i możliwość sprawdzenia wyniku bez zaufania do treści wygenerowanej przez model.

## Decyzja

- Live z parowaniem przekazuje tylko pytanie przez uwierzytelniony lokalny kanał do klasyfikacji. Jeśli chodzi o prostą informację, Android odczytuje pole bez zgody na nawigację. Pracownia zachowuje własną ścieżkę. Oryginalny widok zostaje powiązany z odczytem. Przy braku parowania na początku tury dostępny jest ograniczony lokalny słownik dla danych telefonu. Po awarii połączenia nie ma cichego przełączenia.
- W oddzielnym debug Explore model klasyfikuje cel bez treści ekranu. Następne decyzje widzą ograniczone etykiety, menu i historię. Telefon utrzymuje pole w obiekcie planera jednej tury, weryfikuje tożsamość okna, aktualność danych i wybiera wartość z oryginalnych komórek. Rodzaj pytania, numer bieżącego zadania i kolejne decyzje mają lokalny czas logcat. Nie ma repozytorium prywatnych odpowiedzi ani pełnej historii. To dwa małe kontrakty korzystające ze wspólnego transportu, bez nowego serwera.
- Zapowiedź lokalna po 2 s oczekiwania na wynik, jeśli praca nadal trwa. Jeden właściciel odtwarzacza. Otwarcie Live anuluje Explore. Przerwanie usuwa zaplanowane odtwarzanie. Głosowe przerywanie w trakcie nawigacji nie jest częścią tej wersji.
- Kontrola jakości oddziela wybrane pole, odmowę, odtworzenie i odsłuch. P95 wymaga 100 pomiarów jednej miary. Wysyłka obrazów przez dawny wariant Explore API jest wyłączona, źródła poprzedniego wariantu istnieją w lokalnym punkcie Git 1d570cd.

## Ryzyka i warunki rewizji

Polskie heurystyki mogą odrzucić dobre pytanie albo zaakceptować złą interpretację. Etykiety Plików i Kontaktów dotyczą konkretnego anglojęzycznego obrazu Androida 16. Testy z inną lokalizacją, Galaxy, prawdziwym mikrofonem i osobą niewidomą są osobnymi bramkami. Zestaw 041 jest jawną regresją. Przed wnioskiem o generalizacji potrzebna kolejna niewidziana seria. Wrócić do decyzji przy nowym języku UI, zmianie dostawcy, udostępnieniu aplikacji osobistej lub ocenie modelu na urządzeniu. Nowe transmisje, płatne wywołania i laboratoria zewnętrzne wymagają uzgodnienia.

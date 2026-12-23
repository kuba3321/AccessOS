# ADR 0001 • Kto prowadzi zadanie i komu wolno wykonać krok?

23.12.2026 · propozycja do prób · zastępuje plan „każda czynność przez jednego dostawcę” jako bezwarunkowy wymóg. Wydanie 0.2.0 pozostaje bez zmian.

**Problem.** Naturalne polecenie może łączyć zmianę zamiaru, pauzę i pytanie o wcześniejsze źródło. Użytkownik musi móc przerwać wykonanie nawet przy braku sieci.

**Kryteria.** Samodzielność i poprawne źródło, niezawodność, bezpieczeństwo, naturalny polski, responsywność, wymienność, koszt ukończenia. Krytycznego błędu nie kompensuje średnia.

**Dowody.** [Próba 0.2.0](../../dowody/0.2.0/README.md), [20 par](../../benchmark/baseline/wyniki.tsv), [ograniczenia Androida](../research/android.md). Lokalny mechanizm zakładki działa na przygotowanych zdaniach. Tablica fraz nie obsłużyła żadnej z dobranych parafraz. Brak danych, który model robi to dobrze.

**Rozważone rozwiązania i wybór do testu.** Jeden koordynator na telefonie, pojedyncza propozycja następnego kroku, kontrola stanu i zakresu przed skutkiem oraz sprawdzenie wyniku. Najpierw porównać A, przekazanie wszystkich pełnych wypowiedzi do jednego modelu, z B, interpretacją jednoznacznego sterowania lokalnie i przekazaniem pełnej treści przy niepewności. A jest kontrolą, B hipotezą. Lokalny przycisk STOP w obu. Wyłącznie lokalny interpreter semantyczny jako trzecia próba, jeśli na urządzeniu jest dostępny. Nie zatwierdzamy teraz dostawcy. Zobacz [diagramy i kontrakty](../architektura.md).

**Dlaczego odłożyć resztę.** Pełne sterowanie urządzeniem przez model nie zapewnia sprawdzalnej autoryzacji obiektu. Rozbudowana sieć agentów na telefonie zwiększa liczbę stanów, opóźnienie i powierzchnię ujawnienia danych. Najpierw zmierzyć jeden model przy różnych poziomach rozumowania. W próbie adaptacyjnej ograniczyć kolejny przebieg do jednego na zadanie, wyłącznie w ramach zgody, np. przy dwóch poprawkach w dokumencie i braku rozstrzygnięcia. Sprawdzić przyrost trafień wobec stałego poziomu. Brak faktu oznacza brak podstaw do odpowiedzi. Konflikt tożsamości wymaga pytania.

**Ryzyko i ponowne rozpatrzenie.** Lokalna obsługa może przechwycić tylko początek wypowiedzi „Wznów… a właściwie, kiedy mam tam być?”. Nie wykonywać częściowego wyniku. Wyłączyć B dla danej klasy po błędnej akcji, w A policzyć też utracone zadania offline. Drugi dostawca wyłącznie po pomiarze powtarzalnej korzyści i osobnej zgodzie na dane, bez automatycznego przełączania w razie awarii.

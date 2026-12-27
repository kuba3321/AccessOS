# AccessOS 0.7.1 · Wątki i pytania uzupełniające

Użytkownik może poprawić wcześniejszą wypowiedź i wrócić do tematu po dygresji. Mila powinna uwzględnić poprawkę w odpowiedzi po polsku. Jeśli brakuje istotnej informacji, może zadać jedno krótkie pytanie. Po przerwaniu pytania użytkownik może ponownie podać cel. Lokalny STOP kończy sesję i unieważnia oczekującą odpowiedź.

## Granice wątku

[MilaContext70](../app/src/main/java/pl/accessos/MilaContext70.kt) zachowuje limity i zasady prywatności [0.7.0](Context070.md). Przy szerszej selekcji korzysta z maksymalnie 16 par w RAM. Do jednego żądania trafia najwyżej sześć pozycji. Model może w ramce `link` powiązać odpowiedź z jedną wcześniejszą pozycją bieżącej historii, numerowaną od zera. Rodzaj relacji to odpowiedź (`reply`), poprawka (`correction`) albo powrót (`return`).

[MilaSession](../app/src/main/java/pl/accessos/MilaSession.kt) sprawdza aktualność tury, rodzaj relacji, tekst oraz obecność tej samej pary w wybranym kontekście i w buforze. Znacznik przerwania i wskazówka o wyborze wiadomości nie są źródłami relacji. Do historii trafia dopiero w pełni odtworzona odpowiedź dopuszczona do zapamiętania. Przerwanie usuwa oczekujące powiązanie. Prywatne polecenia `ask` i `flow` nie dopisują par do historii.

Przy powrocie do starszego tematu telefon może dołączyć powiązane wypowiedzi, wybierając w pierwszej kolejności ostatnią poprawkę. Dla powiązanej odpowiedzi może też przywołać jej źródło. Każda relacja w żądaniu zawiera wyłącznie pozycje obu obecnych par i rodzaj związku. Po usunięciu jednej z par relacja znika z żądań. Brak trafnego dopasowania, kilka rozgałęzień lub limit sześciu pozycji mogą spowodować pominięcie części wątku. Wtedy trzeba doprecyzować temat. Powiązanie nie stanowi dowodu, uprawnienia ani polecenia wykonania akcji.

## Jedno doprecyzowanie

Ramka `ask` zawiera pytanie do 180 znaków z jednym znakiem zapytania na końcu. Właściciel rozmowy dopiero po odtworzeniu pytania wiąże w [Pending71](../app/src/main/java/pl/accessos/Topics71.kt) bieżący obiekt zadania i numer kroku. Pierwsze pobranie zużywa tę możliwość. Po upływie 60 sekund od odtworzenia albo przy cofnięciu zegara monotonicznego wynik jest pusty. Nadal obowiązuje bezczynność mikrofonu (15 sekund po uzyskaniu gotowości) i termin samego zadania. Po 60 sekundach nie można już przypisać fragmentu do poprzedniego celu nawet po późnym zakończeniu rozpoznawania mowy. Właściciel rozmowy usuwa powiązanie przy STOP i porzuceniu zadania. Odpowiedź nie zatwierdza czynności, nie odnawia zgody ani nie resetuje budżetu.

## Zakres weryfikacji

[Testy JVM](../app/src/test/java/pl/accessos/Topics71Test.kt) na fikcyjnych danych obejmują zmianę indeksów, powrót po dwóch poprawkach, przerwanie, odrzucenie prywatnego tekstu, błędne ramki i jednorazowe wygaśnięcie. Poprawność wyboru relacji przez model, odsłuch, sprawność STOP podczas mowy i obsługa bez wzroku wymagają osobnego odbioru. Wycofanie rozszerzeń wymaga zamknięcia aktywnej sesji i przywrócenia starszego kontraktu po obu stronach. Nie ma migracji danych na dysku.

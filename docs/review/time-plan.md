# Planowanie czasu w rozmowie

[Narzędzie `time_plan`](../../bridge/time-plan.mjs) liczy czas wykonywania kolejnych zadań na podstawie argumentów od modelu. Nie pobiera danych z telefonu, nie sprawdza sieci i nie wykonuje planu. Zakłada stałe czasy bez pracy równoległej i dodatkowych przerw.

| Argument | Znaczenie |
|---|---|
| `mode` | `sum` zlicza wszystkie czasy. Domyślne `plan` dobiera zadania w limicie. Tryb dotyczy jednej tury. |
| `name1`, `minutes1` i analogicznie do 3 | Numeracja od 1 bez luk. Każda nazwa ma 2–24 litery łacińskie lub polskie, bez odstępów, cyfr i łączników. Wielkość liter nie odróżnia nazw. Czas wynosi 1–1440 pełnych minut. |
| `required1`, `priority1` i analogicznie do 3 | Obowiązkowość 1 albo 0, domyślnie 0. Priorytet od 1 do 3, najwyższy 1, domyślnie numer zadania. |
| `budget`, `reserve` | Dostępny czas i minimalny zapas w minutach od 0 do 1440. Zapas domyślnie 0. Tylko suma może obejść się bez limitu. |
| `hypothetical`, `new_plan` | Wartość 1 oznacza odpowiednio wariant hipotetyczny lub rozpoczęcie od zera. Wartość 0 wyłącza daną opcję. |

Zmiana samego `budget` zachowuje czasy, obowiązkowość, priorytety, rezerwę i ewentualne założenie hipotetyczne. W obrębie planu zadania zachowują numery z pierwszej listy. Gdy model zmieni kolejność argumentów, planer przypisuje zmiany do zadań według nazw. W tej i kolejnych turach wymaga nazwy przy każdej zmianie czasu zadania, obowiązkowości lub priorytetu. Nadal można zmienić sam limit lub zapas bez podawania nazw.

Przy niejednoznacznej zmianie planer dopytuje i zachowuje cały poprzedni stan. Dotyczy to również powtórzonej etykiety, nieznanej nazwy na zajętej pozycji i mieszania przestawionych zadań z niepodpisanymi liczbami. Nieznane pola, błędne typy, powtórzone nazwy na nowej liście i wartości poza zakresem są odrzucane.

Planer odrzuca zbiory pomijające obowiązkowe zadanie lub naruszające rezerwę. Spośród maksymalnie siedmiu niepustych zestawów wybiera ten z największą liczbą zadań priorytetu 1, następnie 2 i 3. Remis rozstrzyga kolejność zgłoszenia. Najpierw wymienia obowiązkowe, w każdej grupie zachowuje kolejność priorytetów. `left_minutes` obejmuje rezerwę. Ujemna wartość w trybie sumy oznacza przekroczenie limitu.

`resolveTimePlan(args, previous)` zwraca `{state, result}`. Odpowiedź zawiera `summary` i status `ok`, `sum`, `impossible` lub `need_data`. Dla `impossible` pole `shortfall_minutes` określa dodatkowy czas potrzebny na zadania obowiązkowe i zapas. Jeżeli wszystkie zadania są opcjonalne, minimum obejmuje najkrótsze z nich i zapas.

Przed odesłaniem wyniku do Qwena [pośrednik](../../bridge/device-voice.mjs) wybiera status, treść do wypowiedzenia i numery krótkich etykiet zadań (`slots`). Pozostałe pola obliczenia zostają na PC. Bez limitu podajemy samą sumę. Jeśli model przekazał limit przy sumowaniu, w odpowiedzi warunkowo pada jego wartość. Pozwala to usłyszeć także omyłkowo przyjęty limit. Pełnego porównania z wejściem głosowym nadal brak.

Zastąpienie zestawu wymaga `new_plan: 1`. Reset tych samych nazw z pominięciem wcześniejszego wymogu lub hipotezy prowadzi do dopytania z zachowaniem planu. Nowa, odrębna lista bez samego limitu zachowuje zadania, a niepełna lista bez nazw lub czasów czyści kontekst. Zamrożony stan zastępuje poprzedni dopiero po potwierdzonym odtworzeniu. Przerwanie odrzuca oczekującą zmianę, koniec sesji usuwa całość.

Uruchom `node --test bridge/test/time-plan.test.mjs` w katalogu projektu. [Testy](../../bridge/test/time-plan.test.mjs) obejmują 1200 kombinacji limitów, priorytetów i obowiązkowych zadań oraz wszystkie sześć kolejności trzech nazw. Nie rozstrzygają, czy model poprawnie zrozumiał wypowiedź, dobrał argumenty i powtórzył wynik. Narzędzie nie wykryje przestawienia samych liczb przed pierwszą zmianą etykiet. Nazwa ma ograniczony format, ale jej znaczenia nie weryfikuje słownik. Powinna pozostać wyłącznie etykietą.

# AccessOS 0.8.1 · Lokalne wyszukiwanie obiektów

[Entity81](../app/src/main/java/pl/accessos/Entity81.kt) wybiera kandydatów z jednego odczytu pamięci osobistej. Model opisuje, czego szuka użytkownik. Telefon sprawdza typ, nazwy, cechy, bezpośrednią relację i ważność danych. Moduł nie uruchamia czynności, nie kontaktuje się z usługą zewnętrzną i nie zapisuje zapytania ani indeksu.

## Zapytanie

| Pole | Znaczenie |
|---|---|
| `kind` | Rodzaj poszukiwanej pozycji. Dozwolone wartości to `person`, `device`, `place`, `fact` oraz `any`. |
| `terms` | Do czterech alternatywnych nazw, aliasów lub opisów tego samego obiektu. Każda fraza ma od 1 do 36 jednostek UTF-16. Wystarczy jedna pasująca fraza. |
| `related` | Pełna nazwa albo alias powiązanej osoby, urządzenia lub miejsca, do 48 jednostek UTF-16. Pusty ciąg pomija ten filtr. |

Trzeba wskazać co najmniej jedną frazę lub powiązanie. Sam rodzaj nie wystarcza do przeglądu pamięci. Fraza i nazwa powiązania wymagają litery lub cyfry. Znaki sterujące i znaki ukrytego formatowania są niedozwolone.

Dla zapisanego urządzenia „Sonda” z opisem „Czujnik temperatury” powiązanego z miejscem „Piętro” można zadać takie zapytanie.

```json
{"kind":"device","terms":["termometr","czujnik temperatury"],"related":"Piętro"}
```

Powiązanie jest skierowane od kandydata do obiektu wymienionego w `related`. Moduł szuka konkretnego wpisu po pełnej nazwie lub aliasie i sprawdza jego lokalny identyfikator na liście powiązań kandydata. Nie dopasowuje nazwy do numeru wpisu, fragmentu opisu ani pośredniego sąsiada. Gdy celu relacji zabraknie, filtr nadal obowiązuje. Rodzaj `kind` dotyczy kandydata. Zapytanie nie wskazuje oddzielnego rodzaju drugiego końca relacji.

W każdej frazie muszą pasować wszystkie całe słowa w dowolnej kolejności. Najwyżej trafia pełna nazwa lub alias, potem słowa w jednej nazwie lub jednym aliasie, na końcu dopasowania korzystające także z opisu. Wyszukiwanie pomija wielkość liter, polskie znaki diakrytyczne i nadmiarowe odstępy. Model odpowiada za podanie wariantu odmiany lub synonimu. Telefon nie ma słownika intencji ani modelu wektorowego. Znalezienie sondy pozwala przypomnieć jej opis. Aktualna temperatura wymaga oddzielnego odczytu.

## Wynik i bezpieczny powrót

| Wynik | Co powinien zrobić właściciel rozmowy |
|---|---|
| Pusta lista | Sprawdzić stan pamięci. Przy wyłączonej pamięci uszanować wybór użytkownika. Przy braku dopasowania poinformować, że nie znaleziono wpisu. |
| Kilku kandydatów | Odczytać lokalnie krótkie rozróżnienie. Po jednym doprecyzowaniu można skorzystać z lokalnego wyboru albo zakończyć. Kolejność nie ustala tożsamości. |
| `Ambiguous81` | Kilka aktywnych obiektów ma podaną nazwę lub alias powiązania. Poprosić o rozróżnienie nawet wtedy, gdy tylko jeden z nich spełnia pozostałe warunki. |
| `Expired81` | Wszystkie dopasowania albo wszystkie cele relacji utraciły ważność. Poinformować o potrzebie aktualizacji. Wpis jest ważny od `changedAt` do chwili poprzedzającej `expiresAt`. Zero oznacza brak terminu końcowego. |
| `Conflict81` | Wstrzymać użycie danych. Skierować użytkownika do przeglądu sprzecznych faktów lub zgłosić niespójny stan magazynu. |
| Nieprawidłowe zapytanie | Odrzucić bez ponawiania z szerszym zakresem. |

Dwa fakty o tej samej nazwie i takim samym zbiorze powiązań z różną treścią są sprzeczne. Moduł sprawdza także aktywne fakty pominięte przez frazę zawierającą jedną z wartości. Przy ustalaniu zakresu faktu zachowuje polskie znaki, ujednolica zapis Unicode, wielkość liter i odstępy. Dwie osoby o tej samej nazwie nadal są odrębnymi kandydatami.

Nawet pojedynczy wynik jest informacją pomocniczą w rozumieniu [Evidence71](../app/src/main/java/pl/accessos/Evidence71.kt). Przed odtworzeniem lub użyciem właściciel rozmowy musi ponownie sprawdzić STOP, blokadę, profil, zgodę i rewizję magazynu, ponowić dobór z aktualnym czasem oraz zweryfikować wskazany wpis i wersję. Po zmianie danych lub przerwaniu odrzucać stary wynik. Wpis, wynik wyszukiwania i potwierdzenie użytkownika mają różne znaczenie. Nie wysyłać zawartości kandydatów, trwałych identyfikatorów ani powiązań do modelu, zdalnej syntezy lub logów.

[Testy JVM](../app/src/test/java/pl/accessos/Entity81Test.kt) sprawdzają dobór na fikcyjnych danych, konflikty, niejednoznaczność, wygaśnięcie i odrzucanie błędnych zapytań. Trafność interpretacji języka przez model, odsłuch, STOP na urządzeniu i samodzielny wybór bez wzroku wymagają osobnego sprawdzenia.

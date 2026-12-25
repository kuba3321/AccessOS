# AccessOS 0.7.0 · Jak Mila wybiera narzędzie

Osoba niewidoma określa cel po polsku. Mila ma wybrać metodę z bieżącej oferty, a telefon sprawdzić wynik przed odczytaniem go na głos. Przykładowo pomiar systemowy może pozostać na telefonie. Jeżeli odpowiedź wymaga odczytu aplikacji, Mila może zacząć od etykiety, a po stwierdzeniu braków poprosić o obraz dopuszczonego okna. Sam OCR nie daje podstaw do wykonania zależnej czynności. Przy braku wiarygodnego dowodu użytkownik powinien usłyszeć, czego nie udało się potwierdzić.

Lokalny STOP przerywa zadanie i blokuje kolejne kroki. Nie wycofa ruchu już przyjętego przez Androida. Gdy skutek pozostaje niepewny, użytkownik może zlecić świeży odczyt. Mila nie ponawia ruchu automatycznie. Osobne zasady dotyczą [korekty i wznowienia](Voice063.md), [zmiany drogi](Artemis063.md) i [ochrony obrazu](Vision063.md).

## Zakres oferty

[Rejestr](../backend42/registry70.mjs) opisuje 52 nazwy funkcji. [Katalog](../backend42/capabilities.mjs) łączy metadane z konkretnymi schematami z [planisty](../backend42/plan.mjs) i bieżącego widoku. W pojedynczym kroku dostępna jest tylko część funkcji.

| Obszar | Identyfikatory | Granica wykonania |
|---|---|---|
| Obliczenia i porada | `calculate`, `shift_clock`, `shift_date`, `give_advice` | Wynik z argumentów albo sprawdzone wskazówki. Bez dostępu do stanu telefonu. |
| Rozmowa | `choose_voice`, `resume_reading`, `end_conversation`, `refuse` | Głos z bieżącej listy, aktywna zakładka, zakończenie lub odmowa. |
| Natywne odczyty | `read_phone`, `read_sequence` | Pomiar lub odtworzenie w telefonie. Każde źródło zachowuje własną zgodę. |
| Sprawy | `notifications`, `agenda`, `gmail_read`, `proposal` | Wymagana dostępność źródła. Testowy Gmail tylko do odczytu. Propozycja wydarzenia lub przypomnienia nie potwierdza zapisu. |
| Planowanie i start | `android_control`, `use_android`, `plan_android`, `request_review` | Podpisana Pracownia lub aplikacje z zakresu telefonu. Ponowna ocena pozostaje wewnętrznym sygnałem serwera. |
| Nawigacja | `open`, `back`, `home`, `wait`, `defer`, `abort` | Bieżące przejścia i podcele. Czekanie i odroczenie nie zamykają podcelu. |
| Drzewo dostępności | `click`, `long`, `scroll`, `up`, `down`, `left`, `right`, `done` | Tylko udostępnione operacje i elementy. Po ruchu potrzebna jest nowa obserwacja. |
| Zmiana wartości | `set_text`, `progress`, `toggle` | Zgoda na konkretną zmianę. Telefon weryfikuje wartość pola, suwaka lub przełącznika. |
| Obraz | `vision`, `read_image`, `read_chart` | Osobna zgoda. Sprawdzenie obrazu, obszaru albo wysokości słupków. Zakaz zdjęć w profilu sieciowym. |
| Gesty | `tap`, `swipe_up`, `swipe_down`, `swipe_left`, `swipe_right`, `drag_slider` | Jedna potwierdzona operacja w sprawdzonym obszarze. Położenie uchwytu nie dowodzi wartości w jednostkach aplikacji. |
| Głos w zadaniu | `cancel`, `pause`, `status`, `correct`, `unclear`, `resume`, `confirm`, `reject` | Stan zadania wyznacza listę. Mowa nakładająca się na zapowiedź wyklucza zgodę, odmowę oczekującej czynności i wznowienie. Nadal można anulować zadanie. |

## Od katalogu do sprawdzonej propozycji

1. `catalog(tools)` opisuje przekazane przez kod serwera schematy. Wersja `catalog(tools,input)` dodatkowo ustala dostępność w kontekście zadania. Wpis zawiera identyfikator, opis, parametry, typ i pole wyniku, metodę, wymagany dostęp, ryzyko, potwierdzenie, anulowanie, sposób weryfikacji, ograniczenia i dostępność. Nieznana lub powtórzona nazwa przerywa budowę listy.
2. `offer70(input,body)` zachowuje tylko dopuszczone pozycje. Dla ekranu porównuje schemat ze schematem zbudowanym dla tej obserwacji, włącznie z identyfikatorami węzłów i aplikacji. Tworzy osobną, niemodyfikowalną kopię listy funkcji. Reguły doboru metody trafiają do istniejącej wiadomości systemowej, a krótkie warunki do opisów funkcji. Dane z ekranu i treść polecenia pozostają poza tymi regułami.
3. Model ma rozważyć cały cel, zakres ujawnianych danych, ryzyko i siłę dowodu. Preferuje wiarygodne bezpośrednie API. W aplikacji zaczyna od drzewa, w razie potrzeby korzysta z obrazu i OCR, a gest wybiera na końcu. Po braku postępu może wybrać inną dostępną metodę, o ile nie obchodzi w ten sposób odmowy. Rejestr nie dopasowuje słów polecenia do narzędzia.
4. `assertOffered70(body,call)` sprawdza **ofertę tej próby**, wymagane klucze, typy, listy dopuszczalnych wartości, zakresy, długości, unikatowość odczytów i strukturę planu. Odrzuca powtórzone klucze także w obiektach zagnieżdżonych. Błędne argumenty obliczeń i zbyt długa porada zachowują ścieżkę bezpiecznej odmowy. Inne naruszenia schematu przerywają generowanie. Osobne dekodery nadal sprawdzają m.in. daty, zależności planu i geometrię prostokąta.
5. To wciąż propozycja. Telefon odpowiada za bieżącą zgodę, STOP, zgodność okna, potwierdzenie i rzeczywisty dowód skutku. Nowa obserwacja wymaga nowej oferty. Metadane serwera nie nadają uprawnień systemowych.

`read_sequence` wymaga `agent70` i początkowej fazy zadania. Musi połączyć co najmniej dwa różne źródła. Przyjmuje od dwóch do czterech różnych identyfikatorów. Oprócz pól telefonu z czasem `now`, `first` lub `last` dopuszcza za odpowiednią zgodą `agenda.today`, `agenda.tomorrow`, `agenda.after_tomorrow`, `notifications.all`, `notifications.important` i `notifications.calls`. Wyklucza treść powiadomień w trybie `read`, pocztę i zapis.

Na systemach poniżej Android API 31 klient 0.7.0 ogranicza ofertę przez `X-Mila-Restrictions: no-call-category`. Serwer usuwa osobny odczyt nieodebranych połączeń także z planu łączonego. Przy sygnale o braku postępu serwer zmienia kolejność dostępnych metod. Może wyróżnić dozwolony obraz lub powrót do innej drogi. Lista uprawnień pozostaje ta sama.

`request_review` może włączyć wyłącznie planista w ramach możliwości serwera. Sygnał określa złożoność, niepewność lub przeszkodę. Nie trafia do telefonu jako akcja. Nie jest oferowany podczas głosowego sterowania zadaniem.

## Rozszerzenia i granice odbioru

W tej zmianie nie podłączono zewnętrznego API ani serwera MCP. Dodanie źródła wymaga jawnego wpisu dla konkretnej operacji, sprawdzenia dostawcy i zakresu danych, zgody na odbiorcę, ustalenia kosztu, ograniczonego schematu, reguły dostępności oraz dekodera z kontrolą skutku i anulowania. Nazwa zwrócona przez dostawcę nie rejestruje narzędzia.

[Testy rejestru](../backend42/tools70.test.mjs) używają fikcyjnych danych i lokalnych schematów. Sprawdzają granice uprawnień i dekodowania. Trafność doboru metody przez model, szybkość, odsłuch, współpraca z TalkBackiem i zachowanie na urządzeniu pozostają do odrębnego odbioru.

# Mila 0.4.5. Start, rozmowa i odzyskanie kontroli

## Zadanie

Użytkownik może zapytać o telefon po polsku, przerwać odpowiedź jednym dotknięciem i wrócić do ekranu startowego. Przy odmowie mikrofonu wybiera **Sprawdź telefon**. Dostaje wówczas odczyt na głos, a STOP na środku przerywa mowę. Mikrofon pozostaje wyłączony.

W [menu 0.4.4](../dowody/0.4.4/menu.png) diagnozy rozdzielały cienkie linie. W źródłach 0.4.4 nagłówek „Mila Live” nie rozróżniał sposobu pracy, a w rozmowie z aplikacji osobne przyciski STOP znajdowały się na tle i w panelu. Nowy projekt utrzymuje pozycję głównej akcji, wprowadza polski opis trybu oraz grupuje wejścia do telefonu, głosu i ustawień. W rozmowie uruchomionej z aplikacji pozostaje jeden aktywny węzeł STOP. Asystent otwierany nad inną aplikacją zachowuje swój zwijany panel.

## Projekt i źródła

W prywatnym szkicu Figma „Mila • rozmowa i ustawienia 0.4.5” powstało 14 edytowalnych ekranów i 34 połączenia. Odczytano kierunki wszystkich przejść, w tym 9 przycisków STOP, i obejrzano render startu oraz połączenia. Użyto własnych kształtów i fikcyjnych tekstów. Nie przesyłano kodu aplikacji, zrzutów urządzenia, próbek mowy ani danych użytkownika. Bez publikacji, udostępniania i generacji płatnych zasobów. Adres szkicu przekazano właścicielowi poza repozytorium.

Makieta demonstruje sekwencję stanów z umownymi odstępami, powrót z odczytu do domu i zatrzymanie próbki na ekranie głosu. Nie nagrywa, nie wykonuje poleceń, nie odtwarza dźwięku i nie łączy się z serwerem. Szczegóły list, przycisków i ułożenia treści w Androidzie zależą od rozmiaru okna i czcionki. W aplikacji nie ma automatycznego pokazu kolejnych stanów.

Mobbin odmówił wyszukiwania ścieżki rozpoczęcia rozmowy z asystentem, gdyż wymaga płatnego planu. Nie pobrano żadnego wzorca. Punktem odniesienia były [obsługa mikrofonu i diagnostyki z 0.4.4](../dowody/0.4.4/README.md), [próba przerwania](../tools/Starts043.py) i [regresja odmowy zgody](../tools/Permission043.py). Hipoteza do sprawdzenia bez wzroku jest prosta. Zachowanie środka jako miejsca zatrzymania oraz odrębna, nazwana kontrolka zgody na rozmowę online powinny ograniczyć pomyłki przy szybkim powrocie.

## Zachowanie i dostępność

| Sytuacja | Co widzi i słyszy użytkownik | Przerwanie i powrót |
| --- | --- | --- |
| Start lokalny | „Lokalnie”, „Tu Mila”, instrukcja, Mów i przykładowe pytanie. Po powitaniu na pierwszym planie pozostaje środek ekranu. | STOP przerywa powitanie. Mów wymaga nowego gestu. |
| Brak mikrofonu | Opis przycisku „Mów. Poproś o dostęp do mikrofonu”. Po decyzji Androida aplikacja przekazuje instrukcję. | Przyznanie uprawnienia wymaga później ponownego naciśnięcia. Przy odmowie pozostają ustawienia i menu odczytów. |
| Skonfigurowana rozmowa online | „Online” oznacza wybór ścieżki połączenia. Etykieta nie potwierdza łączności. Najpierw Mila mówi o odbiorcach tekstu, a mikrofon jest wyłączony. | STOP jest pośrodku. Dopiero po zapowiedzi oddzielne Mów może rozpocząć rozmowę. Dostępny pozostaje wybór „Rozmawiaj bez internetu”. |
| Rozmowa | Ekran wyświetla stan podany przez koordynatora. „Słucham lokalnie” zachowuje pełną nazwę. „Słucham”, „Analizuję”, „Sprawdzam”, „Wykonuję” i „Odpowiadam” są odrębne. Krótkie etapy mogą nie zająć pełnej klatki. Gotowość mikrofonu sygnalizuje podwójna wibracja. | STOP reaguje przy początku dotknięcia. W obszarze rozmowy zatrzymuje też wolne miejsce. Zakończenie zwraca do aplikacji. Błąd lub utrata wyjścia dźwięku nie uruchamia kolejnej rozmowy. |
| Połączenie Mili | W wydaniu lokalnym nie ma nieaktywnego formularza. Zapisany kod można usunąć. W wydaniu z adresem dostępne są opisane pola, zgody i przycisk sprawdzenia. | Podczas sprawdzania w nagłówku pojawia się osobny STOP. Przerwanie czyści pole kodu i unieważnia odpowiedź klienta. Usunięcie zapisanego kodu jest wtedy ukryte. Wynik lub odmowę pokazuje tekst dostępny dla czytnika. |

W [widoku rozmowy](../app/src/main/java/pl/accessos/MilaFrontFace.kt) kolejność dostępności preferuje STOP przed nagłówkiem stanu, potem tryb. Przy oczekiwaniu dochodzi przycisk Mów. STOP i Mów są odrębnymi obiektami. Przycisk mikrofonu odrzuca zbyt wczesny gest, a ukryty STOP odrzuca spóźnione wywołanie. Główny przycisk ma minimalną wysokość 72 dp, skróty 62 dp, przyciski ikonowe co najmniej 48 dp. Zmienny nagłówek nie wymusza odczytu każdego etapu równocześnie z mową Mili. Grafika i wskaźnik poziomu nie są celami fokusu. Odczyt statusu konfiguracji używa regionu dostępności `POLITE`. Ten ekran nie uruchamia własnej syntezy.

Kolory [interfejsu](../app/src/main/java/pl/accessos/IceStyle.kt) dają obliczony kontrast etykiet na głównych przyciskach około 12,96 do 1 dla Mów i 10,11 do 1 dla STOP. Jasny opis na karcie ma 9,23 do 1. Test sprawdza wartości kolorów przed nałożeniem efektów systemowych. Dodatkowe wskazówki to polskie nazwy, ikona mikrofonu i pełny kwadrat zatrzymania.

[Splot linii](../app/src/main/java/pl/accessos/MilaSculpture.kt) jest nieruchomy na ekranie gotowości. Zmiana stanu może jednorazowo przestawić linie w ciągu 440 ms. Wskaźnik mikrofonu w rozmowie z aplikacji reaguje na bieżący poziom tylko podczas słuchania. Kod nie zapisuje próbek. Po 120 ms bez nowej wartości wskaźnik wygasa. Wyłączenie animatorów systemowych zatrzymuje ruch i zostawia nazwy oraz przyciski. Przy małym oknie lub dużej czcionce aplikacja upraszcza oprawę.

Projekt kompiluje się dla Android SDK 36, minimum 28. Context7 zwrócił aktualny opis [ValueAnimator.areAnimatorsEnabled](https://developer.android.com/reference/android/animation/ValueAnimator#areAnimatorsEnabled()) z zastrzeżeniem, że nie potwierdza migawki dokumentacji dla wersji 36. Interfejs pozostaje w natywnych widokach Androida, bez nowej biblioteki.

## Próby i ograniczenia

- Lokalnie [sześć testów JVM](../app/src/test/java/pl/accessos/MilaPresentationTest.kt) pokrywa tryb rozmowy, ruch, wygaszanie poziomu, kontrast i decyzje o dostępności kontrolek serwera. Przed poprawką testy ujawniły reakcję na sygnał przy wyłączonych animacjach, brak rozróżnienia trybu, zbędny formularz i brak STOP podczas sprawdzania.
- W osobnej kopii na bazie `003ff70` po zmianach widoków wykonano 346 testów JVM bez pominięć i błędów, kompilację Kotlin wariantów QA i pilot oraz lint debug. Lint zgłosił 0 błędów i 5 ostrzeżeń. Trzy dotyczą konstruktorów widoków tworzonych z kodu, w tym nowy widok rozmowy. Dwa dotyczą tekstów narzędzia WalkPanel.
- Do powtórzenia na izolowanym AVD 5574 przez osobę prowadzącą odbiór. Otworzyć aplikację przy wyłączonej sieci. Sprawdzić stan z i bez mikrofonu, odczyt telefonu, STOP pośrodku przy punkcie (540, 1170), powrót do Mów i brak ponownego startu z końcówki gestu. Porównać nagranie z rzeczywistym stanem urządzenia. Oddzielnie przejść ustawienia z większą czcionką, w poziomie i przy wyłączonych animacjach. Dla odbioru widoków stosować atrapę QA, bez zapisu kodu lub nagrywania chronionego okna. [Odrębne próby Qwena i zintegrowanego pilota](../dowody/0.4.5/README.md) przeprowadził koordynator.
- Wyniki powyżej dotyczą widoków w osobnej kopii oraz inspekcji semantyki. Nie przeprowadzano w tej części pracy prób urządzenia, TalkBacka ani odsłuchu. W razie regresji można cofnąć osobne zmiany widoków i ustawień razem z odpowiadającymi im testami, zachowując istniejące profile i preferencje.

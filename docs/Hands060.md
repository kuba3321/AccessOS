# Android Control 0.6.0 · odczyt i wykonanie jednego ruchu

Osoba niewidoma prosi Milę po polsku o odszukanie informacji w dozwolonej aplikacji. Koordynator ma przeczytać potwierdzony wynik lub powiedzieć, dlaczego przerwał pracę. Przycisk STOP pozostaje dostępny w osobnym panelu. Po utracie panelu lub zmianie okna użytkownik odzyskuje kontrolę i może rozpocząć nowe zadanie.

## Granice wykonania

- [Hands60](../app/src/main/java/pl/accessos/Hands60.kt) pracuje od Androida 14 (API 34) na odblokowanym, włączonym ekranie. Potrzebuje wyłączonej pamięci podręcznej usługi. Koordynator odpowiada za zgodę, tożsamość aplikacji, zakres zadania, aktywność STOP, numer kroku, odrzucanie chronionych okien i potwierdzanie operacji. Drzewo samo nie dowodzi braku ochrony FLAG_SECURE. Zakres musi wykluczać logowanie, prywatne konta i płatności.
- Metadane okien muszą wskazać własny panel i jedną aktywną aplikację z fokusem. Dozwolone jest tło dialogu z tego samego pakietu albo pasywna podpowiedź wskazująca aktywnego rodzica. Systemowe paski mieszczące się przy krawędzi są pomijane. Klawiatura, obcy panel, podział ekranu i obraz w obrazie powodują odmowę. Kod nie przegląda ich zawartości.
- Odczyt zatrzymuje się przed tekstem pola hasła, adresu e-mail lub węzła oznaczonego przez Androida jako wrażliwy. Węzły pochodzą z aktywnego okna. Sprawdzane są także niewidoczne dzieci. Maksymalnie 512 odwiedzonych węzłów i 160 pozycji w obserwacji. Przekroczenie limitu lub brak dziecka przerywa odczyt.
- Każde ID, od `n01` wzwyż, dotyczy jednej obserwacji. Etykieta bez akcji może służyć jako dowód. Stan może zawierać ID najbliższego widocznego w indeksie rodzica. Prostokąty mają współrzędne w pikselach całego ekranu z początkiem w lewym górnym rogu. Prawa i dolna granica są wyłączne.
- [Walidacja](../app/src/main/java/pl/accessos/Hands60Policy.kt) wymaga ponownego odczytu. Zmiana numeru rewizji, celu, rozmiaru lub układu unieważnia ruch. Przy akcji na węźle dopuszczalna jest zmiana samej etykiety pasywnego TextClock lub Chronometer poza celem. Przy `tap`, `back` i `home` wymagany jest identyczny widok.
- `click`, `long`, `toggle`, `up`, `down`, `left`, `right`, `set_text` i `progress` wymagają ID oraz dostępnej akcji Androida. `toggle` wykonuje pojedyncze kliknięcie. `set_text` zastępuje tekst bez schowka. `progress` korzysta z zakresu kontrolki. W przypadku logicznego przewijania bez sygnału kierunku przyjęto pion, z wyjątkiem HorizontalScrollView. Skutek wymaga sprawdzenia.
- `tap` wymaga osobnego sprawdzenia świeżości obrazu przez koordynatora. Cały prostokąt musi leżeć w aktywnym oknie i poza panelem, podpowiedzią oraz obszarem systemowym. Zlecenie gestu do Androida nie potwierdza jego skutku. Brak automatycznej powtórki.

## Sprawdzenie

[Testy JVM](../app/src/test/java/pl/accessos/Hands60Test.kt) obejmują skład okien, wrażliwe pola, powtarzające się etykiety, zmianę rewizji i geometrii, zegar, obszar gestu, argumenty operacji i zakres suwaka. W odrębnym drzewie zmian przeszło 9 testów tego modułu i 485 łącznie. Testy dotyczą walidacji. Osobnej próby na urządzeniu wymagają rzeczywista lista okien, dostępność przycisku STOP, odczyt drzewa, dotyk, fokus, odsłuch oraz efekt ruchu. Bez próby z TalkBackiem.

Projekt kompiluje się z SDK 36. Odniesienia do API sprawdzone przez Context7 w bieżącej dokumentacji Androida, bez wskazania konkretnej rewizji SDK przez usługę. [AccessibilityNodeInfo](https://developer.android.com/reference/kotlin/android/view/accessibility/AccessibilityNodeInfo) · [AccessibilityService](https://developer.android.com/reference/kotlin/android/accessibilityservice/AccessibilityService) · [Wnioski z audytu ARTEMIS](Artemis050.md).

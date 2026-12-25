# Ochrona obrazu i sprawdzenie celu w 0.6.3

Osoba niewidoma może poprosić po polsku o odczyt lub działanie w dopuszczonym oknie testowym. Mila zaznacza niepewność odczytu z obrazu. Przed gestem użytkownik słyszy opis i decyduje o jednej operacji. Po odmowie ochrony obrazu albo braku dowodu zmiany powinien usłyszeć, że Mila przerwała zadanie. Może poprosić o nowy odczyt. Lokalny STOP blokuje kolejne kroki. Ruchu już przyjętego przez Androida nie można w ten sposób wycofać.

## Co dzieje się przed kompresją

1. [Vision60](../app/src/main/java/pl/accessos/Vision60.kt) nadal wymaga uprawnienia do konkretnego okna, zgodnych wymiarów i aktywnej sesji. [Mask62](../app/src/main/java/pl/accessos/Mask62.kt) zachowuje blokady logowania, ryzykownych opisów i błędnych granic z [wersji 0.6.2](Vision062.md).
2. Na wątku kodowania [Pixel63](../app/src/main/java/pl/accessos/Pixel63.kt) oblicza lokalny skrót całego oryginału i przekazuje kolejne wiersze do [analizy krawędzi](../app/src/main/java/pl/accessos/Pixel63Scan.kt). Analiza mierzy skok co najmniej 32 poziomów w dowolnym kanale ARGB między sąsiednimi pikselami. Liczy krawędzie w obu kierunkach w komórkach o boku od 1 do 4 pikseli i łączy sąsiadujące komórki w kontury. Wiersze robocze, liczniki i kolejka konturów są zerowane po użyciu. Kod nie zapisuje zdjęć na dysku.
3. Rząd co najmniej czterech podobnie rozmieszczonych znaków, również z jedną szerszą przerwą po trzecim lub dalszym znaku, dostaje czarną maskę z marginesem. Filtr uwzględnia też część zlewających się znaków. Gęsta macierz, trzy zagnieżdżone znaczniki narożne w kształcie litery L, równoległe paski lub trzy wyrównane rzędy przypominające klawiaturę powodują odrzucenie całego obrazu. Powyżej 1200 konturów albo 96 dodatkowych stref dalsza obróbka również się zatrzymuje.
4. Dla opisów nachodzących na maski pikseli filtr [Disclosure62](../app/src/main/java/pl/accessos/SecureIdentity62.kt) wyszukuje kopie w innych węzłach. Telefon zasłania wskazane obszary i ogranicza listę dostępnych opisów. Maska z drzewa i strefy z obrazu obowiązują **przed skalowaniem i JPEG**, także przy pustym drzewie. Źródłowe współrzędne stref i skrót oryginału zostają w procesie aplikacji.

## Późniejsze sprawdzenia

[Ground60](../app/src/main/java/pl/accessos/Vision60Ground.kt) sprawdza region na obu zdjęciach. Różne maski, błędna geometria albo przecięcie z choć jednym zakrytym pikselem uniemożliwiają potwierdzenie. Przy dopasowaniu etykiety do przycisku kontrola obejmuje też całe pole przycisku. [Visual61](../app/src/main/java/pl/accessos/Visual61.kt) sprawdza maski w kontroli aktualności, przed gestem oraz przy ocenie skutku. Dla niestandardowego suwaka różnica wycinka może jedynie uzasadnić osobne sprawdzenie położenia uchwytu. Zmiana koloru lub przesunięcie tła nie dowodzą osiągnięcia wartości.

## Granice ochrony

To heurystyka geometryczna. Może przeoczyć słaby kontrast, pismo odręczne, nietypowy odstęp, treść na zdjęciu, obrócone kody albo prywatną pojedynczą ikonę. Może zakryć zwykły tekst, część wykresu lub rząd przycisków. Nie dekoduje danych, nie potwierdza bezpieczeństwa całego ekranu i nie uprawnia do obsługi logowania. Nie chroni wstecznie etykiet wcześniej ujawnionych na podstawie drzewa. Nadal obowiązują odrębne zgody i zakaz przekazywania zdjęć w profilu sieciowym.

[Dziesięć testów JVM](../app/src/test/java/pl/accessos/Pixel63Test.kt) wykorzystuje wyłącznie sztuczne wiersze pikseli i fikcyjne węzły. Obejmują maskowanie oraz odmowę przed kompresją, kopię opisu, niezmienny wycinek suwaka, zmianę stref i skrajne przecięcie celu. Nie sprawdzono Androidowego kodowania JPEG, trafności na ekranach aplikacji, czasu analizy na telefonie, odsłuchu ani współpracy z TalkBackiem. Ta zmiana nie steruje fokusem ani gestami czytnika.

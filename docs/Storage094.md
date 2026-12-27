# Pamięć lokalna 0.9.4

W prywatnym pilocie jeden właściciel korzysta z pamięci we własnym profilu Androida. Pamięć i nauka są domyślnie wyłączone. Zmiana formatu nie włącza żadnej funkcji ani nie odnawia zgód. Każde użycie danych nadal wymaga bieżącego uprawnienia. Identyfikatory, aliasy, powiązania, sprawy i wyniki pozostają na telefonie.

## Obsługa bez wzroku

W edytorze można dodawać pola aliasów i przechodzić między stronami powiązań po 12 pozycji. Stan zaznaczeń zostaje do końca edycji. Ekran podaje zakres i liczbę wybranych pozycji. Przed zapisem użytkownik odsłuchuje całość i osobno potwierdza. STOP przerywa odsłuch i zamyka ekran. Przy zbyt dużym wpisie można usunąć część aliasów lub powiązań. Zbyt szerokie wyszukiwanie wymaga doprecyzowania.

Po przerwaniu zapisu lub braku potwierdzenia należy ponownie otworzyć pamięć i sprawdzić wynik. Przy problemie z odczytem warto odblokować telefon, sprawdzić wolne miejsce i skorzystać z ponownej próby. **Wyczyszczenie trwale usuwa dane.** To oddzielna, świadomie potwierdzana operacja.

## Rozmiar i wyszukiwanie

[Wiersze](../app/src/main/java/pl/accessos/MemoryRows94.kt) mają wersję formatu strony, typ i identyfikator właściciela wpisu. Wpis zachowuje wersję zmiany i termin ważności. Każdy alias i każde powiązanie zajmują osobny wiersz w kolejności z formularza. Wpis i jego wiersze zależne mieszczą się na jednej stronie. Nadal obowiązują unikalność nazw w obrębie wpisu, poprawność celu powiązania i kontrola treści. Usunięcie lub wygaśnięcie celu usuwa także przychodzące powiązania i zmienia wersje zależnych wpisów.

| Dane | Budżet |
| --- | --- |
| Wpis z aliasami i powiązaniami | 4096 bajtów łącznie z identyfikatorami, typami, polami długości i czasem |
| Dane wierszy na stronie | 32 KiB plus 4 bajty wersji przed szyfrowaniem |
| Wszystkie wiersze osobiste | 1 MiB |
| Wynik jednego wyszukiwania | Do 64 trafień i 64 KiB wierszy przed rozwinięciem nazw celów |
| Pytanie | Do czterech wyrażeń oraz jedno powiązanie |
| Doświadczenia, sprawy i procedury | [Dotychczasowe budżety](Storage082.md), oddzielnie od wpisów osobistych |

Rozliczamy faktyczny rozmiar binarny wraz z długością tekstu w kodowaniu `writeUTF`. Przekroczenie budżetu odrzuca całą zmianę. [Wyszukiwarka](../app/src/main/java/pl/accessos/Entity81.kt) odrzuca zbyt wiele dopasowań zamiast wybierać ich podzbiór. Sprawdza sprzeczności również w innych żywych faktach tego samego zakresu. Indeksy identyfikatorów i zakresów powstają tylko w pamięci procesu. Odczyt i walidacja nadal obejmują cały zbiór. Zmiana rozmiaru lub usunięcie wpisu może przesunąć granice kolejnych stron. Czas operacji przy maksymalnym zapełnieniu pozostaje do sprawdzenia na urządzeniu.

## Zapis i migracja

[Warstwa Androida](../app/src/main/java/pl/accessos/MemoryDisk80.kt) zachowuje prywatny katalog `noBackupFilesDir`, wykluczenia kopii i transferu oraz oddzielny klucz AES-256 w Android Keystore. W projekcie obowiązują API 28–36. [Ograniczenia klucza po zmianie blokady](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder#setUnlockedDeviceRequired(boolean)) i [zasady poprzedniego magazynu](MemoryDisk080.md) nadal mają znaczenie. Nie ma zapasowego klucza. Utrata klucza uniemożliwia odzyskanie danych.

1. [Magazyn](../app/src/main/java/pl/accessos/MemoryPages94.kt) otwiera wyłącznie zatwierdzony `memory80.bin`. Podczas pierwszego odczytu formatu 80 albo 83 sprawdza poprzednią paczkę. Przed zmianą [Memory80](../app/src/main/java/pl/accessos/Memory80.kt) dodatkowo sprawdza dane aplikacji, procedur i spraw. Gdy brak plików i klucza, sam odczyt niczego nie tworzy.
2. Nowy manifest w formacie 94 zawiera ustawienia, zgody, bloki historyczne, rewizję i uporządkowaną listę losowych identyfikatorów stron. Nie zawiera jawnego indeksu. Nowe lub zmienione strony otrzymują nowe losowe nazwy. Niezmienione strony w tej samej pozycji można wykorzystać ponownie. [AES-GCM](https://developer.android.com/privacy-and-security/cryptography) chroni osobno manifest i każdą stronę. Dodatkowe dane uwierzytelniane wiążą stronę z jej identyfikatorem. Na dysku mogą być widoczne rozmiary, liczba i czas zmian plików.
3. [Transakcja](../app/src/main/java/pl/accessos/MemoryCipher80.kt) porównuje poprzedni manifest z tym odczytanym w tej operacji. Po zapisaniu i synchronizacji plików oraz katalogu odczytuje i odszyfrowuje strony, porównuje każdy element z pełnym stanem i sprawdza zawartość roboczego manifestu. Po końcowej kontroli sesji, uprawnień i blokady następuje atomowa podmiana `memory80.bin.new` na `memory80.bin` oraz synchronizacja katalogu.
4. Przed podmianą błąd zapisu, cofnięcie dostępu, blokada lub niezgodność danych pozostawia dotychczasową wersję aktywną. Po podmianie błąd synchronizacji oznacza niepewny wynik. Ponowny odczyt wybiera wyłącznie prawidłowy manifest, nigdy plik roboczy ani dawną wersję. Po potwierdzeniu trwałości usuwa nieużywane strony i pozostałości przerwanej migracji. Brak lub podmiana aktywnej strony blokuje odczyt. Nie ma automatycznego powrotu do cofniętych zgód.
5. Świadome pełne wyczyszczenie obejmuje klucz, manifest, plik roboczy oraz wszystkie strony, także osierocone. Częściowy błąd oznacza brak potwierdzenia. Rozwiązanie nie zapewnia fizycznego nadpisania nośnika ani wykrycia przywrócenia kompletnego, poprawnie uwierzytelnionego starego zestawu z tym samym kluczem.

`Memory80.invalidateSession()` unieważnia uchwyty rewizji, oczekujące operacje i wyniki bez operacji dyskowych. Zmiana epoki o dwa odróżnia koniec sesji od pojedynczego zapisu. Instancja panelu powinna anulować odsłuch i usunąć aktywny widok. Nadal należy sprawdzać bieżącą sesję oraz dostęp przed każdym użyciem już przekazanego wyniku.

## Powrót i weryfikacja

Stary kod nie odczyta manifestu 94. Po ukończonej migracji zachowanie danych wymaga wersji obsługującej format 94. Brak automatycznej migracji wstecz. Nie podmieniaj ręcznie manifestu ani stron. Przed powrotem do starszej aplikacji z utratą pamięci właściciel musi świadomie zatwierdzić jej wyczyszczenie w nowszej wersji.

[Testy migracji](../app/src/test/java/pl/accessos/MemoryPages94Test.kt) korzystają z syntetycznych wpisów, tymczasowych plików i dostawcy JVM. Obejmują oba formaty, błędy synchronizacji, uszkodzenia manifestu i strony, zmianę zgody, blokadę, przerwany zapis oraz ponowne otwarcie. [Testy danych](../app/src/test/java/pl/accessos/Memory94Test.kt) sprawdzają rozmiar, aliasy, relacje, zakres odpowiedzi i uchwyty sesji. Na [emulatorze Android 16](../dowody/0.9.4/README.md) potwierdzono migrację 83 z użyciem Android Keystore, odczyt nowego formatu oraz odmowę po utracie uprawnienia. Na telefonie pozostają do sprawdzenia zachowanie jego magazynu kluczy, rzeczywiste przerwanie procesu, brak miejsca, zachowanie po restarcie i blokadzie, transfer danych, odsłuch, fokus i STOP. Nie wykonano prób TalkBacka.

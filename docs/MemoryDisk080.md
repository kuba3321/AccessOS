# Pamięć lokalna 0.8.0

Jedna paczka zawiera najwyżej 256 KiB danych przed zaszyfrowaniem. Aplikacja zastępuje cały stan jedną operacją. Przy tym limicie wystarczają plik docelowy i zaszyfrowany plik roboczy. Nie powstają baza SQLite, dziennik transakcji, kopia poprzedniej wersji ani indeks na dysku.

## Granice dostępu

[MemoryDisk80](../app/src/main/java/pl/accessos/MemoryDisk80.kt) sprawdza pierwsze odblokowanie profilu, bieżącą blokadę telefonu i ekran blokady. Wymaga zwykłej przestrzeni aplikacji dostępnej po odblokowaniu. Sprawdza blokadę ponownie przed oddaniem odszyfrowanej treści i tuż przed podmianą pliku. Odmowa lub błąd kończą się wyjątkiem `IOException` bez opisu i przyczyny. Magazyn niczego nie loguje.

Klucz AES-256 w Android Keystore jest oddzielny od parowania. Ma włączone `setUnlockedDeviceRequired(true)`. Projekt wymaga API 28 lub wyższego i kompiluje się dla API 36. **Na Androidzie 12–14** brak bezpiecznej blokady może uniemożliwić zapis. Usunięcie blokady może trwale usunąć klucz, a słabsza biometria może nie wystarczyć do ponownego odczytu. Po utracie klucza wpisów nie da się odzyskać. Aplikacja nie przechodzi automatycznie na słabszą ochronę. [Ograniczenia według Android Developers](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder#setUnlockedDeviceRequired(boolean))

Pliki trafiają wyłącznie do prywatnego [noBackupFilesDir](https://developer.android.com/reference/android/content/Context#getNoBackupFilesDir()). Dodatkowo pozostają [wyłączenia kopii i transferu](../app/src/main/res/xml/data_extraction_rules.xml) oraz [ustawienia manifestu](../app/src/main/AndroidManifest.xml). Nie sprawdzono przenoszenia danych przez narzędzia producentów.

## Zapis, awarie i kasowanie

[MemoryCipher80 i MemoryFile80](../app/src/main/java/pl/accessos/MemoryCipher80.kt) odpowiadają za następujące operacje.

- `read()` zwraca `null` tylko przy braku pliku, pliku roboczego i klucza. Plik bez klucza, klucz bez pliku, nadmiarowe bajty, uszkodzenie lub nieobsługiwana wersja oznaczają błąd. Odczyt niczego nie tworzy ani nie naprawia. Nigdy nie wznawia zapisu z pliku roboczego.
- `write(data)` najpierw sprawdza integralność istniejącej paczki. Nowa paczka ma czterobajtowy nagłówek wersji uwierzytelniony jako AAD, nowy 12-bajtowy wektor inicjujący od dostawcy, szyfrogram i 16-bajtowy znacznik. Stosuje [AES/GCM/NoPadding](https://developer.android.com/privacy-and-security/cryptography). Rozmiar i czas zmiany pliku mogą być widoczne dla systemu.
- Po zapisaniu i synchronizacji `memory80.bin.new` następuje [atomowa podmiana](https://developer.android.com/reference/java/nio/file/Files#move(java.nio.file.Path,java.nio.file.Path,java.nio.file.CopyOption...)) pliku `memory80.bin` w tym samym katalogu, a potem [synchronizacja katalogu](https://developer.android.com/reference/android/system/Os#fsync(java.io.FileDescriptor)). Niedostępność atomowej podmiany przerywa operację. Błąd po podmianie może oznaczać, że nowy stan już obowiązuje. Przed kolejnym użyciem trzeba ponownie go odczytać. Nie ponawiać zapisu automatycznie.
- Po świadomym potwierdzeniu przez użytkownika `wipe()` próbuje osobno usunąć klucz pamięci oraz oba pliki i zsynchronizować katalog. Działa również przy uszkodzonym pliku. Nie wymaga odszyfrowania. Przy częściowym niepowodzeniu nie ogłaszać sukcesu. Użytkownik może ponowić kasowanie. Operacja nie obejmuje danych wcześniej przekazanych innym usługom.

## Integracja i odbiór

Jeden właściciel w procesie szereguje odczyt, zmianę i zapis poza wątkiem interfejsu. Odpowiada za sprawdzenie uprawnień, wersji danych i STOP, wyzerowanie buforów po użyciu oraz przerwanie odtwarzania i unieważnienie wyników po blokadzie. Przy nieudanym odczycie nie wolno po cichu tworzyć pustej pamięci. Osoba korzystająca z Mili powinna usłyszeć, że pamięć jest niedostępna, i mieć dostęp do ponownej próby, anulowania oraz osobno potwierdzanego usunięcia. Sam plik nie chroni przed przywróceniem starszego, poprawnie uwierzytelnionego szyfrogramu z tym samym kluczem.

[Testy JVM](../app/src/test/java/pl/accessos/MemoryDisk80Test.kt) korzystają z lokalnych plików tymczasowych, standardowego dostawcy kryptografii JVM i fikcyjnego stanu blokady. Obejmują limit, integralność, zmianę i niedostępność klucza, przerwanie przed podmianą, błąd po podmianie i częściowe kasowanie. Nie są próbą na urządzeniu. Na Androidzie pozostaje sprawdzić Keystore, restart i blokadę w trakcie pracy, synchronizację katalogu, transfer danych oraz dostępność całego przepływu.

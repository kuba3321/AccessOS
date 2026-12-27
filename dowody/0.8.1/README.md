# AccessOS 0.8.1 · Pamięć osób, miejsc i urządzeń

Lokalny pilot przed wdrożeniem. [Decyzja architektoniczna](../../docs/adr/0026-memory-081.md) · [Ochrona](../../docs/MemoryDisk080.md) · [Wyszukiwanie](../../docs/Entity081.md) · [Zakres serwera i kalkulacja](../../docs/Backend081.md).

## Co można wybrać

W Ustawieniach otworzyć Pamięć Mili. Włączyć pamięć osobistą po odsłuchaniu zakresu. Pamięć domyślnie pozostaje wyłączona. Do panelu lokalnego nie jest wymagane połączenie z chmurą.

- Wybrać standardowe tempo lokalnego odczytu, wolniejsze lub szybsze o 15%. Ustawienie dotyczy lokalnych odpowiedzi w aplikacji i lektora pamięci. Wybrane tempo zapisuje się po świadomym naciśnięciu. Polecenie jednorazowe ani zaobserwowany nawyk nie zmieniają utrwalonej preferencji.
- Dodać fakt, osobę, miejsce lub urządzenie. Można wprowadzać tekst klawiaturą albo lokalnym dyktowaniem po wybraniu pola. Po wibracji wypowiedzieć jedną frazę. Przy błędzie skorzystać z ponownej próby lub klawiatury. Nie wpisywać danych logowania. Dostęp obejmuje odblokowany profil Androida, bez rozpoznawania tożsamości rozmówcy.
- Do czterech dodatkowych nazw i czterech powiązań na wpis. Maksymalnie 64 wpisy. Treść faktu jest wymagana. Opis osoby, miejsca i urządzenia może pozostać pusty. Terminy obejmują dzień, tydzień lub brak terminu. Wyszukać wpis po nazwie, opisie, rodzaju z frazą albo bezpośrednim powiązaniu. W razie kolizji wybrać właściwą pozycję lub doprecyzować powiązanie. Bez automatycznego łączenia.
- Odsłuchać źródło, wrócić do ostatnio wybranego obiektu, zmienić wpis po odsłuchu, usunąć, wyłączyć pamięć lub ją wyczyścić. Dwa ostatnie odwołania w panelu tracą ważność po zmianie rewizji lub zamknięciu. Przycisk STOP zamyka ekran. Anulowanie przed podmianą pliku odrzuca zmianę. Jeśli operacja została już zatwierdzona na dysku, po powrocie sprawdzić wynik.
- Rozmowa bez pamięci pomija zapamiętane tempo i narzędzia pamięci. Zgody na usługi głosowe są osobne. Nie zmieniono dotychczasowych ustawień głosów.

## Po udostępnieniu zgodnego serwera

Wymagane jest ponowne parowanie i wybór jednego z dwóch trybów w panelu pamięci. Stary serwer i dotychczasowy profil nie udostępniają tych opcji. Przed startem mikrofonu Mila informuje o odbiorcy i czeka na zgodę.

- **Rozmawiaj z wyszukiwaniem w pamięci** korzysta z kontekstu zwykłej rozmowy. Model może w tej samej decyzji wybrać wyszukanie wpisu. Nie może zlecić zmiany pamięci. Użycie wyszukiwania kończy rozmowę, zamyka mikrofon i otwiera lokalny wybór.
- **Wydaj jedno polecenie o pamięci** pozwala również przygotować nowy wpis, korektę opisu albo usunięcie. Bez historii, narzędzi sterowania i zdalnej lektury. Cykl przyjmuje jedno polecenie. Treść zmiany musi pochodzić z tej wypowiedzi. Nawet przy rozpoznaniu polecenia obowiązuje lokalny odsłuch i osobne potwierdzenie. Edycja powiązań i aliasów pozostaje w formularzu. Bez potwierdzania samym głosem.

Usługa rozumienia otrzymuje bieżące pytanie, w rozmowie także standardowy ograniczony kontekst. Dotyczy to również danych dobrowolnie wypowiedzianych w pytaniu. Przy włączonym Scribe dostawca rozpoznawania otrzymuje głos i dźwięki tła. Nie odsyłamy zapisanych rekordów, lokalnych identyfikatorów ani wyniku wyszukiwania. Mila przy pojedynczym trafieniu modelu podaje rodzaj i nazwę. Dopiero po wyborze odczytuje pełny wynik na telefonie. Informacje z pamięci nie są dowodem stanu telefonu.

## Co sprawdzono

- Zbudowano lokalnie wariant pilot i zweryfikowano podpis APK v2. Porównanie certyfikatu z zachowanym 0.7.1 zgodne. Identyfikator pl.accessos.pilot, wersja 0.8.1, kod 30. Suma SHA-256 APK `85CD0EDBDE2B3982321AE30E912C9C4CD94AFC50A5D4D81EEE69F32F9ACF319B`.
- Wąska weryfikacja JVM i kompilacja źródeł testów Androida. Pięć klas, 39 przypadków bez błędów. Obejmują symulację pliku i klucza, świeżość i zgodę, błędy zapisu, cofnięcie czasu przed zmianę wpisu, usuwanie relacji, konflikty, brak historii modelu i spóźniony wynik. To nie pomiar sprzętu.
- Lokalny serwer z atrapą modelu i syntetycznym parowaniem. 85 zaliczonych przypadków obejmuje istniejące kontrole serwera, narzędzi, budżetu i licznika. Rozszerzenie sprawdzono w obu trybach. Próby wykryły błędy powiązania wersji urządzenia, filtrowania tekstu i częściowych nazw. Po poprawkach stary profil nie dociera do modelu z żądaniem pamięci, a nieuprawniona propozycja nie wraca na telefon. W pierwszej próbie zgodności błędnie zasymulowano brak nagłówka pustą wartością. Poprawiono próbę na odrębne żądanie starszego klienta.
- Sprawdzono składnię modułów Node, zgodność list w Dockerfile i plikach wyłączeń oraz 18 spakowanych plików bajt po bajcie ze źródłami. Suma SHA-256 ZIP `C000AA2138F85E4277D00A449629A633B641B2BC62F655B500EC04D166B7FA8F`. Paczka źródeł, bez zbudowanego obrazu kontenera.
- Bez wdrożenia, wywołań modelu i ElevenLabs, prób w emulatorze, na Samsungu ani z TalkBackiem. Do odbioru pozostają faktyczna wymowa, trafność interpretacji, dostępność, blokada w trakcie użycia, Keystore, restart, mikrofon i połączenie prawdziwego klienta z serwerem. Usuwanie wygasłych danych może skutkować zwykłym brakiem wyniku. Nie gwarantujemy wykrycia każdego sekretu ani odtworzenia danych po utracie klucza.

## Zespół i punkty powrotu

Trzy osobne kopie projektu. Agent magazynu przygotował MemoryCipher80 i MemoryDisk80 oraz sprawdził klienta głosowego. Agent interfejsu przygotował MemoryActivity80 i MemoryForm80 w obu wersjach. Agent relacji opracował Entity81 i przejrzał obsługę STOP, odczytu oraz serwer. Koordynator odpowiada za kontrakt, cykl życia, wiązanie zgody z parowaniem, integrację głosową, rejestr serwera, poprawki po recenzjach oraz prywatny pakiet.

Lokalne punkty źródłowe to refs/accessos/base080 (4491dd0), refs/accessos/control080 (ba97ee7) i refs/accessos/control081. Podpisany 0.7.1 pozostaje w wydaniach. Nie usuwaj danych aplikacji dla wymuszenia powrotu do wcześniejszego APK. Wersje 0.8.2 i 0.8.3 czekają na dalszą pracę po decyzji dotyczącej wdrożenia.

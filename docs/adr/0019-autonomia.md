# 0019 · Lokalna kontrola wykonania, chmurowa propozycja kroku

Decyzja przyjęta dla prywatnego pilota 0.5.0, 25.12.2026. [Specyfikacja](../superpowers/specs/2026-12-25-accessos-master-2.md) · [audyt kodu](../Artemis050.md) · [licencje](../ArtemisLicenses050.md) · [odbiór](../../dowody/0.5.0/README.md).

## Problem

Jak wykonać głosowe polecenie w aplikacji bez jej API, nie uzależniając użytkownika od komputera ani nie udostępniając modelowi arbitralnych działań? Kryteria w kolejności decyzji to bezpieczeństwo, możliwość odzyskania kontroli bez wzroku, wiarygodność wyniku, praca bez ADB, prywatność, nakład utrzymania i opóźnienie.

## Dowody i alternatywy

Inspekcja [fabryki sterowników](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/drivers/factory.py#L34-L72) i ścieżek obu profili wykazała, że domyślny sterownik wymaga hosta z ADB. Profil chmurowy również odwołuje się do zdalnego ADB. Python SDK, MCP, profile wykonawcze Flash i Pro oraz model językowy to osobne warstwy. W próbie bez urządzenia użyliśmy prawdziwego kodu parsowania planu i elementów ekranu, z ręcznie utworzonymi danymi. Rezultat nie stanowi testu całego frameworka.

| Wariant | Ponowne użycie i nakład | Wpływ na użytkownika i utrzymanie |
| --- | --- | --- |
| A · adaptacja całości | Najwięcej gotowego planowania i diagnostyki, ale największa migracja transportu, sterowników, cyklu życia i zasad bezpieczeństwa | Zbyt szeroki dostęp oraz zależność od hosta do czasu przebudowy. Wiele wywołań i operacji na obrazie trudnych do przewidzenia. |
| B · wybrane moduły Pythona w Cloud Run | Umiarkowany nakład, osobna wersja kontraktu i środowisko Pythona, lokalne gesty i STOP | Wykonalne bez PC po zastąpieniu ADB. Wymaga ochrony dodatkowego procesu i obsługi przerywania przez granicę usług. Dodatkowy koszt i opóźnienie nie zostały zmierzone. |
| **C · selektywna adaptacja** | Mały zakres kodu upstream, najmniejszy nakład wdrożeniowy. Zachowany serwer Node i mechanizmy Kotlin | Brak nowej usługi. Po jednym wywołaniu na cel i kolejną obserwację. Lokalne anulowanie oraz powtórne sprawdzenie uprawnień, okna i elementu przed działaniem. Wymaga osobnego rozszerzenia obsługi aplikacji. |

**Wybór C.** W [Task50.kt](../../app/src/main/java/pl/accessos/Task50.kt) przeniesiono zasadę porównania wielozbioru warunków z [missing_check_items](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/utils/plan_grammar.py#L286-L307). Wersja Kotlin porównuje typowane warunki związane z zadaniem. Usunięcie nawet jednej powtarzającej się powinności powoduje odmowę. Zawartość źródłowa i modyfikacje opisane są w [informacji licencyjnej](../../app/src/main/assets/licenses/ARTEMIS-NOTICE.txt). Nie przenosimy implementacji Helpera, sterowników, OCR ani bibliotek Pythona. Zamiast automatycznej naprawy planu model dostaje do wyboru tylko dozwolony kolejny krok. Nie instalujemy MCP na stanowisku z kilkoma emulatorami, w tym z kontem testowym. Wrócić do niego na oddzielnym hoście bez danych, po ograniczeniu narzędzi, serialu, logów i sieci.

## Wykonanie

1. Rozmowa zaczyna się na żądanie. Po osobnej zgodzie na rozpoznawanie Scribe otrzymuje dźwięk. Na telefonie działa dotychczasowe przerwanie. W centrum integracji stan sterowania zależy od wyraźnej zgody na przekazanie celu i etykiet, odblokowania, włączonej usługi i zgodnego podpisu drugiego APK.
2. Telefon przekazuje cel i dostępne narzędzia. [Rejestr](../../backend42/capabilities.mjs) buduje metadane oraz schematy. [Adapter](../../backend42/providers.mjs) przechowuje konfigurację modelu wyłącznie na serwerze. Fast to roboczy Qwen. Advanced pozostaje wyłączony. Jeśli zostanie skonfigurowany, może obsłużyć nową obserwację od czwartej decyzji ekranowej, bez powtarzania poprzednich czynności. To wstępna reguła, nie ostateczny wybór modeli ani ocena trudności.
3. Po zatwierdzonej odpowiedzi modelu [Control50](../../app/src/main/java/pl/accessos/Control50.kt) kończy rozmowę i przekazuje zadanie bez zapisu na dysk. Mikrofon jest zamykany przed przejściem do Pracowni. W czasie sterowania działa dolny pasek STOP oraz lokalna mowa. Świadomie nie ma nasłuchu w tle. [NavService](../../app/src/main/java/pl/accessos/NavService.kt) dopuszcza wyłącznie Pracownię o zgodnym podpisie. Czyta metadane okna, potem dozwolone etykiety, nigdy zrzuty, hasła czy pola edycji.
4. Serwer przyjmuje polecenie, dostępne węzły i historię potwierdzonych działań, bez poprzednich rozmów ani współrzędnych. Nie udostępnia na tym etapie innych narzędzi. Klient wymaga kompletnej odpowiedzi. Każdy gest wymaga świeżej zgodności okna, treści, rewizji, położenia oraz ponownego pozyskania węzła. Kliknięcie i przewinięcie są skuteczne dopiero po dwóch stabilnych odczytach zmienionego ekranu. Po powrocie można wybrać inną drogę, wcześniejszy krok na tym widoku wypada z oferty. Warstwa wykonawcza niezależnie odrzuca jego powtórkę.
5. Odpowiedź pochodzi z aktualnej etykiety wybranej przez model. Potwierdzenie obecności etykiety nie gwarantuje jej związku z pytaniem. STOP unieważnia wywołanie, odroczony start, planowane odczyty i mowę. Zmiana okna, odłączenie usługi, blokada lub utrata wyjścia audio kończą pracę. Nie ma ponawiania skutków po błędzie. Telefon może przerwać wykonanie, choć dostawca może już naliczyć koszt rozpoczętej analizy.
6. Gmail ma osobną drogę przez API i uprawnienie tylko do odczytu. Żadna treść Gmaila nie wchodzi do analizy ekranu. [Decyzje dotyczące poczty](../Gmail050.md) obejmują warunki Google i konieczność ponownej weryfikacji przed wdrożeniem AI dla poczty.

## Powrót do decyzji

Ponownie rozważyć B, kiedy konkretny moduł upstream wniesie potrzebną funkcję niedostępną na telefonie przy uzasadnionym koszcie. Dostęp do kolejnej aplikacji wymaga osobnego zakresu uprawnień, klasyfikacji ryzyka, kontroli danych wrażliwych i miarodajnego warunku skutku. Nie przenosić automatycznie listy dozwolonych podpisów na cudze pakiety. [Zasady Google Play](https://support.google.com/googleplay/android-developer/answer/10964491) wymagają osobnej oceny przed ewentualną dystrybucją. Nie zakładamy uzyskania wyjątku. Dalsze etapy obejmują głosowe zatrzymanie przez cały czas, powrót do rozmowy, uczenie nawigacji bez przechowywania danych osobowych i odbiór fizyczny.

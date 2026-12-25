# ADR 0023 · Sterowanie Androidem w 0.6.3

**Status** Przyjęto do lokalnej implementacji pilota. Weryfikacja użytkowa pozostaje otwarta. [Zakres](../superpowers/plans/2026-12-25-android-063.md) wynika z decyzji o zakończeniu głównych prac infrastrukturalnych w linii 0.6.x.

## Problem i kryteria

Mila powinna wybierać inną drogę, gdy pierwsza nie prowadzi do celu. Musi rozpoznawać więcej kontrolek, móc usłyszeć poprawkę i zachować dowody odczytów mimo pauzy. Kryteria to działanie w granicach zgody na aplikację i operację, STOP bez serwera, sprawdzalność skutku, ograniczenie ekspozycji treści, brak powtórki po niepewnym skutku oraz współpraca ze starszymi klientami.

## Rozważane rozwiązania i wybór

- Utrzymujemy jednego wykonawcę Androida i stosujemy [kolejne mechanizmy ARTEMIS](../Artemis063.md). Lokalne wskazówki z grafu w obrębie podcelu i punkt wznowienia mieszczą się w dotychczasowym budżecie kroków. Uruchomienie drugiej pętli na hoście wymagałoby uzgodnienia z telefonem anulowania, czasu i potwierdzania każdego skutku. W tym zakresie nie potrzeba nowej usługi Python ani ADB.
- Telefon sam mierzy kształt i sprawdza aktualny obraz. Model wskazuje granice, opis i żądane położenie. Dowolny gest po współrzędnych zwróconych przez model nie zapewnia kontroli obszaru. [Filtr obrazu](../Vision063.md) działa przed kompresją. W profilu z internetem blokujemy zrzuty, przyjmujemy jedynie zredukowaną strukturę z drzewa. Detektor kształtów może przeoczyć dane poufne, więc nie rozszerza zgód.
- Zamiast uniwersalnego zatwierdzania klawiaturą stosujemy wpis w jawnie wybrane puste pole z lokalnym odczytem wartości. Akcja edytora zależy od aplikacji. Sprawdzono przez Context7 w dokumentacji Androida dla stosu projektu z compileSdk 36. [Opis ACTION_IME_ENTER](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction#ACTION_IME_ENTER) nie daje gwarancji wyszukiwania. Osobny przycisk podlega obecnym zasadom oceny ryzyka.
- [Korekta podczas zapowiedzi](../Voice063.md) ma osobną zgodę. Telefon mierzy ryzyko echa, interpretuje STOP lokalnie i ogranicza przekazywaną propozycję do pojedynczej tury. Zmiana zadania wymaga pełnego odczytania propozycji i nowej wypowiedzi wznawiającej. Automatyczne wykonanie na podstawie częściowej transkrypcji byłoby zbyt ryzykowne.
- Utrzymujemy ścieżkę /v2/turn i dotychczasowy nagłówek X-Mila-Control równy 62. Osobny nagłówek X-Mila-Features równy control63 umożliwia nowe propozycje tylko po rozpoznaniu obu nagłówków. Wymiana nie rozszerza praw lokalnych. Wspólny starszy format pozwala wrócić do wcześniejszej wersji serwera bez wymiany APK. Nie migrujemy aktywnych zadań pomiędzy rewizjami.

## Granice i ponowna ocena

[Odbiór lokalny](../../dowody/0.6.3/README.md) obejmuje kompilację i wąskie kontrole integracyjne. Zgody na pilota dotyczą wyłącznie izolowanego środowiska. Nie potwierdzono trafności decyzji modelu, maskowania w aplikacjach, kontroli na urządzeniu ani rozmowy. Przed umożliwieniem jakiegokolwiek przetwarzania obrazów z prywatnych aplikacji wymagane są przegląd zagrożeń, dowody z urządzenia i nowa zgoda. W 0.7.x trzeba sprawdzić, czy model korzysta z podpowiedzi bez powielania ruchów. Dopiero 0.8.x obejmie pamięć tras, jej zakres i wycofywanie zgód.
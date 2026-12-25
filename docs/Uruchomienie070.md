# AccessOS 0.7.0 · Stan lokalny, zgodność i wycofanie

Wydanie techniczne dla dewelopera. Nie instalowano go na urządzeniu, nie wdrażano serwera i nie zmieniano aktywnych ustawień usług. [Raport](../dowody/0.7.0/README.md) zawiera sumy plików. Prywatne APK i archiwum kodu serwera pozostają poza historią repozytorium.

## Zgodność

| Połączenie | Zachowanie przewidziane w kodzie |
| --- | --- |
| Starszy klient i nowy serwer z domyślnym odbiorcą | Zachowane dotychczasowe ścieżki i formaty. Bez nowego planu łączonego i eskalacji 70. |
| Klient 0.7.0 i starszy serwer Qwen | Pozostaje dotychczasowa ścieżka `/v2/turn`. Brak odpowiedzi negocjującej 70 wyklucza nową ramkę `bundle`. |
| Obie strony 0.7.0 | Dotychczasowe `X-Mila-Control` i `control63` oraz obustronne `X-Mila-Agent: 70`. Dla aktywnej obserwacji opcjonalne `X-Mila-State` opisuje liczbę pozostałych i ukończonych celów, blokadę, liczbę zmian planu i wznowienie. |
| Zmiana odbiorcy inteligencji | Wymaga właściwego ujawnienia i ponownej zgody. Inny odbiorca wymaga `/v2/agent` oraz zgodnego `X-Mila-Recipient`. Brak przejścia awaryjnego na starego odbiorcę. |

Zmieniony odbiorca powoduje przy parowaniu odpowiedź 412 z nową informacją dla zgodnego klienta bez zużycia kodu. Ekran parowania wymaga ponownego zaznaczenia zgód. Informacja musi zawierać rzeczywistego odbiorcę i region. Profil, dostęp do aplikacji i zgody muszą pasować do odbiorcy. Model nie może zmienić tych danych. Samo zaktualizowanie aplikacji nie rozszerza zakresu zgody na historię. Właściciel wykonuje parowanie osobiście, po przedstawieniu zakresu. Nie udostępnia kodu ani sekretów.

## Przed przyszłym wdrożeniem

1. Zweryfikować obowiązujące zgody, aktualnie obsługującą ruch rewizję i możliwość powrotu do niej. Odczytać jedynie sumaryczne limity. Zachować warunki izolacji i granice obrazu z [0.6.3](Uruchomienie063.md).
2. Sprawdzić [profile i adaptery](Provider070.md), ceny, region, przetwarzanie danych i możliwości danego modelu. Zachować obecne limity. Nie przekazywać klucza do APK, logu ani argumentów narzędzi. Konfigurację wstrzykuje serwer. Domyślnie działa Fast, Advanced jest wyłączony. Zmiana identyfikatora kompatybilnego modelu nie wymaga nowego APK.
3. Dla innego protokołu dodać sprawdzony adapter po stronie serwera, zapewnić jego obecność w pakiecie, zweryfikować schemat, zakończenie odpowiedzi, błędy i rozliczenia. Zmiana zakresu danych lub odbiorcy wymaga osobnej decyzji. Nie podłączać niezaufanych narzędzi.
4. W ramach przyszłego odbioru sprawdzić aktualizację, negocjację ze starszą rewizją, odsłuch informacji o zgodzie, przyjęcie i odmowę, cofnięcie dostępu w połowie odczytu, STOP, wznowienie i zachowanie w razie utraty łączności. Kontrola lokalna nie uprawnia do wdrożenia ani rozpoczęcia tych prób.

## Wycofanie

Nie ma nowej rewizji chmurowej do cofnięcia. Źródła sprzed zmian znajdują się w `refs/accessos/base070` odpowiadającym `refs/accessos/control063`. Nowy stan ma osobny lokalny punkt `refs/accessos/control070`. Do odtworzenia źródeł użyć osobnego drzewa Git. Nie nadpisywać zmian w podstawowym katalogu.

Po ewentualnym wdrożeniu wstrzymać nowe zadania, zamknąć sesje, wyłączyć eskalację i w razie potrzeby przywrócić ruch do uprzednio zapisanej zgodnej rewizji. Zachować licznik i nierozliczone rezerwacje. Nie przenosić zgód między odbiorcami. Starszy APK `wydania/AccessOS-0.6.3.apk` ma ten sam podpis, ale niższy numer wersji. Nie zakładać możliwości instalacji starszej wersji na nowszej ani nie usuwać danych użytkownika. Do weryfikacji wcześniejszej wersji wybrać oddzielny czysty profil testowy.

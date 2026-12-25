# AccessOS 0.5.0 · prywatny pilot

Zestaw do prób właściciela na odizolowanym urządzeniu z Androidem 13 lub nowszym. Testy sterowania dotyczą danych demonstracyjnych. Codzienne użytkowanie przez tatę wymaga odbioru 1.0.

## Jak rozpocząć

1. Na wyznaczonym urządzeniu testowym zainstaluj lokalne pakiety `wydania/AccessOS-0.5.0.apk` i `wydania/Pracownia-0.5.0.apk`. Pierwszy aktualizuje pilota z tym samym podpisem, drugi jest osobną aplikacją z fikcyjną zawartością. Zachowaj systemowe zabezpieczenia instalacji i dostępności. W razie odmowy nie kontynuuj sterowania.
2. Przy aktywnym parowaniu wróć do Mili. Przy pierwszym połączeniu właściciel wystawia kod przez istniejące narzędzie „Połącz Milę”. Wybierz **Ustawienia → Połączenie Mili**, sprawdź odbiorców, wpisz kod i zatwierdź wybrane zgody. Kod jest jednorazowy i ważny pięć minut. Parowanie zwykłego urządzenia zastępuje poprzednie. Zgoda na Scribe dotyczy dźwięku, zgoda na zdalną syntezę jest osobna. W pilocie używaj tylko fikcyjnego głosu i treści.
3. Wybierz **Moje sprawy → Integracje i sterowanie → Ustaw sterowanie w rozmowie**. Odsłuchaj informację do końca i wyraź zgodę. W systemowej dostępności włącz usługę „Mila • sterowanie Pracownią” wyłącznie na urządzeniu objętym zgodą. Wróć i sprawdź stan. Pilot wymaga obu zgód, właściwego podpisu, odblokowania i widocznego paska STOP.
4. Uruchom **Mów** na ekranie głównym i zatwierdź rozpoczęcie rozmowy po informacji głosowej. Po sygnale powiedz naturalnie, czego szukasz w Pracowni. W trakcie pracy słuchaj postępu. Po przejściu do drugiej aplikacji mikrofon się wyłącza. Dotknięcie dolnego paska STOP zatrzymuje zadanie i odczyt. Po zakończeniu użytkownik pozostaje w otwartej aplikacji. Do następnego zadania otwórz Milę ponownie.
5. Przy braku wyniku sprawdź połączenie i stan integracji. Poproś o nowe zadanie po odzyskaniu kontroli. Wyłączenie sterowania w panelu i wyłączenie usługi w systemie to dwie osobne czynności. Po próbie wycofaj obie zgody.

Telefon komunikuje się przez HTTPS z Cloud Run. Po sparowaniu aplikacja korzysta z internetu bez pośrednika na komputerze. Pierwsze wystawienie kodu w obecnym procesie nadal wymaga narzędzia właściciela. Odbiór sprzętowy obejmie instalację i działanie na Galaxy z odłączonym USB, wyłączonym debugowaniem i wyłączonym komputerem.

## Poczta

Na osobnym, uzgodnionym profilu Gmail wybierz **Moje sprawy → Gmail testowy**, połącz konto przez Google i wyszukaj wiadomości. Pusta fraza przeszukuje Odebrane. Fraza tekstowa umożliwia odnalezienie także wcześniej wysłanej wiadomości oznaczonej w temacie słowem AccessOS. Po powrocie do poczty można wybrać numer i odczytać wiadomość lub wątek. **Stop i powrót** przerywa odczyt. Panel integracji umożliwia lokalne odłączenie konta. Uprawnienie Google można odwołać w ustawieniach konta Google. Szczegóły zakresu oraz ograniczeń opisuje [moduł Gmail](Gmail050.md).

## Wycofanie wersji

- Natychmiastowe wyłączenie sterowania jest możliwe w integracjach i osobno w ustawieniach dostępności. Zatrzymaj sesję przed zmianą backendu.
- W projekcie `PROJECT_ID`, w regionie `europe-central2`, sprawdź aktualny podział ruchu usługi `mila`. Dla wydania z tego raportu aktywna rewizja to `mila-00013-x42`, poprzednia to `mila-00012-qcl`. Jeżeli usługa ma już późniejsze wdrożenie, ustal jego własną rewizję powrotu. Zmiana ruchu wymaga decyzji właściciela.
- W razie wycofania 0.5.0 skieruj ruch do `mila-00012-qcl` przez panel Google Cloud Run, sprawdź gotowość rewizji, odrzucenie żądania bez poświadczenia i zgodność klienta. Zachowaj bieżące liczniki. Starsza rewizja stosuje niższe limity i może odmówić po przekroczeniu dawnej puli. Obsługa nowego formatu żądań i parowania testowego wymaga 0.5.0 po obu stronach.
- Źródła sprzed migracji znajdują się w `refs/accessos/base050`. Poprzedni podpisany instalator to `wydania/AccessOS-0.4.8.apk` z kodem 21. Android zwykle odrzuca instalację niższego kodu na 22. Na urządzeniu z danymi przygotuj poprawkowe wydanie poprzednich źródeł z wyższym kodem i tym samym podpisem. Odinstalowanie usuwa lokalne dane i parowanie. Unikaj tej drogi bez zgody właściciela.
